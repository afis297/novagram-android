package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.FilePathDatabase;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class NovagramOfflineCache {

    private static final String PREFS_NAME = "novagram_offline_cache";
    private static final String KEY_EXCLUDED_CHATS = "excluded_chats";
    private static final String KEY_ONLY_WIFI = "only_wifi";
    private static final String KEY_LOAD_PHOTOS = "load_photos";
    private static final String KEY_SYNC_PREFIX = "sync_";
    private static final String KEY_LIMIT_MESSAGES_PER_CHAT = "limit_messages_per_chat";
    private static final String KEY_LIMIT_CHAT_CACHE_MB = "limit_chat_cache_mb";
    private static final String KEY_LIMIT_TOTAL_CACHE_MB = "limit_total_cache_mb";
    private static final String KEY_PENDING_READ_PREFIX = "pending_read_";
    private static final String KEY_PENDING_UNREAD_PREFIX = "pending_unread_";
    private static final String KEY_KEEP_READ_MESSAGES = "keep_read_messages";
    private static final long SIZE_CHECK_INTERVAL_MS = 5 * 60 * 1000L;
    /** Photo paths from one download burst are coalesced into a single snapshot write. */
    private static final long PHOTO_PATH_FLUSH_DELAY_MS = 1000L;
    /** Cache-size notifications are coalesced: every snapshot write used to post one. */
    private static final long SIZE_NOTIFY_MIN_INTERVAL_MS = 30_000L;
    /** Hard cap for a single chat JSON snapshot; guards against OOM on a corrupted/huge file. */
    private static final long MAX_CHAT_FILE_BYTES = 32L * 1024 * 1024;

    /** Defaults for the user-configurable limits (kept in sync with the settings UI presets). */
    public static final int DEFAULT_MESSAGES_PER_CHAT = 500;
    public static final int DEFAULT_CHAT_CACHE_MB = 24;
    public static final int DEFAULT_TOTAL_CACHE_MB = 2048;

    public static final int MAX_MESSAGES_PER_CHAT_LOWER_BOUND = 50;
    public static final int MAX_MESSAGES_PER_CHAT_UPPER_BOUND = 20000;
    public static final int CHAT_CACHE_MB_LOWER_BOUND = 4;
    public static final int CHAT_CACHE_MB_UPPER_BOUND = 512;
    public static final int TOTAL_CACHE_MB_LOWER_BOUND = 64;
    public static final int TOTAL_CACHE_MB_UPPER_BOUND = 16384;

    public static class CachedMessage {
        public int account;
        public long dialogId;
        public int messageId;
        public long date;
        public String text;
        public long fromId;
        public boolean out;
        public String senderName;
        public String photoPath;
        public int photoW;
        public int photoH;
        public long photoVolume;
        public int photoLocal;
        public int photoDc;
        public byte[] photoReference;
        public long photoId;
        public long photoAccessHash;
        public String photoSizeType;

        public long docId;
        public long docAccessHash;
        public int docDc;
        public long docSize;
        public String docMime;
        public String docFileName;
        public String docPath;
        public byte[] docReference;
        public int docW;
        public int docH;
        public boolean isSticker;
        public boolean isGif;
        public String stickerEmoji;
        public int topicId;

        public JSONObject toJson() {
            try {
                JSONObject obj = new JSONObject();
                obj.put("account", account);
                obj.put("dialogId", dialogId);
                obj.put("messageId", messageId);
                obj.put("date", date);
                obj.put("text", text != null ? text : "");
                obj.put("fromId", fromId);
                obj.put("out", out);
                obj.put("senderName", senderName != null ? senderName : "");
                obj.put("photoPath", photoPath != null ? photoPath : "");
                obj.put("photoW", photoW);
                obj.put("photoH", photoH);
                obj.put("photoVolume", photoVolume);
                obj.put("photoLocal", photoLocal);
                obj.put("photoDc", photoDc);
                obj.put("photoRef", photoReference != null ? Base64.encodeToString(photoReference, Base64.NO_WRAP) : "");
                if (photoId != 0) obj.put("photoId", photoId);
                if (photoAccessHash != 0) obj.put("photoAccessHash", photoAccessHash);
                if (photoSizeType != null && !photoSizeType.isEmpty()) obj.put("photoSizeType", photoSizeType);
                if (docId != 0) obj.put("docId", docId);
                if (docAccessHash != 0) obj.put("docAccessHash", docAccessHash);
                if (docDc != 0) obj.put("docDc", docDc);
                if (docSize != 0) obj.put("docSize", docSize);
                if (docMime != null && !docMime.isEmpty()) obj.put("docMime", docMime);
                if (docFileName != null && !docFileName.isEmpty()) obj.put("docFileName", docFileName);
                if (docPath != null && !docPath.isEmpty()) obj.put("docPath", docPath);
                if (docReference != null) obj.put("docRef", Base64.encodeToString(docReference, Base64.NO_WRAP));
                if (docW > 0) obj.put("docW", docW);
                if (docH > 0) obj.put("docH", docH);
                if (isSticker) obj.put("isSticker", true);
                if (isGif) obj.put("isGif", true);
                if (stickerEmoji != null && !stickerEmoji.isEmpty()) obj.put("stickerEmoji", stickerEmoji);
                if (topicId != 0) obj.put("topicId", topicId);
                return obj;
            } catch (Exception e) {
                return null;
            }
        }

        public static CachedMessage fromJson(JSONObject obj) {
            if (obj == null) return null;
            CachedMessage msg = new CachedMessage();
            msg.account = obj.optInt("account", 0);
            msg.dialogId = obj.optLong("dialogId");
            msg.messageId = obj.optInt("messageId");
            msg.date = obj.optLong("date");
            msg.text = obj.optString("text");
            msg.fromId = obj.optLong("fromId", 0);
            msg.out = obj.optBoolean("out", false);
            msg.senderName = obj.optString("senderName");
            msg.photoPath = obj.optString("photoPath");
            msg.photoW = obj.optInt("photoW", 0);
            msg.photoH = obj.optInt("photoH", 0);
            msg.photoVolume = obj.optLong("photoVolume", 0);
            msg.photoLocal = obj.optInt("photoLocal", 0);
            msg.photoDc = obj.optInt("photoDc", 0);
            String ref = obj.optString("photoRef");
            if (ref != null && !ref.isEmpty()) {
                try {
                    msg.photoReference = Base64.decode(ref, Base64.NO_WRAP);
                } catch (Throwable ignored) {
                }
            }
            msg.photoId = obj.optLong("photoId", 0);
            msg.photoAccessHash = obj.optLong("photoAccessHash", 0);
            msg.photoSizeType = obj.optString("photoSizeType");
            msg.docId = obj.optLong("docId", 0);
            msg.docAccessHash = obj.optLong("docAccessHash", 0);
            msg.docDc = obj.optInt("docDc", 0);
            msg.docSize = obj.optLong("docSize", 0);
            msg.docMime = obj.optString("docMime");
            msg.docFileName = obj.optString("docFileName");
            msg.docPath = obj.optString("docPath");
            String dRef = obj.optString("docRef");
            if (dRef != null && !dRef.isEmpty()) {
                try {
                    msg.docReference = Base64.decode(dRef, Base64.NO_WRAP);
                } catch (Throwable ignored) {
                }
            }
            msg.docW = obj.optInt("docW", 0);
            msg.docH = obj.optInt("docH", 0);
            msg.isSticker = obj.optBoolean("isSticker", false);
            msg.isGif = obj.optBoolean("isGif", false);
            msg.stickerEmoji = obj.optString("stickerEmoji");
            msg.topicId = obj.optInt("topicId", 0);
            return msg;
        }
    }

    private static NovagramOfflineCache instance;

    public static synchronized NovagramOfflineCache getInstance() {
        if (instance == null) {
            instance = new NovagramOfflineCache();
        }
        return instance;
    }

    /**
     * Concurrent on purpose: isChatOptedIn() is called for every inbound message batch, and a
     * monitor-backed set made those calls queue behind the cache's heavy file operations.
     */
    private final Set<Long> excludedChats = ConcurrentHashMap.newKeySet();
    private final ExecutorService cacheExecutor = Executors.newSingleThreadExecutor();
    private volatile boolean onlyWifi = false;
    private volatile boolean loadPhotos = true;
    private volatile int limitMessagesPerChat = DEFAULT_MESSAGES_PER_CHAT;
    private volatile int limitChatCacheMb = DEFAULT_CHAT_CACHE_MB;
    private volatile int limitTotalCacheMb = DEFAULT_TOTAL_CACHE_MB;
    /** Already-read messages kept behind the unread block; 0 disables trimming completely. */
    private volatile int keepReadMessages = DEFAULT_KEEP_READ_MESSAGES;

    /**
     * Statistics scans read every chat snapshot and are only needed by an open settings screen.
     * They get their own executor so a scan never queues in front of live message caching.
     */
    private final ExecutorService statsExecutor = Executors.newSingleThreadExecutor();

    private NovagramOfflineCache() {
        loadSettings();
        // Warm the UI-facing cache size off the main thread; getCacheSizeFormattedCached() must not
        // walk the filesystem itself (that used to jank PrivacySettingsActivity).
        scheduleCacheSizeUpdate();
        // Older builds persisted decrypted secret-chat messages; drop those files once on startup.
        purgeEncryptedChatSnapshotsAsync();
    }

    /**
     * Deletes snapshots whose dialog id is a secret chat. Secret chats must never be cached on disk
     * in plaintext; this cleans up files written before the live-path guard was added.
     */
    private void purgeEncryptedChatSnapshotsAsync() {
        cacheExecutor.execute(() -> {
            try {
                File baseDir = getOfflineCacheBaseDir();
                List<File> dirs = new ArrayList<>();
                dirs.add(baseDir);
                File[] accounts = baseDir.listFiles();
                if (accounts != null) {
                    for (File d : accounts) {
                        if (d.isDirectory() && d.getName().startsWith("acc_")) {
                            dirs.add(d);
                        }
                    }
                }
                for (File dir : dirs) {
                    File[] files = dir.listFiles();
                    if (files == null) {
                        continue;
                    }
                    for (File file : files) {
                        String name = file.getName();
                        if (!file.isFile() || !name.startsWith("chat_") || !name.endsWith(".json")) {
                            continue;
                        }
                        long dialogId;
                        try {
                            dialogId = Long.parseLong(name.substring(5, name.length() - 5));
                        } catch (NumberFormatException e) {
                            continue;
                        }
                        if (DialogObject.isEncryptedDialog(dialogId)) {
                            FileLog.e("Offline cache: removing secret chat snapshot " + name);
                            safeDelete(file);
                        }
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    /**
     * Offline-cache results are reconstructed from JSON snapshots and must never be written back
     * into the main MessagesStorage database (they lack entities, reactions, replies and real
     * file locations). Callers use this marker to skip putMessages() for synthetic results.
     */
    public static class SyntheticMessages extends TLRPC.TL_messages_messages {
    }

    public static boolean isSynthetic(TLRPC.messages_Messages res) {
        return res instanceof SyntheticMessages;
    }

    private SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private void loadSettings() {
        SharedPreferences prefs = getPrefs();
        onlyWifi = prefs.getBoolean(KEY_ONLY_WIFI, false);
        loadPhotos = prefs.getBoolean(KEY_LOAD_PHOTOS, true);
        limitMessagesPerChat = clampInt(
                prefs.getInt(KEY_LIMIT_MESSAGES_PER_CHAT, DEFAULT_MESSAGES_PER_CHAT),
                MAX_MESSAGES_PER_CHAT_LOWER_BOUND,
                MAX_MESSAGES_PER_CHAT_UPPER_BOUND);
        limitChatCacheMb = clampInt(
                prefs.getInt(KEY_LIMIT_CHAT_CACHE_MB, DEFAULT_CHAT_CACHE_MB),
                CHAT_CACHE_MB_LOWER_BOUND,
                CHAT_CACHE_MB_UPPER_BOUND);
        limitTotalCacheMb = clampInt(
                prefs.getInt(KEY_LIMIT_TOTAL_CACHE_MB, DEFAULT_TOTAL_CACHE_MB),
                TOTAL_CACHE_MB_LOWER_BOUND,
                TOTAL_CACHE_MB_UPPER_BOUND);
        keepReadMessages = clampInt(
                prefs.getInt(KEY_KEEP_READ_MESSAGES, keepReadMessages),
                0,
                KEEP_READ_MESSAGES_UPPER_BOUND);
        Set<String> exSet = prefs.getStringSet(KEY_EXCLUDED_CHATS, null);
        excludedChats.clear();
        if (exSet != null) {
            for (String s : exSet) {
                try {
                    excludedChats.add(Long.parseLong(s));
                } catch (Exception ignored) {}
            }
        }
    }

    private synchronized void saveSettings() {
        Set<String> exSet = new HashSet<>();
        for (Long id : excludedChats) {
            exSet.add(String.valueOf(id));
        }
        getPrefs().edit()
                .putStringSet(KEY_EXCLUDED_CHATS, exSet)
                .putBoolean(KEY_ONLY_WIFI, onlyWifi)
                .putBoolean(KEY_LOAD_PHOTOS, loadPhotos)
                .putInt(KEY_LIMIT_MESSAGES_PER_CHAT, limitMessagesPerChat)
                .putInt(KEY_LIMIT_CHAT_CACHE_MB, limitChatCacheMb)
                .putInt(KEY_LIMIT_TOTAL_CACHE_MB, limitTotalCacheMb)
                .putInt(KEY_KEEP_READ_MESSAGES, keepReadMessages)
                .apply();
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public int getLimitMessagesPerChat() {
        return limitMessagesPerChat;
    }

    /**
     * Sets how many messages are kept per chat. The new limit is applied to the already cached
     * snapshots right away, otherwise a lowered limit would only take effect after new traffic.
     */
    public void setLimitMessagesPerChat(int value) {
        limitMessagesPerChat = clampInt(value, MAX_MESSAGES_PER_CHAT_LOWER_BOUND, MAX_MESSAGES_PER_CHAT_UPPER_BOUND);
        saveSettings();
        trimAllChatsToMessageLimit();
    }

    public int getLimitChatCacheMb() {
        return limitChatCacheMb;
    }

    public void setLimitChatCacheMb(int value) {
        limitChatCacheMb = clampInt(value, CHAT_CACHE_MB_LOWER_BOUND, CHAT_CACHE_MB_UPPER_BOUND);
        saveSettings();
        enforceChatCacheLimits();
        // Pruning walks the cache tree, so it must not run on the caller's (UI) thread.
        cacheExecutor.execute(this::checkCacheSizeLimit);
    }

    public int getLimitTotalCacheMb() {
        return limitTotalCacheMb;
    }

    public void setLimitTotalCacheMb(int value) {
        limitTotalCacheMb = clampInt(value, TOTAL_CACHE_MB_LOWER_BOUND, TOTAL_CACHE_MB_UPPER_BOUND);
        saveSettings();
        // Force a check: dropping the limit must prune immediately, not after the throttle window.
        cacheExecutor.execute(() -> {
            lastSizeCheckTime = 0;
            checkCacheSizeLimit();
        });
    }

    private long getChatCacheLimitBytes() {
        return limitChatCacheMb * 1024L * 1024L;
    }

    private long getTotalCacheLimitBytes() {
        return limitTotalCacheMb * 1024L * 1024L;
    }

    /** Re-applies {@link #limitMessagesPerChat} to every cached chat file on the cache executor. */
    private void trimAllChatsToMessageLimit() {
        cacheExecutor.execute(() -> {
            try {
                for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                    File dir = new File(getOfflineCacheBaseDir(), "acc_" + account);
                    File[] files = dir.listFiles();
                    if (files == null) {
                        continue;
                    }
                    for (File file : files) {
                        if (!file.isFile() || !file.getName().startsWith("chat_") || !file.getName().endsWith(".json")) {
                            continue;
                        }
                        long dialogId;
                        try {
                            dialogId = Long.parseLong(file.getName().substring(5, file.getName().length() - 5));
                        } catch (NumberFormatException e) {
                            continue;
                        }
                        trimChatFile(account, dialogId, file);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            scheduleCacheSizeUpdate();
        });
    }

    private synchronized void trimChatFile(int account, long dialogId, File file) {
        try {
            if (file.length() <= 2) {
                return;
            }
            String jsonStr = readFileUtf8(file);
            if (jsonStr == null || jsonStr.isEmpty()) {
                return;
            }
            JSONArray arr = new JSONArray(jsonStr);
            if (arr.length() <= limitMessagesPerChat) {
                return;
            }
            List<CachedMessage> list = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                CachedMessage msg = CachedMessage.fromJson(arr.optJSONObject(i));
                if (msg != null) {
                    list.add(msg);
                }
            }
            writeChatMessages(account, dialogId, list);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /**
     * Deletes the oldest chat snapshots until every single chat fits {@link #limitChatCacheMb}.
     * Only whole snapshots are removed: truncating half a JSON file would corrupt it.
     */
    private void enforceChatCacheLimits() {
        cacheExecutor.execute(() -> {
            try {
                long perChatLimit = getChatCacheLimitBytes();
                List<File> oversized = new ArrayList<>();
                File baseDir = getOfflineCacheBaseDir();
                collectAllFiles(baseDir, oversized);
                for (File file : oversized) {
                    if (file.length() <= perChatLimit) {
                        continue;
                    }
                    if (!deleteLargestChatMessages(file, perChatLimit)) {
                        safeDelete(file);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            scheduleCacheSizeUpdate();
        });
    }

    /**
     * Shrinks an oversized chat snapshot by dropping its oldest messages. Returns false when the
     * file could not be rewritten (caller then deletes it).
     */
    private synchronized boolean deleteLargestChatMessages(File file, long limitBytes) {
        try {
            String name = file.getName();
            if (!name.startsWith("chat_") || !name.endsWith(".json")) {
                return false;
            }
            File parent = file.getParentFile();
            if (parent == null || !parent.getName().startsWith("acc_")) {
                return false;
            }
            int account;
            long dialogId;
            try {
                account = Integer.parseInt(parent.getName().substring(4));
                dialogId = Long.parseLong(name.substring(5, name.length() - 5));
            } catch (NumberFormatException e) {
                return false;
            }
            String jsonStr = readFileUtf8(file);
            if (jsonStr == null || jsonStr.isEmpty()) {
                return false;
            }
            JSONArray arr = new JSONArray(jsonStr);
            List<CachedMessage> list = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                CachedMessage msg = CachedMessage.fromJson(arr.optJSONObject(i));
                if (msg != null) {
                    list.add(msg);
                }
            }
            Collections.sort(list, (a, b) -> Integer.compare(b.messageId, a.messageId));
            long approxPerMessage = list.isEmpty() ? 0 : file.length() / Math.max(1, list.size());
            if (approxPerMessage <= 0) {
                return false;
            }
            int keep = (int) Math.max(1, Math.min(list.size(), limitBytes / approxPerMessage));
            if (keep >= list.size()) {
                return true;
            }
            writeChatMessages(account, dialogId, new ArrayList<>(list.subList(0, keep)));
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    private File getOfflineCacheBaseDir() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "owp_offline_cache");
    }

    public boolean isChatOptedIn(long dialogId) {
        return !excludedChats.contains(dialogId);
    }

    /**
     * Copy of the exclusion set, for callers that must not hold this cache's monitor. The backing
     * set is already concurrent, so this must NOT be synchronized: taking the cache monitor here
     * made the stats scan wait behind a 200ms snapshot write on every refresh.
     */
    private Set<Long> snapshotExcludedChats() {
        return new HashSet<>(excludedChats);
    }

    public synchronized void setChatOptedIn(long dialogId, boolean enabled) {
        if (enabled) {
            excludedChats.remove(dialogId);
        } else {
            excludedChats.add(dialogId);
            deleteChatCache(dialogId);
        }
        saveSettings();
    }

    public int getLastSyncedMessageId(int account, long dialogId) {
        return getPrefs().getInt(KEY_SYNC_PREFIX + account + "_" + dialogId, 0);
    }

    public void setLastSyncedMessageId(int account, long dialogId, int msgId) {
        if (msgId <= 0) return;
        String key = KEY_SYNC_PREFIX + account + "_" + dialogId;
        int current = getPrefs().getInt(key, 0);
        if (msgId > current) {
            getPrefs().edit().putInt(key, msgId).apply();
        }
    }

    /**
     * These getters are polled from preloading/network paths on every batch. They used to be
     * synchronized on the cache monitor, so a getter call had to wait behind a full snapshot
     * parse/write ("Long monitor contention ... in isOnlyWifi() for 343ms" in logcat).
     */
    public boolean isOnlyWifi() {
        return onlyWifi;
    }

    public void setOnlyWifi(boolean onlyWifi) {
        this.onlyWifi = onlyWifi;
        saveSettings();
    }

    public boolean isLoadPhotos() {
        return loadPhotos;
    }

    public void setLoadPhotos(boolean loadPhotos) {
        this.loadPhotos = loadPhotos;
        saveSettings();
    }

    private File getAccountCacheDir(int account) {
        File baseDir = new File(ApplicationLoader.applicationContext.getFilesDir(), "owp_offline_cache");
        File dir = new File(baseDir, "acc_" + account);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private File getChatFile(int account, long dialogId) {
        return new File(getAccountCacheDir(account), "chat_" + dialogId + ".json");
    }

    private File getLegacyChatFile(long dialogId) {
        File baseDir = new File(ApplicationLoader.applicationContext.getFilesDir(), "owp_offline_cache");
        return new File(baseDir, "chat_" + dialogId + ".json");
    }

    public void onNewMessage(MessageObject message) {
        if (message == null || message.messageOwner == null) return;
        onNewMessages(Collections.singletonList(message));
    }

    public void onNewMessages(List<MessageObject> messages) {
        if (messages == null || messages.isEmpty()) return;
        final List<MessageObject> copy = new ArrayList<>(messages);
        cacheExecutor.execute(() -> {
            Map<Long, List<CachedMessage>> perDialog = new HashMap<>();
            Map<Long, Integer> dialogAccount = new HashMap<>();
            boolean shouldLoadPhotos = isLoadPhotos();

            for (MessageObject message : copy) {
                if (message == null || message.messageOwner == null || message.getId() <= 0) continue;
                long dialogId = message.getDialogId();
                if (dialogId == 0 || !isChatOptedIn(dialogId)
                        || DialogObject.isEncryptedDialog(dialogId)) {
                    // Secret chats are end-to-end encrypted on purpose; writing their decrypted text
                    // into a plaintext JSON file would defeat that. The preloader already skips them,
                    // this guard covers the live onNewMessages() path.
                    continue;
                }

                CachedMessage cm = new CachedMessage();
                cm.account = message.currentAccount;
                cm.dialogId = dialogId;
                cm.messageId = message.getId();
                cm.date = message.messageOwner.date;
                cm.text = message.messageText != null ? message.messageText.toString() : "";
                cm.out = message.isOut();
                cm.fromId = message.messageOwner.from_id != null
                        ? MessageObject.getPeerId(message.messageOwner.from_id)
                        : (cm.out ? UserConfig.getInstance(message.currentAccount).getClientUserId() : (dialogId > 0 ? dialogId : 0));
                if (dialogId < 0 && ChatObject.isForum(MessagesController.getInstance(message.currentAccount).getChat(-dialogId))) {
                    cm.topicId = (int) MessageObject.getTopicId(message.currentAccount, message.messageOwner, true);
                }
                cm.senderName = resolveSenderName(message);

                if (message.messageOwner.media != null && !message.isVideo()) {
                    try {
                        TLRPC.Photo photo = null;
                        if (message.messageOwner.media.photo != null) {
                            photo = message.messageOwner.media.photo;
                        } else if (message.messageOwner.media.webpage != null && message.messageOwner.media.webpage.photo != null) {
                            photo = message.messageOwner.media.webpage.photo;
                        }
                        if (photo != null) {
                            cm.photoId = photo.id;
                            cm.photoAccessHash = photo.access_hash;
                            cm.photoDc = photo.dc_id;
                            if (photo.file_reference != null) {
                                cm.photoReference = photo.file_reference;
                            }
                            TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize());
                            if (photoSize != null) {
                                cm.photoSizeType = photoSize.type;
                                if (photoSize.w > 0 && photoSize.h > 0) {
                                    cm.photoW = photoSize.w;
                                    cm.photoH = photoSize.h;
                                }
                                fillPhotoMeta(cm, photoSize);
                            }
                            File photoFile = FileLoader.getInstance(message.currentAccount).getPathToMessage(message.messageOwner);
                            if ((photoFile == null || !photoFile.exists()) && photoSize != null) {
                                photoFile = FileLoader.getInstance(message.currentAccount).getPathToAttach(photoSize, true);
                            }
                            if (photoFile != null && photoFile.exists() && photoFile.length() > 0) {
                                cm.photoPath = photoFile.getAbsolutePath();
                            } else if (shouldLoadPhotos && photoSize != null) {
                                ImageLocation imageLocation = ImageLocation.getForPhoto(photoSize, photo);
                                if (imageLocation != null) {
                                    NovagramOfflinePreloader.getInstance().trackMediaDownload(
                                            message.currentAccount, dialogId, message.getId(),
                                            FileLoader.getAttachFileName(photoSize),
                                            imageLocation.getKey(message, null, false),
                                            false, cm.photoW, cm.photoH);
                                }
                                FileLoader.getInstance(message.currentAccount).loadFile(imageLocation, message, null, FileLoader.PRIORITY_LOW, 1);
                            }
                        } else if (message.messageOwner.media.document != null) {
                            TLRPC.Document doc = message.messageOwner.media.document;
                            boolean isSticker = MessageObject.isStickerDocument(doc) || MessageObject.isAnimatedStickerDocument(doc, true);
                            boolean isGif = MessageObject.isGifDocument(doc);
                            if (isSticker || isGif) {
                                cm.isSticker = isSticker;
                                cm.isGif = isGif;
                                cm.docId = doc.id;
                                cm.docAccessHash = doc.access_hash;
                                cm.docDc = doc.dc_id;
                                cm.docSize = doc.size;
                                cm.docMime = doc.mime_type;
                                cm.docFileName = FileLoader.getAttachFileName(doc);
                                if (doc.file_reference != null) {
                                    cm.docReference = doc.file_reference;
                                }
                                for (int ai = 0; ai < doc.attributes.size(); ai++) {
                                    TLRPC.DocumentAttribute attr = doc.attributes.get(ai);
                                    if (attr instanceof TLRPC.TL_documentAttributeImageSize || attr instanceof TLRPC.TL_documentAttributeVideo) {
                                        if (attr.w > 0 && attr.h > 0) {
                                            cm.docW = attr.w;
                                            cm.docH = attr.h;
                                        }
                                    } else if (attr instanceof TLRPC.TL_documentAttributeSticker && attr.alt != null) {
                                        cm.stickerEmoji = attr.alt;
                                    }
                                }
                                File docFile = FileLoader.getInstance(message.currentAccount).getPathToMessage(message.messageOwner);
                                if ((docFile == null || !docFile.exists())) {
                                    docFile = FileLoader.getInstance(message.currentAccount).getPathToAttach(doc, true);
                                }
                                if (docFile != null && docFile.exists() && docFile.length() > 0) {
                                    cm.docPath = docFile.getAbsolutePath();
                                } else if (shouldLoadPhotos) {
                                    NovagramOfflinePreloader.getInstance().trackMediaDownload(
                                            message.currentAccount, dialogId, message.getId(),
                                            FileLoader.getAttachFileName(doc), null, true, cm.docW, cm.docH);
                                    FileLoader.getInstance(message.currentAccount).loadFile(doc, message, FileLoader.PRIORITY_LOW, 1);
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                }

                List<CachedMessage> list = perDialog.get(dialogId);
                if (list == null) {
                    list = new ArrayList<>();
                    perDialog.put(dialogId, list);
                    dialogAccount.put(dialogId, message.currentAccount);
                }
                list.add(cm);
            }

            for (Map.Entry<Long, List<CachedMessage>> entry : perDialog.entrySet()) {
                long dId = entry.getKey();
                int acc = dialogAccount.get(dId);
                saveMessages(acc, dId, entry.getValue());
                // Deliberately no setLastSyncedMessageId() here. lastSyncedMessageId is the history
                // watermark owned by the preloader/background sync (it records "history contiguously
                // cached below this id"). Bumping it from a single live update made runBackgroundSync
                // treat the chat as fully synced once one new message arrived (lastSynced >=
                // top_message), so the actual history was never downloaded and offline opening of
                // that chat showed only newer messages.
            }
        });
    }

    /**
     * Display name of the message author, stored next to the sender id.
     *
     * <p>Offline snapshots are read on a cold start, when MessagesController's in-memory user map is
     * still empty (it is filled from the dialog list / getUsers reply, both of which need a network
     * round trip). ChatMessageCell resolves the bubble name through
     * MessagesController.getUser(fromId) and falls back to the literal "DELETED" when the lookup
     * misses, so every message in an offline history was rendered as "DELETED" although the chat
     * list still showed the real peer name. Persisting the formatted name lets the offline path
     * rebuild a placeholder sender with the correct title.
     */
    private static String resolveSenderName(MessageObject message) {
        if (message == null || message.messageOwner == null) {
            return "";
        }
        if (message.messageOwner.post_author != null && !message.messageOwner.post_author.isEmpty()) {
            return message.messageOwner.post_author;
        }
        long fromId = MessageObject.getPeerId(message.messageOwner.from_id);
        if (fromId == 0) {
            // Private chat: the peer is the author of the incoming message.
            fromId = message.getDialogId();
        }
        if (fromId > 0) {
            try {
                TLRPC.User user = MessagesController.getInstance(message.currentAccount).getUser(fromId);
                if (user != null && !UserObject.isDeleted(user)) {
                    String name = UserObject.getUserName(user);
                    if (name != null && !name.isEmpty()) {
                        return name;
                    }
                }
            } catch (Throwable ignored) {
            }
        } else if (fromId < 0) {
            try {
                TLRPC.Chat chat = MessagesController.getInstance(message.currentAccount).getChat(-fromId);
                if (chat != null && chat.title != null) {
                    return chat.title;
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    /** Remembers everything needed to rebuild the photo location without the original messages. */
    private static void fillPhotoMeta(CachedMessage cm, TLRPC.PhotoSize photoSize) {
        if (cm == null || photoSize == null || photoSize.location == null) {
            return;
        }
        cm.photoVolume = photoSize.location.volume_id;
        cm.photoLocal = photoSize.location.local_id;
        cm.photoDc = photoSize.location.dc_id;
        if (photoSize.location.file_reference != null) {
            cm.photoReference = photoSize.location.file_reference;
        }
        if (cm.photoW <= 0) {
            cm.photoW = photoSize.w;
        }
        if (cm.photoH <= 0) {
            cm.photoH = photoSize.h;
        }
    }

    public synchronized void saveMessages(int account, long dialogId, List<CachedMessage> newMessages) {
        if (newMessages == null || newMessages.isEmpty()) return;
        List<CachedMessage> list = getCachedMessages(account, dialogId);
        Map<Integer, Integer> existingIndices = new HashMap<>();
        for (int i = 0; i < list.size(); i++) {
            existingIndices.put(list.get(i).messageId, i);
        }
        for (CachedMessage cm : newMessages) {
            Integer idx = existingIndices.get(cm.messageId);
            if (idx != null) {
                list.set(idx, cm);
            } else {
                list.add(cm);
                existingIndices.put(cm.messageId, list.size() - 1);
            }
        }
        writeChatMessages(account, dialogId, list);
        checkCacheSizeLimit();
    }

    /**
     * Last parsed snapshot, keyed by file path + length/lastModified. Re-parsing the whole JSON on
     * every scrolled page was the main offline-loading cost; one chat (the one being read) is
     * enough, and it is replaced as soon as another chat is opened or the file is rewritten.
     */
    private String snapshotCacheKey;
    private List<CachedMessage> snapshotCacheList;

    private void invalidateSnapshotCache() {
        snapshotCacheKey = null;
        snapshotCacheList = null;
    }

    /**
     * Registers cached media files in FilePathDatabase under the exact keys FileLoader uses when it
     * renders a MessageObject. The preloader downloads photos with cache type CACHE and does not
     * create an IMAGE path record, so SQLite rows (which are also shown offline) could not find the
     * already downloaded file and rendered a "download" placeholder. Registering the real location
     * (volume/local + dc) pointing at the cached file fixes both SQLite and JSON pages.
     */
    private void registerCachedMediaPaths(int account, List<CachedMessage> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        try {
            FilePathDatabase db = FileLoader.getInstance(account).getFileDatabase();
            boolean any = false;
            for (int i = 0; i < list.size(); i++) {
                CachedMessage cm = list.get(i);
                if (cm.photoPath != null && !cm.photoPath.isEmpty() && cm.photoVolume != 0 && cm.photoLocal != 0) {
                    if (new File(cm.photoPath).exists()) {
                        // FileLoader.getPathToAttach(PhotoSize) builds the lookup key from
                        // photoSize.location.dc_id, which is 0 for normal photos and may be non-zero
                        // for SQLite rows. Register both variants so either lookup finds the file.
                        int localDc = cm.photoLocal << 16;
                        db.putPathKeep(cm.photoVolume, localDc, FileLoader.MEDIA_DIR_IMAGE, FilePathDatabase.FLAG_LOCALLY_CREATED, cm.photoPath);
                        if (cm.photoDc != 0) {
                            db.putPathKeep(cm.photoVolume, cm.photoDc + (cm.photoLocal << 16), FileLoader.MEDIA_DIR_IMAGE, FilePathDatabase.FLAG_LOCALLY_CREATED, cm.photoPath);
                        }
                        any = true;
                    }
                }
                if (cm.docPath != null && !cm.docPath.isEmpty() && cm.docId != 0) {
                    if (new File(cm.docPath).exists()) {
                        int type = (cm.docMime != null && cm.docMime.startsWith("video/")) ? FileLoader.MEDIA_DIR_VIDEO : FileLoader.MEDIA_DIR_DOCUMENT;
                        db.putPathKeep(cm.docId, cm.docDc, type, FilePathDatabase.FLAG_LOCALLY_CREATED, cm.docPath);
                        any = true;
                    }
                }
            }
            if (any) {
                db.flushWrites();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private final Set<String> mediaRegisteredChats = ConcurrentHashMap.newKeySet();

    /** One-shot registration for a chat, called when an opted-in chat is opened while offline. */
    public void ensureMediaPathsRegistered(int account, long dialogId) {
        String key = account + "_" + dialogId;
        if (!mediaRegisteredChats.add(key)) {
            return;
        }
        try {
            registerCachedMediaPaths(account, getCachedMessages(account, dialogId));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public synchronized List<CachedMessage> getCachedMessages(int account, long dialogId) {
        File file = getChatFile(account, dialogId);
        if (!file.exists()) {
            File legacy = getLegacyChatFile(dialogId);
            if (legacy.exists()) {
                file = legacy;
            } else {
                return new ArrayList<>();
            }
        }
        if (file.length() > MAX_CHAT_FILE_BYTES) {
            // A snapshot over the hard cap can never be read back; drop it so the next sync rewrites
            // a clean, size-capped file instead of showing an empty chat forever.
            FileLog.e("Offline cache: dropping oversized snapshot " + file.getName() + " (" + file.length() + " bytes)");
            safeDelete(file);
            invalidateSnapshotCache();
            return new ArrayList<>();
        }
        String cacheKey = file.getAbsolutePath() + ":" + file.length() + ":" + file.lastModified();
        if (cacheKey.equals(snapshotCacheKey) && snapshotCacheList != null) {
            return new ArrayList<>(snapshotCacheList);
        }
        List<CachedMessage> list = new ArrayList<>();
        String jsonStr = readFileUtf8(file);
        if (jsonStr == null || jsonStr.isEmpty()) {
            return list;
        }
        try {
            JSONArray arr = new JSONArray(jsonStr);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                CachedMessage msg = CachedMessage.fromJson(obj);
                if (msg != null) {
                    list.add(msg);
                }
            }
            snapshotCacheKey = cacheKey;
            snapshotCacheList = list;
            registerCachedMediaPaths(account, list);
        } catch (Throwable e) {
            // A truncated/corrupted chat file must not break message loading: drop it so the next
            // save rewrites a clean snapshot.
            FileLog.e(e);
            safeDelete(file);
            invalidateSnapshotCache();
            return new ArrayList<>();
        }
        return new ArrayList<>(list);
    }

    /**
     * Records the on-disk path of a photo that finished downloading after the snapshot was written.
     * The preloader queues photo downloads asynchronously, so the file usually does not exist yet
     * when the message is stored; without this the snapshot keeps an empty photoPath forever.
     *
     * <p>Downloads are queued in bursts (hundreds of photos per chat), and every fileLoaded used to
     * re-read and rewrite the whole chat JSON with an fsync -- the single biggest CPU and disk
     * drain in the offline cache. Paths are now collected per chat and flushed once a second, so a
     * burst of N photos costs one snapshot write instead of N.
     */
    public void updatePhotoPathAsync(int account, long dialogId, int messageId, String path, int w, int h) {
        updateMediaPathAsync(account, dialogId, messageId, path, w, h, 0);
    }

    public void updateDocPathAsync(int account, long dialogId, int messageId, String path, int w, int h) {
        updateMediaPathAsync(account, dialogId, messageId, path, w, h, 1);
    }

    private void updateMediaPathAsync(int account, long dialogId, int messageId, String path, int w, int h, int isDoc) {
        if (path == null || path.isEmpty() || messageId <= 0) {
            return;
        }
        String chatKey = account + "_" + dialogId;
        // Key includes the message id so two messages sharing one downloaded file both get patched.
        // value: {messageId, w, h, isDoc}; the real path is the part after the first '|'.
        pendingPhotoPaths.computeIfAbsent(chatKey, k -> new ConcurrentHashMap<>())
                .put(messageId + "|" + path, new int[]{messageId, w, h, isDoc});
        schedulePhotoPathFlush();
    }

    /** chatKey -> (photo path -> {messageId, w, h}) waiting to be written into a snapshot. */
    private final Map<String, Map<String, int[]>> pendingPhotoPaths = new ConcurrentHashMap<>();
    /** Retry counter per photo path, so an orphaned entry cannot retry forever. */
    private final Map<String, Integer> photoPathAttempts = new ConcurrentHashMap<>();
    private static final int MAX_PHOTO_PATH_ATTEMPTS = 5;
    private final AtomicBoolean photoFlushScheduled = new AtomicBoolean(false);
    /**
     * Own scheduler: the flush waits PHOTO_PATH_FLUSH_DELAY_MS, and sleeping on cacheExecutor would
     * stall live message caching for the whole delay.
     */
    private final ScheduledExecutorService photoFlushScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "novagram-photo-flush");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private void schedulePhotoPathFlush() {
        if (!photoFlushScheduled.compareAndSet(false, true)) {
            return;
        }
        photoFlushScheduler.schedule(() -> {
            photoFlushScheduled.set(false);
            cacheExecutor.execute(this::flushPhotoPaths);
        }, PHOTO_PATH_FLUSH_DELAY_MS, TimeUnit.MILLISECONDS);
    }

    /** Writes every queued photo path with one snapshot rewrite per chat. */
    private void flushPhotoPaths() {
        if (pendingPhotoPaths.isEmpty()) {
            return;
        }
        List<String> chatKeys = new ArrayList<>(pendingPhotoPaths.keySet());
        boolean retryNeeded = false;
        for (String chatKey : chatKeys) {
            Map<String, int[]> updates = pendingPhotoPaths.remove(chatKey);
            if (updates == null || updates.isEmpty()) {
                continue;
            }
            int separator = chatKey.indexOf('_');
            if (separator <= 0) {
                continue;
            }
            int account;
            long dialogId;
            try {
                account = Integer.parseInt(chatKey.substring(0, separator));
                dialogId = Long.parseLong(chatKey.substring(separator + 1));
            } catch (NumberFormatException e) {
                continue;
            }
            Set<String> written = applyPhotoPaths(account, dialogId, updates);
            if (written.size() == updates.size()) {
                continue;
            }
            // The snapshot did not contain these messages yet (the preloader writes its batch after
            // queueing the downloads). Keep them for a later pass instead of losing the path.
            Map<String, int[]> leftover = new HashMap<>();
            for (Map.Entry<String, int[]> entry : updates.entrySet()) {
                if (written.contains(entry.getKey())) {
                    continue;
                }
                int attempts = photoPathAttempts.merge(entry.getKey(), 1, Integer::sum);
                if (attempts > MAX_PHOTO_PATH_ATTEMPTS) {
                    photoPathAttempts.remove(entry.getKey());
                    continue;
                }
                leftover.put(entry.getKey(), entry.getValue());
            }
            if (!leftover.isEmpty()) {
                pendingPhotoPaths.computeIfAbsent(chatKey, k -> new ConcurrentHashMap<>())
                        .putAll(leftover);
                retryNeeded = true;
            }
        }
        if (retryNeeded) {
            schedulePhotoPathFlush();
        }
    }

    /** Returns the photo paths that were actually written into the snapshot. */
    private synchronized Set<String> applyPhotoPaths(int account, long dialogId, Map<String, int[]> updates) {
        Set<String> written = new HashSet<>();
        List<CachedMessage> list = getCachedMessages(account, dialogId);
        if (list.isEmpty()) {
            return written;
        }
        Map<Integer, int[]> byMessageId = new HashMap<>();
        Map<Integer, String> pathByMessageId = new HashMap<>();
        Map<Integer, String> keyByMessageId = new HashMap<>();
        for (Map.Entry<String, int[]> entry : updates.entrySet()) {
            int[] info = entry.getValue();
            if (info == null) {
                continue;
            }
            String key = entry.getKey();
            int bar = key.indexOf('|');
            String path = bar >= 0 ? key.substring(bar + 1) : key;
            byMessageId.put(info[0], info);
            pathByMessageId.put(info[0], path);
            keyByMessageId.put(info[0], key);
        }
        boolean changed = false;
        for (int i = 0; i < list.size(); i++) {
            CachedMessage cm = list.get(i);
            String path = pathByMessageId.get(cm.messageId);
            if (path == null) {
                continue;
            }
            String writtenKey = keyByMessageId.get(cm.messageId);
            written.add(writtenKey != null ? writtenKey : path);
            int[] info = byMessageId.get(cm.messageId);
            boolean isDoc = info != null && info.length > 3 && info[3] == 1;
            if (isDoc) {
                if (path.equals(cm.docPath)) {
                    continue;
                }
                cm.docPath = path;
                if (cm.docW <= 0) cm.docW = info[1];
                if (cm.docH <= 0) cm.docH = info[2];
            } else {
                if (path.equals(cm.photoPath)) {
                    continue;
                }
                cm.photoPath = path;
                if (info != null) {
                    if (cm.photoW <= 0) cm.photoW = info[1];
                    if (cm.photoH <= 0) cm.photoH = info[2];
                }
            }
            changed = true;
        }
        if (changed) {
            writeChatMessages(account, dialogId, list);
            registerCachedMediaPaths(account, list);
        }
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("NovagramOffline: applyMediaPaths dialog=" + dialogId + " updates=" + updates.size() + " written=" + written.size());
        }
        return written;
    }

    /**
     * Drops cached messages that are already read and older than the read tail. The cache used to
     * grow to the full per-chat limit regardless of the read marker, so a chat with 600 unread ended
     * up holding 10000 messages (the reported "600 unread but 10000 loaded").
     *
     * @param readInboxMaxId first-read boundary from the dialog; messages above it are unread.
     * @return true when the snapshot was rewritten.
     */
    public synchronized boolean trimReadTail(int account, long dialogId, int readInboxMaxId, int readTailMessages) {
        if (readInboxMaxId <= 0 || readTailMessages <= 0) {
            return false;
        }
        List<CachedMessage> list = getCachedMessages(account, dialogId);
        if (list.isEmpty()) {
            return false;
        }
        Collections.sort(list, (a, b) -> Integer.compare(b.messageId, a.messageId));
        int keep = 0;
        int readKept = 0;
        for (int i = 0; i < list.size(); i++) {
            CachedMessage cm = list.get(i);
            if (cm.messageId > readInboxMaxId) {
                // Unread: always kept.
                keep = i + 1;
                continue;
            }
            if (readKept >= readTailMessages) {
                // Everything from here down is read and beyond the tail: cut.
                break;
            }
            readKept++;
            keep = i + 1;
        }
        if (keep >= list.size()) {
            return false;
        }
        writeChatMessages(account, dialogId, new ArrayList<>(list.subList(0, keep)));
        return true;
    }

    /**
     * Fills in senderName for snapshots written before the name was persisted. They were produced by
     * an older build and stay nameless forever otherwise, which is exactly the "every author is
     * DELETED" symptom. Runs on the cache executor because every file is rewritten once.
     */
    public void backfillSenderNamesAsync(int account) {
        cacheExecutor.execute(() -> {
            try {
                File dir = new File(getOfflineCacheBaseDir(), "acc_" + account);
                File[] files = dir.listFiles();
                if (files == null) {
                    return;
                }
                MessagesController controller = MessagesController.getInstance(account);
                for (File file : files) {
                    String name = file.getName();
                    if (!name.startsWith("chat_") || !name.endsWith(".json")) {
                        continue;
                    }
                    long dialogId;
                    try {
                        dialogId = Long.parseLong(name.substring(5, name.length() - 5));
                    } catch (NumberFormatException e) {
                        continue;
                    }
                    List<CachedMessage> list = getCachedMessages(account, dialogId);
                    if (list.isEmpty()) {
                        continue;
                    }
                    boolean changed = false;
                    for (int i = 0; i < list.size(); i++) {
                        CachedMessage cm = list.get(i);
                        if (cm == null || cm.senderName != null && !cm.senderName.isEmpty() || cm.fromId == 0) {
                            continue;
                        }
                        // Peer name resolves both the chat peer and every other user; the in-memory
                        // dictionary is warm here because this runs on reconnect, after the
                        // dialog list and getUsers replies have been applied.
                        String resolved = controller.getPeerName(cm.fromId);
                        if (resolved != null && !resolved.isEmpty() && !"DELETED".equals(resolved)) {
                            cm.senderName = resolved;
                            changed = true;
                        }
                    }
                    if (changed) {
                        writeChatMessages(account, dialogId, list);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    /** Applies {@link #trimReadTail} to every cached chat on the cache executor. */
    public void trimReadTailsAsync(int account) {
        cacheExecutor.execute(() -> {
            try {
                MessagesController controller = MessagesController.getInstance(account);
                File dir = new File(getOfflineCacheBaseDir(), "acc_" + account);
                File[] files = dir.listFiles();
                if (files == null) {
                    return;
                }
                for (File file : files) {
                    String name = file.getName();
                    if (!name.startsWith("chat_") || !name.endsWith(".json")) {
                        continue;
                    }
                    long dialogId;
                    try {
                        dialogId = Long.parseLong(name.substring(5, name.length() - 5));
                    } catch (NumberFormatException e) {
                        continue;
                    }
                    TLRPC.Dialog dialog = controller.dialogs_dict.get(dialogId);
                    if (dialog == null) {
                        continue;
                    }
                    Integer cachedReadMax = controller.dialogs_read_inbox_max.get(dialogId);
                    int readMax = Math.max(dialog.read_inbox_max_id, cachedReadMax != null ? cachedReadMax : 0);
                    trimReadTail(account, dialogId, readMax, keepReadMessages);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            scheduleCacheSizeUpdate();
        });
    }

    /**
     * Same as {@link #trimReadTailsAsync}, but skips chats whose read marker has not moved since the
     * last pass. Background sync runs this every cycle and the scan re-read (and often rewrote)
     * every snapshot in the cache, which is pure disk and CPU churn when nothing was read.
     */
    public void trimReadTailsThrottled(int account) {
        long now = System.currentTimeMillis();
        Long last = lastTrimRunTime.get(account);
        if (last != null && now - last < TRIM_READ_TAILS_INTERVAL_MS) {
            return;
        }
        lastTrimRunTime.put(account, now);
        cacheExecutor.execute(() -> {
            try {
                MessagesController controller = MessagesController.getInstance(account);
                File dir = new File(getOfflineCacheBaseDir(), "acc_" + account);
                File[] files = dir.listFiles();
                if (files == null) {
                    return;
                }
                for (File file : files) {
                    String name = file.getName();
                    if (!name.startsWith("chat_") || !name.endsWith(".json")) {
                        continue;
                    }
                    long dialogId;
                    try {
                        dialogId = Long.parseLong(name.substring(5, name.length() - 5));
                    } catch (NumberFormatException e) {
                        continue;
                    }
                    TLRPC.Dialog dialog = controller.dialogs_dict.get(dialogId);
                    if (dialog == null) {
                        continue;
                    }
                    Integer cachedReadMax = controller.dialogs_read_inbox_max.get(dialogId);
                    int readMax = Math.max(dialog.read_inbox_max_id, cachedReadMax != null ? cachedReadMax : 0);
                    // Nothing new read since the last trim for this chat: its tail is already correct.
                    if (readMax <= getLastTrimmedReadMax(account, dialogId)) {
                        continue;
                    }
                    // Remember even when nothing was cut: the snapshot already satisfies the tail,
                    // so re-parsing it on the next pass would be pure waste.
                    trimReadTail(account, dialogId, readMax, keepReadMessages);
                    rememberLastTrimmedReadMax(account, dialogId, readMax);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            scheduleCacheSizeUpdate();
        });
    }

    private static final long TRIM_READ_TAILS_INTERVAL_MS = 5 * 60_000L;
    private final Map<Integer, Long> lastTrimRunTime = new ConcurrentHashMap<>();
    private final Map<String, Integer> lastTrimmedReadMax = new ConcurrentHashMap<>();

    private int getLastTrimmedReadMax(int account, long dialogId) {
        Integer value = lastTrimmedReadMax.get(account + "_" + dialogId);
        return value != null ? value : 0;
    }

    private void rememberLastTrimmedReadMax(int account, long dialogId, int readMax) {
        lastTrimmedReadMax.put(account + "_" + dialogId, readMax);
    }

    /** Default read depth: keep everything the preloader fetched, no trimming behind the unread. */
    public static final int DEFAULT_KEEP_READ_MESSAGES = 0;
    public static final int KEEP_READ_MESSAGES_UPPER_BOUND = 20000;

    public int getKeepReadMessages() {
        return keepReadMessages;
    }

    public void setKeepReadMessages(int value) {
        keepReadMessages = clampInt(value, 0, KEEP_READ_MESSAGES_UPPER_BOUND);
        lastTrimmedReadMax.clear();
        saveSettings();
        trimReadTailsAsync(UserConfig.selectedAccount);
    }

    /** A read that happened offline and still has to be reported to the server. */
    public static class PendingRead {
        public int account;
        public long dialogId;
        public int maxId;
        public int unreadCountAfter;
    }

    /**
     * Remembers a read marker that could not be sent because there was no connection. Telegram drops
     * such read tasks on restart, so reads made in offline mode were silently lost and the server
     * kept counting the chat as unread.
     */
    public void rememberPendingRead(int account, long dialogId, int maxId, int unreadCountAfter) {
        if (dialogId == 0 || maxId <= 0) {
            return;
        }
        getPrefs().edit()
                .putString(KEY_PENDING_READ_PREFIX + account + "_" + dialogId,
                        maxId + "," + unreadCountAfter)
                .apply();
    }

    /**
     * Drops a pending read only once the server confirmed it. A newer pending marker (a later read
     * made while the request was in flight) is kept so it is still reported.
     */
    public void clearPendingReadUpTo(int account, long dialogId, int maxId) {
        if (dialogId == 0) {
            return;
        }
        String key = KEY_PENDING_READ_PREFIX + account + "_" + dialogId;
        try {
            String val = getPrefs().getString(key, null);
            if (val == null || val.isEmpty()) {
                return;
            }
            int comma = val.indexOf(',');
            int pendingMax = Integer.parseInt(comma >= 0 ? val.substring(0, comma) : val);
            if (pendingMax <= maxId) {
                getPrefs().edit().remove(key).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Every read marker still waiting to be reported to the server, per account. */
    public int getPendingReadMax(int account, long dialogId) {
        if (ApplicationLoader.applicationContext == null || dialogId == 0) {
            return 0;
        }
        try {
            String val = getPrefs().getString(KEY_PENDING_READ_PREFIX + account + "_" + dialogId, null);
            if (val == null || val.isEmpty()) {
                return 0;
            }
            int comma = val.indexOf(',');
            return Integer.parseInt(comma >= 0 ? val.substring(0, comma) : val);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public ArrayList<PendingRead> getPendingReads(int account) {
        ArrayList<PendingRead> result = new ArrayList<>();
        String prefix = KEY_PENDING_READ_PREFIX + account + "_";
        for (Map.Entry<String, ?> entry : getPrefs().getAll().entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(prefix) || !(entry.getValue() instanceof String)) {
                continue;
            }
            long dialogId;
            int maxId;
            int unreadAfter;
            try {
                dialogId = Long.parseLong(key.substring(prefix.length()));
                String[] parts = ((String) entry.getValue()).split(",");
                maxId = Integer.parseInt(parts[0]);
                unreadAfter = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            } catch (Throwable e) {
                continue;
            }
            if (dialogId == 0 || maxId <= 0) {
                continue;
            }
            PendingRead read = new PendingRead();
            read.account = account;
            read.dialogId = dialogId;
            read.maxId = maxId;
            read.unreadCountAfter = unreadAfter;
            result.add(read);
        }
        return result;
    }

    public int getPendingReadCount(int account) {
        return getPendingReads(account).size();
    }

    /**
     * Reads a cache file as UTF-8 text, guarding against the two things the previous code got wrong:
     * a single read() call is not guaranteed to fill the array (short read produced corrupt JSON and
     * dropped the whole chat), and an unbounded file length could be an OOM waiting to happen.
     */
    private String readFileUtf8(File file) {
        long length = file.length();
        if (length <= 0 || length > MAX_CHAT_FILE_BYTES) {
            return null;
        }
        byte[] data = new byte[(int) length];
        int offset = 0;
        try (FileInputStream fis = new FileInputStream(file)) {
            while (offset < data.length) {
                int read = fis.read(data, offset, data.length - offset);
                if (read <= 0) {
                    break;
                }
                offset += read;
            }
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
        if (offset <= 0) {
            return null;
        }
        return new String(data, 0, offset, StandardCharsets.UTF_8);
    }

    private void safeDelete(File file) {
        try {
            if (file != null && file.exists()) {
                file.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Number of messages actually present in the JSON cache for a chat. Background sync uses it to
     * tell a genuinely preloaded chat (hundreds of messages) from one that only holds a couple of
     * live-updated messages, which used to look "fully synced" because a single incoming message
     * updated lastSyncedMessageId to top_message.
     */
    public int getCachedMessageCount(int account, long dialogId) {
        // Not synchronized: this only reads a file and is called by background sync every cycle.
        // Holding the cache monitor here serialised it against saveMessages() and stalled preloading.
        String cacheKey = account + "_" + dialogId;
        File file = getChatFile(account, dialogId);
        if (!file.exists() || file.length() <= 2) {
            file = getLegacyChatFile(dialogId);
            if (!file.exists() || file.length() <= 2) {
                return 0;
            }
        }
        // Background sync asked this for all 40 dialogs on every pass, re-parsing each snapshot.
        // The count only changes when the file is rewritten, so it is cached against a cheap stamp.
        String stamp = file.length() + ":" + file.lastModified();
        String cached = cachedMessageCounts.get(cacheKey);
        if (cached != null && cached.startsWith(stamp + ":")) {
            try {
                return Integer.parseInt(cached.substring(stamp.length() + 1));
            } catch (NumberFormatException ignore) {
            }
        }
        int count = 0;
        String jsonStr = readFileUtf8(file);
        if (jsonStr != null && !jsonStr.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(jsonStr);
                for (int i = 0; i < arr.length(); i++) {
                    CachedMessage msg = CachedMessage.fromJson(arr.optJSONObject(i));
                    if (msg != null && msg.messageId > 0) {
                        count++;
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        cachedMessageCounts.put(cacheKey, stamp + ":" + count);
        return count;
    }

    /** chatKey -> "<length>:<lastModified>:<count>"; invalidated implicitly by the stamp. */
    private final Map<String, String> cachedMessageCounts = new ConcurrentHashMap<>();

    public synchronized TLRPC.messages_Messages getCachedMessagesAsTL(long dialogId) {
        return getCachedMessagesAsTL(UserConfig.selectedAccount, dialogId, 0, 0, 0);
    }

    public synchronized TLRPC.messages_Messages getCachedMessagesAsTL(int account, long dialogId) {
        return getCachedMessagesAsTL(account, dialogId, 0, 0, 0);
    }

    /**
     * Window semantics follow MessagesController.load_type (see MessagesStorage.getMessages):
     * LOAD_BACKWARD (0) and LOAD_FORWARD (1) both cut at ids &lt; maxId, LOAD_FORWARD additionally
     * returns the window oldest-first. LOAD_FROM_UNREAD (2) / LOAD_AROUND_MESSAGE (3) /
     * LOAD_AROUND_DATE (4) must NOT cut ids >= maxId: there maxId is the anchor message itself
     * (or the first-unread boundary), so cutting would drop exactly the unread messages the user
     * opened the chat for.
     */
    public synchronized TLRPC.messages_Messages getCachedMessagesAsTL(int account, long dialogId, int maxId, int count) {
        return getCachedMessagesAsTL(account, dialogId, maxId, count, 0);
    }

    /**
     * Title of a private chat's peer as recorded in the snapshot (first non-empty sender name).
     */
    private static String peerSenderName(List<CachedMessage> list, long dialogId) {
        for (CachedMessage cm : list) {
            if (cm == null) continue;
            if (cm.fromId == dialogId && cm.senderName != null && !cm.senderName.isEmpty()) {
                return cm.senderName;
            }
        }
        for (CachedMessage cm : list) {
            if (cm != null && cm.senderName != null && !cm.senderName.isEmpty()) {
                return cm.senderName;
            }
        }
        return "";
    }

    /**
     * Rebuilds a minimal TLRPC.User carrying the name stored in the snapshot. It is handed to
     * MessagesController.putUsers(..., true) with the synthetic flag, so it only fills the in-memory
     * dictionary used for rendering and never reaches the real users table.
     */
    private static void addPlaceholderSender(List<TLRPC.User> out, Map<Long, String> names,
                                             int account, long userId, String senderName) {
        if (userId <= 0 || out == null) {
            return;
        }
        if (names.containsKey(userId)) {
            return;
        }
        String name = senderName != null ? senderName.trim() : "";
        if (name.isEmpty()) {
            return;
        }
        names.put(userId, name);
        int space = name.indexOf(' ');
        TLRPC.TL_user user = new TLRPC.TL_user();
        user.id = userId;
        user.first_name = space > 0 ? name.substring(0, space) : name;
        user.last_name = space > 0 ? name.substring(space + 1) : "";
        user.min = true;
        out.add(user);
    }

    public synchronized TLRPC.messages_Messages getCachedMessagesAsTL(int account, long dialogId, int maxId, int count, int loadType) {
        return getCachedMessagesAsTL(account, dialogId, maxId, count, loadType, 0);
    }

    /**
     * LOAD_FROM_UNREAD opens around the first unread message, not around the newest cached message.
     * readMax is the dialog inbox read marker; the first unread id is readMax + 1.
     */
    public synchronized boolean hasNewerMessages(int account, long dialogId, int afterMsgId) {
        return hasNewerMessages(account, dialogId, afterMsgId, 0);
    }

    public synchronized boolean hasNewerMessages(int account, long dialogId, int afterMsgId, long threadMessageId) {
        List<CachedMessage> list = getCachedMessages(account, dialogId);
        int tid = (int) threadMessageId;
        for (int i = 0; i < list.size(); i++) {
            CachedMessage cm = list.get(i);
            if (tid > 0 && cm.topicId != tid && !(tid == 1 && cm.topicId == 0)) {
                continue;
            }
            if (cm.messageId > afterMsgId) {
                return true;
            }
        }
        return false;
    }

    public synchronized TLRPC.messages_Messages getCachedMessagesAsTL(int account, long dialogId, int maxId, int count, int loadType, int readMax) {
        return getCachedMessagesAsTL(account, dialogId, maxId, count, loadType, readMax, 0);
    }

    public synchronized TLRPC.messages_Messages getCachedMessagesAsTL(int account, long dialogId, int maxId, int count, int loadType, int readMax, long threadMessageId) {
        return getCachedMessagesAsTL(account, dialogId, maxId, count, loadType, readMax, threadMessageId, 0);
    }

    public synchronized TLRPC.messages_Messages getCachedMessagesAsTL(int account, long dialogId, int maxId, int count, int loadType, int readMax, long threadMessageId, int offsetDate) {
        SyntheticMessages res = new SyntheticMessages();
        List<CachedMessage> list = getCachedMessages(account, dialogId);
        if (threadMessageId > 0) {
            int tid = (int) threadMessageId;
            List<CachedMessage> filtered = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                CachedMessage cm = list.get(i);
                if (cm.topicId == tid || (tid == 1 && cm.topicId == 0)) {
                    filtered.add(cm);
                }
            }
            list = filtered;
        }
        if (list.isEmpty()) {
            return res;
        }
        Collections.sort(list, (a, b) -> Integer.compare(b.messageId, a.messageId));
        if (loadType == 3 && maxId > 0 && count > 0) {
            // LOAD_AROUND_MESSAGE: centre the window on the anchor message.
            int anchorIndex = -1;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).messageId <= maxId) {
                    anchorIndex = i;
                    break;
                }
            }
            if (anchorIndex < 0) {
                anchorIndex = list.size() - 1;
            }
            int start = Math.max(0, anchorIndex - count / 2);
            int end = Math.min(list.size(), start + count);
            if (end - start < count) {
                start = Math.max(0, end - count);
            }
            list = new ArrayList<>(list.subList(start, end));
        } else if (loadType == 2 && readMax > 0 && count > 0) {
            // list is newest-first: index 0 is newest, index > start is older (read).
            // Slice [max(0, end - count), end) to keep firstUnread and newer unread messages below it.
            int firstUnread = readMax + 1;
            int anchor = -1;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).messageId <= firstUnread) {
                    anchor = i;
                    break;
                }
            }
            if (anchor < 0) {
                anchor = list.size() - 1;
            }
            int end = Math.min(list.size(), anchor + 1);
            int begin = Math.max(0, end - count);
            list = new ArrayList<>(list.subList(begin, end));
        } else if (loadType == 4 && offsetDate > 0 && count > 0) {
            // LOAD_AROUND_DATE: list is newest-first, so the first entry at or before the requested
            // date is the anchor; centre the window on it like LOAD_AROUND_MESSAGE.
            int anchorIndex = -1;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).date <= offsetDate) {
                    anchorIndex = i;
                    break;
                }
            }
            if (anchorIndex < 0) {
                anchorIndex = list.size() - 1;
            }
            int start = Math.max(0, anchorIndex - count / 2);
            int end = Math.min(list.size(), start + count);
            if (end - start < count) {
                start = Math.max(0, end - count);
            }
            list = new ArrayList<>(list.subList(start, end));
        } else if (loadType == 1) {
            // LOAD_FORWARD: iterate oldest-first so we take the `count` messages immediately newer than maxId.
            Collections.reverse(list);
        }
        // Sender names as stored in the snapshot, keyed by user id. Filled lazily below and used to
        // rebuild a placeholder user when the real one is not in MessagesController's memory.
        Map<Long, String> senderNames = new HashMap<>();

        long myUid = UserConfig.getInstance(account).getClientUserId();

        TLRPC.User myUser = UserConfig.getInstance(account).getCurrentUser();
        if (myUser != null) {
            res.users.add(myUser);
        }

        if (dialogId > 0) {
            // No getUserSync() here: this method runs on MessagesStorage's storage queue
            // (MessagesController.loadMessagesInternal posts into it), and getUserSync posts a task
            // into that very queue and waits on a latch, so it would wait for itself forever and
            // freeze the chat until ANR. The in-memory dictionary is enough -- processLoadedMessages
            // merges res.users and resolves missing peers itself.
            TLRPC.User peerUser = MessagesController.getInstance(account).getUser(dialogId);
            if (peerUser != null && peerUser.id != myUid && !UserObject.isDeleted(peerUser)) {
                res.users.add(peerUser);
            } else if (peerUser == null) {
                // Cold start: the dialog peer is not in memory yet, and the chat header/avatar plus
                // every incoming bubble fall back to "DELETED" without it.
                addPlaceholderSender(res.users, senderNames, account, dialogId, peerSenderName(list, dialogId));
            }
        } else if (dialogId < 0) {
            long chatId = -dialogId;
            TLRPC.Chat peerChat = MessagesController.getInstance(account).getChat(chatId);
            if (peerChat != null) {
                res.chats.add(peerChat);
            }
        }

        for (CachedMessage cm : list) {
            if (cm.messageId <= 0) continue;
            if (loadType == 0) {
                // LOAD_BACKWARD: strictly older than maxId (scrolling up into history).
                if (maxId > 0 && cm.messageId >= maxId) continue;
            } else if (loadType == 1) {
                // LOAD_FORWARD: strictly newer than maxId (scrolling down towards the present).
                // The list is newest-first, so a forward window must be reversed to oldest-first,
                // which is what MessagesStorage.getMessages returns for this load type.
                if (maxId > 0 && cm.messageId <= maxId) continue;
            }
            // LOAD_FROM_UNREAD (2) / LOAD_AROUND_MESSAGE (3) / LOAD_AROUND_DATE (4): the anchor and
            // everything newer must stay, since that is the block the user opened the chat for.
            if (count > 0 && res.messages.size() >= count) break;

            TLRPC.TL_message msg = new TLRPC.TL_message();
            msg.id = cm.messageId;
            msg.date = (int) cm.date;
            msg.message = cm.text != null ? cm.text : "";
            msg.dialog_id = cm.dialogId;
            msg.out = cm.out;
            msg.unread = !cm.out && readMax > 0 && cm.messageId > readMax;
            if (cm.topicId > 0) {
                TLRPC.TL_messageReplyHeader rh = new TLRPC.TL_messageReplyHeader();
                rh.flags |= 16 | 8;
                rh.forum_topic = true;
                rh.reply_to_top_id = cm.topicId;
                rh.reply_to_msg_id = cm.topicId;
                msg.reply_to = rh;
                msg.flags |= 8;
            }
            if (cm.out) {
                msg.flags |= 2;
            }
            long fromId = cm.fromId != 0 ? cm.fromId : (cm.out ? myUid : (cm.dialogId > 0 ? cm.dialogId : 0));
            if (fromId > 0) {
                msg.flags |= TLRPC.MESSAGE_FLAG_HAS_FROM_ID;
                TLRPC.TL_peerUser peerFrom = new TLRPC.TL_peerUser();
                peerFrom.user_id = fromId;
                msg.from_id = peerFrom;
                if (fromId != myUid && (dialogId <= 0 || fromId != dialogId)) {
                    // MessagingStorage.getUserSync() would post into the storage queue and block; if
                    // this runs on that queue (the usual case, see the note above) it deadlocks for
                    // every distinct sender. A sender missing from memory is rebuilt from the name
                    // saved in the snapshot, so the bubble shows the real author instead of the
                    // "DELETED" fallback ChatMessageCell uses when getUser() returns null.
                    TLRPC.User senderUser = MessagesController.getInstance(account).getUser(fromId);
                    if (senderUser != null && !UserObject.isDeleted(senderUser)) {
                        res.users.add(senderUser);
                    } else {
                        addPlaceholderSender(res.users, senderNames, account, fromId, cm.senderName);
                    }
                }
            } else if (fromId < 0) {
                msg.flags |= TLRPC.MESSAGE_FLAG_HAS_FROM_ID;
                TLRPC.TL_peerChannel peerFrom = new TLRPC.TL_peerChannel();
                peerFrom.channel_id = -fromId;
                msg.from_id = peerFrom;
            }

            if (cm.dialogId > 0) {
                TLRPC.TL_peerUser peerTo = new TLRPC.TL_peerUser();
                peerTo.user_id = cm.dialogId;
                msg.peer_id = peerTo;
            } else {
                long chatId = -cm.dialogId;
                TLRPC.Chat c = MessagesController.getInstance(account).getChat(chatId);
                if (c != null && ChatObject.isChannel(c)) {
                    TLRPC.TL_peerChannel peerTo = new TLRPC.TL_peerChannel();
                    peerTo.channel_id = chatId;
                    msg.peer_id = peerTo;
                } else {
                    TLRPC.TL_peerChat peerTo = new TLRPC.TL_peerChat();
                    peerTo.chat_id = chatId;
                    msg.peer_id = peerTo;
                }
            }

            if ((cm.photoPath != null && !cm.photoPath.isEmpty()) || cm.photoLocal != 0 || cm.photoId != 0) {
                TLRPC.TL_messageMediaPhoto media = buildOfflinePhoto(account, cm);
                if (media != null) {
                    msg.media = media;
                    msg.flags |= TLRPC.MESSAGE_FLAG_HAS_MEDIA;
                    if (cm.photoPath != null && !cm.photoPath.isEmpty()) {
                        msg.attachPath = cm.photoPath;
                    }
                }
            } else if (cm.isSticker || cm.isGif || (cm.docPath != null && !cm.docPath.isEmpty()) || cm.docId != 0) {
                TLRPC.TL_messageMediaDocument media = buildOfflineDocument(account, cm);
                if (media != null) {
                    msg.media = media;
                    msg.flags |= TLRPC.MESSAGE_FLAG_HAS_MEDIA;
                    if (cm.docPath != null && !cm.docPath.isEmpty()) {
                        msg.attachPath = cm.docPath;
                    }
                }
            }
            res.messages.add(msg);
        }
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("NovagramOffline: getCachedMessagesAsTL dialog=" + dialogId + " loadType=" + loadType + " maxId=" + maxId + " readMax=" + readMax + " returned=" + res.messages.size());
        }
        return res;
    }

    /**
     * Rebuilds a photo message from the JSON snapshot so that FileLoader/MessageObject can actually
     * find the bytes on disk. The old code invented a location with local_id = messageId, volume_id
     * = 0, zero width/height and no attachPath: ImageLocation.getKey() then produced a name that
     * matched nothing on disk and FileLoader started a network download for a file that was already
     * cached. Here we derive the real on-disk name from the stored path, keep the real dimensions,
     * set attachPath (MessageObject.attachPathExists path) and register the file in FilePathDatabase
     * so getPathToAttach()/getPathToMessage() resolve it without hitting the network.
     */
    private TLRPC.TL_messageMediaPhoto buildOfflinePhoto(int account, CachedMessage cm) {
        File f = new File(cm.photoPath != null ? cm.photoPath : "");
        // Missing bytes are not a reason to drop the media: a location with the ids saved at
        // download time (photoVolume/photoLocal/photoDc/photoReference) is enough for FileLoader to
        // re-download the picture, while dropping it left an empty bubble with no media at all.
        boolean hasFile = f.exists() && f.length() > 0;
        if (!hasFile && cm.photoLocal == 0 && cm.photoId == 0) {
            return null;
        }
        int w = cm.photoW > 0 ? cm.photoW : AndroidUtilities.dp(100);
        int h = cm.photoH > 0 ? cm.photoH : AndroidUtilities.dp(100);

        // The cache file was stored by FileLoader under "<volume_id>_<local_id>[.ext]" (see
        // FileLoader.getAttachFileName(TLObject, String, String) for TLRPC.FileLocation and the
        // MEDIA_DIR_IMAGE branch of getPathToAttach). Recover that pair from the file name so the
        // reconstructed location maps to the very same file instead of an unrelated one. When the
        // file is gone, fall back to the ids recorded in the snapshot; those still point at the
        // original server photo.
        String name = f.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        int sep = base.indexOf('_');
        long volumeId = cm.photoVolume;
        int localId = cm.photoLocal;
        int dcId = cm.photoDc;
        boolean parsed = volumeId != 0 && localId != 0;
        if (sep > 0 && sep + 1 < base.length()) {
            // Only the leading digit run is the id: NovagramServers appends a per-server scope to
            // plain file locations ("<volume_id>_<local_id>_s<hash>"), and parsing the whole tail
            // threw NumberFormatException, silently degrading the location to a bogus one.
            int digitsEnd = sep + 1;
            while (digitsEnd < base.length() && Character.isDigit(base.charAt(digitsEnd))) {
                digitsEnd++;
            }
            try {
                volumeId = Long.parseLong(base.substring(0, sep));
                localId = Integer.parseInt(base.substring(sep + 1, digitsEnd));
                parsed = true;
            } catch (NumberFormatException ignored) {
            }
        }
        if (!parsed || localId == 0) {
            // Not a FileLoader-managed name (should not happen for files produced by FileLoader, but
            // legacy JSON may point anywhere). Use the "locally created file" convention from
            // ImageLoader.fileToSize: negative local_id with volume_id == MIN_VALUE, which routes to
            // MEDIA_DIR_CACHE both in FileLoader.getPathToAttach and in ImageLocation.getKey.
            volumeId = Integer.MIN_VALUE;
            localId = -Math.max(1, cm.messageId);
        }

        TLRPC.TL_fileLocationToBeDeprecated location = new TLRPC.TL_fileLocationToBeDeprecated();
        location.volume_id = volumeId;
        location.local_id = localId;
        location.dc_id = 0;
        location.file_reference = new byte[0];

        TLRPC.TL_photoSize size = new TLRPC.TL_photoSize();
        size.type = (cm.photoSizeType != null && !cm.photoSizeType.isEmpty()) ? cm.photoSizeType : "x";
        size.location = location;
        size.size = (int) f.length();
        size.w = w;
        size.h = h;

        TLRPC.TL_photo photo = new TLRPC.TL_photo();
        photo.id = cm.photoId;
        photo.access_hash = cm.photoAccessHash;
        photo.dc_id = cm.photoDc;
        photo.file_reference = cm.photoReference != null ? cm.photoReference : new byte[0];
        photo.sizes.add(size);

        TLRPC.TL_messageMediaPhoto media = new TLRPC.TL_messageMediaPhoto();
        media.photo = photo;

        // Let FileLoader resolve this location straight to the cached file. Paths registered with
        // FLAG_LOCALLY_CREATED are never deleted by the size-mismatch cleanup in FileLoadOperation.
        if (hasFile) {
            try {
                // Must match FileLoader.getPathToAttach(TLRPC.PhotoSize...): MEDIA_DIR_CACHE when the
                // location looks locally created, MEDIA_DIR_IMAGE otherwise. Same for the id/dc pair.
                boolean cacheDir = location.volume_id == Integer.MIN_VALUE && location.local_id < 0;
                int dirType = cacheDir ? FileLoader.MEDIA_DIR_CACHE : FileLoader.MEDIA_DIR_IMAGE;
                int pathDcId = location.dc_id + (location.local_id << 16);
                FileLoader.getInstance(account).getFileDatabase()
                        .putPathKeep(location.volume_id, pathDcId, dirType, FilePathDatabase.FLAG_LOCALLY_CREATED, f.getAbsolutePath());
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return media;
    }

    private TLRPC.TL_messageMediaDocument buildOfflineDocument(int account, CachedMessage cm) {
        File f = new File(cm.docPath != null ? cm.docPath : "");
        boolean hasFile = f.exists() && f.length() > 0;
        if (!hasFile && cm.docId == 0) {
            return null;
        }
        TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.id = cm.docId != 0 ? cm.docId : -Math.max(1L, cm.messageId);
        doc.access_hash = cm.docAccessHash;
        doc.dc_id = cm.docDc != 0 ? cm.docDc : 2;
        doc.size = cm.docSize > 0 ? cm.docSize : (hasFile ? f.length() : 0);
        doc.mime_type = (cm.docMime != null && !cm.docMime.isEmpty())
                ? cm.docMime
                : (cm.isSticker ? "image/webp" : "video/mp4");
        doc.file_reference = cm.docReference != null ? cm.docReference : new byte[0];

        int w = cm.docW > 0 ? cm.docW : AndroidUtilities.dp(160);
        int h = cm.docH > 0 ? cm.docH : AndroidUtilities.dp(160);
        TLRPC.TL_documentAttributeImageSize sizeAttr = new TLRPC.TL_documentAttributeImageSize();
        sizeAttr.w = w;
        sizeAttr.h = h;
        doc.attributes.add(sizeAttr);

        if (cm.isSticker) {
            TLRPC.TL_documentAttributeSticker stickerAttr = new TLRPC.TL_documentAttributeSticker();
            stickerAttr.alt = cm.stickerEmoji != null ? cm.stickerEmoji : "";
            stickerAttr.stickerset = new TLRPC.TL_inputStickerSetEmpty();
            doc.attributes.add(stickerAttr);
        }
        if (cm.isGif) {
            doc.attributes.add(new TLRPC.TL_documentAttributeAnimated());
        }

        if (hasFile) {
            try {
                int mediaType = (cm.docMime != null && cm.docMime.startsWith("video/")) ? FileLoader.MEDIA_DIR_VIDEO : FileLoader.MEDIA_DIR_DOCUMENT;
                FileLoader.getInstance(account).getFileDatabase()
                        .putPathKeep(doc.id, doc.dc_id, mediaType, FilePathDatabase.FLAG_LOCALLY_CREATED, f.getAbsolutePath());
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        TLRPC.TL_messageMediaDocument media = new TLRPC.TL_messageMediaDocument();
        media.document = doc;
        return media;
    }

    private synchronized void writeChatMessages(int account, long dialogId, List<CachedMessage> messages) {
        Collections.sort(messages, (a, b) -> Integer.compare(b.messageId, a.messageId));
        final int perChatLimit = limitMessagesPerChat;
        if (messages.size() > perChatLimit) {
            messages = new ArrayList<>(messages.subList(0, perChatLimit));
        }
        File file = getChatFile(account, dialogId);
        File tempFile = new File(file.getParentFile(), file.getName() + ".tmp");
        long oldLength = file.exists() ? file.length() : 0;
        int keepCount = messages.size();
        try {
            // Keep the serialized snapshot under MAX_CHAT_FILE_BYTES: a bigger file cannot be read
            // back (readFileUtf8 rejects it), which would leave the chat permanently empty offline.
            byte[] data;
            while (true) {
                JSONArray arr = new JSONArray();
                for (int i = 0; i < keepCount; i++) {
                    JSONObject obj = messages.get(i).toJson();
                    if (obj != null) {
                        arr.put(obj);
                    }
                }
                data = arr.toString().getBytes(StandardCharsets.UTF_8);
                if (data.length <= MAX_CHAT_FILE_BYTES || keepCount <= 1) {
                    break;
                }
                long perMessage = Math.max(1, data.length / keepCount);
                int keep = (int) Math.max(1, Math.min(keepCount - 1, MAX_CHAT_FILE_BYTES / perMessage));
                if (keep >= keepCount) {
                    keep = keepCount - 1;
                }
                keepCount = keep;
            }
            try (FileOutputStream fos = new FileOutputStream(tempFile)) {
                fos.write(data);
                fos.getFD().sync();
            }
            if (!tempFile.renameTo(file)) {
                throw new java.io.IOException("Unable to commit offline cache file " + file);
            }
            if (cachedSizeBytes >= 0) {
                cachedSizeBytes += file.length() - oldLength;
            }
            // Serve the next page from memory instead of re-parsing the whole file again.
            snapshotCacheKey = file.getAbsolutePath() + ":" + file.length() + ":" + file.lastModified();
            snapshotCacheList = new ArrayList<>(messages.subList(0, Math.min(keepCount, messages.size())));
        } catch (Throwable e) {
            safeDelete(tempFile);
            FileLog.e(e);
        }
        AndroidUtilities.runOnUIThread(this::notifyCacheChangedThrottled);
    }

    private volatile long lastCacheNotifyTime;
    private final AtomicBoolean cacheNotifyPending = new AtomicBoolean(false);

    /**
     * A snapshot write happens for every batch of preloaded messages and (after the batching fix)
     * for every burst of photo downloads. Each one posted mainUserInfoChanged, which makes
     * MainTabsActivity reload the profile avatar, so the notification is coalesced instead.
     */
    private void notifyCacheChangedThrottled() {
        long now = System.currentTimeMillis();
        if (now - lastCacheNotifyTime < SIZE_NOTIFY_MIN_INTERVAL_MS) {
            if (cacheNotifyPending.compareAndSet(false, true)) {
                AndroidUtilities.runOnUIThread(this::notifyCacheChangedThrottled,
                        SIZE_NOTIFY_MIN_INTERVAL_MS - (now - lastCacheNotifyTime));
            }
            return;
        }
        cacheNotifyPending.set(false);
        lastCacheNotifyTime = now;
        org.telegram.messenger.NotificationCenter.getGlobalInstance()
                .postNotificationName(org.telegram.messenger.NotificationCenter.mainUserInfoChanged);
    }

    public synchronized void deleteChatCache(long dialogId) {
        deleteChatCache(UserConfig.selectedAccount, dialogId);
    }

    public synchronized void deleteChatCache(int account, long dialogId) {
        File file = getChatFile(account, dialogId);
        if (file.exists()) {
            file.delete();
        }
        File legacy = getLegacyChatFile(dialogId);
        if (legacy.exists()) {
            legacy.delete();
        }
        cachedSizeBytes = -1;
        invalidateSnapshotCache();
        getPrefs().edit().remove(KEY_SYNC_PREFIX + account + "_" + dialogId).apply();
    }

    private volatile long cachedSizeBytes = -1;

    public long getCacheSizeBytes() {
        File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "owp_offline_cache");
        if (!dir.exists()) return 0;
        return calculateDirSize(dir);
    }

    /** One row of the offline-cache overview: what is actually stored for a single chat. */
    public static class ChatCacheInfo {
        public int account;
        public long dialogId;
        /** Messages stored in the JSON snapshot. */
        public int messageCount;
        /** Bytes occupied by this chat snapshot (and its stale .tmp sibling, if any). */
        public long sizeBytes;
        public long modifiedTime;
        /** Cache size limit that applies to this chat, in bytes. */
        public long limitBytes;
        /** True when this chat is excluded from offline caching by the user. */
        public boolean excluded;
        /** lastSyncedMessageId watermark owned by the preloader. */
        public int syncedMessageId;

        public boolean isOverLimit() {
            return limitBytes > 0 && sizeBytes > limitBytes;
        }
    }

    /** Aggregate numbers for the offline-cache overview header. */
    public static class CacheStats {
        public long totalBytes;
        public long totalLimitBytes;
        public int chatCount;
        public int messageCount;
        public int excludedCount;
    }

    public interface StatsCallback {
        void onStats(ArrayList<ChatCacheInfo> chats, CacheStats stats);
    }

    /**
     * Walks the cache tree off the main thread and reports per-chat numbers. Intentionally not
     * synchronized on the whole method: the actual file reads go through synchronized helpers, so
     * a long scan cannot block live message caching.
     */
    public void collectStatsAsync(StatsCallback callback) {
        statsExecutor.execute(() -> {
            final ArrayList<ChatCacheInfo> result = new ArrayList<>();
            final CacheStats stats = new CacheStats();
            try {
                final long perChatLimit = getChatCacheLimitBytes();
                final Set<Long> excludedSnapshot = snapshotExcludedChats();
                File baseDir = getOfflineCacheBaseDir();
                File[] accountDirs = baseDir.listFiles();
                if (accountDirs != null) {
                    for (File accountDir : accountDirs) {
                        if (!accountDir.isDirectory() || !accountDir.getName().startsWith("acc_")) {
                            continue;
                        }
                        final int account;
                        try {
                            account = Integer.parseInt(accountDir.getName().substring(4));
                        } catch (NumberFormatException e) {
                            continue;
                        }
                        File[] files = accountDir.listFiles();
                        if (files == null) {
                            continue;
                        }
                        for (File file : files) {
                            String name = file.getName();
                            if (!name.startsWith("chat_") || !name.endsWith(".json")) {
                                continue;
                            }
                            final long dialogId;
                            try {
                                dialogId = Long.parseLong(name.substring(5, name.length() - 5));
                            } catch (NumberFormatException e) {
                                continue;
                            }
                            ChatCacheInfo info = new ChatCacheInfo();
                            info.account = account;
                            info.dialogId = dialogId;
                            info.sizeBytes = file.length();
                            info.modifiedTime = file.lastModified();
                            info.limitBytes = perChatLimit;
                            info.excluded = excludedSnapshot.contains(dialogId);
                            File temp = new File(accountDir, name + ".tmp");
                            if (temp.exists()) {
                                info.sizeBytes += temp.length();
                            }
                            // Deliberately not calling getCachedMessageCount()/isChatOptedIn() here:
                            // both are synchronized on this cache, and the stats scan runs every
                            // couple of seconds while the settings screen is open. Parsing 28 JSON
                            // files under that lock starved saveMessages during preloading (observed
                            // as 370ms "Long monitor contention" in logcat), so preloading appeared
                            // to stall. Read the snapshot directly instead.
                            info.messageCount = countMessagesInFile(file);
                            result.add(info);

                            stats.chatCount++;
                            stats.messageCount += info.messageCount;
                            stats.totalBytes += info.sizeBytes;
                        }
                    }
                }
                // Legacy per-chat files that live outside acc_<n> folders.
                File[] baseFiles = baseDir.listFiles();
                if (baseFiles != null) {
                    for (File file : baseFiles) {
                        String name = file.getName();
                        if (!file.isFile() || !name.startsWith("chat_") || !name.endsWith(".json")) {
                            continue;
                        }
                        stats.totalBytes += file.length();
                    }
                }
                stats.totalLimitBytes = getTotalCacheLimitBytes();
                stats.excludedCount = excludedSnapshot.size();
                Collections.sort(result, (a, b) -> Long.compare(b.modifiedTime, a.modifiedTime));
                if (stats.totalBytes <= 0) {
                    stats.totalBytes = calculateDirSize(baseDir);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final ArrayList<ChatCacheInfo> finalResult = result;
            cachedSizeBytes = stats.totalBytes;
            AndroidUtilities.runOnUIThread(() -> callback.onStats(finalResult, stats));
        });
    }

    /**
     * Counts messages by parsing the file directly, without taking this cache's monitor. Only the
     * size guard is shared with readFileUtf8(); the scan deliberately avoids synchronized helpers
     * so it cannot starve live message caching.
     */
    private int countMessagesInFile(File file) {
        try {
            if (file.length() <= 2) {
                return 0;
            }
            String jsonStr = readFileUtf8(file);
            if (jsonStr == null || jsonStr.isEmpty()) {
                return 0;
            }
            JSONArray arr = new JSONArray(jsonStr);
            int count = 0;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null && obj.optInt("messageId") > 0) {
                    count++;
                }
            }
            return count;
        } catch (Throwable e) {
            return 0;
        }
    }

    /** Removes every cached snapshot for one chat and drops its sync watermark. */
    public void clearChatCacheAsync(int account, long dialogId) {
        cacheExecutor.execute(() -> {
            deleteChatCache(account, dialogId);
            scheduleCacheSizeUpdate();
        });
    }

    /**
     * Cached variant for UI: never walks the filesystem on the calling thread. The size is computed
     * once on the cache executor and reused afterwards; PrivacySettingsActivity used to call the
     * recursive walk on the main thread while binding a row, which janked the settings screen on
     * caches with thousands of files.
     */
    public String getCacheSizeFormattedCached() {
        long size = cachedSizeBytes;
        if (size < 0) {
            scheduleCacheSizeUpdate();
            size = cachedSizeBytes;
        }
        return AndroidUtilities.formatFileSize(Math.max(size, 0));
    }

    public void scheduleCacheSizeUpdate() {
        if (sizeUpdateScheduled) {
            return;
        }
        sizeUpdateScheduled = true;
        cacheExecutor.execute(() -> {
            try {
                cachedSizeBytes = getCacheSizeBytes();
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                sizeUpdateScheduled = false;
                AndroidUtilities.runOnUIThread(() -> org.telegram.messenger.NotificationCenter.getGlobalInstance()
                        .postNotificationName(org.telegram.messenger.NotificationCenter.mainUserInfoChanged));
            }
        });
    }

    private volatile boolean sizeUpdateScheduled;

    private long calculateDirSize(File f) {
        long total = 0;
        if (f.isDirectory()) {
            File[] files = f.listFiles();
            if (files != null) {
                for (File child : files) {
                    total += calculateDirSize(child);
                }
            }
        } else {
            total += f.length();
        }
        return total;
    }

    public synchronized void clearCache() {
        File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "owp_offline_cache");
        deleteRecursive(dir);
        dir.mkdirs();
        cachedSizeBytes = 0;
        invalidateSnapshotCache();
        SharedPreferences prefs = getPrefs();
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith(KEY_SYNC_PREFIX)) {
                editor.remove(key);
            }
        }
        editor.apply();
    }

    private void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] files = f.listFiles();
            if (files != null) {
                for (File child : files) {
                    deleteRecursive(child);
                }
            }
        }
        f.delete();
    }

    private long lastSizeCheckTime;
    private boolean sizeCheckPending;

    private synchronized void checkCacheSizeLimit() {
        // This runs on every batch of cached messages. Walking the whole cache tree (up to the
        // configured limit, thousands of files) each time blocked the cache executor and the
        // synchronized cache, and the pruning loop below re-walked it once per deleted file.
        // Throttle the check and measure the size once.
        long now = System.currentTimeMillis();
        if (sizeCheckPending || now - lastSizeCheckTime < SIZE_CHECK_INTERVAL_MS) {
            return;
        }
        final long totalLimit = getTotalCacheLimitBytes();
        long size = getCacheSizeBytes();
        lastSizeCheckTime = now;
        if (size <= totalLimit) {
            return;
        }
        sizeCheckPending = true;
        try {
            File baseDir = new File(ApplicationLoader.applicationContext.getFilesDir(), "owp_offline_cache");
            List<File> allFiles = new ArrayList<>();
            collectAllFiles(baseDir, allFiles);
            if (allFiles.isEmpty()) {
                return;
            }
            Collections.sort(allFiles, (f1, f2) -> Long.compare(f1.lastModified(), f2.lastModified()));
            long target = (long) (totalLimit * 0.8);
            for (File f : allFiles) {
                long length = f.length();
                if (!f.delete()) {
                    continue;
                }
                size -= length;
                if (size < target) {
                    break;
                }
            }
        } finally {
            sizeCheckPending = false;
        }
    }

    private void collectAllFiles(File dir, List<File> result) {
        if (!dir.exists()) return;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) {
                    collectAllFiles(f, result);
                } else {
                    result.add(f);
                }
            }
        }
    }
}
