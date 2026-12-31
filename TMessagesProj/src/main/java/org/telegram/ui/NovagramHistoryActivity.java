package org.telegram.ui;

import android.app.Dialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.novagram.NovagramDeletedMessages;
import org.telegram.novagram.NovagramEditHistory;
import org.telegram.novagram.NovagramHistoryStore;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Flat viewer for kept deleted messages and edit history revisions.
 *
 * <p>Deleted mode lists SQLite snapshots for one chat with search, media filters, paging,
 * copy, per-entry removal, export and clear-all. Edit mode shows the current message version
 * followed by stored revisions with copy and delete-version actions.
 */
public class NovagramHistoryActivity extends BaseFragment {

    private static final int PAGE_SIZE = 50;
    private static final int MODE_DELETED = 0;
    private static final int MODE_EDITED = 1;

    private long dialogId;
    private int messageId;
    private String currentText;
    private int mode = MODE_DELETED;

    private LinearLayout listContainer;
    private EditText searchField;
    private TextView searchClearView;
    private String query = "";
    private int limit = PAGE_SIZE;
    private String mediaFilter = "";
    private final ArrayList<TextView> filterChips = new ArrayList<>();
    private final ArrayList<String> filterKeys = new ArrayList<>();
    private TextView exportView;
    private boolean exporting;

    private MediaPlayer mediaPlayer;
    private TextView activeVoiceButton;
    private TextView activeVoiceStop;
    private String activeVoicePath;
    private String activeVoicePlayLabel;
    private final ArrayList<VideoView> videoViews = new ArrayList<>();
    private Dialog fullscreenDialog;
    private VideoView fullscreenVideoView;
    private final ExecutorService imageExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService exportExecutor = Executors.newSingleThreadExecutor();
    private volatile int reloadGeneration;
    private boolean fragmentPaused;

    private static final class ExportResult {
        String path;
        String error;
        boolean empty;
    }

    public static NovagramHistoryActivity forDeleted(long dialogId) {
        NovagramHistoryActivity fragment = new NovagramHistoryActivity();
        fragment.dialogId = dialogId;
        fragment.mode = MODE_DELETED;
        return fragment;
    }

    public static NovagramHistoryActivity forEditHistory(long dialogId, int messageId, String currentText) {
        NovagramHistoryActivity fragment = new NovagramHistoryActivity();
        fragment.dialogId = dialogId;
        fragment.messageId = messageId;
        fragment.currentText = currentText != null ? currentText : "";
        fragment.mode = MODE_EDITED;
        return fragment;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(mode == MODE_DELETED ? "Удалённые сообщения" : "История правок");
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
        top.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(4));
        top.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        content.addView(top, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        searchField = new EditText(context);
        searchField.setSingleLine(true);
        searchField.setHint(mode == MODE_DELETED ? "Поиск по сохранённым..." : "Поиск по версиям...");
        searchField.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        searchField.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
        searchField.setTextSize(16);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setCornerRadius(AndroidUtilities.dp(12));
        searchBg.setColor(getThemedColor(Theme.key_windowBackgroundGray));
        searchField.setBackground(searchBg);
        searchField.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(9),
                AndroidUtilities.dp(12), AndroidUtilities.dp(9));

        LinearLayout searchRow = new LinearLayout(context);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.addView(searchField, LayoutHelper.createLinear(
                0, LayoutHelper.WRAP_CONTENT, 1f));

        searchClearView = new TextView(context);
        searchClearView.setText("✕");
        searchClearView.setTextSize(16);
        searchClearView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        searchClearView.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(8),
                AndroidUtilities.dp(10), AndroidUtilities.dp(8));
        searchClearView.setVisibility(View.GONE);
        searchClearView.setOnClickListener(v -> searchField.setText(""));
        searchRow.addView(searchClearView, LayoutHelper.createLinear(
                LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        top.addView(searchRow, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s != null ? s.toString().trim() : "";
                if (searchClearView != null) {
                    searchClearView.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                }
                limit = PAGE_SIZE;
                reload();
            }
        });

        if (mode == MODE_DELETED) {
            HorizontalScrollView filterScroll = new HorizontalScrollView(context);
            filterScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout filterRow = new LinearLayout(context);
            filterRow.setOrientation(LinearLayout.HORIZONTAL);
            filterRow.setPadding(0, AndroidUtilities.dp(8), 0, 0);
            filterScroll.addView(filterRow, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            top.addView(filterScroll, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            addFilterChip(filterRow, tr(R.string.NovagramDeletedFilterAll), "");
            addFilterChip(filterRow, tr(R.string.NovagramDeletedFilterPhoto), "photo");
            addFilterChip(filterRow, tr(R.string.NovagramDeletedFilterVoice), "voice");
            addFilterChip(filterRow, tr(R.string.NovagramDeletedFilterRound), "round");
            addFilterChip(filterRow, tr(R.string.NovagramDeletedFilterVideo), "video");
            addFilterChip(filterRow, tr(R.string.NovagramDeletedFilterDocument), "document");
            updateFilterChips();
        }

        HorizontalScrollView actionScroll = new HorizontalScrollView(context);
        actionScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actionsRow = new LinearLayout(context);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionScroll.addView(actionsRow, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        top.addView(actionScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView copyAllView = new TextView(context);
        copyAllView.setText("Копировать всё");
        copyAllView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
        copyAllView.setTextSize(14);
        copyAllView.setTypeface(Typeface.DEFAULT_BOLD);
        copyAllView.setPadding(0, AndroidUtilities.dp(8), AndroidUtilities.dp(18), AndroidUtilities.dp(4));
        actionsRow.addView(copyAllView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        copyAllView.setOnClickListener(v -> copyAll());

        if (mode == MODE_DELETED) {
            exportView = new TextView(context);
            exportView.setText(tr(R.string.NovagramDeletedExport));
            exportView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
            exportView.setTextSize(14);
            exportView.setTypeface(Typeface.DEFAULT_BOLD);
            exportView.setPadding(0, AndroidUtilities.dp(8), AndroidUtilities.dp(18), AndroidUtilities.dp(4));
            actionsRow.addView(exportView, LayoutHelper.createLinear(
                    LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            exportView.setOnClickListener(v -> exportArchive());
        }

        TextView clearView = new TextView(context);
        clearView.setText(mode == MODE_DELETED ? "Очистить сохранённые" : "Очистить историю");
        clearView.setTextColor(getThemedColor(Theme.key_text_RedRegular));
        clearView.setTextSize(14);
        clearView.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(4));
        actionsRow.addView(clearView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        clearView.setOnClickListener(v -> confirmClear());

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        content.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        listContainer = new LinearLayout(context);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8),
                AndroidUtilities.dp(8), AndroidUtilities.dp(16));
        scroll.addView(listContainer, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        reload();
        return fragmentView;
    }

    private String tr(int res) {
        return LocaleController.getString(res);
    }

    private void addFilterChip(LinearLayout row, String label, String key) {
        TextView chip = new TextView(getContext());
        chip.setText(label);
        chip.setTextSize(13);
        chip.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6),
                AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        LinearLayout.LayoutParams params = LayoutHelper.createLinear(
                LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        params.rightMargin = AndroidUtilities.dp(8);
        row.addView(chip, params);
        filterChips.add(chip);
        filterKeys.add(key);
        chip.setOnClickListener(v -> {
            if (!key.equals(mediaFilter)) {
                mediaFilter = key;
                limit = PAGE_SIZE;
                updateFilterChips();
                reload();
            }
        });
    }

    private void updateFilterChips() {
        for (int i = 0; i < filterChips.size(); i++) {
            TextView chip = filterChips.get(i);
            boolean selected = filterKeys.get(i).equals(mediaFilter);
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

    private String dialogName() {
        if (dialogId == 0) {
            return "";
        }
        try {
            String name = MessagesController.getInstance(UserConfig.selectedAccount).getPeerName(dialogId);
            return name != null ? name : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private String effectiveSearch() {
        if (TextUtils.isEmpty(query)) {
            return "";
        }
        String name = dialogName();
        if (!name.isEmpty()
                && name.toLowerCase(Locale.getDefault()).contains(query.toLowerCase(Locale.getDefault()))) {
            return "";
        }
        return query;
    }

    private String searchKindForQuery() {
        String q = query.toLowerCase(Locale.getDefault());
        if (q.isEmpty()) {
            return null;
        }
        if (q.contains("круж") || q.contains("round") || q.contains("видеосообщ")) {
            return "round";
        }
        if (q.contains("голос") || q.contains("voice") || q.contains("аудио") || q.contains("audio")) {
            return "voice";
        }
        if (q.contains("видео") || q.contains("video")) {
            return "video";
        }
        if (q.contains("фото") || q.contains("photo") || q.contains("изображ")
                || q.contains("image") || q.contains("картин") || q.contains("гиф")
                || q.contains("gif") || q.contains("стикер") || q.contains("sticker")) {
            return "photo";
        }
        if (q.contains("документ") || q.contains("document") || q.contains("файл")
                || q.contains("file")) {
            return "document";
        }
        return null;
    }

    private ArrayList<NovagramHistoryStore.DeletedRow> queryDeletedRows(int offset, int limit) {
        String search = effectiveSearch();
        String searchKind = TextUtils.isEmpty(search) ? null : searchKindForQuery();
        String kind = TextUtils.isEmpty(mediaFilter) ? null : mediaFilter;
        return NovagramDeletedMessages.queryDeleted(dialogId, search, kind, searchKind, offset, limit);
    }

    private void copyAll() {
        final int currentMode = mode;
        final long currentDialogId = dialogId;
        final int currentMessageId = messageId;
        final String currentQuery = effectiveSearch();
        final String currentMediaFilter = mediaFilter;
        final String currentSearchKind = TextUtils.isEmpty(currentQuery) ? null : searchKindForQuery();
        final String currentBodyText = currentText;
        Utilities.globalQueue.postRunnable(() -> {
            StringBuilder out = new StringBuilder();
            if (currentMode == MODE_DELETED) {
                String kind = TextUtils.isEmpty(currentMediaFilter) ? null : currentMediaFilter;
                ArrayList<NovagramHistoryStore.DeletedRow> rows =
                        NovagramDeletedMessages.queryDeleted(currentDialogId, currentQuery, kind, currentSearchKind, 0, 0);
                for (NovagramHistoryStore.DeletedRow row : rows) {
                    JSONObject snapshot = parse(row.snapshot);
                    String header = formatDeletedHeader(row, snapshot);
                    String body = NovagramHistoryStore.displayText(snapshot, null);
                    if (out.length() > 0) out.append("\n\n");
                    out.append(header).append('\n').append(body);
                }
            } else {
                if (!currentBodyText.isEmpty()) {
                    out.append("Текущая версия\n").append(currentBodyText);
                }
                ArrayList<NovagramHistoryStore.EditRow> rows =
                        NovagramEditHistory.queryRevisions(currentDialogId, currentMessageId, currentQuery, 0, 0);
                for (NovagramHistoryStore.EditRow row : rows) {
                    JSONObject snapshot = parse(row.snapshot);
                    String header = formatEditHeader(row, snapshot);
                    String body = NovagramHistoryStore.displayText(snapshot, null);
                    if (out.length() > 0) out.append("\n\n");
                    out.append(header).append('\n').append(body);
                }
            }
            final String result = out.toString();
            AndroidUtilities.runOnUIThread(() -> {
                if (getParentActivity() == null) {
                    return;
                }
                if (result.isEmpty()) {
                    if (BulletinFactory.canShowBulletin(this)) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, "Нечего копировать").show();
                    }
                    return;
                }
                copyText(result);
            });
        });
    }

    private void confirmClear() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(mode == MODE_DELETED ? "Очистить сохранённые?" : "Очистить историю правок?");
        builder.setMessage(mode == MODE_DELETED
                ? "Все сохранённые удалённые сообщения будут удалены без возможности восстановления."
                : "Все сохранённые версии этого сообщения будут удалены без возможности восстановления.");
        builder.setPositiveButton("Очистить", (dialog, which) -> {
            final int currentMode = mode;
            final long currentDialogId = dialogId;
            final int currentMessageId = messageId;
            final int account = NovagramHistoryStore.currentAccount();
            Utilities.globalQueue.postRunnable(() -> {
                final int count;
                if (currentMode == MODE_DELETED) {
                    count = NovagramDeletedMessages.clearDeleted(currentDialogId);
                } else {
                    ArrayList<NovagramHistoryStore.EditRow> rows =
                            NovagramHistoryStore.queryEdits(account, currentDialogId, currentMessageId, null, 0, 0);
                    for (NovagramHistoryStore.EditRow row : rows) {
                        NovagramEditHistory.deleteRevision(row.id);
                    }
                    count = rows.size();
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (getParentActivity() == null) {
                        return;
                    }
                    limit = PAGE_SIZE;
                    reload();
                    if (count > 0 && BulletinFactory.canShowBulletin(this)) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                                currentMode == MODE_DELETED
                                        ? "Удалено из сохранённых: " + count
                                        : "Удалено версий: " + count).show();
                    }
                });
            });
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void reload() {
        if (listContainer == null) {
            return;
        }
        reloadGeneration++;
        stopAllPlayback();
        releaseInlineVideos();
        listContainer.removeAllViews();
        if (mode == MODE_DELETED) {
            ArrayList<NovagramHistoryStore.DeletedRow> rows = queryDeletedRows(0, limit + 1);
            boolean hasMore = rows.size() > limit;
            int count = Math.min(rows.size(), limit);
            if (count == 0) {
                if (!TextUtils.isEmpty(query) || !TextUtils.isEmpty(mediaFilter)) {
                    addEmpty("Ничего не найдено", "Попробуйте изменить запрос или фильтр.");
                } else {
                    addEmpty("Сохранённых удалённых сообщений нет",
                            "Включите «Сохранять удалённые сообщения» в настройках NovaGram.");
                }
            }
            for (int i = 0; i < count; i++) {
                NovagramHistoryStore.DeletedRow row = rows.get(i);
                JSONObject snapshot = parse(row.snapshot);
                String header = formatDeletedHeader(row, snapshot);
                String body = NovagramHistoryStore.displayText(snapshot, null);
                View mediaView = buildDeletedMediaView(row, snapshot);
                addEntryCard("УДАЛЕНО", Theme.key_text_RedRegular, header, body, mediaView, () -> {
                    copyEntry(snapshot, row.blob);
                }, () -> {
                    // Record a tombstone so LAN sync does not resurrect the removed message.
                    NovagramDeletedMessages.markLocalDeleted(row.dialogId, row.mid);
                    reload();
                }, "Удалить из сохранённых");
            }
            if (hasMore) {
                addMore();
            }
        } else {
            if (!currentText.isEmpty()) {
                addEntryCard("ТЕКУЩАЯ", Theme.key_windowBackgroundWhiteBlueHeader,
                        "Сейчас в чате", currentText, null, () -> copyText(currentText), null, null);
            }
            ArrayList<NovagramHistoryStore.EditRow> rows =
                    NovagramEditHistory.queryRevisions(dialogId, messageId, effectiveSearch(), 0, limit + 1);
            boolean hasMore = rows.size() > limit;
            int count = Math.min(rows.size(), limit);
            if (count == 0 && currentText.isEmpty()) {
                addEmpty("Правок пока нет",
                        "Изменённые версии этого сообщения будут появляться здесь.");
            }
            for (int i = 0; i < count; i++) {
                NovagramHistoryStore.EditRow row = rows.get(i);
                JSONObject snapshot = parse(row.snapshot);
                String header = formatEditHeader(row, snapshot).replace("Версия ", "");
                String body = NovagramHistoryStore.displayText(snapshot, null);
                final long revisionId = row.id;
                addEntryCard("ВЕРСИЯ", Theme.key_windowBackgroundWhiteBlueHeader,
                        header, body, null, () -> {
                    copyEntry(snapshot, row.blob);
                }, () -> {
                    NovagramEditHistory.deleteRevision(revisionId);
                    reload();
                }, "Удалить версию");
            }
            if (hasMore) {
                addMore();
            }
        }
    }

    private static JSONObject parse(String json) {
        if (json == null || json.isEmpty()) {
            return new JSONObject();
        }
        try {
            return new JSONObject(json);
        } catch (Throwable ignore) {
            return new JSONObject();
        }
    }

    private static String textFromBlob(byte[] blob) {
        TLRPC.Message message = NovagramHistoryStore.messageFromBlob(blob);
        return message != null && message.message != null ? message.message : "";
    }

    private String formatDeletedHeader(NovagramHistoryStore.DeletedRow row, JSONObject snapshot) {
        MessagesController controller = null;
        try {
            controller = MessagesController.getInstance(UserConfig.selectedAccount);
        } catch (Throwable ignored) {
        }
        return formatDeletedHeaderForExport(row, snapshot, controller);
    }

    private static String formatDeletedHeaderForExport(NovagramHistoryStore.DeletedRow row,
                                                       JSONObject snapshot, MessagesController controller) {
        StringBuilder header = new StringBuilder();
        String from = snapshot.optString("f", "");
        if (!from.isEmpty()) {
            try {
                long wire = Long.parseLong(from);
                long peer = NovagramHistoryStore.fromWirePeerId(wire);
                String name = controller != null ? controller.getPeerName(peer) : null;
                if (name != null && !name.isEmpty()) {
                    header.append(name).append(" • ");
                }
            } catch (Throwable ignored) {
            }
        }
        int date = snapshot.optInt("dt", 0);
        String time = NovagramHistoryStore.formatTime(date);
        if (!time.isEmpty()) {
            header.append(time).append(" • ");
        }
        header.append('#').append(row.mid);
        return header.toString();
    }

    private String formatEditHeader(NovagramHistoryStore.EditRow row, JSONObject snapshot) {
        int date = row.editDate != 0 ? row.editDate
                : (snapshot.optInt("ed", 0) != 0
                ? snapshot.optInt("ed", 0)
                : (snapshot.optInt("dt", 0) != 0 ? snapshot.optInt("dt", 0) : row.createdAt));
        String time = NovagramHistoryStore.formatTime(date);
        return "Версия #" + row.id + (time.isEmpty() ? "" : " • " + time);
    }

    @Override
    public void onResume() {
        super.onResume();
        fragmentPaused = false;
    }

    @Override
    public void onPause() {
        super.onPause();
        fragmentPaused = true;
        stopAllPlayback();
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        reloadGeneration++;
        imageExecutor.shutdownNow();
        exportExecutor.shutdownNow();
        stopAllPlayback();
        releaseInlineVideos();
    }

    private void releaseInlineVideos() {
        for (int i = 0; i < videoViews.size(); i++) {
            try {
                videoViews.get(i).stopPlayback();
            } catch (Throwable ignored) {
            }
        }
        videoViews.clear();
    }

    private void stopAllPlayback() {
        stopVoice();
        pauseAllInlineVideos(null);
        dismissFullscreen();
    }

    private void showToast(String text) {
        if (text == null) {
            return;
        }
        Context context = getContext();
        if (context == null) {
            return;
        }
        try {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static String snapshotMime(JSONObject snapshot, TLRPC.Message message) {
        String mime = snapshot.optString("mime", "");
        if (message != null && message.media != null && message.media.document != null
                && message.media.document.mime_type != null
                && !message.media.document.mime_type.isEmpty()) {
            mime = message.media.document.mime_type;
        }
        return mime;
    }

    private static String snapshotKind(JSONObject snapshot, TLRPC.Message message, String mime) {
        String mt = snapshot.optString("mt", "");
        String kind = snapshot.optString("mk", "");
        if (message != null && message.media != null) {
            if (kind.isEmpty()) {
                if (message.media instanceof TLRPC.TL_messageMediaPhoto || message.media.photo != null) {
                    kind = "photo";
                } else if (message.media instanceof TLRPC.TL_messageMediaDocument
                        && message.media.document != null) {
                    TLRPC.Document doc = message.media.document;
                    if (MessageObject.isVoiceDocument(doc)) {
                        kind = "voice";
                    } else if (MessageObject.isRoundVideoDocument(doc)) {
                        kind = "round";
                    } else if (doc.mime_type != null && doc.mime_type.startsWith("image/")) {
                        kind = "image";
                    } else if (doc.mime_type != null && doc.mime_type.startsWith("video/")) {
                        kind = "video";
                    } else {
                        kind = "document";
                    }
                }
            }
        }
        if (kind.isEmpty() && "photo".equals(mt)) {
            kind = "photo";
        } else if (kind.isEmpty() && "document".equals(mt)) {
            if (mime.startsWith("audio/")) {
                kind = "voice";
            } else if (mime.startsWith("video/")) {
                kind = "video";
            } else if (mime.startsWith("image/")) {
                kind = "image";
            } else {
                kind = "document";
            }
        }
        return kind;
    }

    private static boolean hasFileMedia(String kind, String mt, String mime) {
        if ("photo".equals(kind) || "image".equals(kind) || "gif".equals(kind)
                || "sticker".equals(kind) || "voice".equals(kind) || "round".equals(kind)
                || "video".equals(kind) || "document".equals(kind) || "audio".equals(kind)) {
            return true;
        }
        return "photo".equals(mt) || "document".equals(mt)
                || mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/");
    }

    private View buildDeletedMediaView(NovagramHistoryStore.DeletedRow row, JSONObject snapshot) {
        TLRPC.Message message = NovagramHistoryStore.messageFromBlob(row.blob);
        String mt = snapshot.optString("mt", "");
        String mime = snapshotMime(snapshot, message);
        String kind = snapshotKind(snapshot, message, mime);
        String title = snapshot.optString("mname", "");
        if (title.isEmpty() && message != null && message.media != null
                && message.media.document != null) {
            String name = MessageObject.getFileName(message.media.document);
            if (name != null) {
                title = name;
            }
        }
        if (!hasFileMedia(kind, mt, mime)) {
            return null;
        }
        File file = resolveDeletedMediaFile(row, snapshot, message);
        if (file == null) {
            return buildMissingMediaLabel(kind, title);
        }
        if ("voice".equals(kind)) {
            int duration = snapshot.optInt("dur", 0);
            if (duration <= 0) {
                duration = probeDuration(file);
            }
            return buildVoicePreview(file, duration);
        }
        if ("round".equals(kind)) {
            return buildRoundVideoPreview(file);
        }
        if ("video".equals(kind)) {
            int duration = snapshot.optInt("dur", 0);
            if (duration <= 0) {
                duration = probeDuration(file);
            }
            return buildVideoPreview(file, duration, title);
        }
        if ("photo".equals(kind) || "image".equals(kind)
                || "gif".equals(kind) || "sticker".equals(kind)) {
            return buildPhotoPreview(file);
        }
        return buildDocumentView(file, title, kind);
    }

    private String kindLabel(String kind) {
        if ("voice".equals(kind)) {
            return tr(R.string.NovagramDeletedKindVoice);
        }
        if ("round".equals(kind)) {
            return tr(R.string.NovagramDeletedKindRound);
        }
        if ("video".equals(kind)) {
            return tr(R.string.NovagramDeletedKindVideo);
        }
        if ("image".equals(kind)) {
            return tr(R.string.NovagramDeletedKindImage);
        }
        if ("photo".equals(kind) || "gif".equals(kind) || "sticker".equals(kind)) {
            return tr(R.string.NovagramDeletedKindPhoto);
        }
        return tr(R.string.NovagramDeletedKindDocument);
    }

    private View buildMissingMediaLabel(String kind, String title) {
        String label = kindLabel(kind);
        if (!TextUtils.isEmpty(title) && ("document".equals(kind) || "video".equals(kind)
                || "audio".equals(kind))) {
            label = label + ": " + title;
        }
        TextView badge = new TextView(getContext());
        badge.setText(label + " · " + tr(R.string.NovagramDeletedMediaMissing));
        badge.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        badge.setTextSize(13);
        badge.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(6),
                AndroidUtilities.dp(10), AndroidUtilities.dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getThemedColor(Theme.key_windowBackgroundGray));
        bg.setCornerRadius(AndroidUtilities.dp(8));
        badge.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = AndroidUtilities.dp(6);
        params.bottomMargin = AndroidUtilities.dp(4);
        badge.setLayoutParams(params);
        return badge;
    }

    private File resolveDeletedMediaFile(NovagramHistoryStore.DeletedRow row, JSONObject snapshot,
                                         TLRPC.Message message) {
        return resolveDeletedMediaFile(row, snapshot, message, getContext(), UserConfig.selectedAccount);
    }

    private File resolveDeletedMediaFile(NovagramHistoryStore.DeletedRow row, JSONObject snapshot,
                                         TLRPC.Message message, Context context, int account) {
        String mp = snapshot.optString("mp", "");
        if (!TextUtils.isEmpty(mp)) {
            File direct = new File(mp);
            if (direct.isFile() && direct.length() > 0) {
                return direct;
            }
        }
        if (context != null) {
            File dir = new File(context.getFilesDir(), "owp_deleted_media");
            File[] files = dir.listFiles();
            if (files != null) {
                String prefix = "acc" + account + "_" + row.dialogId + "_" + row.mid;
                for (int i = 0; i < files.length; i++) {
                    String name = files[i].getName();
                    if ((name.equals(prefix) || name.startsWith(prefix + "."))
                            && files[i].isFile() && files[i].length() > 0) {
                        return files[i];
                    }
                }
            }
        }
        if (message != null) {
            try {
                if (message.attachPath == null || message.attachPath.isEmpty()) {
                    message.attachPath = mp;
                }
                File resolved = FileLoader.getInstance(account).getPathToMessage(message, false);
                if (resolved != null && resolved.isFile() && resolved.length() > 0) {
                    return resolved;
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return null;
    }

    private View buildPhotoPreview(File file) {
        final FrameLayout container = new FrameLayout(getContext());
        container.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(180));
        params.topMargin = AndroidUtilities.dp(6);
        params.bottomMargin = AndroidUtilities.dp(4);
        container.setLayoutParams(params);
        final ImageView imageView = new ImageView(getContext());
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        container.addView(imageView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        final TextView errorView = new TextView(getContext());
        errorView.setText(tr(R.string.NovagramDeletedMediaCorrupt));
        errorView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        errorView.setTextSize(13);
        errorView.setGravity(Gravity.CENTER);
        errorView.setVisibility(View.GONE);
        container.addView(errorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        container.setOnClickListener(v -> showFullPhoto(file));
        // Decode on a worker: a page can contain dozens of photos and decoding them all on the
        // UI thread would freeze the list while opening a chat's deleted archive.
        final int generation = reloadGeneration;
        imageExecutor.execute(() -> {
            if (generation != reloadGeneration) {
                return;
            }
            final Bitmap bitmap = decodeSampled(file, 320, 320);
            AndroidUtilities.runOnUIThread(() -> {
                if (generation != reloadGeneration || container.getParent() == null) {
                    if (bitmap != null && !bitmap.isRecycled()) {
                        bitmap.recycle();
                    }
                    return;
                }
                if (bitmap != null) {
                    imageView.setImageBitmap(bitmap);
                } else {
                    imageView.setVisibility(View.GONE);
                    errorView.setVisibility(View.VISIBLE);
                }
            });
        });
        return container;
    }

    private void showFullPhoto(File file) {
        Bitmap bitmap = decodeSampled(file, 1600, 1600);
        if (bitmap == null) {
            showToast(tr(R.string.NovagramDeletedMediaCorrupt));
            return;
        }
        final Context context = getContext();
        if (context == null) {
            return;
        }
        stopAllPlayback();
        final Dialog dialog = new Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        ImageView imageView = new ImageView(context);
        imageView.setBackgroundColor(Color.BLACK);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setImageBitmap(bitmap);
        imageView.setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(imageView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.setOnDismissListener(d -> {
            if (fullscreenDialog == dialog) {
                fullscreenDialog = null;
            }
        });
        fullscreenDialog = dialog;
        dialog.show();
    }

    private Bitmap decodeSampled(File file, int reqWidth, int reqHeight) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sample = 1;
            while (sample < 4096 && ((bounds.outWidth / (sample * 2)) >= reqWidth
                    || (bounds.outHeight / (sample * 2)) >= reqHeight)) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private View buildVoicePreview(File file, int durationSeconds) {
        final int seconds = Math.max(0, durationSeconds);
        final String base = tr(R.string.NovagramDeletedKindVoice)
                + (seconds > 0 ? " · " + formatDuration(seconds) : "");
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = AndroidUtilities.dp(6);
        rowParams.bottomMargin = AndroidUtilities.dp(4);
        row.setLayoutParams(rowParams);

        TextView button = new TextView(getContext());
        button.setText("▶  " + base);
        button.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        button.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        row.addView(button, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView stopView = new TextView(getContext());
        stopView.setText("■");
        stopView.setContentDescription(tr(R.string.NovagramDeletedStop));
        stopView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
        stopView.setTextSize(16);
        stopView.setTypeface(Typeface.DEFAULT_BOLD);
        stopView.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        stopView.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        stopView.setVisibility(View.GONE);
        LinearLayout.LayoutParams stopParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stopParams.leftMargin = AndroidUtilities.dp(6);
        row.addView(stopView, stopParams);

        stopView.setOnClickListener(v -> {
            if (file.getAbsolutePath().equals(activeVoicePath)) {
                stopVoice();
            }
        });
        button.setOnClickListener(v -> toggleVoice(file, button, stopView, base));
        return row;
    }

    private void toggleVoice(File file, TextView button, TextView stopView, String base) {
        String path = file.getAbsolutePath();
        String playLabel = "▶  " + base;
        String pauseLabel = "⏸  " + base;
        if (mediaPlayer != null && path.equals(activeVoicePath)) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.pause();
                    button.setText(playLabel);
                } else {
                    pauseAllInlineVideos(null);
                    dismissFullscreen();
                    mediaPlayer.start();
                    button.setText(pauseLabel);
                }
                activeVoiceButton = button;
                activeVoiceStop = stopView;
                activeVoicePlayLabel = playLabel;
                if (stopView != null) {
                    stopView.setVisibility(View.VISIBLE);
                }
            } catch (Throwable e) {
                FileLog.e(e);
                stopVoice();
                showToast(tr(R.string.NovagramDeletedPlaybackError));
            }
            return;
        }
        stopVoice();
        pauseAllInlineVideos(null);
        dismissFullscreen();
        MediaPlayer player = null;
        try {
            player = new MediaPlayer();
            player.setDataSource(path);
            player.prepare();
            final MediaPlayer created = player;
            created.setOnCompletionListener(mp -> {
                if (mp == mediaPlayer) {
                    stopVoice();
                }
            });
            created.setOnErrorListener((mp, what, extra) -> {
                if (mp == mediaPlayer) {
                    stopVoice();
                    showToast(tr(R.string.NovagramDeletedPlaybackError));
                }
                return true;
            });
            created.start();
            mediaPlayer = created;
            activeVoicePath = path;
            activeVoiceButton = button;
            activeVoiceStop = stopView;
            activeVoicePlayLabel = playLabel;
            button.setText(pauseLabel);
            if (stopView != null) {
                stopView.setVisibility(View.VISIBLE);
            }
        } catch (Throwable e) {
            FileLog.e(e);
            if (player != null && player != mediaPlayer) {
                try {
                    player.release();
                } catch (Throwable ignored) {
                }
            }
            stopVoice();
            showToast(tr(R.string.NovagramDeletedPlaybackError));
        }
    }

    private void stopVoice() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
            } catch (Throwable ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Throwable ignored) {
            }
            mediaPlayer = null;
        }
        if (activeVoiceButton != null && activeVoicePlayLabel != null) {
            activeVoiceButton.setText(activeVoicePlayLabel);
        }
        if (activeVoiceStop != null) {
            activeVoiceStop.setVisibility(View.GONE);
        }
        activeVoiceButton = null;
        activeVoiceStop = null;
        activeVoicePath = null;
        activeVoicePlayLabel = null;
    }

    private void pauseAllInlineVideos(VideoView except) {
        for (int i = 0; i < videoViews.size(); i++) {
            VideoView vv = videoViews.get(i);
            if (vv == null || vv == except) {
                continue;
            }
            try {
                if (vv.isPlaying()) {
                    vv.pause();
                    Object tag = vv.getTag();
                    if (tag instanceof View) {
                        ((View) tag).setVisibility(View.VISIBLE);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private View buildVideoPreview(File file, int durationSeconds, String title) {
        StringBuilder base = new StringBuilder(tr(R.string.NovagramDeletedKindVideo));
        if (durationSeconds > 0) {
            base.append(" · ").append(formatDuration(durationSeconds));
        }
        if (!TextUtils.isEmpty(title)) {
            base.append(" · ").append(title);
        }
        TextView button = new TextView(getContext());
        button.setText("▶  " + base);
        button.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        button.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = AndroidUtilities.dp(6);
        params.bottomMargin = AndroidUtilities.dp(4);
        button.setLayoutParams(params);
        button.setOnClickListener(v -> showFullscreenVideo(file, "video"));
        return button;
    }

    private View buildDocumentView(File file, String title, String kind) {
        String name = !TextUtils.isEmpty(title) ? title : file.getName();
        String size = AndroidUtilities.formatFileSize(file.length());
        TextView view = new TextView(getContext());
        view.setText(kindLabel(kind) + ": " + name
                + (TextUtils.isEmpty(size) ? "" : " · " + size));
        view.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
        view.setTextSize(14);
        view.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        view.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = AndroidUtilities.dp(6);
        params.bottomMargin = AndroidUtilities.dp(4);
        view.setLayoutParams(params);
        return view;
    }

    private View buildRoundVideoPreview(File file) {
        final FrameLayout outer = new FrameLayout(getContext());
        int size = AndroidUtilities.dp(180);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.topMargin = AndroidUtilities.dp(6);
        params.bottomMargin = AndroidUtilities.dp(4);
        outer.setLayoutParams(params);

        final FrameLayout circle = new FrameLayout(getContext());
        circle.setBackgroundColor(Color.BLACK);
        circle.setClipToOutline(true);
        circle.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        outer.addView(circle, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final VideoView videoView = new VideoView(getContext());
        circle.addView(videoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        final TextView overlay = new TextView(getContext());
        overlay.setText("▶");
        overlay.setTextColor(Color.WHITE);
        overlay.setTextSize(36);
        overlay.setGravity(Gravity.CENTER);
        circle.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        videoView.setTag(overlay);

        final TextView fullButton = new TextView(getContext());
        fullButton.setText("⤢");
        fullButton.setContentDescription(tr(R.string.NovagramDeletedFullscreen));
        fullButton.setTextColor(Color.WHITE);
        fullButton.setTextSize(18);
        fullButton.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(4),
                AndroidUtilities.dp(8), AndroidUtilities.dp(4));
        fullButton.setBackgroundColor(0x66000000);
        FrameLayout.LayoutParams fullParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        outer.addView(fullButton, fullParams);
        final String errorText = tr(R.string.NovagramDeletedPlaybackError);
        fullButton.setOnClickListener(v -> showFullscreenVideo(file, "round"));

        videoViews.add(videoView);
        final boolean[] prepared = {false};
        final boolean[] failed = {false};
        videoView.setOnPreparedListener(mp -> {
            if (fragmentPaused || fullscreenDialog != null || mediaPlayer != null) {
                overlay.setText("▶");
                overlay.setVisibility(View.VISIBLE);
                return;
            }
            stopVoice();
            pauseAllInlineVideos(videoView);
            failed[0] = false;
            videoView.start();
            overlay.setText("▶");
            overlay.setVisibility(View.GONE);
        });
        videoView.setOnCompletionListener(mp -> {
            overlay.setText("▶");
            overlay.setVisibility(View.VISIBLE);
        });
        videoView.setOnErrorListener((mp, what, extra) -> {
            failed[0] = true;
            prepared[0] = false;
            overlay.setText(errorText);
            overlay.setTextSize(14);
            overlay.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0);
            overlay.setVisibility(View.VISIBLE);
            return true;
        });
        circle.setOnClickListener(v -> {
            if (failed[0]) {
                stopVoice();
                pauseAllInlineVideos(videoView);
                failed[0] = false;
                overlay.setText("▶");
                overlay.setTextSize(36);
                overlay.setPadding(0, 0, 0, 0);
                overlay.setVisibility(View.VISIBLE);
                try {
                    videoView.setVideoPath(file.getAbsolutePath());
                    prepared[0] = true;
                } catch (Throwable e) {
                    FileLog.e(e);
                    failed[0] = true;
                    prepared[0] = false;
                    overlay.setText(errorText);
                    overlay.setTextSize(14);
                    overlay.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0);
                    overlay.setVisibility(View.VISIBLE);
                }
            } else if (!prepared[0]) {
                stopVoice();
                pauseAllInlineVideos(videoView);
                try {
                    videoView.setVideoPath(file.getAbsolutePath());
                    prepared[0] = true;
                } catch (Throwable e) {
                    FileLog.e(e);
                    failed[0] = true;
                    prepared[0] = false;
                    overlay.setText(errorText);
                    overlay.setTextSize(14);
                    overlay.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0);
                    overlay.setVisibility(View.VISIBLE);
                }
            } else if (videoView.isPlaying()) {
                videoView.pause();
                overlay.setText("▶");
                overlay.setTextSize(36);
                overlay.setPadding(0, 0, 0, 0);
                overlay.setVisibility(View.VISIBLE);
            } else {
                stopVoice();
                pauseAllInlineVideos(videoView);
                if (videoView.getDuration() > 0
                        && videoView.getCurrentPosition() >= videoView.getDuration() - 200) {
                    videoView.seekTo(0);
                }
                try {
                    videoView.start();
                    overlay.setVisibility(View.GONE);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        });
        return outer;
    }

    private void showFullscreenVideo(File file, String kind) {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final boolean round = "round".equals(kind);
        stopAllPlayback();

        final Dialog dialog = new Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        final FrameLayout container = new FrameLayout(context);
        container.setBackgroundColor(Color.BLACK);
        final VideoView videoView = new VideoView(context);
        final TextView errorView = new TextView(context);
        errorView.setText(tr(R.string.NovagramDeletedPlaybackError));
        errorView.setTextColor(Color.WHITE);
        errorView.setTextSize(16);
        errorView.setGravity(Gravity.CENTER);
        errorView.setPadding(AndroidUtilities.dp(24), 0, AndroidUtilities.dp(24), 0);
        errorView.setVisibility(View.GONE);

        final View videoHolder;
        if (round) {
            FrameLayout circle = new FrameLayout(context);
            int width = context.getResources().getDisplayMetrics().widthPixels;
            int height = context.getResources().getDisplayMetrics().heightPixels;
            int size = Math.max(AndroidUtilities.dp(160),
                    Math.min(width, height) - AndroidUtilities.dp(32));
            FrameLayout.LayoutParams circleParams = new FrameLayout.LayoutParams(
                    size, size, Gravity.CENTER);
            circle.setLayoutParams(circleParams);
            circle.setBackgroundColor(Color.BLACK);
            circle.setClipToOutline(true);
            circle.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setOval(0, 0, view.getWidth(), view.getHeight());
                }
            });
            circle.addView(videoView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            circle.setOnClickListener(v -> {
                try {
                    if (videoView.isPlaying()) {
                        videoView.pause();
                    } else {
                        videoView.start();
                    }
                } catch (Throwable ignored) {
                }
            });
            container.addView(circle);
            videoHolder = circle;
        } else {
            MediaController controller = new MediaController(context);
            videoView.setMediaController(controller);
            controller.setAnchorView(videoView);
            container.addView(videoView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            videoHolder = videoView;
        }
        container.addView(errorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView closeView = new TextView(context);
        closeView.setText("✕");
        closeView.setTextColor(Color.WHITE);
        closeView.setTextSize(22);
        closeView.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12),
                AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        container.addView(closeView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END));
        closeView.setOnClickListener(v -> dialog.dismiss());

        videoView.setOnPreparedListener(mp -> {
            if (!dialog.isShowing()) {
                return;
            }
            if (round) {
                try {
                    mp.setLooping(true);
                } catch (Throwable ignored) {
                }
            }
            videoView.start();
        });
        videoView.setOnErrorListener((mp, what, extra) -> {
            if (!dialog.isShowing()) {
                return true;
            }
            videoHolder.setVisibility(View.GONE);
            errorView.setVisibility(View.VISIBLE);
            return true;
        });
        dialog.setOnDismissListener(d -> {
            try {
                videoView.stopPlayback();
            } catch (Throwable ignored) {
            }
            if (fullscreenDialog == dialog) {
                fullscreenDialog = null;
                fullscreenVideoView = null;
            }
        });
        dialog.setContentView(container);
        fullscreenDialog = dialog;
        fullscreenVideoView = videoView;
        dialog.show();
        try {
            videoView.setVideoPath(file.getAbsolutePath());
        } catch (Throwable e) {
            FileLog.e(e);
            videoHolder.setVisibility(View.GONE);
            errorView.setVisibility(View.VISIBLE);
        }
    }

    private void dismissFullscreen() {
        Dialog dialog = fullscreenDialog;
        VideoView videoView = fullscreenVideoView;
        fullscreenDialog = null;
        fullscreenVideoView = null;
        if (videoView != null) {
            try {
                videoView.stopPlayback();
            } catch (Throwable ignored) {
            }
        }
        if (dialog != null) {
            try {
                dialog.dismiss();
            } catch (Throwable ignored) {
            }
        }
    }

    private int probeDuration(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            String value = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (value != null) {
                return (int) Math.max(1, Long.parseLong(value) / 1000L);
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    private static String formatDuration(int seconds) {
        int minutes = seconds / 60;
        int secs = seconds % 60;
        return minutes + ":" + (secs < 10 ? "0" : "") + secs;
    }

    // --------------------------------------------------------------------- export

    private void exportArchive() {
        if (exporting || mode != MODE_DELETED) {
            return;
        }
        final Context currentContext = getContext();
        if (currentContext == null) {
            return;
        }
        final Context appContext = currentContext.getApplicationContext();
        final int account = UserConfig.selectedAccount;
        final long exportDialogId = dialogId;
        final String missingLabel = tr(R.string.NovagramDeletedMediaMissing);
        final String exportLabel = tr(R.string.NovagramDeletedExport);
        final String exportingLabel = tr(R.string.NovagramDeletedExporting);
        MessagesController controller = null;
        try {
            controller = MessagesController.getInstance(account);
        } catch (Throwable ignored) {
        }
        final MessagesController exportController = controller;
        exporting = true;
        if (exportView != null) {
            exportView.setEnabled(false);
            exportView.setText(exportingLabel);
        }
        exportExecutor.execute(() -> {
            ExportResult result;
            try {
                result = exportArchiveInternal(appContext, account, exportDialogId,
                        exportController, missingLabel);
            } catch (Throwable e) {
                FileLog.e(e);
                result = new ExportResult();
                result.error = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            }
            final ExportResult finalResult = result;
            AndroidUtilities.runOnUIThread(() -> {
                exporting = false;
                if (exportView != null) {
                    exportView.setEnabled(true);
                    exportView.setText(exportLabel);
                }
                if (finalResult.empty) {
                    showToast(tr(R.string.NovagramDeletedExportEmpty));
                } else if (finalResult.path != null && finalResult.error == null) {
                    showToast(LocaleController.formatString(
                            R.string.NovagramDeletedExportDone, finalResult.path));
                } else {
                    String reason = finalResult.error != null ? finalResult.error : "?";
                    showToast(LocaleController.formatString(
                            R.string.NovagramDeletedExportFailed, reason));
                }
            });
        });
    }

    private ExportResult exportArchiveInternal(Context context, int account, long exportDialogId,
                                               MessagesController controller, String missingLabel)
            throws Exception {
        ExportResult result = new ExportResult();
        ArrayList<NovagramHistoryStore.DeletedRow> rows = NovagramHistoryStore.queryDeleted(
                account, exportDialogId, null, null, null, 0, 0);
        if (rows.isEmpty()) {
            result.empty = true;
            return result;
        }
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        final String zipName = "Novagram_deleted_" + stamp + ".zip";
        final File temp = File.createTempFile("Novagram_deleted_", ".zip", context.getCacheDir());
        try {
            StringBuilder textIndex = new StringBuilder();
            JSONArray jsonIndex = new JSONArray();
            HashMap<String, Boolean> usedNames = new HashMap<>();
            try (ZipOutputStream zos = new ZipOutputStream(
                    new BufferedOutputStream(new FileOutputStream(temp)))) {
                byte[] buffer = new byte[32768];
                for (int i = 0; i < rows.size(); i++) {
                    NovagramHistoryStore.DeletedRow row = rows.get(i);
                    JSONObject snapshot = parse(row.snapshot);
                    TLRPC.Message message = NovagramHistoryStore.messageFromBlob(row.blob);
                    String header = formatDeletedHeaderForExport(row, snapshot, controller);
                    String body = NovagramHistoryStore.displayText(snapshot, null);
                    String mt = snapshot.optString("mt", "");
                    String mime = snapshotMime(snapshot, message);
                    String kind = snapshotKind(snapshot, message, mime);
                    boolean fileMedia = hasFileMedia(kind, mt, mime);
                    File media = fileMedia
                            ? resolveDeletedMediaFile(row, snapshot, message, context, account)
                            : null;
                    String mediaEntry = null;
                    boolean mediaMissing = false;
                    if (fileMedia && media != null) {
                        String ext = fileExtension(media.getName());
                        String baseName = "media/" + sanitizeName(row.dialogId + "_" + row.mid);
                        String entryName = baseName + ext;
                        int suffix = 1;
                        while (usedNames.containsKey(entryName)) {
                            entryName = baseName + "_" + (suffix++) + ext;
                        }
                        try (FileInputStream in = new FileInputStream(media)) {
                            usedNames.put(entryName, Boolean.TRUE);
                            zos.putNextEntry(new ZipEntry(entryName));
                            int n;
                            while ((n = in.read(buffer)) != -1) {
                                zos.write(buffer, 0, n);
                            }
                            zos.closeEntry();
                            mediaEntry = entryName;
                        } catch (Throwable e) {
                            FileLog.e(e);
                            mediaMissing = true;
                            try {
                                zos.closeEntry();
                            } catch (Throwable ignored) {
                            }
                        }
                    } else if (fileMedia) {
                        mediaMissing = true;
                    }

                    if (textIndex.length() > 0) {
                        textIndex.append("\n\n");
                    }
                    textIndex.append(header).append('\n').append(body).append('\n');
                    String mediaLabel = NovagramHistoryStore.mediaLabel(snapshot);
                    if (mediaEntry != null) {
                        textIndex.append('[').append(mediaEntry).append(']').append('\n');
                    } else if (mediaMissing) {
                        if (!mediaLabel.isEmpty()) {
                            textIndex.append('[').append(mediaLabel).append("] ").append('\n');
                        }
                        textIndex.append('[').append(missingLabel).append(']').append('\n');
                    } else if (!mediaLabel.isEmpty()) {
                        textIndex.append('[').append(mediaLabel).append(']').append('\n');
                    }

                    try {
                        JSONObject item = new JSONObject();
                        item.put("dialogId", row.dialogId);
                        item.put("id", row.mid);
                        item.put("timestamp", row.timestamp);
                        int date = snapshot.optInt("dt", 0);
                        item.put("date", date);
                        item.put("dateText", NovagramHistoryStore.formatTime(date));
                        item.put("senderId", snapshot.optString("f", ""));
                        item.put("text", snapshot.optString("x", ""));
                        item.put("mediaKind", kind);
                        item.put("mediaMime", mime);
                        item.put("mediaName", snapshot.optString("mname", ""));
                        if (mediaEntry != null) {
                            item.put("mediaFile", mediaEntry);
                        }
                        if (mediaMissing) {
                            item.put("mediaMissing", true);
                        }
                        if (snapshot.length() > 0) {
                            item.put("snapshot", snapshot);
                        }
                        jsonIndex.put(item);
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }
                zos.putNextEntry(new ZipEntry("deleted_messages.txt"));
                zos.write(textIndex.toString().getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
                JSONObject root = new JSONObject();
                root.put("exportedAt", NovagramHistoryStore.nowSeconds());
                root.put("account", account);
                root.put("dialogId", exportDialogId);
                root.put("count", jsonIndex.length());
                root.put("messages", jsonIndex);
                zos.putNextEntry(new ZipEntry("deleted_messages.json"));
                zos.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }

            boolean published = false;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver resolver = context.getContentResolver();
                Uri pendingUri = null;
                try {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, zipName);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                            Environment.DIRECTORY_DOWNLOADS + "/Novagram_deleted");
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    Uri uri = resolver.insert(
                            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                            values);
                    pendingUri = uri;
                    if (uri != null) {
                        boolean ok = false;
                        try (FileInputStream in = new FileInputStream(temp);
                             OutputStream os = resolver.openOutputStream(uri)) {
                            if (os != null) {
                                copyStream(in, os);
                                ok = true;
                            }
                        }
                        if (ok) {
                            ContentValues done = new ContentValues();
                            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                            resolver.update(uri, done, null, null);
                            result.path = Environment.DIRECTORY_DOWNLOADS
                                    + "/Novagram_deleted/" + zipName;
                            published = true;
                            pendingUri = null;
                        } else {
                            try {
                                resolver.delete(uri, null, null);
                            } catch (Throwable ignored) {
                            }
                            pendingUri = null;
                        }
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                if (pendingUri != null) {
                    try {
                        resolver.delete(pendingUri, null, null);
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (!published) {
                File base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (base == null) {
                    base = context.getExternalFilesDir(null);
                }
                if (base == null) {
                    base = context.getFilesDir();
                }
                File dir = new File(base, "Novagram_deleted");
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new IOException("mkdirs failed: " + dir);
                }
                File dest = new File(dir, zipName);
                if (dest.exists()) {
                    String baseName = zipName.substring(0, zipName.length() - 4);
                    int suffix = 1;
                    do {
                        dest = new File(dir, baseName + "_" + (suffix++) + ".zip");
                    } while (dest.exists());
                }
                try (FileInputStream in = new FileInputStream(temp);
                     FileOutputStream out = new FileOutputStream(dest)) {
                    copyStream(in, out);
                }
                result.path = dest.getAbsolutePath();
            }
            return result;
        } finally {
            try {
                if (temp.exists()) {
                    temp.delete();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void copyStream(FileInputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[32768];
        int n;
        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
        }
        out.flush();
    }

    private static String fileExtension(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot < name.length() - 10) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = dot + 1; i < name.length(); i++) {
            char c = name.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                sb.append(c);
            }
        }
        return sb.length() == 0 ? "" : "." + sb.toString().toLowerCase(Locale.US);
    }

    private static String sanitizeName(String value) {
        if (value == null) {
            return "media";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        return sb.length() == 0 ? "media" : sb.toString();
    }

    private TextView makeBadge(String text, int textColorKey) {
        TextView badge = new TextView(getContext());
        badge.setText(text);
        badge.setTextSize(10);
        badge.setLetterSpacing(0.04f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setTextColor(getThemedColor(textColorKey));
        badge.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(3),
                AndroidUtilities.dp(8), AndroidUtilities.dp(3));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(8));
        bg.setColor(getThemedColor(Theme.key_windowBackgroundGray));
        badge.setBackground(bg);
        return badge;
    }

    private TextView makeCardAction(String text, int textColorKey, Runnable action) {
        TextView button = new TextView(getContext());
        button.setText(text);
        button.setTextSize(13);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(getThemedColor(textColorKey));
        button.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(7),
                AndroidUtilities.dp(12), AndroidUtilities.dp(7));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(10));
        bg.setColor(getThemedColor(Theme.key_windowBackgroundGray));
        button.setBackground(bg);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void addEntryCard(String badge, int badgeColorKey, String header, String body,
                              View mediaView, Runnable onCopy, Runnable onDelete, String deleteLabel) {
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(AndroidUtilities.dp(14));
        cardBg.setColor(getThemedColor(Theme.key_windowBackgroundWhite));
        card.setBackground(cardBg);
        card.setPadding(AndroidUtilities.dp(13), AndroidUtilities.dp(11),
                AndroidUtilities.dp(13), AndroidUtilities.dp(11));
        LinearLayout.LayoutParams cardParams = LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        cardParams.bottomMargin = AndroidUtilities.dp(10);

        LinearLayout headerRow = new LinearLayout(getContext());
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        if (badge != null && !badge.isEmpty()) {
            headerRow.addView(makeBadge(badge, badgeColorKey),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }
        if (header != null && !header.isEmpty()) {
            TextView headerView = new TextView(getContext());
            headerView.setText(header);
            headerView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
            headerView.setTextSize(12);
            headerView.setMaxLines(2);
            headerView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams headerParams = LayoutHelper.createLinear(
                    0, LayoutHelper.WRAP_CONTENT, 1f);
            headerParams.leftMargin = (badge != null && !badge.isEmpty()) ? AndroidUtilities.dp(8) : 0;
            headerRow.addView(headerView, headerParams);
        }
        card.addView(headerRow, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView bodyView = new TextView(getContext());
        bodyView.setText(body);
        bodyView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        bodyView.setTextSize(15);
        bodyView.setLineSpacing(AndroidUtilities.dp(3), 1f);
        bodyView.setTextIsSelectable(true);
        bodyView.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
        card.addView(bodyView, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        if (mediaView != null) {
            card.addView(mediaView);
        }

        LinearLayout actions = new LinearLayout(getContext());
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(2));
        card.addView(actions, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        if (onCopy != null) {
            TextView copyView = makeCardAction("Копировать",
                    Theme.key_windowBackgroundWhiteBlueHeader, onCopy);
            LinearLayout.LayoutParams copyParams = LayoutHelper.createLinear(
                    LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
            copyParams.rightMargin = AndroidUtilities.dp(8);
            actions.addView(copyView, copyParams);
        }
        if (onDelete != null && deleteLabel != null) {
            TextView deleteView = makeCardAction(deleteLabel,
                    Theme.key_text_RedRegular, onDelete);
            actions.addView(deleteView, LayoutHelper.createLinear(
                    LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }
        if (onCopy != null) {
            card.setOnLongClickListener(v -> {
                onCopy.run();
                return true;
            });
        }
        listContainer.addView(card, cardParams);
    }

    private void addEmpty(String title, String detail) {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(48),
                AndroidUtilities.dp(16), AndroidUtilities.dp(48));
        TextView titleView = new TextView(getContext());
        titleView.setText(title);
        titleView.setTextSize(16);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setGravity(Gravity.CENTER);
        titleView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        box.addView(titleView, LayoutHelper.createLinear(
                LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        TextView detailView = new TextView(getContext());
        detailView.setText(detail);
        detailView.setTextSize(14);
        detailView.setGravity(Gravity.CENTER);
        detailView.setLineSpacing(AndroidUtilities.dp(2), 1f);
        detailView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        LinearLayout.LayoutParams detailParams = LayoutHelper.createLinear(
                LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        detailParams.topMargin = AndroidUtilities.dp(6);
        box.addView(detailView, detailParams);
        listContainer.addView(box, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void addMore() {
        TextView more = new TextView(getContext());
        more.setText("Показать ещё");
        more.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueHeader));
        more.setTextSize(14);
        more.setTypeface(Typeface.DEFAULT_BOLD);
        more.setGravity(Gravity.CENTER);
        more.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12),
                AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(12));
        bg.setColor(getThemedColor(Theme.key_windowBackgroundWhite));
        more.setBackground(bg);
        more.setOnClickListener(v -> {
            limit += PAGE_SIZE;
            reload();
        });
        LinearLayout.LayoutParams params = LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        params.topMargin = AndroidUtilities.dp(2);
        params.bottomMargin = AndroidUtilities.dp(12);
        listContainer.addView(more, params);
    }

    private void copyEntry(JSONObject snapshot, byte[] blob) {
        String text = snapshot != null ? snapshot.optString("x", "") : "";
        if (text.isEmpty()) {
            text = textFromBlob(blob);
        }
        copyText(text);
    }

    private void copyText(String text) {
        if (text == null) text = "";
        AndroidUtilities.addToClipboard(text);
        if (BulletinFactory.canShowBulletin(this)) {
            BulletinFactory.of(this).createCopyBulletin("Скопировано").show();
        }
    }
}
