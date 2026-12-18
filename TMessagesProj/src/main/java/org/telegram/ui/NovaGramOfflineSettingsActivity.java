package org.telegram.ui;

import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.novagram.NovagramOfflineCache;
import org.telegram.novagram.NovagramOfflinePreloader;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Offline-mode dashboard: shows the configured limits, live preload progress and what is actually
 * stored per chat, so the user can see which chats are being downloaded and how much space they take.
 */
public class NovaGramOfflineSettingsActivity extends UniversalFragment {

    private static final int BUTTON_LIMIT_MESSAGES = 1;
    private static final int BUTTON_LIMIT_CHAT_CACHE = 2;
    private static final int BUTTON_LIMIT_TOTAL_CACHE = 3;
    private static final int BUTTON_ONLY_WIFI = 4;
    private static final int BUTTON_LOAD_PHOTOS = 5;
    private static final int BUTTON_PRELOAD_ALL = 6;
    private static final int BUTTON_CLEAR_ALL = 7;
    private static final int BUTTON_REFRESH = 8;
    private static final int BUTTON_PENDING_READS = 9;
    private static final int BUTTON_KEEP_READ = 10;
    private static final int BUTTON_SYNC_FREQUENCY = 11;
    private static final int BUTTON_VIDEO_MAX_SIZE = 12;
    private static final int BUTTON_MANUAL_PARALLEL = 13;
    private static final int BUTTON_DOWNLOAD_MANAGER = 14;
    /** Chat rows use reserved id ranges so they never collide with the buttons above. */
    private static final int RUNNING_ROW_ID_BASE = 100000;
    private static final int CHAT_ROW_ID_BASE = 200000;

    /**
     * Each refresh parses every cached chat snapshot, so it stays well above the 2s a progress bar
     * would like: a tighter loop measurably slowed preloading writing to disk.
     */
    private static final int REFRESH_INTERVAL_MS = 5000;

    private final ArrayList<NovagramOfflineCache.ChatCacheInfo> chats = new ArrayList<>();
    private final ArrayList<NovagramOfflinePreloader.TaskSnapshot> runningTasks = new ArrayList<>();
    private final Map<Long, NovagramOfflinePreloader.TaskSnapshot> runningById = new HashMap<>();
    private final Map<Integer, NovagramOfflineCache.ChatCacheInfo> rowToChat = new HashMap<>();
    private final Map<Integer, NovagramOfflinePreloader.TaskSnapshot> rowToRunning = new HashMap<>();
    private NovagramOfflineCache.CacheStats stats;

    private boolean statsLoaded;
    private boolean statsRequestInFlight;
    private boolean refreshScheduled;
    private boolean resumed;
    private final Runnable refreshRunnable = this::refreshStats;

    @Override
    protected CharSequence getTitle() {
        return LocaleController.getString(R.string.NovagramOffTitle);
    }

    @Override
    public void onResume() {
        super.onResume();
        resumed = true;
        refreshStats();
        scheduleRefresh();
    }

    @Override
    public void onPause() {
        resumed = false;
        cancelRefresh();
        // Flush any coalesced offline-cache snapshot writes off the UI thread.
        NovagramOfflineCache.getInstance().flushPendingWritesAsync();
        super.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        resumed = false;
        cancelRefresh();
        super.onFragmentDestroy();
    }

    private void scheduleRefresh() {
        if (refreshScheduled || !resumed) {
            return;
        }
        refreshScheduled = true;
        AndroidUtilities.runOnUIThread(refreshRunnable, REFRESH_INTERVAL_MS);
    }

    private void cancelRefresh() {
        if (!refreshScheduled) {
            return;
        }
        refreshScheduled = false;
        AndroidUtilities.cancelRunOnUIThread(refreshRunnable);
    }

    private void refreshStats() {
        refreshScheduled = false;
        if (getParentActivity() == null) {
            return;
        }
        // A scan walks every cached chat file; skip re-entrant runs while the previous one is alive.
        if (statsRequestInFlight) {
            scheduleRefresh();
            return;
        }
        runningTasks.clear();
        runningTasks.addAll(NovagramOfflinePreloader.getInstance().getActiveTasksSnapshot());
        runningById.clear();
        for (NovagramOfflinePreloader.TaskSnapshot task : runningTasks) {
            runningById.put(task.dialogId, task);
        }
        statsRequestInFlight = true;
        NovagramOfflineCache.getInstance().collectStatsAsync((chatList, cacheStats) -> {
            statsRequestInFlight = false;
            if (getParentActivity() == null) {
                return;
            }
            chats.clear();
            chats.addAll(chatList);
            stats = cacheStats;
            statsLoaded = true;
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
            scheduleRefresh();
        });
    }

    private void updateList() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private String formatMb(int mb) {
        if (mb >= 1024 && mb % 1024 == 0) {
            return (mb / 1024) + " GB";
        }
        if (mb >= 1024) {
            return String.format(LocaleController.getInstance().getCurrentLocale(), "%.1f GB", mb / 1024f);
        }
        return mb + " MB";
    }

    private String syncFrequencyText(int minutes) {
        if (minutes <= 0) {
            return LocaleController.getString(R.string.NovagramOffSyncManual);
        }
        if (minutes < 60) {
            return LocaleController.formatString(R.string.NovagramOffMinShort, minutes);
        }
        if (minutes % 60 == 0) {
            return LocaleController.formatString(R.string.NovagramOffHourShort, minutes / 60);
        }
        return LocaleController.formatString(R.string.NovagramOffMinShort, minutes);
    }

    private String progressText(NovagramOfflinePreloader.TaskSnapshot task) {
        final int percent = task.target > 0
                ? Math.min(100, (int) (task.loaded * 100L / task.target))
                : 0;
        return task.loaded + " / " + task.target + " (" + percent + "%)";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final NovagramOfflineCache cache = NovagramOfflineCache.getInstance();

        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramOffLimits)));

        items.add(UItem.asButton(
                BUTTON_LIMIT_MESSAGES,
                LocaleController.getString(R.string.NovagramOffMsgsPerChat),
                String.valueOf(cache.getLimitMessagesPerChat())));

        items.add(UItem.asButton(
                BUTTON_LIMIT_CHAT_CACHE,
                LocaleController.getString(R.string.NovagramOffCachePerChat),
                formatMb(cache.getLimitChatCacheMb())));

        items.add(UItem.asButton(
                BUTTON_LIMIT_TOTAL_CACHE,
                LocaleController.getString(R.string.NovagramOffTotalLimit),
                formatMb(cache.getLimitTotalCacheMb())));

        items.add(UItem.asButton(
                BUTTON_KEEP_READ,
                LocaleController.getString(R.string.NovagramOffKeepRead),
                cache.getKeepReadMessages() > 0
                        ? String.valueOf(cache.getKeepReadMessages())
                        : LocaleController.getString(R.string.NovagramOffAll)));

        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramOffLimitsInfo)));

        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramOffDownload)));

        items.add(UItem.asButton(
                BUTTON_DOWNLOAD_MANAGER,
                LocaleController.getString(R.string.NovagramDlOpenManager),
                LocaleController.getString(R.string.NovagramDlOpenManagerSubtitle)));

        items.add(UItem.asCheck(BUTTON_ONLY_WIFI, LocaleController.getString(R.string.NovagramOffOnlyWifi))
                .setChecked(cache.isOnlyWifi()));

        items.add(UItem.asCheck(BUTTON_LOAD_PHOTOS, LocaleController.getString(R.string.NovagramOffLoadPhotos))
                .setChecked(cache.isLoadPhotos()));

        items.add(UItem.asButton(
                BUTTON_VIDEO_MAX_SIZE,
                LocaleController.getString(R.string.NovagramOffVideoLimit),
                cache.getVideoMaxSizeMb() + " MB"));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramOffVideoLimitInfo)));

        items.add(UItem.asButton(
                BUTTON_MANUAL_PARALLEL,
                LocaleController.getString(R.string.NovagramOffManualParallel),
                String.valueOf(cache.getManualParallelChats())));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramOffManualParallelInfo)));

        items.add(UItem.asButton(
                BUTTON_SYNC_FREQUENCY,
                LocaleController.getString(R.string.NovagramOffSyncFrequency),
                syncFrequencyText(cache.getBackgroundSyncIntervalMinutes())));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramOffSyncFrequencyInfo)));

        final int activeCount = runningTasks.size();
        items.add(UItem.asButton(
                BUTTON_PRELOAD_ALL,
                LocaleController.getString(R.string.NovagramOffDownloadAll),
                activeCount > 0
                        ? LocaleController.formatString(R.string.NovagramOffActive, activeCount)
                        : LocaleController.getString(R.string.NovagramOffIdle)));

        final int pendingReads = cache.getPendingReadCount(UserConfig.selectedAccount);
        if (pendingReads > 0) {
            items.add(UItem.asButton(
                    BUTTON_PENDING_READS,
                    LocaleController.getString(R.string.NovagramOffReadOffline),
                    LocaleController.formatString(R.string.NovagramOffQueued, pendingReads)));
            items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramOffPendingInfo)));
        }

        // Live progress of chats currently being downloaded.
        rowToRunning.clear();
        if (!runningTasks.isEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramOffDownloadingNow)));
            int nextId = RUNNING_ROW_ID_BASE;
            for (NovagramOfflinePreloader.TaskSnapshot task : runningTasks) {
                final int rowId = nextId++;
                rowToRunning.put(rowId, task);
                items.add(UItem.asButton(
                        rowId,
                        chatName(task.account, task.dialogId),
                        progressText(task)));
            }
        }

        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramOffCached)));

        if (stats != null) {
            final String total = AndroidUtilities.formatFileSize(stats.totalBytes)
                    + " / " + formatMb(cache.getLimitTotalCacheMb());
            items.add(UItem.asButton(
                    BUTTON_REFRESH,
                    LocaleController.getString(R.string.NovagramOffCacheSize),
                    total));
        } else {
            items.add(UItem.asButton(
                    BUTTON_REFRESH,
                    LocaleController.getString(R.string.NovagramOffCacheSize),
                    LocaleController.getString(R.string.NovagramOffCalculating)));
        }

        items.add(UItem.asButton(
                BUTTON_CLEAR_ALL,
                LocaleController.getString(R.string.NovagramOffClearCache),
                LocaleController.getString(R.string.NovagramOffAllChats)));

        if (!statsLoaded) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramOffCollecting)));
            return;
        }

        if (chats.isEmpty()) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramOffNothingCached)));
            return;
        }

        final String countText = LocaleController.formatString(R.string.NovagramOffStats, stats.chatCount, stats.messageCount);
        items.add(UItem.asShadow(countText));

        rowToChat.clear();
        int nextChatRow = CHAT_ROW_ID_BASE;
        for (NovagramOfflineCache.ChatCacheInfo info : chats) {
            NovagramOfflinePreloader.TaskSnapshot task = runningById.get(info.dialogId);
            final CharSequence value;
            if (task != null) {
                value = progressText(task);
            } else {
                final String messagesText = LocaleController.formatString(R.string.NovagramOffMsgsCount, info.messageCount);
                value = AndroidUtilities.formatFileSize(info.sizeBytes) + " · " + messagesText;
            }
            final String name = chatName(info.account, info.dialogId);
            final int rowId = nextChatRow++;
            rowToChat.put(rowId, info);
            items.add(UItem.asButton(
                    rowId,
                    info.excluded ? name + LocaleController.getString(R.string.NovagramOffOffSuffix) : name,
                    value));
        }
    }

    private String chatName(int account, long dialogId) {
        // The screenshot/anti-leak mode masks names in the chat list through UserObject. Calling
        // MessagesController.getPeerName() directly bypasses it, so this screen would have leaked the
        // real names of every cached chat while the rest of the app showed "Channel #1".
        if (org.telegram.novagram.NovagramConfig.isScreenshotMode) {
            boolean isUser = dialogId > 0;
            boolean isChannel = false;
            if (dialogId < 0) {
                try {
                    org.telegram.tgnet.TLRPC.Chat chat =
                            MessagesController.getInstance(account).getChat(-dialogId);
                    isChannel = chat != null && org.telegram.messenger.ChatObject.isChannel(chat);
                } catch (Throwable ignored) {
                }
            }
            return org.telegram.novagram.NovagramConfig.getMaskedName(dialogId, isUser, isChannel);
        }
        try {
            String name = MessagesController.getInstance(account).getPeerName(dialogId);
            if (name != null && !name.isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
        }
        return String.valueOf(dialogId);
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (getParentActivity() == null || getParentActivity().isFinishing()) {
            return;
        }
        final NovagramOfflineCache cache = NovagramOfflineCache.getInstance();

        if (item.id >= CHAT_ROW_ID_BASE) {
            final NovagramOfflineCache.ChatCacheInfo info = rowToChat.get(item.id);
            if (info != null) {
                showChatActions(info);
            }
            return;
        }
        if (item.id >= RUNNING_ROW_ID_BASE) {
            final NovagramOfflinePreloader.TaskSnapshot task = rowToRunning.get(item.id);
            if (task != null) {
                showRunningChatActions(task);
            }
            return;
        }

        switch (item.id) {
            case BUTTON_DOWNLOAD_MANAGER:
                presentFragment(new NovagramDownloadsActivity());
                break;

            case BUTTON_LIMIT_MESSAGES:
                showNumberPicker(
                        LocaleController.getString(R.string.NovagramOffMsgsPerChat),
                        cache.getLimitMessagesPerChat(),
                        NovagramOfflineCache.DEFAULT_MESSAGES_PER_CHAT,
                        cache::setLimitMessagesPerChat,
                        new int[]{100, 250, 500, 1000, 2000, 5000, 10000});
                break;

            case BUTTON_LIMIT_CHAT_CACHE:
                showNumberPicker(
                        LocaleController.getString(R.string.NovagramOffCachePerChat),
                        cache.getLimitChatCacheMb(),
                        NovagramOfflineCache.DEFAULT_CHAT_CACHE_MB,
                        cache::setLimitChatCacheMb,
                        new int[]{8, 16, 24, 48, 64, 128, 256});
                break;

            case BUTTON_LIMIT_TOTAL_CACHE:
                showNumberPicker(
                        LocaleController.getString(R.string.NovagramOffTotalLimit),
                        cache.getLimitTotalCacheMb(),
                        NovagramOfflineCache.DEFAULT_TOTAL_CACHE_MB,
                        cache::setLimitTotalCacheMb,
                        new int[]{256, 512, 1024, 2048, 4096, 8192});
                break;

            case BUTTON_ONLY_WIFI:
                cache.setOnlyWifi(!cache.isOnlyWifi());
                updateList();
                break;

            case BUTTON_LOAD_PHOTOS:
                cache.setLoadPhotos(!cache.isLoadPhotos());
                updateList();
                break;

            case BUTTON_VIDEO_MAX_SIZE:
                showNumberPicker(
                        LocaleController.getString(R.string.NovagramOffVideoLimit),
                        cache.getVideoMaxSizeMb(),
                        NovagramOfflineCache.DEFAULT_VIDEO_MAX_SIZE_MB,
                        cache::setVideoMaxSizeMb,
                        new int[]{5, 10, 25, 50, 100, 250});
                break;

            case BUTTON_MANUAL_PARALLEL:
                showNumberPicker(
                        LocaleController.getString(R.string.NovagramOffManualParallel),
                        cache.getManualParallelChats(),
                        NovagramOfflineCache.DEFAULT_MANUAL_PARALLEL_CHATS,
                        cache::setManualParallelChats,
                        new int[]{1, 2, 3, 4, 6, 8});
                break;

            case BUTTON_SYNC_FREQUENCY: {
                final int[] presets = new int[]{5, 15, 30, 60, 180, 360, 0};
                final int current = cache.getBackgroundSyncIntervalMinutes();
                final String[] labels = new String[presets.length];
                for (int i = 0; i < presets.length; i++) {
                    labels[i] = syncFrequencyText(presets[i]) + (presets[i] == current ? " \u2713" : "");
                }
                AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                builder.setTitle(LocaleController.getString(R.string.NovagramOffSyncFrequency));
                builder.setItems(labels, (dialog, which) -> {
                    cache.setBackgroundSyncIntervalMinutes(presets[which]);
                    if (presets[which] > 0) {
                        // Without a new trigger a switched-on schedule would otherwise wait for the
                        // next reconnect/message event before the first background sync.
                        NovagramOfflinePreloader.getInstance().scheduleBackgroundSync(UserConfig.selectedAccount);
                    }
                    updateList();
                    AndroidUtilities.runOnUIThread(this::refreshStats, 300);
                });
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                showDialog(builder.create());
                break;
            }

            case BUTTON_KEEP_READ:
                // 0 is "keep everything": trimming read history was what dropped the messages the
                // user had already read ("offline mode does not save everything that was read").
                showNumberPicker(
                        LocaleController.getString(R.string.NovagramOffKeepRead),
                        cache.getKeepReadMessages(),
                        NovagramOfflineCache.DEFAULT_KEEP_READ_MESSAGES,
                        cache::setKeepReadMessages,
                        new int[]{100, 200, 500, 1000, 5000});
                break;

            case BUTTON_PRELOAD_ALL: {
                final int account = UserConfig.selectedAccount;
                if (!org.telegram.messenger.ApplicationLoader.isNetworkOnline()) {
                    BulletinFactory.of(this).createSimpleBulletin(
                            R.raw.error,
                            LocaleController.getString(R.string.NovagramOffNoNetwork)).show();
                    return;
                }
                NovagramOfflinePreloader.getInstance().startPreloadAll(account);
                BulletinFactory.of(this).createSimpleBulletin(
                        R.raw.contact_check,
                        LocaleController.getString(R.string.NovagramOffStarted)).show();
                AndroidUtilities.runOnUIThread(this::refreshStats, 1000);
                break;
            }

            case BUTTON_CLEAR_ALL: {
                        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                builder.setTitle(LocaleController.getString(R.string.NovagramOffClearTitle));
                builder.setMessage(LocaleController.getString(R.string.NovagramOffClearMessage2));
                builder.setPositiveButton(LocaleController.getString(R.string.NovagramOffClear), (dialog, which) -> {
                    cache.clearCache();
                    chats.clear();
                    stats = null;
                    statsLoaded = false;
                    updateList();
                    BulletinFactory.of(this).createSimpleBulletin(
                            R.drawable.msg_delete,
                            LocaleController.getString(R.string.NovagramOffCleared)).show();
                    AndroidUtilities.runOnUIThread(this::refreshStats, 500);
                });
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                showDialog(builder.create());
                break;
            }

            case BUTTON_REFRESH:
                statsLoaded = false;
                updateList();
                refreshStats();
                break;

            case BUTTON_PENDING_READS: {
                // Force the flush right away instead of waiting for the next connection event.
                org.telegram.messenger.MessagesController.getInstance(UserConfig.selectedAccount)
                        .flushPendingOfflineReads();
                updateList();
                AndroidUtilities.runOnUIThread(this::refreshStats, 500);
                break;
            }
        }
    }

    private void showChatActions(NovagramOfflineCache.ChatCacheInfo target) {
        final NovagramOfflineCache cache = NovagramOfflineCache.getInstance();
        final NovagramOfflinePreloader preloader = NovagramOfflinePreloader.getInstance();
        final boolean optedIn = cache.isChatOptedIn(target.dialogId);
        final String name = chatName(target.account, target.dialogId);

        CharSequence[] options = new CharSequence[]{
                preloader.isPreloading(target.account, target.dialogId)
                        ? LocaleController.getString(R.string.NovagramOffStopDownload)
                        : LocaleController.getString(R.string.NovagramOffDownloadAgain),
                optedIn
                        ? LocaleController.getString(R.string.NovagramOffDisableAccess)
                        : LocaleController.getString(R.string.NovagramOffEnableAccess),
                LocaleController.getString(R.string.NovagramOffDeleteChatCache)
        };

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(name);
        builder.setItems(options, (dialog, which) -> {
            if (which == 0) {
                if (preloader.isPreloading(target.account, target.dialogId)) {
                    preloader.cancelPreload(target.account, target.dialogId);
                } else {
                    cache.setChatOptedIn(target.dialogId, true);
                    preloader.startPreload(target.dialogId, target.account);
                }
            } else if (which == 1) {
                if (optedIn) {
                    // Stop the running preload before deleting the snapshot so it cannot keep
                    // downloading or rewrite the chat after access is disabled.
                    preloader.cancelPreload(target.account, target.dialogId);
                }
                cache.setChatOptedIn(target.dialogId, !optedIn);
            } else if (which == 2) {
                cache.clearChatCacheAsync(target.account, target.dialogId);
            }
            AndroidUtilities.runOnUIThread(this::refreshStats, 500);
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    /** Long-press-free quick action for a chat that is downloading right now: stop or restart. */
    private void showRunningChatActions(NovagramOfflinePreloader.TaskSnapshot task) {
        final String name = chatName(task.account, task.dialogId);
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(name);
        builder.setMessage(LocaleController.formatString(R.string.NovagramOffDownloaded, progressText(task)));
        builder.setPositiveButton(LocaleController.getString(R.string.NovagramOffStop), (dialog, which) -> {
            NovagramOfflinePreloader.getInstance().cancelPreload(task.account, task.dialogId);
            AndroidUtilities.runOnUIThread(this::refreshStats, 300);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showNumberPicker(
            CharSequence title,
            int current,
            int defaultValue,
            java.util.function.IntConsumer setter,
            int[] presets) {
        final String[] labels = new String[presets.length + 1];
        for (int i = 0; i < presets.length; i++) {
            labels[i] = String.valueOf(presets[i]) + (current == presets[i] ? " ✓" : "");
        }
        labels[presets.length] = LocaleController.formatString(R.string.NovagramOffResetTo, defaultValue);

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(title);
        builder.setItems(labels, (dialog, which) -> {
            if (which == presets.length) {
                setter.accept(defaultValue);
            } else {
                setter.accept(presets[which]);
            }
            statsLoaded = false;
            updateList();
            AndroidUtilities.runOnUIThread(this::refreshStats, 300);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
