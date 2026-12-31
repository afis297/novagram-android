package org.telegram.ui;

import android.view.View;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** NovaGram passcode folder: uses Telegram's own app passcode, so it protects the whole client. */
public class NovaGramPasscodeActivity extends UniversalFragment {

    private static final int BUTTON_SET_PASSCODE = 1;
    private static final int BUTTON_REMOVE_PASSCODE = 2;
    private static final int BUTTON_AUTO_LOCK = 3;

    @Override
    protected CharSequence getTitle() {
        return "Код-пароль";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final boolean hasPasscode = SharedConfig.passcodeHash != null && SharedConfig.passcodeHash.length() > 0;
        items.add(UItem.asHeader("Код-пароль"));
        items.add(UItem.asButton(BUTTON_SET_PASSCODE,
                hasPasscode ? "Изменить код-пароль" : "Установить код-пароль"));
        if (hasPasscode) {
            items.add(UItem.asButton(BUTTON_AUTO_LOCK, "Автоблокировка", autoLockText(SharedConfig.autoLockIn)));
            items.add(UItem.asButton(BUTTON_REMOVE_PASSCODE, "Удалить код-пароль"));
        }
        items.add(UItem.asShadow("Код-пароль защищает всё приложение, как в официальных настройках Telegram."));
    }

    private CharSequence autoLockText(int seconds) {
        if (seconds <= 0) {
            return "Выключено";
        }
        if (seconds < 60) {
            return seconds + " сек";
        }
        if (seconds < 3600) {
            return (seconds / 60) + " мин";
        }
        return (seconds / 3600) + " ч";
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (getParentActivity() == null) {
            return;
        }
        switch (item.id) {
            case BUTTON_SET_PASSCODE:
                presentFragment(new PasscodeActivity(PasscodeActivity.TYPE_SETUP_CODE));
                break;
            case BUTTON_REMOVE_PASSCODE: {
                AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                builder.setTitle("Удалить код-пароль");
                builder.setMessage("Приложение больше не будет запрашивать код при запуске.");
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                builder.setPositiveButton("Удалить", (dialog, which) -> {
                    SharedConfig.passcodeHash = "";
                    SharedConfig.passcodeSalt = new byte[0];
                    SharedConfig.passcodeRetryInMs = 0;
                    SharedConfig.saveConfig();
                    org.telegram.novagram.NovagramPasscode.clearAll();
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetPasscode);
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                });
                showDialog(builder.create());
                break;
            }
            case BUTTON_AUTO_LOCK: {
                final int[] values = {0, 60, 300, 3600, 3600 * 5};
                CharSequence[] labels = new CharSequence[values.length];
                for (int i = 0; i < values.length; i++) {
                    labels[i] = autoLockText(values[i]);
                }
                AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                builder.setTitle("Автоблокировка");
                builder.setItems(labels, (dialog, which) -> {
                    SharedConfig.autoLockIn = values[which];
                    SharedConfig.saveConfig();
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                });
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                showDialog(builder.create());
                break;
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
