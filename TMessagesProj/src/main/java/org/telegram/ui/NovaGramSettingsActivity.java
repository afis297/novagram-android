package org.telegram.ui;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.novagram.NovagramConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

public class NovaGramSettingsActivity extends UniversalFragment {

    private static final int BUTTON_POLL_VOTES = 1;
    private static final int BUTTON_FORWARDS_COUNT = 2;
    private static final int BUTTON_HIDE_PREMIUM_STAR = 3;
    private static final int BUTTON_HIDE_PREMIUM = 4;
    private static final int BUTTON_DISABLE_VIDEO_AVATARS = 5;
    private static final int BUTTON_DISABLE_WALLPAPERS = 6;
    private static final int BUTTON_ALLOW_COPY_PROTECTED = 7;
    private static final int BUTTON_CONFIRM_CALLS = 8;
    private static final int BUTTON_CONFIRM_MEDIA = 9;
    private static final int BUTTON_SHOW_SECONDS = 10;
    private static final int BUTTON_STICKER_SIZE = 11;
    private static final int BUTTON_GIF_SIZE = 12;
    private static final int BUTTON_SCREENSHOT_MODE = 13;
    private static final int BUTTON_ADBLOCK = 14;
    private static final int BUTTON_OFFLINE_MODE = 15;
    private static final int BUTTON_UI_RADIUS = 16;
    private static final int BUTTON_SAVE_DELETED = 17;
    private static final int BUTTON_SAVE_EDITED = 18;
    private static final int BUTTON_PER_CHAT = 19;
    private static final int BUTTON_LOCAL_PREMIUM = 20;
    private static final int BUTTON_SYNC_ALL = 21;
    private static final int BUTTON_CUSTOM_TITLE = 22;
    private static final int BUTTON_GHOST_READ = 23;
    private static final int BUTTON_GHOST_TYPING = 24;
    private static final int BUTTON_GHOST_ONLINE = 25;
    private static final int BUTTON_GHOST_STORIES = 26;
    private static final int BUTTON_GHOST_READ_ON_REPLY = 27;
    private static final int BUTTON_GHOST_USERS = 28;
    private static final int BUTTON_GHOST_GROUPS = 29;
    private static final int BUTTON_GHOST_CHANNELS = 30;

    @Override
    protected CharSequence getTitle() {
        return LocaleController.getString(R.string.NovagramTitle);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        // Header: Chat
        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramSectionChat)));

        items.add(UItem.asCheck(BUTTON_POLL_VOTES, LocaleController.getString(R.string.NovagramPollVotes))
                .setChecked(NovagramConfig.showPollVotesAlways));

        items.add(UItem.asCheck(BUTTON_FORWARDS_COUNT, LocaleController.getString(R.string.NovagramForwardsCount))
                .setChecked(NovagramConfig.showForwardsCount));

        items.add(UItem.asCheck(BUTTON_HIDE_PREMIUM_STAR, LocaleController.getString(R.string.NovagramHidePremiumStar))
                .setChecked(NovagramConfig.hidePremiumStar));

        items.add(UItem.asCheck(BUTTON_HIDE_PREMIUM, LocaleController.getString(R.string.NovagramHidePremium))
                .setChecked(NovagramConfig.hidePremium));

        items.add(UItem.asCheck(BUTTON_DISABLE_VIDEO_AVATARS, LocaleController.getString(R.string.NovagramDisableVideoAvatars))
                .setChecked(NovagramConfig.disableVideoAvatars));

        items.add(UItem.asCheck(BUTTON_DISABLE_WALLPAPERS, LocaleController.getString(R.string.NovagramDisableChannelWallpapers))
                .setChecked(NovagramConfig.disableChannelWallpapers));

        items.add(UItem.asCheck(BUTTON_ALLOW_COPY_PROTECTED, LocaleController.getString(R.string.NovagramAllowCopyProtected))
                .setChecked(NovagramConfig.allowCopyProtected));

        items.add(UItem.asCheck(BUTTON_LOCAL_PREMIUM, "Local Telegram Premium")
                .setChecked(NovagramConfig.localPremium));

        items.add(UItem.asCheck(BUTTON_CONFIRM_CALLS, LocaleController.getString(R.string.NovagramConfirmCalls))
                .setChecked(NovagramConfig.confirmCalls));

        items.add(UItem.asCheck(BUTTON_CONFIRM_MEDIA, LocaleController.getString(R.string.NovagramConfirmMedia))
                .setChecked(NovagramConfig.confirmSendMediaMessages));

        items.add(UItem.asCheck(BUTTON_SHOW_SECONDS, LocaleController.getString(R.string.NovagramShowSeconds))
                .setChecked(NovagramConfig.showSecondsInMessages));

        items.add(UItem.asShadow(null));

        // Header: Appearance
        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramSectionAppearance)));

        items.add(UItem.asButton(BUTTON_STICKER_SIZE, LocaleController.getString(R.string.NovagramStickerSize), scaleText(NovagramConfig.stickerScale)));
        items.add(UItem.asButton(BUTTON_GIF_SIZE, LocaleController.getString(R.string.NovagramGifSize), scaleText(NovagramConfig.gifScale)));

        items.add(UItem.asButton(BUTTON_UI_RADIUS, LocaleController.getString(R.string.NovagramUiRadius), uiRadiusText(SharedConfig.uiRadius)));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramUiRadiusInfo)));

        items.add(UItem.asButton(BUTTON_CUSTOM_TITLE, "Заголовок списка чатов",
                android.text.TextUtils.isEmpty(NovagramConfig.customDialogsTitle) ? "По умолчанию" : NovagramConfig.customDialogsTitle));

        items.add(UItem.asShadow(null));

        // Header: Offline mode
        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramSectionOffline)));

        final org.telegram.novagram.NovagramOfflineCache offlineCache =
                org.telegram.novagram.NovagramOfflineCache.getInstance();
        final String chatCountText = LocaleController.formatString(R.string.NovagramOfflinePerChat,
                offlineCache.getLimitMessagesPerChat());
        items.add(UItem.asButton(BUTTON_OFFLINE_MODE, LocaleController.getString(R.string.NovagramOfflineChatsCache), chatCountText));

        items.add(UItem.asShadow(null));

        // Header: Privacy
        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramSectionPrivacy)));

        items.add(UItem.asCheck(BUTTON_SCREENSHOT_MODE, LocaleController.getString(R.string.NovagramScreenshotMode))
                .setChecked(NovagramConfig.isScreenshotMode));

        items.add(UItem.asCheck(BUTTON_ADBLOCK, LocaleController.getString(R.string.NovagramAdblock))
                .setChecked(NovagramConfig.adblockEnabled));

        items.add(UItem.asCheck(BUTTON_SAVE_DELETED, LocaleController.getString(R.string.NovagramSaveDeleted))
                .setChecked(NovagramConfig.saveDeletedMessages));

        items.add(UItem.asCheck(BUTTON_SAVE_EDITED, LocaleController.getString(R.string.NovagramSaveEdited))
                .setChecked(NovagramConfig.saveEditedMessages));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramSaveEditedInfo)));

        items.add(UItem.asButton(BUTTON_PER_CHAT, LocaleController.getString(R.string.NovagramPerChatTitle)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asButton(BUTTON_SYNC_ALL, LocaleController.getString(R.string.NovagramKeepSync)));
        items.add(UItem.asShadow(null));

        // Header: Ghost Mode
        items.add(UItem.asHeader("Режим призрака"));
        items.add(UItem.asCheck(BUTTON_GHOST_READ, "Не читать сообщения").setChecked(NovagramConfig.ghostReadMessages));
        items.add(UItem.asCheck(BUTTON_GHOST_TYPING, "Скрывать набор текста").setChecked(NovagramConfig.ghostTyping));
        items.add(UItem.asCheck(BUTTON_GHOST_ONLINE, "Скрывать статус «в сети»").setChecked(NovagramConfig.ghostOnline));
        items.add(UItem.asCheck(BUTTON_GHOST_STORIES, "Не просматривать истории").setChecked(NovagramConfig.ghostReadStories));
        items.add(UItem.asCheck(BUTTON_GHOST_READ_ON_REPLY, "Читать при ответе").setChecked(NovagramConfig.ghostReadOnReply));
        items.add(UItem.asCheck(BUTTON_GHOST_USERS, "В личных чатах").setChecked(NovagramConfig.ghostUsers));
        items.add(UItem.asCheck(BUTTON_GHOST_GROUPS, "В группах").setChecked(NovagramConfig.ghostGroups));
        items.add(UItem.asCheck(BUTTON_GHOST_CHANNELS, "В каналах").setChecked(NovagramConfig.ghostChannels));
        items.add(UItem.asShadow(null));
    }

    /** "Default (100%)" style subtext shared by the sticker and GIF size rows. */
    private CharSequence scaleText(float scale) {
        int percent = Math.round(scale * 100);
        return LocaleController.formatString(R.string.NovagramScalePercent, percent);
    }

    /** Human label for the configured interface corner radius. */
    private CharSequence uiRadiusText(int radius) {
        if (radius <= 0) {
            return LocaleController.getString(R.string.NovagramUiRadiusDefault);
        }
        int titleId;
        if (radius <= 8) titleId = R.string.NovagramUiRadiusSquare;
        else if (radius <= 14) titleId = R.string.NovagramUiRadiusStandard;
        else if (radius <= 18) titleId = R.string.NovagramUiRadiusStrong;
        else titleId = R.string.NovagramUiRadiusMaximum;
        return LocaleController.formatString(R.string.NovagramRadiusWithDp,
                LocaleController.getString(titleId), radius);
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (getParentActivity() == null || getParentActivity().isFinishing()) {
            return;
        }

        switch (item.id) {
            case BUTTON_POLL_VOTES:
                NovagramConfig.setShowPollVotesAlways(!NovagramConfig.showPollVotesAlways);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                break;

            case BUTTON_FORWARDS_COUNT:
                NovagramConfig.setShowForwardsCount(!NovagramConfig.showForwardsCount);
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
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
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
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

            case BUTTON_UI_RADIUS: {
                if (getParentActivity() == null) return;
                final int[] values = {0, 8, 14, 18, 24};
                CharSequence[] options = new CharSequence[values.length];
                for (int i = 0; i < values.length; i++) {
                    options[i] = uiRadiusText(values[i]);
                }
                AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                builder.setTitle(LocaleController.getString(R.string.NovagramUiRadius));
                builder.setItems(options, (dialog, which) -> {
                    SharedConfig.uiRadius = values[which];
                    ApplicationLoader.applicationContext
                            .getSharedPreferences("mainconfig", Context.MODE_PRIVATE)
                            .edit().putInt("uiRadius", values[which]).apply();
                    Theme.reloadAllResources(null);
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                });
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                showDialog(builder.create());
                break;
            }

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
                CharSequence[] options = new CharSequence[]{"По умолчанию", "NovaGram", "Telegram", "Свой текст..."};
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

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
