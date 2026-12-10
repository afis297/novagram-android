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
    private static final String KEY_DISABLE_CHANNEL_WALLPAPERS = "disable_channel_wallpapers";
    private static final String KEY_ALLOW_COPY_PROTECTED = "allow_copy_protected";
    private static final String KEY_CONFIRM_CALLS = "confirm_calls";
    private static final String KEY_SAVE_DELETED_MESSAGES = "save_deleted_messages";
    private static final String KEY_SAVE_EDITED_MESSAGES = "save_edited_messages";
    private static final String KEY_LOCAL_PREMIUM = "local_premium";
    private static final String KEY_SETTINGS_TS = "settings_ts";
    private static final String KEY_CUSTOM_TITLE = "custom_dialogs_title";
    private static final String KEY_GHOST_READ = "ghost_read_messages";
    private static final String KEY_GHOST_STORIES = "ghost_read_stories";
    private static final String KEY_GHOST_TYPING = "ghost_typing";
    private static final String KEY_GHOST_ONLINE = "ghost_online";
    private static final String KEY_GHOST_READ_ON_REPLY = "ghost_read_on_reply";
    private static final String KEY_GHOST_USERS = "ghost_users";
    private static final String KEY_GHOST_GROUPS = "ghost_groups";
    private static final String KEY_GHOST_CHANNELS = "ghost_channels";

    // State
    public static boolean showSecondsInMessages = false;
    public static boolean confirmSendMediaMessages = false;
    public static boolean isScreenshotMode = false;
    public static boolean saveDeletedMessages = true;
    public static boolean saveEditedMessages = true;
    public static boolean localPremium = true;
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
    public static boolean disableChannelWallpapers = false;
    public static boolean allowCopyProtected = false;
    public static boolean confirmCalls = false;

    private static final String[] MASKED_NAMES = {
        "Alex", "Jordan", "Taylor", "Morgan",
        "Sam", "Chris", "Pat", "Robin",
        "Casey", "Riley", "Jamie", "Avery"
    };

    public static void loadConfig() {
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
            disableChannelWallpapers = prefs.getBoolean(KEY_DISABLE_CHANNEL_WALLPAPERS, false);
            allowCopyProtected = prefs.getBoolean(KEY_ALLOW_COPY_PROTECTED, false);
            confirmCalls = prefs.getBoolean(KEY_CONFIRM_CALLS, false);
            saveDeletedMessages = prefs.getBoolean(KEY_SAVE_DELETED_MESSAGES, true);
            saveEditedMessages = prefs.getBoolean(KEY_SAVE_EDITED_MESSAGES, true);
            localPremium = prefs.getBoolean(KEY_LOCAL_PREMIUM, true);
            settingsUpdatedAt = prefs.getLong(KEY_SETTINGS_TS, 0L);
            customDialogsTitle = prefs.getString(KEY_CUSTOM_TITLE, "");
            ghostReadMessages = prefs.getBoolean(KEY_GHOST_READ, false);
            ghostReadStories = prefs.getBoolean(KEY_GHOST_STORIES, false);
            ghostTyping = prefs.getBoolean(KEY_GHOST_TYPING, false);
            ghostOnline = prefs.getBoolean(KEY_GHOST_ONLINE, false);
            ghostReadOnReply = prefs.getBoolean(KEY_GHOST_READ_ON_REPLY, false);
            ghostUsers = prefs.getBoolean(KEY_GHOST_USERS, true);
            ghostGroups = prefs.getBoolean(KEY_GHOST_GROUPS, true);
            ghostChannels = prefs.getBoolean(KEY_GHOST_CHANNELS, true);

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
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static void saveConfig() {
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
            editor.putBoolean(KEY_DISABLE_CHANNEL_WALLPAPERS, disableChannelWallpapers);
            editor.putBoolean(KEY_ALLOW_COPY_PROTECTED, allowCopyProtected);
            editor.putBoolean(KEY_CONFIRM_CALLS, confirmCalls);
            editor.putBoolean(KEY_SAVE_DELETED_MESSAGES, saveDeletedMessages);
            editor.putBoolean(KEY_SAVE_EDITED_MESSAGES, saveEditedMessages);
            editor.putBoolean(KEY_LOCAL_PREMIUM, localPremium);
            editor.putString(KEY_CUSTOM_TITLE, customDialogsTitle != null ? customDialogsTitle : "");
            editor.putBoolean(KEY_GHOST_READ, ghostReadMessages);
            editor.putBoolean(KEY_GHOST_STORIES, ghostReadStories);
            editor.putBoolean(KEY_GHOST_TYPING, ghostTyping);
            editor.putBoolean(KEY_GHOST_ONLINE, ghostOnline);
            editor.putBoolean(KEY_GHOST_READ_ON_REPLY, ghostReadOnReply);
            editor.putBoolean(KEY_GHOST_USERS, ghostUsers);
            editor.putBoolean(KEY_GHOST_GROUPS, ghostGroups);
            editor.putBoolean(KEY_GHOST_CHANNELS, ghostChannels);
            settingsUpdatedAt = System.currentTimeMillis();
            editor.putLong(KEY_SETTINGS_TS, settingsUpdatedAt);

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
        String name = MASKED_NAMES[Math.abs(hash) % MASKED_NAMES.length];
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

    public static boolean isAdblockWhitelisted(long peerId) {
        return adblockWhitelist.contains(peerId);
    }

    public static void toggleAdblockWhitelist(long peerId) {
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

    public static void setCustomDialogsTitle(String title) {
        String clean = title != null ? title.trim() : "";
        if (!clean.equals(customDialogsTitle)) {
            customDialogsTitle = clean;
            saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        }
    }

    public static org.json.JSONObject exportSettingsJson() {
        org.json.JSONObject s = new org.json.JSONObject();
        try {
            s.put("saveDeletedMessages", saveDeletedMessages);
            s.put("saveEditedMessages", saveEditedMessages);
            s.put("adblockEnabled", adblockEnabled);
            s.put("screenshotMode", isScreenshotMode);
            s.put("localPremium", localPremium);
            s.put("showPollVotes", showPollVotesAlways);
            s.put("showForwardsCount", showForwardsCount);
            s.put("hidePremium", hidePremium);
            s.put("hidePremiumStar", hidePremiumStar);
            s.put("disableVideoAvatars", disableVideoAvatars);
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
        } catch (Exception e) {
            FileLog.e(e);
        }
        return s;
    }

    public static void applySettingsJson(org.json.JSONObject s, long ts) {
        if (s == null) return;
        saveDeletedMessages = s.optBoolean("saveDeletedMessages", saveDeletedMessages);
        saveEditedMessages = s.optBoolean("saveEditedMessages", saveEditedMessages);
        adblockEnabled = s.optBoolean("adblockEnabled", adblockEnabled);
        isScreenshotMode = s.optBoolean("screenshotMode", isScreenshotMode);
        localPremium = s.optBoolean("localPremium", localPremium);
        showPollVotesAlways = s.optBoolean("showPollVotes", showPollVotesAlways);
        showForwardsCount = s.optBoolean("showForwardsCount", showForwardsCount);
        hidePremium = s.optBoolean("hidePremium", hidePremium);
        hidePremiumStar = s.optBoolean("hidePremiumStar", hidePremiumStar);
        disableVideoAvatars = s.optBoolean("disableVideoAvatars", disableVideoAvatars);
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
        saveConfig();
        if (ts > 0 && ApplicationLoader.applicationContext != null) {
            settingsUpdatedAt = ts;
            ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putLong(KEY_SETTINGS_TS, ts).apply();
        }
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged);
    }

    public static String formatEditedMessage(String newMessage, String oldMessage) {
        if (oldMessage == null || oldMessage.isEmpty()) {
            return newMessage;
        }
        if (newMessage == null) {
            newMessage = "";
        }
        if (newMessage.equals(oldMessage)) {
            return newMessage;
        }
        String marker = "\n\n✏️ [Было: ";
        if (newMessage.contains(marker)) {
            return newMessage;
        }
        if (oldMessage.contains(marker)) {
            int idx = oldMessage.indexOf(marker);
            String prevText = oldMessage.substring(0, idx);
            String existingHistory = oldMessage.substring(idx);
            return newMessage + existingHistory + "\n✏️ [Было: " + prevText + "]";
        } else {
            return newMessage + marker + oldMessage + "]";
        }
    }
}
