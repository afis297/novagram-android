package org.telegram.novagram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Minimal HTTPS-only in-app updater backed by GitHub Releases and SHA256SUMS. */
public final class NovagramUpdater {

    private static final String PREFS_NAME = "novagram_updater";
    private static final String KEY_BETA_CHANNEL = "beta_channel";
    private static final String RELEASES_URL =
            "https://api.github.com/repos/afis297/novagram-android/releases?per_page=10";
    private static final String USER_AGENT = "NovaGram-Android";
    private static final int TIMEOUT_MS = 15_000;
    private static final int MAX_REDIRECTS = 5;
    private static final int MAX_JSON_BYTES = 2 * 1024 * 1024;
    private static final int MAX_SUMS_BYTES = 1024 * 1024;
    private static final long MAX_APK_BYTES = 400L * 1024L * 1024L;
    private static final String UPDATE_DIR = "updates";
    private static final String UPDATE_APK_NAME = "novagram-update.apk";

    private static volatile UpdateInfo cachedUpdate;

    private NovagramUpdater() {
    }

    public static final class UpdateInfo {
        public final String tagName;
        public final String version;
        public final boolean prerelease;
        public final String apkUrl;
        public final String apkFileName;
        public final String sha256SumsUrl;
        public final boolean updateAvailable;

        public UpdateInfo(String tagName, String version, boolean prerelease,
                          String apkUrl, String apkFileName, String sha256SumsUrl,
                          boolean updateAvailable) {
            this.tagName = tagName;
            this.version = version;
            this.prerelease = prerelease;
            this.apkUrl = apkUrl;
            this.apkFileName = apkFileName;
            this.sha256SumsUrl = sha256SumsUrl;
            this.updateAvailable = updateAvailable;
        }
    }

    public interface Callback {
        void onResult(UpdateInfo info, String error);
    }

    public interface ProgressCallback {
        void onProgress(int percent, String stage);
    }

    public interface DoneCallback {
        void onDone(String error);
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isBetaChannel() {
        return prefs().getBoolean(KEY_BETA_CHANNEL, false);
    }

    public static void setBetaChannel(boolean beta) {
        prefs().edit().putBoolean(KEY_BETA_CHANNEL, beta).apply();
        cachedUpdate = null;
    }

    public static UpdateInfo getCachedUpdate() {
        return cachedUpdate;
    }

    public static void checkForUpdates(boolean beta, Callback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            UpdateInfo result = null;
            String error = null;
            try {
                byte[] body = readHttpsBytes(RELEASES_URL, "application/vnd.github+json", MAX_JSON_BYTES);
                JSONArray releases = new JSONArray(new String(body, StandardCharsets.UTF_8));
                JSONObject chosen = null;
                for (int i = 0; i < releases.length(); i++) {
                    JSONObject rel = releases.optJSONObject(i);
                    if (rel == null || rel.optBoolean("draft", false)) {
                        continue;
                    }
                    boolean prerelease = rel.optBoolean("prerelease", false);
                    if (!beta && prerelease) {
                        continue;
                    }
                    chosen = rel;
                    break;
                }
                if (chosen == null) {
                    cachedUpdate = null;
                    error = beta ? "Релизы не найдены" : "Стабильные релизы не найдены";
                } else {
                    String tag = chosen.optString("tag_name", "").trim();
                    String normRemote = stripV(tag);
                    String current = NovagramTrust.getVersionName(ApplicationLoader.applicationContext);
                    String normLocal = stripV(current);
                    boolean prerelease = chosen.optBoolean("prerelease", false);

                    String apkUrl = null;
                    String apkName = null;
                    String sumsUrl = null;
                    JSONArray assets = chosen.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.optJSONObject(i);
                            if (a == null) continue;
                            String name = a.optString("name", "");
                            String url = a.optString("browser_download_url", "");
                            if (!isHttpsUrl(url)) continue;
                            if (apkUrl == null && name.toLowerCase(Locale.US).endsWith(".apk")) {
                                apkUrl = url;
                                apkName = name;
                            } else if (sumsUrl == null && name.equalsIgnoreCase("SHA256SUMS")) {
                                sumsUrl = url;
                            }
                        }
                    }

                    int cmp = compareVersions(normRemote, normLocal);
                    boolean available = false;
                    if (!normRemote.isEmpty()) {
                        if (cmp > 0) {
                            available = true;
                        } else if (cmp == 0) {
                            String lastTag = stripV(BuildVars.NOVAGRAM_GIT_TAG != null && !BuildVars.NOVAGRAM_GIT_TAG.isEmpty()
                                    ? BuildVars.NOVAGRAM_GIT_TAG
                                    : prefs().getString("installed_tag", ""));
                            int remoteNg = parseSuffixNumber(normRemote, "ng");
                            int localNg = parseSuffixNumber(!lastTag.isEmpty() ? lastTag : normLocal, "ng");
                            if (remoteNg > 0 && remoteNg > localNg) {
                                available = true;
                            } else if (!normRemote.equalsIgnoreCase(normLocal)
                                    && !normRemote.equalsIgnoreCase(lastTag)) {
                                available = true;
                            }
                        }
                    }
                    result = new UpdateInfo(tag, normRemote, prerelease, apkUrl, apkName, sumsUrl, available);
                    cachedUpdate = result;
                }
            } catch (Throwable e) {
                error = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            }

            final UpdateInfo finalResult = result;
            final String finalError = error;
            if (callback != null) {
                AndroidUtilities.runOnUIThread(() -> callback.onResult(finalResult, finalError));
            }
        });
    }

    public static void downloadAndInstall(Activity activity, UpdateInfo info,
                                          ProgressCallback progress, DoneCallback done) {
        if (activity == null || info == null) {
            if (done != null) done.onDone("Недостаточно данных для обновления");
            return;
        }
        if (!isHttpsUrl(info.apkUrl) || !isHttpsUrl(info.sha256SumsUrl)) {
            if (done != null) done.onDone("Отсутствует HTTPS-ссылка на APK или SHA256SUMS");
            return;
        }
        if (info.apkFileName == null || info.apkFileName.isEmpty()
                || info.apkFileName.contains("/") || info.apkFileName.contains("\\")) {
            if (done != null) done.onDone("Некорректное имя файла APK");
            return;
        }

        final Context appCtx = activity.getApplicationContext();
        Utilities.globalQueue.postRunnable(() -> {
            File apkFile = null;
            try {
                reportProgress(progress, 0, "Загрузка SHA256SUMS…");
                byte[] sumsBytes = readHttpsBytes(info.sha256SumsUrl, "*/*", MAX_SUMS_BYTES);
                String expected = parseSha256(new String(sumsBytes, StandardCharsets.UTF_8), info.apkFileName);
                if (expected == null) {
                    throw new IOException("Хэш для " + info.apkFileName + " не найден в SHA256SUMS");
                }

                File dir = new File(appCtx.getCacheDir(), UPDATE_DIR);
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new IOException("Не удалось создать папку кэша обновлений");
                }
                apkFile = new File(dir, UPDATE_APK_NAME);
                if (apkFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    apkFile.delete();
                }

                reportProgress(progress, 0, "Загрузка APK…");
                downloadHttpsFile(info.apkUrl, apkFile, MAX_APK_BYTES, progress);

                reportProgress(progress, 100, "Проверка SHA-256…");
                String actual = NovagramTrust.sha256File(apkFile.getAbsolutePath());
                if (actual == null || actual.equals("?") || !actual.equalsIgnoreCase(expected)) {
                    //noinspection ResultOfMethodCallIgnored
                    apkFile.delete();
                    throw new IOException("Несовпадение SHA-256. Файл удалён.");
                }

                final File verifiedApk = apkFile;
                prefs().edit().putString("installed_tag", info.tagName != null ? info.tagName : "").apply();
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                                && !appCtx.getPackageManager().canRequestPackageInstalls()) {
                            Intent permIntent = new Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + appCtx.getPackageName()));
                            permIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            appCtx.startActivity(permIntent);
                            if (done != null) {
                                done.onDone("Разрешите установку из неизвестных источников и нажмите «Обновить» снова");
                            }
                            return;
                        }
                        Uri uri = FileProvider.getUriForFile(
                                appCtx, ApplicationLoader.getApplicationId() + ".provider", verifiedApk);
                        Intent install = new Intent(Intent.ACTION_VIEW);
                        install.setDataAndType(uri, "application/vnd.android.package-archive");
                        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                        appCtx.startActivity(install);
                        if (done != null) done.onDone(null);
                    } catch (Throwable e) {
                        if (done != null) {
                            done.onDone(e.getMessage() != null ? e.getMessage() : "Не удалось открыть установщик");
                        }
                    }
                });
            } catch (Throwable e) {
                if (apkFile != null && apkFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    apkFile.delete();
                }
                final String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                if (done != null) {
                    AndroidUtilities.runOnUIThread(() -> done.onDone(msg));
                }
            }
        });
    }

    private static void reportProgress(ProgressCallback cb, int percent, String stage) {
        if (cb != null) {
            AndroidUtilities.runOnUIThread(() -> cb.onProgress(percent, stage));
        }
    }

    private static HttpURLConnection openHttpsFollowRedirects(String initialUrl, String accept) throws IOException {
        String current = initialUrl;
        for (int hops = 0; hops <= MAX_REDIRECTS; hops++) {
            if (!isHttpsUrl(current)) {
                throw new IOException("Заблокирован небезопасный URL (требуется HTTPS)");
            }
            URL url = new URL(current);
            if (!"https".equalsIgnoreCase(url.getProtocol())) {
                throw new IOException("Заблокирован протокол " + url.getProtocol());
            }
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", USER_AGENT);
            if (accept != null) {
                conn.setRequestProperty("Accept", accept);
            }
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) {
                    throw new IOException("Пустой redirect Location");
                }
                current = new URL(url, loc).toString();
                continue;
            }
            if (code != HttpURLConnection.HTTP_OK) {
                conn.disconnect();
                throw new IOException("HTTP " + code);
            }
            return conn;
        }
        throw new IOException("Слишком много перенаправлений");
    }

    private static byte[] readHttpsBytes(String url, String accept, int maxBytes) throws IOException {
        HttpURLConnection conn = openHttpsFollowRedirects(url, accept);
        try (InputStream in = conn.getInputStream();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            long contentLength = conn.getContentLengthLong();
            if (contentLength > maxBytes) {
                throw new IOException("Ответ сервера превышает лимит");
            }
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new IOException("Ответ сервера превышает лимит");
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            conn.disconnect();
        }
    }

    private static void downloadHttpsFile(String url, File target, long maxBytes,
                                          ProgressCallback progress) throws IOException {
        HttpURLConnection conn = openHttpsFollowRedirects(url, "application/octet-stream");
        try (InputStream in = conn.getInputStream();
             FileOutputStream out = new FileOutputStream(target)) {
            long totalExpected = conn.getContentLengthLong();
            if (totalExpected > maxBytes) {
                throw new IOException("APK превышает допустимый размер 400 МБ");
            }
            byte[] buf = new byte[64 * 1024];
            long downloaded = 0;
            int lastPct = -1;
            int n;
            while ((n = in.read(buf)) != -1) {
                downloaded += n;
                if (downloaded > maxBytes) {
                    throw new IOException("APK превышает допустимый размер 400 МБ");
                }
                out.write(buf, 0, n);
                if (totalExpected > 0) {
                    int pct = (int) Math.min(100, (downloaded * 100L) / totalExpected);
                    if (pct != lastPct) {
                        lastPct = pct;
                        reportProgress(progress, pct, "Загрузка APK… " + pct + "%");
                    }
                }
            }
            out.flush();
        } finally {
            conn.disconnect();
        }
    }

    static boolean isHttpsUrl(String url) {
        return url != null && url.toLowerCase(Locale.US).startsWith("https://");
    }

    static String parseSha256(String sumsText, String targetFileName) {
        if (sumsText == null || targetFileName == null) return null;
        String[] lines = sumsText.split("\\r?\\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int sp = -1;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == ' ' || c == '\t') {
                    sp = i;
                    break;
                }
            }
            if (sp != 64) continue;
            String hash = line.substring(0, 64);
            if (!isHex64(hash)) continue;
            String filePart = line.substring(sp).trim();
            if (filePart.startsWith("*")) {
                filePart = filePart.substring(1).trim();
            }
            int slash = Math.max(filePart.lastIndexOf('/'), filePart.lastIndexOf('\\'));
            String baseName = slash >= 0 ? filePart.substring(slash + 1) : filePart;
            if (filePart.equals(targetFileName) || baseName.equals(targetFileName)) {
                return hash.toLowerCase(Locale.US);
            }
        }
        return null;
    }

    private static boolean isHex64(String s) {
        if (s == null || s.length() != 64) return false;
        for (int i = 0; i < 64; i++) {
            char c = s.charAt(i);
            boolean ok = (c >= '0' && c <= '9')
                    || (c >= 'a' && c <= 'f')
                    || (c >= 'A' && c <= 'F');
            if (!ok) return false;
        }
        return true;
    }

    private static String stripV(String v) {
        if (v == null) return "";
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1).trim();
        }
        return s;
    }

    private static int parseSuffixNumber(String normTag, String prefix) {
        if (normTag == null) return 0;
        int dash = normTag.indexOf('-');
        if (dash < 0) return 0;
        String suffix = normTag.substring(dash + 1).toLowerCase(Locale.US);
        if (!suffix.startsWith(prefix)) return 0;
        String digits = suffix.substring(prefix.length());
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    static int compareVersions(String remote, String local) {
        if (remote == null || remote.isEmpty()) return 0;
        if (local == null || local.isEmpty() || local.equals("?")) return 1;
        String rCore = remote.split("[-+]", 2)[0];
        String lCore = local.split("[-+]", 2)[0];
        String[] rParts = rCore.split("\\.");
        String[] lParts = lCore.split("\\.");
        int max = Math.max(rParts.length, lParts.length);
        for (int i = 0; i < max; i++) {
            long rv = i < rParts.length ? parseSegment(rParts[i]) : 0;
            long lv = i < lParts.length ? parseSegment(lParts[i]) : 0;
            if (rv != lv) {
                return Long.compare(rv, lv);
            }
        }
        return 0;
    }

    private static long parseSegment(String s) {
        if (s == null || s.isEmpty()) return 0;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
