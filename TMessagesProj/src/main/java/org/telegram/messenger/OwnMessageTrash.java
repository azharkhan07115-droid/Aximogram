package org.telegram.messenger;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;
import java.util.function.Consumer;

public final class OwnMessageTrash {
    private static final String TABLE = "deleted_text";
    private static final String KEY_PREFIX = "keepOwnDeletedText.";

    private OwnMessageTrash() {}

    public record Entry(long dialogId, int messageId, String text) {}

    public static boolean isEnabled(long owner) {
        return owner > 0 && MessagesController.getGlobalMainSettings().getBoolean(KEY_PREFIX + owner, false);
    }

    public static void setEnabled(long owner, boolean enabled) {
        if (owner > 0) {
            MessagesController.getGlobalMainSettings().edit().putBoolean(KEY_PREFIX + owner, enabled).apply();
        }
    }

    public static void collect(int account, long owner, MessageObject object, ArrayList<Entry> entries) {
        if (owner <= 0 || object == null || object.currentAccount != account || object.messageOwner == null
                || object.getId() <= 0 || !object.isOutOwner() || object.isEphemeral()) {
            return;
        }
        TLRPC.Message message = object.messageOwner;
        long dialog = object.getDialogId();
        if (message.fwd_from != null || message.noforwards || message.ttl_period > 0
                || message.ttl > 0 || message.via_bot_id != 0
                || message.message == null || message.message.isEmpty()
                || !MessageObject.isMediaEmpty(message)
                || MessagesController.getInstance(account).isPeerNoForwards(dialog)) {
            return;
        }
        boolean fromOwner = message.from_id instanceof TLRPC.TL_peerUser && message.from_id.user_id == owner;
        if (fromOwner || dialog == owner && message.from_id == null) {
            entries.add(new Entry(dialog, object.getId(), message.message));
        }
    }

    public static void keep(long owner, ArrayList<Entry> entries) {
        if (owner <= 0 || entries.isEmpty() || !isEnabled(owner)) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            try (SQLiteDatabase database = open(owner)) {
                database.beginTransaction();
                try {
                    for (Entry entry : entries) {
                        ContentValues values = new ContentValues(3);
                        values.put("dialog_id", entry.dialogId());
                        values.put("message_id", entry.messageId());
                        values.put("body", entry.text());
                        database.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_IGNORE);
                    }
                    database.setTransactionSuccessful();
                } finally {
                    database.endTransaction();
                }
            } catch (SQLiteException e) {
                FileLog.e(e);
            }
        });
    }

    public static void read(long owner, long dialogId, Consumer<ArrayList<Entry>> callback) {
        Utilities.globalQueue.postRunnable(() -> {
            ArrayList<Entry> entries = new ArrayList<>();
            if (owner > 0 && file(owner).exists()) {
                try (SQLiteDatabase database = open(owner);
                     Cursor cursor = database.query(TABLE, new String[]{"dialog_id", "message_id", "body"},
                             dialogId == 0 ? null : "dialog_id = ?",
                             dialogId == 0 ? null : new String[]{Long.toString(dialogId)}, null, null, "rowid DESC")) {
                    while (cursor.moveToNext()) {
                        entries.add(new Entry(cursor.getLong(0), cursor.getInt(1), cursor.getString(2)));
                    }
                } catch (SQLiteException e) {
                    FileLog.e(e);
                }
            }
            AndroidUtilities.runOnUIThread(() -> callback.accept(entries));
        });
    }

    public static void clear(long owner, long dialogId, Runnable onComplete) {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                if (owner > 0 && file(owner).exists()) {
                    if (dialogId == 0) {
                        SQLiteDatabase.deleteDatabase(file(owner));
                    } else {
                        try (SQLiteDatabase database = open(owner)) {
                            database.delete(TABLE, "dialog_id = ?", new String[]{Long.toString(dialogId)});
                        }
                    }
                }
            } catch (SQLiteException e) {
                FileLog.e(e);
            } finally {
                AndroidUtilities.runOnUIThread(onComplete);
            }
        });
    }

    private static File file(long owner) {
        return new File(ApplicationLoader.applicationContext.getNoBackupFilesDir(), "axiomgram-trash-" + owner + ".db");
    }

    private static SQLiteDatabase open(long owner) {
        SQLiteDatabase database = SQLiteDatabase.openOrCreateDatabase(file(owner), null);
        try {
            database.execSQL("CREATE TABLE IF NOT EXISTS deleted_text (dialog_id INTEGER NOT NULL, message_id INTEGER NOT NULL, body TEXT NOT NULL, UNIQUE (dialog_id, message_id))");
            return database;
        } catch (SQLiteException e) {
            database.close();
            throw e;
        }
    }
}
