package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

import java.util.HashMap;
import java.util.Map;

/** Locally remembers the last time users were seen online (desktop parity). */
public final class NovagramLastSeen {
    private static final String PREFS = "novagram_last_seen";
    private static final Map<Integer, SharedPreferences> prefsByAccount = new HashMap<>();
    private static final Map<String, Long> cache = new HashMap<>();

    private NovagramLastSeen() {}

    private static SharedPreferences prefs(int account) {
        if (ApplicationLoader.applicationContext == null) {
            return null;
        }
        SharedPreferences prefs = prefsByAccount.get(account);
        if (prefs == null) {
            prefs = ApplicationLoader.applicationContext
                    .getSharedPreferences(PREFS + "_" + account, Context.MODE_PRIVATE);
            prefsByAccount.put(account, prefs);
        }
        return prefs;
    }

    public static void record(int account, long userId, int timestamp) {
        if (userId <= 0 || timestamp <= 0) return;
        String key = account + ":" + userId;
        synchronized (cache) {
            Long old = cache.get(key);
            if (old != null && old >= timestamp) return;
            cache.put(key, (long) timestamp);
            SharedPreferences p = prefs(account);
            if (p != null) {
                p.edit().putLong(String.valueOf(userId), timestamp).apply();
            }
        }
    }

    public static int get(int account, long userId) {
        if (userId <= 0) return 0;
        String key = account + ":" + userId;
        synchronized (cache) {
            Long cached = cache.get(key);
            if (cached != null) return cached.intValue();
            SharedPreferences p = prefs(account);
            if (p != null) {
                int value = (int) p.getLong(String.valueOf(userId), 0);
                cache.put(key, (long) value);
                return value;
            }
            return 0;
        }
    }
}
