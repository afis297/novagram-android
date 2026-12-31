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
 * Per-chat and per-topic overrides for keeping deleted and edited messages.
 *
 * <p>Rules are stored per level:
 * <ul>
 *   <li>dialog-level sets keyed by dialogId (legacy behaviour, applies to the whole chat)</li>
 *   <li>topic-level sets keyed by {@code "dialogId:topicId"} for forum / bot-forum topics</li>
 * </ul>
 * A topic override wins over its dialog override, which in turn wins over the global switch.
 * The default is "inherit", so every existing chat keeps behaving exactly as before.
 */
public class NovagramKeepConfig {

    private static final String PREFS_NAME = "novagram_keep_messages";
    private static final String KEY_DELETED_OFF = "deleted_off";
    private static final String KEY_EDITED_OFF = "edited_off";
    /** Legacy combined "always keep" set; migrated into both per-kind sets on load. */
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_DELETED_ALWAYS = "deleted_always";
    private static final String KEY_EDITED_ALWAYS = "edited_always";
    private static final String KEY_TOPIC_DELETED_OFF = "topic_deleted_off";
    private static final String KEY_TOPIC_EDITED_OFF = "topic_edited_off";
    private static final String KEY_TOPIC_DELETED_ALWAYS = "topic_deleted_always";
    private static final String KEY_TOPIC_EDITED_ALWAYS = "topic_edited_always";
    private static final String KEY_GHOST_ALWAYS = "ghost_always";
    private static final String KEY_GHOST_NEVER = "ghost_never";
    private static final String KEY_GHOST_ACC_ALWAYS = "ghost_acc_always";
    private static final String KEY_GHOST_ACC_NEVER = "ghost_acc_never";

    private static final Set<Long> deletedOff = ConcurrentHashMap.newKeySet();
    private static final Set<Long> editedOff = ConcurrentHashMap.newKeySet();
    private static final Set<Long> deletedAlways = ConcurrentHashMap.newKeySet();
    private static final Set<Long> editedAlways = ConcurrentHashMap.newKeySet();
    private static final Set<String> topicDeletedOff = ConcurrentHashMap.newKeySet();
    private static final Set<String> topicEditedOff = ConcurrentHashMap.newKeySet();
    private static final Set<String> topicDeletedAlways = ConcurrentHashMap.newKeySet();
    private static final Set<String> topicEditedAlways = ConcurrentHashMap.newKeySet();
    private static final Set<Long> ghostAlways = ConcurrentHashMap.newKeySet();
    private static final Set<Long> ghostNever = ConcurrentHashMap.newKeySet();
    private static final Set<Long> ghostAccountAlways = ConcurrentHashMap.newKeySet();
    private static final Set<Long> ghostAccountNever = ConcurrentHashMap.newKeySet();

    private static volatile boolean loaded;

    public static synchronized void resetForWipe() {
        deletedOff.clear();
        editedOff.clear();
        deletedAlways.clear();
        editedAlways.clear();
        topicDeletedOff.clear();
        topicEditedOff.clear();
        topicDeletedAlways.clear();
        topicEditedAlways.clear();
        ghostAlways.clear();
        ghostNever.clear();
        ghostAccountAlways.clear();
        ghostAccountNever.clear();
        loaded = false;
    }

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
        loadInto(deletedAlways, p.getStringSet(KEY_DELETED_ALWAYS, null));
        loadInto(editedAlways, p.getStringSet(KEY_EDITED_ALWAYS, null));
        Set<Long> legacy = new HashSet<>();
        loadInto(legacy, p.getStringSet(KEY_ENABLED, null));
        deletedAlways.addAll(legacy);
        editedAlways.addAll(legacy);
        loadStringsInto(topicDeletedOff, p.getStringSet(KEY_TOPIC_DELETED_OFF, null));
        loadStringsInto(topicEditedOff, p.getStringSet(KEY_TOPIC_EDITED_OFF, null));
        loadStringsInto(topicDeletedAlways, p.getStringSet(KEY_TOPIC_DELETED_ALWAYS, null));
        loadStringsInto(topicEditedAlways, p.getStringSet(KEY_TOPIC_EDITED_ALWAYS, null));
        loadInto(ghostAlways, p.getStringSet(KEY_GHOST_ALWAYS, null));
        loadInto(ghostNever, p.getStringSet(KEY_GHOST_NEVER, null));
        loadInto(ghostAccountAlways, p.getStringSet(KEY_GHOST_ACC_ALWAYS, null));
        loadInto(ghostAccountNever, p.getStringSet(KEY_GHOST_ACC_NEVER, null));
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

    private static void loadStringsInto(Set<String> target, Set<String> raw) {
        target.clear();
        if (raw == null) {
            return;
        }
        for (String s : raw) {
            if (s != null && s.indexOf(':') > 0) {
                target.add(s);
            }
        }
    }

    private static synchronized void save() {
        if (ApplicationLoader.applicationContext == null) {
            return;
        }
        prefs().edit()
                .putStringSet(KEY_DELETED_OFF, toSet(deletedOff))
                .putStringSet(KEY_EDITED_OFF, toSet(editedOff))
                .putStringSet(KEY_DELETED_ALWAYS, toSet(deletedAlways))
                .putStringSet(KEY_EDITED_ALWAYS, toSet(editedAlways))
                .putStringSet(KEY_ENABLED, new HashSet<>())
                .putStringSet(KEY_TOPIC_DELETED_OFF, new HashSet<>(topicDeletedOff))
                .putStringSet(KEY_TOPIC_EDITED_OFF, new HashSet<>(topicEditedOff))
                .putStringSet(KEY_TOPIC_DELETED_ALWAYS, new HashSet<>(topicDeletedAlways))
                .putStringSet(KEY_TOPIC_EDITED_ALWAYS, new HashSet<>(topicEditedAlways))
                .putStringSet(KEY_GHOST_ALWAYS, toSet(ghostAlways))
                .putStringSet(KEY_GHOST_NEVER, toSet(ghostNever))
                .putStringSet(KEY_GHOST_ACC_ALWAYS, toSet(ghostAccountAlways))
                .putStringSet(KEY_GHOST_ACC_NEVER, toSet(ghostAccountNever))
                .apply();
    }

    private static Set<String> toSet(Set<Long> source) {
        Set<String> result = new HashSet<>(source.size());
        for (Long id : source) {
            result.add(String.valueOf(id));
        }
        return result;
    }

    private static String topicKey(long dialogId, long topicId) {
        return dialogId + ":" + topicId;
    }

    private static Long dialogFromTopicKey(String key) {
        if (key == null) {
            return null;
        }
        int colon = key.indexOf(':');
        if (colon <= 0) {
            return null;
        }
        try {
            return Long.parseLong(key.substring(0, colon));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long topicFromTopicKey(String key) {
        if (key == null) {
            return null;
        }
        int colon = key.indexOf(':');
        if (colon <= 0 || colon + 1 >= key.length()) {
            return null;
        }
        try {
            return Long.parseLong(key.substring(colon + 1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isTopicKeyForChat(String key, long dialogId) {
        Long id = dialogFromTopicKey(key);
        return id != null && id == dialogId;
    }

    /** Whether deleted messages are kept in this chat (whole dialog, no topic override). */
    public static boolean keepDeleted(long dialogId) {
        return keepDeleted(dialogId, 0);
    }

    /**
     * Whether deleted messages are kept in this chat/topic.
     * topicId == 0 means the whole dialog; a non-zero topic checks its own override first and
     * falls back to the dialog override and then the global switch.
     */
    public static synchronized boolean keepDeleted(long dialogId, long topicId) {
        ensureLoaded();
        if (topicId != 0) {
            String tk = topicKey(dialogId, topicId);
            if (topicDeletedOff.contains(tk)) {
                return false;
            }
            if (topicDeletedAlways.contains(tk)) {
                return true;
            }
        }
        if (deletedOff.contains(dialogId)) {
            return false;
        }
        if (deletedAlways.contains(dialogId)) {
            return true;
        }
        return NovagramConfig.saveDeletedMessages;
    }

    /** Whether edited messages are kept in this chat (whole dialog, no topic override). */
    public static boolean keepEdited(long dialogId) {
        return keepEdited(dialogId, 0);
    }

    /** Whether edited messages are kept in this chat/topic. */
    public static synchronized boolean keepEdited(long dialogId, long topicId) {
        ensureLoaded();
        if (topicId != 0) {
            String tk = topicKey(dialogId, topicId);
            if (topicEditedOff.contains(tk)) {
                return false;
            }
            if (topicEditedAlways.contains(tk)) {
                return true;
            }
        }
        if (editedOff.contains(dialogId)) {
            return false;
        }
        if (editedAlways.contains(dialogId)) {
            return true;
        }
        return NovagramConfig.saveEditedMessages;
    }

    /** True when this chat (or one of its topics) has an explicit keep override. */
    public static synchronized boolean hasOverride(long dialogId) {
        ensureLoaded();
        if (deletedAlways.contains(dialogId) || editedAlways.contains(dialogId)
                || deletedOff.contains(dialogId) || editedOff.contains(dialogId)) {
            return true;
        }
        return hasAnyTopicOverride(dialogId);
    }

    /** True when a topic has an explicit override. */
    public static synchronized boolean hasTopicOverride(long dialogId, long topicId) {
        ensureLoaded();
        if (topicId == 0) {
            return false;
        }
        String tk = topicKey(dialogId, topicId);
        return topicDeletedAlways.contains(tk) || topicEditedAlways.contains(tk)
                || topicDeletedOff.contains(tk) || topicEditedOff.contains(tk);
    }

    /** True when any topic of this dialog has an explicit override. */
    public static synchronized boolean hasAnyTopicOverride(long dialogId) {
        ensureLoaded();
        for (String key : topicDeletedAlways) {
            if (isTopicKeyForChat(key, dialogId)) return true;
        }
        for (String key : topicEditedAlways) {
            if (isTopicKeyForChat(key, dialogId)) return true;
        }
        for (String key : topicDeletedOff) {
            if (isTopicKeyForChat(key, dialogId)) return true;
        }
        for (String key : topicEditedOff) {
            if (isTopicKeyForChat(key, dialogId)) return true;
        }
        return false;
    }

    /** Explicit deleted-message mode at the dialog level: 0 inherit, 1 always, 2 never. */
    public static int getDeletedMode(long dialogId) {
        return getDeletedMode(dialogId, 0);
    }

    /** Explicit deleted-message mode at the dialog (topicId == 0) or topic level. */
    public static synchronized int getDeletedMode(long dialogId, long topicId) {
        ensureLoaded();
        if (topicId != 0) {
            String tk = topicKey(dialogId, topicId);
            if (topicDeletedAlways.contains(tk)) return 1;
            if (topicDeletedOff.contains(tk)) return 2;
            return 0;
        }
        if (deletedAlways.contains(dialogId)) return 1;
        if (deletedOff.contains(dialogId)) return 2;
        return 0;
    }

    /** Explicit edited-message mode at the dialog level: 0 inherit, 1 always, 2 never. */
    public static int getEditedMode(long dialogId) {
        return getEditedMode(dialogId, 0);
    }

    /** Explicit edited-message mode at the dialog (topicId == 0) or topic level. */
    public static synchronized int getEditedMode(long dialogId, long topicId) {
        ensureLoaded();
        if (topicId != 0) {
            String tk = topicKey(dialogId, topicId);
            if (topicEditedAlways.contains(tk)) return 1;
            if (topicEditedOff.contains(tk)) return 2;
            return 0;
        }
        if (editedAlways.contains(dialogId)) return 1;
        if (editedOff.contains(dialogId)) return 2;
        return 0;
    }

    /** Applies a deleted-message mode (0 inherit, 1 always, 2 never) to a dialog or topic. */
    public static synchronized void setDeletedMode(long dialogId, long topicId, int mode) {
        ensureLoaded();
        if (topicId != 0) {
            String tk = topicKey(dialogId, topicId);
            topicDeletedAlways.remove(tk);
            topicDeletedOff.remove(tk);
            if (mode == 1) {
                topicDeletedAlways.add(tk);
            } else if (mode == 2) {
                topicDeletedOff.add(tk);
            }
            save();
            return;
        }
        deletedAlways.remove(dialogId);
        deletedOff.remove(dialogId);
        if (mode == 1) {
            deletedAlways.add(dialogId);
        } else if (mode == 2) {
            deletedOff.add(dialogId);
        }
        save();
    }

    /** Applies an edited-message mode (0 inherit, 1 always, 2 never) to a dialog or topic. */
    public static synchronized void setEditedMode(long dialogId, long topicId, int mode) {
        ensureLoaded();
        if (topicId != 0) {
            String tk = topicKey(dialogId, topicId);
            topicEditedAlways.remove(tk);
            topicEditedOff.remove(tk);
            if (mode == 1) {
                topicEditedAlways.add(tk);
            } else if (mode == 2) {
                topicEditedOff.add(tk);
            }
            save();
            return;
        }
        editedAlways.remove(dialogId);
        editedOff.remove(dialogId);
        if (mode == 1) {
            editedAlways.add(dialogId);
        } else if (mode == 2) {
            editedOff.add(dialogId);
        }
        save();
    }

    public static void setDeletedMode(long dialogId, int mode) {
        setDeletedMode(dialogId, 0, mode);
    }

    public static void setEditedMode(long dialogId, int mode) {
        setEditedMode(dialogId, 0, mode);
    }

    /** Combined dialog-level mode kept for existing callers: 0 inherit, 1 always, 2 never. */
    public static synchronized int getMode(long dialogId) {
        return getMode(dialogId, 0);
    }

    /** Combined mode at dialog or topic level: 1 only if both kinds are always, 2 if both never. */
    public static synchronized int getMode(long dialogId, long topicId) {
        ensureLoaded();
        int deleted = getDeletedMode(dialogId, topicId);
        int edited = getEditedMode(dialogId, topicId);
        if (deleted == 1 && edited == 1) return 1;
        if (deleted == 2 && edited == 2) return 2;
        return 0;
    }

    /** Applies a combined mode from {@link #getMode} to one chat (or topic when topicId != 0). */
    public static void setMode(long dialogId, int mode) {
        setMode(dialogId, 0, mode);
    }

    /** Applies a combined mode to a chat or one of its topics. */
    public static void setMode(long dialogId, long topicId, int mode) {
        setDeletedMode(dialogId, topicId, mode);
        setEditedMode(dialogId, topicId, mode);
    }

    /** Topic ids of this dialog that have any explicit keep override. */
    public static synchronized Set<Long> getTopicOverrideIds(long dialogId) {
        ensureLoaded();
        Set<Long> result = new HashSet<>();
        addTopicIds(result, topicDeletedAlways, dialogId);
        addTopicIds(result, topicEditedAlways, dialogId);
        addTopicIds(result, topicDeletedOff, dialogId);
        addTopicIds(result, topicEditedOff, dialogId);
        return result;
    }

    private static void addTopicIds(Set<Long> result, Set<String> keys, long dialogId) {
        for (String key : keys) {
            Long id = dialogFromTopicKey(key);
            if (id != null && id == dialogId) {
                int colon = key.indexOf(':');
                if (colon > 0 && colon + 1 < key.length()) {
                    try {
                        result.add(Long.parseLong(key.substring(colon + 1)));
                    } catch (NumberFormatException ignore) {
                    }
                }
            }
        }
    }

    /** Clears all keep overrides for one topic. */
    public static synchronized void clearTopicOverrides(long dialogId, long topicId) {
        ensureLoaded();
        if (topicId == 0) {
            return;
        }
        String tk = topicKey(dialogId, topicId);
        boolean changed = topicDeletedAlways.remove(tk) | topicEditedAlways.remove(tk)
                | topicDeletedOff.remove(tk) | topicEditedOff.remove(tk);
        if (changed) {
            save();
        }
    }

    /** Chats (and chats with topic overrides) with an explicit keep/ghost override. */
    public static synchronized Set<Long> getOverriddenChats() {
        ensureLoaded();
        Set<Long> result = new HashSet<>(deletedAlways);
        result.addAll(editedAlways);
        result.addAll(deletedOff);
        result.addAll(editedOff);
        addTopicDialogs(result, topicDeletedAlways);
        addTopicDialogs(result, topicEditedAlways);
        addTopicDialogs(result, topicDeletedOff);
        addTopicDialogs(result, topicEditedOff);
        result.addAll(ghostAlways);
        result.addAll(ghostNever);
        return result;
    }

    private static void addTopicDialogs(Set<Long> result, Set<String> keys) {
        for (String key : keys) {
            Long dialogId = dialogFromTopicKey(key);
            if (dialogId != null) {
                result.add(dialogId);
            }
        }
    }

    /** True when this chat has an explicit Ghost Mode override. */
    public static synchronized boolean hasGhostOverride(long dialogId) {
        ensureLoaded();
        return ghostAlways.contains(dialogId) || ghostNever.contains(dialogId);
    }

    /** Ghost Mode override for a chat: 0 = inherit scope, 1 = always on, 2 = always off. */
    public static synchronized int getGhostMode(long dialogId) {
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
    public static synchronized void setGhostMode(long dialogId, int mode) {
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

    /** Per-account Ghost Mode override: 0 inherit, 1 always, 2 never. */
    public static synchronized int getAccountGhostMode(int account) {
        ensureLoaded();
        long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId != 0) {
            if (ghostAccountAlways.contains(selfId)) return 1;
            if (ghostAccountNever.contains(selfId)) return 2;
        }
        return 0;
    }

    public static synchronized void setAccountGhostMode(int account, int mode) {
        ensureLoaded();
        long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId == 0) {
            return;
        }
        ghostAccountAlways.remove(selfId);
        ghostAccountNever.remove(selfId);
        if (mode == 1) {
            ghostAccountAlways.add(selfId);
        } else if (mode == 2) {
            ghostAccountNever.add(selfId);
        }
        save();
    }

    /** Whether Ghost Mode applies to this chat in a given account. */
    public static synchronized boolean shouldGhost(int account, long dialogId) {
        ensureLoaded();
        if (ghostNever.contains(dialogId)) {
            return false;
        }
        if (ghostAlways.contains(dialogId)) {
            return true;
        }
        long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId != 0) {
            if (ghostAccountNever.contains(selfId)) {
                return false;
            }
            if (ghostAccountAlways.contains(selfId)) {
                return true;
            }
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
    public static synchronized org.json.JSONObject exportGhostJson() {
        ensureLoaded();
        org.json.JSONObject json = new org.json.JSONObject();
        try {
            json.put("always", toWireIdArray(ghostAlways));
            json.put("never", toWireIdArray(ghostNever));
        } catch (org.json.JSONException e) {
            FileLog.e(e);
        }
        return json;
    }

    /** Merges Ghost Mode overrides from another client; local entries win on conflict. */
    public static synchronized int mergeIncomingGhostJson(org.json.JSONObject json) {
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
            long wireId = arr.optLong(i, 0);
            long dialogId = NovagramHistoryStore.fromWirePeerId(wireId);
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
     * Serialises the per-chat and per-topic overrides for LAN sync. Only explicit overrides
     * travel, so the payload stays proportional to what the user actually changed.
     */
    public static synchronized org.json.JSONObject exportJson() {
        ensureLoaded();
        org.json.JSONObject json = new org.json.JSONObject();
        try {
            Set<Long> both = new HashSet<>(deletedAlways);
            both.retainAll(editedAlways);
            json.put("always", toWireIdArray(both));
            json.put("deleted_always", toWireIdArray(deletedAlways));
            json.put("edited_always", toWireIdArray(editedAlways));
            json.put("deleted_off", toWireIdArray(deletedOff));
            json.put("edited_off", toWireIdArray(editedOff));
            json.put("topic_deleted_always", toWireTopicArray(topicDeletedAlways));
            json.put("topic_edited_always", toWireTopicArray(topicEditedAlways));
            json.put("topic_deleted_off", toWireTopicArray(topicDeletedOff));
            json.put("topic_edited_off", toWireTopicArray(topicEditedOff));
        } catch (org.json.JSONException e) {
            FileLog.e(e);
        }
        return json;
    }

    private static org.json.JSONArray toWireIdArray(Set<Long> source) {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (Long id : source) {
            if (id != null && id != 0) {
                arr.put(String.valueOf(NovagramHistoryStore.toWirePeerId(id)));
            }
        }
        return arr;
    }

    private static org.json.JSONArray toWireTopicArray(Set<String> source) {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (String key : source) {
            Long dialogId = dialogFromTopicKey(key);
            Long topicId = topicFromTopicKey(key);
            if (dialogId != null && topicId != null) {
                arr.put(NovagramHistoryStore.toWirePeerId(dialogId) + ":" + topicId);
            }
        }
        return arr;
    }

    /** Merges overrides received from another client; local entries win on conflict. */
    public static synchronized int mergeIncomingJson(org.json.JSONObject json) {
        if (json == null) {
            return 0;
        }
        ensureLoaded();
        int merged = 0;
        merged += mergeInto(deletedAlways, deletedOff, json.optJSONArray("always"));
        merged += mergeInto(editedAlways, editedOff, json.optJSONArray("always"));
        merged += mergeInto(deletedAlways, deletedOff, json.optJSONArray("deleted_always"));
        merged += mergeInto(editedAlways, editedOff, json.optJSONArray("edited_always"));
        merged += mergeInto(deletedOff, deletedAlways, json.optJSONArray("deleted_off"));
        merged += mergeInto(editedOff, editedAlways, json.optJSONArray("edited_off"));
        merged += mergeTopicInto(topicDeletedAlways, topicDeletedOff, json.optJSONArray("topic_deleted_always"));
        merged += mergeTopicInto(topicEditedAlways, topicEditedOff, json.optJSONArray("topic_edited_always"));
        merged += mergeTopicInto(topicDeletedOff, topicDeletedAlways, json.optJSONArray("topic_deleted_off"));
        merged += mergeTopicInto(topicEditedOff, topicEditedAlways, json.optJSONArray("topic_edited_off"));
        if (merged > 0) {
            save();
        }
        return merged;
    }

    private static int mergeInto(Set<Long> target, Set<Long> opposite, org.json.JSONArray arr) {
        if (arr == null) {
            return 0;
        }
        int merged = 0;
        for (int i = 0; i < arr.length(); i++) {
            long wireId;
            try {
                wireId = Long.parseLong(arr.optString(i, "0"));
            } catch (NumberFormatException e) {
                wireId = arr.optLong(i, 0);
            }
            long dialogId = NovagramHistoryStore.fromWirePeerId(wireId);
            if (dialogId == 0 || opposite.contains(dialogId)) {
                continue;
            }
            if (target.add(dialogId)) {
                merged++;
            }
        }
        return merged;
    }

    private static int mergeTopicInto(Set<String> target, Set<String> opposite, org.json.JSONArray arr) {
        if (arr == null) {
            return 0;
        }
        int merged = 0;
        for (int i = 0; i < arr.length(); i++) {
            String rawKey = arr.optString(i, "");
            Long wireDialog = dialogFromTopicKey(rawKey);
            Long topicId = topicFromTopicKey(rawKey);
            if (wireDialog == null || topicId == null) {
                continue;
            }
            long dialogId = NovagramHistoryStore.fromWirePeerId(wireDialog);
            if (dialogId == 0) {
                continue;
            }
            String key = topicKey(dialogId, topicId);
            if (opposite.contains(key)) {
                continue;
            }
            if (target.add(key)) {
                merged++;
            }
        }
        return merged;
    }
}
