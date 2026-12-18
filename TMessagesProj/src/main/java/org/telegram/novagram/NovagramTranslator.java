package org.telegram.novagram;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public final class NovagramTranslator {

    private NovagramTranslator() {
    }

    public static void translate(BaseFragment fragment, String srcText) {
        if (fragment == null || fragment.getParentActivity() == null || TextUtils.isEmpty(srcText)) {
            return;
        }
        final String text = srcText.trim();
        if (text.isEmpty()) return;

        final int provider = Math.max(0, Math.min(2, NovagramConfig.translateProvider));
        final String lang = TextUtils.isEmpty(NovagramConfig.translateTargetLang)
                ? "ru" : NovagramConfig.translateTargetLang.trim();

        Utilities.globalQueue.postRunnable(() -> {
            String out = null;
            try {
                if (provider == 1) {
                    String endpoint = !TextUtils.isEmpty(NovagramConfig.translateApiUrl)
                            && !NovagramConfig.translateApiUrl.contains("openai.com")
                            ? NovagramConfig.translateApiUrl.trim()
                            : "https://api-free.deepl.com/v2/translate";
                    JSONObject body = new JSONObject();
                    JSONArray arr = new JSONArray();
                    arr.put(text);
                    body.put("text", arr);
                    body.put("target_lang", lang.toUpperCase(java.util.Locale.ROOT));
                    String raw = postJson(endpoint, body.toString(),
                            TextUtils.isEmpty(NovagramConfig.translateApiKey) ? null : "DeepL-Auth-Key " + NovagramConfig.translateApiKey.trim());
                    JSONObject obj = new JSONObject(raw);
                    JSONArray tr = obj.optJSONArray("translations");
                    if (tr != null && tr.length() > 0) {
                        out = tr.getJSONObject(0).optString("text", "").trim();
                    } else if (obj.has("message")) {
                        out = obj.optString("message", "");
                    }
                } else if (provider == 2) {
                    String endpoint = !TextUtils.isEmpty(NovagramConfig.translateApiUrl)
                            ? NovagramConfig.translateApiUrl.trim()
                            : "https://api.openai.com/v1/chat/completions";
                    String prompt = !TextUtils.isEmpty(NovagramConfig.translatePrompt)
                            ? NovagramConfig.translatePrompt.trim()
                            : "Translate the following message into {lang}. Return only the translation.";
                    prompt = prompt.replace("{lang}", lang);
                    String model = !TextUtils.isEmpty(NovagramConfig.translateModel)
                            ? NovagramConfig.translateModel.trim() : "gpt-4o-mini";

                    JSONObject body = new JSONObject();
                    body.put("model", model);
                    JSONArray msgs = new JSONArray();
                    msgs.put(new JSONObject().put("role", "system").put("content", prompt));
                    msgs.put(new JSONObject().put("role", "user").put("content", text));
                    body.put("messages", msgs);

                    String raw = postJson(endpoint, body.toString(),
                            TextUtils.isEmpty(NovagramConfig.translateApiKey) ? null : "Bearer " + NovagramConfig.translateApiKey.trim());
                    JSONObject obj = new JSONObject(raw);
                    JSONArray choices = obj.optJSONArray("choices");
                    if (choices != null && choices.length() > 0) {
                        JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
                        if (msg != null) out = msg.optString("content", "").trim();
                    } else if (obj.has("error")) {
                        JSONObject err = obj.optJSONObject("error");
                        if (err != null) out = err.optString("message", "");
                    }
                } else {
                    String u = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl="
                            + URLEncoder.encode(lang, "UTF-8")
                            + "&dt=t&q=" + URLEncoder.encode(text, "UTF-8");
                    URL gUrl = new URL(u);
                    if (!"https".equalsIgnoreCase(gUrl.getProtocol()) && !"http".equalsIgnoreCase(gUrl.getProtocol())) {
                        throw new IllegalArgumentException("Unsupported URL scheme");
                    }
                    HttpURLConnection conn = (HttpURLConnection) gUrl.openConnection();
                    String raw;
                    try {
                        conn.setConnectTimeout(8000);
                        conn.setReadTimeout(8000);
                        int code = conn.getResponseCode();
                        if (code < 200 || code >= 300) {
                            throw new Exception("HTTP " + code);
                        }
                        raw = readStream(conn.getInputStream());
                    } finally {
                        conn.disconnect();
                    }
                    JSONArray root = new JSONArray(raw);
                    JSONArray segs = root.getJSONArray(0);
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < segs.length(); i++) {
                        sb.append(segs.getJSONArray(i).optString(0, ""));
                    }
                    out = sb.toString().trim();
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            final String result = out;
            AndroidUtilities.runOnUIThread(() -> {
                if (fragment.getParentActivity() == null) return;
                if (TextUtils.isEmpty(result)) {
                    BulletinFactory.of(fragment).createErrorBulletin("Не удалось перевести").show();
                    return;
                }
                AlertDialog.Builder b = new AlertDialog.Builder(fragment.getParentActivity());
                b.setTitle("Перевод");
                b.setMessage(result);
                b.setPositiveButton("Копировать", (d, w) -> {
                    AndroidUtilities.addToClipboard(result);
                    BulletinFactory.of(fragment).createCopyBulletin("Перевод скопирован").show();
                });
                b.setNegativeButton("Закрыть", null);
                fragment.showDialog(b.create());
            });
        });
    }

    private static String postJson(String endpoint, String jsonBody, String authHeader) throws Exception {
        URL url = new URL(endpoint);
        if (!"https".equalsIgnoreCase(url.getProtocol()) && !"http".equalsIgnoreCase(url.getProtocol())) {
            throw new IllegalArgumentException("Unsupported URL scheme");
        }
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("Content-Type", "application/json");
            if (!TextUtils.isEmpty(authHeader)) {
                conn.setRequestProperty("Authorization", authHeader);
            }
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            String body = readStream(is);
            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code + ": " + body);
            }
            return body;
        } finally {
            conn.disconnect();
        }
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            char[] buf = new char[4096];
            int n;
            while (sb.length() < 512 * 1024 && (n = br.read(buf)) != -1) {
                sb.append(buf, 0, n);
            }
        }
        return sb.toString();
    }
}
