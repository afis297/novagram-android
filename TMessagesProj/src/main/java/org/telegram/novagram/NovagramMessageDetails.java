package org.telegram.novagram;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;

/** Small "message details" sheet: ids, dates, sender, forward source, media and send state. */
public final class NovagramMessageDetails {

    private NovagramMessageDetails() {
    }

    public static void show(BaseFragment fragment, MessageObject message) {
        if (fragment == null || fragment.getParentActivity() == null || message == null || message.messageOwner == null) {
            return;
        }
        final String text = build(message);
        final AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity());
        builder.setTitle("Детали сообщения");
        builder.setMessage(text);
        builder.setPositiveButton("Копировать", (dialog, which) -> AndroidUtilities.addToClipboard(text));
        builder.setNegativeButton("Закрыть", null);
        fragment.showDialog(builder.create());
    }

    public static String build(MessageObject message) {
        final TLRPC.Message owner = message.messageOwner;
        final ArrayList<String> lines = new ArrayList<>();
        lines.add("ID: " + message.getId());
        lines.add("Чат: " + message.getDialogId());
        if (owner.date > 0) {
            lines.add("Отправлено: " + LocaleController.formatDateTime(owner.date, true));
        }
        if (owner.edit_date > 0) {
            lines.add("Изменено: " + LocaleController.formatDateTime(owner.edit_date, true));
        }
        final long fromId = message.getFromChatId();
        if (fromId != 0) {
            lines.add("От: " + senderName(message.currentAccount, fromId));
        }
        if (owner.fwd_from != null) {
            final TLRPC.MessageFwdHeader fwd = owner.fwd_from;
            String source = fwd.from_name;
            if (TextUtils.isEmpty(source) && fwd.from_id != null) {
                source = peerName(message.currentAccount, fwd.from_id);
            }
            if (!TextUtils.isEmpty(source)) {
                lines.add("Переслано от: " + source);
            }
            final int date = fwd.saved_date != 0 ? fwd.saved_date : fwd.date;
            if (date > 0) {
                lines.add("Дата оригинала: " + LocaleController.formatDateTime(date, true));
            }
        }
        if (owner.views > 0) {
            lines.add("Просмотры: " + owner.views);
        }
        if (owner.forwards > 0) {
            lines.add("Пересылки: " + owner.forwards);
        }
        final TLRPC.MessageMedia media = MessageObject.getMedia(owner);
        if (media != null) {
            if (media.document != null) {
                final TLRPC.Document document = media.document;
                lines.add("Документ: " + document.mime_type + ", " + AndroidUtilities.formatFileSize(document.size));
            } else if (media.photo != null) {
                lines.add("Фото");
            } else if (media instanceof TLRPC.TL_messageMediaPoll) {
                lines.add("Опрос");
            } else if (media.geo != null) {
                lines.add("Геолокация: " + media.geo.lat + ", " + media.geo._long);
            }
        }
        if (owner.action != null) {
            lines.add("Служебное сообщение: " + owner.action.getClass().getSimpleName());
        }
        if (owner.silent) {
            lines.add("Без звука");
        }
        if (owner.noforwards) {
            lines.add("Пересылка запрещена");
        }
        if (message.isSendError()) {
            lines.add("Не отправлено");
        }
        return TextUtils.join("\n", lines);
    }

    private static String senderName(int account, long peerId) {
        if (peerId > 0) {
            final TLRPC.User user = MessagesController.getInstance(account).getUser(peerId);
            return user != null ? UserObject.getUserName(user) : String.valueOf(peerId);
        }
        final TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-peerId);
        return chat != null ? chat.title : String.valueOf(peerId);
    }

    private static String peerName(int account, TLRPC.Peer peer) {
        if (peer instanceof TLRPC.TL_peerUser) {
            return senderName(account, peer.user_id);
        } else if (peer instanceof TLRPC.TL_peerChat) {
            return senderName(account, -peer.chat_id);
        } else if (peer instanceof TLRPC.TL_peerChannel) {
            return senderName(account, -peer.channel_id);
        }
        return null;
    }

    public static void copyMessageShot(BaseFragment fragment, MessageObject message) {
        if (fragment == null || fragment.getParentActivity() == null || message == null || message.messageOwner == null) {
            return;
        }
        try {
            final long fromId = message.getFromChatId();
            String sender = fromId != 0
                    ? senderName(message.currentAccount, fromId)
                    : senderName(message.currentAccount, message.getDialogId());
            if (TextUtils.isEmpty(sender)) {
                sender = "NovaGram";
            }
            CharSequence rawText = !TextUtils.isEmpty(message.messageText)
                    ? message.messageText
                    : message.caption;
            String body = !TextUtils.isEmpty(rawText) ? rawText.toString().trim() : "[Медиа]";
            String time = message.messageOwner.date > 0
                    ? LocaleController.formatDateTime(message.messageOwner.date, true)
                    : "";

            final boolean dark = Theme.isCurrentThemeDark();
            final int bgColor = dark ? 0xFF16181D : 0xFFF0F2F5;
            final int cardColor = dark ? 0xFF23262F : 0xFFFFFFFF;
            final int accentColor = dark ? 0xFF64B5EF : 0xFF2A7BD8;
            final int textColor = dark ? 0xFFF5F7FA : 0xFF181A1F;
            final int subColor = dark ? 0xFF8E95A5 : 0xFF6D7582;

            final int width = 960;
            final int outerPad = 48;
            final int innerPad = 36;
            final int textWidth = width - 2 * outerPad - 2 * innerPad;

            TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            titlePaint.setColor(accentColor);
            titlePaint.setTextSize(34f);
            titlePaint.setFakeBoldText(true);

            TextPaint bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            bodyPaint.setColor(textColor);
            bodyPaint.setTextSize(32f);

            TextPaint metaPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            metaPaint.setColor(subColor);
            metaPaint.setTextSize(24f);

            StaticLayout bodyLayout = StaticLayout.Builder.obtain(body, 0, body.length(), bodyPaint, textWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(6f, 1.0f)
                    .build();

            int titleH = (int) Math.ceil(titlePaint.descent() - titlePaint.ascent());
            int metaH = (int) Math.ceil(metaPaint.descent() - metaPaint.ascent());
            int cardH = innerPad + titleH + 18 + bodyLayout.getHeight() + 24 + metaH + innerPad;
            final int maxHeight = 4096;
            int height = Math.min(cardH + 2 * outerPad, maxHeight);
            int maxBodyHeight = Math.max(0, height - 2 * outerPad - innerPad * 2 - titleH - 18 - 24 - metaH);

            Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            File outFile = new File(fragment.getParentActivity().getCacheDir(), "novagram_shot_latest.png");
            try {
                Canvas canvas = new Canvas(bmp);
                canvas.drawColor(bgColor);

                Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                cardPaint.setColor(cardColor);
                canvas.drawRoundRect(new RectF(outerPad, outerPad, width - outerPad, height - outerPad), 28f, 28f, cardPaint);

                float x = outerPad + innerPad;
                float y = outerPad + innerPad - titlePaint.ascent();
                canvas.drawText(sender, x, y, titlePaint);

                canvas.save();
                canvas.translate(x, outerPad + innerPad + titleH + 18);
                canvas.clipRect(0, 0, textWidth, maxBodyHeight);
                bodyLayout.draw(canvas);
                canvas.restore();

                float metaY = height - outerPad - innerPad - metaPaint.descent();
                canvas.drawText((TextUtils.isEmpty(time) ? "" : time + "  •  ") + "NovaGram", x, metaY, metaPaint);

                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
            } finally {
                bmp.recycle();
            }

            if (AndroidUtilities.copyImageToClipboard(outFile, null)) {
                BulletinFactory.of(fragment).createCopyBulletin("Снимок сообщения скопирован").show();
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
