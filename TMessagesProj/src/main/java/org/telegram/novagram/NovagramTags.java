package org.telegram.novagram;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.Reactions.ReactionsLayoutInBubble;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class NovagramTags {

    private static final String PREFS_NAME = "novagram_local_tags";
    private static final String KEY_TAGS = "tags_json";
    private static final String KEY_REACTION_TAGS = "reaction_tags_json";
    private static final String PEER_PREFS_NAME = "novagram_sync_peer";
    static final int SYNC_JOB_ID = 24545;
    private static final int MAX_SYNC_BYTES = 4 * 1024 * 1024;
    private static final java.util.concurrent.ConcurrentHashMap<Long, List<String>> tagCache = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Long, List<String>> reactionTagCache = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean tagsLoaded = false;

    public static boolean isLocalSyncHost(String host) {
        if (host == null) return false;
        String clean = host.trim();
        if (clean.isEmpty() || clean.contains("@") || clean.contains("/") || clean.contains("?")
                || clean.contains("\r") || clean.contains("\n")) {
            return false;
        }
        String lower = clean.toLowerCase(Locale.ROOT);
        if (lower.equals("localhost") || lower.endsWith(".local")) {
            return true;
        }
        try {
            InetAddress addr = InetAddress.getByName(clean);
            if (addr.isLoopbackAddress() || addr.isLinkLocalAddress() || addr.isSiteLocalAddress()) {
                return true;
            }
            if (addr instanceof Inet4Address) {
                byte[] b = addr.getAddress();
                int b0 = b[0] & 0xFF;
                int b1 = b[1] & 0xFF;
                // 100.64.0.0/10 (Tailscale/CGNAT)
                if (b0 == 100 && b1 >= 64 && b1 <= 127) {
                    return true;
                }
            } else if (addr instanceof Inet6Address) {
                byte[] b = addr.getAddress();
                if ((b[0] & 0xFE) == 0xFC) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String buildSyncAuth(String secret, String method, String path, byte[] body) throws Exception {
        return NovagramSyncCrypto.buildSyncAuth(secret, method, path, body);
    }

    private static boolean verifySyncAuth(String secret, String method, String path, byte[] body, String header) {
        return NovagramSyncCrypto.verifySyncAuth(secret, method, path, body, header);
    }

    private static JSONObject sealSyncPayload(JSONObject plainObj, String secret, byte[] aad) throws Exception {
        return NovagramSyncCrypto.sealSyncPayload(plainObj, secret, aad);
    }

    private static JSONObject openSyncPayload(String rawJson, String secret, byte[] aad) throws Exception {
        return NovagramSyncCrypto.openSyncPayload(rawJson, secret, aad);
    }

    public static void preload() {
        ensureTagsLoaded();
    }

    private static void loadMapFromPrefs(String prefKey, java.util.concurrent.ConcurrentHashMap<Long, List<String>> target) {
        target.clear();
        if (ApplicationLoader.applicationContext == null) return;
        try {
            String jsonStr = getPrefs().getString(prefKey, "{}");
            JSONObject obj = new JSONObject(jsonStr);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                try {
                    long id = Long.parseLong(k);
                    JSONArray arr = obj.optJSONArray(k);
                    if (arr != null && arr.length() > 0) {
                        List<String> list = new ArrayList<>();
                        for (int i = 0; i < arr.length(); i++) {
                            String t = arr.optString(i, "").trim();
                            if (!t.isEmpty() && !list.contains(t)) list.add(t);
                        }
                        if (!list.isEmpty()) target.put(id, list);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void ensureTagsLoaded() {
        if (tagsLoaded || ApplicationLoader.applicationContext == null) {
            return;
        }
        synchronized (NovagramTags.class) {
            if (tagsLoaded || ApplicationLoader.applicationContext == null) {
                return;
            }
            loadMapFromPrefs(KEY_TAGS, tagCache);
            loadMapFromPrefs(KEY_REACTION_TAGS, reactionTagCache);
            tagsLoaded = true;
        }
    }

    private static void persistMapToPrefs(String prefKey, java.util.concurrent.ConcurrentHashMap<Long, List<String>> source) {
        if (ApplicationLoader.applicationContext == null) return;
        try {
            JSONObject obj = new JSONObject();
            for (Map.Entry<Long, List<String>> e : source.entrySet()) {
                if (e.getValue() != null && !e.getValue().isEmpty()) {
                    JSONArray arr = new JSONArray();
                    for (String t : e.getValue()) arr.put(t);
                    obj.put(String.valueOf(e.getKey()), arr);
                }
            }
            getPrefs().edit().putString(prefKey, obj.toString()).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void persistTagCache() {
        persistMapToPrefs(KEY_TAGS, tagCache);
    }

    public interface SyncCallback {
        void onSuccess(int count);
        void onError(String error);
    }

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static List<String> getTags(long msgId) {
        ensureTagsLoaded();
        List<String> cached = tagCache.get(msgId);
        return cached != null ? new ArrayList<>(cached) : new ArrayList<>();
    }

    public static synchronized void setTags(long msgId, List<String> tags) {
        ensureTagsLoaded();
        List<String> cleanList = new ArrayList<>();
        if (tags != null) {
            for (String t : tags) {
                String clean = t.trim();
                if (!clean.isEmpty() && !cleanList.contains(clean)) {
                    cleanList.add(clean);
                }
            }
        }
        if (cleanList.isEmpty()) {
            tagCache.remove(msgId);
        } else {
            tagCache.put(msgId, cleanList);
        }
        persistTagCache();
    }

    public static String reactionToKey(TLRPC.Reaction reaction) {
        if (reaction instanceof TLRPC.TL_reactionEmoji) {
            String em = ((TLRPC.TL_reactionEmoji) reaction).emoticon;
            return (em != null && !em.isEmpty()) ? "default:" + em : null;
        } else if (reaction instanceof TLRPC.TL_reactionCustomEmoji) {
            long id = ((TLRPC.TL_reactionCustomEmoji) reaction).document_id;
            return id != 0 ? String.valueOf(id) : null;
        }
        return null;
    }

    public static String visibleReactionToKey(ReactionsLayoutInBubble.VisibleReaction reaction) {
        if (reaction == null) return null;
        if (reaction.documentId != 0) {
            return String.valueOf(reaction.documentId);
        }
        if (reaction.emojicon != null && !reaction.emojicon.isEmpty()) {
            return "default:" + reaction.emojicon;
        }
        return null;
    }

    public static TLRPC.Reaction keyToTLReaction(String key) {
        if (key == null || key.isEmpty()) return null;
        String clean = key.trim();
        if (clean.startsWith("default:")) {
            TLRPC.TL_reactionEmoji r = new TLRPC.TL_reactionEmoji();
            r.emoticon = clean.substring("default:".length());
            return r;
        }
        try {
            long docId = Long.parseLong(clean);
            if (docId != 0) {
                TLRPC.TL_reactionCustomEmoji r = new TLRPC.TL_reactionCustomEmoji();
                r.document_id = docId;
                return r;
            }
        } catch (NumberFormatException ignored) {
        }
        TLRPC.TL_reactionEmoji r = new TLRPC.TL_reactionEmoji();
        r.emoticon = clean;
        return r;
    }

    public static synchronized void setReactionTags(long msgId, List<String> tags) {
        if (msgId <= 0) return;
        ensureTagsLoaded();
        List<String> cleanList = new ArrayList<>();
        if (tags != null) {
            for (String t : tags) {
                if (t == null) continue;
                String clean = t.trim();
                if (!clean.isEmpty() && !cleanList.contains(clean)) {
                    cleanList.add(clean);
                }
            }
        }
        if (cleanList.isEmpty()) {
            reactionTagCache.remove(msgId);
        } else {
            reactionTagCache.put(msgId, cleanList);
        }
        persistMapToPrefs(KEY_REACTION_TAGS, reactionTagCache);
    }

    public static List<Integer> searchMsgIdsByReaction(String reactionKey) {
        ensureTagsLoaded();
        List<Integer> res = new ArrayList<>();
        if (reactionKey == null || reactionKey.isEmpty()) return res;
        String needle = reactionKey.trim();
        for (Map.Entry<Long, List<String>> e : reactionTagCache.entrySet()) {
            List<String> list = e.getValue();
            if (list == null) continue;
            for (String t : list) {
                if (t.equalsIgnoreCase(needle)) {
                    res.add(e.getKey().intValue());
                    break;
                }
            }
        }
        java.util.Collections.sort(res, java.util.Collections.reverseOrder());
        return res;
    }

    public static void mergeLocalTagsIntoSavedTagsList(long topicId, TLRPC.TL_messages_savedReactionsTags tags) {
        if (topicId != 0 || tags == null) {
            return;
        }
        ensureTagsLoaded();
        if (reactionTagCache.isEmpty()) {
            return;
        }
        Map<String, Integer> counts = new HashMap<>();
        for (List<String> list : reactionTagCache.values()) {
            if (list == null) continue;
            for (String k : list) {
                counts.put(k, counts.getOrDefault(k, 0) + 1);
            }
        }
        boolean modified = false;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            TLRPC.Reaction r = keyToTLReaction(e.getKey());
            if (r == null) continue;
            TLRPC.TL_savedReactionTag existing = null;
            for (TLRPC.TL_savedReactionTag tag : tags.tags) {
                if (e.getKey().equalsIgnoreCase(reactionToKey(tag.reaction))) {
                    existing = tag;
                    break;
                }
            }
            if (existing == null) {
                TLRPC.TL_savedReactionTag added = new TLRPC.TL_savedReactionTag();
                added.reaction = r;
                added.count = e.getValue();
                tags.tags.add(added);
                modified = true;
            } else if (existing.count < e.getValue()) {
                existing.count = e.getValue();
                modified = true;
            }
        }
        if (modified) {
            java.util.Collections.sort(tags.tags, (a, b) -> b.count - a.count);
        }
    }

    public static List<Integer> searchMsgIdsByTag(String tag) {
        ensureTagsLoaded();
        List<Integer> res = new ArrayList<>();
        if (tag == null) return res;
        String needle = tag.trim().toLowerCase();
        if (needle.startsWith("#")) {
            needle = needle.substring(1).trim();
        }
        if (needle.isEmpty()) return res;
        for (Map.Entry<Long, List<String>> e : tagCache.entrySet()) {
            List<String> list = e.getValue();
            if (list == null) continue;
            for (String t : list) {
                String cleanT = t.startsWith("#") ? t.substring(1).trim() : t;
                if (cleanT.equalsIgnoreCase(needle)
                        || cleanT.toLowerCase().contains(needle)
                        || needle.contains(cleanT.toLowerCase())) {
                    res.add(e.getKey().intValue());
                    break;
                }
            }
        }
        java.util.Collections.sort(res, java.util.Collections.reverseOrder());
        return res;
    }

    public static Map<String, Integer> getAllTags() {
        ensureTagsLoaded();
        Map<String, Integer> counts = new HashMap<>();
        for (List<String> list : tagCache.values()) {
            if (list == null) continue;
            for (String tag : list) {
                counts.put(tag, counts.getOrDefault(tag, 0) + 1);
            }
        }
        return counts;
    }

    private static synchronized JSONObject exportMapJson(String prefKey) {
        if (ApplicationLoader.applicationContext == null) return new JSONObject();
        try {
            String jsonStr = getPrefs().getString(prefKey, "{}");
            return new JSONObject(jsonStr);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static synchronized JSONObject exportTagsJson() {
        return exportMapJson(KEY_TAGS);
    }

    private static synchronized Map<Long, List<String>> mergeIncomingMap(
            JSONObject incoming,
            String prefKey,
            java.util.concurrent.ConcurrentHashMap<Long, List<String>> cache) {
        Map<Long, List<String>> mergedMap = new HashMap<>();
        if (incoming == null || ApplicationLoader.applicationContext == null) {
            return mergedMap;
        }
        ensureTagsLoaded();
        try {
            String jsonStr = getPrefs().getString(prefKey, "{}");
            JSONObject current = new JSONObject(jsonStr);
            Iterator<String> keys = incoming.keys();
            while (keys.hasNext()) {
                String msgIdStr = keys.next();
                JSONArray incomingArr = incoming.optJSONArray(msgIdStr);
                if (incomingArr == null) {
                    continue;
                }
                List<String> merged = new ArrayList<>();
                JSONArray existing = current.optJSONArray(msgIdStr);
                if (existing != null) {
                    for (int i = 0; i < existing.length(); i++) {
                        String t = existing.optString(i, "").trim();
                        if (!t.isEmpty() && !merged.contains(t)) {
                            merged.add(t);
                        }
                    }
                }
                for (int i = 0; i < incomingArr.length(); i++) {
                    String tag = incomingArr.optString(i, "").trim();
                    if (!tag.isEmpty() && !merged.contains(tag)) {
                        merged.add(tag);
                    }
                }
                if (!merged.isEmpty()) {
                    JSONArray resArr = new JSONArray();
                    for (String t : merged) {
                        resArr.put(t);
                    }
                    current.put(msgIdStr, resArr);
                    try {
                        long id = Long.parseLong(msgIdStr);
                        cache.put(id, merged);
                        mergedMap.put(id, merged);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            getPrefs().edit().putString(prefKey, current.toString()).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
        return mergedMap;
    }

    public static synchronized int mergeIncomingTags(JSONObject incoming) {
        return mergeIncomingMap(incoming, KEY_TAGS, tagCache).size();
    }

    public interface JsonCallback {
        void onSuccess(JSONObject response);
        void onError(String error);
    }

    public static void postJson(String urlStr, JSONObject requestObj, String secret, String requestNonce, JsonCallback callback) {
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            Handler mainHandler = new Handler(Looper.getMainLooper());
            HttpURLConnection conn = null;
            try {
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(6000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] postData = requestObj.toString().getBytes(StandardCharsets.UTF_8);
                if (!TextUtils.isEmpty(requestNonce)) {
                    conn.setRequestProperty("X-Novagram-Nonce", requestNonce);
                }
                if (!TextUtils.isEmpty(secret)) {
                    conn.setRequestProperty("X-Novagram-Auth",
                            buildSyncAuth(secret, "POST", url.getPath(), postData));
                }
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(postData);
                }

                int code = conn.getResponseCode();
                InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                if (stream != null) {
                    try (InputStream is = stream) {
                        byte[] buf = new byte[4096];
                        int n;
                        while (baos.size() <= MAX_SYNC_BYTES && (n = is.read(buf)) != -1) {
                            baos.write(buf, 0, n);
                        }
                    }
                }
                if (baos.size() > MAX_SYNC_BYTES) {
                    mainHandler.post(() -> {
                        if (callback != null) callback.onError("Response too large");
                    });
                    return;
                }
                if (code == 200) {
                    byte[] respBytes = baos.toByteArray();
                    String rawBody = new String(respBytes, StandardCharsets.UTF_8);
                    JSONObject response;
                    if (!TextUtils.isEmpty(secret)) {
                        String respAuth = conn.getHeaderField("X-Novagram-Auth");
                        if (!verifySyncAuth(secret, "POST", url.getPath(), respBytes, respAuth)) {
                            mainHandler.post(() -> {
                                if (callback != null) callback.onError("Invalid response auth");
                            });
                            return;
                        }
                        byte[] respAad = NovagramSyncCrypto.buildSyncAad("res", "POST", url.getPath(), requestNonce);
                        response = openSyncPayload(rawBody, secret, respAad);
                    } else {
                        response = new JSONObject(rawBody);
                    }
                    if (response == null) {
                        mainHandler.post(() -> {
                            if (callback != null) callback.onError("Invalid encrypted response");
                        });
                    } else {
                        mainHandler.post(() -> {
                            if (callback != null) callback.onSuccess(response);
                        });
                    }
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
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    public static void syncWithDesktop(String ip, int port, String secret, SyncCallback callback) {
        syncAllWithDesktop(ip, port, secret, callback);
    }

    private static volatile boolean listenerStarted = false;

    private static void collectExistingStorageReactionTags() {
        try {
            int account = UserConfig.selectedAccount;
            if (!UserConfig.getInstance(account).isClientActivated()) {
                return;
            }
            Map<Long, List<String>> snapshot = MessagesStorage.getInstance(account).getLocalReactionTagsSnapshotSync();
            if (snapshot == null || snapshot.isEmpty()) {
                return;
            }
            // Merge under the class lock so a concurrent setReactionTags()/sync apply
            // cannot be overwritten by the stale snapshot taken before the wait.
            synchronized (NovagramTags.class) {
                ensureTagsLoaded();
                boolean modified = false;
                for (Map.Entry<Long, List<String>> e : snapshot.entrySet()) {
                    List<String> cur = reactionTagCache.get(e.getKey());
                    List<String> next = cur != null ? new ArrayList<>(cur) : new ArrayList<>();
                    boolean entryChanged = false;
                    for (String k : e.getValue()) {
                        if (!TextUtils.isEmpty(k) && !next.contains(k)) {
                            next.add(k);
                            entryChanged = true;
                        }
                    }
                    if (entryChanged && !next.isEmpty()) {
                        reactionTagCache.put(e.getKey(), next);
                        modified = true;
                    }
                }
                if (modified) {
                    persistMapToPrefs(KEY_REACTION_TAGS, reactionTagCache);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void fetchMissingSavedMessagesAndApply(int account, ArrayList<Integer> missingIds, Map<Long, List<String>> reactionMap) {
        if (missingIds == null || missingIds.isEmpty() || reactionMap == null || reactionMap.isEmpty()) {
            return;
        }
        ArrayList<Integer> batch = new ArrayList<>();
        for (int i = 0; i < missingIds.size() && batch.size() < 50; i++) {
            batch.add(missingIds.get(i));
        }
        final ArrayList<Integer> remaining = missingIds.size() > batch.size()
                ? new ArrayList<>(missingIds.subList(batch.size(), missingIds.size()))
                : null;
        TLRPC.TL_messages_getMessages req = new TLRPC.TL_messages_getMessages();
        req.id.addAll(batch);
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
            if (res instanceof TLRPC.messages_Messages) {
                TLRPC.messages_Messages msgs = (TLRPC.messages_Messages) res;
                MessagesController.getInstance(account).putUsers(msgs.users, false);
                MessagesController.getInstance(account).putChats(msgs.chats, false);
                MessagesStorage.getInstance(account).putUsersAndChats(msgs.users, msgs.chats, true, true);
                MessagesStorage.getInstance(account).putMessages(msgs.messages, true, true, true, 0, false, 0, 0);
                Map<Long, List<String>> subset = new HashMap<>();
                for (TLRPC.Message m : msgs.messages) {
                    List<String> keys = reactionMap.get((long) m.id);
                    if (keys != null && !keys.isEmpty()) {
                        subset.put((long) m.id, keys);
                    }
                }
                if (!subset.isEmpty()) {
                    MessagesStorage.getInstance(account).applySyncedReactionTags(subset, null);
                }
                if (remaining != null) {
                    fetchMissingSavedMessagesAndApply(account, remaining, reactionMap);
                }
            }
        });
    }

    private static JSONObject buildSyncPayload() throws Exception {
        JSONObject obj = new JSONObject();
        if (NovagramConfig.syncTags) {
            collectExistingStorageReactionTags();
            obj.put("tags", exportMapJson(KEY_TAGS));
            obj.put("reactionTags", exportMapJson(KEY_REACTION_TAGS));
        }
        if (NovagramConfig.syncKeep) {
            obj.put("keep", NovagramKeepConfig.exportJson());
            obj.put("ghost", NovagramKeepConfig.exportGhostJson());
            JSONObject deleted = NovagramDeletedMessages.exportJson();
            obj.put("deleted", deleted.optJSONArray("deleted"));
            obj.put("localDeleted", deleted.optJSONArray("localDeleted"));
            obj.put("editHistory", NovagramEditHistory.exportJson());
        }
        if (NovagramConfig.syncSettings) {
            JSONArray wlArr = new JSONArray();
            synchronized (NovagramConfig.class) {
                for (Long id : NovagramConfig.adblockWhitelist) {
                    wlArr.put(String.valueOf(id));
                }
            }
            obj.put("adblockWhitelist", wlArr);
        }
        if (NovagramConfig.syncSettings || NovagramConfig.syncAppearance) {
            // Export the JSON and read the timestamp under the same monitor as saveConfig(),
            // otherwise a UI change between the two reads would ship old settings with a newer ts.
            JSONObject settings;
            long settingsTs;
            synchronized (NovagramConfig.class) {
                settings = NovagramConfig.exportSettingsJson();
                stripSensitiveSyncKeys(settings);
                if (!NovagramConfig.syncSettings) {
                    JSONObject appOnly = new JSONObject();
                    String[] appKeys = {"avatarCorners", "bubbleRadius", "activeTheme", "localEmojiStatus", "flatDesign"};
                    for (String k : appKeys) {
                        if (settings.has(k)) appOnly.put(k, settings.opt(k));
                    }
                    settings = appOnly;
                } else if (!NovagramConfig.syncAppearance) {
                    settings.remove("avatarCorners");
                    settings.remove("bubbleRadius");
                    settings.remove("activeTheme");
                    settings.remove("localEmojiStatus");
                    settings.remove("flatDesign");
                }
                settingsTs = NovagramConfig.settingsUpdatedAt;
            }
            obj.put("settings", settings);
            obj.put("settingsTs", settingsTs);
        }
        return obj;
    }

    private static void stripSensitiveSyncKeys(JSONObject obj) {
        if (obj == null) return;
        String[] sensitive = {
                "sttApiKey", "translateApiKey", "sttApiUrl", "translateApiUrl",
                "cfProxyDomain", "cfWorkerDomains", "tgWsDcMap", "emergencyProxy",
                "cfProxyEnabled", "cfProxyCustomDomain", "cfProxyHttp2",
                "cfWorkerEnabled", "tgWsProxyEnabled", "tgWsProxyPort"
        };
        for (String k : sensitive) {
            obj.remove(k);
        }
    }

    private static int applySyncPayload(JSONObject response) {
        int changes = 0;
        if (NovagramConfig.syncTags && response.has("tags")) {
            changes += mergeIncomingTags(response.optJSONObject("tags"));
        }
        if (NovagramConfig.syncTags && response.has("reactionTags")) {
            Map<Long, List<String>> mergedReactions = mergeIncomingMap(
                    response.optJSONObject("reactionTags"),
                    KEY_REACTION_TAGS,
                    reactionTagCache);
            changes += mergedReactions.size();
            if (!mergedReactions.isEmpty()) {
                int account = UserConfig.selectedAccount;
                if (UserConfig.getInstance(account).isClientActivated()) {
                    MessagesStorage.getInstance(account).applySyncedReactionTags(mergedReactions, missingIds ->
                            fetchMissingSavedMessagesAndApply(account, missingIds, mergedReactions));
                }
            }
        }
        if (NovagramConfig.syncKeep) {
            if (response.has("keep")) {
                changes += NovagramKeepConfig.mergeIncomingJson(response.optJSONObject("keep"));
            }
            if (response.has("ghost")) {
                changes += NovagramKeepConfig.mergeIncomingGhostJson(response.optJSONObject("ghost"));
            }
            NovagramDeletedMessages.MergeResult deletedResult =
                    NovagramDeletedMessages.mergeIncomingJson(response);
            changes += deletedResult.kept.size() + deletedResult.localDeleted.size();
            NovagramDeletedMessages.applyMergeResult(deletedResult);
            if (response.has("editHistory")) {
                changes += NovagramEditHistory.mergeIncomingJson(response.optJSONArray("editHistory"));
            }
        }
        if (NovagramConfig.syncSettings && response.has("adblockWhitelist")) {
            JSONArray arr = response.optJSONArray("adblockWhitelist");
            if (arr != null) {
                boolean wlChanged = false;
                synchronized (NovagramConfig.class) {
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
                }
                if (wlChanged) {
                    NovagramConfig.saveConfig();
                }
            }
        }
        long remoteTs = response.optLong("settingsTs", 0L);
        if ((NovagramConfig.syncSettings || NovagramConfig.syncAppearance)
                && response.has("settings")
                && remoteTs > NovagramConfig.settingsUpdatedAt) {
            JSONObject incoming = response.optJSONObject("settings");
            if (incoming != null) {
                stripSensitiveSyncKeys(incoming);
                if (!NovagramConfig.syncAppearance) {
                    incoming.remove("avatarCorners");
                    incoming.remove("bubbleRadius");
                    incoming.remove("activeTheme");
                    incoming.remove("localEmojiStatus");
                    incoming.remove("flatDesign");
                }
                if (!NovagramConfig.syncSettings) {
                    JSONObject appOnly = new JSONObject();
                    String[] appKeys = {"avatarCorners", "bubbleRadius", "activeTheme", "localEmojiStatus", "flatDesign"};
                    for (String k : appKeys) {
                        try {
                            if (incoming.has(k)) appOnly.put(k, incoming.opt(k));
                        } catch (Exception ignored) {}
                    }
                    incoming = appOnly;
                }
                NovagramConfig.applySettingsJson(incoming, remoteTs);
                changes++;
            }
        }
        return changes;
    }

    public static synchronized void startSyncListener() {
        if (listenerStarted || ApplicationLoader.applicationContext == null) {
            return;
        }
        final SharedPreferences prefs = ApplicationLoader.applicationContext
                .getSharedPreferences(PEER_PREFS_NAME, Context.MODE_PRIVATE);
        final String expectedSecret = NovagramSyncCrypto.openSecret(prefs.getString("secret", ""));
        if (expectedSecret == null || expectedSecret.isEmpty()) {
            return;
        }
        listenerStarted = true;
        Thread t = new Thread(() -> {
            try (ServerSocket server = new ServerSocket()) {
                server.setReuseAddress(true);
                server.bind(new java.net.InetSocketAddress(24545));
                while (true) {
                    try (Socket sock = server.accept()) {
                        InetAddress remoteAddr = sock.getInetAddress();
                        if (remoteAddr == null || !isLocalSyncHost(remoteAddr.getHostAddress())) {
                            continue;
                        }
                        sock.setSoTimeout(5000);
                        BufferedInputStream in = new BufferedInputStream(sock.getInputStream());
                        ByteArrayOutputStream headerBuf = new ByteArrayOutputStream(1024);
                        int matchState = 0;
                        int b;
                        while (headerBuf.size() < 16384 && (b = in.read()) != -1) {
                            headerBuf.write(b);
                            if ((matchState == 0 || matchState == 2) && b == '\r') matchState++;
                            else if ((matchState == 1 || matchState == 3) && b == '\n') matchState++;
                            else matchState = (b == '\r') ? 1 : 0;
                            if (matchState == 4) break;
                        }
                        if (matchState != 4) continue;
                        String head = headerBuf.toString(StandardCharsets.ISO_8859_1.name());
                        String[] headerLines = head.split("\r\n");
                        String firstLine = headerLines.length > 0 ? headerLines[0] : "";
                        String[] parts = firstLine.split(" ");
                        String urlPart = parts.length > 1 ? parts[1] : "/";

                        int contentLength = 0;
                        boolean badRequest = false;
                        String authHeader = "";
                        String requestNonce = "";
                        for (int i = 1; i < headerLines.length; i++) {
                            String line = headerLines[i];
                            String low = line.toLowerCase(Locale.ROOT);
                            if (low.startsWith("transfer-encoding:") && low.contains("chunked")) {
                                badRequest = true;
                            } else if (low.startsWith("content-length:")) {
                                try {
                                    contentLength = Integer.parseInt(line.substring(15).trim());
                                } catch (NumberFormatException e) {
                                    badRequest = true;
                                }
                            } else if (low.startsWith("x-novagram-auth:")) {
                                authHeader = line.substring(16).trim();
                            } else if (low.startsWith("x-novagram-nonce:")) {
                                requestNonce = line.substring(17).trim();
                            }
                        }
                        if (badRequest || contentLength < 0 || contentLength > MAX_SYNC_BYTES) {
                            sock.getOutputStream().write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                            continue;
                        }
                        byte[] bodyBytes = new byte[contentLength];
                        if (contentLength > 0) {
                            int off = 0;
                            while (off < contentLength) {
                                int n = in.read(bodyBytes, off, contentLength - off);
                                if (n <= 0) break;
                                off += n;
                            }
                            if (off < contentLength) {
                                sock.getOutputStream().write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                                continue;
                            }
                        }
                        String curSecret = NovagramSyncCrypto.openSecret(prefs.getString("secret", ""));
                        String method = parts.length > 0 ? parts[0] : "";
                        int qmark = urlPart.indexOf('?');
                        String path = qmark >= 0 ? urlPart.substring(0, qmark) : urlPart;
                        if (!"POST".equals(method) || !"/api/sync".equals(path)) {
                            sock.getOutputStream().write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                            continue;
                        }
                        if (!verifySyncAuth(curSecret, method, path, bodyBytes, authHeader)) {
                            sock.getOutputStream().write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                            continue;
                        }
                        if (requestNonce.isEmpty()) {
                            sock.getOutputStream().write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                            continue;
                        }
                        if (contentLength > 0) {
                            byte[] reqAad = NovagramSyncCrypto.buildSyncAad("req", method, path, requestNonce);
                            JSONObject incoming = openSyncPayload(new String(bodyBytes, StandardCharsets.UTF_8), curSecret, reqAad);
                            if (incoming == null) {
                                sock.getOutputStream().write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.UTF_8));
                                continue;
                            }
                            final JSONObject incomingFinal = incoming;
                            final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                            AndroidUtilities.runOnUIThread(() -> {
                                try {
                                    applySyncPayload(incomingFinal);
                                } catch (Throwable e) {
                                    FileLog.e(e);
                                } finally {
                                    latch.countDown();
                                }
                            });
                            try {
                                latch.await(5, java.util.concurrent.TimeUnit.SECONDS);
                            } catch (InterruptedException ignored) {
                                Thread.currentThread().interrupt();
                            }
                        }
                        byte[] respAad = NovagramSyncCrypto.buildSyncAad("res", method, path, requestNonce);
                        byte[] resp = sealSyncPayload(buildSyncPayload(), curSecret, respAad).toString().getBytes(StandardCharsets.UTF_8);
                        if (resp.length > MAX_SYNC_BYTES) {
                            JSONObject slim = buildSyncPayload();
                            slim.remove("editHistory");
                            resp = sealSyncPayload(slim, curSecret, respAad).toString().getBytes(StandardCharsets.UTF_8);
                            if (resp.length > MAX_SYNC_BYTES) {
                                slim.remove("deleted");
                                resp = sealSyncPayload(slim, curSecret, respAad).toString().getBytes(StandardCharsets.UTF_8);
                            }
                        }
                        String respAuth = buildSyncAuth(curSecret, method, path, resp);
                        String hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nX-Novagram-Auth: " + respAuth + "\r\nContent-Length: " + resp.length + "\r\nConnection: close\r\n\r\n";
                        OutputStream out = sock.getOutputStream();
                        out.write(hdr.getBytes(StandardCharsets.UTF_8));
                        out.write(resp);
                        out.flush();
                    } catch (Throwable ignored) {}
                }
            } catch (Throwable e) {
                listenerStarted = false;
                FileLog.e(e);
            }
        }, "NovagramSyncListener");
        t.setDaemon(true);
        t.start();
    }

    public static void syncAllWithDesktop(String ip, int port, String secret, SyncCallback callback) {
        if (!isLocalSyncHost(ip) || port <= 0 || port > 65535 || TextUtils.isEmpty(secret)) {
            if (callback != null) callback.onError("Недопустимый адрес или пустой секрет синхронизации");
            return;
        }
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            try {
                String path = "/api/sync";
                String reqNonce = NovagramSyncCrypto.makeSyncNonce();
                byte[] reqAad = NovagramSyncCrypto.buildSyncAad("req", "POST", path, reqNonce);
                JSONObject sealedReq = sealSyncPayload(buildSyncPayload(), secret, reqAad);
                String urlStr = "http://" + ip.trim() + ":" + port + path;
                postJson(urlStr, sealedReq, secret, reqNonce, new JsonCallback() {
                    @Override
                    public void onSuccess(JSONObject response) {
                        int changes = applySyncPayload(response);
                        savePairedPeer(ip.trim(), port, secret);
                        startSyncListener();
                        if (callback != null) callback.onSuccess(changes);
                    }

                    @Override
                    public void onError(String error) {
                        if (callback != null) callback.onError(error);
                    }
                });
            } catch (Exception e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() -> {
                    if (callback != null) callback.onError(e.getMessage());
                });
            }
        });
    }

    private static void savePairedPeer(String ip, int port, String secret) {
        if (ApplicationLoader.applicationContext == null || !isLocalSyncHost(ip) || port <= 0 || port > 65535 || TextUtils.isEmpty(secret)) {
            return;
        }
        String sealedSecret = NovagramSyncCrypto.sealSecret(secret);
        if (TextUtils.isEmpty(sealedSecret)) {
            return;
        }
        ApplicationLoader.applicationContext
                .getSharedPreferences(PEER_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("ip", ip)
                .putInt("port", port)
                .putString("secret", sealedSecret)
                .apply();
    }

    /** Schedules or cancels periodic sync based on NovagramConfig.syncIntervalMinutes. */
    public static synchronized void scheduleHourlySync() {
        rescheduleSync(false);
    }

    public static synchronized void rescheduleSync(boolean forceReschedule) {
        startSyncListener();
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        try {
            JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler == null) {
                return;
            }
            if (NovagramConfig.syncIntervalMinutes <= 0) {
                scheduler.cancel(SYNC_JOB_ID);
                return;
            }
            if (forceReschedule) {
                scheduler.cancel(SYNC_JOB_ID);
            } else {
                for (JobInfo job : scheduler.getAllPendingJobs()) {
                    if (job.getId() == SYNC_JOB_ID) {
                        return;
                    }
                }
            }
            long intervalMs = Math.max(15, NovagramConfig.syncIntervalMinutes) * 60_000L;
            JobInfo job = new JobInfo.Builder(
                    SYNC_JOB_ID,
                    new ComponentName(context, NovagramSyncJob.class))
                    .setPeriodic(intervalMs)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                    .setPersisted(true)
                    .build();
            scheduler.schedule(job);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
