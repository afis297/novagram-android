package org.telegram.novagram;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.CameraScanActivity;
import org.telegram.ui.Components.BulletinFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class NovagramTagsUI {

    public static void showTagsDialog(BaseFragment fragment) {
        if (fragment == null) return;
        Context context = fragment.getParentActivity() != null ? fragment.getParentActivity() : fragment.getContext();
        if (context == null) return;

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Теги");

        Map<String, Integer> tags = NovagramTags.getAllTags();
        StringBuilder message = new StringBuilder();
        if (tags.isEmpty()) {
            message.append("Тегов пока нет. Добавьте метку к любому сообщению в «Избранном».");
        } else {
            for (Map.Entry<String, Integer> entry : tags.entrySet()) {
                message.append("#").append(entry.getKey()).append(" (сообщений: ").append(entry.getValue()).append(")\n");
            }
        }
        builder.setMessage(message.toString());

        builder.setPositiveButton("Синхронизировать по Wi-Fi", (dialog, which) -> {
            CameraScanActivity.showAsSheet(fragment, false, CameraScanActivity.TYPE_QR, new CameraScanActivity.CameraScanActivityDelegate() {
                @Override
                public void didFindQr(String text) {
                    if (text != null && text.startsWith("owpg://synctags")) {
                        try {
                            Uri uri = Uri.parse(text);
                            String ip = uri.getQueryParameter("ip");
                            String portStr = uri.getQueryParameter("port");
                            String secret = uri.getQueryParameter("secret");
                            int port = portStr != null ? Integer.parseInt(portStr) : 24545;

                            NovagramTags.syncWithDesktop(ip, port, secret, new NovagramTags.SyncCallback() {
                                @Override
                                public void onSuccess(int count) {
                                    BulletinFactory.of(fragment).createSimpleBulletin(R.raw.done, "Синхронизировано сообщений с тегами: " + count).show();
                                }

                                @Override
                                public void onError(String error) {
                                    BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, "Ошибка Wi-Fi: " + error).show();
                                }
                            });
                        } catch (Exception e) {
                            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, "Неверный QR-код").show();
                        }
                    } else {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, "Это не QR-код синхронизации Novagram").show();
                    }
                }
            });
        });

        builder.setNegativeButton(LocaleController.getString(R.string.Close), null);
        fragment.showDialog(builder.create());
    }

    public static void showEditTagsDialog(BaseFragment fragment, long msgId) {
        if (fragment == null) return;
        Context context = fragment.getParentActivity() != null ? fragment.getParentActivity() : fragment.getContext();
        if (context == null) return;

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Метки сообщения");

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(16), AndroidUtilities.dp(24), AndroidUtilities.dp(8));

        TextView prompt = new TextView(context);
        prompt.setText("Теги через запятую или пробел:");
        prompt.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        prompt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        layout.addView(prompt);

        List<String> current = NovagramTags.getTags(msgId);
        EditText input = new EditText(context);
        input.setText(TextUtils.join(", ", current));
        input.setHint("работа, идеи");
        layout.addView(input);

        builder.setView(layout);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            String text = input.getText().toString();
            String[] parts = text.split("[,\\s]+");
            List<String> list = new ArrayList<>();
            for (String p : parts) {
                String clean = p.trim().replace("#", "");
                if (!clean.isEmpty() && !list.contains(clean)) {
                    list.add(clean);
                }
            }
            NovagramTags.setTags(msgId, list);
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.done, "Метки сохранены локально").show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);

        fragment.showDialog(builder.create());
    }
}
