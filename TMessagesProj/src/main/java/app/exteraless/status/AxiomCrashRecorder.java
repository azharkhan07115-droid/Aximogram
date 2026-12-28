package app.exteraless.status;

import android.content.Context;
import android.util.AtomicFile;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** One bounded pending Java crash per account, without exception messages or chat content. */
public final class AxiomCrashRecorder {
    private AxiomCrashRecorder(){}
    private static File file(Context context,String account)throws Exception{
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(account.getBytes(StandardCharsets.UTF_8));StringBuilder name=new StringBuilder("axiom_crash_");for(byte b:digest)name.append(String.format(Locale.US,"%02x",b&255));return new File(context.getNoBackupFilesDir(),name+".json");
    }
    public static void capture(Throwable error){
        try{
            Context context=ApplicationLoader.applicationContext;if(context==null||error==null)return;
            TLRPC.User user=UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser();if(user==null)return;
            String account=Long.toString(user.id);
            android.content.SharedPreferences prefs=context.getSharedPreferences("axiomgram_control",Context.MODE_PRIVATE);
            if(prefs.getInt("consent_"+account,0)!=1||!prefs.getBoolean("diagnostics_"+account,false))return;
            StringBuilder trace=new StringBuilder();Throwable cause=error;int frames=0;
            for(int depth=0;cause!=null&&depth<5;depth++,cause=cause.getCause()){
                trace.append(cause.getClass().getName()).append('\n');
                for(StackTraceElement f:cause.getStackTrace()){if(frames++>=80)break;trace.append("  at ").append(f.getClassName()).append('.').append(f.getMethodName()).append('(').append(f.getFileName()).append(':').append(f.getLineNumber()).append(")\n");}
            }
            SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);format.setTimeZone(TimeZone.getTimeZone("UTC"));
            JSONObject event=new JSONObject().put("event_id",AxiomControlClient.randomHex(16)).put("kind","crash").put("summary",error.getClass().getName()).put("stack",trace.toString()).put("runtime_id",AxiomControlClient.RUNTIME_ID).put("app_version",BuildConfig.VERSION_NAME).put("occurred_at",format.format(new Date()));
            AtomicFile out=new AtomicFile(file(context,account));FileOutputStream stream=null;
            try{stream=out.startWrite();stream.write(event.toString().getBytes(StandardCharsets.UTF_8));out.finishWrite(stream);}catch(Throwable ignored){if(stream!=null)out.failWrite(stream);}
        }catch(Throwable ignored){/* Diagnostics must never replace the app's original crash handling. */}
    }
    interface Sender{JSONObject send(JSONObject event)throws Exception;}
    static void upload(Context context,String account,Sender sender)throws Exception{
        android.content.SharedPreferences consent=context.getSharedPreferences("axiomgram_control",Context.MODE_PRIVATE);
        if(consent.getInt("consent_"+account,0)!=1||!consent.getBoolean("diagnostics_"+account,false)){clear(context,account);return;}
        AtomicFile out=new AtomicFile(file(context,account));File source=out.getBaseFile();if(!source.exists())return;
        if(source.length()>30000){out.delete();return;}
        JSONObject event=new JSONObject(new String(out.readFully(),StandardCharsets.UTF_8));
        // Old reports are dropped rather than retried forever outside the API's retention window.
        SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);format.setTimeZone(TimeZone.getTimeZone("UTC"));
        if(System.currentTimeMillis()-format.parse(event.getString("occurred_at")).getTime()>2592000000L){out.delete();return;}
        if(consent.getInt("consent_"+account,0)==1&&consent.getBoolean("diagnostics_"+account,false))sender.send(event);out.delete();
    }
    static void clear(Context context,String account){try{new AtomicFile(file(context,account)).delete();}catch(Exception ignored){}}
}
