package org.telegram.novagram;

import android.content.Intent;
import android.content.IntentFilter;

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
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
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
    private static final long BACKGROUND_SYNC_COOLDOWN_MS = 60_000L;
    /** Same pass, but on battery: downloads are what drains the phone, so give it more slack. */
    private static final long BACKGROUND_SYNC_COOLDOWN_BATTERY_MS = 10 * 60_000L;
    /**
     * Minimum number of cached messages for a chat to count as fully synced. A chat holding only a
     * handful of messages (e.g. the one or two that arrived live) must still be preloaded.
     */
    private static final long REQUEST_TIMEOUT_SECONDS = 45;
    private static final int MAX_CONSECUTIVE_TIMEOUTS = 3;
    private static final int MIN_SYNCED_HISTORY_DEPTH = 30;
    /**
     * Upper bound for photos queued per chat. Each photo is ~100 KB, so an uncapped run over a
     * 10000-message chat would queue thousands of downloads with PRIORITY_LOW and starve the queue.
     * Kept at 2000 so a chat with ~2000 unread still gets all of its recent photos.
     */
    private static final int MAX_PHOTOS_PER_CHAT = 2000;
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

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    // User-triggered preloads must not sit behind background sync for dozens of chats.
    private final ExecutorService manualExecutor = Executors.newSingleThreadExecutor();
    private final ConcurrentHashMap<Long, PreloadTask> activeTasks = new ConcurrentHashMap<>();
    private final AtomicBoolean backgroundSyncScheduled = new AtomicBoolean(false);
    private final ConcurrentHashMap<Integer, Long> lastBackgroundSyncTime = new ConcurrentHashMap<>();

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

        PendingPhoto(int account, long dialogId, int messageId, int w, int h) {
            this(account, dialogId, messageId, w, h, false);
        }

        PendingPhoto(int account, long dialogId, int messageId, int w, int h, boolean isDoc) {
            this.account = account;
            this.dialogId = dialogId;
            this.messageId = messageId;
            this.w = w;
            this.h = h;
            this.isDoc = isDoc;
        }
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
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(account).addObserver(new NotificationCenter.NotificationCenterDelegate() {
            @Override
            public void didReceivedNotification(int id, int notifyingAccount, Object... args) {
                if (id != NotificationCenter.fileLoaded || args == null || args.length < 2) {
                    return;
                }
                if (!(args[0] instanceof String)) {
                    return;
                }
                String fileName = (String) args[0];
                PendingPhoto pending = pendingPhotos.remove(fileName);
                if (pending == null) {
                    // FileLoader downloads photo locations under a per-server scoped name
                    // ("<volume>_<local>_s<hash>.jpg", see scopedFileLocationName), while the
                    // preloader queued the plain "<volume>_<local>.jpg". Without this fallback the
                    // path of every freshly downloaded photo was dropped and offline bubbles stayed
                    // empty.
                    String unscoped = stripServerScope(fileName);
                    if (unscoped != null) {
                        pending = pendingPhotos.remove(unscoped);
                    }
                }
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
        }, NotificationCenter.fileLoaded));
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
    public void trackMediaDownload(int account, long dialogId, int messageId, String attachFileName, String locationKey, boolean isDoc, int w, int h) {
        if (messageId <= 0) {
            return;
        }
        ensurePhotoListener(account);
        PendingPhoto pending = new PendingPhoto(account, dialogId, messageId, w, h, isDoc);
        if (attachFileName != null && !attachFileName.isEmpty()) {
            pendingPhotos.put(attachFileName, pending);
        }
        if (locationKey != null && !locationKey.isEmpty()) {
            pendingPhotos.put(locationKey, pending);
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
        PreloadTask task = activeTasks.get(dialogId);
        return task != null && !task.cancelled.get();
    }

    public String getStatus(long dialogId) {
        PreloadTask task = activeTasks.get(dialogId);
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

    /** Currently running preloads, newest state first order is not guaranteed. */
    public ArrayList<TaskSnapshot> getActiveTasksSnapshot() {
        ArrayList<TaskSnapshot> result = new ArrayList<>();
        for (Map.Entry<Long, PreloadTask> entry : activeTasks.entrySet()) {
            PreloadTask task = entry.getValue();
            if (task == null || task.cancelled.get()) {
                continue;
            }
            result.add(new TaskSnapshot(task.dialogId, task.account, task.loadedCount, task.targetCount));
        }
        return result;
    }

    public void cancelPreload(long dialogId) {
        PreloadTask task = activeTasks.get(dialogId);
        if (task != null) {
            task.cancelled.set(true);
            int requestToken = task.requestToken;
            if (requestToken != 0) {
                ConnectionsManager.getInstance(task.account).cancelRequest(requestToken, true);
            }
            activeTasks.remove(dialogId, task);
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
        if (isPreloading(dialogId)) {
            return;
        }
        TLRPC.Dialog dialog = MessagesController.getInstance(account).dialogs_dict.get(dialogId);
        // messages.getHistory returns messages NEWER than nothing and older as offset_id grows: a
        // non-zero offset_id would skip the unread block entirely and download already-read history.
        // Starting at 0 (the newest message) and walking back gives exactly the unread messages plus
        // READ_TAIL_MESSAGES read ones, which is what the user asked for.
        int unread = effectiveUnreadCount(account, dialog);
        final int chatLimit = NovagramOfflineCache.getInstance().getLimitMessagesPerChat();
        int keepRead = NovagramOfflineCache.getInstance().getKeepReadMessages();
        int target = unread + (keepRead > 0 ? keepRead : READ_TAIL_MESSAGES);
        // Never fetch more history than the cache will actually keep: saveMessages() truncates the
        // snapshot to the per-chat message limit, so a larger target only wasted traffic.
        target = Math.min(target, chatLimit);

        PreloadTask task = new PreloadTask(dialogId, account, target, 0, true);
        activeTasks.put(dialogId, task);

        manualExecutor.execute(() -> runPreload(task));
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
                if (dialog != null && dialog.id != 0 && !DialogObject.isEncryptedDialog(dialog.id) && cache.isChatOptedIn(dialog.id)) {
                    if (isPreloading(dialog.id)) {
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

    public void scheduleBackgroundSync(int account) {
        if (!UserConfig.getInstance(account).isClientActivated()) {
            return;
        }
        if (!ApplicationLoader.isNetworkOnline() || ConnectionsManager.getInstance(account).getConnectionState() != ConnectionsManager.ConnectionStateConnected) {
            return;
        }
        NovagramOfflineCache cache = NovagramOfflineCache.getInstance();
        if (cache.isOnlyWifi() && !NovagramProxyHelper.isWifi()) {
            return;
        }
        // Preloading is pure background work: with the screen off and the phone unplugged it only
        // burns battery and mobile traffic, and the user cannot see any of the result. The sync is
        // retried on the next trigger (screen on, charger, new message, reconnect).
        if (isScreenOffAndDischarging()) {
            return;
        }
        Long lastTime = lastBackgroundSyncTime.get(account);
        long cooldown = BACKGROUND_SYNC_COOLDOWN_MS;
        if (!isCharging()) {
            // On battery the pass is much cheaper: the download itself is what drains the phone.
            cooldown = BACKGROUND_SYNC_COOLDOWN_BATTERY_MS;
        }
        if (lastTime != null && System.currentTimeMillis() - lastTime < cooldown) {
            return;
        }
        if (!backgroundSyncScheduled.compareAndSet(false, true)) {
            return;
        }

        AndroidUtilities.runOnUIThread(() -> {
            try {
                ArrayList<TLRPC.Dialog> allDialogs = MessagesController.getInstance(account).getAllDialogs();
                if (allDialogs == null || allDialogs.isEmpty()) {
                    backgroundSyncScheduled.set(false);
                    // The app can request sync before dialogs finish loading during startup. Retry
                    // once later rather than silently leaving the offline cache empty for the session.
                    AndroidUtilities.runOnUIThread(() -> scheduleBackgroundSync(account), 5000);
                    return;
                }
                final List<TLRPC.Dialog> snapshot = new ArrayList<>(allDialogs);
                executor.execute(() -> runBackgroundSync(account, snapshot));
                // Trim read tails on every sync pass: chats that are already "fully synced" skip
                // preloading entirely, so trimming only inside preload never ran for them and old
                // snapshots kept the whole per-chat limit (10000 messages with 600 unread).
                // Throttled: the pass re-read and rewrote every chat snapshot, including chats whose
                // read marker had not moved since the last pass.
                NovagramOfflineCache.getInstance().trimReadTailsThrottled(account);
            } catch (Throwable t) {
                backgroundSyncScheduled.set(false);
                FileLog.e(t);
            }
        });
    }

    private static volatile boolean cachedCharging = false;
    private static volatile long cachedChargingTime;

    /** Charging state, cached for a minute: reading it costs a sticky-broadcast binder call. */
    static boolean isCharging() {
        long now = System.currentTimeMillis();
        if (now - cachedChargingTime < 60_000L) {
            return cachedCharging;
        }
        boolean charging = false;
        try {
            Intent status = ApplicationLoader.applicationContext.registerReceiver(
                    null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (status != null) {
                int plugged = status.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0);
                int level = status.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
                int scale = status.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1);
                // Treat "practically full" as charging: preloading then costs nothing.
                charging = plugged != 0 || (level > 0 && scale > 0 && level >= scale * 0.95f);
            }
        } catch (Throwable ignore) {
        }
        cachedCharging = charging;
        cachedChargingTime = now;
        return charging;
    }

    /** True when the screen is off and the phone is on battery, i.e. background work is wasted. */
    private static boolean isScreenOffAndDischarging() {
        return !ApplicationLoader.isScreenOn && !isCharging();
    }

    private void runBackgroundSync(int account, List<TLRPC.Dialog> dialogs) {
        try {
            NovagramOfflineCache cache = NovagramOfflineCache.getInstance();
            List<TLRPC.Dialog> prioritized = new ArrayList<>();
            for (TLRPC.Dialog d : dialogs) {
                if (d == null || d.id == 0 || DialogObject.isEncryptedDialog(d.id) || !cache.isChatOptedIn(d.id)) {
                    continue;
                }
                if (d.unread_count > 0) {
                    prioritized.add(d);
                }
            }
            for (TLRPC.Dialog d : dialogs) {
                if (d == null || d.id == 0 || DialogObject.isEncryptedDialog(d.id) || !cache.isChatOptedIn(d.id)) {
                    continue;
                }
                if (d.unread_count <= 0) {
                    prioritized.add(d);
                }
            }

            int syncedCount = 0;
            for (TLRPC.Dialog dialog : prioritized) {
                if (syncedCount >= MAX_BACKGROUND_DIALOGS) {
                    break;
                }
                if (!ApplicationLoader.isNetworkOnline() || ConnectionsManager.getInstance(account).getConnectionState() != ConnectionsManager.ConnectionStateConnected) {
                    break;
                }
                if (cache.isOnlyWifi() && !NovagramProxyHelper.isWifi()) {
                    break;
                }
                // Stop mid-pass if the screen went off on battery: the user sees nothing, and the
                // remaining dialogs will be picked up on the next trigger.
                if (isScreenOffAndDischarging()) {
                    break;
                }
                if (isPreloading(dialog.id)) {
                    continue;
                }

                int keepRead = cache.getKeepReadMessages();
                int effectiveUnread = effectiveUnreadCount(account, dialog);
                int target = effectiveUnread + (keepRead > 0 ? keepRead : READ_TAIL_MESSAGES);
                target = Math.min(target, cache.getLimitMessagesPerChat());

                int lastSynced = cache.getLastSyncedMessageId(account, dialog.id);
                int neededDepth = Math.max(MIN_SYNCED_HISTORY_DEPTH, Math.min(effectiveUnread, cache.getLimitMessagesPerChat()));
                if (dialog.top_message > 0 && lastSynced >= dialog.top_message
                        && cache.getCachedMessageCount(account, dialog.id) >= neededDepth) {
                    continue;
                }
                // stopAtMsgId is intentionally 0: history is always fetched newest-first from
                // offset_id = 0, so the newest message is in the very first batch and passing the
                // watermark here aborted the loop after that single batch (the chat ended up with
                // roughly one page of history instead of the requested depth). The loop already
                // terminates on targetCount, an empty response or the network going away.
                PreloadTask task = new PreloadTask(dialog.id, account, target, 0);
                activeTasks.put(dialog.id, task);
                runPreload(task);
                syncedCount++;
                Thread.sleep(250);
            }
            lastBackgroundSyncTime.put(account, System.currentTimeMillis());
        } catch (InterruptedException ignored) {
        } catch (Throwable t) {
            FileLog.e(t);
        } finally {
            backgroundSyncScheduled.set(false);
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
                if (u == null) {
                    u = MessagesStorage.getInstance(account).getUserSync(dialogId);
                }
                if (u != null) {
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

    private void runPreload(PreloadTask task) {
        long dialogId = task.dialogId;
        int account = task.account;
        int offsetId = 0;
        final int limit = 100;
        int consecutiveErrors = 0;
        int queuedPhotos = 0;

        try {
            NovagramOfflineCache cache = NovagramOfflineCache.getInstance();
            boolean loadPhotos = cache.isLoadPhotos();
            boolean wifiCheck = !cache.isOnlyWifi() || NovagramProxyHelper.isWifi();

            while (!task.cancelled.get() && task.loadedCount < task.targetCount) {
                if (!ApplicationLoader.isNetworkOnline()) {
                    break;
                }
                // Only background passes yield to the battery: a manual preload was asked for by the
                // user and must run to completion even if they turned the screen off.
                if (!task.manual && isScreenOffAndDischarging()) {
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
                    if (consecutiveErrors >= 3) break;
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
                        Thread.sleep((waitSec + 2) * 1000L);
                        continue;
                    } else {
                        FileLog.e("Preloader error: " + errText);
                        break;
                    }
                }

                TLRPC.messages_Messages res = resHolder[0];
                if (res == null || res.messages.isEmpty()) {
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

                java.util.HashMap<Long, String> senderNameMap = new java.util.HashMap<>();
                if (res.users != null) {
                    for (TLRPC.User u : res.users) {
                        if (u != null && u.id != 0) {
                            String name = org.telegram.messenger.UserObject.getUserName(u);
                            if (name != null && !name.isEmpty()) {
                                senderNameMap.put(u.id, name);
                            }
                        }
                    }
                }
                if (res.chats != null) {
                    for (TLRPC.Chat c : res.chats) {
                        if (c != null && c.id != 0 && c.title != null && !c.title.isEmpty()) {
                            senderNameMap.put(-c.id, c.title);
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
                    if (task.stopAtMsgId > 0 && msg.id <= task.stopAtMsgId) {
                        reachedStopId = true;
                    }
                    MessageObject mo = new MessageObject(account, msg, false, false);
                    NovagramOfflineCache.CachedMessage cm = new NovagramOfflineCache.CachedMessage();
                    cm.account = account;
                    cm.dialogId = dialogId;
                    cm.messageId = msg.id;
                    cm.date = msg.date;
                    cm.text = mo.messageText != null ? mo.messageText.toString() : (msg.message != null ? msg.message : "");
                    cm.out = msg.out;
                    cm.fromId = msg.from_id != null ? MessageObject.getPeerId(msg.from_id) : (msg.out ? UserConfig.getInstance(account).getClientUserId() : (dialogId > 0 ? dialogId : 0));
                    if (dialogId < 0 && org.telegram.messenger.ChatObject.isForum(MessagesController.getInstance(account).getChat(-dialogId))) {
                        cm.topicId = (int) MessageObject.getTopicId(account, msg, true);
                    }
                    if (msg.post_author != null && !msg.post_author.isEmpty()) {
                        cm.senderName = msg.post_author;
                    } else if (cm.fromId != 0) {
                        cm.senderName = senderNameMap.get(cm.fromId);
                        if (cm.senderName == null || cm.senderName.isEmpty()) {
                            String peerName = MessagesController.getInstance(account).getPeerName(cm.fromId);
                            if (peerName != null && !peerName.isEmpty() && !"DELETED".equals(peerName)) {
                                cm.senderName = peerName;
                            }
                        }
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
                                    && loadPhotos && wifiCheck && queuedPhotos < MAX_PHOTOS_PER_CHAT) {
                                ensurePhotoListener(account);
                                ImageLocation imgLoc = ImageLocation.getForPhoto(photoSize, photo);
                                PendingPhoto pp = new PendingPhoto(account, dialogId, msg.id, photoSize.w, photoSize.h, false);
                                pendingPhotos.put(fileName, pp);
                                if (imgLoc != null) {
                                    String locKey = imgLoc.getKey(mo, null, false);
                                    if (locKey != null && !locKey.isEmpty()) {
                                        pendingPhotos.put(locKey, pp);
                                    }
                                }
                                FileLoader.getInstance(account).loadFile(imgLoc, mo, null, FileLoader.PRIORITY_LOW, 1);
                                queuedPhotos++;
                            }
                        }
                    } else if (msg.media != null && msg.media.document != null) {
                        TLRPC.Document doc = msg.media.document;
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
                            File docFile = FileLoader.getInstance(account).getPathToMessage(msg);
                            if ((docFile == null || !docFile.exists()) && doc != null) {
                                docFile = FileLoader.getInstance(account).getPathToAttach(doc, true);
                            }
                            if (docFile != null && docFile.exists() && docFile.length() > 0) {
                                cm.docPath = docFile.getAbsolutePath();
                            } else if (loadPhotos && wifiCheck && queuedPhotos < MAX_PHOTOS_PER_CHAT && cm.docFileName != null && !cm.docFileName.isEmpty()) {
                                ensurePhotoListener(account);
                                pendingPhotos.put(cm.docFileName, new PendingPhoto(account, dialogId, msg.id, cm.docW, cm.docH, true));
                                FileLoader.getInstance(account).loadFile(doc, mo, FileLoader.PRIORITY_LOW, 1);
                                queuedPhotos++;
                            }
                        }
                    }
                    batchList.add(cm);
                }

                // Batch-save all messages in memory with a single disk write
                cache.saveMessages(account, dialogId, batchList);
                if (maxFetchedId > 0) {
                    cache.setLastSyncedMessageId(account, dialogId, maxFetchedId);
                }

                task.loadedCount += res.messages.size();
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.d("NovagramOffline: preload batch dialog=" + dialogId + " loaded=" + task.loadedCount + "/" + task.targetCount + " queuedMedia=" + queuedPhotos + " loadPhotos=" + loadPhotos + " wifi=" + wifiCheck);
                }
                offsetId = res.messages.get(res.messages.size() - 1).id;

                notifyProgress(dialogId, task.loadedCount, task.targetCount);

                if (reachedStopId) {
                    break;
                }

                // Anti-flood rate limit
                Thread.sleep(300);
            }
        } catch (InterruptedException ignored) {
        } catch (Throwable t) {
            FileLog.e(t);
        } finally {
            activeTasks.remove(dialogId);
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
            notifyComplete(dialogId, task.loadedCount);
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
