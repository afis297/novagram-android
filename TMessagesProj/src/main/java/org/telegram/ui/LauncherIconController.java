package org.telegram.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

public class LauncherIconController {
    public static void tryFixLauncherIconIfNeeded() {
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
