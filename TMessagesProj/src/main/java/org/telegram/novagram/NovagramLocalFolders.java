package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;

import java.util.ArrayList;
import java.util.HashMap;

/**
 * Local-only dialog folders. They live in SharedPreferences on this device and are merged into
 * MessagesController.dialogFilters without ever being sent through messages.updateDialogFilter.
 */
public class NovagramLocalFolders {

    private static final String PREFS_NAME = "novagram_local_folders";
    private static final String KEY_PREFIX = "folders_v1_";
    private static final int ID_BASE = -100000;

    private static SharedPreferences prefs() {
        if (ApplicationLoader.applicationContext == null) {
            return null;
        }
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized int allocateId(int account) {
        ArrayList<MessagesController.DialogFilter> local = load(account);
        int min = ID_BASE;
        for (MessagesController.DialogFilter f : local) {
            if (f.id < min) min = f.id;
        }
        int id = min - 1;
        if (id == 0 || id == Integer.MIN_VALUE) id = ID_BASE - 1;
        return id;
    }

    public static MessagesController.DialogFilter newFilter(int account) {
        MessagesController.DialogFilter filter = new MessagesController.DialogFilter();
        filter.id = allocateId(account);
        filter.localOnly = true;
        filter.localId = localStableId(filter.id);
        filter.name = "";
        filter.color = (int) (Math.random() * 8);
        filter.pendingUnreadCount = filter.unreadCount = 0;
        return filter;
    }

    private static int localStableId(int id) {
        int v = 500000 + Math.abs(id % 1000000);
        return v <= 0 ? 500001 : v;
    }

    public static synchronized ArrayList<MessagesController.DialogFilter> load(int account) {
        ArrayList<MessagesController.DialogFilter> result = new ArrayList<>();
        SharedPreferences preferences = prefs();
        if (preferences == null) return result;
        try {
            String raw = preferences.getString(KEY_PREFIX + account, null);
            if (raw == null || raw.isEmpty()) return result;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                MessagesController.DialogFilter f = new MessagesController.DialogFilter();
                f.id = o.optInt("id", 0);
                if (f.id >= 0) f.id = ID_BASE - result.size() - 1;
                f.localOnly = true;
                f.localId = o.optInt("localId", 0);
                if (f.localId <= 0) f.localId = localStableId(f.id);
                f.name = o.optString("name", "");
                f.order = o.optInt("order", result.size());
                f.flags = o.optInt("flags", 0) & ~MessagesController.DIALOG_FILTER_FLAG_CHATLIST & ~MessagesController.DIALOG_FILTER_FLAG_CHATLIST_ADMIN;
                f.color = o.optInt("color", 0);
                f.title_noanimate = o.optBoolean("noanimate", false);
                f.pendingUnreadCount = f.unreadCount = 0;
                JSONArray inc = o.optJSONArray("include");
                if (inc != null) {
                    for (int j = 0; j < inc.length(); j++) {
                        f.alwaysShow.add(inc.optLong(j));
                    }
                }
                JSONArray exc = o.optJSONArray("exclude");
                if (exc != null) {
                    for (int j = 0; j < exc.length(); j++) {
                        f.neverShow.add(exc.optLong(j));
                    }
                }
                JSONArray pinned = o.optJSONArray("pinned");
                if (pinned != null) {
                    for (int j = 0; j < pinned.length(); j++) {
                        JSONArray pair = pinned.optJSONArray(j);
                        if (pair != null && pair.length() >= 2) {
                            f.pinnedDialogs.put(pair.optLong(0), pair.optInt(1, 0));
                        }
                    }
                }
                result.add(f);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        return result;
    }

    private static void saveLocals(int account, ArrayList<MessagesController.DialogFilter> locals) {
        SharedPreferences preferences = prefs();
        if (preferences == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < locals.size(); i++) {
                MessagesController.DialogFilter f = locals.get(i);
                if (f == null || !f.localOnly) continue;
                if (f.id >= 0) f.id = ID_BASE - i - 1;
                if (f.localId <= 0) f.localId = localStableId(f.id);
                JSONObject o = new JSONObject();
                o.put("id", f.id);
                o.put("localId", f.localId);
                o.put("name", f.name != null ? f.name : "");
                o.put("order", f.order);
                int cleanFlags = f.flags & ~MessagesController.DIALOG_FILTER_FLAG_CHATLIST & ~MessagesController.DIALOG_FILTER_FLAG_CHATLIST_ADMIN;
                o.put("flags", cleanFlags);
                o.put("color", f.color);
                o.put("noanimate", f.title_noanimate);
                JSONArray inc = new JSONArray();
                for (int j = 0; j < f.alwaysShow.size(); j++) inc.put(f.alwaysShow.get(j));
                o.put("include", inc);
                JSONArray exc = new JSONArray();
                for (int j = 0; j < f.neverShow.size(); j++) exc.put(f.neverShow.get(j));
                o.put("exclude", exc);
                JSONArray pinned = new JSONArray();
                for (int j = 0; j < f.pinnedDialogs.size(); j++) {
                    JSONArray pair = new JSONArray();
                    pair.put(f.pinnedDialogs.keyAt(j));
                    pair.put(f.pinnedDialogs.valueAt(j));
                    pinned.put(pair);
                }
                o.put("pinned", pinned);
                arr.put(o);
            }
            preferences.edit().putString(KEY_PREFIX + account, arr.toString()).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** Saves all local folders from the given list (used after edits and reordering). */
    public static synchronized void saveAll(int account, ArrayList<MessagesController.DialogFilter> filters) {
        ArrayList<MessagesController.DialogFilter> locals = new ArrayList<>();
        if (filters != null) {
            for (int i = 0; i < filters.size(); i++) {
                MessagesController.DialogFilter f = filters.get(i);
                if (f != null && f.localOnly) locals.add(f);
            }
        }
        saveLocals(account, locals);
    }

    public static synchronized void upsert(int account, MessagesController.DialogFilter filter) {
        if (filter == null || !filter.localOnly) return;
        ArrayList<MessagesController.DialogFilter> locals = load(account);
        boolean replaced = false;
        for (int i = 0; i < locals.size(); i++) {
            if (locals.get(i).id == filter.id) {
                locals.set(i, filter);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            locals.add(filter);
        }
        saveLocals(account, locals);
    }

    public static synchronized void delete(int account, int id) {
        ArrayList<MessagesController.DialogFilter> locals = load(account);
        boolean changed = false;
        for (int i = 0; i < locals.size(); i++) {
            if (locals.get(i).id == id) {
                locals.remove(i);
                changed = true;
                break;
            }
        }
        if (changed) {
            saveLocals(account, locals);
        }
    }

    public static void removeAll(int account) {
        SharedPreferences preferences = prefs();
        if (preferences != null) {
            preferences.edit().remove(KEY_PREFIX + account).apply();
        }
    }

    private static void copyFrom(MessagesController.DialogFilter dst, MessagesController.DialogFilter src) {
        dst.id = src.id;
        dst.localId = src.localId;
        dst.name = src.name;
        dst.order = src.order;
        dst.flags = src.flags;
        dst.color = src.color;
        dst.title_noanimate = src.title_noanimate;
        dst.alwaysShow.clear();
        dst.alwaysShow.addAll(src.alwaysShow);
        dst.neverShow.clear();
        dst.neverShow.addAll(src.neverShow);
        dst.pinnedDialogs.clear();
        for (int i = 0; i < src.pinnedDialogs.size(); i++) {
            dst.pinnedDialogs.put(src.pinnedDialogs.keyAt(i), src.pinnedDialogs.valueAt(i));
        }
        dst.localOnly = true;
        dst.locked = false;
        dst.pendingUnreadCount = dst.unreadCount = 0;
        dst.entities = new ArrayList<>();
        dst.invites = null;
    }

    /**
     * Merges stored local-only folders into the controller's filter list. Previous local filter objects
     * are reused when possible so selectedDialogFilter references keep pointing at the same instance.
     */
    public static void mergeInto(int account, ArrayList<MessagesController.DialogFilter> target, ArrayList<MessagesController.DialogFilter> previous) {
        if (target == null) return;
        try {
            HashMap<Integer, MessagesController.DialogFilter> oldLocal = new HashMap<>();
            if (previous != null) {
                for (int i = 0; i < previous.size(); i++) {
                    MessagesController.DialogFilter f = previous.get(i);
                    if (f != null && f.localOnly) oldLocal.put(f.id, f);
                }
            }
            for (int i = target.size() - 1; i >= 0; i--) {
                MessagesController.DialogFilter f = target.get(i);
                if (f != null && f.localOnly) target.remove(i);
            }
            ArrayList<MessagesController.DialogFilter> locals = load(account);
            int maxOrder = 0;
            for (int i = 0; i < target.size(); i++) {
                MessagesController.DialogFilter f = target.get(i);
                if (f != null) maxOrder = Math.max(maxOrder, f.order);
            }
            for (int i = 0; i < locals.size(); i++) {
                MessagesController.DialogFilter loaded = locals.get(i);
                if (loaded == null) continue;
                MessagesController.DialogFilter reuse = oldLocal.get(loaded.id);
                MessagesController.DialogFilter added;
                if (reuse != null) {
                    copyFrom(reuse, loaded);
                    added = reuse;
                } else {
                    added = loaded;
                }
                if (added.order < 0) {
                    added.order = ++maxOrder;
                }
                target.add(added);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static void saveAllFromController(int account, ArrayList<MessagesController.DialogFilter> filters) {
        saveAll(account, filters);
    }
}
