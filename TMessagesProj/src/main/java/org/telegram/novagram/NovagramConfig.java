package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;

import java.util.HashSet;
import java.util.Set;

public class NovagramConfig {

    private static final String PREFS_NAME = "novagram_config";

    // Keys
    private static final String KEY_SHOW_SECONDS = "show_seconds";
    private static final String KEY_CONFIRM_SEND_MEDIA = "confirm_send_media";
    private static final String KEY_SCREENSHOT_MODE = "screenshot_mode";
    private static final String KEY_ADBLOCK_ENABLED = "adblock_enabled";
    private static final String KEY_ADBLOCK_WHITELIST = "adblock_whitelist";
    private static final String KEY_SEPARATE_NETWORK_PROXIES = "separate_network_proxies";
    private static final String KEY_PROXY_AUTO_SWITCH = "proxy_auto_switch";
    private static final String KEY_STICKER_SCALE = "sticker_scale";
    private static final String KEY_GIF_SCALE = "gif_scale";
    private static final String KEY_SHOW_POLL_VOTES = "show_poll_votes";
    private static final String KEY_SHOW_FORWARDS_COUNT = "show_forwards_count";
    private static final String KEY_HIDE_PREMIUM = "hide_premium";
    private static final String KEY_HIDE_PREMIUM_STAR = "hide_premium_star";
    private static final String KEY_DISABLE_VIDEO_AVATARS = "disable_video_avatars";
    private static final String KEY_AVATAR_CORNERS = "avatar_corners";
    private static final String KEY_DISABLE_PROFILE_AVATAR_BLUR = "disable_profile_avatar_blur";
    private static final String KEY_DO_NOT_SHARE_PHONE = "do_not_share_phone";
    private static final String KEY_DISABLE_PROXY_WHEN_VPN = "disable_proxy_when_vpn";
    private static final String KEY_ANIMATE_PREMIUM_AVATARS = "animate_premium_avatars";
    private static final String KEY_DISABLE_GOOEY_AVATAR_ANIMATION = "disable_gooey_avatar_animation";
    private static final String KEY_SUMMARIZE_BUTTON = "summarize_button";
    private static final String KEY_CUSTOM_TITLE_USER_NAME = "custom_title_user_name";
    private static final String KEY_USE_SYSTEM_FONT_IN_TITLE = "use_system_font_in_title";
    private static final String KEY_ALWAYS_SHOW_DOWNLOAD_ICON = "always_show_download_icon";
    private static final String KEY_NEW_YEAR_HAT = "new_year_hat";
    private static final String KEY_DISABLE_HEADER_SHADOW = "disable_header_shadow";
    private static final String KEY_HEADER_DECORATION = "header_decoration";
    private static final String KEY_DEFAULT_VIDEO_QUALITY = "default_video_quality";
    private static final String KEY_CUSTOM_DOH = "custom_doh";
    private static final String KEY_USE_SYSTEM_DNS = "use_system_dns";
    private static final String KEY_IP_STRATEGY = "ip_strategy";
    private static final String KEY_STICKER_RADIUS = "sticker_radius";
    private static final String KEY_MEDIA_ROUNDING = "media_rounding";
    private static final String KEY_MEDIA_RADIUS = "media_radius";
    private static final String KEY_DISABLE_AI_EDITOR = "disable_ai_editor";
    private static final String KEY_ALWAYS_SEND_VIDEOS_HD = "always_send_videos_hd";
    private static final String KEY_HIDE_SEEN_TOOLTIP = "hide_seen_tooltip";
    private static final String KEY_SHOW_SMALL_GIF = "show_small_gif";
    private static final String KEY_DISABLE_GLOBAL_SEARCH = "disable_global_search";
    private static final String KEY_DISABLE_DIALOGS_FLOATING = "disable_dialogs_floating";
    private static final String KEY_MEDIA_PREVIEW = "media_preview";
    private static final String KEY_DISABLE_UNDO = "disable_undo";
    private static final String KEY_DISABLE_NUMBER_ROUNDING = "disable_number_rounding";
    private static final String KEY_DISABLE_AUTO_WEB_LOGIN = "disable_auto_web_login";
    private static final String KEY_DISABLE_NOTIFICATION_BUBBLES = "disable_notification_bubbles";
    private static final String KEY_DISABLE_CHANNEL_WALLPAPERS = "disable_channel_wallpapers";
    private static final String KEY_ALLOW_COPY_PROTECTED = "allow_copy_protected";
    private static final String KEY_CONFIRM_CALLS = "confirm_calls";
    private static final String KEY_SAVE_DELETED_MESSAGES = "save_deleted_messages";
    private static final String KEY_SAVE_EDITED_MESSAGES = "save_edited_messages";
    private static final String KEY_LOCAL_PREMIUM = "local_premium";
    private static final String KEY_TOS_WARNING_ACKNOWLEDGED = "tos_warning_acknowledged";
    private static final String KEY_SETTINGS_TS = "settings_ts";
    private static final String KEY_SETTINGS_SNAPSHOT = "settings_snapshot";
    private static final String KEY_CUSTOM_TITLE = "custom_dialogs_title";
    private static final String KEY_GHOST_READ = "ghost_read_messages";
    private static final String KEY_GHOST_STORIES = "ghost_read_stories";
    private static final String KEY_GHOST_TYPING = "ghost_typing";
    private static final String KEY_GHOST_ONLINE = "ghost_online";
    private static final String KEY_GHOST_READ_ON_REPLY = "ghost_read_on_reply";
    private static final String KEY_GHOST_USERS = "ghost_users";
    private static final String KEY_GHOST_GROUPS = "ghost_groups";
    private static final String KEY_GHOST_CHANNELS = "ghost_channels";
    private static final String KEY_SHOW_MESSAGE_ID = "show_message_id";
    private static final String KEY_EDITED_MARK = "edited_mark";
    private static final String KEY_DELETED_MARK = "deleted_mark";
    private static final String KEY_SHOW_SERVICE_TIME = "show_service_time";
    private static final String KEY_UNLIMITED_RECENT_STICKERS = "unlimited_recent_stickers";
    private static final String KEY_UNLIMITED_FAV_STICKERS = "unlimited_fav_stickers";
    private static final String KEY_UNLIMITED_SAVED_GIFS = "unlimited_saved_gifs";
    private static final String KEY_HIDE_FOLDER_COUNTERS = "hide_folder_counters";
    private static final String KEY_REMOVE_MESSAGE_TAIL = "remove_message_tail";
    private static final String KEY_SIMPLE_QUOTES = "simple_quotes";
    private static final String KEY_STICKER_SHAPE = "sticker_shape";
    private static final String KEY_ADD_COMMA_AFTER_MENTION = "add_comma_after_mention";
    private static final String KEY_DOUBLE_TAP_ACTION = "double_tap_action";
    private static final String KEY_DISABLE_STORIES = "disable_stories";
    private static final String KEY_SQUARE_FAB = "square_fab";
    private static final String KEY_HIDE_DIVIDERS = "hide_dividers";
    private static final String KEY_HIDE_STICKER_TIME = "hide_sticker_time";
    private static final String KEY_LOCAL_EMOJI_STATUS = "local_emoji_status";
    private static final String KEY_HIDE_ALL_CHATS_TAB = "hide_all_chats_tab";
    private static final String KEY_HIDE_CONTACTS_IN_DIALOGS = "hide_contacts_in_dialogs";
    private static final String KEY_HIDE_SEND_AS = "hide_send_as";
    private static final String KEY_HIDE_REACTIONS = "hide_reactions";
    private static final String KEY_CENTER_ACTION_BAR_TITLE = "center_action_bar_title";
    private static final String KEY_HIDE_ACTION_BAR_STATUS = "hide_action_bar_status";
    private static final String KEY_HIDE_DIALOGS_SEARCH_FIELD = "hide_dialogs_search_field";
    private static final String KEY_HIDE_SHARE_BUTTON = "hide_share_button";
    private static final String KEY_HIDE_STORIES_IN_ARCHIVE = "hide_stories_in_archive";
    private static final String KEY_DISABLE_UNARCHIVE_SWIPE = "disable_unarchive_swipe";
    private static final String KEY_ARCHIVE_ON_PULL = "archive_on_pull";
    private static final String KEY_DISABLE_RECENT_FILES = "disable_recent_files";
    private static final String KEY_HIDE_SAVED_TAGS = "hide_saved_tags";
    private static final String KEY_SKIP_OWN_VOICE_AUTOPLAY = "skip_own_voice_autoplay";
    private static final String KEY_DISABLE_WEBAPP_FULLSCREEN = "disable_webapp_fullscreen";
    private static final String KEY_DISABLE_LAUNCH_ANIMATION = "disable_launch_animation";
    private static final String KEY_LAUNCH_ANIMATION_DURATION = "launch_animation_duration";
    private static final String KEY_SHARE_WITHOUT_SOUND = "share_without_sound";
    private static final String KEY_SHOW_VOICE_FILE_SIZE = "show_voice_file_size";
    private static final String KEY_OPEN_LINKS_EXTERNAL = "open_links_external_browser";
    private static final String KEY_STRIP_BOT_LINK_PARAMS = "strip_bot_link_params";
    private static final String KEY_RECENT_ONLINE_DOTS = "recent_online_dots";
    private static final String KEY_SKIP_BOT_SHARE_POPUP = "skip_bot_share_popup";
    private static final String KEY_QUICK_REPEAT = "quick_repeat";
    private static final String KEY_DISABLE_QUICK_REACTION = "disable_quick_reaction";
    private static final String KEY_MULTI_FORWARD = "multi_forward";
    private static final String KEY_DISABLE_DIALOG_THUMBNAILS = "disable_dialog_thumbnails";
    private static final String KEY_HIDE_KEYBOARD_ON_SCROLL = "hide_keyboard_on_scroll";
    private static final String KEY_DISABLE_VIBRATION = "disable_vibration";
    private static final String KEY_DISABLE_PROXIMITY_SENSOR = "disable_proximity_sensor";
    private static final String KEY_GIF_PLAYBACK_CONTROL = "gif_playback_control";
    private static final String KEY_OPEN_LINKS_WITHOUT_CONFIRM = "open_links_without_confirm";
    private static final String KEY_REVEAL_SPOILERS_IMMEDIATELY = "reveal_spoilers_immediately";
    private static final String KEY_SHOW_ID_AND_DC_IN_PROFILE = "show_id_and_dc_in_profile";
    private static final String KEY_IGNORE_MUTED_CHATS_IN_FOLDER_COUNTERS = "ignore_muted_chats_in_folder_counters";
    private static final String KEY_DISABLE_SWIPE_TO_NEXT_CHANNEL = "disable_swipe_to_next_channel";
    private static final String KEY_SHOW_FORWARD_DATE = "show_forward_date";
    private static final String KEY_SEND_LINKS_WITHOUT_PREVIEW = "send_links_without_preview";
    private static final String KEY_DISABLE_PREMIUM_STICKERS_ANIMATION = "disable_premium_stickers_animation";
    private static final String KEY_HIDE_PHONE_NUMBER = "hide_phone_number";
    private static final String KEY_DISABLE_MIC_CAMERA_SWITCH = "disable_mic_camera_switch";
    private static final String KEY_ANONYMIZE_FILENAMES = "anonymize_filenames";
    private static final String KEY_DISABLE_REACTIONS_ANIMATION = "disable_reactions_animation";
    private static final String KEY_PHOTO_VIEWER_AUTO_ROTATE = "photo_viewer_auto_rotate";
    private static final String KEY_DISABLE_FLOATING_DATE_ON_SCROLL = "disable_floating_date_on_scroll";
    private static final String KEY_DISABLE_SWIPE_BACK_IN_CHAT = "disable_swipe_back_in_chat";
    private static final String KEY_USE_SYSTEM_FONT = "use_system_font";
    private static final String KEY_HIDE_CAMERA_IN_ATTACH = "hide_camera_in_attach";
    private static final String KEY_DISABLE_GREETING_STICKER = "disable_greeting_sticker";
    private static final String KEY_HIDE_SEND_GIFT_BUTTON = "hide_send_gift_button";
    private static final String KEY_DISABLE_NEXT_VOICE_AUTOPLAY = "disable_next_voice_autoplay";
    private static final String KEY_HIDE_SIMILAR_CHANNELS = "hide_similar_channels";
    private static final String KEY_GO_TO_FIRST_MESSAGE = "go_to_first_message";
    private static final String KEY_STRIP_EXIF_ON_SEND = "strip_exif_on_send";
    private static final String KEY_TAB_STYLE = "tab_style";
    private static final String KEY_MESSAGE_FILTERS = "message_filters";
    private static final String KEY_TG_WS_PROXY_ENABLED = "tg_ws_proxy_enabled";
    private static final String KEY_TG_WS_PROXY_PORT = "tg_ws_proxy_port";
    private static final String KEY_TG_WS_DC_MAP = "tg_ws_dc_map";
    private static final String KEY_TG_WS_STOP_IN_BG = "tg_ws_stop_in_bg_v2";
    private static final String KEY_CF_PROXY_ENABLED = "cf_proxy_enabled";
    private static final String KEY_CF_PROXY_CUSTOM_DOMAIN = "cf_proxy_custom_domain";
    private static final String KEY_CF_PROXY_DOMAIN = "cf_proxy_domain";
    private static final String KEY_CF_WORKER_ENABLED = "cf_worker_enabled";
    private static final String KEY_CF_WORKER_DOMAINS = "cf_worker_domains";
    private static final String KEY_EMERGENCY_PROXY = "emergency_proxy";
    private static final String KEY_VOICE_FILTER_MODE = "voice_filter_mode";
    private static final String KEY_VOICE_TRANSCRIBE_MODE = "voice_transcribe_mode";
    private static final String KEY_STT_API_URL = "stt_api_url";
    private static final String KEY_STT_API_KEY = "stt_api_key";
    private static final String KEY_STT_MODEL = "stt_model";
    private static final String KEY_TRANSLATE_PROVIDER = "translate_provider";
    private static final String KEY_TRANSLATE_TARGET_LANG = "translate_target_lang";
    private static final String KEY_TRANSLATE_API_URL = "translate_api_url";
    private static final String KEY_TRANSLATE_API_KEY = "translate_api_key";
    private static final String KEY_TRANSLATE_MODEL = "translate_model";
    private static final String KEY_TRANSLATE_PROMPT = "translate_prompt";
    private static final String KEY_LOCK_ARCHIVE = "lock_archive";
    private static final String KEY_FLAT_DESIGN = "flat_design";
    private static final String KEY_SYNC_TAGS = "sync_tags";
    private static final String KEY_SYNC_KEEP = "sync_keep";
    private static final String KEY_SYNC_SETTINGS = "sync_settings";
    private static final String KEY_SYNC_APPEARANCE = "sync_appearance";
    private static final String KEY_SYNC_INTERVAL_MIN = "sync_interval_min";
    private static final String KEY_DELETEDGHOSTICON = "deleted_ghost_icon";
    private static final String KEY_UNLIMITEDLOCALFOLDERS = "unlimited_local_folders";
    private static final String KEY_TRACKLASTSEENLOCALLY = "track_last_seen_locally";
    private static final String KEY_DISABLECLOUDDRAFTS = "disable_cloud_drafts";
    private static final String KEY_OPENASJSON = "open_as_json";
    private static final String KEY_HIDEONLINECOUNTER = "hide_online_counter";
    private static final String KEY_HIDEBLOCKEDMESSAGES = "hide_blocked_messages";
    private static final String KEY_SHOWOWNAVATARINGROUPS = "show_own_avatar_in_groups";
    private static final String KEY_AUTOARCHIVENONCONTACTS = "auto_archive_non_contacts";
    private static final String KEY_SENDWITHOUTFORMATTING = "send_without_formatting";
    private static final String KEY_PANGUONSEND = "pangu_on_send";
    private static final String KEY_PANGUONRECEIVE = "pangu_on_receive";
    private static final String KEY_ZALGO_FILTER = "zalgo_filter";
    private static final String KEY_BLOCKBOTWEBAPPS = "block_bot_web_apps";
    private static final String KEY_BLOCKBOTHTMLWIDGETS = "block_bot_html_widgets";
    private static final String KEY_DISABLE_LIQUID_GLASS = "disable_liquid_glass";
    private static final String KEY_DISABLE_ANIMATIONS = "disable_animations";
    private static final String KEY_HIDE_BOTTOM_TAB_BAR = "hide_bottom_tab_bar";
    private static final String KEY_BOTTOM_TAB_ORDER = "bottom_tab_order_v2";
    private static final String KEY_HIDE_BOTTOM_TAB_NEWS = "hide_bottom_tab_news";
    private static final String KEY_HIDE_BOTTOM_TAB_CONTACTS = "hide_bottom_tab_contacts";
    private static final String KEY_HIDE_BOTTOM_TAB_SETTINGS = "hide_bottom_tab_settings";
    private static final String KEY_HIDE_BOTTOM_TAB_CALLS = "hide_bottom_tab_calls";
    private static final String KEY_HIDE_BOTTOM_TAB_PROFILE = "hide_bottom_tab_profile";
    private static final String KEY_HIDDEN_FOLDER_TAB_IDS = "hidden_folder_tab_ids";

    // State
    public static boolean showSecondsInMessages = false;
    public static boolean confirmSendMediaMessages = false;
    public static boolean isScreenshotMode = false;
    public static boolean saveDeletedMessages = true;
    public static boolean saveEditedMessages = true;
    public static boolean localPremium = true;
    public static boolean tosWarningAcknowledged = false;
    public static long settingsUpdatedAt = 0L;
    public static String customDialogsTitle = "";
    public static boolean ghostReadMessages = false;
    public static boolean ghostReadStories = false;
    public static boolean ghostTyping = false;
    public static boolean ghostOnline = false;
    public static boolean ghostReadOnReply = false;
    public static boolean ghostUsers = true;
    public static boolean ghostGroups = true;
    public static boolean ghostChannels = true;
    public static volatile boolean ghostReadBypassed = false;
    public static boolean adblockEnabled = true;
    public static Set<Long> adblockWhitelist = new HashSet<>();
    public static boolean separateNetworkProxies = true;
    public static boolean proxyAutoSwitch = true;
    public static float stickerScale = 1.0f;
    public static float gifScale = 1.0f;
    public static boolean showPollVotesAlways = false;
    public static boolean showForwardsCount = false;
    public static boolean hidePremium = false;
    public static boolean hidePremiumStar = false;
    public static boolean disableVideoAvatars = false;
    public static int avatarCorners = 100;
    public static boolean disableProfileAvatarBlur = false;
    public static boolean doNotSharePhoneNumber = false;
    public static boolean disableProxyWhenVpn = false;
    public static boolean animatePremiumAvatars = true;
    public static boolean disableGooeyAvatarAnimation = false;
    public static boolean summarizeButtonEnabled = true;
    public static boolean customTitleUserName = false;
    public static boolean useSystemFontInTitle = false;
    public static boolean alwaysShowDownloadIcon = false;
    public static boolean newYearHat = false;
    public static boolean disableHeaderShadow = false;
    public static int headerDecoration = 0;
    public static int defaultVideoQuality = 0;
    public static String customDoh = "";
    public static boolean useSystemDns = false;
    public static int ipStrategy = 0;
    public static int stickerRadius = 6;
    public static int mediaRounding = 0;
    public static int mediaRadius = 12;
    public static boolean disableAiEditor = false;
    public static boolean alwaysSendVideosInHD = false;
    public static boolean hideMessageSeenTooltip = false;
    public static boolean showSmallGif = false;
    public static boolean disableGlobalSearch = false;
    public static boolean disableDialogsFloatingButton = false;
    public static boolean mediaPreview = true;
    public static boolean disableUndo = false;
    public static boolean disableNumberRounding = false;
    public static boolean disableAutoWebLogin = false;
    public static boolean disableNotificationBubbles = false;
    public static boolean disableChannelWallpapers = false;
    public static boolean allowCopyProtected = false;
    public static boolean confirmCalls = false;
    public static boolean showMessageId = false;
    public static String editedMark = "";
    public static String deletedMark = "";
    public static boolean showServiceTime = false;
    public static boolean unlimitedRecentStickers = false;
    public static boolean unlimitedFavStickers = true;
    public static boolean unlimitedSavedGifs = true;
    public static boolean hideFolderCounters = false;
    public static boolean removeMessageTail = false;
    public static boolean simpleQuotes = false;
    public static int stickerShape = 0;
    public static boolean addCommaAfterMention = false;
    public static int doubleTapAction = 0;
    public static boolean disableStories = false;
    public static boolean squareFab = false;
    public static boolean hideDividers = false;
    public static boolean hideStickerTime = false;
    public static long localEmojiStatusDocumentId = 0;
    public static boolean hideAllChatsTab = false;
    public static boolean hideContactsInDialogs = false;
    public static boolean hideSendAsButton = false;
    public static boolean hideReactions = false;
    public static boolean centerActionBarTitle = false;
    public static boolean hideActionBarStatus = false;
    public static boolean hideDialogsSearchField = false;
    public static boolean hideShareButton = false;
    public static boolean hideStoriesInArchive = false;
    public static boolean disableUnarchiveSwipe = false;
    public static boolean archiveOnPull = false;
    public static boolean disableRecentFiles = false;
    public static boolean hideSavedTags = false;
    public static boolean skipOwnVoiceOnAutoplay = false;
    public static boolean disableWebAppFullscreen = false;
    public static boolean disableLaunchAnimation = false;
    public static int launchAnimationDuration = 1000;
    public static boolean shareWithoutSound = false;
    public static boolean showVoiceFileSize = false;
    public static boolean openLinksInExternalBrowser = false;
    public static boolean stripBotLinkParams = false;
    public static boolean recentOnlineDots = false;
    public static boolean skipBotSharePopup = false;
    public static boolean quickRepeat = false;
    public static boolean disableQuickReaction = false;
    public static boolean multiForward = true;
    public static boolean disableDialogThumbnails = false;
    public static boolean hideKeyboardOnScroll = false;
    public static boolean disableVibration = false;
    public static boolean disableProximitySensor = false;
    public static boolean gifPlaybackControl = false;
    public static boolean openLinksWithoutConfirm = false;
    public static boolean revealSpoilersImmediately = false;
    public static boolean showIdAndDcInProfile = true;
    public static boolean ignoreMutedChatsInFolderCounters = false;
    public static boolean disableSwipeToNextChannel = false;
    public static boolean showForwardDate = false;
    public static boolean sendLinksWithoutPreview = false;
    public static boolean disablePremiumStickersAnimation = false;
    public static boolean hidePhoneNumber = false;
    public static boolean disableMicCameraSwitch = false;
    public static boolean anonymizeFilenames = false;
    public static boolean disableReactionsAnimation = false;
    public static boolean photoViewerAutoRotate = false;
    public static boolean disableFloatingDateOnScroll = false;
    public static boolean disableSwipeBackInChat = false;
    public static boolean useSystemFont = false;
    public static boolean hideCameraInAttach = false;
    public static boolean disableGreetingSticker = false;
    public static boolean hideSendGiftButton = false;
    public static boolean disableNextVoiceAutoplay = false;
    public static boolean hideSimilarChannels = false;
    public static boolean goToFirstMessage = true;
    public static boolean stripExifOnSend = false;
    public static int tabStyle = 0; // 0=pill, 1=rounded, 2=underline, 3=text
    public static String messageFilters = "";
    public static boolean tgWsProxyEnabled = false;
    public static int tgWsProxyPort = 1080;
    public static String tgWsDcMap = "";
    public static boolean tgWsStopInBg = true;
    public static boolean cfProxyEnabled = false;
    public static boolean cfProxyCustomDomain = false;
    public static String cfProxyDomain = "";
    public static boolean cfWorkerEnabled = false;
    public static String cfWorkerDomains = "";
    public static String emergencyProxy = "";
    public static int voiceFilterMode = 0;
    public static int voiceTranscribeMode = 0;
    public static String sttApiUrl = "https://api.groq.com/openai/v1/audio/transcriptions";
    public static String sttApiKey = "";
    public static String sttModel = "whisper-large-v3-turbo";
    public static int translateProvider = 0;
    public static String translateTargetLang = "ru";
    public static String translateApiUrl = "https://api.openai.com/v1/chat/completions";
    public static String translateApiKey = "";
    public static String translateModel = "gpt-4o-mini";
    public static String translatePrompt = "Translate the following message into {lang}. Return only the translation without explanations.";
    public static boolean lockArchive = false;
    public static boolean flatDesign = false;
    public static boolean syncTags = true;
    public static boolean syncKeep = true;
    public static boolean syncSettings = true;
    public static boolean syncAppearance = true;
    public static int syncIntervalMinutes = 60;
    public static boolean deletedGhostIcon = true;
    public static boolean unlimitedLocalFolders = true;
    public static boolean trackLastSeenLocally = false;
    public static boolean disableCloudDrafts = false;
    public static boolean openAsJson = false;
    public static boolean hideOnlineCounter = false;
    public static boolean hideBlockedMessages = false;
    public static boolean showOwnAvatarInGroups = false;
    public static boolean autoArchiveNonContacts = false;
    public static boolean sendWithoutFormatting = false;
    public static boolean panguOnSend = false;
    public static boolean panguOnReceive = false;
    public static boolean zalgoFilter = false;
    public static boolean blockBotWebApps = false;
    public static boolean blockBotHtmlWidgets = false;
    public static boolean disableLiquidGlass = false;
    public static boolean disableAnimations = false;
    public static boolean hideBottomTabBar = false;
    public static String bottomTabOrder = "news,chats,contacts,settings,calls,profile";
    public static boolean hideBottomTabNews = false;
    public static boolean hideBottomTabContacts = false;
    public static boolean hideBottomTabSettings = false;
    public static boolean hideBottomTabCalls = false;
    public static boolean hideBottomTabProfile = false;
    public static String hiddenFolderTabIds = "";
    private static String lastSyncedSettingsSnapshot = null;
    private static boolean applyingExternalSettings = false;
    private static final java.util.ArrayList<java.util.regex.Pattern> compiledMessageFilterPatterns = new java.util.ArrayList<>();
    private static final java.util.ArrayList<String> compiledMessageFilterWords = new java.util.ArrayList<>();

    private static final String[] MASKED_NAMES = {
        "Alex", "Jordan", "Taylor", "Morgan",
        "Sam", "Chris", "Pat", "Robin",
        "Casey", "Riley", "Jamie", "Avery"
    };

    private static String buildSyncSettingsSnapshot() {
        try {
            org.json.JSONObject s = exportSettingsJson();
            String[] sensitive = {
                    "sttApiKey", "translateApiKey", "sttApiUrl", "translateApiUrl",
                    "cfProxyDomain", "cfWorkerDomains", "tgWsDcMap", "emergencyProxy",
                    "cfProxyEnabled", "cfProxyCustomDomain", "cfWorkerEnabled"
            };
            for (String k : sensitive) {
                s.remove(k);
            }
            if (!syncSettings && !syncAppearance) {
                return "";
            }
            String[] appKeys = {"avatarCorners", "bubbleRadius", "activeTheme", "localEmojiStatus", "flatDesign"};
            if (!syncAppearance) {
                for (String k : appKeys) {
                    s.remove(k);
                }
            } else if (!syncSettings) {
                org.json.JSONObject appOnly = new org.json.JSONObject();
                for (String k : appKeys) {
                    if (s.has(k)) {
                        appOnly.put(k, s.opt(k));
                    }
                }
                s = appOnly;
            }
            return s.toString();
        } catch (Exception e) {
            FileLog.e(e);
            return "";
        }
    }

    private static void persistSyncSettingsSnapshot(String snapshot) {
        lastSyncedSettingsSnapshot = snapshot;
        if (ApplicationLoader.applicationContext == null) {
            return;
        }
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_SETTINGS_SNAPSHOT, snapshot).apply();
    }

    public static synchronized void loadConfig() {
        if (ApplicationLoader.applicationContext == null) {
            return;
        }
        try {
            SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            showSecondsInMessages = prefs.getBoolean(KEY_SHOW_SECONDS, false);
            confirmSendMediaMessages = prefs.getBoolean(KEY_CONFIRM_SEND_MEDIA, false);
            isScreenshotMode = prefs.getBoolean(KEY_SCREENSHOT_MODE, false);
            adblockEnabled = prefs.getBoolean(KEY_ADBLOCK_ENABLED, true);
            separateNetworkProxies = prefs.getBoolean(KEY_SEPARATE_NETWORK_PROXIES, true);
            proxyAutoSwitch = prefs.getBoolean(KEY_PROXY_AUTO_SWITCH, true);
            stickerScale = prefs.getFloat(KEY_STICKER_SCALE, 1.0f);
            gifScale = prefs.getFloat(KEY_GIF_SCALE, 1.0f);
            showPollVotesAlways = prefs.getBoolean(KEY_SHOW_POLL_VOTES, false);
            showForwardsCount = prefs.getBoolean(KEY_SHOW_FORWARDS_COUNT, false);
            hidePremium = prefs.getBoolean(KEY_HIDE_PREMIUM, false);
            hidePremiumStar = prefs.getBoolean(KEY_HIDE_PREMIUM_STAR, false);
            disableVideoAvatars = prefs.getBoolean(KEY_DISABLE_VIDEO_AVATARS, false);
            avatarCorners = prefs.getInt(KEY_AVATAR_CORNERS, 100);
            disableProfileAvatarBlur = prefs.getBoolean(KEY_DISABLE_PROFILE_AVATAR_BLUR, false);
            doNotSharePhoneNumber = prefs.getBoolean(KEY_DO_NOT_SHARE_PHONE, false);
            disableProxyWhenVpn = prefs.getBoolean(KEY_DISABLE_PROXY_WHEN_VPN, false);
            animatePremiumAvatars = prefs.getBoolean(KEY_ANIMATE_PREMIUM_AVATARS, true);
            disableGooeyAvatarAnimation = prefs.getBoolean(KEY_DISABLE_GOOEY_AVATAR_ANIMATION, false);
            summarizeButtonEnabled = prefs.getBoolean(KEY_SUMMARIZE_BUTTON, true);
            customTitleUserName = prefs.getBoolean(KEY_CUSTOM_TITLE_USER_NAME, false);
            useSystemFontInTitle = prefs.getBoolean(KEY_USE_SYSTEM_FONT_IN_TITLE, false);
            alwaysShowDownloadIcon = prefs.getBoolean(KEY_ALWAYS_SHOW_DOWNLOAD_ICON, false);
            newYearHat = prefs.getBoolean(KEY_NEW_YEAR_HAT, false);
            disableHeaderShadow = prefs.getBoolean(KEY_DISABLE_HEADER_SHADOW, false);
            headerDecoration = prefs.getInt(KEY_HEADER_DECORATION, 0);
            defaultVideoQuality = prefs.getInt(KEY_DEFAULT_VIDEO_QUALITY, 0);
            customDoh = prefs.getString(KEY_CUSTOM_DOH, "");
            useSystemDns = prefs.getBoolean(KEY_USE_SYSTEM_DNS, false);
            ipStrategy = prefs.getInt(KEY_IP_STRATEGY, 0);
            stickerRadius = prefs.getInt(KEY_STICKER_RADIUS, 6);
            mediaRounding = prefs.getInt(KEY_MEDIA_ROUNDING, 0);
            mediaRadius = prefs.getInt(KEY_MEDIA_RADIUS, 12);
            disableAiEditor = prefs.getBoolean(KEY_DISABLE_AI_EDITOR, false);
            alwaysSendVideosInHD = prefs.getBoolean(KEY_ALWAYS_SEND_VIDEOS_HD, false);
            hideMessageSeenTooltip = prefs.getBoolean(KEY_HIDE_SEEN_TOOLTIP, false);
            showSmallGif = prefs.getBoolean(KEY_SHOW_SMALL_GIF, false);
            disableGlobalSearch = prefs.getBoolean(KEY_DISABLE_GLOBAL_SEARCH, false);
            disableDialogsFloatingButton = prefs.getBoolean(KEY_DISABLE_DIALOGS_FLOATING, false);
            mediaPreview = prefs.getBoolean(KEY_MEDIA_PREVIEW, true);
            disableUndo = prefs.getBoolean(KEY_DISABLE_UNDO, false);
            disableNumberRounding = prefs.getBoolean(KEY_DISABLE_NUMBER_ROUNDING, false);
            disableAutoWebLogin = prefs.getBoolean(KEY_DISABLE_AUTO_WEB_LOGIN, false);
            disableNotificationBubbles = prefs.getBoolean(KEY_DISABLE_NOTIFICATION_BUBBLES, false);
            if (customDoh == null) customDoh = "";
            disableChannelWallpapers = prefs.getBoolean(KEY_DISABLE_CHANNEL_WALLPAPERS, false);
            allowCopyProtected = prefs.getBoolean(KEY_ALLOW_COPY_PROTECTED, false);
            confirmCalls = prefs.getBoolean(KEY_CONFIRM_CALLS, false);
            saveDeletedMessages = prefs.getBoolean(KEY_SAVE_DELETED_MESSAGES, true);
            saveEditedMessages = prefs.getBoolean(KEY_SAVE_EDITED_MESSAGES, true);
            localPremium = prefs.getBoolean(KEY_LOCAL_PREMIUM, true);
            tosWarningAcknowledged = prefs.getBoolean(KEY_TOS_WARNING_ACKNOWLEDGED, false);
            settingsUpdatedAt = prefs.getLong(KEY_SETTINGS_TS, 0L);
            customDialogsTitle = prefs.getString(KEY_CUSTOM_TITLE, "NovaGram");
            if (customDialogsTitle == null) {
                customDialogsTitle = "NovaGram";
            }
            ghostReadMessages = prefs.getBoolean(KEY_GHOST_READ, false);
            ghostReadStories = prefs.getBoolean(KEY_GHOST_STORIES, false);
            ghostTyping = prefs.getBoolean(KEY_GHOST_TYPING, false);
            ghostOnline = prefs.getBoolean(KEY_GHOST_ONLINE, false);
            ghostReadOnReply = prefs.getBoolean(KEY_GHOST_READ_ON_REPLY, false);
            ghostUsers = prefs.getBoolean(KEY_GHOST_USERS, true);
            ghostGroups = prefs.getBoolean(KEY_GHOST_GROUPS, true);
            ghostChannels = prefs.getBoolean(KEY_GHOST_CHANNELS, true);
            showMessageId = prefs.getBoolean(KEY_SHOW_MESSAGE_ID, false);
            editedMark = prefs.getString(KEY_EDITED_MARK, "");
            deletedMark = prefs.getString(KEY_DELETED_MARK, "");
            showServiceTime = prefs.getBoolean(KEY_SHOW_SERVICE_TIME, false);
            unlimitedRecentStickers = prefs.getBoolean(KEY_UNLIMITED_RECENT_STICKERS, false);
            unlimitedFavStickers = prefs.getBoolean(KEY_UNLIMITED_FAV_STICKERS, true);
            unlimitedSavedGifs = prefs.getBoolean(KEY_UNLIMITED_SAVED_GIFS, true);
            hideFolderCounters = prefs.getBoolean(KEY_HIDE_FOLDER_COUNTERS, false);
            removeMessageTail = prefs.getBoolean(KEY_REMOVE_MESSAGE_TAIL, false);
            simpleQuotes = prefs.getBoolean(KEY_SIMPLE_QUOTES, false);
            stickerShape = prefs.getInt(KEY_STICKER_SHAPE, 0);
            addCommaAfterMention = prefs.getBoolean(KEY_ADD_COMMA_AFTER_MENTION, false);
            doubleTapAction = prefs.getInt(KEY_DOUBLE_TAP_ACTION, 0);
            disableStories = prefs.getBoolean(KEY_DISABLE_STORIES, false);
            squareFab = prefs.getBoolean(KEY_SQUARE_FAB, false);
            hideDividers = prefs.getBoolean(KEY_HIDE_DIVIDERS, false);
            hideStickerTime = prefs.getBoolean(KEY_HIDE_STICKER_TIME, false);
            localEmojiStatusDocumentId = prefs.getLong(KEY_LOCAL_EMOJI_STATUS, 0);
            hideAllChatsTab = prefs.getBoolean(KEY_HIDE_ALL_CHATS_TAB, false);
            hideContactsInDialogs = prefs.getBoolean(KEY_HIDE_CONTACTS_IN_DIALOGS, false);
            hideSendAsButton = prefs.getBoolean(KEY_HIDE_SEND_AS, false);
            hideReactions = prefs.getBoolean(KEY_HIDE_REACTIONS, false);
            centerActionBarTitle = prefs.getBoolean(KEY_CENTER_ACTION_BAR_TITLE, false);
            hideActionBarStatus = prefs.getBoolean(KEY_HIDE_ACTION_BAR_STATUS, false);
            hideDialogsSearchField = prefs.getBoolean(KEY_HIDE_DIALOGS_SEARCH_FIELD, false);
            hideShareButton = prefs.getBoolean(KEY_HIDE_SHARE_BUTTON, false);
            hideStoriesInArchive = prefs.getBoolean(KEY_HIDE_STORIES_IN_ARCHIVE, false);
            disableUnarchiveSwipe = prefs.getBoolean(KEY_DISABLE_UNARCHIVE_SWIPE, false);
            archiveOnPull = prefs.getBoolean(KEY_ARCHIVE_ON_PULL, false);
            disableRecentFiles = prefs.getBoolean(KEY_DISABLE_RECENT_FILES, false);
            hideSavedTags = prefs.getBoolean(KEY_HIDE_SAVED_TAGS, false);
            skipOwnVoiceOnAutoplay = prefs.getBoolean(KEY_SKIP_OWN_VOICE_AUTOPLAY, false);
            disableWebAppFullscreen = prefs.getBoolean(KEY_DISABLE_WEBAPP_FULLSCREEN, false);
            disableLaunchAnimation = prefs.getBoolean(KEY_DISABLE_LAUNCH_ANIMATION, false);
            launchAnimationDuration = prefs.getInt(KEY_LAUNCH_ANIMATION_DURATION, 1000);
            shareWithoutSound = prefs.getBoolean(KEY_SHARE_WITHOUT_SOUND, false);
            showVoiceFileSize = prefs.getBoolean(KEY_SHOW_VOICE_FILE_SIZE, false);
            openLinksInExternalBrowser = prefs.getBoolean(KEY_OPEN_LINKS_EXTERNAL, false);
            stripBotLinkParams = prefs.getBoolean(KEY_STRIP_BOT_LINK_PARAMS, false);
            recentOnlineDots = prefs.getBoolean(KEY_RECENT_ONLINE_DOTS, false);
            skipBotSharePopup = prefs.getBoolean(KEY_SKIP_BOT_SHARE_POPUP, false);
            quickRepeat = prefs.getBoolean(KEY_QUICK_REPEAT, false);
            disableQuickReaction = prefs.getBoolean(KEY_DISABLE_QUICK_REACTION, false);
            multiForward = prefs.getBoolean(KEY_MULTI_FORWARD, true);
            disableDialogThumbnails = prefs.getBoolean(KEY_DISABLE_DIALOG_THUMBNAILS, false);
            hideKeyboardOnScroll = prefs.getBoolean(KEY_HIDE_KEYBOARD_ON_SCROLL, false);
            disableVibration = prefs.getBoolean(KEY_DISABLE_VIBRATION, false);
            disableProximitySensor = prefs.getBoolean(KEY_DISABLE_PROXIMITY_SENSOR, false);
            gifPlaybackControl = prefs.getBoolean(KEY_GIF_PLAYBACK_CONTROL, false);
            openLinksWithoutConfirm = prefs.getBoolean(KEY_OPEN_LINKS_WITHOUT_CONFIRM, false);
            revealSpoilersImmediately = prefs.getBoolean(KEY_REVEAL_SPOILERS_IMMEDIATELY, false);
            showIdAndDcInProfile = prefs.getBoolean(KEY_SHOW_ID_AND_DC_IN_PROFILE, true);
            ignoreMutedChatsInFolderCounters = prefs.getBoolean(KEY_IGNORE_MUTED_CHATS_IN_FOLDER_COUNTERS, false);
            disableSwipeToNextChannel = prefs.getBoolean(KEY_DISABLE_SWIPE_TO_NEXT_CHANNEL, false);
            showForwardDate = prefs.getBoolean(KEY_SHOW_FORWARD_DATE, false);
            sendLinksWithoutPreview = prefs.getBoolean(KEY_SEND_LINKS_WITHOUT_PREVIEW, false);
            disablePremiumStickersAnimation = prefs.getBoolean(KEY_DISABLE_PREMIUM_STICKERS_ANIMATION, false);
            hidePhoneNumber = prefs.getBoolean(KEY_HIDE_PHONE_NUMBER, false);
            disableMicCameraSwitch = prefs.getBoolean(KEY_DISABLE_MIC_CAMERA_SWITCH, false);
            anonymizeFilenames = prefs.getBoolean(KEY_ANONYMIZE_FILENAMES, false);
            disableReactionsAnimation = prefs.getBoolean(KEY_DISABLE_REACTIONS_ANIMATION, false);
            photoViewerAutoRotate = prefs.getBoolean(KEY_PHOTO_VIEWER_AUTO_ROTATE, false);
            disableFloatingDateOnScroll = prefs.getBoolean(KEY_DISABLE_FLOATING_DATE_ON_SCROLL, false);
            disableSwipeBackInChat = prefs.getBoolean(KEY_DISABLE_SWIPE_BACK_IN_CHAT, false);
            useSystemFont = prefs.getBoolean(KEY_USE_SYSTEM_FONT, false);
            hideCameraInAttach = prefs.getBoolean(KEY_HIDE_CAMERA_IN_ATTACH, false);
            disableGreetingSticker = prefs.getBoolean(KEY_DISABLE_GREETING_STICKER, false);
            hideSendGiftButton = prefs.getBoolean(KEY_HIDE_SEND_GIFT_BUTTON, false);
            disableNextVoiceAutoplay = prefs.getBoolean(KEY_DISABLE_NEXT_VOICE_AUTOPLAY, false);
            hideSimilarChannels = prefs.getBoolean(KEY_HIDE_SIMILAR_CHANNELS, false);
            goToFirstMessage = prefs.getBoolean(KEY_GO_TO_FIRST_MESSAGE, true);
            stripExifOnSend = prefs.getBoolean(KEY_STRIP_EXIF_ON_SEND, false);
            tabStyle = prefs.getInt(KEY_TAB_STYLE, 0);
            messageFilters = prefs.getString(KEY_MESSAGE_FILTERS, "");
            if (messageFilters == null) messageFilters = "";
            rebuildMessageFilters();
            tgWsProxyEnabled = prefs.getBoolean(KEY_TG_WS_PROXY_ENABLED, false);
            tgWsProxyPort = prefs.getInt(KEY_TG_WS_PROXY_PORT, 1080);
            tgWsDcMap = prefs.getString(KEY_TG_WS_DC_MAP, "");
            if (tgWsDcMap == null) tgWsDcMap = "";
            tgWsStopInBg = prefs.getBoolean(KEY_TG_WS_STOP_IN_BG, true);
            cfProxyEnabled = prefs.getBoolean(KEY_CF_PROXY_ENABLED, false);
            cfProxyCustomDomain = prefs.getBoolean(KEY_CF_PROXY_CUSTOM_DOMAIN, false);
            cfProxyDomain = prefs.getString(KEY_CF_PROXY_DOMAIN, "");
            if (cfProxyDomain == null) cfProxyDomain = "";
            cfWorkerEnabled = prefs.getBoolean(KEY_CF_WORKER_ENABLED, false);
            cfWorkerDomains = prefs.getString(KEY_CF_WORKER_DOMAINS, "");
            if (cfWorkerDomains == null) cfWorkerDomains = "";
            emergencyProxy = prefs.getString(KEY_EMERGENCY_PROXY, "");
            if (emergencyProxy == null) emergencyProxy = "";
            voiceFilterMode = Math.max(0, Math.min(NovagramVoiceFilter.MODE_COUNT - 1, prefs.getInt(KEY_VOICE_FILTER_MODE, 0)));
            NovagramVoiceFilter.activeMode = voiceFilterMode;
            voiceTranscribeMode = (prefs.getInt(KEY_VOICE_TRANSCRIBE_MODE, 0) == 2) ? 2 : 0;
            sttApiUrl = prefs.getString(KEY_STT_API_URL, "https://api.groq.com/openai/v1/audio/transcriptions");
            sttApiKey = prefs.getString(KEY_STT_API_KEY, "");
            sttModel = prefs.getString(KEY_STT_MODEL, "whisper-large-v3-turbo");
            if (sttApiUrl == null) sttApiUrl = "https://api.groq.com/openai/v1/audio/transcriptions";
            if (sttApiKey == null) sttApiKey = "";
            if (sttModel == null) sttModel = "whisper-large-v3-turbo";
            translateProvider = prefs.getInt(KEY_TRANSLATE_PROVIDER, 0);
            translateTargetLang = prefs.getString(KEY_TRANSLATE_TARGET_LANG, "ru");
            translateApiUrl = prefs.getString(KEY_TRANSLATE_API_URL, "https://api.openai.com/v1/chat/completions");
            translateApiKey = prefs.getString(KEY_TRANSLATE_API_KEY, "");
            translateModel = prefs.getString(KEY_TRANSLATE_MODEL, "gpt-4o-mini");
            translatePrompt = prefs.getString(KEY_TRANSLATE_PROMPT, "Translate the following message into {lang}. Return only the translation without explanations.");
            if (translateTargetLang == null) translateTargetLang = "ru";
            if (translateApiUrl == null) translateApiUrl = "https://api.openai.com/v1/chat/completions";
            if (translateApiKey == null) translateApiKey = "";
            if (translateModel == null) translateModel = "gpt-4o-mini";
            if (translatePrompt == null) translatePrompt = "Translate the following message into {lang}. Return only the translation without explanations.";
            lockArchive = prefs.getBoolean(KEY_LOCK_ARCHIVE, false);
            flatDesign = prefs.getBoolean(KEY_FLAT_DESIGN, false);
            syncTags = prefs.getBoolean(KEY_SYNC_TAGS, true);
            syncKeep = prefs.getBoolean(KEY_SYNC_KEEP, true);
            syncSettings = prefs.getBoolean(KEY_SYNC_SETTINGS, true);
            syncAppearance = prefs.getBoolean(KEY_SYNC_APPEARANCE, true);
            syncIntervalMinutes = prefs.getInt(KEY_SYNC_INTERVAL_MIN, 60);
            deletedGhostIcon = prefs.getBoolean(KEY_DELETEDGHOSTICON, true);
            unlimitedLocalFolders = prefs.getBoolean(KEY_UNLIMITEDLOCALFOLDERS, true);
            trackLastSeenLocally = prefs.getBoolean(KEY_TRACKLASTSEENLOCALLY, false);
            disableCloudDrafts = prefs.getBoolean(KEY_DISABLECLOUDDRAFTS, false);
            openAsJson = prefs.getBoolean(KEY_OPENASJSON, false);
            hideOnlineCounter = prefs.getBoolean(KEY_HIDEONLINECOUNTER, false);
            hideBlockedMessages = prefs.getBoolean(KEY_HIDEBLOCKEDMESSAGES, false);
            showOwnAvatarInGroups = prefs.getBoolean(KEY_SHOWOWNAVATARINGROUPS, false);
            autoArchiveNonContacts = prefs.getBoolean(KEY_AUTOARCHIVENONCONTACTS, false);
            sendWithoutFormatting = prefs.getBoolean(KEY_SENDWITHOUTFORMATTING, false);
            panguOnSend = prefs.getBoolean(KEY_PANGUONSEND, false);
            panguOnReceive = prefs.getBoolean(KEY_PANGUONRECEIVE, false);
            zalgoFilter = prefs.getBoolean(KEY_ZALGO_FILTER, false);
            blockBotWebApps = prefs.getBoolean(KEY_BLOCKBOTWEBAPPS, false);
            blockBotHtmlWidgets = prefs.getBoolean(KEY_BLOCKBOTHTMLWIDGETS, false);
            disableLiquidGlass = prefs.getBoolean(KEY_DISABLE_LIQUID_GLASS, false);
            disableAnimations = prefs.getBoolean(KEY_DISABLE_ANIMATIONS, false);
            hideBottomTabBar = prefs.getBoolean(KEY_HIDE_BOTTOM_TAB_BAR, false);
            bottomTabOrder = prefs.getString(KEY_BOTTOM_TAB_ORDER, "news,chats,contacts,settings,calls,profile");
            if (bottomTabOrder == null) bottomTabOrder = "news,chats,contacts,settings,calls,profile";
            hideBottomTabNews = prefs.getBoolean(KEY_HIDE_BOTTOM_TAB_NEWS, false);
            hideBottomTabContacts = prefs.getBoolean(KEY_HIDE_BOTTOM_TAB_CONTACTS, false);
            hideBottomTabSettings = prefs.getBoolean(KEY_HIDE_BOTTOM_TAB_SETTINGS, false);
            hideBottomTabCalls = prefs.getBoolean(KEY_HIDE_BOTTOM_TAB_CALLS, false);
            hideBottomTabProfile = prefs.getBoolean(KEY_HIDE_BOTTOM_TAB_PROFILE, false);
            hiddenFolderTabIds = prefs.getString(KEY_HIDDEN_FOLDER_TAB_IDS, "");
            if (hiddenFolderTabIds == null) hiddenFolderTabIds = "";
            if (disableAnimations) {
                disableGooeyAvatarAnimation = true;
                disableLaunchAnimation = true;
                disablePremiumStickersAnimation = true;
                disableReactionsAnimation = true;
            }
            if (editedMark == null) editedMark = "";
            if (deletedMark == null) deletedMark = "";

            Set<String> wl = prefs.getStringSet(KEY_ADBLOCK_WHITELIST, null);
            adblockWhitelist.clear();
            if (wl != null) {
                for (String s : wl) {
                    try {
                        adblockWhitelist.add(Long.parseLong(s));
                    } catch (Exception ignored) {
                    }
                }
            }
            lastSyncedSettingsSnapshot = prefs.getString(KEY_SETTINGS_SNAPSHOT, null);
            if (lastSyncedSettingsSnapshot == null) {
                lastSyncedSettingsSnapshot = buildSyncSettingsSnapshot();
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static synchronized void saveConfig() {
        if (ApplicationLoader.applicationContext == null) {
            return;
        }
        try {
            SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            editor.putBoolean(KEY_SHOW_SECONDS, showSecondsInMessages);
            editor.putBoolean(KEY_CONFIRM_SEND_MEDIA, confirmSendMediaMessages);
            editor.putBoolean(KEY_SCREENSHOT_MODE, isScreenshotMode);
            editor.putBoolean(KEY_ADBLOCK_ENABLED, adblockEnabled);
            editor.putBoolean(KEY_SEPARATE_NETWORK_PROXIES, separateNetworkProxies);
            editor.putBoolean(KEY_PROXY_AUTO_SWITCH, proxyAutoSwitch);
            editor.putFloat(KEY_STICKER_SCALE, stickerScale);
            editor.putFloat(KEY_GIF_SCALE, gifScale);
            editor.putBoolean(KEY_SHOW_POLL_VOTES, showPollVotesAlways);
            editor.putBoolean(KEY_SHOW_FORWARDS_COUNT, showForwardsCount);
            editor.putBoolean(KEY_HIDE_PREMIUM, hidePremium);
            editor.putBoolean(KEY_HIDE_PREMIUM_STAR, hidePremiumStar);
            editor.putBoolean(KEY_DISABLE_VIDEO_AVATARS, disableVideoAvatars);
            editor.putInt(KEY_AVATAR_CORNERS, avatarCorners);
            editor.putBoolean(KEY_DISABLE_PROFILE_AVATAR_BLUR, disableProfileAvatarBlur);
            editor.putBoolean(KEY_DO_NOT_SHARE_PHONE, doNotSharePhoneNumber);
            editor.putBoolean(KEY_DISABLE_PROXY_WHEN_VPN, disableProxyWhenVpn);
            editor.putBoolean(KEY_ANIMATE_PREMIUM_AVATARS, animatePremiumAvatars);
            editor.putBoolean(KEY_DISABLE_GOOEY_AVATAR_ANIMATION, disableGooeyAvatarAnimation);
            editor.putBoolean(KEY_SUMMARIZE_BUTTON, summarizeButtonEnabled);
            editor.putBoolean(KEY_CUSTOM_TITLE_USER_NAME, customTitleUserName);
            editor.putBoolean(KEY_USE_SYSTEM_FONT_IN_TITLE, useSystemFontInTitle);
            editor.putBoolean(KEY_ALWAYS_SHOW_DOWNLOAD_ICON, alwaysShowDownloadIcon);
            editor.putBoolean(KEY_NEW_YEAR_HAT, newYearHat);
            editor.putBoolean(KEY_DISABLE_HEADER_SHADOW, disableHeaderShadow);
            editor.putInt(KEY_HEADER_DECORATION, headerDecoration);
            editor.putInt(KEY_DEFAULT_VIDEO_QUALITY, defaultVideoQuality);
            editor.putString(KEY_CUSTOM_DOH, customDoh != null ? customDoh : "");
            editor.putBoolean(KEY_USE_SYSTEM_DNS, useSystemDns);
            editor.putInt(KEY_IP_STRATEGY, ipStrategy);
            editor.putInt(KEY_STICKER_RADIUS, stickerRadius);
            editor.putInt(KEY_MEDIA_ROUNDING, mediaRounding);
            editor.putInt(KEY_MEDIA_RADIUS, mediaRadius);
            editor.putBoolean(KEY_DISABLE_AI_EDITOR, disableAiEditor);
            editor.putBoolean(KEY_ALWAYS_SEND_VIDEOS_HD, alwaysSendVideosInHD);
            editor.putBoolean(KEY_HIDE_SEEN_TOOLTIP, hideMessageSeenTooltip);
            editor.putBoolean(KEY_SHOW_SMALL_GIF, showSmallGif);
            editor.putBoolean(KEY_DISABLE_GLOBAL_SEARCH, disableGlobalSearch);
            editor.putBoolean(KEY_DISABLE_DIALOGS_FLOATING, disableDialogsFloatingButton);
            editor.putBoolean(KEY_MEDIA_PREVIEW, mediaPreview);
            editor.putBoolean(KEY_DISABLE_UNDO, disableUndo);
            editor.putBoolean(KEY_DISABLE_NUMBER_ROUNDING, disableNumberRounding);
            editor.putBoolean(KEY_DISABLE_AUTO_WEB_LOGIN, disableAutoWebLogin);
            editor.putBoolean(KEY_DISABLE_NOTIFICATION_BUBBLES, disableNotificationBubbles);
            editor.putBoolean(KEY_DISABLE_CHANNEL_WALLPAPERS, disableChannelWallpapers);
            editor.putBoolean(KEY_ALLOW_COPY_PROTECTED, allowCopyProtected);
            editor.putBoolean(KEY_CONFIRM_CALLS, confirmCalls);
            editor.putBoolean(KEY_SAVE_DELETED_MESSAGES, saveDeletedMessages);
            editor.putBoolean(KEY_SAVE_EDITED_MESSAGES, saveEditedMessages);
            editor.putBoolean(KEY_LOCAL_PREMIUM, localPremium);
            editor.putBoolean(KEY_TOS_WARNING_ACKNOWLEDGED, tosWarningAcknowledged);
            editor.putString(KEY_CUSTOM_TITLE, customDialogsTitle != null ? customDialogsTitle : "");
            editor.putBoolean(KEY_GHOST_READ, ghostReadMessages);
            editor.putBoolean(KEY_GHOST_STORIES, ghostReadStories);
            editor.putBoolean(KEY_GHOST_TYPING, ghostTyping);
            editor.putBoolean(KEY_GHOST_ONLINE, ghostOnline);
            editor.putBoolean(KEY_GHOST_READ_ON_REPLY, ghostReadOnReply);
            editor.putBoolean(KEY_GHOST_USERS, ghostUsers);
            editor.putBoolean(KEY_GHOST_GROUPS, ghostGroups);
            editor.putBoolean(KEY_GHOST_CHANNELS, ghostChannels);
            editor.putBoolean(KEY_SHOW_MESSAGE_ID, showMessageId);
            editor.putString(KEY_EDITED_MARK, editedMark != null ? editedMark : "");
            editor.putString(KEY_DELETED_MARK, deletedMark != null ? deletedMark : "");
            editor.putBoolean(KEY_SHOW_SERVICE_TIME, showServiceTime);
            editor.putBoolean(KEY_UNLIMITED_RECENT_STICKERS, unlimitedRecentStickers);
            editor.putBoolean(KEY_UNLIMITED_FAV_STICKERS, unlimitedFavStickers);
            editor.putBoolean(KEY_UNLIMITED_SAVED_GIFS, unlimitedSavedGifs);
            editor.putBoolean(KEY_HIDE_FOLDER_COUNTERS, hideFolderCounters);
            editor.putBoolean(KEY_REMOVE_MESSAGE_TAIL, removeMessageTail);
            editor.putBoolean(KEY_SIMPLE_QUOTES, simpleQuotes);
            editor.putInt(KEY_STICKER_SHAPE, stickerShape);
            editor.putBoolean(KEY_ADD_COMMA_AFTER_MENTION, addCommaAfterMention);
            editor.putInt(KEY_DOUBLE_TAP_ACTION, doubleTapAction);
            editor.putBoolean(KEY_DISABLE_STORIES, disableStories);
            editor.putBoolean(KEY_SQUARE_FAB, squareFab);
            editor.putBoolean(KEY_HIDE_DIVIDERS, hideDividers);
            editor.putBoolean(KEY_HIDE_STICKER_TIME, hideStickerTime);
            editor.putLong(KEY_LOCAL_EMOJI_STATUS, localEmojiStatusDocumentId);
            editor.putBoolean(KEY_HIDE_ALL_CHATS_TAB, hideAllChatsTab);
            editor.putBoolean(KEY_HIDE_CONTACTS_IN_DIALOGS, hideContactsInDialogs);
            editor.putBoolean(KEY_HIDE_SEND_AS, hideSendAsButton);
            editor.putBoolean(KEY_HIDE_REACTIONS, hideReactions);
            editor.putBoolean(KEY_CENTER_ACTION_BAR_TITLE, centerActionBarTitle);
            editor.putBoolean(KEY_HIDE_ACTION_BAR_STATUS, hideActionBarStatus);
            editor.putBoolean(KEY_HIDE_DIALOGS_SEARCH_FIELD, hideDialogsSearchField);
            editor.putBoolean(KEY_HIDE_SHARE_BUTTON, hideShareButton);
            editor.putBoolean(KEY_HIDE_STORIES_IN_ARCHIVE, hideStoriesInArchive);
            editor.putBoolean(KEY_DISABLE_UNARCHIVE_SWIPE, disableUnarchiveSwipe);
            editor.putBoolean(KEY_ARCHIVE_ON_PULL, archiveOnPull);
            editor.putBoolean(KEY_DISABLE_RECENT_FILES, disableRecentFiles);
            editor.putBoolean(KEY_HIDE_SAVED_TAGS, hideSavedTags);
            editor.putBoolean(KEY_SKIP_OWN_VOICE_AUTOPLAY, skipOwnVoiceOnAutoplay);
            editor.putBoolean(KEY_DISABLE_WEBAPP_FULLSCREEN, disableWebAppFullscreen);
            editor.putBoolean(KEY_DISABLE_LAUNCH_ANIMATION, disableLaunchAnimation);
            editor.putInt(KEY_LAUNCH_ANIMATION_DURATION, launchAnimationDuration);
            editor.putBoolean(KEY_SHARE_WITHOUT_SOUND, shareWithoutSound);
            editor.putBoolean(KEY_SHOW_VOICE_FILE_SIZE, showVoiceFileSize);
            editor.putBoolean(KEY_OPEN_LINKS_EXTERNAL, openLinksInExternalBrowser);
            editor.putBoolean(KEY_STRIP_BOT_LINK_PARAMS, stripBotLinkParams);
            editor.putBoolean(KEY_RECENT_ONLINE_DOTS, recentOnlineDots);
            editor.putBoolean(KEY_SKIP_BOT_SHARE_POPUP, skipBotSharePopup);
            editor.putBoolean(KEY_QUICK_REPEAT, quickRepeat);
            editor.putBoolean(KEY_DISABLE_QUICK_REACTION, disableQuickReaction);
            editor.putBoolean(KEY_MULTI_FORWARD, multiForward);
            editor.putBoolean(KEY_DISABLE_DIALOG_THUMBNAILS, disableDialogThumbnails);
            editor.putBoolean(KEY_HIDE_KEYBOARD_ON_SCROLL, hideKeyboardOnScroll);
            editor.putBoolean(KEY_DISABLE_VIBRATION, disableVibration);
            editor.putBoolean(KEY_DISABLE_PROXIMITY_SENSOR, disableProximitySensor);
            editor.putBoolean(KEY_GIF_PLAYBACK_CONTROL, gifPlaybackControl);
            editor.putBoolean(KEY_OPEN_LINKS_WITHOUT_CONFIRM, openLinksWithoutConfirm);
            editor.putBoolean(KEY_REVEAL_SPOILERS_IMMEDIATELY, revealSpoilersImmediately);
            editor.putBoolean(KEY_SHOW_ID_AND_DC_IN_PROFILE, showIdAndDcInProfile);
            editor.putBoolean(KEY_IGNORE_MUTED_CHATS_IN_FOLDER_COUNTERS, ignoreMutedChatsInFolderCounters);
            editor.putBoolean(KEY_DISABLE_SWIPE_TO_NEXT_CHANNEL, disableSwipeToNextChannel);
            editor.putBoolean(KEY_SHOW_FORWARD_DATE, showForwardDate);
            editor.putBoolean(KEY_SEND_LINKS_WITHOUT_PREVIEW, sendLinksWithoutPreview);
            editor.putBoolean(KEY_DISABLE_PREMIUM_STICKERS_ANIMATION, disablePremiumStickersAnimation);
            editor.putBoolean(KEY_HIDE_PHONE_NUMBER, hidePhoneNumber);
            editor.putBoolean(KEY_DISABLE_MIC_CAMERA_SWITCH, disableMicCameraSwitch);
            editor.putBoolean(KEY_ANONYMIZE_FILENAMES, anonymizeFilenames);
            editor.putBoolean(KEY_DISABLE_REACTIONS_ANIMATION, disableReactionsAnimation);
            editor.putBoolean(KEY_PHOTO_VIEWER_AUTO_ROTATE, photoViewerAutoRotate);
            editor.putBoolean(KEY_DISABLE_FLOATING_DATE_ON_SCROLL, disableFloatingDateOnScroll);
            editor.putBoolean(KEY_DISABLE_SWIPE_BACK_IN_CHAT, disableSwipeBackInChat);
            editor.putBoolean(KEY_USE_SYSTEM_FONT, useSystemFont);
            editor.putBoolean(KEY_HIDE_CAMERA_IN_ATTACH, hideCameraInAttach);
            editor.putBoolean(KEY_DISABLE_GREETING_STICKER, disableGreetingSticker);
            editor.putBoolean(KEY_HIDE_SEND_GIFT_BUTTON, hideSendGiftButton);
            editor.putBoolean(KEY_DISABLE_NEXT_VOICE_AUTOPLAY, disableNextVoiceAutoplay);
            editor.putBoolean(KEY_HIDE_SIMILAR_CHANNELS, hideSimilarChannels);
            editor.putBoolean(KEY_GO_TO_FIRST_MESSAGE, goToFirstMessage);
            editor.putBoolean(KEY_STRIP_EXIF_ON_SEND, stripExifOnSend);
            editor.putInt(KEY_TAB_STYLE, tabStyle);
            editor.putString(KEY_MESSAGE_FILTERS, messageFilters);
            editor.putBoolean(KEY_TG_WS_PROXY_ENABLED, tgWsProxyEnabled);
            editor.putInt(KEY_TG_WS_PROXY_PORT, tgWsProxyPort);
            editor.putString(KEY_TG_WS_DC_MAP, tgWsDcMap);
            editor.putBoolean(KEY_TG_WS_STOP_IN_BG, tgWsStopInBg);
            editor.putBoolean(KEY_CF_PROXY_ENABLED, cfProxyEnabled);
            editor.putBoolean(KEY_CF_PROXY_CUSTOM_DOMAIN, cfProxyCustomDomain);
            editor.putString(KEY_CF_PROXY_DOMAIN, cfProxyDomain);
            editor.putBoolean(KEY_CF_WORKER_ENABLED, cfWorkerEnabled);
            editor.putString(KEY_CF_WORKER_DOMAINS, cfWorkerDomains);
            editor.putString(KEY_EMERGENCY_PROXY, emergencyProxy);
            editor.putInt(KEY_VOICE_FILTER_MODE, voiceFilterMode);
            editor.putInt(KEY_VOICE_TRANSCRIBE_MODE, voiceTranscribeMode);
            editor.putString(KEY_STT_API_URL, sttApiUrl);
            editor.putString(KEY_STT_API_KEY, sttApiKey);
            editor.putString(KEY_STT_MODEL, sttModel);
            editor.putInt(KEY_TRANSLATE_PROVIDER, translateProvider);
            editor.putString(KEY_TRANSLATE_TARGET_LANG, translateTargetLang);
            editor.putString(KEY_TRANSLATE_API_URL, translateApiUrl);
            editor.putString(KEY_TRANSLATE_API_KEY, translateApiKey);
            editor.putString(KEY_TRANSLATE_MODEL, translateModel);
            editor.putString(KEY_TRANSLATE_PROMPT, translatePrompt);
            editor.putBoolean(KEY_LOCK_ARCHIVE, lockArchive);
            editor.putBoolean(KEY_FLAT_DESIGN, flatDesign);
            editor.putBoolean(KEY_SYNC_TAGS, syncTags);
            editor.putBoolean(KEY_SYNC_KEEP, syncKeep);
            editor.putBoolean(KEY_SYNC_SETTINGS, syncSettings);
            editor.putBoolean(KEY_SYNC_APPEARANCE, syncAppearance);
            editor.putInt(KEY_SYNC_INTERVAL_MIN, syncIntervalMinutes);
            editor.putBoolean(KEY_DELETEDGHOSTICON, deletedGhostIcon);
            editor.putBoolean(KEY_UNLIMITEDLOCALFOLDERS, unlimitedLocalFolders);
            editor.putBoolean(KEY_TRACKLASTSEENLOCALLY, trackLastSeenLocally);
            editor.putBoolean(KEY_DISABLECLOUDDRAFTS, disableCloudDrafts);
            editor.putBoolean(KEY_OPENASJSON, openAsJson);
            editor.putBoolean(KEY_HIDEONLINECOUNTER, hideOnlineCounter);
            editor.putBoolean(KEY_HIDEBLOCKEDMESSAGES, hideBlockedMessages);
            editor.putBoolean(KEY_SHOWOWNAVATARINGROUPS, showOwnAvatarInGroups);
            editor.putBoolean(KEY_AUTOARCHIVENONCONTACTS, autoArchiveNonContacts);
            editor.putBoolean(KEY_SENDWITHOUTFORMATTING, sendWithoutFormatting);
            editor.putBoolean(KEY_PANGUONSEND, panguOnSend);
            editor.putBoolean(KEY_PANGUONRECEIVE, panguOnReceive);
            editor.putBoolean(KEY_ZALGO_FILTER, zalgoFilter);
            editor.putBoolean(KEY_BLOCKBOTWEBAPPS, blockBotWebApps);
            editor.putBoolean(KEY_BLOCKBOTHTMLWIDGETS, blockBotHtmlWidgets);
            editor.putBoolean(KEY_DISABLE_LIQUID_GLASS, disableLiquidGlass);
            editor.putBoolean(KEY_DISABLE_ANIMATIONS, disableAnimations);
            editor.putBoolean(KEY_HIDE_BOTTOM_TAB_BAR, hideBottomTabBar);
            editor.putString(KEY_BOTTOM_TAB_ORDER, bottomTabOrder != null ? bottomTabOrder : "news,chats,contacts,settings,calls,profile");
            editor.putBoolean(KEY_HIDE_BOTTOM_TAB_NEWS, hideBottomTabNews);
            editor.putBoolean(KEY_HIDE_BOTTOM_TAB_CONTACTS, hideBottomTabContacts);
            editor.putBoolean(KEY_HIDE_BOTTOM_TAB_SETTINGS, hideBottomTabSettings);
            editor.putBoolean(KEY_HIDE_BOTTOM_TAB_CALLS, hideBottomTabCalls);
            editor.putBoolean(KEY_HIDE_BOTTOM_TAB_PROFILE, hideBottomTabProfile);
            editor.putString(KEY_HIDDEN_FOLDER_TAB_IDS, hiddenFolderTabIds != null ? hiddenFolderTabIds : "");
            String snapshot = buildSyncSettingsSnapshot();
            if (applyingExternalSettings) {
                lastSyncedSettingsSnapshot = snapshot;
            } else if (lastSyncedSettingsSnapshot != null && !snapshot.equals(lastSyncedSettingsSnapshot)) {
                settingsUpdatedAt = System.currentTimeMillis();
                lastSyncedSettingsSnapshot = snapshot;
            } else if (lastSyncedSettingsSnapshot == null) {
                lastSyncedSettingsSnapshot = snapshot;
            }
            editor.putLong(KEY_SETTINGS_TS, settingsUpdatedAt);
            editor.putString(KEY_SETTINGS_SNAPSHOT, lastSyncedSettingsSnapshot != null ? lastSyncedSettingsSnapshot : snapshot);

            Set<String> wl = new HashSet<>();
            for (Long id : adblockWhitelist) {
                wl.add(String.valueOf(id));
            }
            editor.putStringSet(KEY_ADBLOCK_WHITELIST, wl);
            editor.apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static void setSquareFab(boolean enabled) {
        if (squareFab != enabled) {
            squareFab = enabled;
            saveConfig();
        }
    }

    public static void setDisableLaunchAnimation(boolean enabled) {
        if (disableLaunchAnimation != enabled) {
            disableLaunchAnimation = enabled;
            saveConfig();
        }
    }

    public static void setLaunchAnimationDuration(int ms) {
        int clamped = Math.max(200, Math.min(1500, ms));
        if (launchAnimationDuration != clamped) {
            launchAnimationDuration = clamped;
            saveConfig();
        }
    }

    public static void setShareWithoutSound(boolean enabled) {
        if (shareWithoutSound != enabled) {
            shareWithoutSound = enabled;
            saveConfig();
        }
    }

    public static void setShowVoiceFileSize(boolean enabled) {
        if (showVoiceFileSize != enabled) {
            showVoiceFileSize = enabled;
            saveConfig();
        }
    }

    public static void setOpenLinksInExternalBrowser(boolean enabled) {
        if (openLinksInExternalBrowser != enabled) {
            openLinksInExternalBrowser = enabled;
            saveConfig();
        }
    }

    public static void setStripBotLinkParams(boolean enabled) {
        if (stripBotLinkParams != enabled) {
            stripBotLinkParams = enabled;
            saveConfig();
        }
    }

    public static void setRecentOnlineDots(boolean enabled) {
        if (recentOnlineDots != enabled) {
            recentOnlineDots = enabled;
            saveConfig();
        }
    }

    public static void setSkipBotSharePopup(boolean enabled) {
        if (skipBotSharePopup != enabled) {
            skipBotSharePopup = enabled;
            saveConfig();
        }
    }

    public static void setQuickRepeat(boolean enabled) {
        if (quickRepeat != enabled) {
            quickRepeat = enabled;
            saveConfig();
        }
    }

    public static void setDisableQuickReaction(boolean enabled) {
        if (disableQuickReaction != enabled) {
            disableQuickReaction = enabled;
            saveConfig();
        }
    }

    public static void setMultiForward(boolean enabled) {
        if (multiForward != enabled) {
            multiForward = enabled;
            saveConfig();
        }
    }

    public static void setDisableDialogThumbnails(boolean enabled) {
        if (disableDialogThumbnails != enabled) {
            disableDialogThumbnails = enabled;
            saveConfig();
        }
    }

    public static void setHideKeyboardOnScroll(boolean enabled) {
        if (hideKeyboardOnScroll != enabled) {
            hideKeyboardOnScroll = enabled;
            saveConfig();
        }
    }

    public static void setDisableVibration(boolean enabled) {
        if (disableVibration != enabled) {
            disableVibration = enabled;
            saveConfig();
        }
    }

    public static void setDisableProximitySensor(boolean enabled) {
        if (disableProximitySensor != enabled) {
            disableProximitySensor = enabled;
            saveConfig();
        }
    }

    public static void setGifPlaybackControl(boolean enabled) {
        if (gifPlaybackControl != enabled) {
            gifPlaybackControl = enabled;
            saveConfig();
        }
    }

    public static void setOpenLinksWithoutConfirm(boolean enabled) {
        if (openLinksWithoutConfirm != enabled) {
            openLinksWithoutConfirm = enabled;
            saveConfig();
        }
    }

    public static void setRevealSpoilersImmediately(boolean enabled) {
        if (revealSpoilersImmediately != enabled) {
            revealSpoilersImmediately = enabled;
            saveConfig();
        }
    }

    public static void setShowIdAndDcInProfile(boolean enabled) {
        if (showIdAndDcInProfile != enabled) {
            showIdAndDcInProfile = enabled;
            saveConfig();
        }
    }

    public static void setIgnoreMutedChatsInFolderCounters(boolean enabled) {
        if (ignoreMutedChatsInFolderCounters != enabled) {
            ignoreMutedChatsInFolderCounters = enabled;
            saveConfig();
        }
    }

    public static void setDisableSwipeToNextChannel(boolean enabled) {
        if (disableSwipeToNextChannel != enabled) {
            disableSwipeToNextChannel = enabled;
            saveConfig();
        }
    }

    public static void setShowForwardDate(boolean enabled) {
        if (showForwardDate != enabled) {
            showForwardDate = enabled;
            saveConfig();
        }
    }

    public static void setSendLinksWithoutPreview(boolean enabled) {
        if (sendLinksWithoutPreview != enabled) {
            sendLinksWithoutPreview = enabled;
            saveConfig();
        }
    }

    public static void setDisablePremiumStickersAnimation(boolean enabled) {
        if (disablePremiumStickersAnimation != enabled) {
            disablePremiumStickersAnimation = enabled;
            saveConfig();
        }
    }

    public static void setHidePhoneNumber(boolean enabled) {
        if (hidePhoneNumber != enabled) {
            hidePhoneNumber = enabled;
            saveConfig();
        }
    }

    public static void setDisableMicCameraSwitch(boolean enabled) {
        if (disableMicCameraSwitch != enabled) {
            disableMicCameraSwitch = enabled;
            saveConfig();
        }
    }

    public static void setAnonymizeFilenames(boolean enabled) {
        if (anonymizeFilenames != enabled) {
            anonymizeFilenames = enabled;
            saveConfig();
        }
    }

    public static void setDisableReactionsAnimation(boolean enabled) {
        if (disableReactionsAnimation != enabled) {
            disableReactionsAnimation = enabled;
            saveConfig();
        }
    }

    public static void setPhotoViewerAutoRotate(boolean enabled) {
        if (photoViewerAutoRotate != enabled) {
            photoViewerAutoRotate = enabled;
            saveConfig();
        }
    }

    public static void setDisableFloatingDateOnScroll(boolean enabled) {
        if (disableFloatingDateOnScroll != enabled) {
            disableFloatingDateOnScroll = enabled;
            saveConfig();
        }
    }

    public static void setDisableSwipeBackInChat(boolean enabled) {
        if (disableSwipeBackInChat != enabled) {
            disableSwipeBackInChat = enabled;
            saveConfig();
        }
    }

    public static void setUseSystemFont(boolean enabled) {
        if (useSystemFont != enabled) {
            useSystemFont = enabled;
            org.telegram.messenger.AndroidUtilities.clearTypefaceCache();
            saveConfig();
        }
    }

    public static void setHideCameraInAttach(boolean enabled) {
        if (hideCameraInAttach != enabled) {
            hideCameraInAttach = enabled;
            saveConfig();
        }
    }

    public static void setDisableGreetingSticker(boolean enabled) {
        if (disableGreetingSticker != enabled) {
            disableGreetingSticker = enabled;
            saveConfig();
        }
    }

    public static void setHideSendGiftButton(boolean enabled) {
        if (hideSendGiftButton != enabled) {
            hideSendGiftButton = enabled;
            saveConfig();
        }
    }

    public static void setDisableNextVoiceAutoplay(boolean enabled) {
        if (disableNextVoiceAutoplay != enabled) {
            disableNextVoiceAutoplay = enabled;
            saveConfig();
        }
    }

    public static void setHideSimilarChannels(boolean enabled) {
        if (hideSimilarChannels != enabled) {
            hideSimilarChannels = enabled;
            saveConfig();
        }
    }

    public static void setGoToFirstMessage(boolean enabled) {
        if (goToFirstMessage != enabled) {
            goToFirstMessage = enabled;
            saveConfig();
        }
    }

    public static void setStripExifOnSend(boolean enabled) {
        if (stripExifOnSend != enabled) {
            stripExifOnSend = enabled;
            saveConfig();
        }
    }

    public static void setTabStyle(int style) {
        if (tabStyle != style) {
            tabStyle = style;
            saveConfig();
        }
    }

    public static void setMessageFilters(String filters) {
        String val = filters == null ? "" : filters;
        if (!val.equals(messageFilters)) {
            messageFilters = val;
            rebuildMessageFilters();
            saveConfig();
        }
    }

    public static void setTgWsProxyEnabled(boolean enabled) {
        if (tgWsProxyEnabled != enabled) {
            tgWsProxyEnabled = enabled;
            saveConfig();
        }
    }

    public static void setTgWsProxyPort(int port) {
        if (port > 0 && port <= 65535 && tgWsProxyPort != port) {
            tgWsProxyPort = port;
            saveConfig();
        }
    }

    public static void setTgWsDcMap(String map) {
        String val = map == null ? "" : map.trim();
        if (!val.equals(tgWsDcMap)) {
            tgWsDcMap = val;
            saveConfig();
        }
    }

    public static void setTgWsStopInBg(boolean enabled) {
        if (tgWsStopInBg != enabled) {
            tgWsStopInBg = enabled;
            saveConfig();
        }
    }

    public static void setCfProxyEnabled(boolean enabled) {
        if (cfProxyEnabled != enabled) {
            cfProxyEnabled = enabled;
            saveConfig();
        }
    }

    public static void setCfProxyCustomDomain(boolean enabled) {
        if (cfProxyCustomDomain != enabled) {
            cfProxyCustomDomain = enabled;
            saveConfig();
        }
    }

    public static void setCfProxyDomain(String domain) {
        String val = domain == null ? "" : domain.trim();
        if (!val.equals(cfProxyDomain)) {
            cfProxyDomain = val;
            saveConfig();
        }
    }

    public static void setCfWorkerEnabled(boolean enabled) {
        if (cfWorkerEnabled != enabled) {
            cfWorkerEnabled = enabled;
            saveConfig();
        }
    }

    public static void setCfWorkerDomains(String domains) {
        String val = domains == null ? "" : domains.trim();
        if (!val.equals(cfWorkerDomains)) {
            cfWorkerDomains = val;
            saveConfig();
        }
    }

    public static void setEmergencyProxy(String proxy) {
        String val = proxy == null ? "" : proxy.trim();
        if (!val.equals(emergencyProxy)) {
            emergencyProxy = val;
            saveConfig();
        }
    }

    public static synchronized void setVoiceFilterMode(int mode) {
        int clamped = Math.max(0, Math.min(NovagramVoiceFilter.MODE_COUNT - 1, mode));
        NovagramVoiceFilter.activeMode = clamped;
        if (voiceFilterMode != clamped) {
            voiceFilterMode = clamped;
            saveConfig();
        }
    }

    private static synchronized void rebuildMessageFilters() {
        compiledMessageFilterPatterns.clear();
        compiledMessageFilterWords.clear();
        if (messageFilters == null || messageFilters.isEmpty()) return;
        for (String raw : messageFilters.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.length() >= 2 && line.startsWith("/") && line.endsWith("/")) {
                try {
                    compiledMessageFilterPatterns.add(java.util.regex.Pattern.compile(
                            line.substring(1, line.length() - 1),
                            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE));
                } catch (Exception ignored) {
                }
            } else {
                compiledMessageFilterWords.add(line.toLowerCase(java.util.Locale.ROOT));
            }
        }
    }

    public static boolean shouldFilterMessage(org.telegram.messenger.MessageObject obj) {
        if (obj == null || obj.isOut()) {
            return false;
        }
        if (hideBlockedMessages && obj.getDialogId() < 0 && obj.messageOwner != null) {
            long fromId = org.telegram.messenger.MessageObject.getPeerId(obj.messageOwner.from_id);
            if (fromId > 0) {
                org.telegram.messenger.MessagesController mc =
                        org.telegram.messenger.MessagesController.getInstance(obj.currentAccount);
                if (mc != null && mc.blockePeers.indexOfKey(fromId) >= 0) {
                    return true;
                }
            }
        }
        final java.util.List<String> words;
        final java.util.List<java.util.regex.Pattern> patterns;
        synchronized (NovagramConfig.class) {
            if (compiledMessageFilterWords.isEmpty() && compiledMessageFilterPatterns.isEmpty()) {
                return false;
            }
            words = new java.util.ArrayList<>(compiledMessageFilterWords);
            patterns = new java.util.ArrayList<>(compiledMessageFilterPatterns);
        }
        CharSequence cs = obj.messageText != null ? obj.messageText : obj.caption;
        if (cs == null || cs.length() == 0) return false;
        String text = cs.toString();
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < words.size(); i++) {
            if (lower.contains(words.get(i))) {
                return true;
            }
        }
        for (int i = 0; i < patterns.size(); i++) {
            if (patterns.get(i).matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    public static synchronized void resetConfig() {
        if (ApplicationLoader.applicationContext != null) {
            ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().clear().commit();
        }
        adblockWhitelist.clear();
        loadConfig();
        settingsUpdatedAt = System.currentTimeMillis();
        saveConfig();
        NovagramVoiceFilter.activeMode = voiceFilterMode;
        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged);
        });
    }

    public static void setHideStoriesInArchive(boolean enabled) {
        if (hideStoriesInArchive != enabled) {
            hideStoriesInArchive = enabled;
            saveConfig();
        }
    }

    public static void setDisableUnarchiveSwipe(boolean enabled) {
        if (disableUnarchiveSwipe != enabled) {
            disableUnarchiveSwipe = enabled;
            saveConfig();
        }
    }

    public static void setArchiveOnPull(boolean enabled) {
        if (archiveOnPull != enabled) {
            archiveOnPull = enabled;
            saveConfig();
        }
    }

    public static void setDisableRecentFiles(boolean enabled) {
        if (disableRecentFiles != enabled) {
            disableRecentFiles = enabled;
            saveConfig();
        }
    }

    public static void setHideSavedTags(boolean enabled) {
        if (hideSavedTags != enabled) {
            hideSavedTags = enabled;
            saveConfig();
        }
    }

    public static void setSkipOwnVoiceOnAutoplay(boolean enabled) {
        if (skipOwnVoiceOnAutoplay != enabled) {
            skipOwnVoiceOnAutoplay = enabled;
            saveConfig();
        }
    }

    public static void setDisableWebAppFullscreen(boolean enabled) {
        if (disableWebAppFullscreen != enabled) {
            disableWebAppFullscreen = enabled;
            saveConfig();
        }
    }

    public static void setHideDividers(boolean enabled) {
        if (hideDividers != enabled) {
            hideDividers = enabled;
            saveConfig();
        }
    }

    public static void setHideStickerTime(boolean enabled) {
        if (hideStickerTime != enabled) {
            hideStickerTime = enabled;
            saveConfig();
        }
    }

    public static void setHideAllChatsTab(boolean enabled) {
        if (hideAllChatsTab != enabled) {
            hideAllChatsTab = enabled;
            saveConfig();
        }
    }

    public static void setHideContactsInDialogs(boolean enabled) {
        if (hideContactsInDialogs != enabled) {
            hideContactsInDialogs = enabled;
            saveConfig();
        }
    }

    public static void setHideSendAsButton(boolean enabled) {
        if (hideSendAsButton != enabled) {
            hideSendAsButton = enabled;
            saveConfig();
        }
    }

    public static void setHideReactions(boolean enabled) {
        if (hideReactions != enabled) {
            hideReactions = enabled;
            saveConfig();
        }
    }

    public static void setCenterActionBarTitle(boolean enabled) {
        if (centerActionBarTitle != enabled) {
            centerActionBarTitle = enabled;
            saveConfig();
        }
    }

    public static void setHideActionBarStatus(boolean enabled) {
        if (hideActionBarStatus != enabled) {
            hideActionBarStatus = enabled;
            saveConfig();
        }
    }

    public static void setHideDialogsSearchField(boolean enabled) {
        if (hideDialogsSearchField != enabled) {
            hideDialogsSearchField = enabled;
            saveConfig();
        }
    }

    public static void setHideShareButton(boolean enabled) {
        if (hideShareButton != enabled) {
            hideShareButton = enabled;
            saveConfig();
        }
    }

    public static void setLocalEmojiStatusDocumentId(long documentId) {
        if (localEmojiStatusDocumentId != documentId) {
            localEmojiStatusDocumentId = documentId;
            saveConfig();
        }
        org.telegram.tgnet.TLRPC.User self = org.telegram.messenger.UserConfig.getInstance(
                org.telegram.messenger.UserConfig.selectedAccount).getCurrentUser();
        applyLocalEmojiStatus(self);
        if (self != null) {
            org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                    org.telegram.messenger.NotificationCenter.userEmojiStatusUpdated, self);
        }
    }

    /** Applies the locally chosen Premium emoji status to our own account. */
    public static void applyLocalEmojiStatus(org.telegram.tgnet.TLRPC.User user) {
        if (user == null || !localPremium) {
            return;
        }
        if (localEmojiStatusDocumentId == 0) {
            return;
        }
        org.telegram.tgnet.TLRPC.TL_emojiStatus status = new org.telegram.tgnet.TLRPC.TL_emojiStatus();
        status.document_id = localEmojiStatusDocumentId;
        user.emoji_status = status;
    }

    public static void setShowSecondsInMessages(boolean enabled) {
        if (showSecondsInMessages != enabled) {
            showSecondsInMessages = enabled;
            saveConfig();
        }
    }

    public static void setConfirmSendMediaMessages(boolean enabled) {
        if (confirmSendMediaMessages != enabled) {
            confirmSendMediaMessages = enabled;
            saveConfig();
        }
    }

    public static void setStickerScale(float scale) {
        if (stickerScale != scale) {
            stickerScale = scale;
            saveConfig();
        }
    }

    public static void setGifScale(float scale) {
        if (gifScale != scale) {
            gifScale = scale;
            saveConfig();
        }
    }

    public static void setShowPollVotesAlways(boolean enabled) {
        if (showPollVotesAlways != enabled) {
            showPollVotesAlways = enabled;
            saveConfig();
        }
    }

    public static void setShowForwardsCount(boolean enabled) {
        if (showForwardsCount != enabled) {
            showForwardsCount = enabled;
            saveConfig();
        }
    }

    public static void setHidePremium(boolean enabled) {
        if (hidePremium != enabled) {
            hidePremium = enabled;
            saveConfig();
        }
    }

    public static void setHidePremiumStar(boolean enabled) {
        if (hidePremiumStar != enabled) {
            hidePremiumStar = enabled;
            saveConfig();
        }
    }

    public static void setDisableVideoAvatars(boolean enabled) {
        if (disableVideoAvatars != enabled) {
            disableVideoAvatars = enabled;
            saveConfig();
        }
    }

    /** 0 = square, 100 = circle; applied to peer avatars only. */
    public static void setAvatarCorners(int percent) {
        percent = Math.max(0, Math.min(100, percent));
        if (avatarCorners != percent) {
            avatarCorners = percent;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void setDisableProfileAvatarBlur(boolean enabled) {
        if (disableProfileAvatarBlur != enabled) {
            disableProfileAvatarBlur = enabled;
            saveConfig();
        }
    }

    public static void setDoNotSharePhoneNumber(boolean enabled) {
        if (doNotSharePhoneNumber != enabled) {
            doNotSharePhoneNumber = enabled;
            saveConfig();
        }
    }

    public static void setDisableProxyWhenVpn(boolean enabled) {
        if (disableProxyWhenVpn != enabled) {
            disableProxyWhenVpn = enabled;
            saveConfig();
        }
    }

    public static void setAnimatePremiumAvatars(boolean enabled) {
        if (animatePremiumAvatars != enabled) {
            animatePremiumAvatars = enabled;
            saveConfig();
        }
    }

    public static void setDisableGooeyAvatarAnimation(boolean enabled) {
        if (disableGooeyAvatarAnimation != enabled) {
            disableGooeyAvatarAnimation = enabled;
            saveConfig();
        }
    }

    public static void setSummarizeButtonEnabled(boolean enabled) {
        if (summarizeButtonEnabled != enabled) {
            summarizeButtonEnabled = enabled;
            saveConfig();
        }
    }

    public static void setCustomTitleUserName(boolean enabled) {
        if (customTitleUserName != enabled) {
            customTitleUserName = enabled;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void setUseSystemFontInTitle(boolean enabled) {
        if (useSystemFontInTitle != enabled) {
            useSystemFontInTitle = enabled;
            saveConfig();
        }
    }

    public static void setAlwaysShowDownloadIcon(boolean enabled) {
        if (alwaysShowDownloadIcon != enabled) {
            alwaysShowDownloadIcon = enabled;
            saveConfig();
        }
    }

    public static void setNewYearHat(boolean enabled) {
        if (newYearHat != enabled) {
            newYearHat = enabled;
            saveConfig();
        }
    }

    public static void setDisableHeaderShadow(boolean enabled) {
        if (disableHeaderShadow != enabled) {
            disableHeaderShadow = enabled;
            saveConfig();
        }
    }

    public static void setHeaderDecoration(int value) {
        if (headerDecoration != value) {
            headerDecoration = value;
            saveConfig();
        }
    }

    public static void setDefaultVideoQuality(int value) {
        if (defaultVideoQuality != value) {
            defaultVideoQuality = value;
            saveConfig();
        }
    }

    public static void setCustomDoh(String value) {
        String clean = value != null ? value.trim() : "";
        if (!clean.equals(customDoh)) {
            customDoh = clean;
            saveConfig();
        }
    }

    public static void setUseSystemDns(boolean enabled) {
        if (useSystemDns != enabled) {
            useSystemDns = enabled;
            saveConfig();
        }
    }

    public static void setIpStrategy(int value) {
        if (ipStrategy != value) {
            ipStrategy = value;
            saveConfig();
        }
    }

    public static void setStickerRadius(int value) {
        value = Math.max(0, Math.min(24, value));
        if (stickerRadius != value) {
            stickerRadius = value;
            saveConfig();
        }
    }

    public static void setMediaRounding(int value) {
        if (mediaRounding != value) {
            mediaRounding = value;
            saveConfig();
        }
    }

    public static void setMediaRadius(int value) {
        value = Math.max(0, Math.min(24, value));
        if (mediaRadius != value) {
            mediaRadius = value;
            saveConfig();
        }
    }

    public static void setDisableAiEditor(boolean enabled) {
        if (disableAiEditor != enabled) {
            disableAiEditor = enabled;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces, 0);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void setAlwaysSendVideosInHD(boolean enabled) {
        if (alwaysSendVideosInHD != enabled) {
            alwaysSendVideosInHD = enabled;
            saveConfig();
        }
    }

    public static void setHideMessageSeenTooltip(boolean enabled) {
        if (hideMessageSeenTooltip != enabled) {
            hideMessageSeenTooltip = enabled;
            saveConfig();
        }
    }

    public static void setShowSmallGif(boolean enabled) {
        if (showSmallGif != enabled) {
            showSmallGif = enabled;
            saveConfig();
        }
    }

    public static void setDisableGlobalSearch(boolean enabled) {
        if (disableGlobalSearch != enabled) {
            disableGlobalSearch = enabled;
            saveConfig();
        }
    }

    public static void setDisableDialogsFloatingButton(boolean enabled) {
        if (disableDialogsFloatingButton != enabled) {
            disableDialogsFloatingButton = enabled;
            saveConfig();
        }
    }

    public static void setMediaPreview(boolean enabled) {
        if (mediaPreview != enabled) {
            mediaPreview = enabled;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void setDisableUndo(boolean enabled) {
        if (disableUndo != enabled) {
            disableUndo = enabled;
            saveConfig();
        }
    }

    public static void setDisableNumberRounding(boolean enabled) {
        if (disableNumberRounding != enabled) {
            disableNumberRounding = enabled;
            saveConfig();
        }
    }

    public static void setDisableAutoWebLogin(boolean enabled) {
        if (disableAutoWebLogin != enabled) {
            disableAutoWebLogin = enabled;
            saveConfig();
        }
    }

    public static void setDisableNotificationBubbles(boolean enabled) {
        if (disableNotificationBubbles != enabled) {
            disableNotificationBubbles = enabled;
            saveConfig();
        }
    }

    public static void setDisableChannelWallpapers(boolean enabled) {
        if (disableChannelWallpapers != enabled) {
            disableChannelWallpapers = enabled;
            saveConfig();
        }
    }

    public static void setAllowCopyProtected(boolean enabled) {
        if (allowCopyProtected != enabled) {
            allowCopyProtected = enabled;
            saveConfig();
        }
    }

    public static void setConfirmCalls(boolean enabled) {
        if (confirmCalls != enabled) {
            confirmCalls = enabled;
            saveConfig();
        }
    }

    public static void setScreenshotMode(boolean enabled) {
        if (isScreenshotMode != enabled) {
            isScreenshotMode = enabled;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void toggleScreenshotMode() {
        setScreenshotMode(!isScreenshotMode);
    }

    public static String getMaskedName(long peerId, boolean isUser, boolean isChannel) {
        int hash = (int) (peerId ^ (peerId >> 16));
        int num = (int) Math.abs(peerId % 1000);
        if (isChannel) {
            return "Channel #" + num;
        } else if (!isUser) {
            return "Group #" + num;
        }
        String name = MASKED_NAMES[(hash & 0x7fffffff) % MASKED_NAMES.length];
        return name + " #" + num;
    }

    public static String getMaskedUsername(long peerId) {
        return "anon_" + Math.abs(peerId % 10000);
    }

    public static String maskText(String original) {
        if (!isScreenshotMode || original == null || original.isEmpty()) {
            return original;
        }
        StringBuilder sb = new StringBuilder(original.length());
        for (int i = 0; i < original.length(); i++) {
            char c = original.charAt(i);
            if (Character.isWhitespace(c)) {
                sb.append(c);
            } else {
                sb.append('•');
            }
        }
        return sb.toString();
    }

    public static boolean isAdblockEnabled() {
        return adblockEnabled;
    }

    public static void setAdblockEnabled(boolean enabled) {
        if (adblockEnabled != enabled) {
            adblockEnabled = enabled;
            saveConfig();
        }
    }

    public static synchronized boolean isAdblockWhitelisted(long peerId) {
        return adblockWhitelist.contains(peerId);
    }

    public static synchronized void toggleAdblockWhitelist(long peerId) {
        if (adblockWhitelist.contains(peerId)) {
            adblockWhitelist.remove(peerId);
        } else {
            adblockWhitelist.add(peerId);
        }
        saveConfig();
    }

    public static void setSaveDeletedMessages(boolean enabled) {
        if (saveDeletedMessages != enabled) {
            saveDeletedMessages = enabled;
            saveConfig();
        }
    }

    public static void setSaveEditedMessages(boolean enabled) {
        if (saveEditedMessages != enabled) {
            saveEditedMessages = enabled;
            saveConfig();
        }
    }

    public static void setLocalPremium(boolean enabled) {
        if (localPremium != enabled) {
            localPremium = enabled;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged);
        }
    }

    public static void setTosWarningAcknowledged(boolean acknowledged) {
        if (tosWarningAcknowledged != acknowledged) {
            tosWarningAcknowledged = acknowledged;
            saveConfig();
        }
    }

    public static void setShowMessageId(boolean enabled) {
        if (showMessageId != enabled) {
            showMessageId = enabled;
            saveConfig();
        }
    }

    public static void setShowServiceTime(boolean enabled) {
        if (showServiceTime != enabled) {
            showServiceTime = enabled;
            saveConfig();
        }
    }

    public static void setUnlimitedRecentStickers(boolean enabled) {
        if (unlimitedRecentStickers != enabled) {
            unlimitedRecentStickers = enabled;
            saveConfig();
        }
    }

    public static void setUnlimitedFavStickers(boolean enabled) {
        if (unlimitedFavStickers != enabled) {
            unlimitedFavStickers = enabled;
            saveConfig();
        }
    }

    public static void setUnlimitedSavedGifs(boolean enabled) {
        if (unlimitedSavedGifs != enabled) {
            unlimitedSavedGifs = enabled;
            saveConfig();
        }
    }

    public static void setHideFolderCounters(boolean enabled) {
        if (hideFolderCounters != enabled) {
            hideFolderCounters = enabled;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void setRemoveMessageTail(boolean enabled) {
        if (removeMessageTail != enabled) {
            removeMessageTail = enabled;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void setSimpleQuotes(boolean enabled) {
        if (simpleQuotes != enabled) {
            simpleQuotes = enabled;
            saveConfig();
        }
    }

    public static void setStickerShape(int shape) {
        if (stickerShape != shape) {
            stickerShape = shape;
            saveConfig();
        }
    }

    public static void setAddCommaAfterMention(boolean enabled) {
        if (addCommaAfterMention != enabled) {
            addCommaAfterMention = enabled;
            saveConfig();
        }
    }

    public static void setDoubleTapAction(int action) {
        if (doubleTapAction != action) {
            doubleTapAction = action;
            saveConfig();
        }
    }

    public static void setDisableStories(boolean enabled) {
        if (disableStories != enabled) {
            disableStories = enabled;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces, 0);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void setEditedMark(String mark) {
        String clean = mark != null ? mark.trim() : "";
        if (!clean.equals(editedMark)) {
            editedMark = clean;
            saveConfig();
        }
    }

    public static void setDeletedMark(String mark) {
        String clean = mark != null ? mark.trim() : "";
        if (!clean.equals(deletedMark)) {
            deletedMark = clean;
            saveConfig();
        }
    }

    public static void setCustomDialogsTitle(String title) {
        String clean = title != null ? title.trim() : "";
        if (!clean.equals(customDialogsTitle)) {
            customDialogsTitle = clean;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void setDeletedGhostIcon(boolean enabled) {
        if (deletedGhostIcon != enabled) {
            deletedGhostIcon = enabled;
            saveConfig();
        }
    }

    public static void setUnlimitedLocalFolders(boolean enabled) {
        if (unlimitedLocalFolders != enabled) {
            unlimitedLocalFolders = enabled;
            saveConfig();
        }
    }

    public static void setTrackLastSeenLocally(boolean enabled) {
        if (trackLastSeenLocally != enabled) {
            trackLastSeenLocally = enabled;
            saveConfig();
        }
    }

    public static void setDisableCloudDrafts(boolean enabled) {
        if (disableCloudDrafts != enabled) {
            disableCloudDrafts = enabled;
            saveConfig();
        }
    }

    public static void setOpenAsJson(boolean enabled) {
        if (openAsJson != enabled) {
            openAsJson = enabled;
            saveConfig();
        }
    }

    public static void setHideOnlineCounter(boolean enabled) {
        if (hideOnlineCounter != enabled) {
            hideOnlineCounter = enabled;
            saveConfig();
        }
    }

    public static void setHideBlockedMessages(boolean enabled) {
        if (hideBlockedMessages != enabled) {
            hideBlockedMessages = enabled;
            saveConfig();
        }
    }

    public static void setShowOwnAvatarInGroups(boolean enabled) {
        if (showOwnAvatarInGroups != enabled) {
            showOwnAvatarInGroups = enabled;
            saveConfig();
        }
    }

    public static void setAutoArchiveNonContacts(boolean enabled) {
        if (autoArchiveNonContacts != enabled) {
            autoArchiveNonContacts = enabled;
            saveConfig();
        }
    }

    public static void setSendWithoutFormatting(boolean enabled) {
        if (sendWithoutFormatting != enabled) {
            sendWithoutFormatting = enabled;
            saveConfig();
        }
    }

    public static void setPanguOnSend(boolean enabled) {
        if (panguOnSend != enabled) {
            panguOnSend = enabled;
            saveConfig();
        }
    }

    public static void setPanguOnReceive(boolean enabled) {
        if (panguOnReceive != enabled) {
            panguOnReceive = enabled;
            saveConfig();
        }
    }

    public static void setZalgoFilter(boolean enabled) {
        if (zalgoFilter != enabled) {
            zalgoFilter = enabled;
            saveConfig();
        }
    }

    public static void setBlockBotWebApps(boolean enabled) {
        if (blockBotWebApps != enabled) {
            blockBotWebApps = enabled;
            saveConfig();
        }
    }

    public static void setBlockBotHtmlWidgets(boolean enabled) {
        if (blockBotHtmlWidgets != enabled) {
            blockBotHtmlWidgets = enabled;
            saveConfig();
        }
    }

    public static void setDisableLiquidGlass(boolean enabled) {
        if (disableLiquidGlass != enabled) {
            disableLiquidGlass = enabled;
            saveConfig();
            org.telegram.utils.glass.GlassEngine.getCurrentGlassSettings();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces, 0);
        }
    }

    public static void setDisableAnimations(boolean enabled) {
        if (disableAnimations != enabled) {
            disableAnimations = enabled;
            if (enabled) {
                disableGooeyAvatarAnimation = true;
                disableLaunchAnimation = true;
                disablePremiumStickersAnimation = true;
                disableReactionsAnimation = true;
            } else {
                disableGooeyAvatarAnimation = false;
                disableLaunchAnimation = false;
                disablePremiumStickersAnimation = false;
                disableReactionsAnimation = false;
            }
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.updateInterfaces, 0);
        }
    }

    public static void setHideBottomTabBar(boolean enabled) {
        if (hideBottomTabBar != enabled) {
            hideBottomTabBar = enabled;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static void setBottomTabOrder(String order) {
        String normalized = normalizeBottomTabOrder(order);
        if (!normalized.equals(bottomTabOrder)) {
            bottomTabOrder = normalized;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    private static final String[] BOTTOM_TAB_KEYS = {"news", "chats", "contacts", "settings", "calls", "profile"};

    public static String normalizeBottomTabOrder(String order) {
        StringBuilder result = new StringBuilder();
        if (order != null) {
            for (String raw : order.split(",")) {
                String key = raw != null ? raw.trim() : "";
                boolean known = false;
                for (String k : BOTTOM_TAB_KEYS) {
                    if (k.equals(key)) {
                        known = true;
                        break;
                    }
                }
                if (!known || result.indexOf(key) >= 0) continue;
                if (result.length() > 0) result.append(',');
                result.append(key);
            }
        }
        for (String k : BOTTOM_TAB_KEYS) {
            if (result.indexOf(k) < 0) {
                if (result.length() > 0) result.append(',');
                result.append(k);
            }
        }
        return result.toString();
    }

    public static java.util.ArrayList<String> getOrderedBottomTabKeys() {
        java.util.ArrayList<String> result = new java.util.ArrayList<>();
        String normalized = normalizeBottomTabOrder(bottomTabOrder);
        if (!normalized.equals(bottomTabOrder)) {
            bottomTabOrder = normalized;
        }
        for (String key : normalized.split(",")) {
            if (!key.isEmpty()) result.add(key);
        }
        return result;
    }

    public static void moveBottomTab(String key, int delta) {
        if (key == null || delta == 0) return;
        java.util.ArrayList<String> keys = getOrderedBottomTabKeys();
        int index = keys.indexOf(key);
        if (index < 0) return;
        int target = index + delta;
        if (target < 0 || target >= keys.size()) return;
        keys.remove(index);
        keys.add(target, key);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(keys.get(i));
        }
        setBottomTabOrder(sb.toString());
    }

    public static boolean isBottomTabHidden(String key) {
        if (key == null) return false;
        switch (key) {
            case "news": return hideBottomTabNews;
            case "contacts": return hideBottomTabContacts;
            case "settings": return hideBottomTabSettings;
            case "calls": return hideBottomTabCalls;
            case "profile": return hideBottomTabProfile;
            default: return false;
        }
    }

    public static void setBottomTabHidden(String key, boolean hidden) {
        boolean changed = false;
        switch (key) {
            case "news":
                if (hideBottomTabNews != hidden) { hideBottomTabNews = hidden; changed = true; }
                break;
            case "contacts":
                if (hideBottomTabContacts != hidden) { hideBottomTabContacts = hidden; changed = true; }
                break;
            case "settings":
                if (hideBottomTabSettings != hidden) { hideBottomTabSettings = hidden; changed = true; }
                break;
            case "calls":
                if (hideBottomTabCalls != hidden) { hideBottomTabCalls = hidden; changed = true; }
                break;
            case "profile":
                if (hideBottomTabProfile != hidden) { hideBottomTabProfile = hidden; changed = true; }
                break;
        }
        if (changed) {
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static boolean isFolderTabHidden(int filterId) {
        if (hiddenFolderTabIds == null || hiddenFolderTabIds.isEmpty()) return false;
        for (String part : hiddenFolderTabIds.split(",")) {
            try {
                if (Integer.parseInt(part.trim()) == filterId) return true;
            } catch (Exception ignore) {}
        }
        return false;
    }

    public static void setFolderTabHidden(int filterId, boolean hidden) {
        java.util.LinkedHashSet<Integer> ids = new java.util.LinkedHashSet<>();
        if (hiddenFolderTabIds != null && !hiddenFolderTabIds.isEmpty()) {
            for (String part : hiddenFolderTabIds.split(",")) {
                try {
                    ids.add(Integer.parseInt(part.trim()));
                } catch (Exception ignore) {}
            }
        }
        boolean changed = hidden ? ids.add(filterId) : ids.remove(filterId);
        if (!changed) return;
        StringBuilder sb = new StringBuilder();
        for (Integer id : ids) {
            if (sb.length() > 0) sb.append(',');
            sb.append(id);
        }
        hiddenFolderTabIds = sb.toString();
        saveConfig();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogFiltersUpdated);
    }

    public static org.json.JSONObject exportSettingsJson() {
        org.json.JSONObject s = new org.json.JSONObject();
        try {
            s.put("saveDeletedMessages", saveDeletedMessages);
            s.put("saveEditedMessages", saveEditedMessages);
            s.put("deletedGhostIcon", deletedGhostIcon);
            s.put("unlimitedLocalFolders", unlimitedLocalFolders);
            s.put("trackLastSeenLocally", trackLastSeenLocally);
            s.put("disableCloudDrafts", disableCloudDrafts);
            s.put("openAsJson", openAsJson);
            s.put("hideOnlineCounter", hideOnlineCounter);
            s.put("hideBlockedMessages", hideBlockedMessages);
            s.put("showOwnAvatarInGroups", showOwnAvatarInGroups);
            s.put("autoArchiveNonContacts", autoArchiveNonContacts);
            s.put("sendWithoutFormatting", sendWithoutFormatting);
            s.put("panguOnSend", panguOnSend);
            s.put("panguOnReceive", panguOnReceive);
            s.put("zalgoFilter", zalgoFilter);
            s.put("blockBotWebApps", blockBotWebApps);
            s.put("blockBotHtmlWidgets", blockBotHtmlWidgets);
            s.put("disableLiquidGlass", disableLiquidGlass);
            s.put("disableAnimations", disableAnimations);
            s.put("hideBottomTabBar", hideBottomTabBar);
            s.put("bottomTabOrder", bottomTabOrder);
            s.put("hideBottomTabNews", hideBottomTabNews);
            s.put("hideBottomTabContacts", hideBottomTabContacts);
            s.put("hideBottomTabSettings", hideBottomTabSettings);
            s.put("hideBottomTabCalls", hideBottomTabCalls);
            s.put("hideBottomTabProfile", hideBottomTabProfile);
            s.put("hiddenFolderTabIds", hiddenFolderTabIds);
            s.put("adblockEnabled", adblockEnabled);
            s.put("screenshotMode", isScreenshotMode);
            s.put("localPremium", localPremium);
            s.put("localEmojiStatus", String.valueOf(localEmojiStatusDocumentId));
            s.put("showPollVotes", showPollVotesAlways);
            s.put("showForwardsCount", showForwardsCount);
            s.put("hidePremium", hidePremium);
            s.put("hidePremiumStar", hidePremiumStar);
            s.put("disableVideoAvatars", disableVideoAvatars);
            s.put("avatarCorners", avatarCorners);
            s.put("disableProfileAvatarBlur", disableProfileAvatarBlur);
            s.put("doNotSharePhoneNumber", doNotSharePhoneNumber);
            s.put("disableProxyWhenVpn", disableProxyWhenVpn);
            s.put("animatePremiumAvatars", animatePremiumAvatars);
            s.put("disableGooeyAvatarAnimation", disableGooeyAvatarAnimation);
            s.put("summarizeButtonEnabled", summarizeButtonEnabled);
            s.put("customTitleUserName", customTitleUserName);
            s.put("useSystemFontInTitle", useSystemFontInTitle);
            s.put("alwaysShowDownloadIcon", alwaysShowDownloadIcon);
            s.put("newYearHat", newYearHat);
            s.put("disableHeaderShadow", disableHeaderShadow);
            s.put("headerDecoration", headerDecoration);
            s.put("defaultVideoQuality", defaultVideoQuality);
            s.put("customDoh", customDoh);
            s.put("useSystemDns", useSystemDns);
            s.put("ipStrategy", ipStrategy);
            s.put("stickerRadius", stickerRadius);
            s.put("mediaRounding", mediaRounding);
            s.put("mediaRadius", mediaRadius);
            s.put("disableAiEditor", disableAiEditor);
            s.put("alwaysSendVideosInHD", alwaysSendVideosInHD);
            s.put("hideMessageSeenTooltip", hideMessageSeenTooltip);
            s.put("showSmallGif", showSmallGif);
            s.put("disableGlobalSearch", disableGlobalSearch);
            s.put("disableDialogsFloatingButton", disableDialogsFloatingButton);
            s.put("mediaPreview", mediaPreview);
            s.put("disableUndo", disableUndo);
            s.put("disableNumberRounding", disableNumberRounding);
            s.put("disableAutoWebLogin", disableAutoWebLogin);
            s.put("disableNotificationBubbles", disableNotificationBubbles);
            s.put("disableChannelWallpapers", disableChannelWallpapers);
            s.put("allowCopyProtected", allowCopyProtected);
            s.put("confirmCalls", confirmCalls);
            s.put("ghostReadMessages", ghostReadMessages);
            s.put("ghostReadStories", ghostReadStories);
            s.put("ghostTyping", ghostTyping);
            s.put("ghostOnline", ghostOnline);
            s.put("ghostReadOnReply", ghostReadOnReply);
            s.put("ghostUsers", ghostUsers);
            s.put("ghostGroups", ghostGroups);
            s.put("ghostChannels", ghostChannels);
            s.put("showMessageId", showMessageId);
            s.put("editedMark", editedMark);
            s.put("deletedMark", deletedMark);
            s.put("showServiceTime", showServiceTime);
            s.put("unlimitedRecentStickers", unlimitedRecentStickers);
            s.put("unlimitedFavStickers", unlimitedFavStickers);
            s.put("unlimitedSavedGifs", unlimitedSavedGifs);
            s.put("hideFolderCounters", hideFolderCounters);
            s.put("removeMessageTail", removeMessageTail);
            s.put("simpleQuotes", simpleQuotes);
            s.put("stickerShape", stickerShape);
            s.put("addCommaAfterMention", addCommaAfterMention);
            s.put("doubleTapAction", doubleTapAction);
            s.put("disableStories", disableStories);
            s.put("hideAllChatsTab", hideAllChatsTab);
            s.put("hideContactsInDialogs", hideContactsInDialogs);
            s.put("hideSendAsButton", hideSendAsButton);
            s.put("hideReactions", hideReactions);
            s.put("centerActionBarTitle", centerActionBarTitle);
            s.put("hideActionBarStatus", hideActionBarStatus);
            s.put("hideDialogsSearchField", hideDialogsSearchField);
            s.put("hideShareButton", hideShareButton);
            s.put("hideStoriesInArchive", hideStoriesInArchive);
            s.put("disableUnarchiveSwipe", disableUnarchiveSwipe);
            s.put("archiveOnPull", archiveOnPull);
            s.put("disableRecentFiles", disableRecentFiles);
            s.put("hideSavedTags", hideSavedTags);
            s.put("skipOwnVoiceOnAutoplay", skipOwnVoiceOnAutoplay);
            s.put("disableWebAppFullscreen", disableWebAppFullscreen);
            s.put("disableLaunchAnimation", disableLaunchAnimation);
            s.put("launchAnimationDuration", launchAnimationDuration);
            s.put("shareWithoutSound", shareWithoutSound);
            s.put("showVoiceFileSize", showVoiceFileSize);
            s.put("openLinksInExternalBrowser", openLinksInExternalBrowser);
            s.put("stripBotLinkParams", stripBotLinkParams);
            s.put("recentOnlineDots", recentOnlineDots);
            s.put("skipBotSharePopup", skipBotSharePopup);
            s.put("quickRepeat", quickRepeat);
            s.put("disableQuickReaction", disableQuickReaction);
            s.put("multiForward", multiForward);
            s.put("disableDialogThumbnails", disableDialogThumbnails);
            s.put("hideKeyboardOnScroll", hideKeyboardOnScroll);
            s.put("disableVibration", disableVibration);
            s.put("disableProximitySensor", disableProximitySensor);
            s.put("gifPlaybackControl", gifPlaybackControl);
            s.put("openLinksWithoutConfirm", openLinksWithoutConfirm);
            s.put("revealSpoilersImmediately", revealSpoilersImmediately);
            s.put("showIdAndDcInProfile", showIdAndDcInProfile);
            s.put("ignoreMutedChatsInFolderCounters", ignoreMutedChatsInFolderCounters);
            s.put("disableSwipeToNextChannel", disableSwipeToNextChannel);
            s.put("showForwardDate", showForwardDate);
            s.put("sendLinksWithoutPreview", sendLinksWithoutPreview);
            s.put("disablePremiumStickersAnimation", disablePremiumStickersAnimation);
            s.put("hidePhoneNumber", hidePhoneNumber);
            s.put("disableMicCameraSwitch", disableMicCameraSwitch);
            s.put("anonymizeFilenames", anonymizeFilenames);
            s.put("disableReactionsAnimation", disableReactionsAnimation);
            s.put("photoViewerAutoRotate", photoViewerAutoRotate);
            s.put("disableFloatingDateOnScroll", disableFloatingDateOnScroll);
            s.put("disableSwipeBackInChat", disableSwipeBackInChat);
            s.put("useSystemFont", useSystemFont);
            s.put("hideCameraInAttach", hideCameraInAttach);
            s.put("disableGreetingSticker", disableGreetingSticker);
            s.put("hideSendGiftButton", hideSendGiftButton);
            s.put("disableNextVoiceAutoplay", disableNextVoiceAutoplay);
            s.put("hideSimilarChannels", hideSimilarChannels);
            s.put("goToFirstMessage", goToFirstMessage);
            s.put("stripExifOnSend", stripExifOnSend);
            s.put("tabStyle", tabStyle);
            s.put("messageFilters", messageFilters);
            s.put("tgWsProxyEnabled", tgWsProxyEnabled);
            s.put("tgWsProxyPort", tgWsProxyPort);
            s.put("tgWsDcMap", tgWsDcMap);
            s.put("tgWsStopInBg", tgWsStopInBg);
            s.put("cfProxyEnabled", cfProxyEnabled);
            s.put("cfProxyCustomDomain", cfProxyCustomDomain);
            s.put("cfProxyDomain", cfProxyDomain);
            s.put("cfWorkerEnabled", cfWorkerEnabled);
            s.put("cfWorkerDomains", cfWorkerDomains);
            s.put("emergencyProxy", emergencyProxy);
            s.put("voiceFilterMode", voiceFilterMode);
            s.put("voiceTranscribeMode", voiceTranscribeMode);
            s.put("sttApiUrl", sttApiUrl);
            s.put("sttApiKey", sttApiKey);
            s.put("sttModel", sttModel);
            s.put("translateProvider", translateProvider);
            s.put("translateTargetLang", translateTargetLang);
            s.put("translateApiUrl", translateApiUrl);
            s.put("translateApiKey", translateApiKey);
            s.put("translateModel", translateModel);
            s.put("translatePrompt", translatePrompt);
            s.put("lockArchive", lockArchive);
            s.put("flatDesign", flatDesign);
            s.put("squareFab", squareFab);
            s.put("customDialogsTitle", customDialogsTitle);
            s.put("bubbleRadius", org.telegram.messenger.SharedConfig.bubbleRadius);
            org.telegram.ui.ActionBar.Theme.ThemeInfo curTheme = org.telegram.ui.ActionBar.Theme.getCurrentTheme();
            if (curTheme != null && !android.text.TextUtils.isEmpty(curTheme.name)) {
                s.put("activeTheme", curTheme.name);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        return s;
    }

    private static String optStr(org.json.JSONObject s, String key, String fallback) {
        return (s == null || s.isNull(key)) ? fallback : s.optString(key, fallback);
    }

    public static synchronized void applySettingsJson(org.json.JSONObject s, long ts) {
        if (s == null) return;
        saveDeletedMessages = s.optBoolean("saveDeletedMessages", saveDeletedMessages);
        saveEditedMessages = s.optBoolean("saveEditedMessages", saveEditedMessages);
        deletedGhostIcon = s.optBoolean("deletedGhostIcon", deletedGhostIcon);
        unlimitedLocalFolders = s.optBoolean("unlimitedLocalFolders", unlimitedLocalFolders);
        trackLastSeenLocally = s.optBoolean("trackLastSeenLocally", trackLastSeenLocally);
        disableCloudDrafts = s.optBoolean("disableCloudDrafts", disableCloudDrafts);
        openAsJson = s.optBoolean("openAsJson", openAsJson);
        hideOnlineCounter = s.optBoolean("hideOnlineCounter", hideOnlineCounter);
        hideBlockedMessages = s.optBoolean("hideBlockedMessages", hideBlockedMessages);
        showOwnAvatarInGroups = s.optBoolean("showOwnAvatarInGroups", showOwnAvatarInGroups);
        autoArchiveNonContacts = s.optBoolean("autoArchiveNonContacts", autoArchiveNonContacts);
        sendWithoutFormatting = s.optBoolean("sendWithoutFormatting", sendWithoutFormatting);
        panguOnSend = s.optBoolean("panguOnSend", panguOnSend);
        panguOnReceive = s.optBoolean("panguOnReceive", panguOnReceive);
        zalgoFilter = s.optBoolean("zalgoFilter", zalgoFilter);
        blockBotWebApps = s.optBoolean("blockBotWebApps", blockBotWebApps);
        blockBotHtmlWidgets = s.optBoolean("blockBotHtmlWidgets", blockBotHtmlWidgets);
        disableLiquidGlass = s.optBoolean("disableLiquidGlass", disableLiquidGlass);
        disableAnimations = s.optBoolean("disableAnimations", disableAnimations);
        hideBottomTabBar = s.optBoolean("hideBottomTabBar", hideBottomTabBar);
        bottomTabOrder = optStr(s, "bottomTabOrder", bottomTabOrder);
        if (bottomTabOrder == null) bottomTabOrder = "news,chats,contacts,settings,calls,profile";
        hideBottomTabNews = s.optBoolean("hideBottomTabNews", hideBottomTabNews);
        hideBottomTabContacts = s.optBoolean("hideBottomTabContacts", hideBottomTabContacts);
        hideBottomTabSettings = s.optBoolean("hideBottomTabSettings", hideBottomTabSettings);
        hideBottomTabCalls = s.optBoolean("hideBottomTabCalls", hideBottomTabCalls);
        hideBottomTabProfile = s.optBoolean("hideBottomTabProfile", hideBottomTabProfile);
        hiddenFolderTabIds = optStr(s, "hiddenFolderTabIds", hiddenFolderTabIds);
        if (hiddenFolderTabIds == null) hiddenFolderTabIds = "";
        if (disableAnimations) {
            disableGooeyAvatarAnimation = true;
            disableLaunchAnimation = true;
            disablePremiumStickersAnimation = true;
            disableReactionsAnimation = true;
        }
        adblockEnabled = s.optBoolean("adblockEnabled", adblockEnabled);
        isScreenshotMode = s.optBoolean("screenshotMode", isScreenshotMode);
        localPremium = s.optBoolean("localPremium", localPremium);
        String localEmojiStatus = optStr(s, "localEmojiStatus", null);
        if (localEmojiStatus != null) {
            if (localEmojiStatus.isEmpty()) {
                localEmojiStatusDocumentId = 0;
            } else {
                try {
                    localEmojiStatusDocumentId = Long.parseLong(localEmojiStatus);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        showPollVotesAlways = s.optBoolean("showPollVotes", showPollVotesAlways);
        showForwardsCount = s.optBoolean("showForwardsCount", showForwardsCount);
        hidePremium = s.optBoolean("hidePremium", hidePremium);
        hidePremiumStar = s.optBoolean("hidePremiumStar", hidePremiumStar);
        disableVideoAvatars = s.optBoolean("disableVideoAvatars", disableVideoAvatars);
        avatarCorners = Math.max(0, Math.min(100, s.optInt("avatarCorners", avatarCorners)));
        disableProfileAvatarBlur = s.optBoolean("disableProfileAvatarBlur", disableProfileAvatarBlur);
        doNotSharePhoneNumber = s.optBoolean("doNotSharePhoneNumber", doNotSharePhoneNumber);
        disableProxyWhenVpn = s.optBoolean("disableProxyWhenVpn", disableProxyWhenVpn);
        animatePremiumAvatars = s.optBoolean("animatePremiumAvatars", animatePremiumAvatars);
        disableGooeyAvatarAnimation = s.optBoolean("disableGooeyAvatarAnimation", disableGooeyAvatarAnimation);
        summarizeButtonEnabled = s.optBoolean("summarizeButtonEnabled", summarizeButtonEnabled);
        customTitleUserName = s.optBoolean("customTitleUserName", customTitleUserName);
        useSystemFontInTitle = s.optBoolean("useSystemFontInTitle", useSystemFontInTitle);
        alwaysShowDownloadIcon = s.optBoolean("alwaysShowDownloadIcon", alwaysShowDownloadIcon);
        newYearHat = s.optBoolean("newYearHat", newYearHat);
        disableHeaderShadow = s.optBoolean("disableHeaderShadow", disableHeaderShadow);
        headerDecoration = Math.max(0, s.optInt("headerDecoration", headerDecoration));
        defaultVideoQuality = Math.max(0, s.optInt("defaultVideoQuality", defaultVideoQuality));
        customDoh = optStr(s, "customDoh", customDoh);
        useSystemDns = s.optBoolean("useSystemDns", useSystemDns);
        ipStrategy = Math.max(0, s.optInt("ipStrategy", ipStrategy));
        stickerRadius = Math.max(0, Math.min(100, s.optInt("stickerRadius", stickerRadius)));
        mediaRounding = Math.max(0, s.optInt("mediaRounding", mediaRounding));
        mediaRadius = Math.max(0, Math.min(100, s.optInt("mediaRadius", mediaRadius)));
        disableAiEditor = s.optBoolean("disableAiEditor", disableAiEditor);
        alwaysSendVideosInHD = s.optBoolean("alwaysSendVideosInHD", alwaysSendVideosInHD);
        hideMessageSeenTooltip = s.optBoolean("hideMessageSeenTooltip", hideMessageSeenTooltip);
        showSmallGif = s.optBoolean("showSmallGif", showSmallGif);
        disableGlobalSearch = s.optBoolean("disableGlobalSearch", disableGlobalSearch);
        disableDialogsFloatingButton = s.optBoolean("disableDialogsFloatingButton", disableDialogsFloatingButton);
        mediaPreview = s.optBoolean("mediaPreview", mediaPreview);
        disableUndo = s.optBoolean("disableUndo", disableUndo);
        disableNumberRounding = s.optBoolean("disableNumberRounding", disableNumberRounding);
        disableAutoWebLogin = s.optBoolean("disableAutoWebLogin", disableAutoWebLogin);
        disableNotificationBubbles = s.optBoolean("disableNotificationBubbles", disableNotificationBubbles);
        if (customDoh == null) customDoh = "";
        disableChannelWallpapers = s.optBoolean("disableChannelWallpapers", disableChannelWallpapers);
        allowCopyProtected = s.optBoolean("allowCopyProtected", allowCopyProtected);
        confirmCalls = s.optBoolean("confirmCalls", confirmCalls);
        ghostReadMessages = s.optBoolean("ghostReadMessages", ghostReadMessages);
        ghostReadStories = s.optBoolean("ghostReadStories", ghostReadStories);
        ghostTyping = s.optBoolean("ghostTyping", ghostTyping);
        ghostOnline = s.optBoolean("ghostOnline", ghostOnline);
        ghostReadOnReply = s.optBoolean("ghostReadOnReply", ghostReadOnReply);
        ghostUsers = s.optBoolean("ghostUsers", ghostUsers);
        ghostGroups = s.optBoolean("ghostGroups", ghostGroups);
        ghostChannels = s.optBoolean("ghostChannels", ghostChannels);
        showMessageId = s.optBoolean("showMessageId", showMessageId);
        editedMark = optStr(s, "editedMark", editedMark);
        deletedMark = optStr(s, "deletedMark", deletedMark);
        if (editedMark == null) editedMark = "";
        if (deletedMark == null) deletedMark = "";
        showServiceTime = s.optBoolean("showServiceTime", showServiceTime);
        unlimitedRecentStickers = s.optBoolean("unlimitedRecentStickers", unlimitedRecentStickers);
        unlimitedFavStickers = s.optBoolean("unlimitedFavStickers", unlimitedFavStickers);
        unlimitedSavedGifs = s.optBoolean("unlimitedSavedGifs", unlimitedSavedGifs);
        hideFolderCounters = s.optBoolean("hideFolderCounters", hideFolderCounters);
        removeMessageTail = s.optBoolean("removeMessageTail", removeMessageTail);
        simpleQuotes = s.optBoolean("simpleQuotes", simpleQuotes);
        stickerShape = s.optInt("stickerShape", stickerShape);
        addCommaAfterMention = s.optBoolean("addCommaAfterMention", addCommaAfterMention);
        doubleTapAction = s.optInt("doubleTapAction", doubleTapAction);
        disableStories = s.optBoolean("disableStories", disableStories);
        hideAllChatsTab = s.optBoolean("hideAllChatsTab", hideAllChatsTab);
        hideContactsInDialogs = s.optBoolean("hideContactsInDialogs", hideContactsInDialogs);
        hideSendAsButton = s.optBoolean("hideSendAsButton", hideSendAsButton);
        hideReactions = s.optBoolean("hideReactions", hideReactions);
        centerActionBarTitle = s.optBoolean("centerActionBarTitle", centerActionBarTitle);
        hideActionBarStatus = s.optBoolean("hideActionBarStatus", hideActionBarStatus);
        hideDialogsSearchField = s.optBoolean("hideDialogsSearchField", hideDialogsSearchField);
        hideShareButton = s.optBoolean("hideShareButton", hideShareButton);
        hideStoriesInArchive = s.optBoolean("hideStoriesInArchive", hideStoriesInArchive);
        disableUnarchiveSwipe = s.optBoolean("disableUnarchiveSwipe", disableUnarchiveSwipe);
        archiveOnPull = s.optBoolean("archiveOnPull", archiveOnPull);
        disableRecentFiles = s.optBoolean("disableRecentFiles", disableRecentFiles);
        hideSavedTags = s.optBoolean("hideSavedTags", hideSavedTags);
        skipOwnVoiceOnAutoplay = s.optBoolean("skipOwnVoiceOnAutoplay", skipOwnVoiceOnAutoplay);
        disableWebAppFullscreen = s.optBoolean("disableWebAppFullscreen", disableWebAppFullscreen);
        disableLaunchAnimation = s.optBoolean("disableLaunchAnimation", disableLaunchAnimation);
        launchAnimationDuration = Math.max(200, Math.min(1500, s.optInt("launchAnimationDuration", launchAnimationDuration)));
        shareWithoutSound = s.optBoolean("shareWithoutSound", shareWithoutSound);
        showVoiceFileSize = s.optBoolean("showVoiceFileSize", showVoiceFileSize);
        openLinksInExternalBrowser = s.optBoolean("openLinksInExternalBrowser", openLinksInExternalBrowser);
        stripBotLinkParams = s.optBoolean("stripBotLinkParams", stripBotLinkParams);
        recentOnlineDots = s.optBoolean("recentOnlineDots", recentOnlineDots);
        skipBotSharePopup = s.optBoolean("skipBotSharePopup", skipBotSharePopup);
        quickRepeat = s.optBoolean("quickRepeat", quickRepeat);
        disableQuickReaction = s.optBoolean("disableQuickReaction", disableQuickReaction);
        multiForward = s.optBoolean("multiForward", multiForward);
        disableDialogThumbnails = s.optBoolean("disableDialogThumbnails", disableDialogThumbnails);
        hideKeyboardOnScroll = s.optBoolean("hideKeyboardOnScroll", hideKeyboardOnScroll);
        disableVibration = s.optBoolean("disableVibration", disableVibration);
        disableProximitySensor = s.optBoolean("disableProximitySensor", disableProximitySensor);
        gifPlaybackControl = s.optBoolean("gifPlaybackControl", gifPlaybackControl);
        openLinksWithoutConfirm = s.optBoolean("openLinksWithoutConfirm", openLinksWithoutConfirm);
        revealSpoilersImmediately = s.optBoolean("revealSpoilersImmediately", revealSpoilersImmediately);
        showIdAndDcInProfile = s.optBoolean("showIdAndDcInProfile", showIdAndDcInProfile);
        ignoreMutedChatsInFolderCounters = s.optBoolean("ignoreMutedChatsInFolderCounters", ignoreMutedChatsInFolderCounters);
        disableSwipeToNextChannel = s.optBoolean("disableSwipeToNextChannel", disableSwipeToNextChannel);
        showForwardDate = s.optBoolean("showForwardDate", showForwardDate);
        sendLinksWithoutPreview = s.optBoolean("sendLinksWithoutPreview", sendLinksWithoutPreview);
        disablePremiumStickersAnimation = s.optBoolean("disablePremiumStickersAnimation", disablePremiumStickersAnimation);
        hidePhoneNumber = s.optBoolean("hidePhoneNumber", hidePhoneNumber);
        disableMicCameraSwitch = s.optBoolean("disableMicCameraSwitch", disableMicCameraSwitch);
        anonymizeFilenames = s.optBoolean("anonymizeFilenames", anonymizeFilenames);
        disableReactionsAnimation = s.optBoolean("disableReactionsAnimation", disableReactionsAnimation);
        photoViewerAutoRotate = s.optBoolean("photoViewerAutoRotate", photoViewerAutoRotate);
        disableFloatingDateOnScroll = s.optBoolean("disableFloatingDateOnScroll", disableFloatingDateOnScroll);
        disableSwipeBackInChat = s.optBoolean("disableSwipeBackInChat", disableSwipeBackInChat);
        useSystemFont = s.optBoolean("useSystemFont", useSystemFont);
        hideCameraInAttach = s.optBoolean("hideCameraInAttach", hideCameraInAttach);
        disableGreetingSticker = s.optBoolean("disableGreetingSticker", disableGreetingSticker);
        hideSendGiftButton = s.optBoolean("hideSendGiftButton", hideSendGiftButton);
        disableNextVoiceAutoplay = s.optBoolean("disableNextVoiceAutoplay", disableNextVoiceAutoplay);
        hideSimilarChannels = s.optBoolean("hideSimilarChannels", hideSimilarChannels);
        goToFirstMessage = s.optBoolean("goToFirstMessage", goToFirstMessage);
        stripExifOnSend = s.optBoolean("stripExifOnSend", stripExifOnSend);
        tabStyle = s.optInt("tabStyle", tabStyle);
        messageFilters = optStr(s, "messageFilters", messageFilters);
        rebuildMessageFilters();
        tgWsProxyEnabled = s.optBoolean("tgWsProxyEnabled", tgWsProxyEnabled);
        int incomingPort = s.optInt("tgWsProxyPort", tgWsProxyPort);
        tgWsProxyPort = (incomingPort >= 1 && incomingPort <= 65535) ? incomingPort : tgWsProxyPort;
        tgWsDcMap = optStr(s, "tgWsDcMap", tgWsDcMap);
        tgWsStopInBg = s.optBoolean("tgWsStopInBg", tgWsStopInBg);
        cfProxyEnabled = s.optBoolean("cfProxyEnabled", cfProxyEnabled);
        cfProxyCustomDomain = s.optBoolean("cfProxyCustomDomain", cfProxyCustomDomain);
        cfProxyDomain = optStr(s, "cfProxyDomain", cfProxyDomain);
        cfWorkerEnabled = s.optBoolean("cfWorkerEnabled", cfWorkerEnabled);
        cfWorkerDomains = optStr(s, "cfWorkerDomains", cfWorkerDomains);
        emergencyProxy = optStr(s, "emergencyProxy", emergencyProxy);
        voiceFilterMode = Math.max(0, Math.min(NovagramVoiceFilter.MODE_COUNT - 1, s.optInt("voiceFilterMode", voiceFilterMode)));
        NovagramVoiceFilter.activeMode = voiceFilterMode;
        voiceTranscribeMode = (s.optInt("voiceTranscribeMode", voiceTranscribeMode) == 2) ? 2 : 0;
        if (s.has("sttApiUrl")) sttApiUrl = optStr(s, "sttApiUrl", sttApiUrl);
        if (s.has("sttApiKey")) sttApiKey = optStr(s, "sttApiKey", sttApiKey);
        if (s.has("sttModel")) sttModel = optStr(s, "sttModel", sttModel);
        translateProvider = Math.max(0, Math.min(2, s.optInt("translateProvider", translateProvider)));
        if (s.has("translateTargetLang")) translateTargetLang = optStr(s, "translateTargetLang", translateTargetLang);
        if (s.has("translateApiUrl")) translateApiUrl = optStr(s, "translateApiUrl", translateApiUrl);
        if (s.has("translateApiKey")) translateApiKey = optStr(s, "translateApiKey", translateApiKey);
        if (s.has("translateModel")) translateModel = optStr(s, "translateModel", translateModel);
        if (s.has("translatePrompt")) translatePrompt = optStr(s, "translatePrompt", translatePrompt);
        lockArchive = s.optBoolean("lockArchive", lockArchive);
        flatDesign = s.optBoolean("flatDesign", flatDesign);
        squareFab = s.optBoolean("squareFab", squareFab);
        if (s.has("customDialogsTitle")) customDialogsTitle = optStr(s, "customDialogsTitle", customDialogsTitle);
        if (s.has("bubbleRadius")) {
            int incomingBr = s.optInt("bubbleRadius", org.telegram.messenger.SharedConfig.bubbleRadius);
            if (incomingBr >= 0) {
                int br = Math.min(100, incomingBr);
                if (br != org.telegram.messenger.SharedConfig.bubbleRadius) {
                    org.telegram.messenger.SharedConfig.bubbleRadius = br;
                    org.telegram.messenger.MessagesController.getGlobalMainSettings().edit()
                            .putInt("bubbleRadius", br).apply();
                }
            }
        }
        if (disableAnimations) {
            disableGooeyAvatarAnimation = true;
            disableLaunchAnimation = true;
            disablePremiumStickersAnimation = true;
            disableReactionsAnimation = true;
        }
        org.telegram.utils.glass.GlassEngine.getCurrentGlassSettings();
        final String incomingTheme = optStr(s, "activeTheme", "");
        applyingExternalSettings = true;
        try {
            saveConfig();
        } finally {
            applyingExternalSettings = false;
        }
        if (ts > 0 && ApplicationLoader.applicationContext != null) {
            settingsUpdatedAt = ts;
            ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putLong(KEY_SETTINGS_TS, ts)
                    .putString(KEY_SETTINGS_SNAPSHOT, lastSyncedSettingsSnapshot)
                    .apply();
        }
        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
            org.telegram.tgnet.TLRPC.User self = org.telegram.messenger.UserConfig.getInstance(
                    org.telegram.messenger.UserConfig.selectedAccount).getCurrentUser();
            applyLocalEmojiStatus(self);
            if (self != null) {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.userEmojiStatusUpdated, self);
            }
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged);
            if (!android.text.TextUtils.isEmpty(incomingTheme)) {
                org.telegram.ui.ActionBar.Theme.ThemeInfo target = org.telegram.ui.ActionBar.Theme.getTheme(incomingTheme);
                org.telegram.ui.ActionBar.Theme.ThemeInfo cur = org.telegram.ui.ActionBar.Theme.getCurrentTheme();
                if (target != null && (cur == null || !target.name.equals(cur.name))) {
                    org.telegram.ui.ActionBar.Theme.applyTheme(target, target.isDark());
                    persistSyncSettingsSnapshot(buildSyncSettingsSnapshot());
                }
            }
        });
    }

}
