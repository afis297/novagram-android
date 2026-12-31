package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.novagram.NovagramConfig;
import org.telegram.novagram.NovagramDownloadManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.io.File;
import java.util.ArrayList;

/**
 * Download Manager screen: filter chips, live progress of downloads/uploads, and persisted recent
 * history. Polls {@link NovagramDownloadManager#snapshot()} on the UI thread; the fragment holds no
 * static references and cancels its refresh runnable when paused/destroyed.
 */
public class NovagramDownloadsActivity extends BaseFragment {

    private static final int TAB_ALL = 0;
    private static final int TAB_DOWNLOADING = 1;
    private static final int TAB_UPLOADING = 2;
    private static final int TAB_DONE = 3;
    private static final int TAB_FAILED = 4;

    private static final int REFRESH_INTERVAL_MS = 700;

    private final ArrayList<TextView> filterChips = new ArrayList<>();
    private final int[] filterTabs = {TAB_ALL, TAB_DOWNLOADING, TAB_UPLOADING, TAB_DONE, TAB_FAILED};
    private final int[] tabCounts = new int[5];

    private int filter = TAB_ALL;
    private LinearLayout listContainer;
    private ScrollView scrollView;
    private TextView pauseAllView;
    private TextView resumeAllView;
    private String lastSignature = "";
    private boolean fragmentResumed;
    private boolean refreshScheduled;
    private final Runnable refreshRunnable = () -> refresh(false);

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(LocaleController.getString(R.string.NovagramDlTitle));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout root = new FrameLayout(context);
        fragmentView = root;

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        root.addView(content, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        top.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        content.addView(top, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        HorizontalScrollView filterScroll = new HorizontalScrollView(context);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filterRow = new LinearLayout(context);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setPadding(0, 0, 0, AndroidUtilities.dp(4));
        filterScroll.addView(filterRow, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        top.addView(filterScroll, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        for (int tab : filterTabs) {
            addFilterChip(filterRow, tab);
        }

        HorizontalScrollView actionScroll = new HorizontalScrollView(context);
        actionScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actionsRow = new LinearLayout(context);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setPadding(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(2));
        actionScroll.addView(actionsRow, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        top.addView(actionScroll, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        pauseAllView = createHeaderAction(actionsRow,
                LocaleController.getString(R.string.NovagramDlPauseAll),
                Theme.key_windowBackgroundWhiteBlueHeader);
        pauseAllView.setOnClickListener(v -> {
            int count = NovagramDownloadManager.getInstance().pauseAllDownloads();
            if (count > 0) {
                showBulletin(R.string.NovagramDlPausedAll);
            }
            requestRefresh(true);
        });

        resumeAllView = createHeaderAction(actionsRow,
                LocaleController.getString(R.string.NovagramDlResumeAll),
                Theme.key_windowBackgroundWhiteBlueHeader);
        resumeAllView.setOnClickListener(v -> {
            int count = NovagramDownloadManager.getInstance().resumeAllDownloads();
            if (count > 0) {
                showBulletin(R.string.NovagramDlResumedAll);
            }
            requestRefresh(true);
        });

        TextView clearDoneView = createHeaderAction(actionsRow,
                LocaleController.getString(R.string.NovagramDlClearDone),
                Theme.key_windowBackgroundWhiteBlueHeader);
        clearDoneView.setOnClickListener(v -> {
            int count = NovagramDownloadManager.getInstance().clearCompleted();
            if (count > 0) {
                showBulletin(R.string.NovagramDlClearedDone);
            }
            requestRefresh(true);
        });

        TextView clearHistoryView = createHeaderAction(actionsRow,
                LocaleController.getString(R.string.NovagramDlClearHistory),
                Theme.key_text_RedRegular);
        clearHistoryView.setOnClickListener(v -> confirmClearHistory());

        scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        content.addView(scrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        listContainer = new LinearLayout(context);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8),
                AndroidUtilities.dp(8), AndroidUtilities.dp(16));
        scrollView.addView(listContainer, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        updateFilterChips();
        requestRefresh(true);
        return fragmentView;
    }

    private TextView createHeaderAction(LinearLayout row, String text, int colorKey) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextColor(getThemedColor(colorKey));
        view.setTextSize(13);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, AndroidUtilities.dp(6), AndroidUtilities.dp(16), AndroidUtilities.dp(6));
        row.addView(view, LayoutHelper.createLinear(
                LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        return view;
    }

    private void addFilterChip(LinearLayout row, int tab) {
        TextView chip = new TextView(getContext());
        chip.setTextSize(13);
        chip.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6),
                AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        LinearLayout.LayoutParams params = LayoutHelper.createLinear(
                LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        params.rightMargin = AndroidUtilities.dp(8);
        row.addView(chip, params);
        filterChips.add(chip);
        chip.setOnClickListener(v -> {
            if (filter != tab) {
                filter = tab;
                lastSignature = "";
                if (scrollView != null) {
                    scrollView.scrollTo(0, 0);
                }
                updateFilterChips();
                requestRefresh(true);
            }
        });
    }

    private int tabTitleRes(int tab) {
        switch (tab) {
            case TAB_DOWNLOADING:
                return R.string.NovagramDlTabDownloading;
            case TAB_UPLOADING:
                return R.string.NovagramDlTabUploading;
            case TAB_DONE:
                return R.string.NovagramDlTabDone;
            case TAB_FAILED:
                return R.string.NovagramDlTabFailed;
            case TAB_ALL:
            default:
                return R.string.NovagramDlTabAll;
        }
    }

    private void updateChipLabels() {
        for (int i = 0; i < filterChips.size(); i++) {
            int tab = filterTabs[i];
            String label = LocaleController.getString(tabTitleRes(tab));
            filterChips.get(i).setText(
                    LocaleController.formatString(R.string.NovagramDlTabLabel, label, tabCounts[tab]));
        }
    }

    private void updateFilterChips() {
        int[] shapeTabs = filterTabs;
        for (int i = 0; i < filterChips.size() && i < shapeTabs.length; i++) {
            TextView chip = filterChips.get(i);
            boolean selected = shapeTabs[i] == filter;
            chip.setTextColor(getThemedColor(selected
                    ? Theme.key_windowBackgroundWhiteBlueHeader
                    : Theme.key_windowBackgroundWhiteGrayText));
            chip.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(AndroidUtilities.dp(14));
            bg.setColor(selected
                    ? getThemedColor(Theme.key_windowBackgroundGray)
                    : Color.TRANSPARENT);
            chip.setBackground(bg);
        }
    }

    private void requestRefresh(boolean force) {
        cancelRefresh();
        refresh(force);
    }

    private void scheduleRefresh() {
        if (refreshScheduled || !fragmentResumed) {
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

    private boolean matchesFilter(NovagramDownloadManager.Entry entry) {
        boolean active = entry.status == NovagramDownloadManager.STATUS_QUEUED
                || entry.status == NovagramDownloadManager.STATUS_ACTIVE
                || entry.status == NovagramDownloadManager.STATUS_PAUSED;
        switch (filter) {
            case TAB_DOWNLOADING:
                return entry.direction == NovagramDownloadManager.DIRECTION_DOWNLOAD && active;
            case TAB_UPLOADING:
                return entry.direction == NovagramDownloadManager.DIRECTION_UPLOAD && active;
            case TAB_DONE:
                return entry.status == NovagramDownloadManager.STATUS_DONE;
            case TAB_FAILED:
                return entry.status == NovagramDownloadManager.STATUS_FAILED
                        || entry.status == NovagramDownloadManager.STATUS_CANCELED;
            case TAB_ALL:
            default:
                return true;
        }
    }

    private void refresh(boolean force) {
        refreshScheduled = false;
        if (getParentActivity() == null || listContainer == null) {
            return;
        }
        ArrayList<NovagramDownloadManager.Entry> all = NovagramDownloadManager.getInstance().snapshot();

        int[] counts = new int[5];
        counts[TAB_ALL] = all.size();
        boolean hasPausable = false;
        boolean hasPaused = false;
        ArrayList<NovagramDownloadManager.Entry> filtered = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            NovagramDownloadManager.Entry entry = all.get(i);
            boolean active = entry.status == NovagramDownloadManager.STATUS_QUEUED
                    || entry.status == NovagramDownloadManager.STATUS_ACTIVE
                    || entry.status == NovagramDownloadManager.STATUS_PAUSED;
            if (active && entry.direction == NovagramDownloadManager.DIRECTION_DOWNLOAD) {
                counts[TAB_DOWNLOADING]++;
                if (entry.status == NovagramDownloadManager.STATUS_PAUSED) {
                    hasPaused = true;
                } else {
                    hasPausable = true;
                }
            } else if (active && entry.direction == NovagramDownloadManager.DIRECTION_UPLOAD) {
                counts[TAB_UPLOADING]++;
            } else if (entry.status == NovagramDownloadManager.STATUS_DONE) {
                counts[TAB_DONE]++;
            } else if (entry.status == NovagramDownloadManager.STATUS_FAILED
                    || entry.status == NovagramDownloadManager.STATUS_CANCELED) {
                counts[TAB_FAILED]++;
            }
            if (matchesFilter(entry)) {
                filtered.add(entry);
            }
        }
        System.arraycopy(counts, 0, tabCounts, 0, counts.length);
        final boolean hasActive = counts[TAB_DOWNLOADING] > 0 || counts[TAB_UPLOADING] > 0;
        updateChipLabels();
        updateFilterChips();

        if (pauseAllView != null) {
            pauseAllView.setEnabled(hasPausable);
            pauseAllView.setAlpha(hasPausable ? 1f : 0.4f);
        }
        if (resumeAllView != null) {
            resumeAllView.setEnabled(hasPaused);
            resumeAllView.setAlpha(hasPaused ? 1f : 0.4f);
        }

        StringBuilder signatureBuilder = new StringBuilder();
        signatureBuilder.append(filter).append('|');
        for (int i = 0; i < filtered.size(); i++) {
            NovagramDownloadManager.Entry entry = filtered.get(i);
            signatureBuilder.append(entry.key).append(',')
                    .append(entry.status).append(',')
                    .append(entry.loaded).append(',')
                    .append(entry.size).append(',')
                    .append(entry.speed / 2048).append(',')
                    .append(entry.canRetry ? 1 : 0).append(',')
                    .append(entry.path != null ? entry.path.hashCode() : 0).append(',')
                    .append(entry.peerId).append(',')
                    .append(entry.kind != null ? entry.kind : "").append(',')
                    .append(entry.fileName != null ? entry.fileName.hashCode() : 0).append(';');
        }
        String signature = signatureBuilder.toString();
        if (!force && signature.equals(lastSignature)) {
            scheduleRefresh();
            return;
        }
        lastSignature = signature;

        int savedScrollY = scrollView != null ? scrollView.getScrollY() : 0;
        listContainer.removeAllViews();
        if (filtered.isEmpty()) {
            TextView empty = new TextView(getContext());
            empty.setText(emptyTextRes());
            empty.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
            empty.setTextSize(15);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(48),
                    AndroidUtilities.dp(16), AndroidUtilities.dp(48));
            listContainer.addView(empty, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        } else {
            for (int i = 0; i < filtered.size(); i++) {
                NovagramDownloadManager.Entry entry = filtered.get(i);
                View card = buildCard(entry);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                params.bottomMargin = AndroidUtilities.dp(8);
                listContainer.addView(card, params);
            }
        }
        if (savedScrollY > 0 && scrollView != null) {
            scrollView.post(() -> {
                try {
                    if (scrollView != null) {
                        scrollView.scrollTo(0, savedScrollY);
                    }
                } catch (Throwable ignored) {
                }
            });
        }
        scheduleRefresh();
    }

    private int emptyTextRes() {
        switch (filter) {
            case TAB_DOWNLOADING:
                return R.string.NovagramDlEmptyDownloading;
            case TAB_UPLOADING:
                return R.string.NovagramDlEmptyUploading;
            case TAB_DONE:
                return R.string.NovagramDlEmptyDone;
            case TAB_FAILED:
                return R.string.NovagramDlEmptyFailed;
            case TAB_ALL:
            default:
                return R.string.NovagramDlEmptyAll;
        }
    }

    private String kindLabel(String kind) {
        if (NovagramDownloadManager.KIND_VIDEO.equals(kind)) {
            return LocaleController.getString(R.string.NovagramDlKindVideo);
        }
        if (NovagramDownloadManager.KIND_AUDIO.equals(kind)) {
            return LocaleController.getString(R.string.NovagramDlKindAudio);
        }
        if (NovagramDownloadManager.KIND_VOICE.equals(kind)) {
            return LocaleController.getString(R.string.NovagramDlKindVoice);
        }
        if (NovagramDownloadManager.KIND_ROUND.equals(kind)) {
            return LocaleController.getString(R.string.NovagramDlKindRound);
        }
        if (NovagramDownloadManager.KIND_PHOTO.equals(kind)) {
            return LocaleController.getString(R.string.NovagramDlKindPhoto);
        }
        if (NovagramDownloadManager.KIND_GIF.equals(kind)) {
            return LocaleController.getString(R.string.NovagramDlKindGif);
        }
        if (NovagramDownloadManager.KIND_DOCUMENT.equals(kind)) {
            return LocaleController.getString(R.string.NovagramDlKindDocument);
        }
        return LocaleController.getString(R.string.NovagramDlKindFile);
    }

    private String statusLabel(NovagramDownloadManager.Entry entry) {
        switch (entry.status) {
            case NovagramDownloadManager.STATUS_QUEUED:
                return LocaleController.getString(R.string.NovagramDlStatusQueued);
            case NovagramDownloadManager.STATUS_ACTIVE:
                return LocaleController.getString(entry.direction == NovagramDownloadManager.DIRECTION_UPLOAD
                        ? R.string.NovagramDlStatusUploading
                        : R.string.NovagramDlStatusDownloading);
            case NovagramDownloadManager.STATUS_PAUSED:
                return LocaleController.getString(R.string.NovagramDlStatusPaused);
            case NovagramDownloadManager.STATUS_DONE:
                return LocaleController.getString(R.string.NovagramDlStatusDone);
            case NovagramDownloadManager.STATUS_FAILED:
                return LocaleController.getString(R.string.NovagramDlStatusFailed);
            case NovagramDownloadManager.STATUS_CANCELED:
            default:
                return LocaleController.getString(R.string.NovagramDlStatusCanceled);
        }
    }

    private String peerName(int account, long peerId) {
        if (peerId == 0) {
            return "";
        }
        if (NovagramConfig.isScreenshotMode) {
            boolean isUser = peerId > 0;
            boolean isChannel = false;
            if (peerId < 0) {
                try {
                    TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-peerId);
                    isChannel = chat != null && org.telegram.messenger.ChatObject.isChannel(chat);
                } catch (Throwable ignored) {
                }
            }
            return NovagramConfig.getMaskedName(peerId, isUser, isChannel);
        }
        try {
            if (account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT) {
                String name = MessagesController.getInstance(account).getPeerName(peerId);
                if (!TextUtils.isEmpty(name)) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private View buildCard(NovagramDownloadManager.Entry entry) {
        Context context = getContext();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getThemedColor(Theme.key_windowBackgroundWhite));
        bg.setCornerRadius(AndroidUtilities.dp(10));
        card.setBackground(bg);

        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(titleRow, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView arrow = new TextView(context);
        arrow.setText(entry.direction == NovagramDownloadManager.DIRECTION_UPLOAD ? "\u2191" : "\u2193");
        arrow.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
        arrow.setTextSize(16);
        arrow.setTypeface(Typeface.DEFAULT_BOLD);
        titleRow.addView(arrow, LayoutHelper.createLinear(
                LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        TextView nameView = new TextView(context);
        nameView.setText(!TextUtils.isEmpty(entry.fileName)
                ? entry.fileName : LocaleController.getString(R.string.NovagramDlKindFile));
        nameView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        nameView.setTextSize(15);
        nameView.setTypeface(Typeface.DEFAULT_BOLD);
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams nameParams = LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        nameParams.leftMargin = AndroidUtilities.dp(6);
        titleRow.addView(nameView, nameParams);

        String peer = peerName(entry.account, entry.peerId);
        StringBuilder meta = new StringBuilder();
        meta.append(kindLabel(entry.kind)).append(" \u00b7 ").append(statusLabel(entry));
        if (!TextUtils.isEmpty(peer)) {
            meta.append(" \u00b7 ").append(peer);
        }
        TextView metaView = new TextView(context);
        metaView.setText(meta.toString());
        metaView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        metaView.setTextSize(12);
        metaView.setSingleLine(true);
        metaView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams metaParams = LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        metaParams.topMargin = AndroidUtilities.dp(3);
        card.addView(metaView, metaParams);

        boolean active = entry.status == NovagramDownloadManager.STATUS_QUEUED
                || entry.status == NovagramDownloadManager.STATUS_ACTIVE
                || entry.status == NovagramDownloadManager.STATUS_PAUSED;
        int percent = 0;
        if (entry.size > 0 && entry.loaded > 0) {
            percent = (int) Math.min(100, entry.loaded * 100L / entry.size);
        }
        if (active) {
            ProgressBar progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(1000);
            progress.setProgress((int) (percent * 10L));
            int progressColor = getThemedColor(entry.status == NovagramDownloadManager.STATUS_PAUSED
                    ? Theme.key_windowBackgroundWhiteGrayText
                    : Theme.key_windowBackgroundWhiteBlueHeader);
            progress.setProgressTintList(ColorStateList.valueOf(progressColor));
            progress.setProgressBackgroundTintList(ColorStateList.valueOf(
                    getThemedColor(Theme.key_divider)));
            LinearLayout.LayoutParams progressParams = LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, AndroidUtilities.dp(6));
            progressParams.topMargin = AndroidUtilities.dp(8);
            card.addView(progress, progressParams);
        }

        StringBuilder detail = new StringBuilder();
        if (entry.size > 0) {
            if (active) {
                detail.append(LocaleController.formatString(R.string.NovagramDlSizeOf,
                        AndroidUtilities.formatFileSize(entry.loaded),
                        AndroidUtilities.formatFileSize(entry.size)));
                detail.append(" \u00b7 ");
                detail.append(LocaleController.formatString(R.string.NovagramDlPercent, percent));
            } else {
                detail.append(AndroidUtilities.formatFileSize(entry.size));
            }
        } else if (entry.loaded > 0) {
            detail.append(AndroidUtilities.formatFileSize(entry.loaded));
        }
        if (entry.status == NovagramDownloadManager.STATUS_ACTIVE && entry.speed > 0) {
            if (detail.length() > 0) {
                detail.append(" \u00b7 ");
            }
            detail.append(LocaleController.formatString(R.string.NovagramDlSpeed,
                    AndroidUtilities.formatFileSize(entry.speed)));
        }
        if (detail.length() > 0) {
            TextView detailView = new TextView(context);
            detailView.setText(detail.toString());
            detailView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
            detailView.setTextSize(12);
            LinearLayout.LayoutParams detailParams = LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
            detailParams.topMargin = AndroidUtilities.dp(3);
            card.addView(detailView, detailParams);
        }

        LinearLayout actionsRow = new LinearLayout(context);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams = LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        actionsParams.topMargin = AndroidUtilities.dp(4);
        card.addView(actionsRow, actionsParams);

        final String key = entry.key;
        if (entry.direction == NovagramDownloadManager.DIRECTION_DOWNLOAD) {
            if (entry.status == NovagramDownloadManager.STATUS_QUEUED
                    || entry.status == NovagramDownloadManager.STATUS_ACTIVE) {
                addAction(actionsRow, R.string.NovagramDlActionPause,
                        Theme.key_windowBackgroundWhiteBlueHeader, () -> {
                            NovagramDownloadManager.getInstance().pauseEntry(key);
                            requestRefresh(true);
                        });
                addAction(actionsRow, R.string.NovagramDlActionCancel,
                        Theme.key_text_RedRegular, () -> {
                            NovagramDownloadManager.getInstance().cancelEntry(key);
                            requestRefresh(true);
                        });
            } else if (entry.status == NovagramDownloadManager.STATUS_PAUSED) {
                addAction(actionsRow, R.string.NovagramDlActionResume,
                        Theme.key_windowBackgroundWhiteBlueHeader, () -> {
                            NovagramDownloadManager.getInstance().resumeEntry(key);
                            requestRefresh(true);
                        });
                addAction(actionsRow, R.string.NovagramDlActionCancel,
                        Theme.key_text_RedRegular, () -> {
                            NovagramDownloadManager.getInstance().cancelEntry(key);
                            requestRefresh(true);
                        });
            } else if (entry.status == NovagramDownloadManager.STATUS_FAILED
                    || entry.status == NovagramDownloadManager.STATUS_CANCELED) {
                if (entry.canRetry) {
                    addAction(actionsRow, R.string.NovagramDlActionRetry,
                            Theme.key_windowBackgroundWhiteBlueHeader, () -> {
                                NovagramDownloadManager.getInstance().retryEntry(key);
                                requestRefresh(true);
                            });
                }
                addAction(actionsRow, R.string.NovagramDlActionRemove,
                        Theme.key_text_RedRegular, () -> {
                            NovagramDownloadManager.getInstance().removeEntry(key);
                            requestRefresh(true);
                        });
            } else if (entry.status == NovagramDownloadManager.STATUS_DONE) {
                if (hasExistingFile(entry)) {
                    addAction(actionsRow, R.string.NovagramDlActionOpen,
                            Theme.key_windowBackgroundWhiteBlueHeader, () -> openEntry(entry));
                }
                addAction(actionsRow, R.string.NovagramDlActionRemove,
                        Theme.key_text_RedRegular, () -> {
                            NovagramDownloadManager.getInstance().removeEntry(key);
                            requestRefresh(true);
                        });
            }
        } else {
            if (entry.status == NovagramDownloadManager.STATUS_QUEUED
                    || entry.status == NovagramDownloadManager.STATUS_ACTIVE) {
                addAction(actionsRow, R.string.NovagramDlActionCancel,
                        Theme.key_text_RedRegular, () -> {
                            NovagramDownloadManager.getInstance().cancelEntry(key);
                            requestRefresh(true);
                        });
            } else if (entry.status == NovagramDownloadManager.STATUS_DONE) {
                if (hasExistingFile(entry)) {
                    addAction(actionsRow, R.string.NovagramDlActionOpen,
                            Theme.key_windowBackgroundWhiteBlueHeader, () -> openEntry(entry));
                }
                addAction(actionsRow, R.string.NovagramDlActionRemove,
                        Theme.key_text_RedRegular, () -> {
                            NovagramDownloadManager.getInstance().removeEntry(key);
                            requestRefresh(true);
                        });
            } else {
                addAction(actionsRow, R.string.NovagramDlActionRemove,
                        Theme.key_text_RedRegular, () -> {
                            NovagramDownloadManager.getInstance().removeEntry(key);
                            requestRefresh(true);
                        });
            }
        }
        return card;
    }

    private void addAction(LinearLayout row, int textRes, int colorKey, Runnable action) {
        TextView button = new TextView(getContext());
        button.setText(LocaleController.getString(textRes));
        button.setTextColor(getThemedColor(colorKey));
        button.setTextSize(13);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(6));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.rightMargin = AndroidUtilities.dp(18);
        row.addView(button, params);
        button.setOnClickListener(v -> action.run());
    }

    private boolean hasExistingFile(NovagramDownloadManager.Entry entry) {
        if (TextUtils.isEmpty(entry.path)) {
            return false;
        }
        try {
            return new File(entry.path).exists();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void openEntry(NovagramDownloadManager.Entry entry) {
        if (TextUtils.isEmpty(entry.path)) {
            showToast(LocaleController.getString(R.string.NovagramDlFileMissing));
            return;
        }
        try {
            File file = new File(entry.path);
            if (!file.exists()) {
                showToast(LocaleController.getString(R.string.NovagramDlFileMissing));
                requestRefresh(true);
                return;
            }
            Activity activity = getParentActivity();
            if (activity == null) {
                return;
            }
            String mime = entry.mime;
            String name = !TextUtils.isEmpty(entry.fileName) ? entry.fileName : file.getName();
            if (!AndroidUtilities.openForView(file, name, mime, activity, getResourceProvider(), false)) {
                showToast(LocaleController.getString(R.string.NovagramDlFileMissing));
            }
        } catch (Throwable e) {
            FileLog.e(e);
            showToast(LocaleController.getString(R.string.NovagramDlOpenFailed));
        }
    }

    private void confirmClearHistory() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.NovagramDlClearHistoryTitle));
        builder.setMessage(LocaleController.getString(R.string.NovagramDlClearHistoryMessage));
        builder.setPositiveButton(LocaleController.getString(R.string.NovagramDlClearHistory), (dialog, which) -> {
            NovagramDownloadManager.getInstance().clearHistory();
            showBulletin(R.string.NovagramDlClearedHistory);
            requestRefresh(true);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showBulletin(int stringRes) {
        try {
            if (BulletinFactory.canShowBulletin(this)) {
                BulletinFactory.of(this)
                        .createSimpleBulletin(R.raw.info, LocaleController.getString(stringRes))
                        .show();
            }
        } catch (Throwable ignored) {
        }
    }

    private void showToast(String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        Context context = getContext();
        if (context == null) {
            return;
        }
        try {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        fragmentResumed = true;
        requestRefresh(false);
    }

    @Override
    public void onPause() {
        fragmentResumed = false;
        cancelRefresh();
        super.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        fragmentResumed = false;
        cancelRefresh();
        super.onFragmentDestroy();
    }
}
