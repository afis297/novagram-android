package org.telegram.novagram;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.FileLog;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Full snapshots of message versions before each edit.
 *
 * <p>Revisions keep the original message before the edit (text, entities, media metadata,
 * dates, forwards/replies) in SQLite and travel through sync in the same grouped format
 * the desktop client uses: {@code [{peer, msgId, entries:[{...snapshot, text, date}]}]}.
 */
public final class NovagramEditHistory {

    private NovagramEditHistory() {
    }

    public static void preload() {
        NovagramHistoryStore.currentAccount();
    }

    /** Stores the message as it was before the edit. Returns the revision id or 0. */
    public static long record(long dialogId, int mid, TLRPC.Message oldMessage) {
        long topicId = 0;
        if (oldMessage != null) {
            try {
                topicId = org.telegram.messenger.MessageObject.getTopicIdForMessage(
                        NovagramHistoryStore.currentAccount(), oldMessage, dialogId);
            } catch (Throwable ignored) {
            }
        }
        return record(dialogId, mid, oldMessage, topicId);
    }

    /** Stores the message as it was before the edit in a specific topic. */
    public static long record(long dialogId, int mid, TLRPC.Message oldMessage, long topicId) {
        return record(NovagramHistoryStore.currentAccount(), dialogId, mid, oldMessage, topicId);
    }

    /** Stores the message as it was before the edit for a specific account and topic. */
    public static long record(int account, long dialogId, int mid, TLRPC.Message oldMessage, long topicId) {
        if (oldMessage == null || dialogId == 0 || mid == 0) {
            return 0;
        }
        boolean hasText = oldMessage.message != null && !oldMessage.message.isEmpty();
        boolean hasMedia = oldMessage.media != null
                && !(oldMessage.media instanceof TLRPC.TL_messageMediaEmpty);
        if (!hasText && !hasMedia) {
            return 0;
        }
        JSONObject snapshot = NovagramHistoryStore.snapshotObject(account, oldMessage, dialogId, topicId);
        if (snapshot == null) {
            return 0;
        }
        try {
            snapshot.put("p", String.valueOf(NovagramHistoryStore.toWirePeerId(account, dialogId)));
            snapshot.put("m", String.valueOf(mid));
            snapshot.put("u", account);
            snapshot.put("cr", NovagramHistoryStore.nowSeconds());
        } catch (Throwable ignored) {
        }
        byte[] blob = NovagramHistoryStore.blobFromMessage(oldMessage);
        return NovagramHistoryStore.addEdit(
                account,
                dialogId,
                mid,
                snapshot.optLong("tp", topicId),
                snapshot.optInt("ed", 0),
                snapshot.optInt("cr", (int) NovagramHistoryStore.nowSeconds()),
                snapshot.toString(),
                blob);
    }

    public static boolean hasRevisions(long dialogId, int mid) {
        if (dialogId == 0 || mid == 0) {
            return false;
        }
        return NovagramHistoryStore.hasEdits(
                NovagramHistoryStore.currentAccount(), dialogId, mid);
    }

    public static ArrayList<NovagramHistoryStore.EditRow> queryRevisions(
            long dialogId, int mid, String search, int offset, int limit) {
        return NovagramHistoryStore.queryEdits(
                NovagramHistoryStore.currentAccount(), dialogId, mid, search, offset, limit);
    }

    public static boolean deleteRevision(long id) {
        return NovagramHistoryStore.deleteEdit(id);
    }

    /** Exports all revisions in the desktop-compatible grouped JSON array. */
    public static JSONArray exportJson() {
        JSONArray result = new JSONArray();
        int account = NovagramHistoryStore.currentAccount();
        ArrayList<NovagramHistoryStore.EditRow> rows = NovagramHistoryStore.allEdits(account);
        Map<String, JSONObject> groups = new LinkedHashMap<>();
        // rows are newest first; desktop emits entries oldest first inside each group.
        for (int i = rows.size() - 1; i >= 0; i--) {
            NovagramHistoryStore.EditRow row = rows.get(i);
            try {
                JSONObject entry;
                if (row.snapshot != null && !row.snapshot.isEmpty()) {
                    entry = new JSONObject(row.snapshot);
                } else {
                    entry = new JSONObject();
                }
                entry.put("p", String.valueOf(NovagramHistoryStore.toWirePeerId(row.dialogId)));
                entry.put("m", String.valueOf(row.mid));
                entry.put("u", account);
                String text = entry.optString("x", "");
                entry.put("text", text);
                int date = entry.optInt("ed", 0);
                if (date == 0) {
                    date = row.editDate != 0 ? row.editDate : (row.createdAt != 0 ? row.createdAt : entry.optInt("dt", 0));
                }
                entry.put("date", date);
                entry.put("ed", row.editDate);
                entry.put("cr", row.createdAt);
                entry.put("id", row.id);
                String key = NovagramHistoryStore.toWirePeerId(row.dialogId) + ":" + row.mid;
                JSONObject group = groups.get(key);
                if (group == null) {
                    group = new JSONObject();
                    group.put("peer", String.valueOf(NovagramHistoryStore.toWirePeerId(row.dialogId)));
                    group.put("msgId", String.valueOf(row.mid));
                    group.put("entries", new JSONArray());
                    groups.put(key, group);
                }
                group.getJSONArray("entries").put(entry);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        for (JSONObject group : groups.values()) {
            result.put(group);
        }
        return result;
    }

    /** Merges desktop or older-format edit history; returns the number of added revisions. */
    public static int mergeIncomingJson(JSONArray array) {
        if (array == null || array.length() == 0) {
            return 0;
        }
        int account = NovagramHistoryStore.currentAccount();
        int added = 0;
        for (int i = 0; i < array.length(); i++) {
            JSONObject group = array.optJSONObject(i);
            if (group == null) {
                continue;
            }
            if (group.has("entries")) {
                String rawPeer = group.optString("peer", "0");
                String rawMsg = group.optString("msgId", "0");
                JSONArray entries = group.optJSONArray("entries");
                if (entries != null) {
                    for (int e = 0; e < entries.length(); e++) {
                        added += mergeEntry(entries.optJSONObject(e), rawPeer, rawMsg, account);
                    }
                }
            } else {
                added += mergeEntry(group, null, null, account);
            }
        }
        return added;
    }

    private static int mergeEntry(JSONObject entry, String groupPeer, String groupMsg, int account) {
        if (entry == null) {
            return 0;
        }
        try {
            JSONObject snapshot = new JSONObject(entry.toString());
            String peerRaw = snapshot.optString("p", "");
            if (peerRaw.isEmpty() && groupPeer != null) {
                peerRaw = groupPeer;
                snapshot.put("p", peerRaw);
            }
            String msgRaw = snapshot.optString("m", "");
            if (msgRaw.isEmpty() && groupMsg != null) {
                msgRaw = groupMsg;
                snapshot.put("m", msgRaw);
            }
            if (!snapshot.has("x")) {
                snapshot.put("x", entry.optString("text", ""));
            }
            if (!snapshot.has("ed")) {
                snapshot.put("ed", entry.optInt("date",
                        entry.optInt("ed", 0)));
            }
            if (!snapshot.has("dt")) {
                snapshot.put("dt", entry.optInt("date", snapshot.optInt("ed", 0)));
            }
            if (!snapshot.has("cr")) {
                snapshot.put("cr", entry.optInt("cr", (int) NovagramHistoryStore.nowSeconds()));
            }
            snapshot.put("ver", 2);
            long wirePeer = NovagramHistoryStore.parseLong(peerRaw, 0);
            int mid = (int) NovagramHistoryStore.parseLong(msgRaw, 0);
            long dialogId = NovagramHistoryStore.fromWirePeerId(wirePeer);
            if (dialogId == 0 || mid == 0) {
                return 0;
            }
            String text = snapshot.optString("x", "");
            String mediaType = snapshot.optString("mt", "");
            if ((text == null || text.isEmpty()) && mediaType.isEmpty()) {
                return 0;
            }
            int editDate = snapshot.optInt("ed", entry.optInt("date", 0));
            int createdAt = snapshot.optInt("cr", (int) NovagramHistoryStore.nowSeconds());
            String snapshotText = snapshot.toString();
            byte[] blob = null;
            try {
                TLRPC.Message synthetic = NovagramHistoryStore.messageFromSnapshot(
                        snapshot, dialogId, mid);
                blob = NovagramHistoryStore.blobFromMessage(synthetic);
            } catch (Throwable ignored) {
            }
            long id = NovagramHistoryStore.addEdit(
                    account, dialogId, mid, snapshot.optLong("tp", 0L),
                    editDate, createdAt, snapshotText, blob);
            return id != 0 ? 1 : 0;
        } catch (Throwable e) {
            FileLog.e(e);
            return 0;
        }
    }
}
