package org.telegram.novagram;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class NovagramOfflinePreloader {

    private static final int MAX_BACKGROUND_DIALOGS = 40;
    private static final long BACKGROUND_SYNC_INTERVAL_MIN_MS = 60_000L;
    private static final long REQUEST_TIMEOUT_SECONDS = 20;
    private static final int MAX_CONSECUTIVE_TIMEOUTS = 3;
    /**
     * Upper bound for photos queued per chat. Each photo is ~100 KB, so an uncapped run over a
     * 10000-message chat would queue thousands of downloads with PRIORITY_LOW and starve the queue.
     * Kept at 2000 so a chat with ~2000 unread still gets all of its recent photos.
     */
    private static final int MAX_PHOTOS_PER_CHAT = 2000;
    /**
     * Background preloads are capped lower than manual ones so one automatic pass cannot fill the
     * whole cache, but high enough to cover a typical media-heavy chat (was 80, which left almost
     * all photos undownloaded offline).
     */
    private static final int MAX_BACKGROUND_PHOTOS_PER_CHAT = 400;
    /** Upper bound for chat/sender avatars queued per preload run so one huge chat cannot flood FileLoader. */
    private static final int MAX_AVATARS_PER_RUN = 250;
    /** Tracking map cap (each media is stored under its attach name and location key). */
    private static final int MAX_PENDING_PHOTO_ENTRIES = 40000;
    /**
     * Read history kept behind the unread block. The user asked for "no more than 100 read
     * messages": everything unread is downloaded, and only this many already-read messages sit
     * above it for context. The per-chat message limit still caps the total.
     */
    private static final int READ_TAIL_MESSAGES = 100;
    /** Upper bound for a manual "preload all" run, so it cannot monopolise the preload executor. */
    private static final int MAX_PRELOAD_ALL_DIALOGS = 60;

    private static NovagramOfflinePreloader instance;

    public static synchronized NovagramOfflinePreloader getInstance() {
        if (instance == null) {
            instance = new NovagramOfflinePreloader();
        }
        return instance;
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "NovagramOfflineBackground");
        t.setDaemon(true);
        return t;
    });
    // User-triggered preloads must not sit behind background sync for dozens of chats. The pool has
    // one thread per configurable parallel slot; acquireManualSlot() gates how many run at once.
    private final ExecutorService manualExecutor = Executors.newFixedThreadPool(
            NovagramOfflineCache.MANUAL_PARALLEL_CHATS_UPPER_BOUND, r -> {
                Thread t = new Thread(r, "NovagramOfflineManual");
                t.setDaemon(true);
                return t;
            });
    private final Object manualGate = new Object();
    private int manualActiveCount;
    private final Set<String> preloadedAvatars = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, PreloadTask> activeTasks = new ConcurrentHashMap<>();
    private final Set<Integer> backgroundSyncAccounts = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<Integer, Integer> emptyDialogRetries = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Long> lastBackgroundSyncTime = new ConcurrentHashMap<>();
    private final Set<Integer> backgroundSyncScheduled = ConcurrentHashMap.newKeySet();

    private static String taskKey(int account, long dialogId) {
        return account + "_" + dialogId;
    }

    private static boolean isE2eeDialog(int account, long dialogId) {
        if (dialogId <= 0) {
            return false;
        }
        long ownerId = UserConfig.getInstance(account).getClientUserId();
        return org.telegram.novagram.NovagramE2EE.isE2EEActive(ownerId, dialogId);
    }

    /**
     * Photos are downloaded asynchronously, so their path is unknown while the snapshot is written.
     * Pending downloads are tracked here and patched into the cache once fileLoaded arrives.
     */
    private final ConcurrentHashMap<String, PendingPhoto> pendingPhotos = new ConcurrentHashMap<>();
    private final Set<Integer> photoListenerAccounts = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private static class PendingPhoto {
        final int account;
        final long dialogId;
        final int messageId;
        final int w;
        final int h;
        final boolean isDoc;
        final String primaryKey;
        final String altKey;
        final TLRPC.PhotoSize photoSize;
        final TLRPC.Document document;

        PendingPhoto(int account, long dialogId, int messageId, int w, int h, boolean isDoc, String primaryKey, String altKey, TLRPC.PhotoSize photoSize, TLRPC.Document document) {
            this.account = account;
            this.dialogId = dialogId;
            this.messageId = messageId;
            this.w = w;
            this.h = h;
            this.isDoc = isDoc;
            this.primaryKey = primaryKey;
            this.altKey = altKey;
            this.photoSize = photoSize;
            this.document = document;
        }
    }

    private PendingPhoto takePendingPhoto(String fileName) {
        if (fileName == null) return null;
        PendingPhoto pending = pendingPhotos.remove(fileName);
        if (pending == null) {
            String unscoped = stripServerScope(fileName);
            if (unscoped != null) {
                pending = pendingPhotos.remove(unscoped);
            }
        }
        if (pending != null) {
            if (pending.primaryKey != null) pendingPhotos.remove(pending.primaryKey, pending);
            if (pending.altKey != null) pendingPhotos.remove(pending.altKey, pending);
        }
        return pending;
    }

    /**
     * ImageLoader posts fileLoaded on the per-account NotificationCenter bus as
     * (location, finalFile). NotificationCenter.addObserver() throws "addObserver allowed only
     * from MAIN thread" when called from the preload executor, so registration must bounce to the
     * UI thread and the callback must hand disk writes back to updatePhotoPathAsync().
     */
    private void ensurePhotoListener(int account) {
        if (!photoListenerAccounts.add(account)) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.NotificationCenterDelegate delegate = new NotificationCenter.NotificationCenterDelegate() {
                @Override
                public void didReceivedNotification(int id, int notifyingAccount, Object... args) {
                    if (args == null || args.length == 0 || !(args[0] instanceof String)) {
                        return;
                    }
                    String fileName = (String) args[0];
                    if (id == NotificationCenter.fileLoadFailed) {
                        takePendingPhoto(fileName);
                        return;
                    }
                    if (id != NotificationCenter.fileLoaded || args.length < 2) {
                        return;
                    }
                    PendingPhoto pending = takePendingPhoto(fileName);
                    if (pending == null) {
                        return;
                    }
                    File file = null;
                    if (args[1] instanceof File) {
                        file = (File) args[1];
                    } else if (args[1] instanceof String) {
                        file = new File((String) args[1]);
                    }
                    if (file == null || !file.exists()) {
                        return;
                    }
                    if (BuildVars.LOGS_ENABLED) {
                        FileLog.d("NovagramOffline: fileLoaded dialog=" + pending.dialogId + " msg=" + pending.messageId + " isDoc=" + pending.isDoc + " path=" + file.getAbsolutePath());
                    }
                    if (pending.isDoc) {
                        NovagramOfflineCache.getInstance().updateDocPathAsync(
                                pending.account, pending.dialogId, pending.messageId,
                                file.getAbsolutePath(), pending.w, pending.h);
                    } else {
                        NovagramOfflineCache.getInstance().updatePhotoPathAsync(
                                pending.account, pending.dialogId, pending.messageId,
                                file.getAbsolutePath(), pending.w, pending.h);
                    }
                }
            };
            NotificationCenter.getInstance(account).addObserver(delegate, NotificationCenter.fileLoaded);
            NotificationCenter.getInstance(account).addObserver(delegate, NotificationCenter.fileLoadFailed);
        });
    }

    /**
     * Removes the NovagramServers suffix from a downloaded file name. FileLoader stores photos as
     * "<volume>_<local>_s<hash>.<ext>" (see FileLoader.scopedFileLocationName) whereas
     * FileLoader.getAttachFileName() and the preloader's pending map use "<volume>_<local>.<ext>".
     * Returns null when the name has no such suffix.
     */
    private static String stripServerScope(String name) {
        if (name == null) {
            return null;
        }
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        int idx = base.lastIndexOf("_s");
        if (idx <= 0 || idx + 2 >= base.length()) {
            return null;
        }
        String scope = base.substring(idx + 2);
        for (int i = 0; i < scope.length(); i++) {
            char c = scope.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F') || c == '-';
            if (!hex) {
                return null;
            }
        }
        return base.substring(0, idx) + ext;
    }

    /**
     * Registers a photo/document download so its real on-disk path is patched into the offline
     * snapshot once FileLoader finishes. Used by the live cache path (NovagramOfflineCache), which
     * used to queue downloads without ever recording their paths.
     */
    public void trackMediaDownload(int account, long dialogId, int messageId, String attachFileName, String locationKey, boolean isDoc, int w, int h, TLRPC.PhotoSize photoSize, TLRPC.Document document) {
        if (messageId <= 0) {
            return;
        }
        ensurePhotoListener(account);
        if (pendingPhotos.size() > MAX_PENDING_PHOTO_ENTRIES) {
            // Do not cancel queued downloads when the tracking map grows: one manual preload queues
            // up to 2000 media (two keys each), and the old size>2000 cancel aborted the whole batch.
            // Evict tracking entries instead; the files keep downloading, only their late path patch
            // is skipped for the evicted entries.
            int remove = pendingPhotos.size() - MAX_PENDING_PHOTO_ENTRIES / 2;
            for (Map.Entry<String, PendingPhoto> entry : pendingPhotos.entrySet()) {
                if (remove-- <= 0) {
                    break;
                }
                pendingPhotos.remove(entry.getKey(), entry.getValue());
            }
        }
        String pKey = (attachFileName != null && !attachFileName.isEmpty()) ? attachFileName : null;
        String aKey = (locationKey != null && !locationKey.isEmpty()) ? locationKey : null;
        if (pKey == null && aKey == null) {
            return;
        }
        PendingPhoto pending = new PendingPhoto(account, dialogId, messageId, w, h, isDoc, pKey, aKey, photoSize, document);
        if (pKey != null) {
            pendingPhotos.put(pKey, pending);
        }
        if (aKey != null) {
            pendingPhotos.put(aKey, pending);
        }
    }

    /** Stops all queued offline-cache media downloads (photo/GIF/sticker). */
    public void cancelPendingMediaDownloads() {
        cancelPendingMediaDownloads(false);
    }

    private void cancelPendingMediaDownloads(boolean keepManual) {
        if (pendingPhotos.isEmpty()) {
            return;
        }
        final List<PendingPhoto> unique = new ArrayList<>(new HashSet<>(pendingPhotos.values()));
        for (PendingPhoto pending : unique) {
            if (keepManual) {
                PreloadTask active = activeTasks.get(taskKey(pending.account, pending.dialogId));
                if (active != null && active.manual && !active.cancelled.get()) {
                    continue;
                }
            }
            if (pending.primaryKey != null) {
                pendingPhotos.remove(pending.primaryKey, pending);
            }
            if (pending.altKey != null) {
                pendingPhotos.remove(pending.altKey, pending);
            }
            try {
                final FileLoader loader = FileLoader.getInstance(pending.account);
                if (pending.document != null) {
                    loader.cancelLoadFile(pending.document);
                }
                if (pending.photoSize != null) {
                    loader.cancelLoadFile(pending.photoSize);
                }
                if (pending.primaryKey != null) {
                    loader.cancelLoadFile(pending.primaryKey);
                }
                if (pending.altKey != null) {
                    loader.cancelLoadFile(pending.altKey);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** Stops all active preloads (manual and background) and cancels queued media downloads. */
    public void cancelAll() {
        final List<String> keys = new ArrayList<>(activeTasks.keySet());
        for (String key : keys) {
            PreloadTask task = activeTasks.remove(key);
            if (task == null) {
                continue;
            }
            task.cancelled.set(true);
            int token = task.requestToken;
            if (token != 0) {
                try {
                    ConnectionsManager.getInstance(task.account).cancelRequest(token, true);
                } catch (Throwable ignored) {
                }
            }
            Thread worker = task.workerThread;
            if (worker != null) {
                worker.interrupt();
            }
        }
        backgroundSyncAccounts.clear();
        cancelPendingMediaDownloads(false);
    }

    /** Stops all active preloads belonging to a single account (e.g. after logout). */
    public void cancelAccountPreloads(int account) {
        final String prefix = account + "_";
        final List<String> keys = new ArrayList<>(activeTasks.keySet());
        for (String key : keys) {
            if (!key.startsWith(prefix)) {
                continue;
            }
            PreloadTask task = activeTasks.remove(key);
            if (task == null) {
                continue;
            }
            task.cancelled.set(true);
            int token = task.requestToken;
            if (token != 0) {
                try {
                    ConnectionsManager.getInstance(task.account).cancelRequest(token, true);
                } catch (Throwable ignored) {
                }
            }
            Thread worker = task.workerThread;
            if (worker != null) {
                worker.interrupt();
            }
        }
        backgroundSyncAccounts.remove(account);
        if (!pendingPhotos.isEmpty()) {
            final List<PendingPhoto> unique = new ArrayList<>(new HashSet<>(pendingPhotos.values()));
            for (PendingPhoto pending : unique) {
                if (pending.account != account) {
                    continue;
                }
                if (pending.primaryKey != null) {
                    pendingPhotos.remove(pending.primaryKey, pending);
                }
                if (pending.altKey != null) {
                    pendingPhotos.remove(pending.altKey, pending);
                }
                try {
                    final FileLoader loader = FileLoader.getInstance(pending.account);
                    if (pending.document != null) loader.cancelLoadFile(pending.document);
                    if (pending.photoSize != null) loader.cancelLoadFile(pending.photoSize);
                    if (pending.primaryKey != null) loader.cancelLoadFile(pending.primaryKey);
                    if (pending.altKey != null) loader.cancelLoadFile(pending.altKey);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * Cancels automatic background preloads when the app leaves the foreground (the local proxy
     * is stopped at the same time), so no requests stay queued while the app is not in use.
     * User-triggered manual preloads are left alone.
     */
    public void cancelBackgroundPreloads() {
        final List<String> keys = new ArrayList<>(activeTasks.keySet());
        for (String key : keys) {
            PreloadTask task = activeTasks.get(key);
            if (task == null || task.manual) {
                continue;
            }
            activeTasks.remove(key, task);
            task.cancelled.set(true);
            int token = task.requestToken;
            if (token != 0) {
                try {
                    ConnectionsManager.getInstance(task.account).cancelRequest(token, true);
                } catch (Throwable ignored) {
                }
            }
            Thread worker = task.workerThread;
            if (worker != null) {
                worker.interrupt();
            }
        }
        backgroundSyncAccounts.clear();
        // Keep media queued by user-requested manual preloads: only background work was cancelled.
        cancelPendingMediaDownloads(true);
        NovagramOfflineCache.getInstance().flushPendingWritesAsync();
    }

    public void onScreenOff() {
        // Background offline preloads are controlled by the user-selected frequency setting,
        // not by the charging or screen state.
    }

    /** Acquires a manual parallel slot. Returns false when the task was cancelled while waiting. */
    private boolean acquireManualSlot(PreloadTask task) throws InterruptedException {
        synchronized (manualGate) {
            while (!task.cancelled.get()) {
                int max = NovagramOfflineCache.getInstance().getManualParallelChats();
                if (manualActiveCount < max) {
                    manualActiveCount++;
                    return true;
                }
                manualGate.wait(500);
            }
            return false;
        }
    }

    private void releaseManualSlot() {
        synchronized (manualGate) {
            if (manualActiveCount > 0) {
                manualActiveCount--;
            }
            manualGate.notifyAll();
        }
    }

    public interface PreloadListener {
        void onProgress(long dialogId, int loaded, int total);
        void onComplete(long dialogId, int totalLoaded);
    }

    private PreloadListener listener;

    public void setListener(PreloadListener listener) {
        this.listener = listener;
    }

    public static class PreloadTask {
        public final long dialogId;
        public final int account;
        public volatile int loadedCount;
        public final int targetCount;
        public final int stopAtMsgId;
        public final AtomicBoolean cancelled = new AtomicBoolean(false);
        public volatile int requestToken = 0;
        public volatile Thread workerThread = null;
        public volatile boolean started = false;
        /** True for user-requested preloads: those must not be paused by battery-saving guards. */
        public final boolean manual;

        public PreloadTask(long dialogId, int account, int targetCount) {
            this(dialogId, account, targetCount, 0);
        }

        public PreloadTask(long dialogId, int account, int targetCount, int stopAtMsgId) {
            this(dialogId, account, targetCount, stopAtMsgId, false);
        }

        public PreloadTask(long dialogId, int account, int targetCount, int stopAtMsgId, boolean manual) {
            this.dialogId = dialogId;
            this.account = account;
            this.targetCount = targetCount;
            this.stopAtMsgId = stopAtMsgId;
            this.manual = manual;
        }
    }

    public boolean isPreloading(long dialogId) {
        return isPreloading(UserConfig.selectedAccount, dialogId);
    }

    public boolean isPreloading(int account, long dialogId) {
        PreloadTask task = activeTasks.get(taskKey(account, dialogId));
        return task != null && !task.cancelled.get();
    }

    public String getStatus(long dialogId) {
        return getStatus(UserConfig.selectedAccount, dialogId);
    }

    public String getStatus(int account, long dialogId) {
        PreloadTask task = activeTasks.get(taskKey(account, dialogId));
        if (task != null && !task.cancelled.get()) {
            return task.loadedCount + " / " + task.targetCount;
        }
        return null;
    }

    /** Immutable snapshot of one running preload, used by the offline-mode settings screen. */
    public static class TaskSnapshot {
        public final long dialogId;
        public final int account;
        public final int loaded;
        public final int target;

        public TaskSnapshot(long dialogId, int account, int loaded, int target) {
            this.dialogId = dialogId;
            this.account = account;
            this.loaded = loaded;
            this.target = target;
        }
    }

    /** Currently running preloads, running tasks first, then queued ones. */
    public ArrayList<TaskSnapshot> getActiveTasksSnapshot() {
        ArrayList<PreloadTask> tasks = new ArrayList<>();
        for (Map.Entry<String, PreloadTask> entry : activeTasks.entrySet()) {
            PreloadTask task = entry.getValue();
            if (task == null || task.cancelled.get()) {
                continue;
            }
            tasks.add(task);
        }
        Collections.sort(tasks, (a, b) -> {
            if (a.started != b.started) {
                return a.started ? -1 : 1;
            }
            int byLoaded = Integer.compare(b.loadedCount, a.loadedCount);
            if (byLoaded != 0) {
                return byLoaded;
            }
            return Long.compare(a.dialogId, b.dialogId);
        });
        ArrayList<TaskSnapshot> result = new ArrayList<>(tasks.size());
        for (int i = 0; i < tasks.size(); i++) {
            PreloadTask task = tasks.get(i);
            result.add(new TaskSnapshot(task.dialogId, task.account, task.loadedCount, task.targetCount));
        }
        return result;
    }

    public void cancelPreload(long dialogId) {
        cancelPreload(UserConfig.selectedAccount, dialogId);
    }

    public void cancelPreload(int account, long dialogId) {
        String key = taskKey(account, dialogId);
        PreloadTask task = activeTasks.get(key);
        if (task != null) {
            task.cancelled.set(true);
            int requestToken = task.requestToken;
            if (requestToken != 0) {
                ConnectionsManager.getInstance(task.account).cancelRequest(requestToken, true);
            }
            Thread t = task.workerThread;
            if (t != null) {
                t.interrupt();
            }
            activeTasks.remove(key, task);
        }
    }

    private static int effectiveUnreadCount(int account, TLRPC.Dialog dialog) {
        if (dialog == null) {
            return 0;
        }
        if (dialog.id < 0) {
            TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-dialog.id);
            if (org.telegram.messenger.ChatObject.isForum(chat)) {
                ArrayList<TLRPC.TL_forumTopic> topics = MessagesController.getInstance(account).getTopicsController().getTopics(-dialog.id);
                if (topics != null && !topics.isEmpty()) {
                    int sum = 0;
                    for (int i = 0; i < topics.size(); i++) {
                        TLRPC.TL_forumTopic t = topics.get(i);
                        if (t != null && t.unread_count > 0) {
                            sum += t.unread_count;
                        }
                    }
                    if (sum > 0) {
                        return sum;
                    }
                }
            }
        }
        return dialog.unread_count;
    }

    public void startPreload(long dialogId, int account) {
        NovagramOfflineCache cache = NovagramOfflineCache.getInstance();
        if (dialogId == 0 || !cache.isChatOptedIn(dialogId)
                || NovagramChatVault.isLocked(account, dialogId)
                || isPreloading(account, dialogId) || isE2eeDialog(account, dialogId)
                || !ApplicationLoader.isNetworkOnline()
                || ConnectionsManager.getInstance(account).getConnectionState() != ConnectionsManager.ConnectionStateConnected) {
            return;
        }
        TLRPC.Dialog dialog = MessagesController.getInstance(account).dialogs_dict.get(dialogId);
        // messages.getHistory returns messages NEWER than nothing and older as offset_id grows: a
        // non-zero offset_id would skip the unread block entirely and download already-read history.
        // Starting at 0 (the newest message) and walking back gives exactly the unread messages plus
        // READ_TAIL_MESSAGES read ones, which is what the user asked for.
        int unread = effectiveUnreadCount(account, dialog);
        final int chatLimit = cache.getLimitMessagesPerChat();
        int keepRead = cache.getKeepReadMessages();
        int target = unread + (keepRead > 0 ? keepRead : READ_TAIL_MESSAGES);
        // Never fetch more history than the cache will actually keep: saveMessages() truncates the
        // snapshot to the per-chat message limit, so a larger target only wasted traffic.
        target = Math.min(target, chatLimit);

        PreloadTask task = new PreloadTask(dialogId, account, target, 0, true);
        final String key = taskKey(account, dialogId);
        PreloadTask existing = activeTasks.putIfAbsent(key, task);
        if (existing != null) {
            if (!existing.cancelled.get() || !activeTasks.replace(key, existing, task)) {
                return;
            }
        }

        manualExecutor.execute(() -> {
            boolean acquired = false;
            try {
                try {
                    acquired = acquireManualSlot(task);
                } catch (InterruptedException e) {
                    task.cancelled.set(true);
                    Thread.interrupted();
                }
                if (!acquired) {
                    activeTasks.remove(key, task);
                    notifyComplete(dialogId, task.loadedCount);
                    return;
                }
                runPreload(task);
            } finally {
                if (acquired) {
                    releaseManualSlot();
                }
            }
        });
    }

    public void startPreloadAll(int account) {
        if (!ApplicationLoader.isNetworkOnline()
                || ConnectionsManager.getInstance(account).getConnectionState() != ConnectionsManager.ConnectionStateConnected) {
            FileLog.e("Manual preload not started: network is offline or account is not connected");
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            ArrayList<TLRPC.Dialog> allDialogs = MessagesController.getInstance(account).getAllDialogs();
            if (allDialogs == null || allDialogs.isEmpty()) {
                // The settings button can be pressed while the dialog list is still loading. Retry a
                // few times instead of silently leaving the cache at 0 KB.
                scheduleManualPreloadRetry(account, 0);
                return;
            }
            List<TLRPC.Dialog> snapshot = new ArrayList<>(allDialogs);
            Collections.sort(snapshot, (a, b) -> Integer.compare(b.unread_count > 0 ? 1 : 0, a.unread_count > 0 ? 1 : 0));
            NovagramOfflineCache cache = NovagramOfflineCache.getInstance();
            // Bounded on purpose: every task is queued on the single preload executor and each one
            // sleeps between requests, so enqueueing the whole dialog list (thousands of chats) kept
            // that executor busy for hours and starved background sync, which shares it.
            int queued = 0;
            for (TLRPC.Dialog dialog : snapshot) {
                if (queued >= MAX_PRELOAD_ALL_DIALOGS) {
                    break;
                }
                if (dialog != null && dialog.id != 0 && !DialogObject.isEncryptedDialog(dialog.id)
                        && !isE2eeDialog(account, dialog.id) && cache.isChatOptedIn(dialog.id)) {
                    if (isPreloading(account, dialog.id)) {
                        continue;
                    }
                    startPreload(dialog.id, account);
                    queued++;
                }
            }
            if (queued == 0) {
                FileLog.e("Manual preload started no tasks: dialogs=" + snapshot.size()
                        + " optedInCache=" + NovagramOfflineCache.getInstance().getCacheSizeFormattedCached());
            } else {
                FileLog.d("Manual preload queued " + queued + " chats for account=" + account);
            }
        });
    }

    private void scheduleManualPreloadRetry(int account, int attempt) {
        if (attempt >= 6) {
            FileLog.e("Manual preload failed: dialog list is still empty after retries, account=" + account);
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            ArrayList<TLRPC.Dialog> dialogs = MessagesController.getInstance(account).getAllDialogs();
            if (dialogs == null || dialogs.isEmpty()) {
                scheduleManualPreloadRetry(account, attempt + 1);
            } else {
                startPreloadAll(account);
            }
        }, 5000);
    }

    private void scheduleBackgroundSyncAt(int account, long delayMs) {
        if (delayMs <= 0 || !backgroundSyncScheduled.add(account)) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            backgroundSyncScheduled.remove(account);
            scheduleBackgroundSync(account);
        }, delayMs);
    }

    public void scheduleBackgroundSync(int account) {
        if (!UserConfig.getInstance(account).isClientActivated()) {
            return;
        }
        // Repair snapshot sender names even on an offline cold start / dialog load; the call is
        // throttled and runs on the offline cache executor.
        NovagramOfflineCache.getInstance().maybeBackfillSenderNamesAsync(account);
        if (!ApplicationLoader.isNetworkOnline() || ConnectionsManager.getInstance(account).getConnectionState() != ConnectionsManager.ConnectionStateConnected) {
            return;
        }
        NovagramOfflineCache cache = NovagramOfflineCache.getInstance();
        if (cache.isOnlyWifi() && !NovagramProxyHelper.isWifi()) {
            return;
        }
        // Frequency is user-configurable in offline settings; 0 means manual-only mode.
        final int intervalMinutes = cache.getBackgroundSyncIntervalMinutes();
        if (intervalMinutes <= 0) {
            return;
        }
        final long intervalMs = Math.max(
                BACKGROUND_SYNC_INTERVAL_MIN_MS,
                intervalMinutes * 60_000L);
        Long lastTime = lastBackgroundSyncTime.get(account);
        if (lastTime != null) {
            final long elapsed = System.currentTimeMillis() - lastTime;
            if (elapsed < intervalMs) {
                scheduleBackgroundSyncAt(account, intervalMs - elapsed);
                return;
            }
        }
        if (!backgroundSyncAccounts.add(account)) {
            return;
        }

        AndroidUtilities.runOnUIThread(() -> {
            try {
                ArrayList<TLRPC.Dialog> allDialogs = MessagesController.getInstance(account).getAllDialogs();
                if (allDialogs == null || allDialogs.isEmpty()) {
                    backgroundSyncAccounts.remove(account);
                    int retries = emptyDialogRetries.merge(account, 1, Integer::sum);
                    if (retries <= 5) {
                        AndroidUtilities.runOnUIThread(() -> scheduleBackgroundSync(account), 5000L * retries);
                    }
                    return;
                }
                emptyDialogRetries.remove(account);
                final List<TLRPC.Dialog> snapshot = new ArrayList<>(allDialogs);
                executor.execute(() -> runBackgroundSync(account, snapshot));
                // Trim read tails on every sync pass: chats that are already "fully synced" skip
                // preloading entirely, so trimming only inside preload never ran for them and old
                // snapshots kept the whole per-chat limit (10000 messages with 600 unread).
                // Throttled: the pass re-read and rewrote every chat snapshot, including chats whose
                // read marker had not moved since the last pass.
                NovagramOfflineCache.getInstance().trimReadTailsThrottled(account);
            } catch (Throwable t) {
                backgroundSyncAccounts.remove(account);
                FileLog.e(t);
            }
        });
    }

    private void runBackgroundSync(int account, List<TLRPC.Dialog> dialogs) {
        try {
            NovagramOfflineCache cache = NovagramOfflineCache.getInstance();
            List<TLRPC.Dialog> prioritized = new ArrayList<>();
            for (TLRPC.Dialog d : dialogs) {
                if (d == null || d.id == 0 || DialogObject.isEncryptedDialog(d.id)
                        || NovagramChatVault.isLocked(account, d.id)
                        || isE2eeDialog(account, d.id) || !cache.isChatOptedIn(d.id)) {
                    continue;
                }
                if (d.unread_count > 0) {
                    prioritized.add(d);
                }
            }
            for (TLRPC.Dialog d : dialogs) {
                if (d == null || d.id == 0 || DialogObject.isEncryptedDialog(d.id)
                        || NovagramChatVault.isLocked(account, d.id)
                        || isE2eeDialog(account, d.id) || !cache.isChatOptedIn(d.id)) {
                    continue;
                }
                if (d.unread_count <= 0) {
                    prioritized.add(d);
                }
            }

            int syncedCount = 0;
            for (TLRPC.Dialog dialog : prioritized) {
                if (!backgroundSyncAccounts.contains(account)
                        || !UserConfig.getInstance(account).isClientActivated()) {
                    break;
                }
                if (syncedCount >= MAX_BACKGROUND_DIALOGS) {
                    break;
                }
                if (!ApplicationLoader.isNetworkOnline() || ConnectionsManager.getInstance(account).getConnectionState() != ConnectionsManager.ConnectionStateConnected) {
                    break;
                }
                if (cache.isOnlyWifi() && !NovagramProxyHelper.isWifi()) {
                    break;
                }
                if (cache.getBackgroundSyncIntervalMinutes() <= 0) {
                    // Switched to manual-only while this pass was running.
                    break;
                }
                if (isPreloading(account, dialog.id)) {
                    continue;
                }

                int keepRead = cache.getKeepReadMessages();
                int effectiveUnread = effectiveUnreadCount(account, dialog);
                int target = effectiveUnread + (keepRead > 0 ? keepRead : READ_TAIL_MESSAGES);
                target = Math.min(target, cache.getLimitMessagesPerChat());

                int lastSynced = cache.getSyncedTopMessageId(account, dialog.id);
                if (dialog.top_message > 0 && lastSynced >= dialog.top_message) {
                    continue;
                }
                // stopAtMsgId is intentionally 0: history is always fetched newest-first from
                // offset_id = 0, so the newest message is in the very first batch and passing the
                // watermark here aborted the loop after that single batch (the chat ended up with
                // roughly one page of history instead of the requested depth). The loop already
                // terminates on targetCount, an empty response or the network going away.
                PreloadTask task = new PreloadTask(dialog.id, account, target, 0);
                final String key = taskKey(account, dialog.id);
                PreloadTask existing = activeTasks.putIfAbsent(key, task);
                if (existing != null && (!existing.cancelled.get() || !activeTasks.replace(key, existing, task))) {
                    continue;
                }
                runPreload(task);
                syncedCount++;
                final int intervalMin = cache.getBackgroundSyncIntervalMinutes();
                Thread.sleep(intervalMin >= 180 ? 1500L : (intervalMin >= 60 ? 1000L : 600L));
            }
            lastBackgroundSyncTime.put(account, System.currentTimeMillis());
        } catch (InterruptedException ignored) {
        } catch (Throwable t) {
            FileLog.e(t);
        } finally {
            backgroundSyncAccounts.remove(account);
            final int intervalMin = NovagramOfflineCache.getInstance().getBackgroundSyncIntervalMinutes();
            if (intervalMin > 0) {
                scheduleBackgroundSyncAt(account, Math.max(BACKGROUND_SYNC_INTERVAL_MIN_MS, intervalMin * 60_000L));
            }
        }
    }

    private TLRPC.InputPeer resolveInputPeer(int account, long dialogId) {
        MessagesController controller = MessagesController.getInstance(account);
        TLRPC.InputPeer peer = controller.getInputPeer(dialogId);
        if (peer == null || peer instanceof TLRPC.TL_inputPeerEmpty
                || (peer instanceof TLRPC.TL_inputPeerChannel && ((TLRPC.TL_inputPeerChannel) peer).access_hash == 0)
                || (peer instanceof TLRPC.TL_inputPeerUser && ((TLRPC.TL_inputPeerUser) peer).access_hash == 0)) {
            if (dialogId > 0) {
                TLRPC.User u = controller.getUser(dialogId);
                if (u == null || NovagramOfflineCache.isPlaceholderUser(u) || UserObject.isDeleted(u)) {
                    // Never use a synthetic min/access_hash=0 placeholder as a real input peer;
                    // load the real account row from SQLite instead.
                    u = MessagesStorage.getInstance(account).getUserSync(dialogId);
                }
                if (u != null && !NovagramOfflineCache.isPlaceholderUser(u) && !UserObject.isDeleted(u)) {
                    controller.putUser(u, true);
                    peer = controller.getInputPeer(dialogId);
                }
            } else if (dialogId < 0) {
                long chatId = -dialogId;
                TLRPC.Chat c = controller.getChat(chatId);
                if (c == null) {
                    c = MessagesStorage.getInstance(account).getChatSync(chatId);
                }
                if (c != null) {
                    controller.putChat(c, true);
                    peer = controller.getInputPeer(dialogId);
                }
            }
        }
        return peer;
    }

    /**
     * Queues a small chat/user avatar download into FileLoader's cache dir. The avatar renderer
     * (ImageLoader) resolves avatars from the same MEDIA_DIR_CACHE/<key>.jpg file, so once downloaded
     * here the chat list/header rows show real avatars offline instead of the placeholder.
     */
    private boolean preloadAvatar(int account, org.telegram.tgnet.TLObject peer) {
        if (peer == null) {
            return false;
        }
        long peerId;
        if (peer instanceof TLRPC.User) {
            peerId = ((TLRPC.User) peer).id;
        } else if (peer instanceof TLRPC.Chat) {
            peerId = -((TLRPC.Chat) peer).id;
        } else {
            return false;
        }
        if (peerId == 0) {
            return false;
        }
        String key = account + "_" + peerId;
        if (preloadedAvatars.size() > 4000) {
            preloadedAvatars.clear();
        }
        if (!preloadedAvatars.add(key)) {
            return false;
        }
        try {
            ImageLocation location = ImageLocation.getForUserOrChat(account, peer, ImageLocation.TYPE_SMALL);
            if (location == null) {
                return false;
            }
            String name = location.getKey(peer, null, true, account);
            if (name != null) {
                File cached = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), name + ".jpg");
                if (cached.exists() && cached.length() > 0) {
                    return false;
                }
            }
            FileLoader.getInstance(account).loadFile(location, peer, null, FileLoader.PRIORITY_LOW, 1);
            return true;
        } catch (Throwable t) {
            // Do not remember a peer whose avatar load could not even be queued; retry next pass.
            preloadedAvatars.remove(key);
            return false;
        }
    }

    private void runPreload(PreloadTask task) {
        long dialogId = task.dialogId;
        int account = task.account;
        int offsetId = 0;
        final int limit = 100;
        int consecutiveErrors = 0;
        int queuedPhotos = 0;
        int queuedAvatars = 0;
        int topFetchedId = 0;
        long runStart = System.currentTimeMillis();

        task.workerThread = Thread.currentThread();
        task.started = true;
        try {
            NovagramOfflineCache cache = NovagramOfflineCache.getInstance();
            boolean loadPhotos = cache.isLoadPhotos();
            boolean wifiCheck = !cache.isOnlyWifi() || NovagramProxyHelper.isWifi();
            final boolean diag = cache.isDiagnosticLogging();
            final int mediaCap = task.manual
                    ? MAX_PHOTOS_PER_CHAT
                    : MAX_BACKGROUND_PHOTOS_PER_CHAT;

            if (loadPhotos && wifiCheck && cache.isChatOptedIn(dialogId)) {
                try {
                    org.telegram.tgnet.TLObject peerObject = null;
                    if (dialogId > 0) {
                        TLRPC.User u = MessagesController.getInstance(account).getUser(dialogId);
                        if (u == null) {
                            u = MessagesStorage.getInstance(account).getUserSync(dialogId);
                        }
                        peerObject = u;
                    } else if (dialogId < 0) {
                        TLRPC.Chat c = MessagesController.getInstance(account).getChat(-dialogId);
                        if (c == null) {
                            c = MessagesStorage.getInstance(account).getChatSync(-dialogId);
                        }
                        peerObject = c;
                    }
                    if (peerObject != null && preloadAvatar(account, peerObject)) {
                        queuedAvatars++;
                    }
                } catch (Throwable ignored) {
                }
            }

            while (!task.cancelled.get() && task.loadedCount < task.targetCount
                    && cache.isChatOptedIn(dialogId)) {
                if (!ApplicationLoader.isNetworkOnline()
                        || ConnectionsManager.getInstance(account).getConnectionState() != ConnectionsManager.ConnectionStateConnected) {
                    FileLog.e("Preloader stopped: offline or disconnected dialogId=" + dialogId);
                    break;
                }

                TLRPC.InputPeer inputPeer = resolveInputPeer(account, dialogId);
                if (inputPeer == null || inputPeer instanceof TLRPC.TL_inputPeerEmpty) {
                    FileLog.e("Preloader cannot resolve inputPeer for dialogId=" + dialogId);
                    break;
                }

                TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
                req.peer = inputPeer;
                req.offset_id = offsetId;
                req.offset_date = 0;
                req.add_offset = 0;
                req.limit = Math.min(limit, task.targetCount - task.loadedCount);
                req.max_id = 0;
                req.min_id = 0;

                final CountDownLatch latch = new CountDownLatch(1);
                final TLRPC.messages_Messages[] resHolder = new TLRPC.messages_Messages[1];
                final TLRPC.TL_error[] errHolder = new TLRPC.TL_error[1];

                final int[] requestToken = {0};
                requestToken[0] = ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
                    task.requestToken = 0;
                    if (response instanceof TLRPC.messages_Messages) {
                        resHolder[0] = (TLRPC.messages_Messages) response;
                    } else if (error != null) {
                        errHolder[0] = error;
                    }
                    latch.countDown();
                });
                task.requestToken = requestToken[0];

                boolean completed = latch.await(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (!completed) {
                    int timedOutToken = task.requestToken;
                    task.requestToken = 0;
                    if (timedOutToken != 0) {
                        ConnectionsManager.getInstance(account).cancelRequest(timedOutToken, true);
                    }
                    consecutiveErrors++;
                    FileLog.e("Preloader timeout for dialogId=" + dialogId + " offset=" + offsetId + " attempt=" + consecutiveErrors);
                    if (consecutiveErrors >= MAX_CONSECUTIVE_TIMEOUTS) break;
                    continue;
                }

                if (errHolder[0] != null) {
                    String errText = errHolder[0].text != null ? errHolder[0].text : "unknown error";
                    FileLog.e("Preloader RPC failed for dialogId=" + dialogId + " offset=" + offsetId + ": " + errText);
                    if (errText.startsWith("FLOOD_WAIT_")) {
                        int waitSec = 5;
                        try {
                            waitSec = Integer.parseInt(errText.replaceAll("\\D+", ""));
                        } catch (Exception ignored) {}
                        if (waitSec > 120) {
                            FileLog.e("Preloader bailout on long FLOOD_WAIT_" + waitSec);
                            break;
                        }
                        long deadline = System.currentTimeMillis() + (waitSec + 2) * 1000L;
                        while (!task.cancelled.get()) {
                            long rem = deadline - System.currentTimeMillis();
                            if (rem <= 0) break;
                            Thread.sleep(Math.min(rem, 500L));
                        }
                        continue;
                    } else {
                        FileLog.e("Preloader error: " + errText);
                        break;
                    }
                }

                TLRPC.messages_Messages res = resHolder[0];
                if (res == null || res.messages.isEmpty()) {
                    if (!task.cancelled.get() && topFetchedId > 0) {
                        cache.flushPendingWrites(account, dialogId);
                        cache.setSyncedTopMessageId(account, dialogId, topFetchedId);
                    }
                    break;
                }

                consecutiveErrors = 0;

                // SQLite is a secondary cache. A database write failure must not prevent the JSON
                // offline snapshot from being saved below.
                try {
                    MessagesStorage.getInstance(account).putMessages(res, dialogId, 0, 0, false, 0, 0L);
                } catch (Throwable storageError) {
                    FileLog.e("Preloader SQLite write failed for dialogId=" + dialogId, storageError);
                }

                long batchStart = System.currentTimeMillis();
                java.util.HashMap<Long, String> senderNameMap = new java.util.HashMap<>();
                if (res.users != null) {
                    for (TLRPC.User u : res.users) {
                        if (u != null && u.id != 0) {
                            if (!UserObject.isDeleted(u) && !NovagramOfflineCache.isPlaceholderUser(u)) {
                                String name = org.telegram.messenger.UserObject.getUserName(u);
                                if (!NovagramOfflineCache.isMissingSenderName(name)) {
                                    senderNameMap.put(u.id, name);
                                }
                            }
                            if (loadPhotos && wifiCheck && queuedAvatars < MAX_AVATARS_PER_RUN && preloadAvatar(account, u)) {
                                queuedAvatars++;
                            }
                        }
                    }
                }
                if (res.chats != null) {
                    for (TLRPC.Chat c : res.chats) {
                        if (c != null && c.id != 0) {
                            if (!NovagramOfflineCache.isMissingSenderName(c.title)) {
                                senderNameMap.put(-c.id, c.title);
                            }
                            if (loadPhotos && wifiCheck && queuedAvatars < MAX_AVATARS_PER_RUN && preloadAvatar(account, c)) {
                                queuedAvatars++;
                            }
                        }
                    }
                }

                int maxFetchedId = 0;
                boolean reachedStopId = false;
                List<NovagramOfflineCache.CachedMessage> batchList = new ArrayList<>();
                for (TLRPC.Message msg : res.messages) {
                    if (msg.id > maxFetchedId) {
                        maxFetchedId = msg.id;
                    }
                    if (org.telegram.novagram.NovagramE2EE.isEncrypted(msg.message)) {
                        continue;
                    }
                    if (task.stopAtMsgId > 0 && msg.id <= task.stopAtMsgId) {
                        reachedStopId = true;
                    }
                    MessageObject mo = new MessageObject(account, msg, false, false);
                    NovagramOfflineCache.CachedMessage cm = new NovagramOfflineCache.CachedMessage();
                    cm.account = account;
                    cm.dialogId = dialogId;
                    cm.messageId = msg.id;
                    cm.date = msg.date;
                    // Use raw message text/caption instead of mo.messageText, which injects
                    // localized fallbacks like "Фотография" for captionless media.
                    cm.text = msg.message != null ? msg.message : "";
                    cm.out = msg.out;
                    if (msg.reply_to != null && msg.reply_to.reply_to_msg_id != 0) {
                        cm.replyToMsgId = msg.reply_to.reply_to_msg_id;
                    }
                    if (msg.edit_date > 0) {
                        cm.editDate = msg.edit_date;
                    }
                    cm.fromId = msg.from_id != null ? MessageObject.getPeerId(msg.from_id) : (msg.out ? UserConfig.getInstance(account).getClientUserId() : (dialogId > 0 ? dialogId : 0));
                    if (dialogId < 0 && org.telegram.messenger.ChatObject.isForum(MessagesController.getInstance(account).getChat(-dialogId))) {
                        cm.topicId = (int) MessageObject.getTopicId(account, msg, true);
                    }
                    cm.postAuthor = msg.post_author;
                    cm.post = msg.post;
                    if (cm.fromId != 0) {
                        cm.senderName = senderNameMap.get(cm.fromId);
                        if (NovagramOfflineCache.isMissingSenderName(cm.senderName)) {
                            String peerName = MessagesController.getInstance(account).getPeerName(cm.fromId);
                            if (!NovagramOfflineCache.isMissingSenderName(peerName)) {
                                cm.senderName = peerName;
                            } else {
                                cm.senderName = "";
                            }
                        }
                    }
                    if (NovagramOfflineCache.isMissingSenderName(cm.senderName)
                            && !NovagramOfflineCache.isMissingSenderName(msg.post_author)) {
                        // Channel signature is stored separately in postAuthor; use it only as a
                        // fallback display name when the real author/chat name is unavailable.
                        cm.senderName = msg.post_author.trim();
                    }

                    TLRPC.Photo photo = null;
                    if (msg.media != null) {
                        if (msg.media.photo != null) {
                            photo = msg.media.photo;
                        } else if (msg.media.webpage != null && msg.media.webpage.photo != null) {
                            photo = msg.media.webpage.photo;
                        }
                    }
                    if (photo != null) {
                        TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize());
                        File photoFile = FileLoader.getInstance(account).getPathToMessage(msg);
                        if ((photoFile == null || !photoFile.exists()) && photoSize != null) {
                            photoFile = FileLoader.getInstance(account).getPathToAttach(photoSize, true);
                        }
                        if (photoFile != null && photoFile.exists() && photoFile.length() > 0) {
                            cm.photoPath = photoFile.getAbsolutePath();
                        }
                        cm.photoId = photo.id;
                        cm.photoAccessHash = photo.access_hash;
                        cm.photoDc = photo.dc_id;
                        if (photo.file_reference != null) {
                            cm.photoReference = photo.file_reference;
                        }
                        if (photoSize != null) {
                            String fileName = FileLoader.getAttachFileName(photoSize);
                            cm.photoSizeType = photoSize.type;
                            if (photoSize.location != null) {
                                cm.photoVolume = photoSize.location.volume_id;
                                cm.photoLocal = photoSize.location.local_id;
                                if (photoSize.location.dc_id != 0) {
                                    cm.photoDc = photoSize.location.dc_id;
                                }
                                if (photoSize.location.file_reference != null) {
                                    cm.photoReference = photoSize.location.file_reference;
                                }
                            }
                            if (photoSize.w > 0 && photoSize.h > 0) {
                                cm.photoW = photoSize.w;
                                cm.photoH = photoSize.h;
                            }
                            if ((cm.photoPath == null || cm.photoPath.isEmpty())
                                    && loadPhotos && wifiCheck && queuedPhotos < mediaCap) {
                                ImageLocation imgLoc = ImageLocation.getForPhoto(photoSize, photo);
                                String locKey = imgLoc != null ? imgLoc.getKey(mo, null, false) : null;
                                trackMediaDownload(account, dialogId, msg.id, fileName, locKey, false, photoSize.w, photoSize.h, photoSize, null);
                                FileLoader.getInstance(account).loadFile(imgLoc, mo, null, FileLoader.PRIORITY_NORMAL, 1);
                                queuedPhotos++;
                            }
                        }
                    } else if (msg.media != null && msg.media.document != null) {
                        TLRPC.Document doc = msg.media.document;
                        if (NovagramOfflineCache.fillDocumentMeta(cm, doc)) {
                            File docFile = FileLoader.getInstance(account).getPathToMessage(msg);
                            if ((docFile == null || !docFile.exists()) && doc != null) {
                                docFile = FileLoader.getInstance(account).getPathToAttach(doc, true);
                            }
                            if (docFile != null && docFile.exists() && docFile.length() > 0) {
                                cm.docPath = docFile.getAbsolutePath();
                            } else if (loadPhotos && wifiCheck && queuedPhotos < mediaCap
                                    && cm.docFileName != null && !cm.docFileName.isEmpty()) {
                                if (cm.isVideo && !cache.shouldCacheVideo(doc.size)) {
                                    if (diag) {
                                        FileLog.d("NovagramOfflineDiag: skip large video dialog=" + dialogId + " msg=" + msg.id + " size=" + doc.size + " capMb=" + cache.getVideoMaxSizeMb());
                                    }
                                } else {
                                    trackMediaDownload(account, dialogId, msg.id, cm.docFileName, null, true, cm.docW, cm.docH, null, doc);
                                    FileLoader.getInstance(account).loadFile(doc, mo, cm.isSticker ? FileLoader.PRIORITY_NORMAL : FileLoader.PRIORITY_LOW, 1);
                                    if (!cm.isSticker) {
                                        queuedPhotos++;
                                    }
                                }
                            }
                        }
                    }
                    batchList.add(cm);
                }
                if (maxFetchedId > topFetchedId) {
                    topFetchedId = maxFetchedId;
                }

                // Batch-save all messages in memory with a single disk write
                if (task.cancelled.get() || !cache.isChatOptedIn(dialogId)) {
                    task.cancelled.set(true);
                    return;
                }
                cache.saveMessages(account, dialogId, batchList);
                task.loadedCount += res.messages.size();
                if (!task.cancelled.get() && task.loadedCount >= task.targetCount && topFetchedId > 0) {
                    cache.flushPendingWrites(account, dialogId);
                    cache.setSyncedTopMessageId(account, dialogId, topFetchedId);
                }
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.d("NovagramOffline: preload batch dialog=" + dialogId + " loaded=" + task.loadedCount + "/" + task.targetCount + " queuedMedia=" + queuedPhotos + " queuedAvatars=" + queuedAvatars + " loadPhotos=" + loadPhotos + " wifi=" + wifiCheck);
                }
                if (diag) {
                    FileLog.d("NovagramOfflineDiag: preload batch dialog=" + dialogId + " messages=" + res.messages.size()
                            + " saveQueue=" + (System.currentTimeMillis() - batchStart) + "ms");
                }
                offsetId = res.messages.get(res.messages.size() - 1).id;

                notifyProgress(dialogId, task.loadedCount, task.targetCount);

                if (reachedStopId) {
                    break;
                }

                // Anti-flood rate limit: background passes pause longer to keep CPU and proxy load low.
                if (task.manual) {
                    Thread.sleep(300);
                } else {
                    final int intervalMin = NovagramOfflineCache.getInstance().getBackgroundSyncIntervalMinutes();
                    Thread.sleep(intervalMin >= 180 ? 2000L : (intervalMin >= 60 ? 1200L : 800L));
                }
            }
            if (!task.cancelled.get() && cache.isChatOptedIn(dialogId) && dialogId < 0) {
                TLRPC.Chat forumChat = MessagesController.getInstance(account).getChat(-dialogId);
                if (org.telegram.messenger.ChatObject.isForum(forumChat)) {
                    preloadForumTopics(task, cache);
                }
            }
        } catch (InterruptedException ignored) {
        } catch (Throwable t) {
            FileLog.e(t);
        } finally {
            task.workerThread = null;
            Thread.interrupted();
            activeTasks.remove(taskKey(account, dialogId), task);
            // Flush this task's coalesced batch writes before finishing so no scheduled batch is lost
            // when the task stops or is cancelled; then trim the read tail.
            try {
                NovagramOfflineCache.getInstance().flushPendingWrites(account, dialogId);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            // Keep only unread + READ_TAIL_MESSAGES: fetching history always walks backwards from the
            // newest message, so a chat with a few unread would otherwise grow to the per-chat limit.
            try {
                TLRPC.Dialog finished = MessagesController.getInstance(account).dialogs_dict.get(dialogId);
                if (finished != null) {
                    Integer cachedReadMax = MessagesController.getInstance(account).dialogs_read_inbox_max.get(dialogId);
                    int readMax = Math.max(finished.read_inbox_max_id, cachedReadMax != null ? cachedReadMax : 0);
                    NovagramOfflineCache.getInstance().trimReadTail(account, dialogId, readMax, NovagramOfflineCache.getInstance().getKeepReadMessages());
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (NovagramOfflineCache.getInstance().isDiagnosticLogging()) {
                FileLog.d("NovagramOfflineDiag: preload done dialog=" + dialogId + " loaded=" + task.loadedCount
                        + "/" + task.targetCount + " manual=" + task.manual + " time=" + (System.currentTimeMillis() - runStart) + "ms");
            }
            notifyComplete(dialogId, task.loadedCount);
        }
    }

    private static final int MAX_FORUM_TOPICS_PER_CHAT = 20;

    /**
     * Fetches a bounded window for each active/unread forum topic so quieter topics are not left
     * empty offline when the flat chat history window is dominated by one busy topic.
     */
    private void preloadForumTopics(PreloadTask task, NovagramOfflineCache cache) throws InterruptedException {
        final long dialogId = task.dialogId;
        final int account = task.account;
        ArrayList<TLRPC.TL_forumTopic> rawTopics = MessagesController.getInstance(account)
                .getTopicsController().getTopics(-dialogId);
        if (rawTopics == null || rawTopics.isEmpty()) {
            return;
        }
        ArrayList<TLRPC.TL_forumTopic> topics = new ArrayList<>();
        for (int i = 0; i < rawTopics.size(); i++) {
            TLRPC.TL_forumTopic t = rawTopics.get(i);
            if (t != null && t.id > 1) {
                topics.add(t);
            }
        }
        if (topics.isEmpty()) {
            return;
        }
        Collections.sort(topics, (a, b) -> {
            int ua = a.unread_count > 0 ? 1 : 0;
            int ub = b.unread_count > 0 ? 1 : 0;
            if (ua != ub) {
                return Integer.compare(ub, ua);
            }
            return Integer.compare(b.top_message, a.top_message);
        });
        final int keepRead = cache.getKeepReadMessages() > 0 ? cache.getKeepReadMessages() : READ_TAIL_MESSAGES;
        final int maxTopics = Math.min(topics.size(), MAX_FORUM_TOPICS_PER_CHAT);
        int consecutiveTimeouts = 0;
        for (int ti = 0; ti < maxTopics; ti++) {
            if (task.cancelled.get() || !cache.isChatOptedIn(dialogId)
                    || !ApplicationLoader.isNetworkOnline()
                    || ConnectionsManager.getInstance(account).getConnectionState() != ConnectionsManager.ConnectionStateConnected) {
                break;
            }
            TLRPC.InputPeer inputPeer = resolveInputPeer(account, dialogId);
            if (inputPeer == null || inputPeer instanceof TLRPC.TL_inputPeerEmpty) {
                break;
            }
            TLRPC.TL_forumTopic topic = topics.get(ti);
            TLRPC.TL_messages_getReplies req = new TLRPC.TL_messages_getReplies();
            req.peer = inputPeer;
            req.msg_id = topic.id;
            req.limit = Math.min(100, Math.max(20, topic.unread_count + keepRead));

            final CountDownLatch latch = new CountDownLatch(1);
            final TLRPC.messages_Messages[] resHolder = new TLRPC.messages_Messages[1];
            final TLRPC.TL_error[] errHolder = new TLRPC.TL_error[1];
            int token = ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
                task.requestToken = 0;
                if (response instanceof TLRPC.messages_Messages) {
                    resHolder[0] = (TLRPC.messages_Messages) response;
                } else if (error != null) {
                    errHolder[0] = error;
                }
                latch.countDown();
            });
            if (latch.getCount() > 0) {
                task.requestToken = token;
            }
            if (!latch.await(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                int timedOut = task.requestToken;
                task.requestToken = 0;
                if (timedOut != 0) {
                    ConnectionsManager.getInstance(account).cancelRequest(timedOut, true);
                }
                consecutiveTimeouts++;
                if (consecutiveTimeouts >= MAX_CONSECUTIVE_TIMEOUTS) {
                    break;
                }
                continue;
            }
            if (errHolder[0] != null) {
                String errText = errHolder[0].text != null ? errHolder[0].text : "";
                if (errText.startsWith("FLOOD_WAIT_")) {
                    break;
                }
                continue;
            }
            TLRPC.messages_Messages res = resHolder[0];
            if (res == null || res.messages.isEmpty()) {
                continue;
            }
            consecutiveTimeouts = 0;
            try {
                MessagesStorage.getInstance(account).putMessages(res, dialogId, 0, 0, false, 0, 0L);
            } catch (Throwable storageError) {
                FileLog.e("Preloader topic SQLite write failed dialogId=" + dialogId + " topicId=" + topic.id, storageError);
            }
            java.util.HashMap<Long, String> senderNameMap = new java.util.HashMap<>();
            if (res.users != null) {
                for (TLRPC.User u : res.users) {
                    if (u != null && u.id != 0 && !UserObject.isDeleted(u) && !NovagramOfflineCache.isPlaceholderUser(u)) {
                        String name = UserObject.getUserName(u);
                        if (!NovagramOfflineCache.isMissingSenderName(name)) {
                            senderNameMap.put(u.id, name);
                        }
                    }
                }
            }
            if (res.chats != null) {
                for (TLRPC.Chat c : res.chats) {
                    if (c != null && c.id != 0 && !NovagramOfflineCache.isMissingSenderName(c.title)) {
                        senderNameMap.put(-c.id, c.title);
                    }
                }
            }
            List<NovagramOfflineCache.CachedMessage> batch = new ArrayList<>(res.messages.size());
            long myUid = UserConfig.getInstance(account).getClientUserId();
            for (TLRPC.Message msg : res.messages) {
                if (msg == null || NovagramE2EE.isEncrypted(msg.message)) {
                    continue;
                }
                NovagramOfflineCache.CachedMessage cm = new NovagramOfflineCache.CachedMessage();
                cm.account = account;
                cm.dialogId = dialogId;
                cm.messageId = msg.id;
                cm.date = msg.date;
                cm.text = msg.message != null ? msg.message : "";
                cm.out = msg.out;
                if (msg.reply_to != null && msg.reply_to.reply_to_msg_id != 0) {
                    cm.replyToMsgId = msg.reply_to.reply_to_msg_id;
                }
                if (msg.edit_date > 0) {
                    cm.editDate = msg.edit_date;
                }
                cm.topicId = topic.id;
                cm.fromId = msg.from_id != null ? MessageObject.getPeerId(msg.from_id) : (msg.out ? myUid : 0);
                cm.postAuthor = msg.post_author;
                cm.post = msg.post;
                if (cm.fromId != 0) {
                    String name = senderNameMap.get(cm.fromId);
                    if (NovagramOfflineCache.isMissingSenderName(name)) {
                        name = MessagesController.getInstance(account).getPeerName(cm.fromId);
                    }
                    cm.senderName = NovagramOfflineCache.isMissingSenderName(name) ? "" : name;
                }
                if (msg.media != null && msg.media.document != null) {
                    if (NovagramOfflineCache.fillDocumentMeta(cm, msg.media.document)) {
                        File docFile = FileLoader.getInstance(account).getPathToMessage(msg);
                        if (docFile == null || !docFile.exists()) {
                            docFile = FileLoader.getInstance(account).getPathToAttach(msg.media.document, true);
                        }
                        if (docFile != null && docFile.exists() && docFile.length() > 0) {
                            cm.docPath = docFile.getAbsolutePath();
                        }
                    }
                }
                batch.add(cm);
            }
            if (!batch.isEmpty() && !task.cancelled.get() && cache.isChatOptedIn(dialogId)) {
                cache.saveMessages(account, dialogId, batch);
            }
            Thread.sleep(task.manual ? 250L : 800L);
        }
    }

    private void notifyProgress(long dialogId, int loaded, int total) {
        AndroidUtilities.runOnUIThread(() -> {
            if (listener != null) {
                listener.onProgress(dialogId, loaded, total);
            }
            // Was posted on every batch: each one makes MainTabsActivity reload the profile avatar.
            postMainUserInfoChangedThrottled();
        });
    }

    private void notifyComplete(long dialogId, int totalLoaded) {
        AndroidUtilities.runOnUIThread(() -> {
            if (listener != null) {
                listener.onComplete(dialogId, totalLoaded);
            }
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged);
        });
    }

    private static volatile long lastMainUserInfoPost;
    private static final long MAIN_USER_INFO_THROTTLE_MS = 30_000L;

    /** Collapses the per-batch progress notifications into at most one per 30s. */
    private static void postMainUserInfoChangedThrottled() {
        long now = System.currentTimeMillis();
        if (now - lastMainUserInfoPost < MAIN_USER_INFO_THROTTLE_MS) {
            return;
        }
        lastMainUserInfoPost = now;
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged);
    }
}
