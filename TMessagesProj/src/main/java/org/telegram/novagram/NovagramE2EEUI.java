package org.telegram.novagram;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.PersistableBundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;
import com.google.zxing.qrcode.encoder.QRCode;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.CameraScanActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

public class NovagramE2EEUI {

    public static void showSetupDialog(BaseFragment fragment, long peerId, String peerName) {
        if (fragment == null) return;
        Context context = fragment.getParentActivity() != null ? fragment.getParentActivity() : fragment.getContext();
        if (context == null) return;

        if (!NovagramE2EE.isSupported()) {
            AlertDialog.Builder unsupported = new AlertDialog.Builder(context);
            unsupported.setTitle("Сквозное шифрование (E2EE)");
            unsupported.setMessage("E2EE требует Android 6.0 (API 23) или новее: на более старых версиях невозможно надёжно сохранить ключи.");
            unsupported.setNegativeButton(LocaleController.getString(R.string.Close), null);
            fragment.showDialog(unsupported.create());
            return;
        }

        long ownerId = UserConfig.getInstance(fragment.getCurrentAccount()).getClientUserId();
        boolean active = NovagramE2EE.isE2EEActive(ownerId, peerId);
        boolean verified = active && NovagramE2EE.isE2EEVerified(ownerId, peerId);
        boolean enabled = active && verified && NovagramE2EE.isE2EEEnabled(ownerId, peerId);
        NovagramE2EE.PairRecord record = NovagramE2EE.getRecord(ownerId, peerId);

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(active
                ? (!verified ? "E2EE: проверьте отпечаток" : (enabled ? "E2EE: включено" : "E2EE: отключено"))
                : "Сквозное шифрование (E2EE)");

        StringBuilder message = new StringBuilder();
        if (active) {
            message.append("Собеседник: ").append(peerName != null ? peerName : ("ID " + peerId)).append("\n\n");
            if (!verified) {
                message.append("Сравните отпечаток с собеседником по другому каналу связи. Пока отпечаток не подтверждён, сообщения не шифруются.\n\n");
            } else if (enabled) {
                message.append("Шифрование включено. Сообщения шифруются на устройстве, серверы Telegram видят только шифротекст.\n\n");
            } else {
                message.append("Шифрование отключено. Сообщения отправляются обычным текстом, включить можно в любой момент.\n\n");
            }
            String fp = NovagramE2EE.getFingerprint(ownerId, peerId);
            if (!fp.isEmpty()) {
                message.append("Отпечаток ключа:\n").append(fp);
            }
            builder.setMessage(message.toString());
            if (!verified) {
                builder.setPositiveButton("Подтвердить отпечаток", (dialog, which) -> {
                    NovagramE2EE.setE2EEVerified(ownerId, peerId, true);
                    BulletinFactory.of(fragment).createSimpleBulletin(
                            R.raw.contact_check, "Отпечаток подтверждён").show();
                });
            } else {
                builder.setPositiveButton(enabled ? "Отключить шифрование" : "Включить шифрование", (dialog, which) -> {
                    NovagramE2EE.setE2EEEnabled(ownerId, peerId, !enabled);
                    BulletinFactory.of(fragment).createSimpleBulletin(
                            enabled ? R.raw.ic_ban : R.raw.contact_check,
                            enabled ? "Шифрование отключено" : "Шифрование включено").show();
                });
            }
            builder.setNeutralButton("Сбросить ключи", (dialog, which) -> {
                AlertDialog.Builder confirm = new AlertDialog.Builder(context);
                confirm.setTitle("Сброс E2EE");
                confirm.setMessage("Сбросить ключи E2EE для этого чата? Старые сообщения станут нечитаемыми навсегда.");
                confirm.setPositiveButton("Сбросить", (d2, w2) -> {
                    NovagramE2EE.forgetKeys(ownerId, peerId);
                    BulletinFactory.of(fragment).createSimpleBulletin(R.raw.ic_delete, "Ключи E2EE сброшены").show();
                });
                confirm.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                fragment.showDialog(confirm.create());
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Close), null);
        } else {
            message.append("Собеседник: ").append(peerName != null ? peerName : ("ID " + peerId)).append("\n\n");
            if (record != null && !record.ready) {
                message.append("Ждём ответный код от собеседника. Покажите ему QR-код приглашения или отправьте код.\n");
            } else {
                message.append("Шифрование не настроено. Отсканируйте QR-код приглашения собеседника или создайте свой.\n");
            }
            builder.setMessage(message.toString());

            builder.setPositiveButton("Создать QR / Код", (dialog, which) -> {
                String invite = NovagramE2EE.createInvitation(ownerId, peerId);
                copyToClipboard(context, invite);
                showCodeDialog(fragment, "Код приглашения",
                        invite, invite);
            });

            builder.setNeutralButton("Сканировать QR", (dialog, which) -> {
                openQrScanner(fragment, peerId, peerName);
            });

            builder.setNegativeButton("Ввести код", (dialog, which) -> {
                showEnterCodeDialog(fragment, peerId, peerName);
            });
        }

        fragment.showDialog(builder.create());
    }

    public static void openQrScanner(BaseFragment fragment, long peerId, String peerName) {
        if (fragment == null) return;
        CameraScanActivity.showAsSheet(fragment, false, CameraScanActivity.TYPE_QR, new CameraScanActivity.CameraScanActivityDelegate() {
            @Override
            public void didFindQr(String text) {
                if (text == null || text.trim().isEmpty()) return;
                AndroidUtilities.runOnUIThread(() -> applyCode(fragment, peerId, peerName, text));
            }
        });
    }

    public static void applyCode(BaseFragment fragment, long peerId, String peerName, String code) {
        if (fragment == null || code == null) return;
        Context context = fragment.getParentActivity() != null ? fragment.getParentActivity() : fragment.getContext();
        if (context == null) return;

        long ownerId = UserConfig.getInstance(fragment.getCurrentAccount()).getClientUserId();
        String reply = NovagramE2EE.acceptCode(ownerId, peerId, code);
        if (reply == null) {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.ic_delete, "Неверный или повреждённый код").show();
        } else if (reply.isEmpty()) {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, "Код принят. Подтвердите отпечаток в меню E2EE").show();
        } else {
            copyToClipboard(context, reply);
            showCodeDialog(fragment, "Ответный код",
                    reply, reply);
        }
    }

    public static void showEnterCodeDialog(BaseFragment fragment, long peerId, String peerName) {
        if (fragment == null) return;
        Context context = fragment.getParentActivity() != null ? fragment.getParentActivity() : fragment.getContext();
        if (context == null) return;

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Ввод кода E2EE");

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(16), AndroidUtilities.dp(24), AndroidUtilities.dp(8));

        TextView prompt = new TextView(context);
        prompt.setText("Код приглашения (owp1-...) или ответный код (owp2-...) от " + (peerName != null ? peerName : "собеседника"));
        prompt.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        prompt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        layout.addView(prompt, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        EditText editText = new EditText(context);
        editText.setHint("owp1-... или owp2-...");
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray2));
        editText.setSingleLine(false);
        editText.setMaxLines(4);
        layout.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView scanQrBtn = new TextView(context);
        scanQrBtn.setText("Сканировать QR-код");
        scanQrBtn.setTextColor(Theme.getColor(Theme.key_dialogTextBlue2));
        scanQrBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        scanQrBtn.setGravity(Gravity.CENTER);
        scanQrBtn.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(8));
        layout.addView(scanQrBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        builder.setView(layout);

        AlertDialog dialog = builder.create();

        scanQrBtn.setOnClickListener(v -> {
            dialog.dismiss();
            openQrScanner(fragment, peerId, peerName);
        });

        dialog.setPositiveButton("Применить", (d, which) -> {
            String code = editText.getText().toString().trim();
            if (code.isEmpty()) return;
            applyCode(fragment, peerId, peerName, code);
        });

        dialog.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(dialog);
    }

    private static Bitmap createQrBitmap(String text, int targetSizePx) {
        try {
            QRCode code = Encoder.encode(text, ErrorCorrectionLevel.M, null);
            ByteMatrix matrix = code.getMatrix();
            if (matrix == null) return null;
            int mw = matrix.getWidth();
            int mh = matrix.getHeight();
            int margin = 4;
            int totalW = mw + margin * 2;
            int totalH = mh + margin * 2;
            int scale = Math.max(1, targetSizePx / totalW);
            int width = totalW * scale;
            int height = totalH * scale;

            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(0xFFFFFFFF);
            Paint paint = new Paint();
            paint.setColor(0xFF000000);

            for (int y = 0; y < mh; y++) {
                for (int x = 0; x < mw; x++) {
                    if (matrix.get(x, y) == 1) {
                        int left = (x + margin) * scale;
                        int top = (y + margin) * scale;
                        canvas.drawRect(left, top, left + scale, top + scale, paint);
                    }
                }
            }
            return bitmap;
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    private static void showCodeDialog(BaseFragment fragment, String title, String message, String codeToCopy) {
        Context context = fragment.getParentActivity() != null ? fragment.getParentActivity() : fragment.getContext();
        if (context == null) return;

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(title);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(16), AndroidUtilities.dp(20), AndroidUtilities.dp(8));
        layout.setGravity(Gravity.CENTER_HORIZONTAL);

        try {
            int displayWidth = AndroidUtilities.displaySize != null ? AndroidUtilities.displaySize.x : AndroidUtilities.dp(300);
            int targetSize = Math.min(AndroidUtilities.dp(200), displayWidth - AndroidUtilities.dp(80));
            Bitmap qr = createQrBitmap(codeToCopy, targetSize);
            if (qr != null) {
                ImageView imageView = new ImageView(context);
                imageView.setImageBitmap(qr);
                imageView.setBackgroundColor(0xFFFFFFFF);
                imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                imageView.setAdjustViewBounds(true);
                int p = AndroidUtilities.dp(4);
                imageView.setPadding(p, p, p, p);
                layout.addView(imageView, LayoutHelper.createLinear(targetSize, targetSize, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));
            }
        } catch (Exception e) {
            FileLog.e(e);
        }

        TextView msgView = new TextView(context);
        msgView.setText(message);
        msgView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        msgView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        layout.addView(msgView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        builder.setView(layout);

        builder.setPositiveButton("Скопировать код", (d, w) -> {
            copyToClipboard(context, codeToCopy);
            BulletinFactory.of(fragment).createCopyBulletin("Код скопирован").show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Close), null);
        fragment.showDialog(builder.create());
    }

    private static void copyToClipboard(Context context, String text) {
        try {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                ClipData clip = ClipData.newPlainText("E2EE Code", text);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PersistableBundle extras = new PersistableBundle();
                    extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
                    clip.getDescription().setExtras(extras);
                }
                clipboard.setPrimaryClip(clip);
            }
        } catch (Exception ignored) {
        }
    }
}
