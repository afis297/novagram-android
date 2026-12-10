package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-chat overrides for keeping deleted and edited messages.
 *
 * <p>Three sets, all keyed by dialogId and stored as one StringSet each:
 * <ul>
 *   <li>{@code deletedOff} – chats where deleted messages are NOT kept (global switch stays on)</li>
 *   <li>{@code editedOff} – chats where edited messages are NOT kept</li>
 *   <li>{@code enabled} – chats where keeping is explicitly ON even when the global switch is off</li>
 * </ul>
 *
 * <p>The default is "inherit the global switch", which is why the negative sets are the primary
 * storage: a chat with no entry behaves exactly as before this feature existed.
 */
public class NovagramKeepConfig {

    private static final String PREFS_NAME = "novagram_keep_messages";
    private static final String KEY_DELETED_OFF = "deleted_off";
    private static final String KEY_EDITED_OFF = "edited_off";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_GHOST_ALWAYS = "ghost_always";
    private static final String KEY_GHOST_NEVER = "ghost_never";

    private static final Set<Long> deletedOff = ConcurrentHashMap.newKeySet();
    private static final Set<Long> editedOff = ConcurrentHashMap.newKeySet();
    private static final Set<Long> enabled = ConcurrentHashMap.newKeySet();
    private static final Set<Long> ghostAlways = ConcurrentHashMap.newKeySet();
    private static final Set<Long> ghostNever = ConcurrentHashMap.newKeySet();

    private static volatile boolean loaded;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static synchronized void ensureLoaded() {
        if (loaded || ApplicationLoader.applicationContext == null) {
            return;
        }
        SharedPreferences p = prefs();
        loadInto(deletedOff, p.getStringSet(KEY_DELETED_OFF, null));
        loadInto(editedOff, p.getStringSet(KEY_EDITED_OFF, null));
        loadInto(enabled, p.getStringSet(KEY_ENABLED, null));
        loadInto(ghostAlways, p.getStringSet(KEY_GHOST_ALWAYS, null));
        loadInto(ghostNever, p.getStringSet(KEY_GHOST_NEVER, null));
        loaded = true;
    }

    private static void loadInto(Set<Long> target, Set<String> raw) {
        target.clear();
        if (raw == null) {
            return;
        }
        for (String s : raw) {
            try {
                target.add(Long.parseLong(s));
            } catch (NumberFormatException ignore) {
            }
        }
    }

    private static void save() {
        if (ApplicationLoader.applicationContext == null) {
            return;
        }
        prefs().edit()
                .putStringSet(KEY_DELETED_OFF, toSet(deletedOff))
                .putStringSet(KEY_EDITED_OFF, toSet(editedOff))
                .putStringSet(KEY_ENABLED, toSet(enabled))
                .putStringSet(KEY_GHOST_ALWAYS, toSet(ghostAlways))
                .putStringSet(KEY_GHOST_NEVER, toSet(ghostNever))
                .apply();
    }

    private static Set<String> toSet(Set<Long> source) {
        Set<String> result = new HashSet<>(source.size());
        for (Long id : source) {
            result.add(String.valueOf(id));
        }
        return result;
    }

    /** Whether deleted messages are kept in this chat. */
    public static boolean keepDeleted(long dialogId) {
        ensureLoaded();
        if (deletedOff.contains(dialogId)) {
            return false;
        }
        return enabled.contains(dialogId) || NovagramConfig.saveDeletedMessages;
    }

    /** Whether edited messages are kept in this chat. */
    public static boolean keepEdited(long dialogId) {
        ensureLoaded();
        if (editedOff.contains(dialogId)) {
            return false;
        }
        return enabled.contains(dialogId) || NovagramConfig.saveEditedMessages;
    }

    /** True when this chat has an explicit override instead of inheriting the global switch. */
    public static boolean hasOverride(long dialogId) {
        ensureLoaded();
        return enabled.contains(dialogId) || deletedOff.contains(dialogId) || editedOff.contains(dialogId);
    }

    /** State of a chat's override: 0 = inherit, 1 = always on, 2 = always off. */
    public static int getMode(long dialogId) {
        ensureLoaded();
        if (enabled.contains(dialogId)) {
            return 1;
        }
        if (deletedOff.contains(dialogId) && editedOff.contains(dialogId)) {
            return 2;
        }
        return 0;
    }

    /** Applies a mode from {@link #getMode} to one chat. */
    public static void setMode(long dialogId, int mode) {
        ensureLoaded();
        deletedOff.remove(dialogId);
        editedOff.remove(dialogId);
        enabled.remove(dialogId);
        if (mode == 1) {
            enabled.add(dialogId);
        } else if (mode == 2) {
            deletedOff.add(dialogId);
            editedOff.add(dialogId);
        }
        save();
    }

    /** Chats with an explicit override, for the settings list. */
    public static Set<Long> getOverriddenChats() {
        ensureLoaded();
        Set<Long> result = new HashSet<>(enabled);
        result.addAll(deletedOff);
        result.addAll(editedOff);
        result.addAll(ghostAlways);
        result.addAll(ghostNever);
        return result;
    }

    /** True when this chat has an explicit Ghost Mode override. */
    public static boolean hasGhostOverride(long dialogId) {
        ensureLoaded();
        return ghostAlways.contains(dialogId) || ghostNever.contains(dialogId);
    }

    /** Ghost Mode override for a chat: 0 = inherit scope, 1 = always on, 2 = always off. */
    public static int getGhostMode(long dialogId) {
        ensureLoaded();
        if (ghostAlways.contains(dialogId)) {
            return 1;
        }
        if (ghostNever.contains(dialogId)) {
            return 2;
        }
        return 0;
    }

    /** Sets Ghost Mode override for a chat (0 = inherit, 1 = always, 2 = never). */
    public static void setGhostMode(long dialogId, int mode) {
        ensureLoaded();
        ghostAlways.remove(dialogId);
        ghostNever.remove(dialogId);
        if (mode == 1) {
            ghostAlways.add(dialogId);
        } else if (mode == 2) {
            ghostNever.add(dialogId);
        }
        save();
    }

    /** Whether Ghost Mode applies to this chat given per-chat overrides and scope toggles. */
    public static boolean shouldGhost(long dialogId) {
        return shouldGhost(UserConfig.selectedAccount, dialogId);
    }

    /** Whether Ghost Mode applies to this chat in a given account. */
    public static boolean shouldGhost(int account, long dialogId) {
        ensureLoaded();
        if (ghostNever.contains(dialogId)) {
            return false;
        }
        if (ghostAlways.contains(dialogId)) {
            return true;
        }
        if (dialogId == 0) {
            return NovagramConfig.ghostUsers || NovagramConfig.ghostGroups || NovagramConfig.ghostChannels;
        }
        if (DialogObject.isUserDialog(dialogId)) {
            return NovagramConfig.ghostUsers;
        }
        if (DialogObject.isChatDialog(dialogId)) {
            TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-dialogId);
            if (chat != null && ChatObject.isChannelAndNotMegaGroup(chat)) {
                return NovagramConfig.ghostChannels;
            }
            return NovagramConfig.ghostGroups;
        }
        return NovagramConfig.ghostGroups;
    }

    /** Serialises per-chat Ghost Mode overrides for LAN sync. */
    public static org.json.JSONObject exportGhostJson() {
        ensureLoaded();
        org.json.JSONObject json = new org.json.JSONObject();
        try {
            json.put("always", toJsonArray(ghostAlways));
            json.put("never", toJsonArray(ghostNever));
        } catch (org.json.JSONException e) {
            FileLog.e(e);
        }
        return json;
    }

    /** Merges Ghost Mode overrides from another client; local entries win on conflict. */
    public static int mergeIncomingGhostJson(org.json.JSONObject json) {
        if (json == null) {
            return 0;
        }
        ensureLoaded();
        int merged = 0;
        merged += mergeGhostInto(ghostAlways, ghostNever, json.optJSONArray("always"));
        merged += mergeGhostInto(ghostNever, ghostAlways, json.optJSONArray("never"));
        if (merged > 0) {
            save();
        }
        return merged;
    }

    private static int mergeGhostInto(Set<Long> target, Set<Long> opposite, org.json.JSONArray arr) {
        if (arr == null) {
            return 0;
        }
        int merged = 0;
        for (int i = 0; i < arr.length(); i++) {
            long dialogId = arr.optLong(i, 0);
            if (dialogId == 0 || opposite.contains(dialogId)) {
                continue;
            }
            if (target.add(dialogId)) {
                merged++;
            }
        }
        return merged;
    }

    /**
     * Serialises the per-chat overrides for the LAN sync. Only the overrides travel: chats that
     * inherit the global switches add nothing, so the payload stays proportional to what the user
     * actually changed rather than to the number of dialogs.
     */
    public static org.json.JSONObject exportJson() {
        ensureLoaded();
        org.json.JSONObject json = new org.json.JSONObject();
        try {
            json.put("always", toJsonArray(enabled));
            json.put("deleted_off", toJsonArray(deletedOff));
            json.put("edited_off", toJsonArray(editedOff));
        } catch (org.json.JSONException e) {
            FileLog.e(e);
        }
        return json;
    }

    private static org.json.JSONArray toJsonArray(Set<Long> source) {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (Long id : source) {
            arr.put(String.valueOf(id));
        }
        return arr;
    }

    /** Merges overrides received from another client; local entries win on conflict. */
    public static int mergeIncomingJson(org.json.JSONObject json) {
        if (json == null) {
            return 0;
        }
        ensureLoaded();
        int merged = 0;
        merged += mergeInto(enabled, json.optJSONArray("always"), true);
        merged += mergeInto(deletedOff, json.optJSONArray("deleted_off"), false);
        merged += mergeInto(editedOff, json.optJSONArray("edited_off"), false);
        if (merged > 0) {
            save();
        }
        return merged;
    }

    private static int mergeInto(Set<Long> target, org.json.JSONArray arr, boolean exclusive) {
        if (arr == null) {
            return 0;
        }
        int merged = 0;
        for (int i = 0; i < arr.length(); i++) {
            long dialogId = arr.optLong(i, 0);
            if (dialogId == 0) {
                continue;
            }
            if (exclusive && (deletedOff.contains(dialogId) || editedOff.contains(dialogId))) {
                continue;
            }
            if (!exclusive && enabled.contains(dialogId)) {
                continue;
            }
            if (target.add(dialogId)) {
                merged++;
            }
        }
        return merged;
    }

    /** Callback for the LAN sync, always delivered on the UI thread. */
    public interface SyncCallback {
        void onSuccess(int changedChats);
        void onError(String message);
    }

    /**
     * Shares the per-chat overrides with another device on the same network.
     *
     * <p>Mirrors NovagramTags.syncWithDesktop: POST the local state, merge whatever comes back.
     * Only the overrides are exchanged, never message content, so the payload stays small.
     */
    public static void syncWithPeer(String host, int port, String secret, SyncCallback callback) {
        try {
            org.json.JSONObject request = new org.json.JSONObject();
            request.put("keep", exportJson());
            String urlStr = "http://" + host + ":" + port + "/api/keep?secret=" + secret;
            NovagramTags.postJson(urlStr, request, new NovagramTags.JsonCallback() {
                @Override
                public void onSuccess(org.json.JSONObject response) {
                    int changed = mergeIncomingJson(response.optJSONObject("keep"));
                    if (callback != null) callback.onSuccess(changed);
                }

                @Override
                public void onError(String error) {
                    if (callback != null) callback.onError(error);
                }
            });
        } catch (Exception e) {
            FileLog.e(e);
            if (callback != null) callback.onError(e.getMessage());
        }
    }
}
