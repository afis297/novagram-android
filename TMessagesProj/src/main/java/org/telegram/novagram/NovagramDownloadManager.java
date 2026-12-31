package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-process registry of Telegram media downloads/uploads plus a small bounded history of finished
 * transfers (last 100 done/failed/cancelled entries persisted as JSON in SharedPreferences).
 * All methods are thread-safe; the UI polls {@link #snapshot()}.
 */
public class NovagramDownloadManager {

    public static final int DIRECTION_DOWNLOAD = 0;
    public static final int DIRECTION_UPLOAD = 1;

    public static final int STATUS_QUEUED = 0;
    public static final int STATUS_ACTIVE = 1;
    public static final int STATUS_PAUSED = 2;
    public static final int STATUS_DONE = 3;
    public static final int STATUS_FAILED = 4;
    public static final int STATUS_CANCELED = 5;

    public static final String KIND_VIDEO = "video";
    public static final String KIND_AUDIO = "audio";
    public static final String KIND_VOICE = "voice";
    public static final String KIND_ROUND = "round";
    public static final String KIND_PHOTO = "photo";
    public static final String KIND_GIF = "gif";
    public static final String KIND_DOCUMENT = "document";
    public static final String KIND_FILE = "file";

    private static final int MAX_HISTORY = 100;
    private static final String PREFS_NAME = "novagram_download_manager";
    private static final String PREFS_KEY_HISTORY = "history";

    private static final NovagramDownloadManager INSTANCE = new NovagramDownloadManager();

    public static NovagramDownloadManager getInstance() {
        return INSTANCE;
    }

    /** Immutable snapshot of one transfer for the UI. */
    public static class Entry {
        public String key;
        public String source;
        public int direction;
        public int account;
        public int status;
        public String fileName;
        public String path;
        public String mime;
        public String kind;
        public long size;
        public long loaded;
        public long peerId;
        public boolean encrypted;
        public boolean canRetry;
        public long speed;
        public long startedAt;
        public long updatedAt;
        public long completedAt;
    }

    private static class Item {
        String key;
        String source;
        String fileKey;
        int direction;
        int account;
        int status;
        String fileName;
        String path;
        String mime;
        String kind;
        long size;
        long loaded;
        long peerId;
        boolean encrypted;
        long speed;
        long startedAt;
        long updatedAt;
        long completedAt;
        long speedSampleTime;
        long speedSampleLoaded;
    }

    private static class RetryInfo {
        int account;
        TLRPC.Document document;
        ImageLocation imageLocation;
        Object parentObject;
        String locationExt;
        int cacheType;
    }

    private final Object lock = new Object();
    private final LinkedHashMap<String, Item> items = new LinkedHashMap<>();
    /** Lock-free gate so progress/completion hooks for thumbnails/avatars cost one map lookup. */
    private final ConcurrentHashMap<String, Boolean> trackedFileKeys = new ConcurrentHashMap<>();
    private final HashMap<String, RetryInfo> retries = new HashMap<>();
    private boolean historyLoaded;

    private NovagramDownloadManager() {
    }

    private static String downloadKey(int account, String fileKey) {
        return "d|" + account + "|" + fileKey;
    }

    private static String uploadKey(int account, String location) {
        return "u|" + account + "|" + location;
    }

    private static boolean isFinished(int status) {
        return status == STATUS_DONE || status == STATUS_FAILED || status == STATUS_CANCELED;
    }

    private static boolean isActiveStatus(int status) {
        return status == STATUS_QUEUED || status == STATUS_ACTIVE || status == STATUS_PAUSED;
    }

    private static long peerIdOf(Object parentObject) {
        if (parentObject instanceof MessageObject) {
            try {
                return ((MessageObject) parentObject).getDialogId();
            } catch (Throwable ignored) {
            }
        } else if (parentObject instanceof org.telegram.tgnet.tl.TL_stories.StoryItem) {
            try {
                return ((org.telegram.tgnet.tl.TL_stories.StoryItem) parentObject).dialogId;
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    private static String kindForDocument(TLRPC.Document document) {
        if (document == null) {
            return KIND_FILE;
        }
        try {
            if (MessageObject.isVoiceDocument(document)) {
                return KIND_VOICE;
            }
            if (MessageObject.isRoundVideoDocument(document)) {
                return KIND_ROUND;
            }
            if (MessageObject.isVideoDocument(document)) {
                return KIND_VIDEO;
            }
            if (MessageObject.isGifDocument(document)) {
                return KIND_GIF;
            }
            if (MessageObject.isMusicDocument(document)) {
                return KIND_AUDIO;
            }
        } catch (Throwable ignored) {
        }
        String mime = document.mime_type != null ? document.mime_type.toLowerCase() : "";
        if (mime.startsWith("audio/")) {
            return KIND_AUDIO;
        }
        if (mime.startsWith("video/")) {
            return KIND_VIDEO;
        }
        if (mime.startsWith("image/")) {
            return KIND_PHOTO;
        }
        if (document.mime_type != null && !document.mime_type.isEmpty()) {
            return KIND_DOCUMENT;
        }
        return KIND_FILE;
    }

    private static String kindForUploadType(int type) {
        if (type == ConnectionsManager.FileTypePhoto) {
            return KIND_PHOTO;
        }
        if (type == ConnectionsManager.FileTypeVideo) {
            return KIND_VIDEO;
        }
        if (type == ConnectionsManager.FileTypeAudio) {
            return KIND_AUDIO;
        }
        return KIND_DOCUMENT;
    }

    private static String safeName(String name, String fallback) {
        if (!TextUtils.isEmpty(name)) {
            return name;
        }
        return !TextUtils.isEmpty(fallback) ? fallback : "";
    }

    // ---------------------------------------------------------------------------------------------
    // Persistence

    private void ensureHistoryLocked() {
        if (historyLoaded) {
            return;
        }
        historyLoaded = true;
        try {
            Context context = ApplicationLoader.applicationContext;
            if (context == null) {
                return;
            }
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String raw = prefs.getString(PREFS_KEY_HISTORY, null);
            if (TextUtils.isEmpty(raw)) {
                return;
            }
            JSONArray array = new JSONArray(raw);
            long now = System.currentTimeMillis();
            for (int i = 0; i < array.length() && i < MAX_HISTORY; i++) {
                JSONObject o = array.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String key = o.optString("key", "");
                if (TextUtils.isEmpty(key) || items.containsKey(key)) {
                    continue;
                }
                int status = o.optInt("st", STATUS_DONE);
                if (!isFinished(status)) {
                    continue;
                }
                Item item = new Item();
                item.key = key;
                item.source = o.optString("src", "");
                item.fileKey = o.optString("fk", "");
                item.direction = o.optInt("dir", DIRECTION_DOWNLOAD);
                item.account = o.optInt("acc", 0);
                item.status = status;
                item.fileName = o.optString("name", "");
                String path = o.optString("path", "");
                item.path = path.isEmpty() ? null : path;
                String mime = o.optString("mime", "");
                item.mime = mime.isEmpty() ? null : mime;
                item.kind = o.optString("kind", KIND_FILE);
                item.size = o.optLong("size", 0);
                item.loaded = o.optLong("loaded", item.size);
                item.peerId = o.optLong("peer", 0);
                item.encrypted = o.optBoolean("enc", false);
                item.startedAt = o.optLong("start", now);
                item.completedAt = o.optLong("done", 0);
                item.updatedAt = o.optLong("upd", item.completedAt != 0 ? item.completedAt : now);
                items.put(key, item);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void trimLocked() {
        if (items.size() <= MAX_HISTORY) {
            return;
        }
        ArrayList<Item> finished = new ArrayList<>();
        for (Item item : items.values()) {
            if (isFinished(item.status)) {
                finished.add(item);
            }
        }
        if (finished.size() <= MAX_HISTORY) {
            return;
        }
        Collections.sort(finished, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                return Long.compare(a.updatedAt, b.updatedAt);
            }
        });
        int removeCount = finished.size() - MAX_HISTORY;
        for (int i = 0; i < removeCount; i++) {
            Item item = finished.get(i);
            items.remove(item.key);
            if (item.fileKey != null) {
                trackedFileKeys.remove(downloadKey(item.account, item.fileKey));
            }
            retries.remove(item.key);
        }
    }

    private void saveHistoryLocked() {
        try {
            trimLocked();
            Context context = ApplicationLoader.applicationContext;
            if (context == null) {
                return;
            }
            ArrayList<Item> finished = new ArrayList<>();
            for (Item item : items.values()) {
                if (isFinished(item.status)) {
                    finished.add(item);
                }
            }
            Collections.sort(finished, new Comparator<Item>() {
                @Override
                public int compare(Item a, Item b) {
                    return Long.compare(b.updatedAt, a.updatedAt);
                }
            });
            JSONArray array = new JSONArray();
            int count = Math.min(finished.size(), MAX_HISTORY);
            for (int i = 0; i < count; i++) {
                Item item = finished.get(i);
                JSONObject o = new JSONObject();
                o.put("key", item.key);
                o.put("src", item.source != null ? item.source : "");
                o.put("fk", item.fileKey != null ? item.fileKey : "");
                o.put("dir", item.direction);
                o.put("acc", item.account);
                o.put("st", item.status);
                o.put("name", item.fileName != null ? item.fileName : "");
                o.put("path", item.path != null ? item.path : "");
                o.put("mime", item.mime != null ? item.mime : "");
                o.put("kind", item.kind != null ? item.kind : KIND_FILE);
                o.put("size", item.size);
                o.put("loaded", item.loaded);
                o.put("peer", item.peerId);
                o.put("enc", item.encrypted);
                o.put("start", item.startedAt);
                o.put("upd", item.updatedAt);
                o.put("done", item.completedAt);
                array.put(o);
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(PREFS_KEY_HISTORY, array.toString())
                    .apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Download hooks

    /** Called from DownloadController when a message download is requested/put in downloads store. */
    public void onDownloadQueued(int account, MessageObject parentObject) {
        try {
            if (parentObject == null) {
                return;
            }
            TLRPC.Document document = parentObject.getDocument();
            if (document == null || document.key != null || parentObject.isAnyKindOfSticker()) {
                return;
            }
            String fileKey = FileLoader.getAttachFileName(document);
            if (TextUtils.isEmpty(fileKey) || fileKey.contains("" + Integer.MIN_VALUE)) {
                return;
            }
            String name = safeName(FileLoader.getDocumentFileName(document), fileKey);
            String kind = kindForDocument(document);
            long peerId = peerIdOf(parentObject);
            long now = System.currentTimeMillis();
            String key = downloadKey(account, fileKey);
            trackedFileKeys.put(key, Boolean.TRUE);
            synchronized (lock) {
                ensureHistoryLocked();
                Item item = items.get(key);
                if (item == null) {
                    item = new Item();
                    item.key = key;
                    item.direction = DIRECTION_DOWNLOAD;
                    item.account = account;
                    items.put(key, item);
                }
                if (item.status == STATUS_FAILED || item.status == STATUS_CANCELED || item.status == STATUS_PAUSED) {
                    item.status = STATUS_QUEUED;
                    item.loaded = 0;
                    item.completedAt = 0;
                    item.speed = 0;
                    item.speedSampleTime = 0;
                    item.speedSampleLoaded = 0;
                    item.startedAt = now;
                }
                item.source = fileKey;
                item.fileKey = fileKey;
                if (TextUtils.isEmpty(item.fileName)) {
                    item.fileName = name;
                }
                if (TextUtils.isEmpty(item.kind)) {
                    item.kind = kind;
                }
                if (TextUtils.isEmpty(item.mime)) {
                    item.mime = document.mime_type;
                }
                if (item.size <= 0) {
                    item.size = document.size;
                }
                if (item.peerId == 0) {
                    item.peerId = peerId;
                }
                item.updatedAt = now;
                RetryInfo retry = retries.get(key);
                if (retry == null) {
                    retry = new RetryInfo();
                    retries.put(key, retry);
                }
                retry.account = account;
                retry.document = document;
                retry.imageLocation = null;
                retry.parentObject = parentObject;
                retry.cacheType = 0;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /**
     * Called from FileLoader when a new FileLoadOperation has been created (before it starts).
     * Filters out background/thumbnail/cache traffic and keeps only real media transfers.
     */
    public void onDownloadOperationStarted(
            int account, String fileKey, Object parentObject,
            TLRPC.Document document, ImageLocation imageLocation,
            String locationExt, long locationSize, int cacheType,
            String storePath, long totalSize) {
        try {
            if (TextUtils.isEmpty(fileKey) || cacheType == 10 || cacheType == FileLoader.PRELOAD_CACHE_TYPE) {
                return;
            }
            if (!(parentObject instanceof MessageObject)) {
                return;
            }
            MessageObject messageObject = (MessageObject) parentObject;
            if (messageObject.isAnyKindOfSticker()) {
                return;
            }
            if (document != null) {
                if (document.key != null) {
                    return;
                }
            } else if (imageLocation != null) {
                if (!messageObject.putInDownloadsStore || cacheType != 0 || locationSize < 64 * 1024) {
                    return;
                }
            } else {
                return;
            }

            String key = downloadKey(account, fileKey);
            trackedFileKeys.put(key, Boolean.TRUE);
            synchronized (lock) {
                ensureHistoryLocked();
                long now = System.currentTimeMillis();
                Item item = items.get(key);
                if (item == null) {
                    item = new Item();
                    item.key = key;
                    item.direction = DIRECTION_DOWNLOAD;
                    item.account = account;
                    items.put(key, item);
                }
                if (isFinished(item.status)) {
                    item.status = STATUS_QUEUED;
                    item.loaded = 0;
                    item.completedAt = 0;
                    item.speed = 0;
                    item.speedSampleTime = 0;
                    item.speedSampleLoaded = 0;
                    item.startedAt = now;
                } else if (item.status == STATUS_PAUSED) {
                    item.status = STATUS_QUEUED;
                    item.startedAt = now;
                }
                item.source = fileKey;
                item.fileKey = fileKey;
                String name;
                String kind;
                String mime;
                long size = totalSize;
                if (document != null) {
                    name = FileLoader.getDocumentFileName(document);
                    if (TextUtils.isEmpty(name)) {
                        name = fileKey;
                    }
                    kind = kindForDocument(document);
                    mime = document.mime_type;
                    if (size <= 0) {
                        size = document.size;
                    }
                } else {
                    name = "";
                    try {
                        name = messageObject.getFileName();
                    } catch (Throwable ignored) {
                    }
                    if (TextUtils.isEmpty(name)) {
                        name = fileKey;
                    }
                    kind = KIND_PHOTO;
                    mime = "image/jpeg";
                    if (size <= 0) {
                        size = locationSize;
                    }
                }
                // Prefer a human document file name over a previously stored hash name.
                if (!TextUtils.isEmpty(name) && (!TextUtils.isEmpty(FileLoader.getDocumentFileName(document)) || TextUtils.isEmpty(item.fileName))) {
                    item.fileName = name;
                } else if (TextUtils.isEmpty(item.fileName)) {
                    item.fileName = name;
                }
                if (TextUtils.isEmpty(item.kind)) {
                    item.kind = kind;
                }
                if (TextUtils.isEmpty(item.mime)) {
                    item.mime = mime;
                }
                if (size > 0) {
                    item.size = size;
                }
                if (item.peerId == 0) {
                    item.peerId = peerIdOf(messageObject);
                }
                if (!TextUtils.isEmpty(storePath) && item.path == null) {
                    item.path = storePath;
                }
                item.updatedAt = now;
                RetryInfo retry = retries.get(key);
                if (retry == null) {
                    retry = new RetryInfo();
                    retries.put(key, retry);
                }
                retry.account = account;
                retry.document = document;
                retry.imageLocation = imageLocation;
                retry.parentObject = parentObject;
                retry.locationExt = locationExt;
                retry.cacheType = cacheType;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public void onDownloadProgress(int account, String fileKey, long loaded, long total, boolean active) {
        if (fileKey == null || !trackedFileKeys.containsKey(downloadKey(account, fileKey))) {
            return;
        }
        try {
            String key = downloadKey(account, fileKey);
            long nowMono = SystemClock.elapsedRealtime();
            long now = System.currentTimeMillis();
            synchronized (lock) {
                Item item = items.get(key);
                if (item == null || item.status == STATUS_PAUSED || isFinished(item.status)) {
                    return;
                }
                if (total > 0) {
                    item.size = total;
                }
                if (loaded < 0) {
                    loaded = 0;
                }
                if (item.size > 0 && loaded > item.size) {
                    loaded = item.size;
                }
                item.loaded = loaded;
                if (item.status == STATUS_QUEUED && (active || loaded > 0)) {
                    item.status = STATUS_ACTIVE;
                }
                if (item.speedSampleTime == 0) {
                    item.speedSampleTime = nowMono;
                    item.speedSampleLoaded = loaded;
                } else {
                    long deltaMs = nowMono - item.speedSampleTime;
                    if (deltaMs >= 400) {
                        long deltaBytes = loaded - item.speedSampleLoaded;
                        if (deltaBytes > 0) {
                            long instant = deltaBytes * 1000L / deltaMs;
                            item.speed = item.speed == 0 ? instant : (item.speed * 2 + instant) / 3;
                        } else if (deltaMs > 2000) {
                            item.speed = 0;
                        }
                        item.speedSampleTime = nowMono;
                        item.speedSampleLoaded = loaded;
                    }
                }
                item.updatedAt = now;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public void onDownloadCompleted(int account, String fileKey, File finalFile) {
        if (fileKey == null || !trackedFileKeys.containsKey(downloadKey(account, fileKey))) {
            return;
        }
        try {
            String key = downloadKey(account, fileKey);
            long now = System.currentTimeMillis();
            synchronized (lock) {
                Item item = items.get(key);
                if (item == null || item.status == STATUS_DONE) {
                    trackedFileKeys.remove(key);
                    return;
                }
                item.status = STATUS_DONE;
                item.speed = 0;
                item.completedAt = now;
                item.updatedAt = now;
                trackedFileKeys.remove(key);
                if (finalFile != null) {
                    long length = finalFile.length();
                    if (length > 0) {
                        item.size = length;
                        item.loaded = length;
                    }
                    item.path = finalFile.getAbsolutePath();
                }
                if (item.size > 0 && item.loaded <= 0) {
                    item.loaded = item.size;
                }
                if (item.size > 0 && item.loaded > item.size) {
                    item.loaded = item.size;
                }
                retries.remove(key);
                saveHistoryLocked();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public void onDownloadFailed(int account, String fileKey, int reason) {
        if (fileKey == null || !trackedFileKeys.containsKey(downloadKey(account, fileKey))) {
            return;
        }
        try {
            String key = downloadKey(account, fileKey);
            long now = System.currentTimeMillis();
            synchronized (lock) {
                Item item = items.get(key);
                trackedFileKeys.remove(key);
                if (item == null || item.status == STATUS_DONE) {
                    return;
                }
                if (item.status != STATUS_CANCELED) {
                    item.status = reason == 1 ? STATUS_CANCELED : STATUS_FAILED;
                }
                item.speed = 0;
                item.completedAt = now;
                item.updatedAt = now;
                saveHistoryLocked();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public void onDownloadCompletedFromMessage(int account, MessageObject parentObject) {
        try {
            if (parentObject == null) {
                return;
            }
            TLRPC.Document document = parentObject.getDocument();
            if (document == null) {
                return;
            }
            String fileKey = FileLoader.getAttachFileName(document);
            if (TextUtils.isEmpty(fileKey)) {
                return;
            }
            String key = downloadKey(account, fileKey);
            long now = System.currentTimeMillis();
            synchronized (lock) {
                Item item = items.get(key);
                if (item == null || item.status == STATUS_DONE) {
                    trackedFileKeys.remove(key);
                    return;
                }
                trackedFileKeys.remove(key);
                item.status = STATUS_DONE;
                item.speed = 0;
                item.completedAt = now;
                item.updatedAt = now;
                if (item.size <= 0) {
                    item.size = document.size;
                }
                if (item.size > 0) {
                    item.loaded = item.size;
                }
                if (item.path == null && !TextUtils.isEmpty(parentObject.messageOwner.attachPath)) {
                    item.path = parentObject.messageOwner.attachPath;
                }
                retries.remove(key);
                saveHistoryLocked();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public void onDownloadFailedFromMessage(int account, MessageObject parentObject, int reason) {
        try {
            if (parentObject == null) {
                return;
            }
            TLRPC.Document document = parentObject.getDocument();
            if (document == null) {
                return;
            }
            String fileKey = FileLoader.getAttachFileName(document);
            if (TextUtils.isEmpty(fileKey)) {
                return;
            }
            String key = downloadKey(account, fileKey);
            long now = System.currentTimeMillis();
            synchronized (lock) {
                Item item = items.get(key);
                if (item == null || item.status == STATUS_DONE || item.status == STATUS_FAILED || item.status == STATUS_CANCELED) {
                    trackedFileKeys.remove(key);
                    return;
                }
                trackedFileKeys.remove(key);
                item.status = STATUS_FAILED;
                item.speed = 0;
                item.completedAt = now;
                item.updatedAt = now;
                saveHistoryLocked();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Upload hooks

    public void onUploadStarted(int account, String location, boolean encrypted, long estimatedSize, int type, boolean started) {
        try {
            if (TextUtils.isEmpty(location)) {
                return;
            }
            File file = new File(location);
            String name = file.getName();
            if (TextUtils.isEmpty(name)) {
                name = location;
            }
            long size = estimatedSize > 0 ? estimatedSize : (file.exists() ? file.length() : 0);
            String key = uploadKey(account, location);
            long now = System.currentTimeMillis();
            synchronized (lock) {
                ensureHistoryLocked();
                Item item = items.get(key);
                if (item == null) {
                    item = new Item();
                    item.key = key;
                    item.direction = DIRECTION_UPLOAD;
                    item.account = account;
                    items.put(key, item);
                }
                item.source = location;
                item.fileKey = location;
                item.fileName = name;
                item.path = location;
                item.kind = kindForUploadType(type);
                item.size = size;
                item.loaded = 0;
                item.encrypted = encrypted;
                item.status = started ? STATUS_ACTIVE : STATUS_QUEUED;
                item.speed = 0;
                item.speedSampleTime = 0;
                item.speedSampleLoaded = 0;
                item.startedAt = now;
                item.updatedAt = now;
                item.completedAt = 0;
                retries.remove(key);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public void onUploadProgress(int account, String location, long uploaded, long total) {
        try {
            if (TextUtils.isEmpty(location)) {
                return;
            }
            String key = uploadKey(account, location);
            long nowMono = SystemClock.elapsedRealtime();
            long now = System.currentTimeMillis();
            synchronized (lock) {
                Item item = items.get(key);
                if (item == null || item.status == STATUS_CANCELED || isFinished(item.status)) {
                    return;
                }
                if (total > 0) {
                    item.size = total;
                }
                if (uploaded < 0) {
                    uploaded = 0;
                }
                if (item.size > 0 && uploaded > item.size) {
                    uploaded = item.size;
                }
                item.loaded = uploaded;
                if (item.status == STATUS_QUEUED) {
                    item.status = STATUS_ACTIVE;
                }
                if (item.speedSampleTime == 0) {
                    item.speedSampleTime = nowMono;
                    item.speedSampleLoaded = uploaded;
                } else {
                    long deltaMs = nowMono - item.speedSampleTime;
                    if (deltaMs >= 400) {
                        long deltaBytes = uploaded - item.speedSampleLoaded;
                        if (deltaBytes > 0) {
                            long instant = deltaBytes * 1000L / deltaMs;
                            item.speed = item.speed == 0 ? instant : (item.speed * 2 + instant) / 3;
                        } else if (deltaMs > 2000) {
                            item.speed = 0;
                        }
                        item.speedSampleTime = nowMono;
                        item.speedSampleLoaded = uploaded;
                    }
                }
                item.updatedAt = now;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public void onUploadCompleted(int account, String location) {
        try {
            if (TextUtils.isEmpty(location)) {
                return;
            }
            String key = uploadKey(account, location);
            long now = System.currentTimeMillis();
            synchronized (lock) {
                Item item = items.get(key);
                if (item == null || item.status == STATUS_DONE) {
                    return;
                }
                item.status = STATUS_DONE;
                item.speed = 0;
                item.completedAt = now;
                item.updatedAt = now;
                if (item.size > 0) {
                    item.loaded = item.size;
                }
                item.path = location;
                saveHistoryLocked();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public void onUploadFailed(int account, String location) {
        try {
            if (TextUtils.isEmpty(location)) {
                return;
            }
            String key = uploadKey(account, location);
            long now = System.currentTimeMillis();
            synchronized (lock) {
                Item item = items.get(key);
                if (item == null || item.status == STATUS_DONE || item.status == STATUS_CANCELED) {
                    return;
                }
                item.status = STATUS_FAILED;
                item.speed = 0;
                item.completedAt = now;
                item.updatedAt = now;
                saveHistoryLocked();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public void onUploadCanceled(int account, String location) {
        try {
            if (TextUtils.isEmpty(location)) {
                return;
            }
            String key = uploadKey(account, location);
            long now = System.currentTimeMillis();
            synchronized (lock) {
                Item item = items.get(key);
                if (item == null || item.status == STATUS_DONE) {
                    return;
                }
                item.status = STATUS_CANCELED;
                item.speed = 0;
                item.completedAt = now;
                item.updatedAt = now;
                saveHistoryLocked();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // UI actions

    public boolean pauseEntry(String key) {
        int account;
        String source;
        synchronized (lock) {
            Item item = items.get(key);
            if (item == null || item.direction != DIRECTION_DOWNLOAD) {
                return false;
            }
            if (item.status != STATUS_QUEUED && item.status != STATUS_ACTIVE) {
                return false;
            }
            item.status = STATUS_PAUSED;
            item.speed = 0;
            item.updatedAt = System.currentTimeMillis();
            account = item.account;
            source = item.fileKey;
        }
        if (TextUtils.isEmpty(source)) {
            return false;
        }
        FileLoader.getInstance(account).pauseLoadFile(source);
        return true;
    }

    public boolean resumeEntry(String key) {
        int account;
        String source;
        synchronized (lock) {
            Item item = items.get(key);
            if (item == null || item.direction != DIRECTION_DOWNLOAD || item.status != STATUS_PAUSED) {
                return false;
            }
            item.status = STATUS_QUEUED;
            item.updatedAt = System.currentTimeMillis();
            account = item.account;
            source = item.fileKey;
        }
        if (TextUtils.isEmpty(source)) {
            return false;
        }
        FileLoader.getInstance(account).resumeLoadFile(source);
        return true;
    }

    public boolean cancelEntry(String key) {
        int direction;
        int account;
        String source;
        String fileKey;
        boolean encrypted;
        long now = System.currentTimeMillis();
        synchronized (lock) {
            Item item = items.get(key);
            if (item == null || isFinished(item.status)) {
                return false;
            }
            item.status = STATUS_CANCELED;
            item.speed = 0;
            item.completedAt = now;
            item.updatedAt = now;
            direction = item.direction;
            account = item.account;
            source = item.direction == DIRECTION_DOWNLOAD ? item.fileKey : item.source;
            fileKey = item.fileKey;
            encrypted = item.encrypted;
            saveHistoryLocked();
        }
        if (TextUtils.isEmpty(source)) {
            return true;
        }
        if (direction == DIRECTION_DOWNLOAD) {
            FileLoader.getInstance(account).cancelLoadFileByName(fileKey, false);
        } else {
            FileLoader.getInstance(account).cancelFileUpload(source, encrypted);
        }
        return true;
    }

    public boolean retryEntry(String key) {
        RetryInfo retry;
        synchronized (lock) {
            Item item = items.get(key);
            if (item == null || item.direction != DIRECTION_DOWNLOAD) {
                return false;
            }
            if (item.status != STATUS_FAILED && item.status != STATUS_CANCELED) {
                return false;
            }
            retry = retries.get(key);
            if (retry == null || (retry.document == null && retry.imageLocation == null)) {
                return false;
            }
            item.status = STATUS_QUEUED;
            item.loaded = 0;
            item.completedAt = 0;
            item.speed = 0;
            item.speedSampleTime = 0;
            item.speedSampleLoaded = 0;
            item.startedAt = System.currentTimeMillis();
            item.updatedAt = item.startedAt;
        }
        FileLoader loader = FileLoader.getInstance(retry.account);
        if (retry.document != null) {
            loader.loadFile(retry.document, retry.parentObject, FileLoader.PRIORITY_NORMAL, retry.cacheType);
        } else {
            loader.loadFile(retry.imageLocation, retry.parentObject, retry.locationExt, FileLoader.PRIORITY_NORMAL, retry.cacheType);
        }
        return true;
    }

    public int pauseAllDownloads() {
        ArrayList<String> keys = new ArrayList<>();
        synchronized (lock) {
            for (Item item : items.values()) {
                if (item.direction == DIRECTION_DOWNLOAD && (item.status == STATUS_QUEUED || item.status == STATUS_ACTIVE)) {
                    keys.add(item.key);
                }
            }
        }
        int count = 0;
        for (int i = 0; i < keys.size(); i++) {
            if (pauseEntry(keys.get(i))) {
                count++;
            }
        }
        return count;
    }

    public int resumeAllDownloads() {
        ArrayList<String> keys = new ArrayList<>();
        synchronized (lock) {
            for (Item item : items.values()) {
                if (item.direction == DIRECTION_DOWNLOAD && item.status == STATUS_PAUSED) {
                    keys.add(item.key);
                }
            }
        }
        int count = 0;
        for (int i = 0; i < keys.size(); i++) {
            if (resumeEntry(keys.get(i))) {
                count++;
            }
        }
        return count;
    }

    public int clearCompleted() {
        synchronized (lock) {
            ensureHistoryLocked();
            ArrayList<String> keys = new ArrayList<>();
            for (Item item : items.values()) {
                if (item.status == STATUS_DONE) {
                    keys.add(item.key);
                }
            }
            for (int i = 0; i < keys.size(); i++) {
                String key = keys.get(i);
                Item item = items.remove(key);
                if (item != null && item.fileKey != null) {
                    trackedFileKeys.remove(downloadKey(item.account, item.fileKey));
                }
                retries.remove(key);
            }
            saveHistoryLocked();
            return keys.size();
        }
    }

    public int clearHistory() {
        synchronized (lock) {
            ensureHistoryLocked();
            ArrayList<String> keys = new ArrayList<>();
            for (Item item : items.values()) {
                if (isFinished(item.status)) {
                    keys.add(item.key);
                }
            }
            for (int i = 0; i < keys.size(); i++) {
                String key = keys.get(i);
                Item item = items.remove(key);
                if (item != null && item.fileKey != null) {
                    trackedFileKeys.remove(downloadKey(item.account, item.fileKey));
                }
                retries.remove(key);
            }
            saveHistoryLocked();
            return keys.size();
        }
    }

    public boolean removeEntry(String key) {
        synchronized (lock) {
            ensureHistoryLocked();
            Item item = items.get(key);
            if (item == null || !isFinished(item.status)) {
                return false;
            }
            Item removed = items.remove(key);
            if (removed != null && removed.fileKey != null) {
                trackedFileKeys.remove(downloadKey(removed.account, removed.fileKey));
            }
            retries.remove(key);
            saveHistoryLocked();
            return true;
        }
    }

    public ArrayList<Entry> snapshot() {
        synchronized (lock) {
            ensureHistoryLocked();
            long nowMono = SystemClock.elapsedRealtime();
            ArrayList<Entry> result = new ArrayList<>(items.size());
            for (Item item : items.values()) {
                Entry entry = new Entry();
                entry.key = item.key;
                entry.source = item.source;
                entry.direction = item.direction;
                entry.account = item.account;
                entry.status = item.status;
                entry.fileName = item.fileName;
                entry.path = item.path;
                entry.mime = item.mime;
                entry.kind = item.kind;
                entry.size = item.size;
                entry.loaded = item.loaded;
                entry.peerId = item.peerId;
                entry.encrypted = item.encrypted;
                entry.canRetry = (item.status == STATUS_FAILED || item.status == STATUS_CANCELED)
                        && retries.containsKey(item.key);
                entry.speed = nowMono - item.speedSampleTime > 2500 ? 0 : item.speed;
                entry.startedAt = item.startedAt;
                entry.updatedAt = item.updatedAt;
                entry.completedAt = item.completedAt;
                result.add(entry);
            }
            Collections.sort(result, new Comparator<Entry>() {
                @Override
                public int compare(Entry a, Entry b) {
                    boolean aActive = isActiveStatus(a.status);
                    boolean bActive = isActiveStatus(b.status);
                    if (aActive != bActive) {
                        return aActive ? -1 : 1;
                    }
                    return Long.compare(b.updatedAt, a.updatedAt);
                }
            });
            return result;
        }
    }
}
