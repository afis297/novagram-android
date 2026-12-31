package org.telegram.novagram;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;
import java.util.function.LongConsumer;

public class NovagramStickerExport {

    private static final long SEND_DELAY_MS = 100;

    public static BaseFragment findFragment(Activity activity) {
        if (activity instanceof LaunchActivity) {
            LaunchActivity launch = (LaunchActivity) activity;
            if (launch.getActionBarLayout() != null) {
                return launch.getActionBarLayout().getLastFragment();
            }
        }
        return null;
    }

    public static void showChatPicker(Activity activity, LongConsumer onPicked) {
        showChatPicker(findFragment(activity), onPicked);
    }

    public static void showChatPicker(BaseFragment fragment, LongConsumer onPicked) {
        if (fragment == null) {
            return;
        }
        Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putBoolean("checkCanWrite", true);
        DialogsActivity dialogsActivity = new DialogsActivity(args);
        dialogsActivity.setDelegate((f, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
            if (dids != null && !dids.isEmpty() && onPicked != null) {
                f.finishFragment();
                onPicked.accept(dids.get(0).dialogId);
            }
            return true;
        });
        fragment.presentFragment(dialogsActivity);
    }


    public static void confirmSendSticker(Activity activity, int account, TLRPC.Document document, long peer, Runnable onConfirmed) {
        if (document == null) {
            return;
        }
        ArrayList<TLRPC.Document> docs = new ArrayList<>();
        docs.add(document);
        confirmSendDocuments(activity, account, docs, peer, false, onConfirmed);
    }

    public static void confirmSendGif(Activity activity, int account, TLRPC.Document document, long peer, Runnable onConfirmed) {
        if (document == null) {
            return;
        }
        ArrayList<TLRPC.Document> docs = new ArrayList<>();
        docs.add(document);
        confirmSendDocuments(activity, account, docs, peer, true, onConfirmed);
    }

    public static void confirmSendDocuments(Activity activity, final int account, final ArrayList<TLRPC.Document> documents,
                                            final long peer, final boolean asGif, final Runnable onConfirmed) {
        if (activity == null || activity.isFinishing() || documents == null || documents.isEmpty()) {
            return;
        }
        final ArrayList<TLRPC.Document> list = new ArrayList<>(documents);
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        if (list.size() == 1) {
            builder.setTitle(asGif || MessageObject.isGifDocument(list.get(0))
                    ? "Отправить GIF в чат?" : "Отправить стикер в чат?");
        } else {
            builder.setTitle((asGif ? "Отправить GIF: " : "Отправить стикеров: ") + list.size() + "?");
        }
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8));
        if (list.size() == 1) {
            BackupImageView preview = createDocumentPreview(activity, list.get(0), asGif);
            content.addView(preview, LayoutHelper.createLinear(150, 150, Gravity.CENTER_HORIZONTAL));
        } else {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            int count = Math.min(4, list.size());
            for (int i = 0; i < count; i++) {
                BackupImageView preview = createDocumentPreview(activity, list.get(i), asGif);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(AndroidUtilities.dp(64), AndroidUtilities.dp(64));
                lp.setMargins(AndroidUtilities.dp(3), 0, AndroidUtilities.dp(3), 0);
                row.addView(preview, lp);
            }
            content.addView(row, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        }
        builder.setView(content);
        builder.setPositiveButton(LocaleController.getString(R.string.Send), (dialog, which) -> {
            sendDocuments(account, list, peer, asGif || (list.size() == 1 && MessageObject.isGifDocument(list.get(0))));
            if (onConfirmed != null) {
                onConfirmed.run();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        AlertDialog dialog = builder.create();
        BaseFragment host = findFragment(activity);
        if (host != null) {
            host.showDialog(dialog);
        } else {
            dialog.show();
        }
    }

    private static BackupImageView createDocumentPreview(Activity context, TLRPC.Document document, boolean asGif) {
        BackupImageView imageView = new BackupImageView(context);
        imageView.setAspectFit(true);
        ImageReceiver receiver = imageView.getImageReceiver();
        TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 90);
        if (asGif || MessageObject.isGifDocument(document)) {
            TLRPC.VideoSize videoSize = MessageObject.getDocumentVideoThumb(document);
            ImageLocation location = ImageLocation.getForDocument(document);
            location.imageType = FileLoader.IMAGE_TYPE_ANIMATION;
            if (videoSize != null) {
                receiver.setImage(location, null, ImageLocation.getForDocument(videoSize, document), null,
                        ImageLocation.getForDocument(thumb, document), "90_90_b", null, document.size, null, "gif" + document, 0);
            } else {
                receiver.setImage(location, null, ImageLocation.getForDocument(thumb, document), "90_90_b",
                        document.size, null, "gif" + document, 0);
            }
        } else {
            TLRPC.InputStickerSet stickerSet = null;
            if (document.attributes != null) {
                for (int i = 0; i < document.attributes.size(); i++) {
                    TLRPC.DocumentAttribute attribute = document.attributes.get(i);
                    if (attribute instanceof TLRPC.TL_documentAttributeSticker && attribute.stickerset != null) {
                        stickerSet = attribute.stickerset;
                        break;
                    }
                }
            }
            if (MessageObject.isVideoStickerDocument(document)) {
                receiver.setImage(ImageLocation.getForDocument(document), null, ImageLocation.getForDocument(thumb, document), null,
                        null, 0, "webp", stickerSet, 1);
            } else {
                receiver.setImage(ImageLocation.getForDocument(document), null, ImageLocation.getForDocument(thumb, document), null,
                        "webp", stickerSet, 1);
            }
        }
        return imageView;
    }

    public static void sendSticker(int account, TLRPC.Document document, long peer) {
        if (document == null) {
            return;
        }
        try {
            SendMessagesHelper.getInstance(account).sendSticker(document, null, peer,
                    null, null, null, null, null, true, 0, 0, false, null, null, 0, 0, null);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static void sendGif(int account, TLRPC.Document document, long peer) {
        if (document == null) {
            return;
        }
        try {
            TLRPC.TL_document doc = document instanceof TLRPC.TL_document
                    ? (TLRPC.TL_document) document
                    : null;
            if (doc == null) {
                return;
            }
            SendMessagesHelper.getInstance(account).sendMessage(
                    SendMessagesHelper.SendMessageParams.of(doc, null, null, peer,
                            null, null, "", null, null, null, true, 0, 0, 0, null, null, false));
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static void sendDocuments(final int account, final ArrayList<TLRPC.Document> documents,
                                     final long peer, final boolean asGif) {
        if (documents == null || documents.isEmpty()) {
            return;
        }
        final ArrayList<TLRPC.Document> list = new ArrayList<>(documents);
        final Handler handler = new Handler(Looper.getMainLooper());
        Runnable sender = new Runnable() {
            int index = 0;

            @Override
            public void run() {
                if (index >= list.size()) {
                    return;
                }
                TLRPC.Document doc = list.get(index++);
                if (asGif) {
                    sendGif(account, doc, peer);
                } else {
                    sendSticker(account, doc, peer);
                }
                if (index < list.size()) {
                    handler.postDelayed(this, SEND_DELAY_MS);
                }
            }
        };
        handler.post(sender);
    }
}
