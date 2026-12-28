package app.exteraless.status;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/** Opt-in diagnostics from this app only. Never reads system logcat or message data. */
final class AxiomDeviceDiagnostics {
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("axiomgram_control",Context.MODE_PRIVATE);}
    private static boolean enabled(Context c,String a){return prefs(c).getBoolean("diagnostics_"+a,false);}
    private static AtomicFile queue(Context c,String a)throws Exception{
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(a.getBytes(StandardCharsets.UTF_8));StringBuilder id=new StringBuilder();for(byte b:hash)id.append(String.format(Locale.ROOT,"%02x",b&255));
        return new AtomicFile(new File(c.getNoBackupFilesDir(),"axiom_diagnostics_"+id+".json"));
    }
    private static JSONObject event(String kind,String summary,String detail,long when,String runtime)throws Exception{
        SimpleDateFormat date=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);date.setTimeZone(TimeZone.getTimeZone("UTC"));
        return new JSONObject().put("event_id",AxiomControlClient.randomHex(16)).put("kind",kind).put("summary",summary).put("stack",detail).put("runtime_id",runtime).put("app_version",org.telegram.messenger.BuildConfig.VERSION_NAME).put("occurred_at",date.format(new Date(when)));
    }
    static synchronized void connectionFailure(Context c,String account,Exception error){
        try{
            if(!enabled(c,account))return;
            JSONArray pending=read(c,account);
            if(pending.length()>=16)return;
            pending.put(event("error","Control connection: "+error.getClass().getSimpleName(),"Android API "+Build.VERSION.SDK_INT+"; device "+Build.MANUFACTURER+" "+Build.MODEL,System.currentTimeMillis(),AxiomControlClient.RUNTIME_ID));write(c,account,pending);
        }catch(Exception ignored){}
    }
    private static JSONArray read(Context c,String a)throws Exception{AtomicFile f=queue(c,a);if(!f.getBaseFile().exists())return new JSONArray();if(f.getBaseFile().length()>65536){f.delete();return new JSONArray();}return new JSONArray(new String(f.readFully(),StandardCharsets.UTF_8));}
    private static void write(Context c,String a,JSONArray events)throws Exception{AtomicFile f=queue(c,a);FileOutputStream out=null;try{out=f.startWrite();out.write(events.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}catch(Exception error){if(out!=null)f.failWrite(out);throw error;}}
    static void upload(Context c,String account,AxiomCrashRecorder.Sender sender)throws Exception{
        JSONArray pending;
        synchronized(AxiomDeviceDiagnostics.class){
        if(!enabled(c,account)){clear(c,account);return;}
        pending=read(c,account);
        if(Build.VERSION.SDK_INT>=30){
            long after=prefs(c).getLong("exit_info_after_"+account,System.currentTimeMillis()-86400000L),newest=after;
            ActivityManager manager=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
            if(manager!=null)for(ApplicationExitInfo exit:manager.getHistoricalProcessExitReasons(c.getPackageName(),0,8)){
                long time=exit.getTimestamp();if(time<=after)continue;newest=Math.max(newest,time);
                if(pending.length()>=16)continue;
                int reason=exit.getReason();
                if(reason!=ApplicationExitInfo.REASON_ANR&&reason!=ApplicationExitInfo.REASON_CRASH_NATIVE&&reason!=ApplicationExitInfo.REASON_LOW_MEMORY)continue;
                String name=reason==ApplicationExitInfo.REASON_ANR?"ANR":reason==ApplicationExitInfo.REASON_CRASH_NATIVE?"native crash":"low memory";
                // Historical exits are separate sessions; they must not mark today's session as crashed.
                pending.put(event(reason==ApplicationExitInfo.REASON_ANR?"anr":"error","Previous app process: "+name,"reason="+reason+"; status="+exit.getStatus()+"; PSS KiB="+exit.getPss()+"; RSS KiB="+exit.getRss(),time,"exit_"+exit.getPid()+"_"+time));
            }
            write(c,account,pending);prefs(c).edit().putLong("exit_info_after_"+account,newest).apply();
        }
        }
        // Never hold the queue lock during a network request. Telemetry cannot delay policy events.
        for(int index=0;index<Math.min(4,pending.length())&&enabled(c,account);index++){
            JSONObject next=pending.getJSONObject(index);
            SimpleDateFormat date=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);date.setTimeZone(TimeZone.getTimeZone("UTC"));
            if(System.currentTimeMillis()-date.parse(next.getString("occurred_at")).getTime()<2592000000L)sender.send(next);
            synchronized(AxiomDeviceDiagnostics.class){
                if(!enabled(c,account)){clear(c,account);return;}
                JSONArray current=read(c,account),remaining=new JSONArray();
                for(int i=0;i<current.length();i++)if(!current.getJSONObject(i).optString("event_id").equals(next.getString("event_id")))remaining.put(current.get(i));
                write(c,account,remaining);
            }
        }
    }

    static synchronized void clear(Context c,String a){try{queue(c,a).delete();}catch(Exception ignored){}}
}
