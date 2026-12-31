package org.telegram.novagram;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.UserConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-account chat lock vault: hides notifications and gates opening locked
 * chats behind Android biometric / device PIN authentication.
 */
public final class NovagramChatVault {

    private static final String PREFS_NAME = "novagram_chat_vault";
    private static final String KEY_LOCKED_PREFIX = "locked_";
    private static final Object LOCK = new Object();
    private static final long GRANT_TTL_MS = 10_000L;
    private static final ConcurrentHashMap<String, Long> ONE_TIME_GRANTS = new ConcurrentHashMap<>();

    private NovagramChatVault() {
    }

    private static SharedPreferences prefs() {
        Context ctx = ApplicationLoader.applicationContext;
        return ctx != null ? ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) : null;
    }

    private static String keyForAccount(int account) {
        long selfId = UserConfig.getInstance(account).getClientUserId();
        return selfId != 0 ? KEY_LOCKED_PREFIX + selfId : null;
    }

    public static boolean isLocked(int account, long dialogId) {
        if (dialogId == 0) {
            return false;
        }
        String key = keyForAccount(account);
        if (key == null) {
            return false;
        }
        SharedPreferences p = prefs();
        if (p == null) {
            return false;
        }
        String target = Long.toString(dialogId);
        synchronized (LOCK) {
            Set<String> set = p.getStringSet(key, Collections.emptySet());
            return set != null && set.contains(target);
        }
    }

    public static void grantOnce(int account, long dialogId) {
        if (dialogId != 0) {
            ONE_TIME_GRANTS.put(account + "_" + dialogId, System.currentTimeMillis() + GRANT_TTL_MS);
        }
    }

    public static boolean consumeGrant(int account, long dialogId) {
        Long expiresAt = ONE_TIME_GRANTS.remove(account + "_" + dialogId);
        return expiresAt != null && expiresAt >= System.currentTimeMillis();
    }

    public static void setLocked(int account, long dialogId, boolean locked) {
        if (dialogId == 0) {
            return;
        }
        String key = keyForAccount(account);
        if (key == null) {
            return;
        }
        SharedPreferences p = prefs();
        if (p == null) {
            return;
        }
        String target = Long.toString(dialogId);
        synchronized (LOCK) {
            Set<String> current = p.getStringSet(key, null);
            HashSet<String> next = current != null ? new HashSet<>(current) : new HashSet<>();
            if (locked) {
                next.add(target);
            } else {
                next.remove(target);
            }
            p.edit().putStringSet(key, next).apply();
        }
        if (locked) {
            ONE_TIME_GRANTS.remove(account + "_" + dialogId);
            try {
                NotificationsController.getInstance(account).removeNotificationsForDialog(dialogId);
            } catch (Throwable ignored) {
            }
            try {
                NovagramOfflineCache.getInstance().deleteChatCache(account, dialogId);
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean toggleLocked(int account, long dialogId) {
        if (dialogId == 0 || keyForAccount(account) == null) {
            return false;
        }
        boolean next = !isLocked(account, dialogId);
        setLocked(account, dialogId, next);
        return next;
    }

    public static int lockedCount(int account) {
        String key = keyForAccount(account);
        if (key == null) {
            return 0;
        }
        SharedPreferences p = prefs();
        if (p == null) {
            return 0;
        }
        synchronized (LOCK) {
            Set<String> set = p.getStringSet(key, Collections.emptySet());
            return set != null ? set.size() : 0;
        }
    }

    public static ArrayList<Long> getLockedIds(int account) {
        ArrayList<Long> out = new ArrayList<>();
        String key = keyForAccount(account);
        if (key == null) {
            return out;
        }
        SharedPreferences p = prefs();
        if (p == null) {
            return out;
        }
        synchronized (LOCK) {
            Set<String> set = p.getStringSet(key, Collections.emptySet());
            if (set != null) {
                for (String s : set) {
                    try {
                        out.add(Long.parseLong(s));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return out;
    }

    public static void clearAll() {
        ONE_TIME_GRANTS.clear();
        SharedPreferences p = prefs();
        if (p != null) {
            synchronized (LOCK) {
                p.edit().clear().commit();
            }
        }
    }

    public static boolean canAuthenticate(Context context) {
        if (context == null || Build.VERSION.SDK_INT < 30) {
            return false;
        }
        KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isDeviceSecure();
    }

    /** Returns true if a prompt was shown and caller should wait for onSuccess. */
    public static boolean authenticate(Activity activity, String title, String subtitle, Runnable onSuccess) {
        if (!canAuthenticate(activity)) {
            return false;
        }
        BiometricPrompt prompt = new BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build();
        prompt.authenticate(new CancellationSignal(), activity.getMainExecutor(),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        if (onSuccess != null) {
                            AndroidUtilities.runOnUIThread(onSuccess);
                        }
                    }
                });
        return true;
    }
}
