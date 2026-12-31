package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Kept deleted messages and tombstones for kept messages the user removed manually.
 *
 * <p>Markers stay in memory for fast {@link #isKept} lookups while full snapshots and
 * TL-serialized messages live in SQLite ({@link NovagramHistoryStore}). The old
 * SharedPreferences format is migrated in place and the public API stays compatible
 * with the desktop sync payload.
 */
public class NovagramDeletedMessages {

    private static final String PREFS_NAME = "novagram_deleted_messages";
    private static final String KEY_KEPT = "kept";
    private static final String KEY_LOCAL = "local_deleted";
    private static final String KEY_CONTENT = "content";

    private static final ConcurrentHashMap<String, Long> kept = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Long> localDeleted = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Boolean> preservePending = new ConcurrentHashMap<>();
    private static final ExecutorService MEDIA_PRESERVE_EXECUTOR =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "NovagramKeepMedia");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });
    private static final int MEDIA_PRUNE_EVERY_WRITES = 20;
    private static final long MEDIA_PRUNE_EVERY_BYTES = 32L * 1024L * 1024L;
    private static final java.util.concurrent.atomic.AtomicInteger mediaWritesSincePrune =
            new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicLong mediaBytesSincePrune =
            new java.util.concurrent.atomic.AtomicLong();
    private static volatile boolean loaded;
    private static volatile int loadedAccount = -1;
    private static final ThreadLocal<Integer> batchDepth = ThreadLocal.withInitial(() -> 0);

    public static void preload() {
        ensureLoaded();
    }

    private static void ensureLoaded() {
        if (ApplicationLoader.applicationContext == null) {
            return;
        }
        int account = NovagramHistoryStore.currentAccount();
        if (loaded && loadedAccount == account) {
            return;
        }
        synchronized (NovagramDeletedMessages.class) {
            if (ApplicationLoader.applicationContext == null) {
                return;
            }
            if (loaded && loadedAccount == account) {
                return;
            }
            if (!loaded) {
                migrateLegacyPrefs(account);
            }
            kept.clear();
            localDeleted.clear();
            ArrayList<NovagramHistoryStore.DeletedRow> keptRows =
                    NovagramHistoryStore.loadKeptMarkers(account);
            for (NovagramHistoryStore.DeletedRow row : keptRows) {
                kept.put(key(row.dialogId, row.mid), row.timestamp);
            }
            ArrayList<NovagramHistoryStore.DeletedRow> localRows =
                    NovagramHistoryStore.loadLocalDeleted(account);
            for (NovagramHistoryStore.DeletedRow row : localRows) {
                localDeleted.put(key(row.dialogId, row.mid), row.timestamp);
            }
            loaded = true;
            loadedAccount = account;
        }
    }

    private static void migrateLegacyPrefs(int account) {
        try {
            SharedPreferences p = ApplicationLoader.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            if (!p.contains(KEY_KEPT) && !p.contains(KEY_LOCAL) && !p.contains(KEY_CONTENT)) {
                return;
            }
            JSONArray keptArr = entriesToArray(p.getString(KEY_KEPT, "{}"));
            JSONObject contentObj = null;
            try {
                contentObj = new JSONObject(p.getString(KEY_CONTENT, "{}"));
            } catch (Throwable ignored) {
            }
            NovagramHistoryStore.beginBatch();
            try {
                for (int i = 0; i < keptArr.length(); i++) {
                    JSONObject entry = keptArr.optJSONObject(i);
                    if (entry == null) continue;
                    long dialogId = NovagramHistoryStore.fromWirePeerId(
                            NovagramHistoryStore.parseLong(entry.optString("p", "0"), 0));
                    int mid = (int) NovagramHistoryStore.parseLong(entry.optString("m", "0"), 0);
                    if (dialogId == 0 || mid == 0) continue;
                    long ts = entry.optLong("t", 0L);
                    String snap = null;
                    try {
                        JSONObject content = contentObj != null ? contentObj.optJSONObject(key(dialogId, mid)) : null;
                        if (content != null) {
                            JSONObject snapshot = new JSONObject();
                            snapshot.put("ver", 2);
                            snapshot.put("u", account);
                            snapshot.put("p", String.valueOf(NovagramHistoryStore.toWirePeerId(dialogId)));
                            snapshot.put("m", String.valueOf(mid));
                            snapshot.put("x", content.optString("x", ""));
                            snapshot.put("dt", content.optInt("dt", 0));
                            snapshot.put("f", String.valueOf(content.optLong("f", 0L)));
                            snapshot.put("o", content.optInt("o", 0));
                            snapshot.put("pst", content.optInt("pst", 0));
                            snapshot.put("cr", NovagramHistoryStore.nowSeconds());
                            snap = snapshot.toString();
                        }
                    } catch (Throwable ignored) {
                    }
                    NovagramHistoryStore.upsertKept(account, dialogId, mid, ts, 0, snap, null);
                }
                JSONArray localArr = entriesToArray(p.getString(KEY_LOCAL, "{}"));
                for (int i = 0; i < localArr.length(); i++) {
                    JSONObject entry = localArr.optJSONObject(i);
                    if (entry == null) continue;
                    long dialogId = NovagramHistoryStore.fromWirePeerId(
                            NovagramHistoryStore.parseLong(entry.optString("p", "0"), 0));
                    int mid = (int) NovagramHistoryStore.parseLong(entry.optString("m", "0"), 0);
                    if (dialogId == 0 || mid == 0) continue;
                    NovagramHistoryStore.markLocalDeleted(account, dialogId, mid, entry.optLong("t", 0L));
                }
                NovagramHistoryStore.endBatch(true);
            } catch (Throwable e) {
                NovagramHistoryStore.endBatch(false);
                FileLog.e(e);
                return;
            }
            p.edit().clear().apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static JSONArray entriesToArray(String json) {
        JSONArray result = new JSONArray();
        try {
            JSONObject object = new JSONObject(json);
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                String[] parts = k.split(":", 2);
                if (parts.length != 2) continue;
                JSONObject entry = new JSONObject();
                entry.put("p", parts[0]);
                entry.put("m", parts[1]);
                entry.put("t", object.optLong(k, 0L));
                result.put(entry);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return result;
    }

    /** Defers transaction commit on the current thread while a batch is processed. */
    public static void beginBatch() {
        ensureLoaded();
        int depth = batchDepth.get();
        if (depth == 0) {
            NovagramHistoryStore.beginBatch();
        }
        batchDepth.set(depth + 1);
    }

    public static void endBatch() {
        int depth = batchDepth.get();
        if (depth <= 0) {
            return;
        }
        depth--;
        batchDepth.set(depth);
        if (depth == 0) {
            NovagramHistoryStore.endBatch(true);
        }
    }

    private static String key(long dialogId, int mid) {
        return dialogId + ":" + mid;
    }

    private static long now() {
        return NovagramHistoryStore.nowSeconds();
    }

    /** True when the message is a deleted message kept for this chat. */
    public static boolean isKept(long dialogId, int mid) {
        ensureLoaded();
        String key = key(dialogId, mid);
        return kept.containsKey(key) && !localDeleted.containsKey(key);
    }

    /** True when the user permanently removed a kept deleted message. */
    public static boolean isLocallyDeleted(long dialogId, int mid) {
        return isLocallyDeleted(NovagramHistoryStore.currentAccount(), dialogId, mid);
    }

    /** True when the user permanently removed a kept deleted message for the given account. */
    public static boolean isLocallyDeleted(int account, long dialogId, int mid) {
        ensureLoaded();
        if (account == loadedAccount) {
            return localDeleted.containsKey(key(dialogId, mid));
        }
        return NovagramHistoryStore.hasLocalDeleted(account, dialogId, mid);
    }

    /** Records a message that the server deleted and this chat keeps. */
    public static void markKept(long dialogId, int mid) {
        markKept(dialogId, mid, null);
    }

    /** Records a kept message together with the full snapshot the clients can restore. */
    public static void markKept(long dialogId, int mid, TLRPC.Message message) {
        markKept(dialogId, mid, message, resolveTopicId(dialogId, message));
    }

    /** Records a kept message in the given topic (topicId == 0 for non-forum chats). */
    public static void markKept(long dialogId, int mid, TLRPC.Message message, long topicId) {
        markKept(NovagramHistoryStore.currentAccount(), dialogId, mid, message, topicId);
    }

    /** Records a kept message in the given account and topic (topicId == 0 for non-forum chats). */
    public static void markKept(int account, long dialogId, int mid, TLRPC.Message message, long topicId) {
        ensureLoaded();
        String key = key(dialogId, mid);
        boolean activeAccount = (account == loadedAccount);
        if (activeAccount ? localDeleted.containsKey(key)
                : NovagramHistoryStore.hasLocalDeleted(account, dialogId, mid)) {
            return;
        }
        long ts = now();
        Long previous = activeAccount ? kept.get(key) : null;
        if (previous != null) {
            ts = Math.max(ts, previous);
        }
        String snapshot = null;
        byte[] blob = null;
        if (message != null) {
            // Copy photos/voice/round video bytes out of the volatile FileLoader cache before the
            // snapshot is written, so later cache cleanup cannot take the preserved media with it.
            String copiedPath = copyMediaToArchive(account, dialogId, mid, message);
            String originalAttachPath = message.attachPath;
            if (copiedPath != null) {
                message.attachPath = copiedPath;
            }
            try {
                snapshot = NovagramHistoryStore.snapshotFromMessage(account, message, dialogId, topicId);
                blob = NovagramHistoryStore.blobFromMessage(message);
            } finally {
                if (copiedPath != null) {
                    message.attachPath = originalAttachPath;
                }
            }
        }
        NovagramHistoryStore.upsertKept(account, dialogId, mid, ts, topicId, snapshot, blob);
        if (activeAccount) {
            kept.put(key, ts);
        }
        try {
            NovagramOfflineCache.getInstance().markMessageDeleted(account, dialogId, mid);
        } catch (Throwable ignored) {
        }
    }

    private static long resolveTopicId(long dialogId, TLRPC.Message message) {
        if (message == null) {
            return 0;
        }
        try {
            return MessageObject.getTopicIdForMessage(
                    NovagramHistoryStore.currentAccount(), message, dialogId);
        } catch (Throwable ignore) {
            return 0;
        }
    }

    /**
     * Queues local downloads for photos, voice messages, round video notes and image documents
     * of chats where deleted-message keeping is enabled. Without this only media the user had
     * already opened existed on disk when the message was deleted.
     */
    public static void preserveMedia(List<MessageObject> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        final ArrayList<MessageObject> snapshot = new ArrayList<>();
        final ArrayList<String> keys = new ArrayList<>();
        for (int i = 0; i < messages.size(); i++) {
            MessageObject mo = messages.get(i);
            if (mo == null || mo.messageOwner == null || mo.getId() <= 0) {
                continue;
            }
            long dialogId = mo.getDialogId();
            if (dialogId == 0 || DialogObject.isEncryptedDialog(dialogId)) {
                continue;
            }
            String key = mo.currentAccount + ":" + dialogId + ":" + mo.getId();
            if (preservePending.putIfAbsent(key, Boolean.TRUE) == null) {
                snapshot.add(mo);
                keys.add(key);
            }
        }
        if (snapshot.isEmpty()) {
            return;
        }
        try {
            MEDIA_PRESERVE_EXECUTOR.execute(() -> {
                try {
                    preserveMediaInternal(snapshot);
                } finally {
                    for (int i = 0; i < keys.size(); i++) {
                        preservePending.remove(keys.get(i));
                    }
                }
            });
        } catch (Throwable e) {
            for (int i = 0; i < keys.size(); i++) {
                preservePending.remove(keys.get(i));
            }
            FileLog.e(e);
        }
    }

    private static void preserveMediaInternal(List<MessageObject> messages) {
        for (int i = 0; i < messages.size(); i++) {
            MessageObject mo = messages.get(i);
            if (mo == null || mo.messageOwner == null || mo.getId() <= 0) {
                continue;
            }
            int account = mo.currentAccount;
            long dialogId = mo.getDialogId();
            if (dialogId == 0 || DialogObject.isEncryptedDialog(dialogId)) {
                continue;
            }
            long topicId = 0;
            try {
                topicId = MessageObject.getTopicIdForMessage(account, mo.messageOwner, dialogId);
            } catch (Throwable ignored) {
            }
            if (!NovagramKeepConfig.keepDeleted(dialogId, topicId)) {
                continue;
            }
            try {
                TLRPC.Message owner = mo.messageOwner;
                if (owner.media == null) {
                    continue;
                }
                File existing = FileLoader.getInstance(account).getPathToMessage(owner, false);
                if (existing != null && existing.exists() && existing.length() > 0) {
                    if (owner.attachPath == null || owner.attachPath.isEmpty()) {
                        owner.attachPath = existing.getAbsolutePath();
                    }
                    continue;
                }
                TLRPC.Photo photo = null;
                if (owner.media.photo != null) {
                    photo = owner.media.photo;
                } else if (owner.media.webpage != null && owner.media.webpage.photo != null) {
                    photo = owner.media.webpage.photo;
                }
                TLRPC.Document doc = null;
                if (owner.media.document != null) {
                    doc = owner.media.document;
                } else if (owner.media.webpage != null && owner.media.webpage.document != null) {
                    doc = owner.media.webpage.document;
                }
                if (photo != null) {
                    TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(
                            photo.sizes, AndroidUtilities.getPhotoSize());
                    if (size != null) {
                        ImageLocation location = ImageLocation.getForPhoto(size, photo);
                        if (location != null) {
                            FileLoader.getInstance(account).loadFile(
                                    location, mo, null, FileLoader.PRIORITY_LOW, 1);
                        }
                    }
                } else if (doc != null) {
                    boolean wanted = MessageObject.isVoiceDocument(doc)
                            || MessageObject.isRoundVideoDocument(doc)
                            || (doc.mime_type != null && doc.mime_type.startsWith("image/"));
                    if (wanted) {
                        FileLoader.getInstance(account).loadFile(
                                doc, mo, FileLoader.PRIORITY_LOW, 1);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    private static String copyMediaToArchive(long dialogId, int mid, TLRPC.Message message) {
        return copyMediaToArchive(NovagramHistoryStore.currentAccount(), dialogId, mid, message);
    }

    private static String copyMediaToArchive(int account, long dialogId, int mid, TLRPC.Message message) {
        try {
            if (message == null || message.media == null) {
                return null;
            }
            boolean wanted = message.media.photo != null
                    || (message.media.webpage != null && message.media.webpage.photo != null);
            TLRPC.Document doc = message.media.document != null
                    ? message.media.document
                    : (message.media.webpage != null ? message.media.webpage.document : null);
            if (doc != null) {
                wanted = wanted || MessageObject.isVoiceDocument(doc)
                        || MessageObject.isRoundVideoDocument(doc)
                        || (doc.mime_type != null && doc.mime_type.startsWith("image/"));
            }
            if (!wanted) {
                return null;
            }
            File source = null;
            if (message.attachPath != null && !message.attachPath.isEmpty()) {
                File candidate = new File(message.attachPath);
                if (candidate.isFile() && candidate.length() > 0) {
                    source = candidate;
                }
            }
            if (source == null) {
                File candidate = FileLoader.getInstance(account).getPathToMessage(message, false);
                if (candidate != null && candidate.isFile() && candidate.length() > 0) {
                    source = candidate;
                }
            }
            if (source == null) {
                return null;
            }
            Context context = ApplicationLoader.applicationContext;
            if (context == null) {
                return source.getAbsolutePath();
            }
            File dir = new File(context.getFilesDir(), "owp_deleted_media");
            if (!dir.exists() && !dir.mkdirs()) {
                return source.getAbsolutePath();
            }
            String name = source.getName();
            int dot = name.lastIndexOf('.');
            String ext = "";
            if (dot > 0 && name.length() - dot <= 10) {
                StringBuilder extBuilder = new StringBuilder();
                for (int i = dot + 1; i < name.length(); i++) {
                    char c = name.charAt(i);
                    if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                            || (c >= '0' && c <= '9')) {
                        extBuilder.append(c);
                    }
                }
                if (extBuilder.length() > 0) {
                    ext = "." + extBuilder.toString().toLowerCase(Locale.US);
                }
            }
            File dest = new File(dir, "acc" + account + "_" + dialogId + "_" + mid + ext);
            if (dest.isFile() && dest.length() == source.length()) {
                return dest.getAbsolutePath();
            }
            File tmp = new File(dir, "tmp_" + account + "_" + dialogId + "_" + mid
                    + "_" + System.nanoTime() + ext);
            try {
                try (FileInputStream in = new FileInputStream(source);
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buffer = new byte[16384];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        out.write(buffer, 0, n);
                    }
                }
                if (!tmp.renameTo(dest)) {
                    if (dest.exists() && !dest.delete()) {
                        tmp.delete();
                        return null;
                    }
                    if (!tmp.renameTo(dest)) {
                        tmp.delete();
                        return null;
                    }
                }
                if (mediaWritesSincePrune.incrementAndGet() >= MEDIA_PRUNE_EVERY_WRITES
                        || mediaBytesSincePrune.addAndGet(dest.length()) >= MEDIA_PRUNE_EVERY_BYTES) {
                    mediaWritesSincePrune.set(0);
                    mediaBytesSincePrune.set(0);
                    pruneMediaArchive(dir, 500L * 1024L * 1024L, dest);
                }
                return dest.getAbsolutePath();
            } catch (Throwable e) {
                FileLog.e(e);
                tmp.delete();
                return null;
            }
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static void pruneMediaArchive(File dir, long maxBytes, File keepFile) {
        try {
            File[] files = dir.listFiles();
            if (files == null || files.length == 0) {
                return;
            }
            long total = 0;
            for (File f : files) {
                if (f.isFile()) {
                    total += f.length();
                }
            }
            if (total <= maxBytes) {
                return;
            }
            String keepName = keepFile != null ? keepFile.getName() : null;
            java.util.HashSet<String> referenced = NovagramHistoryStore.referencedMediaPaths();
            java.util.Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (File f : files) {
                if (total <= maxBytes) {
                    break;
                }
                if (!f.isFile()) {
                    continue;
                }
                String name = f.getName();
                if (name.equals(keepName)
                        || name.startsWith("tmp_")
                        || referenced.contains(name)
                        || referenced.contains(f.getAbsolutePath())) {
                    continue;
                }
                long len = f.length();
                if (f.delete()) {
                    total -= len;
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    static synchronized void clearMemoryCache() {
        kept.clear();
        localDeleted.clear();
        loaded = false;
        loadedAccount = -1;
    }

    /** Records a permanently removed kept message and drops its kept marker. */
    public static void markLocalDeleted(long dialogId, int mid) {
        markLocalDeleted(NovagramHistoryStore.currentAccount(), dialogId, mid);
    }

    /** Records a permanently removed kept message for the given account and drops its kept marker. */
    public static void markLocalDeleted(int account, long dialogId, int mid) {
        ensureLoaded();
        String key = key(dialogId, mid);
        long timestamp = now();
        if (account == loadedAccount) {
            Long previous = localDeleted.get(key);
            if (previous != null) {
                timestamp = Math.max(timestamp, previous);
            }
            localDeleted.put(key, timestamp);
            kept.remove(key);
        }
        NovagramHistoryStore.markLocalDeleted(account, dialogId, mid, timestamp);
    }

    /** Drops a kept marker without turning it into a tombstone. */
    public static void forgetKept(long dialogId, int mid) {
        forgetKept(NovagramHistoryStore.currentAccount(), dialogId, mid);
    }

    /** Drops a kept marker for the given account without turning it into a tombstone. */
    public static void forgetKept(int account, long dialogId, int mid) {
        ensureLoaded();
        if (account == loadedAccount) {
            String key = key(dialogId, mid);
            if (kept.remove(key) != null) {
                NovagramHistoryStore.deleteKept(account, dialogId, mid);
            }
        } else {
            NovagramHistoryStore.deleteKept(account, dialogId, mid);
        }
    }

    /** Returns true when this chat has at least one saved deleted message. */
    public static boolean hasDeletedForDialog(long dialogId) {
        ensureLoaded();
        return NovagramHistoryStore.hasKeptForDialog(
                NovagramHistoryStore.currentAccount(), dialogId);
    }

    /** Removes all saved deleted messages for a chat (tombstones are kept). */
    public static int clearDeleted(long dialogId) {
        ensureLoaded();
        int account = NovagramHistoryStore.currentAccount();
        int cleared = NovagramHistoryStore.clearKept(account, dialogId);
        if (dialogId == 0) {
            kept.clear();
        } else {
            String prefix = dialogId + ":";
            Iterator<String> it = kept.keySet().iterator();
            while (it.hasNext()) {
                if (it.next().startsWith(prefix)) {
                    it.remove();
                }
            }
        }
        return cleared;
    }

    public static ArrayList<NovagramHistoryStore.DeletedRow> queryDeleted(
            long dialogId, String search, int offset, int limit) {
        ensureLoaded();
        return NovagramHistoryStore.queryDeleted(
                NovagramHistoryStore.currentAccount(), dialogId, search, offset, limit);
    }

    public static ArrayList<NovagramHistoryStore.DeletedRow> queryDeleted(
            long dialogId, String search, String mediaKind, String searchKind, int offset, int limit) {
        ensureLoaded();
        return NovagramHistoryStore.queryDeleted(
                NovagramHistoryStore.currentAccount(), dialogId, search, mediaKind, searchKind, offset, limit);
    }

    public static JSONArray exportKeptJson() {
        ensureLoaded();
        return toKeptJsonArray();
    }

    public static JSONArray exportLocalDeletedJson() {
        ensureLoaded();
        return toLocalJsonArray();
    }

    public static JSONObject exportJson() {
        ensureLoaded();
        JSONObject result = new JSONObject();
        try {
            result.put("deleted", exportKeptJson());
            result.put("localDeleted", exportLocalDeletedJson());
        } catch (Exception e) {
            FileLog.e(e);
        }
        return result;
    }

    public static final class Entry {
        public final long dialogId;
        public final int mid;
        public final long timestamp;

        Entry(long dialogId, int mid, long timestamp) {
            this.dialogId = dialogId;
            this.mid = mid;
            this.timestamp = timestamp;
        }
    }

    public static final class MergeResult {
        public final ArrayList<Entry> kept = new ArrayList<>();
        public final ArrayList<Entry> localDeleted = new ArrayList<>();
    }

    /** Merges the desktop state; newer kept entries win, tombstones always win. */
    public static MergeResult mergeIncomingJson(JSONObject json) {
        MergeResult result = new MergeResult();
        if (json == null) {
            return result;
        }
        ensureLoaded();
        int account = NovagramHistoryStore.currentAccount();
        NovagramHistoryStore.beginBatch();
        try {
            JSONArray incomingKept = json.optJSONArray("deleted");
            if (incomingKept != null) {
                for (int i = 0; i < incomingKept.length(); i++) {
                    JSONObject value = incomingKept.optJSONObject(i);
                    Entry entry = parseEntry(value);
                    if (entry == null) {
                        continue;
                    }
                    String key = key(entry.dialogId, entry.mid);
                    if (localDeleted.containsKey(key)
                            || NovagramHistoryStore.hasLocalDeleted(account, entry.dialogId, entry.mid)) {
                        continue;
                    }
                    Long previous = kept.get(key);
                    boolean markerChanged = previous == null || previous < entry.timestamp;
                    boolean contentChanged = value.has("x") || value.has("mt") || value.has("mp");
                    long topicId = value.optLong("tp", 0L);
                    String snapshot = null;
                    byte[] blob = null;
                    if (contentChanged) {
                        snapshot = snapshotFromIncoming(value, entry);
                        NovagramHistoryStore.DeletedRow existing =
                                NovagramHistoryStore.getKeptRow(account, entry.dialogId, entry.mid);
                        if (existing != null && snapshot != null && snapshot.equals(existing.snapshot)) {
                            contentChanged = false;
                        }
                    }
                    if (markerChanged || contentChanged) {
                        long ts = previous != null ? Math.max(previous, entry.timestamp) : entry.timestamp;
                        if (snapshot != null && blob == null) {
                            try {
                                TLRPC.Message synthetic = NovagramHistoryStore.messageFromSnapshot(
                                        new JSONObject(snapshot), entry.dialogId, entry.mid);
                                blob = NovagramHistoryStore.blobFromMessage(synthetic);
                            } catch (Throwable ignored) {
                            }
                        }
                        NovagramHistoryStore.upsertKept(
                                account, entry.dialogId, entry.mid, ts, topicId,
                                contentChanged ? snapshot : null, blob);
                        kept.put(key, ts);
                        result.kept.add(new Entry(entry.dialogId, entry.mid, ts));
                    }
                }
            }

            JSONArray incomingLocal = json.optJSONArray("localDeleted");
            if (incomingLocal != null) {
                for (int i = 0; i < incomingLocal.length(); i++) {
                    Entry entry = parseEntry(incomingLocal.optJSONObject(i));
                    if (entry == null) {
                        continue;
                    }
                    String key = key(entry.dialogId, entry.mid);
                    Long previous = localDeleted.get(key);
                    boolean hadKept = kept.containsKey(key)
                            || NovagramHistoryStore.getKeptRow(account, entry.dialogId, entry.mid) != null;
                    if (previous == null || previous < entry.timestamp || hadKept) {
                        long ts = previous != null ? Math.max(previous, entry.timestamp) : entry.timestamp;
                        localDeleted.put(key, ts);
                        kept.remove(key);
                        NovagramHistoryStore.markLocalDeleted(account, entry.dialogId, entry.mid, ts);
                        result.localDeleted.add(new Entry(entry.dialogId, entry.mid, ts));
                    }
                }
            }
            NovagramHistoryStore.endBatch(true);
        } catch (Throwable e) {
            NovagramHistoryStore.endBatch(false);
            FileLog.e(e);
        }
        return result;
    }

    private static String snapshotFromIncoming(JSONObject value, Entry entry) {
        try {
            JSONObject snapshot = new JSONObject(value.toString());
            snapshot.remove("t");
            if (!snapshot.has("p")) {
                snapshot.put("p", String.valueOf(NovagramHistoryStore.toWirePeerId(entry.dialogId)));
            }
            if (!snapshot.has("m")) {
                snapshot.put("m", String.valueOf(entry.mid));
            }
            if (!snapshot.has("dt")) {
                snapshot.put("dt", 0);
            }
            snapshot.put("ver", 2);
            return snapshot.toString();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static JSONArray toKeptJsonArray() {
        JSONArray result = new JSONArray();
        int account = NovagramHistoryStore.currentAccount();
        ArrayList<NovagramHistoryStore.DeletedRow> rows =
                NovagramHistoryStore.allDeletedRows(account, false);
        for (NovagramHistoryStore.DeletedRow row : rows) {
            try {
                JSONObject value = new JSONObject();
                if (row.snapshot != null && !row.snapshot.isEmpty()) {
                    try {
                        JSONObject parsed = new JSONObject(row.snapshot);
                        Iterator<String> keys = parsed.keys();
                        while (keys.hasNext()) {
                            String k = keys.next();
                            value.put(k, parsed.opt(k));
                        }
                    } catch (Throwable ignored) {
                    }
                }
                value.put("p", String.valueOf(NovagramHistoryStore.toWirePeerId(row.dialogId)));
                value.put("m", String.valueOf(row.mid));
                value.put("t", row.timestamp);
                result.put(value);
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        return result;
    }

    private static JSONArray toLocalJsonArray() {
        JSONArray result = new JSONArray();
        int account = NovagramHistoryStore.currentAccount();
        ArrayList<NovagramHistoryStore.DeletedRow> rows =
                NovagramHistoryStore.allDeletedRows(account, true);
        for (NovagramHistoryStore.DeletedRow row : rows) {
            try {
                JSONObject value = new JSONObject();
                value.put("p", String.valueOf(NovagramHistoryStore.toWirePeerId(row.dialogId)));
                value.put("m", String.valueOf(row.mid));
                value.put("t", row.timestamp);
                result.put(value);
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        return result;
    }

    private static Entry parseEntry(JSONObject value) {
        if (value == null) {
            return null;
        }
        try {
            String rawPeer = value.has("p") ? value.optString("p", "0") : value.optString("d", "0");
            long dialogId = NovagramHistoryStore.fromWirePeerId(Long.parseLong(rawPeer));
            int mid = (int) Long.parseLong(value.optString("m", "0"));
            if (dialogId == 0 || mid == 0) {
                return null;
            }
            return new Entry(dialogId, mid, value.optLong("t", 0L));
        } catch (Exception e) {
            return null;
        }
    }

    /** Applies the freshly merged entries to the currently visible chats. */
    public static void applyMergeResult(MergeResult result) {
        if (result == null) {
            return;
        }
        if (result.kept.isEmpty() && result.localDeleted.isEmpty()) {
            return;
        }
        int account = UserConfig.selectedAccount;
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return;
        }
        MessagesController controller = MessagesController.getInstance(account);

        HashMap<Long, ArrayList<Integer>> keptByDialog = new HashMap<>();
        for (Entry entry : result.kept) {
            ArrayList<Integer> mids = keptByDialog.get(entry.dialogId);
            if (mids == null) {
                mids = new ArrayList<>();
                keptByDialog.put(entry.dialogId, mids);
            }
            if (!mids.contains(entry.mid)) {
                mids.add(entry.mid);
            }
        }
        for (Map.Entry<Long, ArrayList<Integer>> entry : keptByDialog.entrySet()) {
            NotificationCenter.getInstance(account).postNotificationName(
                    NotificationCenter.messagesDeleted,
                    entry.getValue(),
                    channelIdFor(account, entry.getKey()),
                    false,
                    false);
        }

        if (!result.localDeleted.isEmpty()) {
            AndroidUtilities.runOnUIThread(() -> {
                for (Entry entry : result.localDeleted) {
                    ArrayList<Integer> mids = new ArrayList<>(1);
                    mids.add(entry.mid);
                    controller.deleteMessages(mids, null, null, entry.dialogId, 0, false, 0, true);
                }
            });
        }
    }

    private static long channelIdFor(int account, long dialogId) {
        if (DialogObject.isChatDialog(dialogId)) {
            TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-dialogId);
            if (ChatObject.isChannel(chat)) {
                return -dialogId;
            }
        }
        return 0;
    }
}
