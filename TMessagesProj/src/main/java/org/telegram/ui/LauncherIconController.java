package org.telegram.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.ForegroundDetector;

public class LauncherIconController {
    public static void tryFixLauncherIconIfNeeded() {
        AndroidUtilities.runOnUIThread(LauncherIconController::watchPendingIcon);
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (isEnabled(icon)) {
                return;
            }
        }

        setIcon(LauncherIcon.DEFAULT);
    }

    public static boolean isEnabled(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        int i = ctx.getPackageManager().getComponentEnabledSetting(icon.getComponentName(ctx));
        return i == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || i == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon == LauncherIcon.DEFAULT;
    }

    // Switching the launcher alias while the app is on screen causes Android to finish
    // the task; record the choice and apply it 1 s after going to background.
    private static final String PENDING_KEY = "novagram_pending_launcher_icon";
    private static final long APPLY_DELAY_MS = 1000;
    private static boolean listening;
    private static final Runnable applyPending = LauncherIconController::applyPendingIcon;

    public static boolean isSelected(LauncherIcon icon) {
        LauncherIcon pending = getPendingIcon();
        return pending != null ? pending == icon : isEnabled(icon);
    }

    public static void requestIcon(LauncherIcon icon) {
        SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        if (isEnabled(icon) && isOnlyEnabled(icon)) {
            prefs.edit().remove(PENDING_KEY).apply();
            return;
        }
        prefs.edit().putString(PENDING_KEY, icon.name()).apply();
        ForegroundDetector detector = ForegroundDetector.getInstance();
        if (detector == null) {
            setIcon(icon);
            prefs.edit().remove(PENDING_KEY).apply();
            return;
        }
        ensureListener(detector);
        if (detector.isBackground()) {
            AndroidUtilities.cancelRunOnUIThread(applyPending);
            AndroidUtilities.runOnUIThread(applyPending, APPLY_DELAY_MS);
        }
    }

    private static void ensureListener(ForegroundDetector detector) {
        if (listening) {
            return;
        }
        listening = true;
        detector.addListener(new ForegroundDetector.Listener() {
            @Override
            public void onBecameForeground() {
                AndroidUtilities.cancelRunOnUIThread(applyPending);
            }

            @Override
            public void onBecameBackground() {
                AndroidUtilities.cancelRunOnUIThread(applyPending);
                AndroidUtilities.runOnUIThread(applyPending, APPLY_DELAY_MS);
            }
        });
    }

    private static void watchPendingIcon() {
        if (getPendingIcon() == null) {
            return;
        }
        ForegroundDetector detector = ForegroundDetector.getInstance();
        if (detector != null) {
            ensureListener(detector);
        }
    }

    private static LauncherIcon getPendingIcon() {
        String name = MessagesController.getGlobalMainSettings().getString(PENDING_KEY, null);
        if (name == null) {
            return null;
        }
        try {
            return LauncherIcon.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isOnlyEnabled(LauncherIcon icon) {
        for (LauncherIcon i : LauncherIcon.values()) {
            if (i != icon && isEnabled(i)) {
                return false;
            }
        }
        return true;
    }

    private static void applyPendingIcon() {
        ForegroundDetector detector = ForegroundDetector.getInstance();
        if (detector != null && detector.isForeground()) {
            return;
        }
        LauncherIcon icon = getPendingIcon();
        if (icon == null) {
            return;
        }
        try {
            setIcon(icon);
        } catch (Exception e) {
            FileLog.e(e);
        }
        MessagesController.getGlobalMainSettings().edit().remove(PENDING_KEY).apply();
    }

    public static void setIcon(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        PackageManager pm = ctx.getPackageManager();
        for (LauncherIcon i : LauncherIcon.values()) {
            pm.setComponentEnabledSetting(i.getComponentName(ctx), i == icon ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED :
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }
    }

    public enum LauncherIcon {
        DEFAULT("DefaultIcon", R.drawable.icon_background_sa, R.mipmap.icon_foreground_sa, R.string.AppIconDefault),
        NOVAGOLD("NovaGoldIcon", R.drawable.icon_novagold_bg, R.drawable.icon_novagold_fg, R.string.AppIconNovaGold),
        NOVAAMBER("NovaAmberIcon", R.drawable.icon_novaamber_bg, R.drawable.icon_novaamber_fg, R.string.AppIconNovaAmber),
        NOVAAMOLED("NovaAmoledIcon", R.drawable.icon_novaamoled_bg, R.drawable.icon_novaamoled_fg, R.string.AppIconNovaAmoled),
        NOVAMONO("NovaMonoIcon", R.drawable.icon_novamono_bg, R.drawable.icon_novamono_fg, R.string.AppIconNovaMono),
        NOVAWHITE("NovaWhiteIcon", R.drawable.icon_novawhite_bg, R.drawable.icon_novawhite_fg, R.string.AppIconNovaWhite),
        NOVANEON("NovaNeonIcon", R.drawable.icon_novaneon_bg, R.drawable.icon_novaneon_fg, R.string.AppIconNovaNeon),
        NOVADRACULA("NovaDraculaIcon", R.drawable.icon_novadracula_bg, R.drawable.icon_novadracula_fg, R.string.AppIconNovaDracula),
        NOVACAT("NovaCatIcon", R.drawable.icon_novacat_bg, R.drawable.icon_novacat_fg, R.string.AppIconNovaCat),
        NOVAMATRIX("NovaMatrixIcon", R.drawable.icon_novamatrix_bg, R.drawable.icon_novamatrix_fg, R.string.AppIconNovaMatrix);

        public final String key;
        public final int background;
        public final int foreground;
        public final int title;
        public final boolean premium;

        private ComponentName componentName;

        public ComponentName getComponentName(Context ctx) {
            if (componentName == null) {
                componentName = new ComponentName(ctx.getPackageName(), "org.telegram.messenger." + key);
            }
            return componentName;
        }

        LauncherIcon(String key, int background, int foreground, int title) {
            this(key, background, foreground, title, false);
        }

        LauncherIcon(String key, int background, int foreground, int title, boolean premium) {
            this.key = key;
            this.background = background;
            this.foreground = foreground;
            this.title = title;
            this.premium = premium;
        }
    }
}
