package org.telegram.ui;

import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.novagram.NovagramKeepConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

/**
 * Picks which chats keep deleted and edited messages, overriding the global switches.
 *
 * <p>Every chat starts as "inherit". A row edits one chat: inherit / always keep / never keep.
 * Chats with an explicit override are listed first so the screen stays usable with hundreds of
 * dialogs.
 */
public class NovagramKeepMessagesActivity extends UniversalFragment {

    private static final int CHAT_ROW_ID_BASE = 300000;
    private static final int BUTTON_SYNC = 1;
    /** Same pairing port the desktop tag sync uses. */
    private static final int DEFAULT_SYNC_PORT = 24545;

    private final ArrayList<TLRPC.Dialog> dialogs = new ArrayList<>();
    private final ArrayList<UItem> chatItems = new ArrayList<>();

    @Override
    protected CharSequence getTitle() {
        return LocaleController.getString(R.string.NovagramPerChatTitle);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        loadDialogs();
        chatItems.clear();

        items.add(UItem.asButton(BUTTON_SYNC, LocaleController.getString(R.string.NovagramKeepSync)));
        items.add(UItem.asShadow(LocaleController.getString(R.string.NovagramKeepSyncInfo)));
        items.add(UItem.asShadow(null));

        ArrayList<TLRPC.Dialog> overridden = new ArrayList<>();
        ArrayList<TLRPC.Dialog> rest = new ArrayList<>();
        for (TLRPC.Dialog dialog : dialogs) {
            if (NovagramKeepConfig.hasOverride(dialog.id) || NovagramKeepConfig.hasGhostOverride(dialog.id)) {
                overridden.add(dialog);
            } else {
                rest.add(dialog);
            }
        }

        if (!overridden.isEmpty()) {
            items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramPerChatExceptions)));
            int index = 0;
            for (TLRPC.Dialog dialog : overridden) {
                UItem item = buildChatItem(dialog, index++);
                if (item != null) {
                    items.add(item);
                    chatItems.add(item);
                }
            }
            items.add(UItem.asShadow(null));
        }

        items.add(UItem.asHeader(LocaleController.getString(R.string.NovagramPerChatAllChats)));
        int index = overridden.size();
        for (TLRPC.Dialog dialog : rest) {
            UItem item = buildChatItem(dialog, index++);
            if (item != null) {
                items.add(item);
                chatItems.add(item);
            }
        }
    }

    private UItem buildChatItem(TLRPC.Dialog dialog, int index) {
        final int account = UserConfig.selectedAccount;
        CharSequence name = peerName(account, dialog.id);
        if (TextUtils.isEmpty(name)) {
            return null;
        }
        final int ghostMode = NovagramKeepConfig.getGhostMode(dialog.id);
        String subtitleStr = LocaleController.formatString(
                R.string.NovagramOffSavingRules,
                savingModeText(NovagramKeepConfig.getDeletedMode(dialog.id)),
                savingModeText(NovagramKeepConfig.getEditedMode(dialog.id)));
        if (ghostMode == 1) {
            subtitleStr += " • Призрак: всегда";
        } else if (ghostMode == 2) {
            subtitleStr += " • Призрак: выкл";
        }
        CharSequence subtitle = subtitleStr;
        final long dialogId = dialog.id;
        UItem item = UItem.asButton(CHAT_ROW_ID_BASE + index, name, subtitle);
        item.object = dialogId;
        return item;
    }

    private void loadDialogs() {
        final ArrayList<TLRPC.Dialog> all = MessagesController.getInstance(UserConfig.selectedAccount).getAllDialogs();
        dialogs.clear();
        if (all == null) {
            return;
        }
        for (TLRPC.Dialog dialog : all) {
            if (dialog == null || dialog.id == 0 || DialogObject.isEncryptedDialog(dialog.id)) {
                continue;
            }
            dialogs.add(dialog);
        }
        // Names come from the controller and change with the language, so sort at bind time.
        final int account = UserConfig.selectedAccount;
        Collections.sort(dialogs, Comparator.comparing(
                d -> String.valueOf(peerName(account, d.id)),
                String.CASE_INSENSITIVE_ORDER));
    }

    /** Dialog title, honouring the anti-leak masking used across the app. */
    private String peerName(int account, long dialogId) {
        if (org.telegram.novagram.NovagramConfig.isScreenshotMode) {
            boolean isUser = dialogId > 0;
            boolean isChannel = false;
            if (dialogId < 0) {
                try {
                    TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-dialogId);
                    isChannel = chat != null && org.telegram.messenger.ChatObject.isChannel(chat);
                } catch (Throwable ignored) {
                }
            }
            return org.telegram.novagram.NovagramConfig.getMaskedName(dialogId, isUser, isChannel);
        }
        String name = MessagesController.getInstance(account).getPeerName(dialogId);
        return name != null ? name : String.valueOf(dialogId);
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (getParentActivity() == null || getParentActivity().isFinishing()) {
            return;
        }
        if (item.id == BUTTON_SYNC) {
            showSyncDialog();
            return;
        }
        if (item.id < CHAT_ROW_ID_BASE || !(item.object instanceof Long)) {
            return;
        }
        final long dialogId = (Long) item.object;
        CharSequence[] options = new CharSequence[]{
                LocaleController.getString(R.string.NovagramOffSavingDeleted) + ": "
                        + savingModeText(NovagramKeepConfig.getDeletedMode(dialogId)),
                LocaleController.getString(R.string.NovagramOffSavingEdited) + ": "
                        + savingModeText(NovagramKeepConfig.getEditedMode(dialogId)),
                LocaleController.getString(R.string.NovagramPerChatReset),
                "Призрак: по умолчанию",
                "Призрак: всегда",
                "Призрак: выкл"
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(peerName(UserConfig.selectedAccount, dialogId));
        builder.setItems(options, (dialog, which) -> {
            if (which == 0) {
                showSavingModePicker(dialogId, true);
                return;
            } else if (which == 1) {
                showSavingModePicker(dialogId, false);
                return;
            } else if (which == 2) {
                NovagramKeepConfig.setMode(dialogId, 0);
                NovagramKeepConfig.setGhostMode(dialogId, 0);
                for (Long topicId : NovagramKeepConfig.getTopicOverrideIds(dialogId)) {
                    if (topicId != null) {
                        NovagramKeepConfig.clearTopicOverrides(dialogId, topicId);
                    }
                }
            } else {
                NovagramKeepConfig.setGhostMode(dialogId, which - 3);
            }
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private String savingModeText(int mode) {
        if (mode == 1) {
            return LocaleController.getString(R.string.NovagramOffSavingAlways);
        } else if (mode == 2) {
            return LocaleController.getString(R.string.NovagramOffSavingNever);
        }
        return LocaleController.getString(R.string.NovagramOffSavingInherit);
    }

    private void showSavingModePicker(long dialogId, boolean deleted) {
        final int current = deleted
                ? NovagramKeepConfig.getDeletedMode(dialogId)
                : NovagramKeepConfig.getEditedMode(dialogId);
        CharSequence[] labels = new CharSequence[]{
                (current == 0 ? "✓ " : "") + LocaleController.getString(R.string.NovagramOffSavingInherit),
                (current == 1 ? "✓ " : "") + LocaleController.getString(R.string.NovagramOffSavingAlways),
                (current == 2 ? "✓ " : "") + LocaleController.getString(R.string.NovagramOffSavingNever)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(deleted
                ? R.string.NovagramOffSavingDeleted
                : R.string.NovagramOffSavingEdited));
        builder.setItems(labels, (dialog, which) -> {
            if (deleted) {
                NovagramKeepConfig.setDeletedMode(dialogId, which);
            } else {
                NovagramKeepConfig.setEditedMode(dialogId, which);
            }
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    /** Asks for the other device's address and the shared secret, then pushes the overrides. */
    private void showSyncDialog() {
        final android.content.Context context = getParentActivity();
        final org.telegram.ui.Components.EditTextBoldCursor hostField =
                new org.telegram.ui.Components.EditTextBoldCursor(context);
        hostField.setTextSize(18);
        hostField.setHintText(LocaleController.getString(R.string.NovagramKeepSyncHostHint));
        hostField.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        hostField.setHintColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));

        final org.telegram.ui.Components.EditTextBoldCursor secretField =
                new org.telegram.ui.Components.EditTextBoldCursor(context);
        secretField.setTextSize(18);
        secretField.setHintText(LocaleController.getString(R.string.NovagramKeepSyncSecretHint));
        secretField.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        secretField.setHintColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));

        final android.widget.LinearLayout layout = new android.widget.LinearLayout(context);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(8),
                AndroidUtilities.dp(24), 0);
        layout.addView(hostField, org.telegram.ui.Components.LayoutHelper.createLinear(
                org.telegram.ui.Components.LayoutHelper.MATCH_PARENT,
                org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT));
        layout.addView(secretField, org.telegram.ui.Components.LayoutHelper.createLinear(
                org.telegram.ui.Components.LayoutHelper.MATCH_PARENT,
                org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT,
                0, 0, 12, 0, 0));

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(LocaleController.getString(R.string.NovagramKeepSync));
        builder.setView(layout);
        builder.setPositiveButton(LocaleController.getString(R.string.NovagramKeepSyncAction),
                (dialog, which) -> {
                    String input = hostField.getText().toString().trim();
                    String secret = secretField.getText().toString().trim();
                    if (input.isEmpty()) {
                        return;
                    }
                    // Accept "1.2.3.4", "1.2.3.4:24545" and "owpg://..." links copied from the
                    // desktop pairing screen.
                    String host = input;
                    int port = DEFAULT_SYNC_PORT;
                    int schemeIdx = host.indexOf("://");
                    if (schemeIdx >= 0) {
                        host = host.substring(schemeIdx + 3);
                    }
                    int slash = host.indexOf('/');
                    if (slash >= 0) {
                        host = host.substring(0, slash);
                    }
                    int colon = host.lastIndexOf(':');
                    if (colon > 0) {
                        try {
                            port = Integer.parseInt(host.substring(colon + 1));
                            host = host.substring(0, colon);
                        } catch (NumberFormatException ignore) {
                        }
                    }
                    runSync(host, port, secret);
                });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void runSync(String host, int port, String secret) {
        org.telegram.novagram.NovagramTags.syncAllWithDesktop(host, port, secret, new org.telegram.novagram.NovagramTags.SyncCallback() {
            @Override
            public void onSuccess(int changedChats) {
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
                org.telegram.ui.Components.BulletinFactory.of(NovagramKeepMessagesActivity.this)
                        .createSimpleBulletin(R.raw.contact_check,
                                LocaleController.formatString(R.string.NovagramKeepSyncDone, changedChats))
                        .show();
            }

            @Override
            public void onError(String message) {
                org.telegram.ui.Components.BulletinFactory.of(NovagramKeepMessagesActivity.this)
                        .createSimpleBulletin(R.raw.error,
                                LocaleController.getString(R.string.NovagramKeepSyncFailed))
                        .show();
            }
        });
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
