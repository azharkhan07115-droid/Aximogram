package org.telegram.ui;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

// Only preferences. No file paths, streams, messages or credentials.
final class CallSettings extends SQLiteOpenHelper {
    private static final Executor IO = Executors.newSingleThreadExecutor();
    private static CallSettings store;
    interface Loaded { void accept(int[] values); }

    private CallSettings() {
        super(ApplicationLoader.applicationContext,"axiom_call_settings.db",null,1);
    }
    private static SQLiteDatabase db() {
        if(store==null) store=new CallSettings();
        return store.getWritableDatabase();
    }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE settings(uid INTEGER PRIMARY KEY, blink INTEGER NOT NULL CHECK(blink IN (0,1)), sound INTEGER NOT NULL CHECK(sound IN (0,1)), effect INTEGER NOT NULL CHECK(effect BETWEEN 0 AND 2))");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) {
        throw new IllegalStateException("Unsupported call settings migration");
    }
    static void read(long uid,Loaded loaded) {
        IO.execute(()->{
            int[] values={0,1,0};
            try {
                if(uid>0) try(Cursor c=db().rawQuery("SELECT blink,sound,effect FROM settings WHERE uid=?",new String[]{Long.toString(uid)})){
                    if(c.moveToFirst()){
                        values[0]=c.getInt(0);
                        values[1]=c.getInt(1);
                        values[2]=Math.max(0,Math.min(2,c.getInt(2)));
                    }
                }
            } catch(RuntimeException e){FileLog.e(e);}
            AndroidUtilities.runOnUIThread(()->loaded.accept(values));
        });
    }
    static void write(long uid,boolean blink,boolean sound,int effect) {
        if(uid<=0)return;
        IO.execute(()->{
            try {
                db().execSQL("INSERT OR REPLACE INTO settings(uid,blink,sound,effect) VALUES(?,?,?,?)",new Object[]{uid,blink?1:0,sound?1:0,effect});
            } catch(RuntimeException e){FileLog.e(e);}
        });
    }
}
