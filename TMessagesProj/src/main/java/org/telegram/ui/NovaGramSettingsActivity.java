package org.telegram.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.View;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.novagram.NovagramChatVault;
import org.telegram.novagram.NovagramConfig;
import org.telegram.novagram.NovagramTrust;
import org.telegram.novagram.NovagramUpdater;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * NovaGram settings, split into folders: the root screen is a list of categories,
 * each category opens its own screen. New features should go into an existing category instead
 * of growing one long flat list.
 */
public class NovaGramSettingsActivity extends UniversalFragment {

    private static final String ARG_SECTION = "novagram_section";
    private static final String ARG_SCROLL_TO_ID = "novagram_scroll_to_id";

    static final int SECTION_GENERAL = 1001;
    static final int SECTION_ACCOUNT = 1002;
    static final int SECTION_CHAT = 1003;
    static final int SECTION_NETWORK = 1004;
    static final int SECTION_SYNC = 1006;
    static final int SECTION_TABS = 1007;
    static final int SECTION_TOS = 1008;

    static final int BUTTON_POLL_VOTES = 1;
    static final int BUTTON_FORWARDS_COUNT = 2;
    static final int BUTTON_HIDE_PREMIUM_STAR = 3;
    static final int BUTTON_HIDE_PREMIUM = 4;
    static final int BUTTON_DISABLE_VIDEO_AVATARS = 5;
    static final int BUTTON_DISABLE_WALLPAPERS = 6;
    static final int BUTTON_ALLOW_COPY_PROTECTED = 7;
    static final int BUTTON_CONFIRM_CALLS = 8;
    static final int BUTTON_CONFIRM_MEDIA = 9;
    static final int BUTTON_SHOW_SECONDS = 10;
    static final int BUTTON_STICKER_SIZE = 11;
    static final int BUTTON_GIF_SIZE = 12;
    static final int BUTTON_SCREENSHOT_MODE = 13;
    static final int BUTTON_ADBLOCK = 14;
    static final int BUTTON_OFFLINE_MODE = 15;
    static final int BUTTON_SAVE_DELETED = 17;
    static final int BUTTON_SAVE_EDITED = 18;
    static final int BUTTON_PER_CHAT = 19;
    static final int BUTTON_LOCAL_PREMIUM = 20;
    static final int BUTTON_SYNC_ALL = 21;
    static final int BUTTON_CUSTOM_TITLE = 22;
    static final int BUTTON_GHOST_READ = 23;
    static final int BUTTON_GHOST_TYPING = 24;
    static final int BUTTON_GHOST_ONLINE = 25;
    static final int BUTTON_GHOST_STORIES = 26;
    static final int BUTTON_GHOST_READ_ON_REPLY = 27;
    static final int BUTTON_GHOST_USERS = 28;
    static final int BUTTON_GHOST_GROUPS = 29;
    static final int BUTTON_GHOST_CHANNELS = 30;
    static final int BUTTON_SHOW_MESSAGE_ID = 31;
    static final int BUTTON_EDITED_MARK = 32;
    static final int BUTTON_DELETED_MARK = 33;
    static final int BUTTON_SERVICE_TIME = 34;
    static final int BUTTON_UNLIMITED_STICKERS = 35;
    static final int BUTTON_HIDE_COUNTERS = 36;
    static final int BUTTON_REMOVE_TAIL = 37;
    static final int BUTTON_SIMPLE_QUOTES = 38;
    static final int BUTTON_STICKER_SHAPE = 39;
    static final int BUTTON_COMMA_MENTION = 40;
    static final int BUTTON_DOUBLE_TAP = 41;
    static final int BUTTON_DISABLE_STORIES = 42;
    static final int BUTTON_AVATAR_CORNERS = 43;
    static final int BUTTON_DISABLE_PROFILE_AVATAR_BLUR = 44;
    static final int BUTTON_DISABLE_GOOEY_AVATAR = 46;
    static final int BUTTON_DO_NOT_SHARE_PHONE = 47;
    static final int BUTTON_DISABLE_PROXY_WHEN_VPN = 48;
    static final int BUTTON_SUMMARIZE_BUTTON = 49;
    static final int BUTTON_CUSTOM_TITLE_USER_NAME = 50;
    static final int BUTTON_USE_SYSTEM_FONT = 51;
    static final int BUTTON_ALWAYS_SHOW_DOWNLOAD = 52;
    static final int BUTTON_NEW_YEAR_HAT = 53;
    static final int BUTTON_DISABLE_HEADER_SHADOW = 54;
    static final int BUTTON_HEADER_DECORATION = 55;
    static final int BUTTON_DEFAULT_VIDEO_QUALITY = 56;
    static final int BUTTON_CUSTOM_DOH = 57;
    static final int BUTTON_USE_SYSTEM_DNS = 58;
    static final int BUTTON_IP_STRATEGY = 59;
    static final int BUTTON_STICKER_RADIUS = 60;
    static final int BUTTON_MEDIA_ROUNDING = 61;
    static final int BUTTON_MEDIA_RADIUS = 62;
    static final int BUTTON_SEARCH = 63;
    static final int BUTTON_DISABLE_AI_EDITOR = 64;
    static final int BUTTON_ALWAYS_VIDEOS_HD = 65;
    static final int BUTTON_HIDE_SEEN_TOOLTIP = 66;
    static final int BUTTON_SMALL_GIF = 67;
    static final int BUTTON_DISABLE_GLOBAL_SEARCH = 68;
    static final int BUTTON_DISABLE_FLOATING = 69;
    static final int BUTTON_MEDIA_PREVIEW = 70;
    static final int BUTTON_DISABLE_UNDO = 71;
    static final int BUTTON_DISABLE_NUMBER_ROUNDING = 72;
    static final int BUTTON_DISABLE_AUTO_WEB_LOGIN = 73;
    static final int BUTTON_DISABLE_NOTIFICATION_BUBBLES = 74;
    static final int BUTTON_PASSCODE = 75;
    static final int BUTTON_SQUARE_FAB = 76;
    static final int BUTTON_HIDE_DIVIDERS = 77;
    static final int BUTTON_HIDE_STICKER_TIME = 78;
    static final int BUTTON_HIDE_ALL_CHATS_TAB = 79;
    static final int BUTTON_HIDE_CONTACTS_IN_DIALOGS = 80;
    static final int BUTTON_HIDE_SEND_AS = 81;
    static final int BUTTON_HIDE_REACTIONS = 82;
    static final int BUTTON_CENTER_ACTION_BAR_TITLE = 83;
    static final int BUTTON_HIDE_ACTION_BAR_STATUS = 84;
    static final int BUTTON_HIDE_DIALOGS_SEARCH_FIELD = 85;
    static final int BUTTON_HIDE_SHARE_BUTTON = 86;
    static final int BUTTON_HIDE_STORIES_IN_ARCHIVE = 87;
    static final int BUTTON_DISABLE_UNARCHIVE_SWIPE = 88;
    static final int BUTTON_ARCHIVE_ON_PULL = 89;
    static final int BUTTON_DISABLE_RECENT_FILES = 90;
    static final int BUTTON_HIDE_SAVED_TAGS = 91;
    static final int BUTTON_SKIP_OWN_VOICE_AUTOPLAY = 92;
    static final int BUTTON_DISABLE_WEBAPP_FULLSCREEN = 93;
    static final int BUTTON_DISABLE_LAUNCH_ANIMATION = 94;
    static final int BUTTON_SHARE_WITHOUT_SOUND = 95;
    static final int BUTTON_SHOW_VOICE_FILE_SIZE = 96;
    static final int BUTTON_OPEN_LINKS_EXTERNAL = 97;
    static final int BUTTON_STRIP_BOT_LINK_PARAMS = 98;
    static final int BUTTON_RECENT_ONLINE_DOTS = 99;
    static final int BUTTON_SKIP_BOT_SHARE_POPUP = 100;
    static final int BUTTON_QUICK_REPEAT = 101;
    static final int BUTTON_DISABLE_QUICK_REACTION = 102;
    static final int BUTTON_MULTI_FORWARD = 103;
    static final int BUTTON_DISABLE_DIALOG_THUMBNAILS = 104;
    static final int BUTTON_HIDE_KEYBOARD_ON_SCROLL = 105;
    static final int BUTTON_DISABLE_VIBRATION = 106;
    static final int BUTTON_DISABLE_PROXIMITY_SENSOR = 107;
    static final int BUTTON_GIF_PLAYBACK_CONTROL = 108;
    static final int BUTTON_OPEN_LINKS_WITHOUT_CONFIRM = 109;
    static final int BUTTON_REVEAL_SPOILERS_IMMEDIATELY = 110;
    static final int BUTTON_SHOW_ID_AND_DC_IN_PROFILE = 111;
    static final int BUTTON_IGNORE_MUTED_IN_FOLDER_COUNTERS = 112;
    static final int BUTTON_DISABLE_SWIPE_TO_NEXT_CHANNEL = 113;
    static final int BUTTON_SHOW_FORWARD_DATE = 114;
    static final int BUTTON_SEND_LINKS_WITHOUT_PREVIEW = 115;
    static final int BUTTON_DISABLE_PREMIUM_STICKERS_ANIMATION = 116;
    static final int BUTTON_HIDE_PHONE_NUMBER = 117;
    static final int BUTTON_DISABLE_MIC_CAMERA_SWITCH = 118;
    static final int BUTTON_ANONYMIZE_FILENAMES = 119;
    static final int BUTTON_DISABLE_REACTIONS_ANIMATION = 120;
    static final int BUTTON_PHOTO_VIEWER_AUTO_ROTATE = 121;
    static final int BUTTON_DISABLE_FLOATING_DATE_ON_SCROLL = 122;
    static final int BUTTON_DISABLE_SWIPE_BACK_IN_CHAT = 123;
    static final int BUTTON_USE_SYSTEM_FONT_GLOBAL = 124;
    static final int BUTTON_HIDE_CAMERA_IN_ATTACH = 125;
    static final int BUTTON_DISABLE_GREETING_STICKER = 126;
    static final int BUTTON_HIDE_SEND_GIFT_BUTTON = 127;
    static final int BUTTON_DISABLE_NEXT_VOICE_AUTOPLAY = 128;
    static final int BUTTON_HIDE_SIMILAR_CHANNELS = 129;
    static final int BUTTON_GO_TO_FIRST_MESSAGE = 130;
    static final int BUTTON_STRIP_EXIF_ON_SEND = 131;
    static final int BUTTON_TAB_STYLE = 132;
    static final int BUTTON_MESSAGE_FILTERS = 133;
    static final int BUTTON_EXPORT_SETTINGS = 134;
    static final int BUTTON_IMPORT_SETTINGS = 135;
    static final int BUTTON_RESET_SETTINGS = 136;
    static final int BUTTON_TG_WS_PROXY = 137;
    static final int BUTTON_TG_WS_PORT = 138;
    static final int BUTTON_TG_WS_DC_MAP = 139;
    static final int BUTTON_TG_WS_STOP_BG = 140;
    static final int BUTTON_TG_WS_LOG = 141;
    static final int BUTTON_EMERGENCY_PROXY = 142;
    static final int BUTTON_VOICE_FILTER = 143;
    static final int BUTTON_VOICE_TRANSCRIBE_MODE = 144;
    static final int BUTTON_STT_API_URL = 145;
    static final int BUTTON_STT_API_KEY = 146;
    static final int BUTTON_STT_MODEL = 147;
    static final int BUTTON_TRANSLATE_PROVIDER = 148;
    static final int BUTTON_TRANSLATE_LANG = 149;
    static final int BUTTON_TRANSLATE_URL = 150;
    static final int BUTTON_TRANSLATE_KEY = 151;
    static final int BUTTON_TRANSLATE_MODEL = 152;
    static final int BUTTON_TRANSLATE_PROMPT = 153;
    static final int BUTTON_LOCK_ARCHIVE = 154;
    static final int BUTTON_CHAT_PRESET = 155;
    static final int BUTTON_FLAT_DESIGN = 156;
    static final int BUTTON_SYNC_TAGS = 157;
    static final int BUTTON_SYNC_KEEP = 158;
    static final int BUTTON_SYNC_SETTINGS = 159;
    static final int BUTTON_SYNC_APPEARANCE = 160;
    static final int BUTTON_SYNC_INTERVAL = 161;
    static final int BUTTON_TG_WS_ADD_PROXY = 162;
    static final int BUTTON_PANGU_SEND = 163;
    static final int BUTTON_PANGU_RECEIVE = 164;
    static final int BUTTON_SEND_WITHOUT_FORMATTING = 165;
    static final int BUTTON_DISABLE_CLOUD_DRAFTS = 166;
    static final int BUTTON_HIDE_BLOCKED_MESSAGES = 167;
    static final int BUTTON_OPEN_AS_JSON = 168;
    static final int BUTTON_SHOW_OWN_AVATAR_GROUPS = 169;
    static final int BUTTON_AUTO_ARCHIVE_NON_CONTACTS = 170;
    static final int BUTTON_DELETED_GHOST_ICON = 171;
    static final int BUTTON_UNLIMITED_LOCAL_FOLDERS = 172;
    static final int BUTTON_TRACK_LAST_SEEN_LOCALLY = 173;
    static final int BUTTON_HIDE_ONLINE_COUNTER = 174;
    static final int BUTTON_BLOCK_BOT_WEBAPPS = 175;
    static final int BUTTON_BLOCK_BOT_WIDGETS = 176;
    static final int BUTTON_CF_PROXY_ENABLED = 177;
    static final int BUTTON_CF_PROXY_CUSTOM_DOMAIN = 178;
    static final int BUTTON_CF_PROXY_DOMAIN = 179;
    static final int BUTTON_CF_PROXY_TEST = 180;
    static final int BUTTON_CF_WORKER_ENABLED = 181;
    static final int BUTTON_CF_WORKER_DOMAINS = 182;
    static final int BUTTON_CF_WORKER_TEST = 183;
    static final int BUTTON_UNLIMITED_FAV_STICKERS = 184;
    static final int BUTTON_UNLIMITED_SAVED_GIFS = 185;
    static final int BUTTON_FAV_STICKERS_SEND_ALL = 186;
    static final int BUTTON_SAVED_GIFS_SEND_ALL = 187;
    static final int BUTTON_STICKER_PACK_SEND = 188;
    static final int BUTTON_DISABLE_LIQUID_GLASS = 189;
    static final int BUTTON_DISABLE_ANIMATIONS = 190;
    static final int BUTTON_CREATE_LOCAL_FOLDER = 191;
    static final int BUTTON_MANAGE_FOLDERS = 192;
    static final int BUTTON_HIDE_BOTTOM_TAB_BAR = 193;
    static final int BUTTON_TRUST = 194;
    static final int BUTTON_ZALGO_FILTER = 195;
    static final int BUTTON_GHOST_ACCOUNT = 196;
    static final int BUTTON_UPDATE_BETA = 197;
    static final int BUTTON_UPDATE_CHECK = 198;
    static final int BUTTON_UPDATE_INSTALL = 199;
    static final int BUTTON_CHAT_VAULT = 9999;
    static final int BUTTON_OPEN_DICTATION = 9998;
    static final int BUTTON_BOTTOM_TAB_BASE = 200;
    static final int BUTTON_FOLDER_TAB_BASE = 10000;

    private int section;
    private int scrollToButtonId = -1;
    private int pendingScrollPosition = -1;
    private boolean tosWarningShowing;
    private org.telegram.ui.Components.NovaGramAvatarPreview avatarPreview;
    private org.telegram.ui.Cells.ThemePreviewMessagesCell messagesPreview;
    private android.widget.TextView headerPreviewTitle;

    private static final int TG_WS_STATUS_REFRESH_MS = 2000;
    private static final int ITEM_TG_WS_STATUS = 0x7f0f0001;
    private boolean tgWsResumed;
    private boolean tgWsRefreshScheduled;
    private String lastTgWsStatusText;
    private final Runnable tgWsRefreshRunnable = this::refreshTgWsStatus;
    private boolean updateCheckStarted;
    private boolean updateChecking;
    private boolean updateDownloading;
    private String updateStatusText;

    public static NovaGramSettingsActivity newInstance(int section) {
        return newInstance(section, -1);
    }

    public static NovaGramSettingsActivity newInstance(int section, int scrollToButtonId) {
        Bundle args = new Bundle();
        args.putInt(ARG_SECTION, section);
        args.putInt(ARG_SCROLL_TO_ID, scrollToButtonId);
        return new NovaGramSettingsActivity(args);
    }

    public NovaGramSettingsActivity() {
        super();
    }

    public NovaGramSettingsActivity(Bundle args) {
        super();
        this.arguments = args;
    }

    @Override
    public boolean onFragmentCreate() {
        if (arguments != null) {
            section = arguments.getInt(ARG_SECTION, 0);
            scrollToButtonId = arguments.getInt(ARG_SCROLL_TO_ID, -1);
        }
        return super.onFragmentCreate();
    }

    @Override
    protected CharSequence getTitle() {
        switch (section) {
            case SECTION_GENERAL: return "Основные";
            case SECTION_ACCOUNT: return "Аккаунт";
            case SECTION_CHAT: return "Чат";
            case SECTION_NETWORK: return "Сеть";
            case SECTION_SYNC: return "Синхронизация";
            case SECTION_TABS: return LocaleController.getString(R.string.NovagramSectionTabs);
            case SECTION_TOS: return "Вне правил Telegram";
            default: return LocaleController.getString(R.string.NovagramTitle);
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        switch (section) {
            case SECTION_GENERAL: fillGeneral(items); break;
            case SECTION_ACCOUNT: fillAccount(items); break;
            case SECTION_CHAT: fillChat(items); break;
            case SECTION_NETWORK: fillNetwork(items); break;
            case SECTION_SYNC: fillSync(items); break;
            case SECTION_TABS: fillTabs(items); break;
            case SECTION_TOS: fillToS(items); break;
            default: fillMain(items); break;
        }
        for (UItem item : items) {
            if (item.viewType == UniversalAdapter.VIEW_TYPE_CHECK && item.text != null && item.text.length() > 30) {
                item.wrapText = true;
            }
        }
        if (scrollToButtonId > 0) {
            int found = -1;
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).id == scrollToButtonId) {
                    found = i;
                    break;
                }
            }
            scrollToButtonId = -1;
            pendingScrollPosition = found;
        }
    }

    @Override
    protected void onViewCreated(View view) {
        super.onViewCreated(view);
        if (pendingScrollPosition >= 0 && listView != null) {
            final int pos = pendingScrollPosition;
            pendingScrollPosition = -1;
            listView.post(() -> {
                if (listView == null) return;
                if (listView.getLayoutManager() instanceof androidx.recyclerview.widget.LinearLayoutManager) {
                    ((androidx.recyclerview.widget.LinearLayoutManager) listView.getLayoutManager())
                            .scrollToPositionWithOffset(pos, org.telegram.messenger.AndroidUtilities.dp(48));
                } else {
                    listView.scrollToPosition(pos);
                }
                listView.highlightRow(() -> pos);
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (section == 0 && !updateCheckStarted) {
            updateCheckStarted = true;
            startUpdateCheck(false);
        }
        if (section == SECTION_TOS) {
            maybeShowTosWarning();
        }
        if (section == SECTION_NETWORK) {
            tgWsResumed = true;
            cancelTgWsRefresh();
            refreshTgWsStatus();
        }
    }

    @Override
    public void onPause() {
        tgWsResumed = false;
        cancelTgWsRefresh();
        super.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        tgWsResumed = false;
        cancelTgWsRefresh();
        super.onFragmentDestroy();
    }

    private void startUpdateCheck(boolean userInitiated) {
        if (updateChecking || updateDownloading) {
            return;
        }
        updateChecking = true;
        if (userInitiated) {
            updateStatusText = "Проверка…";
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
        }
        final boolean beta = NovagramUpdater.isBetaChannel();
        NovagramUpdater.checkForUpdates(beta, (info, error) -> {
            updateChecking = false;
            if (error != null) {
                updateStatusText = "Ошибка";
                if (userInitiated) {
                    BulletinFactory.of(this).createErrorBulletin("Обновления: " + error).show();
                }
            } else if (info != null && info.updateAvailable) {
                updateStatusText = "Доступна " + info.tagName;
                if (userInitiated) {
                    BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.info, "Доступно обновление " + info.tagName)
                            .show();
                }
            } else {
                updateStatusText = "Актуально";
                if (userInitiated) {
                    BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.contact_check, "Установлена последняя версия")
                            .show();
                }
            }
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
        });
    }

    private void startUpdateDownload() {
        NovagramUpdater.UpdateInfo info = NovagramUpdater.getCachedUpdate();
        if (info == null || !info.updateAvailable || updateDownloading) {
            return;
        }
        if (getParentActivity() == null) {
            return;
        }
        updateDownloading = true;
        AlertDialog progressDialog = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_LOADING);
        progressDialog.setCanCancel(false);
        progressDialog.setMessage("Подготовка обновления…");
        showDialog(progressDialog);
        NovagramUpdater.downloadAndInstall(getParentActivity(), info,
                (percent, stage) -> {
                    if (progressDialog.isShowing()) {
                        progressDialog.setMessage(stage);
                    }
                },
                error -> {
                    updateDownloading = false;
                    try {
                        progressDialog.dismiss();
                    } catch (Throwable ignored) {
                    }
                    if (error != null) {
                        BulletinFactory.of(this).createErrorBulletin(error).show();
                    }
                });
    }

    private void openChatVaultDialog() {
        if (getParentActivity() == null) {
            return;
        }
        Runnable showList = () -> {
            java.util.ArrayList<Long> ids = NovagramChatVault.getLockedIds(currentAccount);
            if (ids.isEmpty()) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.info, "Сейф чатов пуст").show();
                return;
            }
            CharSequence[] titles = new CharSequence[ids.size()];
            for (int i = 0; i < ids.size(); i++) {
                final long did = ids.get(i);
                if (org.telegram.novagram.NovagramConfig.isScreenshotMode) {
                    boolean isUser = org.telegram.messenger.DialogObject.isUserDialog(did);
                    boolean isChannel = false;
                    if (!isUser && !org.telegram.messenger.DialogObject.isEncryptedDialog(did)) {
                        org.telegram.tgnet.TLRPC.Chat chat = getMessagesController().getChat(-did);
                        isChannel = chat != null && org.telegram.messenger.ChatObject.isChannel(chat);
                    }
                    titles[i] = org.telegram.novagram.NovagramConfig.getMaskedName(did, isUser, isChannel);
                } else {
                    titles[i] = org.telegram.messenger.DialogObject.getName(currentAccount, did);
                }
            }
            AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
            b.setTitle("Сейф чатов (" + ids.size() + ")");
            b.setItems(titles, (d, which) -> {
                long did = ids.get(which);
                android.os.Bundle args = new android.os.Bundle();
                if (org.telegram.messenger.DialogObject.isEncryptedDialog(did)) {
                    args.putInt("enc_id", org.telegram.messenger.DialogObject.getEncryptedChatId(did));
                } else if (org.telegram.messenger.DialogObject.isUserDialog(did)) {
                    args.putLong("user_id", did);
                } else {
                    args.putLong("chat_id", -did);
                }
                NovagramChatVault.grantOnce(currentAccount, did);
                presentFragment(new ChatActivity(args));
            });
            b.setNeutralButton("Открыть все", (d, w) -> {
                AlertDialog.Builder confirm = new AlertDialog.Builder(getParentActivity());
                confirm.setTitle("Снять защиту со всех чатов?");
                confirm.setMessage("Все скрытые чаты снова появятся в общем списке и уведомлениях.");
                confirm.setPositiveButton("Открыть все", (cd, cw) -> {
                    for (long did : ids) {
                        NovagramChatVault.setLocked(currentAccount, did, false);
                    }
                    org.telegram.messenger.NotificationCenter.getInstance(currentAccount)
                            .postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                });
                confirm.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                showDialog(confirm.create());
            });
            b.setNegativeButton(LocaleController.getString(R.string.Close), null);
            showDialog(b.create());
        };
        if (!NovagramChatVault.canAuthenticate(getParentActivity())) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, "Задайте PIN-код или блокировку экрана (требуется Android 11+)").show();
            return;
        }
        NovagramChatVault.authenticate(
                getParentActivity(),
                "Сейф чатов NovaGram",
                "Подтвердите личность для доступа к скрытым чатам",
                showList);
    }

    private void maybeShowTosWarning() {
        if (NovagramConfig.tosWarningAcknowledged || tosWarningShowing) {
            return;
        }
        if (getParentActivity() == null || getParentActivity().isFinishing()) {
            return;
        }
        tosWarningShowing = true;
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Вне правил Telegram");
        builder.setMessage("Функции этого раздела могут нарушать правила и API Terms Telegram: режим призрака, сохранение удалённых и изменённых сообщений, копирование защищённого контента, блокировка рекламы и локальный Premium.\n\nВозможны ограничения API, предупреждение в профиле или ограничение аккаунта.");
        builder.setPositiveButton("Я понимаю риск", (dialog, which) -> {
            tosWarningShowing = false;
            NovagramConfig.setTosWarningAcknowledged(true);
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
        });
        builder.setNegativeButton("Назад", (dialog, which) -> {
            tosWarningShowing = false;
            finishFragment();
        });
        AlertDialog alertDialog = builder.create();
        alertDialog.setCancelable(false);
        showDialog(alertDialog);
    }

    private void scheduleTgWsRefresh() {
        if (tgWsRefreshScheduled || !tgWsResumed) {
            return;
        }
        tgWsRefreshScheduled = true;
        org.telegram.messenger.AndroidUtilities.runOnUIThread(tgWsRefreshRunnable, TG_WS_STATUS_REFRESH_MS);
    }

    private void cancelTgWsRefresh() {
        tgWsRefreshScheduled = false;
        org.telegram.messenger.AndroidUtilities.cancelRunOnUIThread(tgWsRefreshRunnable);
    }

    private void refreshTgWsStatus() {
        tgWsRefreshScheduled = false;
        if (!tgWsResumed || section != SECTION_NETWORK || getParentActivity() == null) {
            return;
        }
        String text = buildTgWsStatusText();
        if (!text.equals(lastTgWsStatusText)) {
            lastTgWsStatusText = text;
            if (listView != null && listView.adapter != null) {
                int pos = -1;
                for (int i = 0, count = listView.adapter.getItemCount(); i < count; i++) {
                    UItem item = listView.adapter.getItem(i);
                    if (item != null && item.id == ITEM_TG_WS_STATUS) {
                        item.text = text;
                        pos = i;
                        break;
                    }
                }
                if (pos >= 0) {
                    final int statusPos = pos;
                    if (listView.isComputingLayout()) {
                        listView.post(() -> {
                            if (listView == null || listView.adapter == null) return;
                            if (statusPos < listView.adapter.getItemCount()) {
                                UItem item = listView.adapter.getItem(statusPos);
                                if (item != null && item.id == ITEM_TG_WS_STATUS) {
                                    listView.adapter.notifyItemChanged(statusPos);
                                }
                            }
                        });
                    } else {
                        listView.adapter.notifyItemChanged(pos);
                    }
                }
            }
        }
        scheduleTgWsRefresh();
    }

    private void fillMain(ArrayList<UItem> items) {
        items.add(UItem.asHeader("Настройки"));
        items.add(UItem.asButton(BUTTON_SEARCH, R.drawable.msg_search, "Поиск по настройкам"));
        items.add(UItem.asButton(SECTION_GENERAL, R.drawable.msg_settings, "Основные"));
        items.add(UItem.asButton(SECTION_TABS, R.drawable.msg_folders, LocaleController.getString(R.string.NovagramSectionTabs)));
        items.add(UItem.asButton(SECTION_ACCOUNT, R.drawable.msg_contacts, "Аккаунт"));
        items.add(UItem.asButton(SECTION_CHAT, R.drawable.msg_message, "Чат"));
        items.add(UItem.asButton(SECTION_NETWORK, R.drawable.msg_language, "Сеть"));
        items.add(UItem.asButton(SECTION_SYNC, R.drawable.msg_link, "Синхронизация"));
        items.add(UItem.asButton(SECTION_TOS, R.drawable.msg_policy, "Вне правил Telegram"));
        items.add(UItem.asHeader("Резервное копирование и сброс"));
        items.add(UItem.asButton(BUTTON_EXPORT_SETTINGS, R.drawable.msg_shareout, "Экспортировать настройки"));
        items.add(UItem.asButton(BUTTON_IMPORT_SETTINGS, R.drawable.msg_download, "Импортировать настройки из буфера"));
        items.add(UItem.asButton(BUTTON_RESET_SETTINGS, R.drawable.msg_reset, "Сбросить настройки NovaGram"));
        items.add(UItem.asShadow("Экспорт сохраняет JSON-файл и копирует его в буфер обмена."));
        items.add(UItem.asHeader("Обновления"));
        NovagramUpdater.UpdateInfo cachedUpdate = NovagramUpdater.getCachedUpdate();
        if (cachedUpdate != null && cachedUpdate.updateAvailable) {
            items.add(UItem.asButton(BUTTON_UPDATE_INSTALL,
                    R.drawable.msg_download,
                    "Обновить до " + cachedUpdate.tagName).accent());
        }
        items.add(UItem.asCheck(BUTTON_UPDATE_BETA, "Тестовые обновления (beta)")
                .setChecked(NovagramUpdater.isBetaChannel()));
        String updateValue = updateStatusText != null
                ? updateStatusText
                : NovagramTrust.getVersionName(ApplicationLoader.applicationContext);
        items.add(UItem.asButton(BUTTON_UPDATE_CHECK,
                R.drawable.msg_retry,
                "Проверить обновления",
                updateValue));
        int vaultCount = NovagramChatVault.lockedCount(currentAccount);
        items.add(UItem.asButton(BUTTON_CHAT_VAULT,
                R.drawable.msg_pin,
                "Сейф чатов",
                vaultCount > 0 ? String.valueOf(vaultCount) : "Пусто"));
        items.add(UItem.asHeader("О проекте"));
        items.add(UItem.asButton(BUTTON_TRUST,
                R.drawable.msg_info,
                LocaleController.getString(R.string.NovagramTrustTitle),
                org.telegram.messenger.BuildVars.BUILD_VERSION_STRING));
    }

    private void fillGeneral(ArrayList<UItem> items) {
        fillAppearance(items);
        fillHeader(items);
        fillStickers(items);
    }

    private void fillAccount(ArrayList<UItem> items) {
        items.add(UItem.asHeader("Безопасность"));
        items.add(UItem.asButton(BUTTON_PASSCODE, R.drawable.msg_secret, "Код-пароль приложения"));
        items.add(UItem.asShadow(null));
        fillPrivacy(items);
    }

    private void fillChat(ArrayList<UItem> items) {
        fillMessages(items);
        items.add(UItem.asHeader("Взаимодействие"));
        final int interactionStart = items.size();
        items.add(UItem.asButton(BUTTON_DOUBLE_TAP, "Двойной тап по сообщению",
                doubleTapText(NovagramConfig.doubleTapAction)));
        items.add(UItem.asCheck(BUTTON_DISABLE_QUICK_REACTION, "Отключить быструю реакцию")
                .setChecked(NovagramConfig.disableQuickReaction));
        items.add(UItem.asCheck(BUTTON_QUICK_REPEAT, "Быстрый повтор сообщений")
                .setChecked(NovagramConfig.quickRepeat));
        items.add(UItem.asCheck(BUTTON_MULTI_FORWARD, "Мульти-пересылка")
                .setChecked(NovagramConfig.multiForward));
        items.add(UItem.asCheck(BUTTON_HIDE_KEYBOARD_ON_SCROLL, "Скрывать клавиатуру при прокрутке")
                .setChecked(NovagramConfig.hideKeyboardOnScroll));
        items.add(UItem.asCheck(BUTTON_DISABLE_VIBRATION, "Отключить вибрацию")
                .setChecked(NovagramConfig.disableVibration));
        items.add(UItem.asCheck(BUTTON_DISABLE_PROXIMITY_SENSOR, "Отключить датчик приближения")
                .setChecked(NovagramConfig.disableProximitySensor));
        items.add(UItem.asCheck(BUTTON_GIF_PLAYBACK_CONTROL, "Пауза GIF по нажатию")
                .setChecked(NovagramConfig.gifPlaybackControl));
        items.add(UItem.asCheck(BUTTON_OPEN_LINKS_WITHOUT_CONFIRM, "Открывать ссылки без подтверждения")
                .setChecked(NovagramConfig.openLinksWithoutConfirm));
        items.add(UItem.asCheck(BUTTON_REVEAL_SPOILERS_IMMEDIATELY, "Раскрывать спойлеры сразу")
                .setChecked(NovagramConfig.revealSpoilersImmediately));
        items.add(UItem.asCheck(BUTTON_DISABLE_SWIPE_TO_NEXT_CHANNEL, "Отключить свайп к следующему каналу")
                .setChecked(NovagramConfig.disableSwipeToNextChannel));
        items.add(UItem.asCheck(BUTTON_SEND_LINKS_WITHOUT_PREVIEW, "Отправлять ссылки без предпросмотра")
                .setChecked(NovagramConfig.sendLinksWithoutPreview));
        items.add(UItem.asCheck(BUTTON_DISABLE_MIC_CAMERA_SWITCH, "Не переключать микрофон на видеокружок")
                .setChecked(NovagramConfig.disableMicCameraSwitch));
        items.add(UItem.asCheck(BUTTON_ANONYMIZE_FILENAMES, "Обезличивать имена файлов")
                .setChecked(NovagramConfig.anonymizeFilenames));
        items.add(UItem.asCheck(BUTTON_DISABLE_REACTIONS_ANIMATION, "Отключить анимацию реакций")
                .setChecked(NovagramConfig.disableReactionsAnimation));
        items.add(UItem.asCheck(BUTTON_PHOTO_VIEWER_AUTO_ROTATE, "Автоповорот в просмотрщике медиа")
                .setChecked(NovagramConfig.photoViewerAutoRotate));
        items.add(UItem.asCheck(BUTTON_DISABLE_FLOATING_DATE_ON_SCROLL, "Скрыть плавающую дату при прокрутке")
                .setChecked(NovagramConfig.disableFloatingDateOnScroll));
        items.add(UItem.asCheck(BUTTON_DISABLE_SWIPE_BACK_IN_CHAT, "Отключить свайп назад в чате")
                .setChecked(NovagramConfig.disableSwipeBackInChat));
        items.add(UItem.asCheck(BUTTON_HIDE_CAMERA_IN_ATTACH, "Скрыть камеру в меню вложений")
                .setChecked(NovagramConfig.hideCameraInAttach));
        items.add(UItem.asCheck(BUTTON_DISABLE_GREETING_STICKER, "Скрыть стикер-приветствие")
                .setChecked(NovagramConfig.disableGreetingSticker));
        items.add(UItem.asCheck(BUTTON_HIDE_SEND_GIFT_BUTTON, "Скрыть кнопку подарка в чате")
                .setChecked(NovagramConfig.hideSendGiftButton));
        items.add(UItem.asCheck(BUTTON_DISABLE_NEXT_VOICE_AUTOPLAY, "Не переключать на следующее голосовое")
                .setChecked(NovagramConfig.disableNextVoiceAutoplay));
        items.add(UItem.asCheck(BUTTON_HIDE_SIMILAR_CHANNELS, "Скрыть похожие каналы")
                .setChecked(NovagramConfig.hideSimilarChannels));
        items.add(UItem.asCheck(BUTTON_GO_TO_FIRST_MESSAGE, "«К первому сообщению» в меню")
                .setChecked(NovagramConfig.goToFirstMessage));
        items.add(UItem.asCheck(BUTTON_STRIP_EXIF_ON_SEND, "Удалять EXIF и GPS из фото")
                .setChecked(NovagramConfig.stripExifOnSend));
        items.add(UItem.asButton(BUTTON_MESSAGE_FILTERS, "Фильтры сообщений",
                NovagramConfig.messageFilters.isEmpty() ? "Не настроены" : "Активны"));
        items.add(UItem.asCheck(BUTTON_COMMA_MENTION, "Запятая после упоминания")
                .setChecked(NovagramConfig.addCommaAfterMention));
        items.add(UItem.asCheck(BUTTON_HIDE_SEEN_TOOLTIP, "Не показывать подсказку о прочтении")
                .setChecked(NovagramConfig.hideMessageSeenTooltip));
        items.add(UItem.asCheck(BUTTON_DISABLE_UNDO, "Скрыть отмену действий")
                .setChecked(NovagramConfig.disableUndo));
        items.add(UItem.asCheck(BUTTON_DISABLE_AI_EDITOR, LocaleController.getString(R.string.NovagramHideAi))
                .setChecked(NovagramConfig.disableAiEditor));
        items.add(UItem.asCheck(BUTTON_SUMMARIZE_BUTTON, "Кнопка «Суммировать»")
                .setChecked(NovagramConfig.summarizeButtonEnabled));
        items.add(UItem.asCheck(BUTTON_HIDE_SEND_AS, "Скрыть кнопку «Отправить как»")
                .setChecked(NovagramConfig.hideSendAsButton));
        items.add(UItem.asCheck(BUTTON_HIDE_SHARE_BUTTON, "Скрыть кнопку «Поделиться» у сообщений")
                .setChecked(NovagramConfig.hideShareButton));
        items.add(UItem.asCheck(BUTTON_HIDE_SAVED_TAGS, "Скрыть теги в «Избранном»")
                .setChecked(NovagramConfig.hideSavedTags));
        items.add(UItem.asCheck(BUTTON_DISABLE_RECENT_FILES, "Отключить «Недавние файлы»")
                .setChecked(NovagramConfig.disableRecentFiles));
        items.add(UItem.asCheck(BUTTON_SKIP_OWN_VOICE_AUTOPLAY, "Пропускать свои голосовые")
                .setChecked(NovagramConfig.skipOwnVoiceOnAutoplay));
        items.add(UItem.asButton(BUTTON_VOICE_FILTER, "Фильтр голоса",
                org.telegram.novagram.NovagramVoiceFilter.getModeName(org.telegram.novagram.NovagramVoiceFilter.activeMode)));
        items.add(UItem.asButton(BUTTON_OPEN_DICTATION, "Встроенная расшифровка (TinyASR)", "Модели и режим «На устройстве»"));
        String sttModeName = (NovagramConfig.voiceTranscribeMode == 2)
                ? "Онлайн API (Groq / Whisper)" : "Встроенная (Telegram)";
        items.add(UItem.asButton(BUTTON_VOICE_TRANSCRIBE_MODE, "Расшифровка голосовых", sttModeName));
        items.add(UItem.asButton(BUTTON_STT_API_URL, "STT: URL API", NovagramConfig.sttApiUrl));
        items.add(UItem.asButton(BUTTON_STT_API_KEY, "STT: ключ API",
                android.text.TextUtils.isEmpty(NovagramConfig.sttApiKey) ? "Не задан" : "••••••••"));
        items.add(UItem.asButton(BUTTON_STT_MODEL, "STT: модель", NovagramConfig.sttModel));
        String[] trProvNames = {"Google", "DeepL", "ИИ (LLM)"};
        int trIdx = Math.max(0, Math.min(2, NovagramConfig.translateProvider));
        items.add(UItem.asButton(BUTTON_TRANSLATE_PROVIDER, "Провайдер перевода", trProvNames[trIdx]));
        items.add(UItem.asButton(BUTTON_TRANSLATE_LANG, "Язык перевода", NovagramConfig.translateTargetLang));
        items.add(UItem.asButton(BUTTON_TRANSLATE_URL, "Перевод: URL API", NovagramConfig.translateApiUrl));
        items.add(UItem.asButton(BUTTON_TRANSLATE_KEY, "Перевод: ключ API",
                android.text.TextUtils.isEmpty(NovagramConfig.translateApiKey) ? "Не задан" : "••••••••"));
        items.add(UItem.asButton(BUTTON_TRANSLATE_MODEL, "Перевод: модель", NovagramConfig.translateModel));
        items.add(UItem.asButton(BUTTON_TRANSLATE_PROMPT, "Промпт перевода", NovagramConfig.translatePrompt));
        items.add(UItem.asButton(BUTTON_CHAT_PRESET, "Пресет настроек чата"));
        items.add(UItem.asCheck(BUTTON_SHOW_VOICE_FILE_SIZE, "Показывать размер голосовых")
                .setChecked(NovagramConfig.showVoiceFileSize));
        items.add(UItem.asCheck(BUTTON_SHARE_WITHOUT_SOUND, "Делиться без звука")
                .setChecked(NovagramConfig.shareWithoutSound));
        items.add(UItem.asCheck(BUTTON_OPEN_LINKS_EXTERNAL, "Открывать ссылки в системном браузере")
                .setChecked(NovagramConfig.openLinksInExternalBrowser));
        items.add(UItem.asCheck(BUTTON_STRIP_BOT_LINK_PARAMS, "Убирать параметры из ссылок ботов")
                .setChecked(NovagramConfig.stripBotLinkParams));
        items.add(UItem.asCheck(BUTTON_SKIP_BOT_SHARE_POPUP, "Без окна «Поделиться» у ботов")
                .setChecked(NovagramConfig.skipBotSharePopup));
        items.add(UItem.asCheck(BUTTON_DISABLE_WEBAPP_FULLSCREEN, "Без полного экрана в мини-приложениях")
                .setChecked(NovagramConfig.disableWebAppFullscreen));
        items.add(UItem.asCheck(BUTTON_ALWAYS_VIDEOS_HD, "Всегда отправлять видео в HD")
                .setChecked(NovagramConfig.alwaysSendVideosInHD));
        items.add(UItem.asCheck(BUTTON_SMALL_GIF, "Маленькие GIF")
                .setChecked(NovagramConfig.showSmallGif));
        items.add(UItem.asCheck(BUTTON_HIDE_STICKER_TIME, "Скрыть время на стикерах")
                .setChecked(NovagramConfig.hideStickerTime));
        items.add(UItem.asCheck(BUTTON_CONFIRM_CALLS, LocaleController.getString(R.string.NovagramConfirmCalls))
                .setChecked(NovagramConfig.confirmCalls));
        items.add(UItem.asCheck(BUTTON_CONFIRM_MEDIA, LocaleController.getString(R.string.NovagramConfirmMedia))
                .setChecked(NovagramConfig.confirmSendMediaMessages));
        items.add(UItem.asCheck(BUTTON_DISABLE_WALLPAPERS, LocaleController.getString(R.string.NovagramDisableChannelWallpapers))
                .setChecked(NovagramConfig.disableChannelWallpapers));
        items.add(UItem.asCheck(BUTTON_DISABLE_AUTO_WEB_LOGIN, "Отключить автовход в веб-версию")
                .setChecked(NovagramConfig.disableAutoWebLogin));
        items.add(UItem.asCheck(BUTTON_DISABLE_NOTIFICATION_BUBBLES, "Отключить пузырьки уведомлений")
                .setChecked(NovagramConfig.disableNotificationBubbles));
        items.add(UItem.asCheck(BUTTON_PANGU_SEND, "Пробелы CJK при отправке")
                .setChecked(NovagramConfig.panguOnSend));
        items.add(UItem.asCheck(BUTTON_PANGU_RECEIVE, "Пробелы CJK во входящих")
                .setChecked(NovagramConfig.panguOnReceive));
        items.add(UItem.asCheck(BUTTON_ZALGO_FILTER, "Фильтр Zalgo-символов")
                .setChecked(NovagramConfig.zalgoFilter));
        items.add(UItem.asCheck(BUTTON_SEND_WITHOUT_FORMATTING, "Отправлять сообщения без форматирования")
                .setChecked(NovagramConfig.sendWithoutFormatting));
        items.add(UItem.asCheck(BUTTON_DISABLE_CLOUD_DRAFTS, "Отключить облачные черновики")
                .setChecked(NovagramConfig.disableCloudDrafts));
        items.add(UItem.asCheck(BUTTON_HIDE_BLOCKED_MESSAGES, "Скрывать посты заблокированных")
                .setChecked(NovagramConfig.hideBlockedMessages));
        items.add(UItem.asCheck(BUTTON_OPEN_AS_JSON, "Пункт «Открыть как JSON»")
                .setChecked(NovagramConfig.openAsJson));
        items.add(UItem.asCheck(BUTTON_SHOW_OWN_AVATAR_GROUPS, "Показывать свой аватар в группах")
                .setChecked(NovagramConfig.showOwnAvatarInGroups));
        items.add(UItem.asCheck(BUTTON_AUTO_ARCHIVE_NON_CONTACTS, "Автоархив не-контактов")
                .setChecked(NovagramConfig.autoArchiveNonContacts));
        items.add(UItem.asCheck(BUTTON_HIDE_ONLINE_COUNTER, "Скрыть счётчик онлайн в группах")
                .setChecked(NovagramConfig.hideOnlineCounter));
        items.add(UItem.asCheck(BUTTON_BLOCK_BOT_WEBAPPS, "Блокировать мини-приложения ботов")
                .setChecked(NovagramConfig.blockBotWebApps));
        items.add(UItem.asCheck(BUTTON_BLOCK_BOT_WIDGETS, "Блокировать HTML-виджеты ботов")
                .setChecked(NovagramConfig.blockBotHtmlWidgets));
        sortItemsByText(items, interactionStart, items.size());
        items.add(UItem.asShadow(null));
    }

    private void sortItemsByText(ArrayList<UItem> items, int from, int to) {
        if (from < 0 || to > items.size() || to - from < 2) return;
        try {
            items.subList(from, to).sort((a, b) -> {
                CharSequence ta = a.text != null ? a.text : "";
                CharSequence tb = b.text != null ? b.text : "";
                return String.valueOf(ta).compareToIgnoreCase(String.valueOf(tb));
            });
        } catch (Throwable ignored) {
        }
    }

    private void fillMessages(ArrayList<UItem> items) {
        items.add(UItem.asHeader("Сообщения"));
        if (getContext() != null) {
            if (messagesPreview == null) {
                messagesPreview = new org.telegram.ui.Cells.ThemePreviewMessagesCell(getContext(), getParentLayout(), 0, 0, getResourceProvider());
            }
            items.add(UItem.asCustom(messagesPreview));
        }
        items.add(UItem.asCheck(BUTTON_REMOVE_TAIL, "Убрать хвост пузыря")
                .setChecked(NovagramConfig.removeMessageTail));
        items.add(UItem.asCheck(BUTTON_SIMPLE_QUOTES, "Простые цитаты")
                .setChecked(NovagramConfig.simpleQuotes));
        items.add(UItem.asCheck(BUTTON_SHOW_SECONDS, LocaleController.getString(R.string.NovagramShowSeconds))
                .setChecked(NovagramConfig.showSecondsInMessages));
        items.add(UItem.asCheck(BUTTON_SHOW_FORWARD_DATE, "Показывать дату пересылки")
                .setChecked(NovagramConfig.showForwardDate));
        items.add(UItem.asCheck(BUTTON_SHOW_MESSAGE_ID, "Показывать ID сообщения")
                .setChecked(NovagramConfig.showMessageId));
        items.add(UItem.asCheck(BUTTON_SERVICE_TIME, "Время у сервисных сообщений")
                .setChecked(NovagramConfig.showServiceTime));
        items.add(UItem.asButton(BUTTON_EDITED_MARK, "Метка изменённого",
                markText(NovagramConfig.editedMark)));
        items.add(UItem.asButton(BUTTON_DELETED_MARK, "Метка удалённого",
                markText(NovagramConfig.deletedMark)));
        items.add(UItem.asCheck(BUTTON_HIDE_REACTIONS, "Скрыть реакции на сообщениях")
                .setChecked(NovagramConfig.hideReactions));
        items.add(UItem.asCheck(BUTTON_POLL_VOTES, LocaleController.getString(R.string.NovagramPollVotes))
                .setChecked(NovagramConfig.showPollVotesAlways));
        items.add(UItem.asCheck(BUTTON_FORWARDS_COUNT, LocaleController.getString(R.string.NovagramForwardsCount))
                .setChecked(NovagramConfig.showForwardsCount));
        items.add(UItem.asCheck(BUTTON_DISABLE_NUMBER_ROUNDING, "Не округлять числа")
                .setChecked(NovagramConfig.disableNumberRounding));
        items.add(UItem.asShadow(null));
    }

    private void fillStickers(ArrayList<UItem> items) {
        items.add(UItem.asHeader("Стикеры и GIF"));
        items.add(UItem.asButton(BUTTON_STICKER_SIZE, LocaleController.getString(R.string.NovagramStickerSize), scaleText(NovagramConfig.stickerScale)));
        items.add(UItem.asButton(BUTTON_GIF_SIZE, LocaleController.getString(R.string.NovagramGifSize), scaleText(NovagramConfig.gifScale)));
        items.add(UItem.asCheck(BUTTON_UNLIMITED_STICKERS, "Недавние стикеры без лимита 20")
                .setChecked(NovagramConfig.unlimitedRecentStickers));
        items.add(UItem.asCheck(BUTTON_UNLIMITED_FAV_STICKERS, "Избранные стикеры без лимита 200")
                .setChecked(NovagramConfig.unlimitedFavStickers));
        items.add(UItem.asCheck(BUTTON_UNLIMITED_SAVED_GIFS, "Сохранённые GIF без лимита 200")
                .setChecked(NovagramConfig.unlimitedSavedGifs));
        items.add(UItem.asButton(BUTTON_FAV_STICKERS_SEND_ALL, "Избранные стикеры в чат", "Выбрать чат"));
        items.add(UItem.asButton(BUTTON_SAVED_GIFS_SEND_ALL, "Сохранённые GIF в чат", "Выбрать чат"));
        items.add(UItem.asButton(BUTTON_STICKER_PACK_SEND, "Отправить стикерпак", "Выбрать чат"));
        items.add(UItem.asShadow("Свыше лимита Telegram избранные стикеры и GIF хранятся локально. Чтобы не потерять их при переходе на другой клиент, отправьте списком в Избранное или любой чат."));
        items.add(UItem.asCheck(BUTTON_DISABLE_PREMIUM_STICKERS_ANIMATION, "Отключить анимацию премиум-стикеров")
                .setChecked(NovagramConfig.disablePremiumStickersAnimation));
        items.add(UItem.asButton(BUTTON_STICKER_SHAPE, "Скругление стикеров",
                stickerShapeText(NovagramConfig.stickerShape)));
        if (NovagramConfig.stickerShape == 1) {
            items.add(UItem.asButton(BUTTON_STICKER_RADIUS, "Радиус стикеров",
                    radiusText(NovagramConfig.stickerRadius)));
        }
        items.add(UItem.asButton(BUTTON_MEDIA_ROUNDING, "Скругление GIF и картинок",
                mediaRoundingText(NovagramConfig.mediaRounding)));
        if (NovagramConfig.mediaRounding == 1) {
            items.add(UItem.asButton(BUTTON_MEDIA_RADIUS, "Радиус GIF и картинок",
                    radiusText(NovagramConfig.mediaRadius)));
        }
        items.add(UItem.asShadow(null));
    }

    private void fillAppearance(ArrayList<UItem> items) {
        items.add(UItem.asHeader("Профиль и углы аватара"));
        if (getContext() != null) {
            if (avatarPreview == null) {
                avatarPreview = new org.telegram.ui.Components.NovaGramAvatarPreview(getContext(), currentAccount);
            }
            avatarPreview.setPercent(NovagramConfig.avatarCorners);
            items.add(UItem.asCustom(avatarPreview));
        }
        items.add(UItem.asIntSlideView(BUTTON_AVATAR_CORNERS, 0, NovagramConfig.avatarCorners, 100, v -> v + "%", val -> {
            NovagramConfig.setAvatarCorners(val);
            if (avatarPreview != null) {
                avatarPreview.setPercent(val);
            }
        }));
        items.add(UItem.asCheck(BUTTON_DISABLE_PROFILE_AVATAR_BLUR, "Отключить размытие аватара")
                .setChecked(NovagramConfig.disableProfileAvatarBlur));
        items.add(UItem.asCheck(BUTTON_FLAT_DESIGN, "Плоский дизайн")
                .setChecked(NovagramConfig.flatDesign));
        items.add(UItem.asCheck(BUTTON_DISABLE_GOOEY_AVATAR, "Отключить анимацию перехода в профиль")
                .setChecked(NovagramConfig.disableGooeyAvatarAnimation));
        items.add(UItem.asCheck(BUTTON_DISABLE_VIDEO_AVATARS, LocaleController.getString(R.string.NovagramDisableVideoAvatars))
                .setChecked(NovagramConfig.disableVideoAvatars));
        items.add(UItem.asCheck(BUTTON_HIDE_PREMIUM_STAR, LocaleController.getString(R.string.NovagramHidePremiumStar))
                .setChecked(NovagramConfig.hidePremiumStar));
        items.add(UItem.asCheck(BUTTON_HIDE_PREMIUM, LocaleController.getString(R.string.NovagramHidePremium))
                .setChecked(NovagramConfig.hidePremium));
        items.add(UItem.asCheck(BUTTON_SHOW_ID_AND_DC_IN_PROFILE, "Показывать ID и DC в профиле")
                .setChecked(NovagramConfig.showIdAndDcInProfile));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader("Эффекты и анимации"));
        items.add(UItem.asCheck(BUTTON_DISABLE_LIQUID_GLASS, LocaleController.getString(R.string.NovagramDisableLiquidGlass))
                .setChecked(NovagramConfig.disableLiquidGlass));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramDisableLiquidGlassInfo)));
        items.add(UItem.asCheck(BUTTON_DISABLE_ANIMATIONS, LocaleController.getString(R.string.NovagramDisableAnimations))
                .setChecked(NovagramConfig.disableAnimations));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramDisableAnimationsInfo)));
        items.add(UItem.asHeader("Список чатов"));
        items.add(UItem.asButton(BUTTON_TAB_STYLE, "Стиль вкладок папок",
                tabStyleText(NovagramConfig.tabStyle)));
        items.add(UItem.asCheck(BUTTON_HIDE_DIALOGS_SEARCH_FIELD, "Скрыть строку поиска")
                .setChecked(NovagramConfig.hideDialogsSearchField));
        items.add(UItem.asCheck(BUTTON_HIDE_CONTACTS_IN_DIALOGS, "Скрыть контакты под чатами")
                .setChecked(NovagramConfig.hideContactsInDialogs));
        items.add(UItem.asCheck(BUTTON_DISABLE_FLOATING, "Скрыть плавающую кнопку")
                .setChecked(NovagramConfig.disableDialogsFloatingButton));
        items.add(UItem.asCheck(BUTTON_SQUARE_FAB, "Квадратная кнопка «Написать»")
                .setChecked(NovagramConfig.squareFab));
        items.add(UItem.asCheck(BUTTON_HIDE_DIVIDERS, "Скрыть разделители в списке чатов")
                .setChecked(NovagramConfig.hideDividers));
        items.add(UItem.asCheck(BUTTON_USE_SYSTEM_FONT_GLOBAL, "Системный шрифт во всём приложении")
                .setChecked(NovagramConfig.useSystemFont));
        items.add(UItem.asCheck(BUTTON_MEDIA_PREVIEW, "Предпросмотр медиа в списке чатов")
                .setChecked(NovagramConfig.mediaPreview));
        items.add(UItem.asCheck(BUTTON_DISABLE_DIALOG_THUMBNAILS, "Отключить миниатюры в списке чатов")
                .setChecked(NovagramConfig.disableDialogThumbnails));
        items.add(UItem.asCheck(BUTTON_RECENT_ONLINE_DOTS, "Цветные точки недавнего онлайна")
                .setChecked(NovagramConfig.recentOnlineDots));
        items.add(UItem.asCheck(BUTTON_HIDE_STORIES_IN_ARCHIVE, "Скрыть истории в архиве")
                .setChecked(NovagramConfig.hideStoriesInArchive));
        items.add(UItem.asCheck(BUTTON_ARCHIVE_ON_PULL, "Открывать архив потягиванием")
                .setChecked(NovagramConfig.archiveOnPull));
        items.add(UItem.asCheck(BUTTON_DISABLE_UNARCHIVE_SWIPE, "Запретить свайп из архива")
                .setChecked(NovagramConfig.disableUnarchiveSwipe));
        items.add(UItem.asCheck(BUTTON_LOCK_ARCHIVE, "Заблокировать архив биометрией")
                .setChecked(NovagramConfig.lockArchive));
        items.add(UItem.asCheck(BUTTON_DISABLE_GLOBAL_SEARCH, "Отключить глобальный поиск")
                .setChecked(NovagramConfig.disableGlobalSearch));
        items.add(UItem.asCheck(BUTTON_DELETED_GHOST_ICON, "Призрак у удалённых аккаунтов")
                .setChecked(NovagramConfig.deletedGhostIcon));
        items.add(UItem.asShadow(null));
    }

    private String bottomTabTitle(String key) {
        switch (key) {
            case "chats": return LocaleController.getString(R.string.NovagramTabChats);
            case "news": return LocaleController.getString(R.string.NovagramTabNews);
            case "contacts": return LocaleController.getString(R.string.NovagramTabContacts);
            case "settings": return LocaleController.getString(R.string.NovagramTabSettings);
            case "calls": return LocaleController.getString(R.string.NovagramTabCalls);
            case "profile": return LocaleController.getString(R.string.NovagramTabProfile);
            default: return key;
        }
    }

    private void fillTabs(ArrayList<UItem> items) {
        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramTabsBottomHeader)));
        items.add(UItem.asCheck(BUTTON_HIDE_BOTTOM_TAB_BAR, LocaleController.getString(R.string.NovagramHideBottomTabBar))
                .setChecked(NovagramConfig.hideBottomTabBar));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramTabsOrderHint)));
        java.util.ArrayList<String> keys = NovagramConfig.getOrderedBottomTabKeys();
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            String status;
            if ("chats".equals(key)) {
                status = LocaleController.getString(R.string.NovagramTabChatsAlways);
            } else {
                status = LocaleController.getString(NovagramConfig.isBottomTabHidden(key) ? R.string.NovagramTabHidden : R.string.NovagramTabShown);
            }
            items.add(UItem.asButton(BUTTON_BOTTOM_TAB_BASE + i, bottomTabTitle(key), status));
        }
        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramFolderTabsHeader)));
        items.add(UItem.asCheck(BUTTON_HIDE_ALL_CHATS_TAB, LocaleController.getString(R.string.NovagramHideAllChatsTab))
                .setChecked(NovagramConfig.hideAllChatsTab));
        ArrayList<MessagesController.DialogFilter> filters = getMessagesController().getDialogFilters();
        for (int i = 0; i < filters.size(); i++) {
            MessagesController.DialogFilter f = filters.get(i);
            if (f == null || f.isDefault()) continue;
            String name = f.name != null ? f.name : "";
            name = org.telegram.novagram.NovagramConfig.maskText(name);
            if (f.localOnly) {
                name = name + " · " + LocaleController.getString(R.string.NovagramLocalFolder);
            }
            String status = LocaleController.getString(NovagramConfig.isFolderTabHidden(f.id) ? R.string.NovagramTabHidden : R.string.NovagramTabShown);
            items.add(UItem.asButton(BUTTON_FOLDER_TAB_BASE + i, name, status));
        }
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramFolderTabsHint)));
        items.add(UItem.asCheck(BUTTON_UNLIMITED_LOCAL_FOLDERS, "Папки и закрепы без лимитов")
                .setChecked(NovagramConfig.unlimitedLocalFolders));
        items.add(UItem.asButton(BUTTON_CREATE_LOCAL_FOLDER, R.drawable.msg_add, LocaleController.getString(R.string.NovagramLocalFolderCreate)));
        items.add(UItem.asButton(BUTTON_MANAGE_FOLDERS, R.drawable.msg_list, LocaleController.getString(R.string.NovagramManageFolders)));
    }

    private void fillHeader(ArrayList<UItem> items) {
        items.add(UItem.asHeader("Заголовок и панель действий"));
        if (getContext() != null) {
            items.add(UItem.asCustom(buildHeaderPreview()));
        }
        items.add(UItem.asButton(BUTTON_CUSTOM_TITLE, "Заголовок списка чатов",
                android.text.TextUtils.isEmpty(NovagramConfig.customDialogsTitle) ? "По умолчанию" : NovagramConfig.customDialogsTitle));
        items.add(UItem.asCheck(BUTTON_CUSTOM_TITLE_USER_NAME, "Имя пользователя в заголовке")
                .setChecked(NovagramConfig.customTitleUserName));
        items.add(UItem.asCheck(BUTTON_USE_SYSTEM_FONT, "Системный шрифт в заголовке")
                .setChecked(NovagramConfig.useSystemFontInTitle));
        items.add(UItem.asCheck(BUTTON_CENTER_ACTION_BAR_TITLE, "Заголовок по центру")
                .setChecked(NovagramConfig.centerActionBarTitle));
        items.add(UItem.asCheck(BUTTON_HIDE_ACTION_BAR_STATUS, "Скрыть статус в заголовке")
                .setChecked(NovagramConfig.hideActionBarStatus));
        items.add(UItem.asCheck(BUTTON_DISABLE_HEADER_SHADOW, "Отключить тень заголовка")
                .setChecked(NovagramConfig.disableHeaderShadow));
        items.add(UItem.asButton(BUTTON_HEADER_DECORATION, "Оформление заголовка",
                headerDecorationText(NovagramConfig.headerDecoration)));
        items.add(UItem.asCheck(BUTTON_NEW_YEAR_HAT, "Новогодний колпак")
                .setChecked(NovagramConfig.newYearHat));
        items.add(UItem.asCheck(BUTTON_ALWAYS_SHOW_DOWNLOAD, "Всегда показывать значок загрузки")
                .setChecked(NovagramConfig.alwaysShowDownloadIcon));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader("Запуск приложения"));
        items.add(UItem.asCheck(BUTTON_DISABLE_LAUNCH_ANIMATION, "Отключить анимацию запуска")
                .setChecked(NovagramConfig.disableLaunchAnimation));
        if (!NovagramConfig.disableLaunchAnimation) {
            items.add(UItem.asIntSlideView(0, 4, NovagramConfig.launchAnimationDuration / 50, 30,
                    v -> (v * 50) + " мс",
                    val -> NovagramConfig.setLaunchAnimationDuration(val * 50)));
        }
    }

    private void fillPrivacy(ArrayList<UItem> items) {
        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramSectionPrivacy)));
        items.add(UItem.asCheck(BUTTON_SCREENSHOT_MODE, LocaleController.getString(R.string.NovagramScreenshotMode))
                .setChecked(NovagramConfig.isScreenshotMode));
        items.add(UItem.asCheck(BUTTON_DO_NOT_SHARE_PHONE, "Не передавать номер в контакты")
                .setChecked(NovagramConfig.doNotSharePhoneNumber));
        items.add(UItem.asCheck(BUTTON_HIDE_PHONE_NUMBER, "Скрывать номер телефона")
                .setChecked(NovagramConfig.hidePhoneNumber));
        items.add(UItem.asCheck(BUTTON_DISABLE_STORIES, LocaleController.getString(R.string.NovagramHideStories))
                .setChecked(NovagramConfig.disableStories));
        items.add(UItem.asCheck(BUTTON_HIDE_COUNTERS, "Скрывать счётчики папок")
                .setChecked(NovagramConfig.hideFolderCounters));
        items.add(UItem.asCheck(BUTTON_IGNORE_MUTED_IN_FOLDER_COUNTERS, "Не считать приглушённые чаты в папках")
                .setChecked(NovagramConfig.ignoreMutedChatsInFolderCounters));
        items.add(UItem.asCheck(BUTTON_TRACK_LAST_SEEN_LOCALLY, "Запоминать последний онлайн локально")
                .setChecked(NovagramConfig.trackLastSeenLocally));
        items.add(UItem.asShadow(null));
    }

    private void fillToS(ArrayList<UItem> items) {
        items.add(UItem.asShadow("Эти функции могут нарушать API Terms и политику Telegram. Возможны ограничения API, предупреждение в профиле или ограничение аккаунта."));
        fillGhost(items);

        items.add(UItem.asHeader("Сохранение сообщений"));
        items.add(UItem.asCheck(BUTTON_SAVE_DELETED, LocaleController.getString(R.string.NovagramSaveDeleted))
                .setChecked(NovagramConfig.saveDeletedMessages));
        items.add(UItem.asCheck(BUTTON_SAVE_EDITED, LocaleController.getString(R.string.NovagramSaveEdited))
                .setChecked(NovagramConfig.saveEditedMessages));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramSaveEditedInfo)));
        items.add(UItem.asButton(BUTTON_PER_CHAT, LocaleController.getString(R.string.NovagramPerChatTitle)));

        items.add(UItem.asHeader("Обход ограничений"));
        items.add(UItem.asCheck(BUTTON_ALLOW_COPY_PROTECTED, LocaleController.getString(R.string.NovagramAllowCopyProtected))
                .setChecked(NovagramConfig.allowCopyProtected));
        items.add(UItem.asCheck(BUTTON_ADBLOCK, LocaleController.getString(R.string.NovagramAdblock))
                .setChecked(NovagramConfig.adblockEnabled));
        items.add(UItem.asCheck(BUTTON_LOCAL_PREMIUM, "Локальный Telegram Premium")
                .setChecked(NovagramConfig.localPremium));
        items.add(UItem.asShadow(null));
    }

    private void fillSync(ArrayList<UItem> items) {
        items.add(UItem.asHeader("Синхронизация с ПК"));
        items.add(UItem.asButton(BUTTON_SYNC_ALL, "Синхронизировать (QR / Wi-Fi)"));
        items.add(UItem.asShadow("Отсканируйте QR-код из Настройки NovaGram → Синхронизация на ПК."));
        items.add(UItem.asHeader("Что синхронизировать"));
        items.add(UItem.asCheck(BUTTON_SYNC_TAGS, "Теги в «Избранном»")
                .setChecked(NovagramConfig.syncTags));
        items.add(UItem.asCheck(BUTTON_SYNC_KEEP, "Удалённые, правки и призрак")
                .setChecked(NovagramConfig.syncKeep));
        items.add(UItem.asCheck(BUTTON_SYNC_SETTINGS, "Настройки NovaGram")
                .setChecked(NovagramConfig.syncSettings));
        items.add(UItem.asCheck(BUTTON_SYNC_APPEARANCE, "Тема, радиусы и статус")
                .setChecked(NovagramConfig.syncAppearance));
        String intervalLabel;
        if (NovagramConfig.syncIntervalMinutes <= 0) {
            intervalLabel = "Только вручную";
        } else if (NovagramConfig.syncIntervalMinutes < 60) {
            intervalLabel = NovagramConfig.syncIntervalMinutes + " мин";
        } else {
            intervalLabel = (NovagramConfig.syncIntervalMinutes / 60) + " ч";
        }
        items.add(UItem.asButton(BUTTON_SYNC_INTERVAL, "Частота автосинхронизации", intervalLabel));
        items.add(UItem.asShadow(null));
    }

    private void fillNetwork(ArrayList<UItem> items) {
        items.add(UItem.asHeader("tg-ws-proxy"));
        items.add(UItem.asCheck(BUTTON_TG_WS_PROXY, "Локальный WebSocket-прокси")
                .setChecked(NovagramConfig.tgWsProxyEnabled));
        items.add(UItem.asButton(BUTTON_TG_WS_ADD_PROXY, "Добавить MTProto-прокси",
                "127.0.0.1:" + NovagramConfig.tgWsProxyPort));
        items.add(UItem.asButton(BUTTON_TG_WS_PORT, "Порт tg-ws-proxy", String.valueOf(NovagramConfig.tgWsProxyPort)));
        items.add(UItem.asButton(BUTTON_TG_WS_DC_MAP, "DC IP-маппинг / домен",
                android.text.TextUtils.isEmpty(NovagramConfig.tgWsDcMap) ? "По умолчанию" : NovagramConfig.tgWsDcMap));
        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramTgWsStatusTitle)));
        String tgWsStatus = buildTgWsStatusText();
        lastTgWsStatusText = tgWsStatus;
        items.add(UItem.asShadow(ITEM_TG_WS_STATUS, tgWsStatus));
        items.add(UItem.asCheck(BUTTON_TG_WS_STOP_BG, "Выключать прокси в фоне")
                .setChecked(NovagramConfig.tgWsStopInBg));
        items.add(UItem.asButton(BUTTON_TG_WS_LOG, "Лог tg-ws-proxy"));
        items.add(UItem.asHeader("Cloudflare Proxy"));
        items.add(UItem.asCheck(BUTTON_CF_PROXY_ENABLED, "Включить CF-прокси")
                .setChecked(NovagramConfig.cfProxyEnabled));
        items.add(UItem.asCheck(BUTTON_CF_PROXY_CUSTOM_DOMAIN, "Свой домен CF-прокси")
                .setChecked(NovagramConfig.cfProxyCustomDomain));
        items.add(UItem.asButton(BUTTON_CF_PROXY_DOMAIN, "Домен CF-прокси",
                android.text.TextUtils.isEmpty(NovagramConfig.cfProxyDomain) ? "Не задан" : NovagramConfig.cfProxyDomain));
        items.add(UItem.asButton(BUTTON_CF_PROXY_TEST, "Тест CF-прокси"));
        items.add(UItem.asHeader("Cloudflare Worker"));
        items.add(UItem.asCheck(BUTTON_CF_WORKER_ENABLED, "Включить Cloudflare Worker")
                .setChecked(NovagramConfig.cfWorkerEnabled));
        items.add(UItem.asButton(BUTTON_CF_WORKER_DOMAINS, "Домены Worker",
                android.text.TextUtils.isEmpty(NovagramConfig.cfWorkerDomains) ? "Не заданы" : NovagramConfig.cfWorkerDomains));
        items.add(UItem.asButton(BUTTON_CF_WORKER_TEST, "Тест Cloudflare Worker"));
        items.add(UItem.asShadow("Направляют WebSocket-трафик через Cloudflare CDN. Worker использует домены *.workers.dev."));
        items.add(UItem.asButton(BUTTON_EMERGENCY_PROXY, "Экстренный прокси",
                android.text.TextUtils.isEmpty(NovagramConfig.emergencyProxy) ? "Не задан" : NovagramConfig.emergencyProxy));
        items.add(UItem.asShadow("WSS для MTProto (секрет dd00…00) и SOCKS5."));
        items.add(UItem.asHeader("Сеть и прокси"));
        items.add(UItem.asCheck(BUTTON_DISABLE_PROXY_WHEN_VPN, "Отключать прокси при включённом VPN")
                .setChecked(NovagramConfig.disableProxyWhenVpn));
        items.add(UItem.asButton(BUTTON_CUSTOM_DOH, "Пользовательский DoH",
                android.text.TextUtils.isEmpty(NovagramConfig.customDoh) ? "Google DNS" : NovagramConfig.customDoh));
        items.add(UItem.asCheck(BUTTON_USE_SYSTEM_DNS, "Системный DNS")
                .setChecked(NovagramConfig.useSystemDns));
        items.add(UItem.asButton(BUTTON_IP_STRATEGY, "Стратегия IP",
                ipStrategyText(NovagramConfig.ipStrategy)));
        items.add(UItem.asButton(BUTTON_DEFAULT_VIDEO_QUALITY, "Качество видео по умолчанию",
                videoQualityText(NovagramConfig.defaultVideoQuality)));
        items.add(UItem.asShadow(null));
        fillOffline(items);
    }

    private void fillOffline(ArrayList<UItem> items) {
        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramSectionOffline)));
        final org.telegram.novagram.NovagramOfflineCache offlineCache =
                org.telegram.novagram.NovagramOfflineCache.getInstance();
        final String chatCountText = LocaleController.formatString(R.string.NovagramOfflinePerChat,
                offlineCache.getLimitMessagesPerChat());
        items.add(UItem.asButton(BUTTON_OFFLINE_MODE, LocaleController.getString(R.string.NovagramOfflineChatsCache), chatCountText));
        items.add(UItem.asShadow(null));
    }

    private void fillGhost(ArrayList<UItem> items) {
        items.add(UItem.asHeader("Режим призрака"));
        items.add(UItem.asCheck(BUTTON_GHOST_READ, "Не читать сообщения").setChecked(NovagramConfig.ghostReadMessages));
        items.add(UItem.asCheck(BUTTON_GHOST_TYPING, "Скрывать набор текста").setChecked(NovagramConfig.ghostTyping));
        items.add(UItem.asCheck(BUTTON_GHOST_ONLINE, "Скрывать статус «в сети»").setChecked(NovagramConfig.ghostOnline));
        items.add(UItem.asCheck(BUTTON_GHOST_STORIES, "Не просматривать истории").setChecked(NovagramConfig.ghostReadStories));
        items.add(UItem.asCheck(BUTTON_GHOST_READ_ON_REPLY, "Читать при ответе").setChecked(NovagramConfig.ghostReadOnReply));
        items.add(UItem.asCheck(BUTTON_GHOST_USERS, "В личных чатах").setChecked(NovagramConfig.ghostUsers));
        items.add(UItem.asCheck(BUTTON_GHOST_GROUPS, "В группах").setChecked(NovagramConfig.ghostGroups));
        items.add(UItem.asCheck(BUTTON_GHOST_CHANNELS, "В каналах").setChecked(NovagramConfig.ghostChannels));
        int accGhostMode = org.telegram.novagram.NovagramKeepConfig.getAccountGhostMode(currentAccount);
        String accGhostLabel = accGhostMode == 1 ? "Всегда" : (accGhostMode == 2 ? "Выкл" : "По умолчанию");
        items.add(UItem.asButton(BUTTON_GHOST_ACCOUNT, "Призрак для аккаунта", accGhostLabel));
        items.add(UItem.asShadow(null));
    }

    private CharSequence markText(String mark) {
        return mark == null || mark.isEmpty() ? "Иконка" : mark;
    }

    private CharSequence doubleTapText(int action) {
        switch (action) {
            case 1: return "Ответить";
            case 2: return "Выключено";
            default: return "Реакция";
        }
    }

    private CharSequence stickerShapeText(int shape) {
        switch (shape) {
            case 1: return "Свой радиус";
            case 2: return "Как пузырь";
            default: return "Не менять";
        }
    }

    private CharSequence mediaRoundingText(int value) {
        return value == 1 ? "Свой радиус" : "Не менять";
    }

    private CharSequence radiusText(int radius) {
        return radius + " dp";
    }

    /** "Default (100%)" style subtext shared by the sticker and GIF size rows. */
    private CharSequence scaleText(float scale) {
        int percent = Math.round(scale * 100);
        return LocaleController.formatString(R.string.NovagramScalePercent, percent);
    }

    private CharSequence ipStrategyText(int value) {
        switch (value) {
            case 1: return "Только IPv4";
            case 2: return "Только IPv6";
            case 3: return "Авто";
            default: return "По умолчанию";
        }
    }

    private CharSequence headerDecorationText(int value) {
        switch (value) {
            case 1: return "Снежинки";
            case 2: return "Выключено";
            default: return "По календарю";
        }
    }

    private CharSequence videoQualityText(int value) {
        switch (value) {
            case 1: return "Оригинал";
            case 2: return "1440p";
            case 3: return "1080p";
            case 4: return "720p";
            case 5: return "144p";
            default: return "Авто";
        }
    }

    private CharSequence avatarCornersText(int percent) {
        if (percent >= 100) {
            return "Круг";
        }
        if (percent <= 0) {
            return "Квадрат";
        }
        return "Скруглённый квадрат · " + percent + "%";
    }

    private void showAvatarCornersDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final android.widget.LinearLayout box = new android.widget.LinearLayout(getParentActivity());
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        final int pad = org.telegram.messenger.AndroidUtilities.dp(24);
        box.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);

        final org.telegram.ui.Components.NovaGramAvatarPreview preview =
                new org.telegram.ui.Components.NovaGramAvatarPreview(getParentActivity());
        preview.setPercent(NovagramConfig.avatarCorners);
        final android.widget.LinearLayout.LayoutParams previewParams = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                org.telegram.messenger.AndroidUtilities.dp(88));
        previewParams.bottomMargin = org.telegram.messenger.AndroidUtilities.dp(8);
        box.addView(preview, previewParams);

        final android.widget.TextView label = new android.widget.TextView(getParentActivity());
        label.setTextSize(16);
        label.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        label.setText(avatarCornersText(NovagramConfig.avatarCorners));
        box.addView(label);

        final android.widget.SeekBar bar = new android.widget.SeekBar(getParentActivity());
        bar.setMax(100);
        bar.setProgress(NovagramConfig.avatarCorners);
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                label.setText(avatarCornersText(progress));
                preview.setPercent(progress);
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
                NovagramConfig.setAvatarCorners(seekBar.getProgress());
                updateList();
            }
        });
        box.addView(bar);

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Углы аватара");
        builder.setView(box);
        builder.setPositiveButton(LocaleController.getString(R.string.OK), (dialog, which) -> {
            NovagramConfig.setAvatarCorners(bar.getProgress());
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (getParentActivity() == null || getParentActivity().isFinishing()) {
            return;
        }

        if (item.id == BUTTON_SEARCH) {
            presentFragment(new NovaGramSearchActivity());
            return;
        }
        if (item.id == BUTTON_PASSCODE) {
            presentFragment(new NovaGramPasscodeActivity());
            return;
        }

        // Folder rows on the root screen.
        switch (item.id) {
            case SECTION_GENERAL:
            case SECTION_ACCOUNT:
            case SECTION_CHAT:
            case SECTION_NETWORK:
            case SECTION_SYNC:
            case SECTION_TABS:
            case SECTION_TOS:
                presentFragment(newInstance(item.id));
                return;
        }

        if (item.id >= BUTTON_BOTTOM_TAB_BASE && item.id < BUTTON_BOTTOM_TAB_BASE + 6) {
            java.util.ArrayList<String> keys = NovagramConfig.getOrderedBottomTabKeys();
            int idx = item.id - BUTTON_BOTTOM_TAB_BASE;
            if (idx >= 0 && idx < keys.size()) {
                showBottomTabOptionsDialog(keys.get(idx));
            }
            return;
        }
        if (item.id >= BUTTON_FOLDER_TAB_BASE) {
            int index = item.id - BUTTON_FOLDER_TAB_BASE;
            ArrayList<MessagesController.DialogFilter> filters = getMessagesController().getDialogFilters();
            if (index >= 0 && index < filters.size()) {
                MessagesController.DialogFilter f = filters.get(index);
                if (f != null && !f.isDefault()) {
                    NovagramConfig.setFolderTabHidden(f.id, !NovagramConfig.isFolderTabHidden(f.id));
                    updateList();
                }
            }
            return;
        }

        switch (item.id) {
            case BUTTON_POLL_VOTES:
                NovagramConfig.setShowPollVotesAlways(!NovagramConfig.showPollVotesAlways);
                updateList();
                break;

            case BUTTON_FORWARDS_COUNT:
                NovagramConfig.setShowForwardsCount(!NovagramConfig.showForwardsCount);
                updateList();
                break;

            case BUTTON_HIDE_PREMIUM_STAR:
                NovagramConfig.setHidePremiumStar(!NovagramConfig.hidePremiumStar);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_HIDE_PREMIUM:
                NovagramConfig.setHidePremium(!NovagramConfig.hidePremium);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_DISABLE_VIDEO_AVATARS:
                NovagramConfig.setDisableVideoAvatars(!NovagramConfig.disableVideoAvatars);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_DISABLE_WALLPAPERS:
                NovagramConfig.setDisableChannelWallpapers(!NovagramConfig.disableChannelWallpapers);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_AVATAR_CORNERS:
                showAvatarCornersDialog();
                break;

            case BUTTON_DISABLE_PROFILE_AVATAR_BLUR:
                NovagramConfig.setDisableProfileAvatarBlur(!NovagramConfig.disableProfileAvatarBlur);
                updateList();
                break;


            case BUTTON_DISABLE_GOOEY_AVATAR:
                NovagramConfig.setDisableGooeyAvatarAnimation(!NovagramConfig.disableGooeyAvatarAnimation);
                updateList();
                break;

            case BUTTON_DO_NOT_SHARE_PHONE:
                NovagramConfig.setDoNotSharePhoneNumber(!NovagramConfig.doNotSharePhoneNumber);
                updateList();
                break;

            case BUTTON_DISABLE_PROXY_WHEN_VPN:
                NovagramConfig.setDisableProxyWhenVpn(!NovagramConfig.disableProxyWhenVpn);
                updateList();
                org.telegram.novagram.NovagramVpn.applyNow();
                break;


            case BUTTON_ALLOW_COPY_PROTECTED:
                NovagramConfig.setAllowCopyProtected(!NovagramConfig.allowCopyProtected);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_CONFIRM_CALLS:
                NovagramConfig.setConfirmCalls(!NovagramConfig.confirmCalls);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_CONFIRM_MEDIA:
                NovagramConfig.setConfirmSendMediaMessages(!NovagramConfig.confirmSendMediaMessages);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_SHOW_SECONDS:
                NovagramConfig.setShowSecondsInMessages(!NovagramConfig.showSecondsInMessages);
                updateList();
                break;

            case BUTTON_SHOW_MESSAGE_ID:
                NovagramConfig.setShowMessageId(!NovagramConfig.showMessageId);
                updateList();
                break;

            case BUTTON_SERVICE_TIME:
                NovagramConfig.setShowServiceTime(!NovagramConfig.showServiceTime);
                updateList();
                break;

            case BUTTON_UNLIMITED_STICKERS:
                NovagramConfig.setUnlimitedRecentStickers(!NovagramConfig.unlimitedRecentStickers);
                updateList();
                break;

            case BUTTON_UNLIMITED_FAV_STICKERS:
                NovagramConfig.setUnlimitedFavStickers(!NovagramConfig.unlimitedFavStickers);
                NotificationCenter.getInstance(currentAccount).postNotificationName(
                        NotificationCenter.recentDocumentsDidLoad, false, org.telegram.messenger.MediaDataController.TYPE_FAVE);
                updateList();
                break;

            case BUTTON_UNLIMITED_SAVED_GIFS:
                NovagramConfig.setUnlimitedSavedGifs(!NovagramConfig.unlimitedSavedGifs);
                NotificationCenter.getInstance(currentAccount).postNotificationName(
                        NotificationCenter.recentDocumentsDidLoad, true, org.telegram.messenger.MediaDataController.TYPE_IMAGE);
                updateList();
                break;

            case BUTTON_FAV_STICKERS_SEND_ALL:
                sendRecentDocumentsToChat(false);
                break;

            case BUTTON_SAVED_GIFS_SEND_ALL:
                sendRecentDocumentsToChat(true);
                break;

            case BUTTON_STICKER_PACK_SEND:
                showSendStickerPackDialog();
                break;

            case BUTTON_HIDE_COUNTERS:
                NovagramConfig.setHideFolderCounters(!NovagramConfig.hideFolderCounters);
                updateList();
                break;

            case BUTTON_REMOVE_TAIL:
                NovagramConfig.setRemoveMessageTail(!NovagramConfig.removeMessageTail);
                updateList();
                break;

            case BUTTON_SIMPLE_QUOTES:
                NovagramConfig.setSimpleQuotes(!NovagramConfig.simpleQuotes);
                updateList();
                break;

            case BUTTON_SQUARE_FAB:
                NovagramConfig.setSquareFab(!NovagramConfig.squareFab);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_HIDE_DIVIDERS:
                NovagramConfig.setHideDividers(!NovagramConfig.hideDividers);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_HIDE_ALL_CHATS_TAB:
                NovagramConfig.setHideAllChatsTab(!NovagramConfig.hideAllChatsTab);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_HIDE_CONTACTS_IN_DIALOGS:
                NovagramConfig.setHideContactsInDialogs(!NovagramConfig.hideContactsInDialogs);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_HIDE_DIALOGS_SEARCH_FIELD:
                NovagramConfig.setHideDialogsSearchField(!NovagramConfig.hideDialogsSearchField);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_HIDE_STORIES_IN_ARCHIVE:
                NovagramConfig.setHideStoriesInArchive(!NovagramConfig.hideStoriesInArchive);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_DISABLE_UNARCHIVE_SWIPE:
                NovagramConfig.setDisableUnarchiveSwipe(!NovagramConfig.disableUnarchiveSwipe);
                updateList();
                break;

            case BUTTON_LOCK_ARCHIVE:
                if (!NovagramConfig.lockArchive
                        && !NovagramChatVault.canAuthenticate(getParentActivity())) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.info,
                            "Задайте PIN-код или блокировку экрана (требуется Android 11+)").show();
                    break;
                }
                NovagramConfig.lockArchive = !NovagramConfig.lockArchive;
                NovagramConfig.saveConfig();
                updateList();
                break;

            case BUTTON_FLAT_DESIGN:
                NovagramConfig.flatDesign = !NovagramConfig.flatDesign;
                NovagramConfig.saveConfig();
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false);
                if (getParentLayout() != null) {
                    getParentLayout().rebuildFragments(org.telegram.ui.ActionBar.INavigationLayout.REBUILD_FLAG_REBUILD_LAST);
                }
                BulletinFactory.of(this)
                        .createSimpleBulletin(R.raw.contact_check,
                                NovagramConfig.flatDesign ? "Плоский дизайн включён" : "Стандартный дизайн включён")
                        .show();
                break;

            case BUTTON_SYNC_TAGS:
                NovagramConfig.syncTags = !NovagramConfig.syncTags;
                NovagramConfig.saveConfig();
                updateList();
                break;

            case BUTTON_SYNC_KEEP:
                NovagramConfig.syncKeep = !NovagramConfig.syncKeep;
                NovagramConfig.saveConfig();
                updateList();
                break;

            case BUTTON_SYNC_SETTINGS:
                NovagramConfig.syncSettings = !NovagramConfig.syncSettings;
                NovagramConfig.saveConfig();
                updateList();
                break;

            case BUTTON_SYNC_APPEARANCE:
                NovagramConfig.syncAppearance = !NovagramConfig.syncAppearance;
                NovagramConfig.saveConfig();
                updateList();
                break;

            case BUTTON_SYNC_INTERVAL: {
                int[] values = {0, 15, 60, 360};
                int curIdx = 2;
                for (int i = 0; i < values.length; i++) {
                    if (values[i] == NovagramConfig.syncIntervalMinutes) {
                        curIdx = i;
                        break;
                    }
                }
                NovagramConfig.syncIntervalMinutes = values[(curIdx + 1) % values.length];
                NovagramConfig.saveConfig();
                org.telegram.novagram.NovagramTags.rescheduleSync(true);
                updateList();
                break;
            }

            case BUTTON_ARCHIVE_ON_PULL:
                NovagramConfig.setArchiveOnPull(!NovagramConfig.archiveOnPull);
                updateList();
                break;

            case BUTTON_DISABLE_RECENT_FILES:
                NovagramConfig.setDisableRecentFiles(!NovagramConfig.disableRecentFiles);
                updateList();
                break;

            case BUTTON_HIDE_SAVED_TAGS:
                NovagramConfig.setHideSavedTags(!NovagramConfig.hideSavedTags);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                break;

            case BUTTON_SKIP_OWN_VOICE_AUTOPLAY:
                NovagramConfig.setSkipOwnVoiceOnAutoplay(!NovagramConfig.skipOwnVoiceOnAutoplay);
                updateList();
                break;

            case BUTTON_DISABLE_WEBAPP_FULLSCREEN:
                NovagramConfig.setDisableWebAppFullscreen(!NovagramConfig.disableWebAppFullscreen);
                updateList();
                break;

            case BUTTON_SHARE_WITHOUT_SOUND:
                NovagramConfig.setShareWithoutSound(!NovagramConfig.shareWithoutSound);
                updateList();
                break;

            case BUTTON_SHOW_VOICE_FILE_SIZE:
                NovagramConfig.setShowVoiceFileSize(!NovagramConfig.showVoiceFileSize);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                break;

            case BUTTON_OPEN_DICTATION:
                presentFragment(new org.telegram.ui.Dictation.SpeechSettingsActivity());
                break;

            case BUTTON_VOICE_TRANSCRIBE_MODE:
                NovagramConfig.voiceTranscribeMode = (NovagramConfig.voiceTranscribeMode == 2) ? 0 : 2;
                NovagramConfig.saveConfig();
                updateList();
                break;

            case BUTTON_STT_API_URL:
                showTextEditDialog("STT: URL API", NovagramConfig.sttApiUrl, value -> {
                    NovagramConfig.sttApiUrl = value.trim();
                    NovagramConfig.saveConfig();
                    updateList();
                });
                break;

            case BUTTON_STT_API_KEY:
                showTextEditDialog("STT: ключ API", NovagramConfig.sttApiKey, value -> {
                    NovagramConfig.sttApiKey = value.trim();
                    NovagramConfig.saveConfig();
                    updateList();
                });
                break;

            case BUTTON_STT_MODEL:
                showTextEditDialog("STT: модель", NovagramConfig.sttModel, value -> {
                    NovagramConfig.sttModel = value.trim();
                    NovagramConfig.saveConfig();
                    updateList();
                });
                break;

            case BUTTON_TRANSLATE_PROVIDER:
                NovagramConfig.translateProvider = (NovagramConfig.translateProvider + 1) % 3;
                NovagramConfig.saveConfig();
                updateList();
                break;

            case BUTTON_TRANSLATE_LANG:
                showTextEditDialog("Язык перевода (ru, en, uk, de)", NovagramConfig.translateTargetLang, value -> {
                    NovagramConfig.translateTargetLang = value.trim();
                    NovagramConfig.saveConfig();
                    updateList();
                });
                break;

            case BUTTON_TRANSLATE_URL:
                showTextEditDialog("Перевод: URL API", NovagramConfig.translateApiUrl, value -> {
                    NovagramConfig.translateApiUrl = value.trim();
                    NovagramConfig.saveConfig();
                    updateList();
                });
                break;

            case BUTTON_TRANSLATE_KEY:
                showTextEditDialog("Перевод: ключ API", NovagramConfig.translateApiKey, value -> {
                    NovagramConfig.translateApiKey = value.trim();
                    NovagramConfig.saveConfig();
                    updateList();
                });
                break;

            case BUTTON_TRANSLATE_MODEL:
                showTextEditDialog("Перевод: модель (LLM)", NovagramConfig.translateModel, value -> {
                    NovagramConfig.translateModel = value.trim();
                    NovagramConfig.saveConfig();
                    updateList();
                });
                break;

            case BUTTON_TRANSLATE_PROMPT:
                showTextEditDialog("ИИ-промпт перевода ({lang})", NovagramConfig.translatePrompt, value -> {
                    NovagramConfig.translatePrompt = value.trim();
                    NovagramConfig.saveConfig();
                    updateList();
                });
                break;

            case BUTTON_CHAT_PRESET: {
                String[] presets = {"Компактный", "Приватный", "Стандартный"};
                new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                        .setTitle("Пресет настроек чата")
                        .setItems(presets, (d, which) -> {
                            final Runnable applyPreset = () -> {
                                if (which == 0) {
                                    NovagramConfig.tabStyle = 1;
                                    NovagramConfig.setAvatarCorners(30);
                                    NovagramConfig.setSimpleQuotes(true);
                                    NovagramConfig.setRemoveMessageTail(true);
                                    NovagramConfig.setHideShareButton(true);
                                    org.telegram.messenger.SharedConfig.bubbleRadius = 10;
                                } else if (which == 1) {
                                    NovagramConfig.setSaveDeletedMessages(true);
                                    NovagramConfig.setSaveEditedMessages(true);
                                    NovagramConfig.ghostReadMessages = true;
                                    NovagramConfig.ghostOnline = true;
                                    NovagramConfig.ghostTyping = true;
                                    NovagramConfig.setStripExifOnSend(true);
                                    NovagramConfig.setAnonymizeFilenames(true);
                                    NovagramConfig.setHidePhoneNumber(true);
                                } else {
                                    NovagramConfig.tabStyle = 0;
                                    NovagramConfig.setAvatarCorners(100);
                                    NovagramConfig.setSimpleQuotes(false);
                                    NovagramConfig.setRemoveMessageTail(false);
                                    NovagramConfig.setHideShareButton(false);
                                    NovagramConfig.setSaveDeletedMessages(false);
                                    NovagramConfig.setSaveEditedMessages(false);
                                    NovagramConfig.ghostReadMessages = false;
                                    NovagramConfig.ghostOnline = false;
                                    NovagramConfig.ghostTyping = false;
                                    NovagramConfig.setStripExifOnSend(false);
                                    NovagramConfig.setAnonymizeFilenames(false);
                                    NovagramConfig.setHidePhoneNumber(false);
                                    org.telegram.messenger.SharedConfig.bubbleRadius = 17;
                                }
                                org.telegram.messenger.MessagesController.getGlobalMainSettings().edit()
                                        .putInt("bubbleRadius", org.telegram.messenger.SharedConfig.bubbleRadius).apply();
                                NovagramConfig.saveConfig();
                                updateList();
                                org.telegram.ui.Components.BulletinFactory.of(this)
                                        .createSimpleBulletin(R.raw.done, "Применён пресет: " + presets[which]).show();
                            };
                            if (which == 1 && !NovagramConfig.tosWarningAcknowledged) {
                                new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                                        .setTitle("Вне правил Telegram")
                                        .setMessage("Пресет «Приватный» включает режим призрака, сохранение удалённых/изменённых сообщений, скрытие номера и обезличивание файлов. Эти функции могут нарушать правила и API Terms Telegram.\n\nПродолжить?")
                                        .setPositiveButton("Я понимаю риск", (dd, ww) -> {
                                            NovagramConfig.setTosWarningAcknowledged(true);
                                            applyPreset.run();
                                        })
                                        .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                                        .show();
                            } else {
                                applyPreset.run();
                            }
                        })
                        .setNegativeButton("Отмена", null)
                        .show();
                break;
            }

            case BUTTON_OPEN_LINKS_EXTERNAL:
                NovagramConfig.setOpenLinksInExternalBrowser(!NovagramConfig.openLinksInExternalBrowser);
                updateList();
                break;

            case BUTTON_STRIP_BOT_LINK_PARAMS:
                NovagramConfig.setStripBotLinkParams(!NovagramConfig.stripBotLinkParams);
                updateList();
                break;

            case BUTTON_RECENT_ONLINE_DOTS:
                NovagramConfig.setRecentOnlineDots(!NovagramConfig.recentOnlineDots);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_SKIP_BOT_SHARE_POPUP:
                NovagramConfig.setSkipBotSharePopup(!NovagramConfig.skipBotSharePopup);
                updateList();
                break;

            case BUTTON_QUICK_REPEAT:
                NovagramConfig.setQuickRepeat(!NovagramConfig.quickRepeat);
                updateList();
                break;

            case BUTTON_DISABLE_QUICK_REACTION:
                NovagramConfig.setDisableQuickReaction(!NovagramConfig.disableQuickReaction);
                updateList();
                break;

            case BUTTON_MULTI_FORWARD:
                NovagramConfig.setMultiForward(!NovagramConfig.multiForward);
                updateList();
                break;

            case BUTTON_DISABLE_DIALOG_THUMBNAILS:
                NovagramConfig.setDisableDialogThumbnails(!NovagramConfig.disableDialogThumbnails);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_HIDE_KEYBOARD_ON_SCROLL:
                NovagramConfig.setHideKeyboardOnScroll(!NovagramConfig.hideKeyboardOnScroll);
                updateList();
                break;

            case BUTTON_DISABLE_VIBRATION:
                NovagramConfig.setDisableVibration(!NovagramConfig.disableVibration);
                updateList();
                break;

            case BUTTON_DISABLE_PROXIMITY_SENSOR:
                NovagramConfig.setDisableProximitySensor(!NovagramConfig.disableProximitySensor);
                updateList();
                break;

            case BUTTON_GIF_PLAYBACK_CONTROL:
                NovagramConfig.setGifPlaybackControl(!NovagramConfig.gifPlaybackControl);
                updateList();
                break;

            case BUTTON_OPEN_LINKS_WITHOUT_CONFIRM:
                NovagramConfig.setOpenLinksWithoutConfirm(!NovagramConfig.openLinksWithoutConfirm);
                updateList();
                break;

            case BUTTON_REVEAL_SPOILERS_IMMEDIATELY:
                NovagramConfig.setRevealSpoilersImmediately(!NovagramConfig.revealSpoilersImmediately);
                updateList();
                break;

            case BUTTON_SHOW_ID_AND_DC_IN_PROFILE:
                NovagramConfig.setShowIdAndDcInProfile(!NovagramConfig.showIdAndDcInProfile);
                updateList();
                break;

            case BUTTON_IGNORE_MUTED_IN_FOLDER_COUNTERS:
                NovagramConfig.setIgnoreMutedChatsInFolderCounters(!NovagramConfig.ignoreMutedChatsInFolderCounters);
                org.telegram.messenger.MessagesStorage.getInstance(currentAccount).recalcUnreadCountersAsync();
                updateList();
                break;

            case BUTTON_DISABLE_SWIPE_TO_NEXT_CHANNEL:
                NovagramConfig.setDisableSwipeToNextChannel(!NovagramConfig.disableSwipeToNextChannel);
                updateList();
                break;

            case BUTTON_SHOW_FORWARD_DATE:
                NovagramConfig.setShowForwardDate(!NovagramConfig.showForwardDate);
                updateList();
                break;

            case BUTTON_SEND_LINKS_WITHOUT_PREVIEW:
                NovagramConfig.setSendLinksWithoutPreview(!NovagramConfig.sendLinksWithoutPreview);
                updateList();
                break;

            case BUTTON_DISABLE_PREMIUM_STICKERS_ANIMATION:
                NovagramConfig.setDisablePremiumStickersAnimation(!NovagramConfig.disablePremiumStickersAnimation);
                updateList();
                break;

            case BUTTON_HIDE_PHONE_NUMBER:
                NovagramConfig.setHidePhoneNumber(!NovagramConfig.hidePhoneNumber);
                updateList();
                break;

            case BUTTON_DISABLE_MIC_CAMERA_SWITCH:
                NovagramConfig.setDisableMicCameraSwitch(!NovagramConfig.disableMicCameraSwitch);
                updateList();
                break;

            case BUTTON_ANONYMIZE_FILENAMES:
                NovagramConfig.setAnonymizeFilenames(!NovagramConfig.anonymizeFilenames);
                updateList();
                break;

            case BUTTON_DISABLE_REACTIONS_ANIMATION:
                NovagramConfig.setDisableReactionsAnimation(!NovagramConfig.disableReactionsAnimation);
                updateList();
                break;

            case BUTTON_PHOTO_VIEWER_AUTO_ROTATE:
                NovagramConfig.setPhotoViewerAutoRotate(!NovagramConfig.photoViewerAutoRotate);
                updateList();
                break;

            case BUTTON_DISABLE_FLOATING_DATE_ON_SCROLL:
                NovagramConfig.setDisableFloatingDateOnScroll(!NovagramConfig.disableFloatingDateOnScroll);
                updateList();
                break;

            case BUTTON_DISABLE_SWIPE_BACK_IN_CHAT:
                NovagramConfig.setDisableSwipeBackInChat(!NovagramConfig.disableSwipeBackInChat);
                updateList();
                break;

            case BUTTON_USE_SYSTEM_FONT_GLOBAL:
                NovagramConfig.setUseSystemFont(!NovagramConfig.useSystemFont);
                updateList();
                break;

            case BUTTON_HIDE_CAMERA_IN_ATTACH:
                NovagramConfig.setHideCameraInAttach(!NovagramConfig.hideCameraInAttach);
                updateList();
                break;

            case BUTTON_DISABLE_GREETING_STICKER:
                NovagramConfig.setDisableGreetingSticker(!NovagramConfig.disableGreetingSticker);
                updateList();
                break;

            case BUTTON_HIDE_SEND_GIFT_BUTTON:
                NovagramConfig.setHideSendGiftButton(!NovagramConfig.hideSendGiftButton);
                updateList();
                break;

            case BUTTON_DISABLE_NEXT_VOICE_AUTOPLAY:
                NovagramConfig.setDisableNextVoiceAutoplay(!NovagramConfig.disableNextVoiceAutoplay);
                updateList();
                break;

            case BUTTON_HIDE_SIMILAR_CHANNELS:
                NovagramConfig.setHideSimilarChannels(!NovagramConfig.hideSimilarChannels);
                updateList();
                break;

            case BUTTON_GO_TO_FIRST_MESSAGE:
                NovagramConfig.setGoToFirstMessage(!NovagramConfig.goToFirstMessage);
                updateList();
                break;

            case BUTTON_STRIP_EXIF_ON_SEND:
                NovagramConfig.setStripExifOnSend(!NovagramConfig.stripExifOnSend);
                updateList();
                break;

            case BUTTON_TAB_STYLE:
                showTabStyleDialog();
                break;

            case BUTTON_MESSAGE_FILTERS:
                showMessageFiltersDialog();
                break;

            case BUTTON_EXPORT_SETTINGS:
                exportSettings();
                break;

            case BUTTON_IMPORT_SETTINGS:
                importSettingsFromClipboard();
                break;

            case BUTTON_RESET_SETTINGS:
                confirmResetSettings();
                break;

            case BUTTON_TG_WS_PROXY: {
                boolean next = !NovagramConfig.tgWsProxyEnabled;
                boolean ok = org.telegram.novagram.NovagramTgWsProxy.applyProxyToTelegram(next);
                if (next && !ok) {
                    NovagramConfig.setTgWsProxyEnabled(false);
                    BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.error, "Не удалось запустить tg-ws-proxy на порту " + NovagramConfig.tgWsProxyPort)
                            .show();
                } else {
                    NovagramConfig.setTgWsProxyEnabled(next);
                }
                updateList();
                break;
            }

            case BUTTON_TG_WS_ADD_PROXY: {
                NovagramConfig.setTgWsProxyEnabled(true);
                boolean ok = org.telegram.novagram.NovagramTgWsProxy.applyProxyToTelegram(true);
                updateList();
                if (ok) {
                    BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.contact_check,
                                    "MTProto-прокси 127.0.0.1:" + NovagramConfig.tgWsProxyPort + " добавлен в Telegram")
                            .show();
                    presentFragment(new ProxyListActivity());
                } else {
                    BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.error, "Не удалось запустить tg-ws-proxy на порту " + NovagramConfig.tgWsProxyPort)
                            .show();
                }
                break;
            }

            case BUTTON_TG_WS_PORT:
                showTgWsPortDialog();
                break;

            case BUTTON_TG_WS_DC_MAP:
                showTgWsDcMapDialog();
                break;

            case BUTTON_CF_PROXY_ENABLED:
                NovagramConfig.setCfProxyEnabled(!NovagramConfig.cfProxyEnabled);
                updateList();
                restartTgWsIfEnabled();
                break;

            case BUTTON_CF_PROXY_CUSTOM_DOMAIN:
                NovagramConfig.setCfProxyCustomDomain(!NovagramConfig.cfProxyCustomDomain);
                updateList();
                restartTgWsIfEnabled();
                break;

            case BUTTON_CF_PROXY_DOMAIN:
                showTextEditDialog("Домен CF-прокси", NovagramConfig.cfProxyDomain, value -> {
                    NovagramConfig.setCfProxyDomain(value);
                    updateList();
                    restartTgWsIfEnabled();
                });
                break;

            case BUTTON_CF_PROXY_TEST: {
                String custom = NovagramConfig.cfProxyDomain != null
                        ? NovagramConfig.cfProxyDomain.trim() : "";
                if (NovagramConfig.cfProxyCustomDomain && custom.isEmpty()) {
                    BulletinFactory.of(this).createErrorBulletin("Укажите домен CF-прокси").show();
                    break;
                }
                String domain = NovagramConfig.cfProxyCustomDomain ? custom : "kws2.web.telegram.org";
                org.telegram.novagram.NovagramTgWsProxy.testDomain(domain, (ok, msg) -> {
                    if (getParentActivity() == null) return;
                    if (ok) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, "CF-прокси: " + msg).show();
                    } else {
                        BulletinFactory.of(this).createErrorBulletin("CF-прокси ошибка: " + msg).show();
                    }
                });
                break;
            }

            case BUTTON_CF_WORKER_ENABLED:
                NovagramConfig.setCfWorkerEnabled(!NovagramConfig.cfWorkerEnabled);
                updateList();
                restartTgWsIfEnabled();
                break;

            case BUTTON_CF_WORKER_DOMAINS:
                showTextEditDialog("Домены Cloudflare Worker (через запятую)", NovagramConfig.cfWorkerDomains, value -> {
                    NovagramConfig.setCfWorkerDomains(value);
                    updateList();
                    restartTgWsIfEnabled();
                });
                break;

            case BUTTON_CF_WORKER_TEST: {
                String first = "";
                String raw = NovagramConfig.cfWorkerDomains;
                if (!android.text.TextUtils.isEmpty(raw)) {
                    for (String part : raw.split("[,;\\s]+")) {
                        String trimmed = part.trim();
                        if (!trimmed.isEmpty()) {
                            first = trimmed;
                            break;
                        }
                    }
                }
                if (first.isEmpty()) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.error, "Сначала укажите домены Worker").show();
                } else {
                    final String workerDomain = first;
                    org.telegram.novagram.NovagramTgWsProxy.testDomain(workerDomain, (ok, msg) -> {
                        if (getParentActivity() == null) return;
                        if (ok) {
                            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, "Worker: " + msg).show();
                        } else {
                            BulletinFactory.of(this).createErrorBulletin("Worker ошибка: " + msg).show();
                        }
                    });
                }
                break;
            }

            case BUTTON_TG_WS_STOP_BG:
                NovagramConfig.setTgWsStopInBg(!NovagramConfig.tgWsStopInBg);
                updateList();
                break;

            case BUTTON_TG_WS_LOG:
                showTgWsLogDialog();
                break;

            case BUTTON_EMERGENCY_PROXY:
                showEmergencyProxyDialog();
                break;

            case BUTTON_VOICE_FILTER:
                showVoiceFilterDialog();
                break;

            case BUTTON_CENTER_ACTION_BAR_TITLE:
                NovagramConfig.setCenterActionBarTitle(!NovagramConfig.centerActionBarTitle);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                break;

            case BUTTON_HIDE_ACTION_BAR_STATUS:
                NovagramConfig.setHideActionBarStatus(!NovagramConfig.hideActionBarStatus);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                break;

            case BUTTON_DISABLE_LAUNCH_ANIMATION:
                NovagramConfig.setDisableLaunchAnimation(!NovagramConfig.disableLaunchAnimation);
                updateList();
                break;

            case BUTTON_DISABLE_LIQUID_GLASS:
                NovagramConfig.setDisableLiquidGlass(!NovagramConfig.disableLiquidGlass);
                updateList();
                break;

            case BUTTON_DISABLE_ANIMATIONS:
                NovagramConfig.setDisableAnimations(!NovagramConfig.disableAnimations);
                updateList();
                break;

            case BUTTON_HIDE_BOTTOM_TAB_BAR:
                NovagramConfig.setHideBottomTabBar(!NovagramConfig.hideBottomTabBar);
                updateList();
                break;

            case BUTTON_CREATE_LOCAL_FOLDER:
                presentFragment(new FilterCreateActivity(true));
                break;

            case BUTTON_MANAGE_FOLDERS:
                presentFragment(new FiltersSetupActivity());
                break;

            case BUTTON_HIDE_REACTIONS:
                NovagramConfig.setHideReactions(!NovagramConfig.hideReactions);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                break;

            case BUTTON_HIDE_SEND_AS:
                NovagramConfig.setHideSendAsButton(!NovagramConfig.hideSendAsButton);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                break;

            case BUTTON_HIDE_SHARE_BUTTON:
                NovagramConfig.setHideShareButton(!NovagramConfig.hideShareButton);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                break;

            case BUTTON_HIDE_STICKER_TIME:
                NovagramConfig.setHideStickerTime(!NovagramConfig.hideStickerTime);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                break;

            case BUTTON_COMMA_MENTION:
                NovagramConfig.setAddCommaAfterMention(!NovagramConfig.addCommaAfterMention);
                updateList();
                break;

            case BUTTON_DISABLE_STORIES:
                NovagramConfig.setDisableStories(!NovagramConfig.disableStories);
                updateList();
                break;

            case BUTTON_SUMMARIZE_BUTTON:
                NovagramConfig.setSummarizeButtonEnabled(!NovagramConfig.summarizeButtonEnabled);
                updateList();
                break;

            case BUTTON_DISABLE_AI_EDITOR:
                NovagramConfig.setDisableAiEditor(!NovagramConfig.disableAiEditor);
                updateList();
                break;

            case BUTTON_ALWAYS_VIDEOS_HD:
                NovagramConfig.setAlwaysSendVideosInHD(!NovagramConfig.alwaysSendVideosInHD);
                updateList();
                break;

            case BUTTON_HIDE_SEEN_TOOLTIP:
                NovagramConfig.setHideMessageSeenTooltip(!NovagramConfig.hideMessageSeenTooltip);
                updateList();
                break;

            case BUTTON_SMALL_GIF:
                NovagramConfig.setShowSmallGif(!NovagramConfig.showSmallGif);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_DISABLE_GLOBAL_SEARCH:
                NovagramConfig.setDisableGlobalSearch(!NovagramConfig.disableGlobalSearch);
                updateList();
                break;

            case BUTTON_DISABLE_FLOATING:
                NovagramConfig.setDisableDialogsFloatingButton(!NovagramConfig.disableDialogsFloatingButton);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_MEDIA_PREVIEW:
                NovagramConfig.setMediaPreview(!NovagramConfig.mediaPreview);
                updateList();
                break;

            case BUTTON_DISABLE_UNDO:
                NovagramConfig.setDisableUndo(!NovagramConfig.disableUndo);
                updateList();
                break;

            case BUTTON_DISABLE_NUMBER_ROUNDING:
                NovagramConfig.setDisableNumberRounding(!NovagramConfig.disableNumberRounding);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_DISABLE_AUTO_WEB_LOGIN:
                NovagramConfig.setDisableAutoWebLogin(!NovagramConfig.disableAutoWebLogin);
                updateList();
                break;

            case BUTTON_DISABLE_NOTIFICATION_BUBBLES:
                NovagramConfig.setDisableNotificationBubbles(!NovagramConfig.disableNotificationBubbles);
                updateList();
                break;

            case BUTTON_CUSTOM_TITLE_USER_NAME:
                NovagramConfig.setCustomTitleUserName(!NovagramConfig.customTitleUserName);
                updateList();
                break;

            case BUTTON_USE_SYSTEM_FONT:
                NovagramConfig.setUseSystemFontInTitle(!NovagramConfig.useSystemFontInTitle);
                updateList();
                break;

            case BUTTON_ALWAYS_SHOW_DOWNLOAD:
                NovagramConfig.setAlwaysShowDownloadIcon(!NovagramConfig.alwaysShowDownloadIcon);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_NEW_YEAR_HAT:
                NovagramConfig.setNewYearHat(!NovagramConfig.newYearHat);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_DISABLE_HEADER_SHADOW:
                NovagramConfig.setDisableHeaderShadow(!NovagramConfig.disableHeaderShadow);
                updateList();
                break;

            case BUTTON_HEADER_DECORATION:
                showChoiceDialog("Оформление заголовка",
                        new CharSequence[]{"По календарю", "Снежинки", "Выключено"},
                        new int[]{0, 1, 2},
                        NovagramConfig.headerDecoration,
                        NovagramConfig::setHeaderDecoration);
                break;

            case BUTTON_DEFAULT_VIDEO_QUALITY:
                showChoiceDialog("Качество видео по умолчанию",
                        new CharSequence[]{"Авто", "Оригинал", "1440p", "1080p", "720p", "144p"},
                        new int[]{0, 1, 2, 3, 4, 5},
                        NovagramConfig.defaultVideoQuality,
                        NovagramConfig::setDefaultVideoQuality);
                break;

            case BUTTON_CUSTOM_DOH: {
                if (getParentActivity() == null) return;
                final org.telegram.ui.Components.EditTextBoldCursor edit =
                        new org.telegram.ui.Components.EditTextBoldCursor(getParentActivity());
                edit.setTextSize(18);
                edit.setSingleLine(true);
                edit.setText(NovagramConfig.customDoh);
                edit.setHintText("https://1.1.1.1/dns-query");
                edit.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
                edit.setHintColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
                android.widget.FrameLayout container = new android.widget.FrameLayout(getParentActivity());
                int pad = org.telegram.messenger.AndroidUtilities.dp(24);
                container.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);
                container.addView(edit);
                AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                builder.setTitle("Пользовательский DoH");
                builder.setMessage("Если пусто, используется Google DNS. Нужен адрес JSON API, например https://1.1.1.1/dns-query.");
                builder.setView(container);
                builder.setPositiveButton(LocaleController.getString(R.string.OK), (d, w) -> {
                    NovagramConfig.setCustomDoh(edit.getText().toString());
                    updateList();
                });
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                showDialog(builder.create());
                break;
            }

            case BUTTON_USE_SYSTEM_DNS:
                NovagramConfig.setUseSystemDns(!NovagramConfig.useSystemDns);
                updateList();
                break;

            case BUTTON_IP_STRATEGY:
                showChoiceDialog("Стратегия IP",
                        new CharSequence[]{"По умолчанию", "Только IPv4", "Только IPv6", "Авто"},
                        new int[]{0, 1, 2, 3},
                        NovagramConfig.ipStrategy,
                        NovagramConfig::setIpStrategy);
                break;

            case BUTTON_EDITED_MARK:
                showMarkDialog(true);
                break;

            case BUTTON_DELETED_MARK:
                showMarkDialog(false);
                break;

            case BUTTON_DOUBLE_TAP:
                showChoiceDialog("Двойной тап по сообщению",
                        new CharSequence[]{"Реакция", "Ответить", "Выключено"},
                        new int[]{0, 1, 2},
                        NovagramConfig.doubleTapAction,
                        NovagramConfig::setDoubleTapAction);
                break;

            case BUTTON_STICKER_SHAPE:
                showChoiceDialog("Скругление стикеров",
                        new CharSequence[]{"Не менять", "Свой радиус", "Как пузырь"},
                        new int[]{0, 1, 2},
                        NovagramConfig.stickerShape,
                        NovagramConfig::setStickerShape);
                break;

            case BUTTON_STICKER_RADIUS:
                showRadiusDialog("Радиус стикеров", NovagramConfig.stickerRadius, NovagramConfig::setStickerRadius);
                break;

            case BUTTON_MEDIA_ROUNDING:
                showChoiceDialog("Скругление GIF и картинок",
                        new CharSequence[]{"Не менять", "Свой радиус"},
                        new int[]{0, 1},
                        NovagramConfig.mediaRounding,
                        NovagramConfig::setMediaRounding);
                break;

            case BUTTON_MEDIA_RADIUS:
                showRadiusDialog("Радиус GIF и картинок", NovagramConfig.mediaRadius, NovagramConfig::setMediaRadius);
                break;

            case BUTTON_STICKER_SIZE: {
                if (getParentActivity() == null) return;
                showScaleDialog(R.string.NovagramStickerSize, NovagramConfig.stickerScale, NovagramConfig::setStickerScale);
                break;
            }

            case BUTTON_GIF_SIZE: {
                if (getParentActivity() == null) return;
                showScaleDialog(R.string.NovagramGifSize, NovagramConfig.gifScale, NovagramConfig::setGifScale);
                break;
            }

            case BUTTON_SCREENSHOT_MODE:
                NovagramConfig.toggleScreenshotMode();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_ADBLOCK:
                NovagramConfig.setAdblockEnabled(!NovagramConfig.adblockEnabled);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_OFFLINE_MODE:
                presentFragment(new NovaGramOfflineSettingsActivity());
                break;

            case BUTTON_TRUST:
                presentFragment(new NovagramTrustActivity());
                break;

            case BUTTON_UPDATE_BETA: {
                boolean next = !NovagramUpdater.isBetaChannel();
                NovagramUpdater.setBetaChannel(next);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                startUpdateCheck(false);
                break;
            }

            case BUTTON_UPDATE_CHECK:
                startUpdateCheck(true);
                break;

            case BUTTON_UPDATE_INSTALL:
                startUpdateDownload();
                break;

            case BUTTON_CHAT_VAULT:
                openChatVaultDialog();
                break;

            case BUTTON_SAVE_DELETED:
                NovagramConfig.setSaveDeletedMessages(!NovagramConfig.saveDeletedMessages);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_SAVE_EDITED:
                NovagramConfig.setSaveEditedMessages(!NovagramConfig.saveEditedMessages);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_PER_CHAT:
                presentFragment(new NovagramKeepMessagesActivity());
                break;

            case BUTTON_LOCAL_PREMIUM:
                NovagramConfig.setLocalPremium(!NovagramConfig.localPremium);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_CUSTOM_TITLE: {
                CharSequence[] options = new CharSequence[]{"По умолчанию", "NovaGram", "Telegram", "Свой текст…"};
                AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                builder.setTitle("Заголовок списка чатов");
                builder.setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        NovagramConfig.setCustomDialogsTitle("");
                        if (listView != null && listView.adapter != null) listView.adapter.update(true);
                    } else if (which == 1) {
                        NovagramConfig.setCustomDialogsTitle("NovaGram");
                        if (listView != null && listView.adapter != null) listView.adapter.update(true);
                    } else if (which == 2) {
                        NovagramConfig.setCustomDialogsTitle("Telegram");
                        if (listView != null && listView.adapter != null) listView.adapter.update(true);
                    } else {
                        final org.telegram.ui.Components.EditTextBoldCursor edit = new org.telegram.ui.Components.EditTextBoldCursor(getParentActivity());
                        edit.setTextSize(18);
                        edit.setText(NovagramConfig.customDialogsTitle);
                        edit.setHintText("Например: NovaGram");
                        edit.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
                        edit.setHintColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
                        android.widget.FrameLayout container = new android.widget.FrameLayout(getParentActivity());
                        int pad = org.telegram.messenger.AndroidUtilities.dp(24);
                        container.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);
                        container.addView(edit);
                        AlertDialog.Builder inputBuilder = new AlertDialog.Builder(getParentActivity());
                        inputBuilder.setTitle("Заголовок списка чатов");
                        inputBuilder.setView(container);
                        inputBuilder.setPositiveButton(LocaleController.getString(R.string.OK), (d2, w2) -> {
                            NovagramConfig.setCustomDialogsTitle(edit.getText().toString());
                            if (listView != null && listView.adapter != null) listView.adapter.update(true);
                        });
                        inputBuilder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                        showDialog(inputBuilder.create());
                    }
                });
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                showDialog(builder.create());
                break;
            }

            case BUTTON_GHOST_READ:
                NovagramConfig.ghostReadMessages = !NovagramConfig.ghostReadMessages;
                NovagramConfig.saveConfig();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_GHOST_TYPING:
                NovagramConfig.ghostTyping = !NovagramConfig.ghostTyping;
                NovagramConfig.saveConfig();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_GHOST_ONLINE:
                NovagramConfig.ghostOnline = !NovagramConfig.ghostOnline;
                NovagramConfig.saveConfig();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_GHOST_STORIES:
                NovagramConfig.ghostReadStories = !NovagramConfig.ghostReadStories;
                NovagramConfig.saveConfig();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_GHOST_READ_ON_REPLY:
                NovagramConfig.ghostReadOnReply = !NovagramConfig.ghostReadOnReply;
                NovagramConfig.saveConfig();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_GHOST_USERS:
                NovagramConfig.ghostUsers = !NovagramConfig.ghostUsers;
                NovagramConfig.saveConfig();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_GHOST_GROUPS:
                NovagramConfig.ghostGroups = !NovagramConfig.ghostGroups;
                NovagramConfig.saveConfig();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_GHOST_CHANNELS:
                NovagramConfig.ghostChannels = !NovagramConfig.ghostChannels;
                NovagramConfig.saveConfig();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_PANGU_SEND:
                NovagramConfig.setPanguOnSend(!NovagramConfig.panguOnSend);
                updateList();
                break;

            case BUTTON_PANGU_RECEIVE:
                NovagramConfig.setPanguOnReceive(!NovagramConfig.panguOnReceive);
                refreshMessageTextViews();
                break;

            case BUTTON_ZALGO_FILTER:
                NovagramConfig.setZalgoFilter(!NovagramConfig.zalgoFilter);
                refreshMessageTextViews();
                break;

            case BUTTON_GHOST_ACCOUNT: {
                int cur = org.telegram.novagram.NovagramKeepConfig.getAccountGhostMode(currentAccount);
                org.telegram.novagram.NovagramKeepConfig.setAccountGhostMode(currentAccount, (cur + 1) % 3);
                updateList();
                break;
            }

            case BUTTON_SEND_WITHOUT_FORMATTING:
                NovagramConfig.setSendWithoutFormatting(!NovagramConfig.sendWithoutFormatting);
                updateList();
                break;

            case BUTTON_DISABLE_CLOUD_DRAFTS:
                NovagramConfig.setDisableCloudDrafts(!NovagramConfig.disableCloudDrafts);
                updateList();
                break;

            case BUTTON_HIDE_BLOCKED_MESSAGES:
                NovagramConfig.setHideBlockedMessages(!NovagramConfig.hideBlockedMessages);
                refreshMessageTextViews();
                break;

            case BUTTON_OPEN_AS_JSON:
                NovagramConfig.setOpenAsJson(!NovagramConfig.openAsJson);
                updateList();
                break;

            case BUTTON_SHOW_OWN_AVATAR_GROUPS:
                NovagramConfig.setShowOwnAvatarInGroups(!NovagramConfig.showOwnAvatarInGroups);
                refreshMessageTextViews();
                break;

            case BUTTON_AUTO_ARCHIVE_NON_CONTACTS:
                NovagramConfig.setAutoArchiveNonContacts(!NovagramConfig.autoArchiveNonContacts);
                updateList();
                break;

            case BUTTON_HIDE_ONLINE_COUNTER:
                NovagramConfig.setHideOnlineCounter(!NovagramConfig.hideOnlineCounter);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_STATUS);
                break;

            case BUTTON_BLOCK_BOT_WEBAPPS:
                NovagramConfig.setBlockBotWebApps(!NovagramConfig.blockBotWebApps);
                updateList();
                break;

            case BUTTON_BLOCK_BOT_WIDGETS:
                NovagramConfig.setBlockBotHtmlWidgets(!NovagramConfig.blockBotHtmlWidgets);
                refreshMessageTextViews();
                break;

            case BUTTON_DELETED_GHOST_ICON:
                NovagramConfig.setDeletedGhostIcon(!NovagramConfig.deletedGhostIcon);
                updateList();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                break;

            case BUTTON_UNLIMITED_LOCAL_FOLDERS:
                NovagramConfig.setUnlimitedLocalFolders(!NovagramConfig.unlimitedLocalFolders);
                updateList();
                break;

            case BUTTON_TRACK_LAST_SEEN_LOCALLY:
                NovagramConfig.setTrackLastSeenLocally(!NovagramConfig.trackLastSeenLocally);
                updateList();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces,
                        org.telegram.messenger.MessagesController.UPDATE_MASK_STATUS);
                break;

            case BUTTON_SYNC_ALL:
                org.telegram.ui.CameraScanActivity.showAsSheet(this, false, org.telegram.ui.CameraScanActivity.TYPE_QR, new org.telegram.ui.CameraScanActivity.CameraScanActivityDelegate() {
                    @Override
                    public void didFindQr(String text) {
                        if (text != null && text.startsWith("owpg://synctags")) {
                            try {
                                android.net.Uri uri = android.net.Uri.parse(text);
                                String ip = uri.getQueryParameter("ip");
                                String portStr = uri.getQueryParameter("port");
                                String secret = uri.getQueryParameter("secret");
                                int port = portStr != null ? Integer.parseInt(portStr) : 24545;
                                org.telegram.novagram.NovagramTags.syncAllWithDesktop(ip, port, secret, new org.telegram.novagram.NovagramTags.SyncCallback() {
                                    @Override
                                    public void onSuccess(int count) {
                                        if (listView != null && listView.adapter != null) listView.adapter.update(true);
                                        org.telegram.ui.Components.BulletinFactory.of(NovaGramSettingsActivity.this)
                                                .createSimpleBulletin(R.raw.contact_check, LocaleController.formatString(R.string.NovagramKeepSyncDone, count))
                                                .show();
                                    }

                                    @Override
                                    public void onError(String error) {
                                        org.telegram.ui.Components.BulletinFactory.of(NovaGramSettingsActivity.this)
                                                .createSimpleBulletin(R.raw.error, String.valueOf(error))
                                                .show();
                                    }
                                });
                            } catch (Exception e) {
                                org.telegram.ui.Components.BulletinFactory.of(NovaGramSettingsActivity.this)
                                        .createSimpleBulletin(R.raw.error, String.valueOf(e.getMessage()))
                                        .show();
                            }
                        }
                    }
                });
                break;
        }
    }

    private android.view.View buildHeaderPreview() {
        android.widget.FrameLayout card = new android.widget.FrameLayout(getContext());
        card.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        card.setPadding(org.telegram.messenger.AndroidUtilities.dp(16), org.telegram.messenger.AndroidUtilities.dp(12),
                org.telegram.messenger.AndroidUtilities.dp(16), org.telegram.messenger.AndroidUtilities.dp(12));

        android.widget.FrameLayout bar = new android.widget.FrameLayout(getContext());
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(org.telegram.messenger.AndroidUtilities.dp(14));
        bg.setColor(getThemedColor(Theme.key_actionBarDefault));
        bar.setBackground(bg);
        bar.setPadding(org.telegram.messenger.AndroidUtilities.dp(16), 0, org.telegram.messenger.AndroidUtilities.dp(16), 0);

        headerPreviewTitle = new android.widget.TextView(getContext());
        headerPreviewTitle.setTextSize(18);
        headerPreviewTitle.setSingleLine(true);
        headerPreviewTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        headerPreviewTitle.setTextColor(getThemedColor(Theme.key_actionBarDefaultTitle));
        bar.addView(headerPreviewTitle, org.telegram.ui.Components.LayoutHelper.createFrame(
                org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT,
                android.view.Gravity.CENTER_VERTICAL, 0, 0, 32, 0));

        android.widget.ImageView dots = new android.widget.ImageView(getContext());
        dots.setImageResource(R.drawable.ic_ab_other);
        dots.setColorFilter(getThemedColor(Theme.key_actionBarDefaultIcon));
        bar.addView(dots, org.telegram.ui.Components.LayoutHelper.createFrame(
                24, 24, android.view.Gravity.RIGHT | android.view.Gravity.CENTER_VERTICAL));

        updateHeaderPreview();
        card.addView(bar, org.telegram.ui.Components.LayoutHelper.createFrame(
                org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, 52));
        return card;
    }

    private void updateHeaderPreview() {
        if (headerPreviewTitle == null) return;
        String title = android.text.TextUtils.isEmpty(NovagramConfig.customDialogsTitle) ? "NovaGram" : NovagramConfig.customDialogsTitle;
        if (NovagramConfig.customTitleUserName) {
            org.telegram.tgnet.TLRPC.User self = org.telegram.messenger.UserConfig.getInstance(currentAccount).getCurrentUser();
            if (self != null && !android.text.TextUtils.isEmpty(self.first_name)) {
                title = self.first_name;
            }
        }
        headerPreviewTitle.setText(title);
        headerPreviewTitle.setTypeface(NovagramConfig.useSystemFontInTitle
                ? android.graphics.Typeface.DEFAULT_BOLD
                : org.telegram.messenger.AndroidUtilities.bold());
        headerPreviewTitle.setGravity(NovagramConfig.centerActionBarTitle
                ? android.view.Gravity.CENTER
                : android.view.Gravity.LEFT | android.view.Gravity.CENTER_VERTICAL);
    }

    private void refreshMessageTextViews() {
        updateList();
        NotificationCenter.getInstance(currentAccount).postNotificationName(
                NotificationCenter.updateInterfaces,
                org.telegram.messenger.MessagesController.UPDATE_MASK_MESSAGE_TEXT);
    }

    private void updateList() {
        updateHeaderPreview();
        if (avatarPreview != null) {
            avatarPreview.setPercent(NovagramConfig.avatarCorners);
        }
        if (messagesPreview != null) {
            org.telegram.ui.Cells.ChatMessageCell[] cells = messagesPreview.getCells();
            if (cells != null) {
                for (org.telegram.ui.Cells.ChatMessageCell cell : cells) {
                    if (cell != null && cell.getMessageObject() != null) {
                        org.telegram.messenger.MessageObject msg = cell.getMessageObject();
                        msg.reactionsChanged = true;
                        msg.resetLayout();
                        cell.setMessageObject(msg, null, cell.isPinnedBottom(), cell.isPinnedTop(), false);
                        cell.requestLayout();
                        cell.invalidate();
                    }
                }
            }
            messagesPreview.requestLayout();
            messagesPreview.invalidate();
        }
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
        if (messagesPreview != null) {
            NotificationCenter.getInstance(currentAccount).postNotificationName(
                    NotificationCenter.updateInterfaces,
                    org.telegram.messenger.MessagesController.UPDATE_MASK_MESSAGE_TEXT);
        }
    }

    private void showRadiusDialog(String title, int current, java.util.function.IntConsumer setter) {
        if (getParentActivity() == null) {
            return;
        }
        final android.widget.LinearLayout box = new android.widget.LinearLayout(getParentActivity());
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        final int pad = org.telegram.messenger.AndroidUtilities.dp(24);
        box.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);
        final android.widget.TextView label = new android.widget.TextView(getParentActivity());
        label.setTextSize(16);
        label.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        label.setText(radiusText(current));
        box.addView(label);
        final android.widget.SeekBar bar = new android.widget.SeekBar(getParentActivity());
        bar.setMax(24);
        bar.setProgress(current);
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                label.setText(radiusText(progress));
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
                setter.accept(seekBar.getProgress());
                updateList();
            }
        });
        box.addView(bar);
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(title);
        builder.setView(box);
        builder.setPositiveButton(LocaleController.getString(R.string.OK), (dialog, which) -> {
            setter.accept(bar.getProgress());
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showChoiceDialog(String title, CharSequence[] labels, int[] values, int current,
                                  java.util.function.IntConsumer setter) {
        int selected = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) {
                selected = i;
                break;
            }
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(title);
        builder.setItems(labels, (dialog, which) -> {
            setter.accept(values[which]);
            dialog.dismiss();
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showMarkDialog(boolean edited) {
        if (getParentActivity() == null) {
            return;
        }
        final org.telegram.ui.Components.EditTextBoldCursor edit =
                new org.telegram.ui.Components.EditTextBoldCursor(getParentActivity());
        edit.setTextSize(18);
        edit.setText(edited ? NovagramConfig.editedMark : NovagramConfig.deletedMark);
        edit.setHintText(edited ? "Например: изменено" : "Например: удалено");
        edit.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        edit.setHintColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
        edit.setSingleLine(true);
        android.widget.FrameLayout container = new android.widget.FrameLayout(getParentActivity());
        int pad = org.telegram.messenger.AndroidUtilities.dp(24);
        container.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);
        container.addView(edit);

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(edited ? "Метка изменённого" : "Метка удалённого");
        builder.setMessage("Если пусто, показывается иконка по умолчанию.");
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.OK), (d, w) -> {
            if (edited) {
                NovagramConfig.setEditedMark(edit.getText().toString());
            } else {
                NovagramConfig.setDeletedMark(edit.getText().toString());
            }
            updateList();
        });
        builder.setNeutralButton("Сбросить", (d, w) -> {
            if (edited) {
                NovagramConfig.setEditedMark("");
            } else {
                NovagramConfig.setDeletedMark("");
            }
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    /** Shared 75 / 100 / 125 / 150 % picker for the sticker and GIF size rows. */
    private void showScaleDialog(int titleId, float current, java.util.function.Consumer<Float> setter) {
        final float[] values = {0.75f, 1.0f, 1.25f, 1.5f};
        CharSequence[] options = new CharSequence[values.length];
        for (int i = 0; i < values.length; i++) {
            options[i] = scaleText(values[i]);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(titleId));
        builder.setItems(options, (dialog, which) -> {
            setter.accept(values[which]);
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private static String tabStyleText(int style) {
        switch (style) {
            case 1: return "Скруглённый";
            case 2: return "Подчёркивание";
            case 3: return "Только текст";
            default: return "Таблетка (по умолчанию)";
        }
    }

    private void showTabStyleDialog() {
        if (getParentActivity() == null) return;
        CharSequence[] items = {
            "Таблетка (по умолчанию)",
            "Скруглённый",
            "Подчёркивание",
            "Только текст"
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Стиль вкладок папок");
        builder.setItems(items, (dialog, which) -> {
            NovagramConfig.setTabStyle(which);
            updateList();
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogFiltersUpdated);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private org.telegram.ui.Components.EditTextBoldCursor createDialogEditText(Context context) {
        org.telegram.ui.Components.EditTextBoldCursor editText = new org.telegram.ui.Components.EditTextBoldCursor(context);
        editText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        editText.setHeaderHintColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader));
        editText.setCursorColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setCursorSize(org.telegram.messenger.AndroidUtilities.dp(20));
        editText.setCursorWidth(1.5f);
        editText.setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated),
                Theme.getColor(Theme.key_text_RedRegular)
        );
        return editText;
    }

    private void showMessageFiltersDialog() {
        if (getParentActivity() == null) return;
        org.telegram.ui.Components.EditTextBoldCursor editText = createDialogEditText(getParentActivity());
        editText.setText(NovagramConfig.messageFilters);
        editText.setHint("По одному слову или /regex/ на строку");
        editText.setMinLines(4);
        editText.setMaxLines(10);
        editText.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        int pad = org.telegram.messenger.AndroidUtilities.dp(16);
        android.widget.FrameLayout container = new android.widget.FrameLayout(getParentActivity());
        container.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);
        container.addView(editText);
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Фильтры сообщений");
        builder.setMessage("Сообщения с этими словами или /regex/ будут скрыты в чатах:");
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            NovagramConfig.setMessageFilters(editText.getText().toString());
            updateList();
        });
        builder.setNeutralButton("Очистить", (d, w) -> {
            NovagramConfig.setMessageFilters("");
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void exportSettings() {
        if (getParentActivity() == null) return;
        try {
            org.json.JSONObject export = NovagramConfig.exportSettingsJson();
            export.remove("sttApiKey");
            export.remove("translateApiKey");
            export.remove("emergencyProxy");
            export.remove("cfProxyCustomDomain");
            export.remove("cfWorkerDomains");
            String json = export.toString(2);
            org.telegram.messenger.AndroidUtilities.addToClipboard(json);
            java.io.File outFile = new java.io.File(org.telegram.messenger.AndroidUtilities.getCacheDir(), "novagram_settings.json");
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(outFile)) {
                fos.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(
                    getParentActivity(), org.telegram.messenger.ApplicationLoader.getApplicationId() + ".provider", outFile);
            android.content.Intent share = new android.content.Intent(android.content.Intent.ACTION_SEND);
            share.setType("application/json");
            share.putExtra(android.content.Intent.EXTRA_STREAM, uri);
            share.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivity(android.content.Intent.createChooser(share, "Экспорт настроек NovaGram"));
            BulletinFactory.of(this).createCopyBulletin("JSON также скопирован в буфер").show();
        } catch (Exception e) {
            org.telegram.messenger.FileLog.e(e);
            BulletinFactory.of(this).createErrorBulletin("Не удалось экспортировать настройки").show();
        }
    }

    private void importSettingsFromClipboard() {
        if (getParentActivity() == null) return;
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getParentActivity().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
                BulletinFactory.of(this).createErrorBulletin("Буфер обмена пуст").show();
                return;
            }
            CharSequence text = cm.getPrimaryClip().getItemAt(0).coerceToText(getParentActivity());
            final org.json.JSONObject obj = new org.json.JSONObject(text.toString().trim());
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle("Импортировать настройки?");
            builder.setMessage("Настройки NovaGram будут заменены данными из буфера обмена.");
            builder.setPositiveButton("Импортировать", (d, w) -> {
                NovagramConfig.applySettingsJson(obj, System.currentTimeMillis());
                org.telegram.novagram.NovagramTgWsProxy.applyProxyToTelegram(NovagramConfig.tgWsProxyEnabled);
                updateList();
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, "Настройки импортированы").show();
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            showDialog(builder.create());
        } catch (Exception e) {
            BulletinFactory.of(this).createErrorBulletin("В буфере некорректный JSON настроек").show();
        }
    }

    private void confirmResetSettings() {
        if (getParentActivity() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Сбросить настройки NovaGram?");
        builder.setMessage("Все настройки NovaGram вернутся к значениям по умолчанию.");
        builder.setPositiveButton("Сбросить", (d, w) -> {
            NovagramConfig.resetConfig();
            org.telegram.novagram.NovagramTgWsProxy.applyProxyToTelegram(NovagramConfig.tgWsProxyEnabled);
            updateList();
            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, "Настройки сброшены").show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void sendRecentDocumentsToChat(boolean gif) {
        org.telegram.messenger.MediaDataController mdc =
                org.telegram.messenger.MediaDataController.getInstance(currentAccount);
        ArrayList<org.telegram.tgnet.TLRPC.Document> docs = gif
                ? mdc.getRecentGifs()
                : mdc.getRecentStickers(org.telegram.messenger.MediaDataController.TYPE_FAVE);
        if (docs.isEmpty()) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error,
                    gif ? "Нет сохранённых GIF" : "Нет избранных стикеров").show();
            return;
        }
        org.telegram.novagram.NovagramStickerExport.showChatPicker(this, dialogId -> {
            org.telegram.novagram.NovagramStickerExport.confirmSendDocuments(getParentActivity(), currentAccount, docs, dialogId, gif, () ->
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                            (gif ? "Отправка GIF: " : "Отправка стикеров: ") + docs.size()).show());
        });
    }

    private void showSendStickerPackDialog() {
        if (getParentActivity() == null) return;
        org.telegram.messenger.MediaDataController mdc =
                org.telegram.messenger.MediaDataController.getInstance(currentAccount);
        ArrayList<org.telegram.tgnet.TLRPC.TL_messages_stickerSet> sets =
                new ArrayList<>(mdc.getStickerSets(org.telegram.messenger.MediaDataController.TYPE_IMAGE));
        if (sets.isEmpty()) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, "Нет установленных стикерпаков").show();
            return;
        }
        CharSequence[] names = new CharSequence[sets.size()];
        for (int i = 0; i < sets.size(); i++) {
            org.telegram.tgnet.TLRPC.TL_messages_stickerSet set = sets.get(i);
            String title = set.set != null && set.set.title != null ? set.set.title : "Стикерпак";
            int count = set.documents != null ? set.documents.size() : 0;
            names[i] = title + " (" + count + ")";
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Выберите стикерпак");
        builder.setItems(names, (dialog, which) -> {
            org.telegram.tgnet.TLRPC.TL_messages_stickerSet set = sets.get(which);
            ArrayList<org.telegram.tgnet.TLRPC.Document> docs = new ArrayList<>();
            if (set.documents != null) {
                docs.addAll(set.documents);
            }
            if (docs.isEmpty()) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, "В стикерпаке нет стикеров").show();
                return;
            }
            org.telegram.novagram.NovagramStickerExport.showChatPicker(this, dialogId -> {
                org.telegram.novagram.NovagramStickerExport.confirmSendDocuments(getParentActivity(), currentAccount, docs, dialogId, false, () ->
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                                "Отправка стикеров: " + docs.size()).show());
            });
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void restartTgWsIfEnabled() {
        if (NovagramConfig.tgWsProxyEnabled) {
            org.telegram.novagram.NovagramTgWsProxy.getInstance().restart();
        }
    }

    private void showTgWsPortDialog() {
        if (getParentActivity() == null) return;
        org.telegram.ui.Components.EditTextBoldCursor editText = createDialogEditText(getParentActivity());
        editText.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        editText.setText(String.valueOf(NovagramConfig.tgWsProxyPort));
        int pad = org.telegram.messenger.AndroidUtilities.dp(16);
        android.widget.FrameLayout container = new android.widget.FrameLayout(getParentActivity());
        container.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);
        container.addView(editText);
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Порт tg-ws-proxy");
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            try {
                int port = Integer.parseInt(editText.getText().toString().trim());
                if (port > 0 && port <= 65535) {
                    int oldPort = NovagramConfig.tgWsProxyPort;
                    NovagramConfig.setTgWsProxyPort(port);
                    if (NovagramConfig.tgWsProxyEnabled) {
                        org.telegram.novagram.NovagramTgWsProxy.getInstance().restart();
                        if (!org.telegram.novagram.NovagramTgWsProxy.applyProxyToTelegram(true)) {
                            NovagramConfig.setTgWsProxyPort(oldPort);
                            org.telegram.novagram.NovagramTgWsProxy.getInstance().restart();
                            org.telegram.novagram.NovagramTgWsProxy.applyProxyToTelegram(true);
                            BulletinFactory.of(this)
                                    .createSimpleBulletin(R.raw.error, "Не удалось запустить tg-ws-proxy на порту " + port)
                                    .show();
                        }
                    }
                    updateList();
                }
            } catch (NumberFormatException ignored) {
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showTgWsDcMapDialog() {
        if (getParentActivity() == null) return;
        org.telegram.ui.Components.EditTextBoldCursor editText = createDialogEditText(getParentActivity());
        editText.setText(NovagramConfig.tgWsDcMap);
        editText.setHint("Напр.: 2:149.154.167.220, 4:149.154.167.220 или domain:relay.example.com");
        int pad = org.telegram.messenger.AndroidUtilities.dp(16);
        android.widget.FrameLayout container = new android.widget.FrameLayout(getParentActivity());
        container.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);
        container.addView(editText);
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("DC IP-маппинг / домен");
        builder.setMessage("Формат: 2:IP, 4:IP или domain:host. Пусто сбрасывает на значение по умолчанию.");
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            NovagramConfig.setTgWsDcMap(editText.getText().toString());
            updateList();
        });
        builder.setNeutralButton("Сбросить", (d, w) -> {
            NovagramConfig.setTgWsDcMap("");
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private String buildTgWsStatusText() {
        org.telegram.novagram.NovagramTgWsProxy.MetricsSnapshot m =
                org.telegram.novagram.NovagramTgWsProxy.getInstance().getMetricsSnapshot();
        StringBuilder sb = new StringBuilder();
        if (m.running) {
            sb.append(LocaleController.formatString(R.string.NovagramTgWsStatusRunning,
                    m.port, formatTgWsUptime(m.uptimeMs)));
        } else {
            sb.append(LocaleController.getString(R.string.NovagramTgWsStatusStopped));
        }
        sb.append('\n').append(LocaleController.formatString(R.string.NovagramTgWsStatusConnections,
                m.activeConnections, m.peakConnections, m.totalAccepted, m.totalSuccess, m.totalFailed));
        sb.append('\n').append(LocaleController.formatString(R.string.NovagramTgWsStatusTraffic,
                formatTgWsBytes(m.bytesUp), formatTgWsBytes(m.bytesDown)));
        if (!android.text.TextUtils.isEmpty(m.lastHost)) {
            CharSequence path = tgWsPathLabel(m.lastPath);
            long ping = Math.max(0L, m.lastPingMs);
            if (m.lastDc > 0) {
                sb.append('\n').append(LocaleController.formatString(R.string.NovagramTgWsStatusLastRoute,
                        m.lastDc, m.lastHost, path, ping));
            } else {
                sb.append('\n').append(LocaleController.formatString(R.string.NovagramTgWsStatusLastRouteNoDc,
                        m.lastHost, path, ping));
            }
        } else {
            sb.append('\n').append(LocaleController.getString(R.string.NovagramTgWsStatusNoRoute));
        }
        String error = android.text.TextUtils.isEmpty(m.lastError)
                ? LocaleController.getString(R.string.NovagramTgWsStatusNoError)
                : m.lastError;
        sb.append('\n').append(LocaleController.formatString(R.string.NovagramTgWsStatusLastError, error));
        return sb.toString();
    }

    private CharSequence tgWsPathLabel(String path) {
        if ("cf".equals(path)) return LocaleController.getString(R.string.NovagramTgWsPathCf);
        if ("worker".equals(path)) return LocaleController.getString(R.string.NovagramTgWsPathWorker);
        if ("direct".equals(path)) return LocaleController.getString(R.string.NovagramTgWsPathDirect);
        if ("custom".equals(path)) return LocaleController.getString(R.string.NovagramTgWsPathCustom);
        if ("tcp".equals(path)) return LocaleController.getString(R.string.NovagramTgWsPathTcp);
        return path != null ? path : "";
    }

    private static String formatTgWsUptime(long uptimeMs) {
        long totalSec = Math.max(0L, uptimeMs / 1000L);
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        return String.format(java.util.Locale.US, "%02d:%02d:%02d", h, m, s);
    }

    private static String formatTgWsBytes(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024f);
        if (bytes < 1024L * 1024L * 1024L) {
            return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f));
        }
        return String.format(java.util.Locale.US, "%.2f GB", bytes / (1024f * 1024f * 1024f));
    }

    private void showTgWsLogDialog() {
        if (getParentActivity() == null) return;
        String logs = org.telegram.novagram.NovagramTgWsProxy.getLogsText();
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Лог tg-ws-proxy");
        builder.setMessage(logs);
        builder.setPositiveButton("Копировать", (d, w) -> {
            org.telegram.messenger.AndroidUtilities.addToClipboard(logs);
            BulletinFactory.of(this).createCopyBulletin("Лог скопирован").show();
        });
        builder.setNeutralButton("Очистить", (d, w) -> {
            org.telegram.novagram.NovagramTgWsProxy.clearLogs();
            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, "Лог очищен").show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Close), null);
        showDialog(builder.create());
    }

    private void showEmergencyProxyDialog() {
        if (getParentActivity() == null) return;
        org.telegram.ui.Components.EditTextBoldCursor editText = createDialogEditText(getParentActivity());
        editText.setText(NovagramConfig.emergencyProxy);
        editText.setHint("host:port или host:port:secret / user:pass");
        int pad = org.telegram.messenger.AndroidUtilities.dp(16);
        android.widget.FrameLayout container = new android.widget.FrameLayout(getParentActivity());
        container.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);
        container.addView(editText);
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Экстренный прокси");
        builder.setMessage("Формат: host:port, host:port:secret (MTProto) или host:port:user:pass (SOCKS5).");
        builder.setView(container);
        builder.setPositiveButton("Сохранить и включить", (d, w) -> {
            String raw = editText.getText().toString().trim();
            String[] parts = raw.split(":");
            boolean valid = parts.length >= 2 && parts.length <= 4;
            String host = valid ? parts[0].trim() : "";
            int port = 0;
            if (valid) {
                try {
                    port = Integer.parseInt(parts[1].trim());
                } catch (NumberFormatException e) {
                    valid = false;
                }
            }
            if (valid) {
                valid = !host.isEmpty()
                        && org.telegram.novagram.NovagramProxyHelper.isValidPort(port);
            }
            String user = parts.length == 4 ? parts[2].trim() : "";
            String pass = parts.length == 4 ? parts[3].trim() : "";
            String secret = parts.length == 3 ? parts[2].trim() : "";
            if (valid && parts.length == 3
                    && !org.telegram.novagram.NovagramProxyHelper.isValidMtprotoSecret(secret)) {
                valid = false;
            }
            if (!valid) {
                BulletinFactory.of(this).createErrorBulletin("Неверный формат прокси").show();
                return;
            }
            NovagramConfig.setEmergencyProxy(raw);
            try {
                org.telegram.messenger.SharedConfig.ProxyInfo info =
                        new org.telegram.messenger.SharedConfig.ProxyInfo(host, port, user, pass, secret);
                org.telegram.messenger.SharedConfig.addProxy(info);
                org.telegram.messenger.SharedConfig.currentProxy = info;
                org.telegram.messenger.MessagesController.getGlobalMainSettings().edit()
                        .putBoolean("proxy_enabled", true).apply();
                org.telegram.messenger.SharedConfig.saveProxyList();
                org.telegram.tgnet.ConnectionsManager.setProxySettings(true, info.settings);
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, "Экстренный прокси включён").show();
            } catch (Exception e) {
                BulletinFactory.of(this).createErrorBulletin("Неверный формат прокси").show();
            }
            updateList();
        });
        builder.setNeutralButton("Очистить", (d, w) -> {
            NovagramConfig.setEmergencyProxy("");
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showTextEditDialog(String title, String initial, java.util.function.Consumer<String> onSave) {
        if (getParentActivity() == null) return;
        final org.telegram.ui.Components.EditTextBoldCursor editText = createDialogEditText(getParentActivity());
        editText.setText(initial != null ? initial : "");
        editText.setSingleLine(false);
        editText.setMinLines(1);
        editText.setMaxLines(4);
        int pad = org.telegram.messenger.AndroidUtilities.dp(16);
        android.widget.FrameLayout container = new android.widget.FrameLayout(getParentActivity());
        container.setPadding(pad, org.telegram.messenger.AndroidUtilities.dp(8), pad, 0);
        container.addView(editText);
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(title);
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            if (onSave != null) {
                onSave.accept(editText.getText() != null ? editText.getText().toString() : "");
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showVoiceFilterDialog() {
        if (getParentActivity() == null) return;
        CharSequence[] modes = new CharSequence[org.telegram.novagram.NovagramVoiceFilter.MODE_COUNT];
        for (int i = 0; i < org.telegram.novagram.NovagramVoiceFilter.MODE_COUNT; i++) {
            modes[i] = org.telegram.novagram.NovagramVoiceFilter.getModeName(i);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Фильтр голоса для голосовых");
        builder.setItems(modes, (dialog, which) -> {
            NovagramConfig.setVoiceFilterMode(which);
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showBottomTabOptionsDialog(String key) {
        if (getParentActivity() == null || key == null) return;
        final boolean isChats = "chats".equals(key);
        java.util.ArrayList<CharSequence> labels = new java.util.ArrayList<>();
        final int actionHide = isChats ? -1 : 0;
        final int actionUp = isChats ? 0 : 1;
        final int actionDown = isChats ? 1 : 2;
        if (!isChats) {
            boolean hidden = NovagramConfig.isBottomTabHidden(key);
            labels.add(LocaleController.getString(hidden ? R.string.NovagramTabShow : R.string.NovagramTabHide));
        }
        labels.add(LocaleController.getString(R.string.NovagramTabMoveUp));
        labels.add(LocaleController.getString(R.string.NovagramTabMoveDown));
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(bottomTabTitle(key));
        builder.setItems(labels.toArray(new CharSequence[0]), (dialog, which) -> {
            if (!isChats && which == actionHide) {
                NovagramConfig.setBottomTabHidden(key, !NovagramConfig.isBottomTabHidden(key));
            } else if (which == actionUp) {
                NovagramConfig.moveBottomTab(key, -1);
            } else if (which == actionDown) {
                NovagramConfig.moveBottomTab(key, 1);
            }
            updateList();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
