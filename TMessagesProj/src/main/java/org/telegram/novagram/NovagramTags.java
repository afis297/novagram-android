package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class NovagramTags {

    private static final String PREFS_NAME = "novagram_local_tags";
    private static final String KEY_TAGS = "tags_json";
    private static final String PEER_PREFS_NAME = "novagram_sync_peer";
    private static final long HOURLY_SYNC_MS = 3600_000L;
    private static final Handler syncSchedulerHandler = new Handler(Looper.getMainLooper());
    private static boolean hourlySyncScheduled;

    public interface SyncCallback {
        void onSuccess(int count);
        void onError(String error);
    }

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized List<String> getTags(long msgId) {
        List<String> result = new ArrayList<>();
        try {
            String jsonStr = getPrefs().getString(KEY_TAGS, "{}");
            JSONObject obj = new JSONObject(jsonStr);
            String key = String.valueOf(msgId);
            if (obj.has(key)) {
                JSONArray arr = obj.getJSONArray(key);
                for (int i = 0; i < arr.length(); i++) {
                    result.add(arr.getString(i));
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        return result;
    }

    public static synchronized void setTags(long msgId, List<String> tags) {
        try {
            String jsonStr = getPrefs().getString(KEY_TAGS, "{}");
            JSONObject obj = new JSONObject(jsonStr);
            String key = String.valueOf(msgId);
            if (tags == null || tags.isEmpty()) {
                obj.remove(key);
            } else {
                JSONArray arr = new JSONArray();
                for (String t : tags) {
                    String clean = t.trim();
                    if (!clean.isEmpty()) {
                        arr.put(clean);
                    }
                }
                obj.put(key, arr);
            }
            getPrefs().edit().putString(KEY_TAGS, obj.toString()).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static synchronized Map<String, Integer> getAllTags() {
        Map<String, Integer> counts = new HashMap<>();
        try {
            String jsonStr = getPrefs().getString(KEY_TAGS, "{}");
            JSONObject obj = new JSONObject(jsonStr);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONArray arr = obj.getJSONArray(k);
                for (int i = 0; i < arr.length(); i++) {
                    String tag = arr.getString(i);
                    counts.put(tag, counts.getOrDefault(tag, 0) + 1);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        return counts;
    }

    public static synchronized JSONObject exportTagsJson() {
        try {
            String jsonStr = getPrefs().getString(KEY_TAGS, "{}");
            return new JSONObject(jsonStr);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static synchronized int mergeIncomingTags(JSONObject incoming) {
        int count = 0;
        try {
            String jsonStr = getPrefs().getString(KEY_TAGS, "{}");
            JSONObject current = new JSONObject(jsonStr);
            Iterator<String> keys = incoming.keys();
            while (keys.hasNext()) {
                String msgIdStr = keys.next();
                JSONArray incomingArr = incoming.getJSONArray(msgIdStr);
                List<String> merged = new ArrayList<>();

                if (current.has(msgIdStr)) {
                    JSONArray existing = current.getJSONArray(msgIdStr);
                    for (int i = 0; i < existing.length(); i++) {
                        merged.add(existing.getString(i));
                    }
                }
                for (int i = 0; i < incomingArr.length(); i++) {
                    String tag = incomingArr.getString(i).trim();
                    if (!tag.isEmpty() && !merged.contains(tag)) {
                        merged.add(tag);
                    }
                }

                JSONArray resArr = new JSONArray();
                for (String t : merged) {
                    resArr.put(t);
                }
                current.put(msgIdStr, resArr);
                count++;
            }
            getPrefs().edit().putString(KEY_TAGS, current.toString()).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
        return count;
    }

    public interface JsonCallback {
        void onSuccess(JSONObject response);
        void onError(String error);
    }

    public static void postJson(String urlStr, JSONObject requestObj, JsonCallback callback) {
        new Thread(() -> {
            Handler mainHandler = new Handler(Looper.getMainLooper());
            try {
                URL url = new URL(urlStr);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");

                byte[] postData = requestObj.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(postData);
                }

                int code = conn.getResponseCode();
                if (code == 200) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            sb.append(line);
                        }
                    }
                    JSONObject response = new JSONObject(sb.toString());
                    mainHandler.post(() -> {
                        if (callback != null) callback.onSuccess(response);
                    });
                } else {
                    mainHandler.post(() -> {
                        if (callback != null) callback.onError("HTTP " + code);
                    });
                }
            } catch (Exception e) {
                FileLog.e(e);
                String msg = e.getMessage();
                mainHandler.post(() -> {
                    if (callback != null) callback.onError(msg);
                });
            }
        }).start();
    }

    public static void syncWithDesktop(String ip, int port, String secret, SyncCallback callback) {
        syncAllWithDesktop(ip, port, secret, callback);
    }

    public static void syncAllWithDesktop(String ip, int port, String secret, SyncCallback callback) {
        try {
            JSONObject requestObj = new JSONObject();
            requestObj.put("tags", exportTagsJson());
            requestObj.put("keep", NovagramKeepConfig.exportJson());
            requestObj.put("ghost", NovagramKeepConfig.exportGhostJson());
            JSONArray wlArr = new JSONArray();
            for (Long id : NovagramConfig.adblockWhitelist) {
                wlArr.put(String.valueOf(id));
            }
            requestObj.put("adblockWhitelist", wlArr);
            requestObj.put("settings", NovagramConfig.exportSettingsJson());
            requestObj.put("settingsTs", NovagramConfig.settingsUpdatedAt);

            String urlStr = "http://" + ip + ":" + port + "/api/sync?secret=" + secret;
            postJson(urlStr, requestObj, new JsonCallback() {
                @Override
                public void onSuccess(JSONObject response) {
                    int changes = 0;
                    if (response.has("tags")) {
                        changes += mergeIncomingTags(response.optJSONObject("tags"));
                    }
                    if (response.has("keep")) {
                        changes += NovagramKeepConfig.mergeIncomingJson(response.optJSONObject("keep"));
                    }
                    if (response.has("ghost")) {
                        changes += NovagramKeepConfig.mergeIncomingGhostJson(response.optJSONObject("ghost"));
                    }
                    if (response.has("adblockWhitelist")) {
                        JSONArray arr = response.optJSONArray("adblockWhitelist");
                        if (arr != null) {
                            boolean wlChanged = false;
                            for (int i = 0; i < arr.length(); i++) {
                                long id = 0;
                                try {
                                    id = Long.parseLong(arr.optString(i, "0"));
                                } catch (NumberFormatException ignored) {}
                                if (id != 0 && NovagramConfig.adblockWhitelist.add(id)) {
                                    wlChanged = true;
                                    changes++;
                                }
                            }
                            if (wlChanged) {
                                NovagramConfig.saveConfig();
                            }
                        }
                    }
                    long remoteTs = response.optLong("settingsTs", 0L);
                    if (response.has("settings") && (NovagramConfig.settingsUpdatedAt == 0L || remoteTs >= NovagramConfig.settingsUpdatedAt)) {
                        NovagramConfig.applySettingsJson(response.optJSONObject("settings"), remoteTs);
                        changes++;
                    }
                    savePairedPeer(ip, port, secret);
                    if (callback != null) callback.onSuccess(changes);
                }

                @Override
                public void onError(String error) {
                    if (callback != null) callback.onError(error);
                }
            });
        } catch (Exception e) {
            FileLog.e(e);
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    private static void savePairedPeer(String ip, int port, String secret) {
        if (ApplicationLoader.applicationContext == null || ip == null || ip.isEmpty() || port <= 0) {
            return;
        }
        ApplicationLoader.applicationContext
                .getSharedPreferences(PEER_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("ip", ip)
                .putInt("port", port)
                .putString("secret", secret != null ? secret : "")
                .apply();
    }

    public static synchronized void scheduleHourlySync() {
        if (hourlySyncScheduled || ApplicationLoader.applicationContext == null) {
            return;
        }
        hourlySyncScheduled = true;
        Runnable task = new Runnable() {
            @Override
            public void run() {
                try {
                    SharedPreferences p = ApplicationLoader.applicationContext.getSharedPreferences(PEER_PREFS_NAME, Context.MODE_PRIVATE);
                    String ip = p.getString("ip", "");
                    int port = p.getInt("port", 0);
                    String secret = p.getString("secret", "");
                    if (!ip.isEmpty() && port > 0 && NovagramProxyHelper.isWifi()) {
                        syncAllWithDesktop(ip, port, secret, null);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                syncSchedulerHandler.postDelayed(this, HOURLY_SYNC_MS);
            }
        };
        syncSchedulerHandler.postDelayed(task, HOURLY_SYNC_MS);
    }
}
