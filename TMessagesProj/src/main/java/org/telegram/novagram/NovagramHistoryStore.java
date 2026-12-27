package org.telegram.novagram;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * SQLite storage shared by the kept-deleted-message archive and the edit history.
 *
 * <p>Both stores keep a full TL-serialized {@link TLRPC.Message} blob next to a compact
 * JSON snapshot with the same keys the desktop client uses, so text, entities, media,
 * forwards, replies, views and dates survive locally and travel through sync without
 * truncation or entry caps.
 */
public final class NovagramHistoryStore {

    private static final String DB_NAME = "novagram_history.db";
    private static final int DB_VERSION = 2;
    private static final Object LOCK = new Object();
    private static final int EDIT_PRUNE_INTERVAL = 100;
    private static final java.util.HashMap<Integer, Integer> editInsertsSincePrune = new java.util.HashMap<>();
    private static final ArrayList<File> pendingMediaDeletes = new ArrayList<>();
    private static Db helper;

    private NovagramHistoryStore() {
    }

    public static final class DeletedRow {
        public long dialogId;
        public int mid;
        public long timestamp;
        public long topicId;
        public String snapshot;
        public byte[] blob;
    }

    public static final class EditRow {
        public long id;
        public long dialogId;
        public int mid;
        public long topicId;
        public int editDate;
        public int createdAt;
        public String snapshot;
        public byte[] blob;
    }

    private static final class Db extends SQLiteOpenHelper {
        Db(Context context) {
            super(context, DB_NAME, null, DB_VERSION);
            setWriteAheadLoggingEnabled(true);
        }

        @Override
        public void onConfigure(SQLiteDatabase db) {
            super.onConfigure(db);
            try {
                db.enableWriteAheadLogging();
            } catch (Throwable ignore) {
            }
            try {
                db.execSQL("PRAGMA synchronous=NORMAL");
            } catch (Throwable ignore) {
            }
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS deleted_messages ("
                    + "account_id INTEGER NOT NULL DEFAULT 0,"
                    + "dialog_id INTEGER NOT NULL,"
                    + "mid INTEGER NOT NULL,"
                    + "ts INTEGER NOT NULL DEFAULT 0,"
                    + "topic_id INTEGER NOT NULL DEFAULT 0,"
                    + "snapshot TEXT NOT NULL DEFAULT '',"
                    + "blob BLOB,"
                    + "msg_text TEXT NOT NULL DEFAULT '',"
                    + "sender_id INTEGER NOT NULL DEFAULT 0,"
                    + "msg_date INTEGER NOT NULL DEFAULT 0,"
                    + "media_type TEXT NOT NULL DEFAULT '',"
                    + "media_title TEXT NOT NULL DEFAULT '',"
                    + "media_mime TEXT NOT NULL DEFAULT '',"
                    + "media_path TEXT NOT NULL DEFAULT '',"
                    + "PRIMARY KEY(account_id, dialog_id, mid))");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_deleted_dialog "
                    + "ON deleted_messages(account_id, dialog_id, topic_id, mid)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_deleted_date "
                    + "ON deleted_messages(account_id, dialog_id, msg_date)");
            db.execSQL("CREATE TABLE IF NOT EXISTS local_deleted_messages ("
                    + "account_id INTEGER NOT NULL DEFAULT 0,"
                    + "dialog_id INTEGER NOT NULL,"
                    + "mid INTEGER NOT NULL,"
                    + "ts INTEGER NOT NULL DEFAULT 0,"
                    + "PRIMARY KEY(account_id, dialog_id, mid))");
            db.execSQL("CREATE TABLE IF NOT EXISTS edited_messages ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "account_id INTEGER NOT NULL DEFAULT 0,"
                    + "dialog_id INTEGER NOT NULL,"
                    + "mid INTEGER NOT NULL,"
                    + "topic_id INTEGER NOT NULL DEFAULT 0,"
                    + "edit_date INTEGER NOT NULL DEFAULT 0,"
                    + "created_at INTEGER NOT NULL DEFAULT 0,"
                    + "snapshot TEXT NOT NULL DEFAULT '',"
                    + "blob BLOB,"
                    + "msg_text TEXT NOT NULL DEFAULT '',"
                    + "sender_id INTEGER NOT NULL DEFAULT 0,"
                    + "msg_date INTEGER NOT NULL DEFAULT 0,"
                    + "media_type TEXT NOT NULL DEFAULT '',"
                    + "media_title TEXT NOT NULL DEFAULT '',"
                    + "media_mime TEXT NOT NULL DEFAULT '',"
                    + "media_path TEXT NOT NULL DEFAULT '')");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_edited_message "
                    + "ON edited_messages(account_id, dialog_id, mid, id)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            if (oldVersion < 2) {
                for (String table : new String[]{"deleted_messages", "edited_messages"}) {
                    addColumnIfMissing(db, table, "msg_text", "TEXT NOT NULL DEFAULT ''");
                    addColumnIfMissing(db, table, "sender_id", "INTEGER NOT NULL DEFAULT 0");
                    addColumnIfMissing(db, table, "msg_date", "INTEGER NOT NULL DEFAULT 0");
                    addColumnIfMissing(db, table, "media_type", "TEXT NOT NULL DEFAULT ''");
                    addColumnIfMissing(db, table, "media_title", "TEXT NOT NULL DEFAULT ''");
                    addColumnIfMissing(db, table, "media_mime", "TEXT NOT NULL DEFAULT ''");
                    addColumnIfMissing(db, table, "media_path", "TEXT NOT NULL DEFAULT ''");
                }
                try {
                    db.execSQL("CREATE INDEX IF NOT EXISTS idx_deleted_date ON deleted_messages(account_id, dialog_id, msg_date)");
                } catch (Throwable ignore) {
                }
                backfillStructuredColumns(db, "deleted_messages", "account_id, dialog_id, mid");
                backfillStructuredColumns(db, "edited_messages", "id");
            }
        }

        private void addColumnIfMissing(SQLiteDatabase db, String table, String column, String definition) {
            try {
                db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            } catch (Throwable ignore) {
            }
        }

        private void backfillStructuredColumns(SQLiteDatabase db, String table, String keyColumn) {
            Cursor cursor = null;
            try {
                String[] cols = keyColumn.split(",");
                StringBuilder select = new StringBuilder();
                StringBuilder where = new StringBuilder();
                for (int i = 0; i < cols.length; i++) {
                    String col = cols[i].trim();
                    if (select.length() > 0) {
                        select.append(", ");
                        where.append(" AND ");
                    }
                    select.append(col);
                    where.append(col).append("=?");
                }
                select.append(", snapshot");
                cursor = db.rawQuery("SELECT " + select + " FROM " + table, null);
                while (cursor != null && cursor.moveToNext()) {
                    String snapshot = cursor.getString(cols.length);
                    ContentValues values = new ContentValues();
                    putStructuredValues(values, snapshot);
                    ArrayList<String> args = new ArrayList<>();
                    for (int i = 0; i < cols.length; i++) {
                        args.add(cursor.getString(i));
                    }
                    db.update(table, values, where.toString(), args.toArray(new String[0]));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
        }
    }

    private static SQLiteDatabase db() {
        if (ApplicationLoader.applicationContext == null) {
            return null;
        }
        synchronized (LOCK) {
            if (helper == null) {
                helper = new Db(ApplicationLoader.applicationContext);
            }
            try {
                return helper.getWritableDatabase();
            } catch (Throwable e) {
                FileLog.e(e);
                return null;
            }
        }
    }

    public static void closeAndDelete(Context context) {
        synchronized (LOCK) {
            pendingMediaDeletes.clear();
            editInsertsSincePrune.clear();
            if (helper != null) {
                try {
                    helper.close();
                } catch (Throwable ignored) {
                }
                helper = null;
            }
            Context ctx = context != null ? context : ApplicationLoader.applicationContext;
            if (ctx != null) {
                try {
                    File dbFile = ctx.getDatabasePath(DB_NAME);
                    if (dbFile != null) {
                        dbFile.delete();
                        new File(dbFile.getPath() + "-wal").delete();
                        new File(dbFile.getPath() + "-shm").delete();
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        }
    }

    public static int currentAccount() {
        int account = UserConfig.selectedAccount;
        return account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
    }

    public static long nowSeconds() {
        return System.currentTimeMillis() / 1000L;
    }

    // --------------------------------------------------------------------- deleted archive

    public static void beginBatch() {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return;
            }
            try {
                if (!database.inTransaction()) {
                    database.beginTransaction();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    public static void endBatch(boolean successful) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                pendingMediaDeletes.clear();
                return;
            }
            ArrayList<File> toDelete = null;
            try {
                if (database.inTransaction()) {
                    if (successful) {
                        database.setTransactionSuccessful();
                    }
                    database.endTransaction();
                }
                if (successful && !pendingMediaDeletes.isEmpty()) {
                    toDelete = new ArrayList<>(pendingMediaDeletes);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                pendingMediaDeletes.clear();
            }
            if (toDelete != null) {
                deleteFiles(toDelete);
            }
        }
    }

    public static boolean hasLocalDeleted(int account, long dialogId, int mid) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return false;
            }
            Cursor cursor = null;
            try {
                cursor = database.query("local_deleted_messages", new String[]{"1"},
                        "account_id=? AND dialog_id=? AND mid=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)},
                        null, null, null, "1");
                return cursor != null && cursor.moveToFirst();
            } catch (Throwable e) {
                FileLog.e(e);
                return false;
            } finally {
                if (cursor != null) cursor.close();
            }
        }
    }

    private static void putStructuredValues(ContentValues values, String snapshot) {
        if (values == null) return;
        String text = "";
        String mediaType = "";
        String mediaTitle = "";
        String mediaMime = "";
        String mediaPath = "";
        long senderId = 0;
        int date = 0;
        if (snapshot != null && !snapshot.isEmpty()) {
            try {
                JSONObject json = new JSONObject(snapshot);
                text = json.optString("x", "");
                mediaType = json.optString("mt", "");
                mediaTitle = json.optString("mname", "");
                mediaMime = json.optString("mime", "");
                mediaPath = json.optString("mp", "");
                senderId = parseLong(json.optString("f", "0"), 0);
                date = json.optInt("ed", 0);
                if (date == 0) date = json.optInt("dt", 0);
            } catch (Throwable ignore) {
            }
        }
        values.put("msg_text", text != null ? text : "");
        values.put("sender_id", senderId);
        values.put("msg_date", date);
        values.put("media_type", mediaType != null ? mediaType : "");
        values.put("media_title", mediaTitle != null ? mediaTitle : "");
        values.put("media_mime", mediaMime != null ? mediaMime : "");
        values.put("media_path", mediaPath != null ? mediaPath : "");
    }

    public static boolean upsertKept(int account, long dialogId, int mid, long ts,
                                     long topicId, String snapshot, byte[] blob) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return false;
            }
            if (hasLocalDeletedLocked(database, account, dialogId, mid)) {
                return false;
            }
            long oldTs = 0;
            String oldSnapshot = null;
            byte[] oldBlob = null;
            Cursor cursor = null;
            try {
                cursor = database.query("deleted_messages", new String[]{"ts", "snapshot", "blob"},
                        "account_id=? AND dialog_id=? AND mid=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)},
                        null, null, null, "1");
                if (cursor != null && cursor.moveToFirst()) {
                    oldTs = cursor.getLong(0);
                    oldSnapshot = cursor.getString(1);
                    oldBlob = cursor.getBlob(2);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
            final long mergedTs = Math.max(ts, oldTs);
            final String finalSnapshot = (snapshot == null || snapshot.isEmpty() || "{}".equals(snapshot))
                    ? (oldSnapshot != null ? oldSnapshot : "")
                    : snapshot;
            final byte[] finalBlob = blob != null && blob.length > 0 ? blob : oldBlob;
            ContentValues values = new ContentValues();
            values.put("account_id", account);
            values.put("dialog_id", dialogId);
            values.put("mid", mid);
            values.put("ts", mergedTs);
            values.put("topic_id", topicId);
            values.put("snapshot", finalSnapshot);
            values.put("blob", finalBlob);
            putStructuredValues(values, finalSnapshot);
            try {
                return database.insertWithOnConflict("deleted_messages", null, values, SQLiteDatabase.CONFLICT_REPLACE) != -1;
            } catch (Throwable e) {
                FileLog.e(e);
                return false;
            }
        }
    }

    public static void markLocalDeleted(int account, long dialogId, int mid, long ts) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return;
            }
            long oldTs = 0;
            Cursor cursor = null;
            try {
                cursor = database.query("local_deleted_messages", new String[]{"ts"},
                        "account_id=? AND dialog_id=? AND mid=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)},
                        null, null, null, "1");
                if (cursor != null && cursor.moveToFirst()) {
                    oldTs = cursor.getLong(0);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
            ContentValues values = new ContentValues();
            values.put("account_id", account);
            values.put("dialog_id", dialogId);
            values.put("mid", mid);
            values.put("ts", Math.max(ts, oldTs));
            boolean ownTransaction = false;
            boolean committed = false;
            boolean deletedKept = false;
            try {
                if (!database.inTransaction()) {
                    database.beginTransaction();
                    ownTransaction = true;
                }
                deletedKept = database.delete("deleted_messages", "account_id=? AND dialog_id=? AND mid=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)}) > 0;
                database.insertWithOnConflict("local_deleted_messages", null, values, SQLiteDatabase.CONFLICT_REPLACE);
                if (ownTransaction) {
                    database.setTransactionSuccessful();
                    database.endTransaction();
                    committed = true;
                }
            } catch (Throwable e) {
                FileLog.e(e);
                try {
                    if (ownTransaction && database.inTransaction()) database.endTransaction();
                } catch (Throwable ignored) {
                }
            }
            if (deletedKept && (!ownTransaction || committed)) {
                ArrayList<File> files = findArchivedMediaFiles(account, dialogId, mid);
                if (ownTransaction) {
                    deleteFiles(files);
                } else {
                    pendingMediaDeletes.addAll(files);
                }
            }
        }
    }

    public static void deleteKept(int account, long dialogId, int mid) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return;
            }
            try {
                int deleted = database.delete("deleted_messages", "account_id=? AND dialog_id=? AND mid=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)});
                if (deleted > 0) {
                    scheduleMediaDeleteLocked(database, findArchivedMediaFiles(account, dialogId, mid));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    public static int clearKept(int account, long dialogId) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return 0;
            }
            try {
                int deleted;
                if (dialogId == 0) {
                    deleted = database.delete("deleted_messages", "account_id=?",
                            new String[]{String.valueOf(account)});
                } else {
                    deleted = database.delete("deleted_messages", "account_id=? AND dialog_id=?",
                            new String[]{String.valueOf(account), String.valueOf(dialogId)});
                }
                if (deleted > 0) {
                    scheduleMediaDeleteLocked(database,
                            findArchivedMediaFilesForDialog(account, dialogId));
                }
                return deleted;
            } catch (Throwable e) {
                FileLog.e(e);
                return 0;
            }
        }
    }

    private static ArrayList<File> archivedMediaDirFiles() {
        ArrayList<File> result = new ArrayList<>();
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return result;
        }
        File dir = new File(context.getFilesDir(), "owp_deleted_media");
        File[] files = dir.listFiles();
        if (files == null) {
            return result;
        }
        for (int i = 0; i < files.length; i++) {
            if (files[i] != null && files[i].isFile()) {
                result.add(files[i]);
            }
        }
        return result;
    }

    private static ArrayList<File> findArchivedMediaFiles(int account, long dialogId, int mid) {
        ArrayList<File> result = new ArrayList<>();
        String prefix = "acc" + account + "_" + dialogId + "_" + mid;
        ArrayList<File> files = archivedMediaDirFiles();
        for (int i = 0; i < files.size(); i++) {
            String name = files.get(i).getName();
            if (name.equals(prefix) || name.startsWith(prefix + ".")) {
                result.add(files.get(i));
            }
        }
        return result;
    }

    private static ArrayList<File> findArchivedMediaFilesForDialog(int account, long dialogId) {
        ArrayList<File> result = new ArrayList<>();
        String prefix = dialogId == 0
                ? "acc" + account + "_"
                : "acc" + account + "_" + dialogId + "_";
        ArrayList<File> files = archivedMediaDirFiles();
        for (int i = 0; i < files.size(); i++) {
            File file = files.get(i);
            String name = file.getName();
            if (!name.startsWith(prefix)) {
                continue;
            }
            if (dialogId != 0) {
                String rest = name.substring(prefix.length());
                int dot = rest.indexOf('.');
                String midPart = dot >= 0 ? rest.substring(0, dot) : rest;
                boolean digits = !midPart.isEmpty();
                for (int j = 0; j < midPart.length(); j++) {
                    char c = midPart.charAt(j);
                    if (c < '0' || c > '9') {
                        digits = false;
                        break;
                    }
                }
                if (!digits) {
                    continue;
                }
            }
            result.add(file);
        }
        return result;
    }

    private static void scheduleMediaDeleteLocked(SQLiteDatabase database, ArrayList<File> files) {
        if (files == null || files.isEmpty()) {
            return;
        }
        if (database != null && database.inTransaction()) {
            pendingMediaDeletes.addAll(files);
        } else {
            deleteFiles(files);
        }
    }

    private static void deleteFiles(ArrayList<File> files) {
        if (files == null) {
            return;
        }
        for (int i = 0; i < files.size(); i++) {
            try {
                File file = files.get(i);
                if (file != null && file.exists()) {
                    file.delete();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean hasKeptForDialog(int account, long dialogId) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return false;
            }
            Cursor cursor = null;
            try {
                cursor = database.query("deleted_messages", new String[]{"1"},
                        "account_id=? AND dialog_id=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId)},
                        null, null, null, "1");
                return cursor != null && cursor.moveToFirst();
            } catch (Throwable e) {
                FileLog.e(e);
                return false;
            } finally {
                if (cursor != null) cursor.close();
            }
        }
    }

    public static long keptTimestamp(int account, long dialogId, int mid) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return 0;
            }
            Cursor cursor = null;
            try {
                cursor = database.query("deleted_messages", new String[]{"ts"},
                        "account_id=? AND dialog_id=? AND mid=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)},
                        null, null, null, "1");
                if (cursor != null && cursor.moveToFirst()) {
                    return cursor.getLong(0);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
            return 0;
        }
    }

    public static long localTimestamp(int account, long dialogId, int mid) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return 0;
            }
            Cursor cursor = null;
            try {
                cursor = database.query("local_deleted_messages", new String[]{"ts"},
                        "account_id=? AND dialog_id=? AND mid=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)},
                        null, null, null, "1");
                if (cursor != null && cursor.moveToFirst()) {
                    return cursor.getLong(0);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
            return 0;
        }
    }

    public static ArrayList<DeletedRow> loadKeptMarkers(int account) {
        ArrayList<DeletedRow> result = new ArrayList<>();
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return result;
            }
            Cursor cursor = null;
            try {
                cursor = database.query("deleted_messages",
                        new String[]{"dialog_id", "mid", "ts", "topic_id"},
                        "account_id=?", new String[]{String.valueOf(account)},
                        null, null, null);
                while (cursor != null && cursor.moveToNext()) {
                    DeletedRow row = new DeletedRow();
                    row.dialogId = cursor.getLong(0);
                    row.mid = cursor.getInt(1);
                    row.timestamp = cursor.getLong(2);
                    row.topicId = cursor.getLong(3);
                    result.add(row);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
        }
        return result;
    }

    public static ArrayList<DeletedRow> loadLocalDeleted(int account) {
        ArrayList<DeletedRow> result = new ArrayList<>();
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return result;
            }
            Cursor cursor = null;
            try {
                cursor = database.query("local_deleted_messages",
                        new String[]{"dialog_id", "mid", "ts"},
                        "account_id=?", new String[]{String.valueOf(account)},
                        null, null, null);
                while (cursor != null && cursor.moveToNext()) {
                    DeletedRow row = new DeletedRow();
                    row.dialogId = cursor.getLong(0);
                    row.mid = cursor.getInt(1);
                    row.timestamp = cursor.getLong(2);
                    result.add(row);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
        }
        return result;
    }

    public static DeletedRow getKeptRow(int account, long dialogId, int mid) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return null;
            }
            Cursor cursor = null;
            try {
                cursor = database.query("deleted_messages",
                        new String[]{"dialog_id", "mid", "ts", "topic_id", "snapshot", "blob"},
                        "account_id=? AND dialog_id=? AND mid=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)},
                        null, null, null, "1");
                if (cursor != null && cursor.moveToFirst()) {
                    DeletedRow row = new DeletedRow();
                    row.dialogId = cursor.getLong(0);
                    row.mid = cursor.getInt(1);
                    row.timestamp = cursor.getLong(2);
                    row.topicId = cursor.getLong(3);
                    row.snapshot = cursor.getString(4);
                    row.blob = cursor.getBlob(5);
                    return row;
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
            return null;
        }
    }

    public static ArrayList<DeletedRow> queryDeleted(int account, long dialogId,
                                                     String search, int offset, int limit) {
        return queryDeleted(account, dialogId, search, null, null, offset, limit);
    }

    public static ArrayList<DeletedRow> queryDeleted(int account, long dialogId,
                                                     String search, String mediaKind, String searchKind,
                                                     int offset, int limit) {
        ArrayList<DeletedRow> result = new ArrayList<>();
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return result;
            }
            Cursor cursor = null;
            try {
                String sql = "SELECT dialog_id, mid, ts, topic_id, snapshot, blob FROM deleted_messages "
                        + "WHERE account_id=?";
                ArrayList<String> args = new ArrayList<>();
                args.add(String.valueOf(account));
                if (dialogId != 0) {
                    sql += " AND dialog_id=?";
                    args.add(String.valueOf(dialogId));
                }
                if (search != null && !search.trim().isEmpty()) {
                    String like = "%" + escapeLike(search.trim()) + "%";
                    sql += " AND (msg_text LIKE ? ESCAPE '\\' OR media_title LIKE ? ESCAPE '\\'"
                            + " OR media_mime LIKE ? ESCAPE '\\' OR media_type LIKE ? ESCAPE '\\'"
                            + " OR media_path LIKE ? ESCAPE '\\'"
                            + " OR CAST(mid AS TEXT) LIKE ? ESCAPE '\\'";
                    for (int i = 0; i < 6; i++) {
                        args.add(like);
                    }
                    String searchKindSql = mediaKindWhere(searchKind);
                    if (searchKindSql != null) {
                        sql += " OR " + searchKindSql;
                    }
                    sql += ")";
                }
                String mediaKindSql = mediaKindWhere(mediaKind);
                if (mediaKindSql != null) {
                    sql += " AND " + mediaKindSql;
                }
                sql += " ORDER BY mid DESC";
                if (limit > 0) {
                    sql += " LIMIT ? OFFSET ?";
                    args.add(String.valueOf(limit));
                    args.add(String.valueOf(Math.max(0, offset)));
                }
                cursor = database.rawQuery(sql, args.toArray(new String[0]));
                while (cursor.moveToNext()) {
                    DeletedRow row = new DeletedRow();
                    row.dialogId = cursor.getLong(0);
                    row.mid = cursor.getInt(1);
                    row.timestamp = cursor.getLong(2);
                    row.topicId = cursor.getLong(3);
                    row.snapshot = cursor.getString(4);
                    row.blob = cursor.getBlob(5);
                    result.add(row);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
        }
        return result;
    }

    /** SQL condition matching saved snapshots by media kind (photo/voice/round/video/document). */
    private static String mediaKindWhere(String kind) {
        if (kind == null) {
            return null;
        }
        kind = kind.trim().toLowerCase(Locale.US);
        if (kind.isEmpty() || "all".equals(kind)) {
            return null;
        }
        String mkPhoto = "snapshot LIKE '%\"mk\":\"photo\"%' ESCAPE '\\'";
        String mkImage = "snapshot LIKE '%\"mk\":\"image\"%' ESCAPE '\\'";
        String mkGif = "snapshot LIKE '%\"mk\":\"gif\"%' ESCAPE '\\'";
        String mkSticker = "snapshot LIKE '%\"mk\":\"sticker\"%' ESCAPE '\\'";
        String mkVoice = "snapshot LIKE '%\"mk\":\"voice\"%' ESCAPE '\\'";
        String mkRound = "snapshot LIKE '%\"mk\":\"round\"%' ESCAPE '\\'";
        String mkVideo = "snapshot LIKE '%\"mk\":\"video\"%' ESCAPE '\\'";
        String mkDocument = "snapshot LIKE '%\"mk\":\"document\"%' ESCAPE '\\'";
        if ("photo".equals(kind)) {
            return "((" + mkPhoto + " OR " + mkImage + " OR " + mkGif + " OR " + mkSticker
                    + " OR media_type='photo'"
                    + " OR (media_type='document' AND media_mime LIKE 'image/%')))";
        }
        if ("voice".equals(kind)) {
            return "((" + mkVoice + ") OR (media_mime LIKE 'audio/%' AND NOT (" + mkDocument + ")))";
        }
        if ("round".equals(kind)) {
            return "(" + mkRound + ")";
        }
        if ("video".equals(kind)) {
            return "((" + mkVideo + ") OR (media_mime LIKE 'video/%' AND NOT (" + mkRound + ")))";
        }
        if ("document".equals(kind)) {
            return "(media_type='document'"
                    + " AND NOT (" + mkVoice + ") AND NOT (" + mkRound + ") AND NOT (" + mkVideo + ")"
                    + " AND NOT (" + mkImage + ") AND NOT (" + mkGif + ") AND NOT (" + mkSticker + ")"
                    + " AND media_mime NOT LIKE 'video/%'"
                    + " AND media_mime NOT LIKE 'image/%'"
                    + " AND (NOT (media_mime LIKE 'audio/%') OR " + mkDocument + "))";
        }
        return null;
    }

    public static ArrayList<DeletedRow> allDeletedRows(int account, boolean local) {
        ArrayList<DeletedRow> result = new ArrayList<>();
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return result;
            }
            Cursor cursor = null;
            try {
                String table = local ? "local_deleted_messages" : "deleted_messages";
                String columns = local ? "dialog_id, mid, ts" : "dialog_id, mid, ts, topic_id, snapshot, blob";
                cursor = database.query(table, columns.split(", "),
                        "account_id=?", new String[]{String.valueOf(account)}, null, null, null);
                while (cursor != null && cursor.moveToNext()) {
                    DeletedRow row = new DeletedRow();
                    row.dialogId = cursor.getLong(0);
                    row.mid = cursor.getInt(1);
                    row.timestamp = cursor.getLong(2);
                    if (!local) {
                        row.topicId = cursor.getLong(3);
                        row.snapshot = cursor.getString(4);
                        row.blob = cursor.getBlob(5);
                    }
                    result.add(row);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
        }
        return result;
    }

    private static boolean hasLocalDeletedLocked(SQLiteDatabase database, int account, long dialogId, int mid) {
        Cursor cursor = null;
        try {
            cursor = database.query("local_deleted_messages", new String[]{"1"},
                    "account_id=? AND dialog_id=? AND mid=?",
                    new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)},
                    null, null, null, "1");
            return cursor != null && cursor.moveToFirst();
        } catch (Throwable e) {
            return false;
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    // --------------------------------------------------------------------- edit history

    public static long addEdit(int account, long dialogId, int mid, long topicId,
                               int editDate, int createdAt, String snapshot, byte[] blob) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return 0;
            }
            // Skip an identical latest revision (the same edit can be observed by both the
            // storage thread and the chat UI).
            EditRow latest = latestEditLocked(database, account, dialogId, mid);
            if (latest != null && sameRevision(latest.snapshot, snapshot, latest.editDate, editDate)) {
                return 0;
            }
            ContentValues values = new ContentValues();
            values.put("account_id", account);
            values.put("dialog_id", dialogId);
            values.put("mid", mid);
            values.put("topic_id", topicId);
            values.put("edit_date", editDate);
            values.put("created_at", createdAt);
            values.put("snapshot", snapshot != null ? snapshot : "");
            values.put("blob", blob);
            putStructuredValues(values, snapshot);
            try {
                long rowId = database.insert("edited_messages", null, values);
                if (rowId != -1) {
                    Integer prev = editInsertsSincePrune.get(account);
                    int count = (prev != null ? prev : 0) + 1;
                    if (count >= EDIT_PRUNE_INTERVAL) {
                        editInsertsSincePrune.put(account, 0);
                        // Keep edit history bounded per account (20k newest revisions).
                        database.execSQL(
                                "DELETE FROM edited_messages WHERE account_id=? AND id NOT IN ("
                                        + "SELECT id FROM edited_messages WHERE account_id=? ORDER BY id DESC LIMIT 20000)",
                                new Object[]{account, account});
                    } else {
                        editInsertsSincePrune.put(account, count);
                    }
                }
                return rowId;
            } catch (Throwable e) {
                FileLog.e(e);
                return 0;
            }
        }
    }

    private static EditRow latestEditLocked(SQLiteDatabase database, int account, long dialogId, int mid) {
        Cursor cursor = null;
        try {
            cursor = database.query("edited_messages",
                    new String[]{"id", "dialog_id", "mid", "topic_id", "edit_date", "created_at", "snapshot", "blob"},
                    "account_id=? AND dialog_id=? AND mid=?",
                    new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)},
                    null, null, "id DESC", "1");
            if (cursor != null && cursor.moveToFirst()) {
                return readEditRow(cursor);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) cursor.close();
        }
        return null;
    }

    public static boolean deleteEdit(long id) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return false;
            }
            try {
                return database.delete("edited_messages", "id=?", new String[]{String.valueOf(id)}) > 0;
            } catch (Throwable e) {
                FileLog.e(e);
                return false;
            }
        }
    }

    public static boolean hasEdits(int account, long dialogId, int mid) {
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return false;
            }
            Cursor cursor = null;
            try {
                cursor = database.query("edited_messages", new String[]{"1"},
                        "account_id=? AND dialog_id=? AND mid=?",
                        new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(mid)},
                        null, null, null, "1");
                return cursor != null && cursor.moveToFirst();
            } catch (Throwable e) {
                FileLog.e(e);
                return false;
            } finally {
                if (cursor != null) cursor.close();
            }
        }
    }

    public static ArrayList<EditRow> queryEdits(int account, long dialogId, int mid,
                                                String search, int offset, int limit) {
        ArrayList<EditRow> result = new ArrayList<>();
        synchronized (LOCK) {
            SQLiteDatabase database = db();
            if (database == null) {
                return result;
            }
            Cursor cursor = null;
            try {
                String sql = "SELECT id, dialog_id, mid, topic_id, edit_date, created_at, snapshot, blob "
                        + "FROM edited_messages WHERE account_id=?";
                ArrayList<String> args = new ArrayList<>();
                args.add(String.valueOf(account));
                if (dialogId != 0) {
                    sql += " AND dialog_id=?";
                    args.add(String.valueOf(dialogId));
                }
                if (mid != 0) {
                    sql += " AND mid=?";
                    args.add(String.valueOf(mid));
                }
                if (search != null && !search.trim().isEmpty()) {
                    String like = "%" + escapeLike(search.trim()) + "%";
                    sql += " AND (msg_text LIKE ? ESCAPE '\\' OR media_title LIKE ? ESCAPE '\\' OR media_mime LIKE ? ESCAPE '\\')";
                    args.add(like);
                    args.add(like);
                    args.add(like);
                }
                sql += " ORDER BY id DESC";
                if (limit > 0) {
                    sql += " LIMIT ? OFFSET ?";
                    args.add(String.valueOf(limit));
                    args.add(String.valueOf(Math.max(0, offset)));
                }
                cursor = database.rawQuery(sql, args.toArray(new String[0]));
                while (cursor.moveToNext()) {
                    result.add(readEditRow(cursor));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) cursor.close();
            }
        }
        return result;
    }

    public static ArrayList<EditRow> allEdits(int account) {
        return queryEdits(account, 0, 0, null, 0, 0);
    }

    private static EditRow readEditRow(Cursor cursor) {
        EditRow row = new EditRow();
        row.id = cursor.getLong(0);
        row.dialogId = cursor.getLong(1);
        row.mid = cursor.getInt(2);
        row.topicId = cursor.getLong(3);
        row.editDate = cursor.getInt(4);
        row.createdAt = cursor.getInt(5);
        row.snapshot = cursor.getString(6);
        row.blob = cursor.getBlob(7);
        return row;
    }

    private static boolean sameRevision(String oldSnapshot, String newSnapshot, int oldEdit, int newEdit) {
        if (!jsonField(oldSnapshot, "x").equals(jsonField(newSnapshot, "x"))) {
            return false;
        }
        if (!jsonField(oldSnapshot, "mp").equals(jsonField(newSnapshot, "mp"))) {
            return false;
        }
        if (!jsonField(oldSnapshot, "mt").equals(jsonField(newSnapshot, "mt"))) {
            return false;
        }
        if (newEdit != 0 && oldEdit != 0 && newEdit != oldEdit) {
            return false;
        }
        return true;
    }

    public static String jsonField(String json, String key) {
        if (json == null || json.isEmpty()) {
            return "";
        }
        try {
            return new JSONObject(json).optString(key, "");
        } catch (Throwable ignore) {
            return "";
        }
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    // --------------------------------------------------------------------- peer id helpers

    public static long toWirePeerId(long dialogId) {
        return toWirePeerId(currentAccount(), dialogId);
    }

    public static long toWirePeerId(int account, long dialogId) {
        if (dialogId == 0 || dialogId <= -1000000000000L) {
            return dialogId;
        }
        if (dialogId < 0) {
            long chatId = -dialogId;
            try {
                TLRPC.Chat chat = MessagesController.getInstance(account).getChat(chatId);
                if (chat != null && ChatObject.isChannel(chat)) {
                    return -1000000000000L + dialogId;
                }
            } catch (Throwable ignored) {
            }
        }
        return dialogId;
    }

    public static long fromWirePeerId(long wireId) {
        if (wireId <= -1000000000000L) {
            return wireId + 1000000000000L;
        }
        return wireId;
    }

    public static TLRPC.Peer peerFromWire(long wireId) {
        if (wireId == 0) {
            return null;
        }
        long dialog = fromWirePeerId(wireId);
        if (dialog < 0) {
            long id = -dialog;
            if (wireId <= -1000000000000L) {
                TLRPC.TL_peerChannel peer = new TLRPC.TL_peerChannel();
                peer.channel_id = id;
                return peer;
            }
            TLRPC.TL_peerChat peer = new TLRPC.TL_peerChat();
            peer.chat_id = id;
            return peer;
        }
        TLRPC.TL_peerUser peer = new TLRPC.TL_peerUser();
        peer.user_id = dialog;
        return peer;
    }

    // --------------------------------------------------------------------- snapshot building

    public static String snapshotFromMessage(TLRPC.Message message, long dialogId) {
        long did = dialogId != 0 ? dialogId
                : (message != null ? MessageObject.getDialogId(message) : 0);
        long topicId = 0;
        try {
            topicId = MessageObject.getTopicIdForMessage(currentAccount(), message, did);
        } catch (Throwable ignored) {
        }
        return snapshotFromMessage(message, dialogId, topicId);
    }

    public static String snapshotFromMessage(TLRPC.Message message, long dialogId, long topicId) {
        return snapshotFromMessage(currentAccount(), message, dialogId, topicId);
    }

    public static String snapshotFromMessage(int account, TLRPC.Message message, long dialogId, long topicId) {
        JSONObject json = snapshotObject(account, message, dialogId, topicId);
        return json != null ? json.toString() : "{}";
    }

    public static JSONObject snapshotObject(TLRPC.Message message, long dialogId) {
        long did = dialogId != 0 ? dialogId
                : (message != null ? MessageObject.getDialogId(message) : 0);
        long topicId = 0;
        try {
            topicId = MessageObject.getTopicIdForMessage(currentAccount(), message, did);
        } catch (Throwable ignored) {
        }
        return snapshotObject(message, dialogId, topicId);
    }

    public static JSONObject snapshotObject(TLRPC.Message message, long dialogId, long topicId) {
        return snapshotObject(currentAccount(), message, dialogId, topicId);
    }

    public static JSONObject snapshotObject(int account, TLRPC.Message message, long dialogId, long topicId) {
        if (message == null) {
            return null;
        }
        try {
            JSONObject json = new JSONObject();
            long wireDialog = toWirePeerId(account, dialogId != 0 ? dialogId : MessageObject.getDialogId(message));
            json.put("ver", 2);
            json.put("u", account);
            json.put("p", String.valueOf(wireDialog));
            json.put("m", String.valueOf(message.id));
            json.put("tp", topicId);
            json.put("g", String.valueOf(message.grouped_id));
            long from = toWirePeerId(account, MessageObject.getPeerId(message.from_id));
            json.put("f", String.valueOf(from));
            json.put("dt", message.date);
            json.put("ed", message.edit_date);
            json.put("vw", message.views);
            json.put("fw", message.forwards);
            json.put("o", message.out ? 1 : 0);
            json.put("pst", message.post ? 1 : 0);
            json.put("pa", message.post_author != null ? message.post_author : "");
            json.put("x", message.message != null ? message.message : "");
            json.put("ent", entitiesToJson(message.entities));
            fillMedia(json, message);
            if (message.fwd_from != null) {
                long fwdPeer = toWirePeerId(account, MessageObject.getPeerId(message.fwd_from.from_id));
                if (fwdPeer != 0) {
                    json.put("fwdp", String.valueOf(fwdPeer));
                }
                if (message.fwd_from.from_name != null) {
                    json.put("fwdn", message.fwd_from.from_name);
                }
                json.put("fwdd", message.fwd_from.date);
                if (message.fwd_from.post_author != null) {
                    json.put("fwda", message.fwd_from.post_author);
                }
            }
            if (message.reply_to != null) {
                long replyPeer = toWirePeerId(account, MessageObject.getPeerId(message.reply_to.reply_to_peer_id));
                if (replyPeer == 0) {
                    replyPeer = wireDialog;
                }
                json.put("rpp", String.valueOf(replyPeer));
                if (message.reply_to.reply_to_msg_id != 0) {
                    json.put("rpm", message.reply_to.reply_to_msg_id);
                }
                if (message.reply_to.reply_to_top_id != 0) {
                    json.put("rpt", message.reply_to.reply_to_top_id);
                }
                if (message.reply_to.forum_topic) {
                    json.put("rpf", 1);
                }
            }
            fillReactions(json, message);
            json.put("cr", nowSeconds());
            return json;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static void fillMedia(JSONObject json, TLRPC.Message message) throws Exception {
        TLRPC.MessageMedia media = message.media;
        String mediaType = "";
        String mime = "";
        String title = "";
        String path = message.attachPath != null ? message.attachPath : "";
        if (media instanceof TLRPC.TL_messageMediaPhoto) {
            mediaType = "photo";
            if (path.isEmpty()) {
                String name = MessageObject.getFileName(message);
                if (name != null) path = name;
            }
        } else if (media instanceof TLRPC.TL_messageMediaDocument) {
            mediaType = "document";
            TLRPC.Document document = ((TLRPC.TL_messageMediaDocument) media).document;
            if (document != null) {
                mime = document.mime_type != null ? document.mime_type : "";
                title = MessageObject.getFileName(document);
                if (title == null) title = "";
            }
            if (path.isEmpty()) {
                String name = MessageObject.getFileName(message);
                if (name != null) path = name;
            }
        } else if (media instanceof TLRPC.TL_messageMediaWebPage) {
            mediaType = "webpage";
        } else if (media instanceof TLRPC.TL_messageMediaPoll) {
            mediaType = "poll";
        } else if (media instanceof TLRPC.TL_messageMediaGeo || media instanceof TLRPC.TL_messageMediaVenue) {
            mediaType = "location";
        } else if (media instanceof TLRPC.TL_messageMediaContact) {
            mediaType = "contact";
        } else if (media instanceof TLRPC.TL_messageMediaGame) {
            mediaType = "game";
        }
        int duration = 0;
        int width = 0;
        int height = 0;
        String kind = mediaType;
        if (media instanceof TLRPC.TL_messageMediaDocument) {
            TLRPC.Document document = ((TLRPC.TL_messageMediaDocument) media).document;
            if (document != null) {
                if (MessageObject.isVoiceDocument(document)) {
                    kind = "voice";
                } else if (MessageObject.isRoundVideoDocument(document)) {
                    kind = "round";
                } else if (MessageObject.isGifDocument(document)) {
                    kind = "gif";
                } else if (MessageObject.isStickerDocument(document) || MessageObject.isAnimatedStickerDocument(document, true)) {
                    kind = "sticker";
                } else if (document.mime_type != null && document.mime_type.startsWith("image/")) {
                    kind = "image";
                } else if (document.mime_type != null && document.mime_type.startsWith("video/")) {
                    kind = "video";
                }
                for (int i = 0; i < document.attributes.size(); i++) {
                    TLRPC.DocumentAttribute attr = document.attributes.get(i);
                    if (attr instanceof TLRPC.TL_documentAttributeAudio || attr instanceof TLRPC.TL_documentAttributeVideo) {
                        if (attr.duration > 0) duration = (int) Math.round(attr.duration);
                        if (attr.w > 0 && attr.h > 0) {
                            width = attr.w;
                            height = attr.h;
                        }
                    }
                }
            }
        }
        if (!mediaType.isEmpty()) json.put("mt", mediaType);
        if (!kind.isEmpty()) json.put("mk", kind);
        if (!path.isEmpty()) json.put("mp", path);
        if (!mime.isEmpty()) json.put("mime", mime);
        if (!title.isEmpty()) json.put("mname", title);
        if (duration > 0) json.put("dur", duration);
        if (width > 0) json.put("w", width);
        if (height > 0) json.put("h", height);
    }

    private static void fillReactions(JSONObject json, TLRPC.Message message) throws Exception {
        if (message.reactions == null || message.reactions.results == null || message.reactions.results.isEmpty()) {
            return;
        }
        JSONArray arr = new JSONArray();
        for (TLRPC.ReactionCount reaction : message.reactions.results) {
            if (reaction == null) continue;
            JSONObject item = new JSONObject();
            String emoticon = "";
            if (reaction.reaction instanceof TLRPC.TL_reactionEmoji) {
                emoticon = ((TLRPC.TL_reactionEmoji) reaction.reaction).emoticon;
            } else if (reaction.reaction instanceof TLRPC.TL_reactionCustomEmoji) {
                emoticon = "custom:" + ((TLRPC.TL_reactionCustomEmoji) reaction.reaction).document_id;
            }
            item.put("e", emoticon != null ? emoticon : "");
            item.put("c", reaction.count);
            arr.put(item);
        }
        if (arr.length() > 0) json.put("rx", arr);
    }

    public static String reactionsLabel(JSONObject snapshot) {
        if (snapshot == null) return "";
        JSONArray arr = snapshot.optJSONArray("rx");
        if (arr == null || arr.length() == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject item = arr.optJSONObject(i);
            if (item == null) continue;
            String emoji = item.optString("e", "");
            int count = item.optInt("c", 0);
            if (emoji.isEmpty() || count <= 0) continue;
            if (emoji.startsWith("custom:")) emoji = "эмодзи";
            if (sb.length() > 0) sb.append(' ');
            sb.append(emoji).append(' ').append(count);
        }
        return sb.toString();
    }

    private static String entityType(TLRPC.MessageEntity entity) {
        if (entity instanceof TLRPC.TL_messageEntityBold) return "bold";
        if (entity instanceof TLRPC.TL_messageEntityItalic) return "italic";
        if (entity instanceof TLRPC.TL_messageEntityUnderline) return "underline";
        if (entity instanceof TLRPC.TL_messageEntityStrike) return "strike";
        if (entity instanceof TLRPC.TL_messageEntityCode) return "code";
        if (entity instanceof TLRPC.TL_messageEntityPre) return "pre";
        if (entity instanceof TLRPC.TL_messageEntityBlockquote) return "blockquote";
        if (entity instanceof TLRPC.TL_messageEntitySpoiler) return "spoiler";
        if (entity instanceof TLRPC.TL_messageEntityTextUrl) return "text_link";
        if (entity instanceof TLRPC.TL_messageEntityUrl) return "url";
        if (entity instanceof TLRPC.TL_messageEntityEmail) return "email";
        if (entity instanceof TLRPC.TL_messageEntityHashtag) return "hashtag";
        if (entity instanceof TLRPC.TL_messageEntityCashtag) return "cashtag";
        if (entity instanceof TLRPC.TL_messageEntityMention) return "mention";
        if (entity instanceof TLRPC.TL_messageEntityMentionName) return "mention_name";
        if (entity instanceof TLRPC.TL_messageEntityBotCommand) return "bot_command";
        if (entity instanceof TLRPC.TL_messageEntityPhone) return "phone";
        if (entity instanceof TLRPC.TL_messageEntityBankCard) return "bank_card";
        if (entity instanceof TLRPC.TL_messageEntityCustomEmoji) return "custom_emoji";
        if (entity instanceof TLRPC.TL_messageEntityFormattedDate) return "formatted_date";
        return "";
    }

    public static JSONArray entitiesToJson(ArrayList<TLRPC.MessageEntity> entities) {
        JSONArray result = new JSONArray();
        if (entities == null) {
            return result;
        }
        for (TLRPC.MessageEntity entity : entities) {
            if (entity == null) continue;
            String type = entityType(entity);
            if (type.isEmpty()) continue;
            try {
                JSONObject value = new JSONObject();
                value.put("t", type);
                value.put("o", entity.offset);
                value.put("l", entity.length);
                String data = "";
                if (entity instanceof TLRPC.TL_messageEntityTextUrl) {
                    data = ((TLRPC.TL_messageEntityTextUrl) entity).url;
                } else if (entity instanceof TLRPC.TL_messageEntityPre) {
                    data = ((TLRPC.TL_messageEntityPre) entity).language;
                } else if (entity instanceof TLRPC.TL_messageEntityCustomEmoji) {
                    data = String.valueOf(((TLRPC.TL_messageEntityCustomEmoji) entity).document_id);
                } else if (entity instanceof TLRPC.TL_messageEntityMentionName) {
                    data = String.valueOf(((TLRPC.TL_messageEntityMentionName) entity).user_id);
                }
                if (data != null && !data.isEmpty()) {
                    value.put("d", data);
                }
                result.put(value);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return result;
    }

    public static ArrayList<TLRPC.MessageEntity> entitiesFromJson(JSONArray array) {
        ArrayList<TLRPC.MessageEntity> result = new ArrayList<>();
        if (array == null) {
            return result;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject value = array.optJSONObject(i);
            if (value == null) continue;
            String type = value.optString("t", "");
            int offset = value.optInt("o", 0);
            int length = value.optInt("l", 0);
            if (length <= 0) continue;
            TLRPC.MessageEntity entity = null;
            if ("bold".equals(type)) entity = new TLRPC.TL_messageEntityBold();
            else if ("italic".equals(type)) entity = new TLRPC.TL_messageEntityItalic();
            else if ("underline".equals(type)) entity = new TLRPC.TL_messageEntityUnderline();
            else if ("strike".equals(type)) entity = new TLRPC.TL_messageEntityStrike();
            else if ("code".equals(type)) entity = new TLRPC.TL_messageEntityCode();
            else if ("pre".equals(type)) {
                TLRPC.TL_messageEntityPre pre = new TLRPC.TL_messageEntityPre();
                pre.language = value.optString("d", "");
                entity = pre;
            } else if ("blockquote".equals(type)) entity = new TLRPC.TL_messageEntityBlockquote();
            else if ("spoiler".equals(type)) entity = new TLRPC.TL_messageEntitySpoiler();
            else if ("text_link".equals(type)) {
                TLRPC.TL_messageEntityTextUrl link = new TLRPC.TL_messageEntityTextUrl();
                link.url = value.optString("d", "");
                entity = link;
            } else if ("url".equals(type)) entity = new TLRPC.TL_messageEntityUrl();
            else if ("email".equals(type)) entity = new TLRPC.TL_messageEntityEmail();
            else if ("hashtag".equals(type)) entity = new TLRPC.TL_messageEntityHashtag();
            else if ("cashtag".equals(type)) entity = new TLRPC.TL_messageEntityCashtag();
            else if ("mention".equals(type)) entity = new TLRPC.TL_messageEntityMention();
            else if ("mention_name".equals(type)) {
                TLRPC.TL_messageEntityMentionName mention = new TLRPC.TL_messageEntityMentionName();
                try {
                    mention.user_id = Long.parseLong(value.optString("d", "0"));
                } catch (Throwable ignored) {
                }
                entity = mention;
            } else if ("bot_command".equals(type)) entity = new TLRPC.TL_messageEntityBotCommand();
            else if ("phone".equals(type)) entity = new TLRPC.TL_messageEntityPhone();
            else if ("bank_card".equals(type)) entity = new TLRPC.TL_messageEntityBankCard();
            else if ("custom_emoji".equals(type)) {
                TLRPC.TL_messageEntityCustomEmoji emoji = new TLRPC.TL_messageEntityCustomEmoji();
                try {
                    emoji.document_id = Long.parseLong(value.optString("d", "0"));
                } catch (Throwable ignored) {
                }
                entity = emoji;
            } else if ("formatted_date".equals(type)) {
                entity = new TLRPC.TL_messageEntityFormattedDate();
            }
            if (entity != null) {
                entity.offset = offset;
                entity.length = length;
                result.add(entity);
            }
        }
        return result;
    }

    public static byte[] blobFromMessage(TLRPC.Message message) {
        if (message == null) {
            return null;
        }
        try {
            SerializedData data = new SerializedData();
            message.serializeToStream(data);
            byte[] bytes = data.toByteArray();
            data.cleanup();
            return bytes;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static TLRPC.Message messageFromBlob(byte[] blob) {
        if (blob == null || blob.length == 0) {
            return null;
        }
        try {
            SerializedData data = new SerializedData(blob);
            int constructor = data.readInt32(false);
            TLRPC.Message message = TLRPC.Message.TLdeserialize(data, constructor, false);
            data.cleanup();
            return message;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static TLRPC.Message messageFromSnapshot(JSONObject snapshot, long fallbackDialog, int fallbackMid) {
        if (snapshot == null) {
            return null;
        }
        try {
            TLRPC.TL_message message = new TLRPC.TL_message();
            message.id = (int) parseLong(snapshot.optString("m", String.valueOf(fallbackMid)), fallbackMid);
            long dialog = parseLong(snapshot.optString("p", "0"), 0);
            long internalDialog = fromWirePeerId(dialog);
            if (internalDialog == 0) internalDialog = fallbackDialog;
            message.peer_id = peerFromWire(toWirePeerId(internalDialog));
            message.dialog_id = internalDialog;
            long from = parseLong(snapshot.optString("f", "0"), 0);
            message.from_id = peerFromWire(from);
            message.date = snapshot.optInt("dt", 0);
            message.edit_date = snapshot.optInt("ed", 0);
            message.views = snapshot.optInt("vw", 0);
            message.forwards = snapshot.optInt("fw", 0);
            message.out = snapshot.optInt("o", 0) != 0;
            message.post = snapshot.optInt("pst", 0) != 0;
            message.post_author = snapshot.optString("pa", "");
            message.message = snapshot.optString("x", "");
            message.grouped_id = parseLong(snapshot.optString("g", "0"), 0);
            message.entities = entitiesFromJson(snapshot.optJSONArray("ent"));
            if (snapshot.has("mp")) message.attachPath = snapshot.optString("mp", "");
            String mediaType = snapshot.optString("mt", "");
            if ("photo".equals(mediaType)) {
                message.media = new TLRPC.TL_messageMediaPhoto();
            } else if ("document".equals(mediaType)) {
                TLRPC.TL_messageMediaDocument media = new TLRPC.TL_messageMediaDocument();
                TLRPC.TL_document document = new TLRPC.TL_document();
                document.mime_type = snapshot.optString("mime", "");
                String kind = snapshot.optString("mk", "");
                int dur = snapshot.optInt("dur", 0);
                int w = snapshot.optInt("w", 0);
                int h = snapshot.optInt("h", 0);
                if ("voice".equals(kind)) {
                    if (document.mime_type.isEmpty()) document.mime_type = "audio/ogg";
                    TLRPC.TL_documentAttributeAudio audio = new TLRPC.TL_documentAttributeAudio();
                    audio.voice = true;
                    audio.duration = dur;
                    document.attributes.add(audio);
                } else if ("round".equals(kind)) {
                    if (document.mime_type.isEmpty()) document.mime_type = "video/mp4";
                    TLRPC.TL_documentAttributeVideo video = new TLRPC.TL_documentAttributeVideo();
                    video.round_message = true;
                    video.duration = dur;
                    video.w = w;
                    video.h = h;
                    document.attributes.add(video);
                } else if ("video".equals(kind)) {
                    if (document.mime_type.isEmpty()) document.mime_type = "video/mp4";
                    TLRPC.TL_documentAttributeVideo video = new TLRPC.TL_documentAttributeVideo();
                    video.duration = dur;
                    video.w = w;
                    video.h = h;
                    document.attributes.add(video);
                } else if ("gif".equals(kind)) {
                    document.attributes.add(new TLRPC.TL_documentAttributeAnimated());
                } else if ("sticker".equals(kind)) {
                    TLRPC.TL_documentAttributeSticker sticker = new TLRPC.TL_documentAttributeSticker();
                    sticker.alt = "";
                    sticker.stickerset = new TLRPC.TL_inputStickerSetEmpty();
                    document.attributes.add(sticker);
                }
                media.document = document;
                message.media = media;
            } else if ("webpage".equals(mediaType)) {
                message.media = new TLRPC.TL_messageMediaWebPage();
            } else if ("location".equals(mediaType)) {
                message.media = new TLRPC.TL_messageMediaGeo();
            }
            if (snapshot.has("rpm")) {
                TLRPC.TL_messageReplyHeader reply = new TLRPC.TL_messageReplyHeader();
                reply.reply_to_msg_id = snapshot.optInt("rpm", 0);
                reply.reply_to_top_id = snapshot.optInt("rpt", 0);
                reply.forum_topic = snapshot.optInt("rpf", 0) != 0;
                reply.reply_to_peer_id = peerFromWire(parseLong(snapshot.optString("rpp", "0"), 0));
                message.reply_to = reply;
            }
            return message;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static long parseLong(String value, long fallback) {
        if (value == null) return fallback;
        try {
            return Long.parseLong(value);
        } catch (Throwable ignore) {
            return fallback;
        }
    }

    public static String formatTime(int timestamp) {
        if (timestamp <= 0) {
            return "";
        }
        try {
            return new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                    .format(new Date(timestamp * 1000L));
        } catch (Throwable ignore) {
            return "";
        }
    }

    public static String mediaLabel(JSONObject snapshot) {
        if (snapshot == null) return "";
        String type = snapshot.optString("mt", "");
        String kind = snapshot.optString("mk", "");
        if (type.isEmpty() && kind.isEmpty()) return "";
        String title = snapshot.optString("mname", "");
        int dur = snapshot.optInt("dur", 0);
        String suffix = dur > 0 ? " (" + dur + " с)" : "";
        if ("voice".equals(kind)) return "Голосовое сообщение" + suffix;
        if ("round".equals(kind)) return "Видеосообщение (кружочек)" + suffix;
        if ("image".equals(kind)) return "Изображение" + (title.isEmpty() ? "" : ": " + title);
        if ("video".equals(kind)) {
            return "Видео" + suffix + (title.isEmpty() ? "" : ": " + title);
        }
        if ("gif".equals(kind)) return "GIF";
        if ("sticker".equals(kind)) return "Стикер";
        if ("photo".equals(type)) return "Фото";
        if ("document".equals(type)) {
            return title.isEmpty() ? "Документ" : "Документ: " + title;
        }
        if ("webpage".equals(type)) return "Ссылка";
        if ("poll".equals(type)) return "Опрос";
        if ("location".equals(type)) return "Геолокация";
        if ("contact".equals(type)) return "Контакт";
        if ("game".equals(type)) return "Игра";
        return title.isEmpty() ? type : type + ": " + title;
    }

    public static String displayText(JSONObject snapshot, String fallbackText) {
        if (snapshot == null) {
            return fallbackText != null ? fallbackText : "";
        }
        String text = snapshot.optString("x", "");
        if (text == null) text = "";
        String media = mediaLabel(snapshot);
        StringBuilder extras = new StringBuilder();
        if (!media.isEmpty()) extras.append('[').append(media).append(']');
        String reactions = reactionsLabel(snapshot);
        if (!reactions.isEmpty()) {
            if (extras.length() > 0) extras.append(' ');
            extras.append("[Реакции: ").append(reactions).append(']');
        }
        int views = snapshot.optInt("vw", 0);
        int forwards = snapshot.optInt("fw", 0);
        if (views > 0 || forwards > 0) {
            if (extras.length() > 0) extras.append(' ');
            extras.append("[Просмотры: ").append(views).append(", пересылки: ").append(forwards).append(']');
        }
        if (text.isEmpty()) {
            return extras.length() == 0 ? "(пусто)" : extras.toString();
        }
        if (extras.length() > 0) {
            return text + "\n\n" + extras;
        }
        return text;
    }
}
