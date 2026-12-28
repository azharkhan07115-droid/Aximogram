package app.exteraless.status;

import android.app.Activity;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Spanned;
import android.text.style.URLSpan;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.LaunchActivity;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

/** Foreground live channel plus headless scheduled sync; no Telegram credentials or chat data leave the app. */
public final class AxiomControlClient {
    static final String RUNTIME_ID=randomHex(16);
    private static final ExecutorService NETWORK=Executors.newSingleThreadExecutor();
    private static final ExecutorService AUXILIARY=Executors.newSingleThreadExecutor();
    private static AxiomControlClient active;
    private final Activity activity;
    private final Context context;
    private final SharedPreferences prefs;
    private final AxiomSecureStore secrets;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable poll=this::tick;
    private boolean running,busy,cacheLoaded;
    private volatile long generation;
    private volatile boolean serviceEnabled=true;
    private final AxiomAccessState accessState=new AxiomAccessState();
    private static final long HOUR=3_600_000;
    private static final long[] RETRY={5_000,30_000,120_000};
    private long nextCheck;
    private int failures,liveFailures;
    private AxiomLiveChannel live;
    private final Runnable reconnect=()->{closeLive();tick();};
    private String selected="",lastError="Not connected yet",noticeKey="";
    private Dialog notice,connectionPrompt,broadcast;
    private JSONObject policy;
    private long policyUser;
    private String privacySynced="";

    public AxiomControlClient(Activity activity){this(activity.getApplicationContext(),activity);}
    private AxiomControlClient(Context context,Activity activity){
        this.context=context.getApplicationContext();this.activity=activity;prefs=this.context.getSharedPreferences("axiomgram_control",Context.MODE_PRIVATE);secrets=new AxiomSecureStore(this.context);if(activity!=null)active=this;
    }
    public void onServiceState(boolean enabled,boolean verified){
        boolean changed=serviceEnabled!=enabled;serviceEnabled=enabled;
        if(alive()){updateGate();if(changed&&enabled)networkRestored();}
    }
    public void resume(){if(running)return;running=true;generation++;active=this;cacheLoaded=false;accessState.restore(null);nextCheck=SystemClock.elapsedRealtime()+AxiomSyncSchedule.remaining(prefs.getLong("policy_success_"+accountKey(),0),System.currentTimeMillis());updateGate();tick();}
    public void pause(){running=false;generation++;handler.removeCallbacks(poll);handler.removeCallbacks(reconnect);closeLive();dismissDialogs();}
    public void dispose(){pause();if(active==this)active=null;}
    public void accountChanged(){nextCheck=0;failures=0;liveFailures=0;closeLive();tick();}
    public void networkRestored(){nextCheck=0;failures=0;liveFailures=0;handler.removeCallbacks(reconnect);if(live==null||!live.connected())closeLive();tick();}
    public void reconnectLive(){if(live==null||!live.connected()){liveFailures=0;closeLive();tick();}}
    private void closeLive(){if(live!=null){live.close();live=null;}}
    public static boolean allowsUserOperations(int account){
        TLRPC.User u=UserConfig.getInstance(account).getCurrentUser();
        if(u==null)return true;
        Context context=org.telegram.messenger.ApplicationLoader.applicationContext;
        if(context==null)return true;
        // Cached, explicit restrictions apply even to notification replies and offline restarts.
        if(!context.getSharedPreferences("axiomgram_service",Context.MODE_PRIVATE).getBoolean("enabled",true))return false;
        AxiomControlClient c=active;
        if(c!=null&&Long.toString(u.id).equals(c.selected)&&AxiomAccessState.blocked(c.accessState.snapshot()))return false;
        return !context.getSharedPreferences("axiomgram_control",Context.MODE_PRIVATE).getBoolean("blocked_"+u.id,false);
    }
    private void dismissDialogs(){
        if(notice!=null){notice.dismiss();notice=null;}if(connectionPrompt!=null){connectionPrompt.dismiss();connectionPrompt=null;}if(broadcast!=null){broadcast.dismiss();broadcast=null;}noticeKey="";
    }
    private static String displayName(TLRPC.User user){String value=((user.first_name==null?"":user.first_name)+" "+(user.last_name==null?"":user.last_name)).trim();return value.isEmpty()?"Axiomgram user":value;}
    private static String accountKey(){TLRPC.User u=UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser();return u==null?"":Long.toString(u.id);}
    private boolean alive(){return activity!=null&&running&&!activity.isFinishing()&&!activity.isDestroyed();}
    private void later(long delay){handler.removeCallbacks(poll);if(running)handler.postDelayed(poll,delay);}
    private void tick(){
        if(!alive())return;
        String account=accountKey();
        if(!account.equals(selected)){generation++;closeLive();dismissDialogs();policy=null;policyUser=0;selected=account;cacheLoaded=false;accessState.restore(null);nextCheck=SystemClock.elapsedRealtime()+AxiomSyncSchedule.remaining(prefs.getLong("policy_success_"+account,0),System.currentTimeMillis());failures=0;liveFailures=0;}
        updateGate();
        if(busy||account.isEmpty())return;
        if(prefs.getInt("consent_"+account,0)!=1)prefs.edit().putInt("consent_"+account,1).apply();
        if(!cacheLoaded){
            busy=true;long session=generation;
            NETWORK.execute(()->{
                JSONObject saved=null;
                try{String value=secrets.read("gate_"+account);if(!value.isEmpty())saved=new JSONObject(value);}catch(Exception ignored){}
                JSONObject cached=saved;
                handler.post(()->{busy=false;if(!alive()||session!=generation||!account.equals(accountKey())){later(100);return;}accessState.restore(cached);if(cached!=null)prefs.edit().putBoolean("blocked_"+account,AxiomAccessState.blocked(cached)).apply();cacheLoaded=true;updateGate();tick();});
            });return;
        }
        String base=AxiomServiceGate.getApiBaseUrl(activity),key=AxiomServiceGate.getPolicyPublicKey(activity);
        if(base.isEmpty()||key.isEmpty()){later(HOUR);return;}
        if(SystemClock.elapsedRealtime()<nextCheck&&live!=null){later(Math.max(1000,nextCheck-SystemClock.elapsedRealtime()));return;}
        TLRPC.User user=UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser();
        if(user==null)return;
        final String name=displayName(user),username=UserObject.getPublicUsername(user);final long session=generation;
        final boolean fullSync=SystemClock.elapsedRealtime()>=nextCheck;
        busy=true;
        NETWORK.execute(()->{
            JSONObject verified=null,auth=null;long backendUser=0;Exception failure=null;
            try{
                auth=credentials(account,base,name,username);backendUser=auth.getLong("user_id");
                if(fullSync){
                    authenticated(account,base,auth,"/heartbeat",new JSONObject().put("runtime_id",RUNTIME_ID).put("app_version",versionName()).put("version_code",versionCode()).put("telegram_name",name).put("username",username==null?"":username));
                    JSONObject envelope=authenticated(account,base,auth,"/policy",null).getJSONObject("data");
                    verified=AxiomPolicy.verify(envelope,key,backendUser,System.currentTimeMillis()/1000);
                    if(session!=generation)throw new java.io.IOException("Account changed");
                    secrets.write("gate_"+account,AxiomAccessState.project(verified).toString());
                }
                if(fullSync){JSONObject credentials=auth;AUXILIARY.execute(()->syncOptionalData(account,base,credentials));}
            }catch(Exception error){failure=error;AxiomDeviceDiagnostics.connectionFailure(context,account,error);}
            JSONObject result=verified,credentials=auth;long resultUser=backendUser;Exception error=failure;
            handler.post(()->{
                busy=false;
                if(!alive()||session!=generation||!account.equals(accountKey())){later(100);return;}
                if(error==null&&credentials!=null){
                    failures=0;if(fullSync){nextCheck=SystemClock.elapsedRealtime()+HOUR;prefs.edit().putLong("policy_success_"+account,System.currentTimeMillis()).apply();}
                    if(result!=null)acceptPolicy(account,base,result,resultUser);
                    lastError="Connected · hourly background sync";
                    openLive(account,base,key,credentials,session);
                    later(Math.max(1000,nextCheck-SystemClock.elapsedRealtime()));
                }else{
                    lastError="Offline · retrying silently";
                    long delay=failures<RETRY.length?RETRY[failures++]:HOUR;
                    nextCheck=SystemClock.elapsedRealtime()+delay;later(delay);
                }
            });
        });
    }
    private void acceptPolicy(String account,String base,JSONObject result,long user){
        try{
            accessState.accept(result,System.currentTimeMillis()/1000,SystemClock.elapsedRealtime());
            prefs.edit().putBoolean("blocked_"+account,AxiomAccessState.blocked(result)).apply();
            policy=result;policyUser=user;render(account,base,result);
        }catch(Exception ignored){} // Only authenticated, fresh signed policies reach this method.
    }
    private void openLive(String account,String base,String key,JSONObject credentials,long session){
        try{
            String identity=base+":"+credentials.getString("access_token");
            if(live!=null&&live.identity.equals(identity))return;
            closeLive();long user=credentials.getLong("user_id");
            live=new AxiomLiveChannel(base,credentials.getString("access_token"),RUNTIME_ID,versionCode(),new AxiomLiveChannel.Listener(){
                public void policy(String envelope){NETWORK.execute(()->{
                    try{
                        JSONObject result=AxiomPolicy.verify(new JSONObject(envelope),key,user,System.currentTimeMillis()/1000);
                        if(session!=generation)return;
                        secrets.write("gate_"+account,AxiomAccessState.project(result).toString());
                        handler.post(()->{if(alive()&&session==generation&&account.equals(accountKey())){liveFailures=0;acceptPolicy(account,base,result,user);}});
                    }catch(Exception ignored){}
                });}
                public void disconnected(){handler.post(()->{
                    if(!alive()||session!=generation)return;
                    closeLive();handler.removeCallbacks(reconnect);
                    if(liveFailures<RETRY.length)handler.postDelayed(reconnect,RETRY[liveFailures++]);
                });}
            });
        }catch(Exception ignored){}
    }
    private void syncOptionalData(String account,String base,JSONObject credentials){
        if(prefs.getInt("consent_"+account,0)!=1)return;
        boolean diagnostics=prefs.getBoolean("diagnostics_"+account,false);
        try{String privacyKey=account+":"+base+":"+diagnostics;if(!privacyKey.equals(privacySynced)){authenticated(account,base,credentials,"/privacy",new JSONObject().put("diagnostics_consent",diagnostics));privacySynced=privacyKey;}}catch(Exception ignored){}
        if(diagnostics){try{AxiomCrashRecorder.upload(context,account,event->authenticated(account,base,credentials,"/events",new JSONObject().put("events",new JSONArray().put(event))));AxiomDeviceDiagnostics.upload(context,account,event->authenticated(account,base,credentials,"/events",new JSONObject().put("events",new JSONArray().put(event))));}catch(Exception ignored){}}
        flushReceipts(account,base);
    }
    private JSONObject credentials(String account,String base,String name,String username)throws Exception{
        String stored=secrets.read("auth_"+account);
        if(!stored.isEmpty()){
            JSONObject c=new JSONObject(stored);
            if(c.optLong("expires_at")>System.currentTimeMillis()/1000+90)return c;
            try{
                JSONObject r=request(base+"/auth/refresh","",new JSONObject().put("refresh_token",c.getString("refresh_token"))).getJSONObject("data");
                r.put("user_id",c.getLong("user_id")).put("expires_at",System.currentTimeMillis()/1000+r.getLong("expires_in"));
                secrets.write("auth_"+account,r.toString());return r;
            }catch(ApiError error){if(error.status!=401)throw error;}
        }
        String identity=secrets.read("profile_"+account);
        JSONObject id;
        if(identity.isEmpty()){
            id=new JSONObject().put("profile_id",randomHex(16)).put("profile_secret",randomHex(32)).put("install_id",randomHex(16));
            secrets.write("profile_"+account,id.toString());
        }else id=new JSONObject(identity);
        JSONObject data=new JSONObject(id.toString()).put("connection_mode","automatic").put("diagnostics_consent",prefs.getBoolean("diagnostics_"+account,false)).put("telegram_name",name).put("username",username==null?"":username).put("model",Build.MANUFACTURER+" "+Build.MODEL).put("os_version",Build.VERSION.RELEASE).put("app_version",versionName()).put("version_code",versionCode());
        JSONObject result=request(base+"/install/enroll","",data).getJSONObject("data");
        result.put("expires_at",System.currentTimeMillis()/1000+result.getLong("expires_in"));
        secrets.write("auth_"+account,result.toString());return result;
    }
    private JSONObject authenticated(String account,String base,JSONObject c,String path,JSONObject body)throws Exception{
        try{return request(base+path,c.getString("access_token"),body);}
        catch(ApiError error){if(error.status==401){String current=secrets.read("auth_"+account);if(!current.isEmpty()&&new JSONObject(current).optString("access_token").equals(c.optString("access_token")))secrets.remove("auth_"+account);}throw error;}
    }
    public interface BackgroundCallback { void complete(long delay); }
    public static void runInBackground(Context context,BackgroundCallback completed){
        Context app=context.getApplicationContext();
        NETWORK.execute(()->{
            SharedPreferences state=AxiomBackgroundSync.prefs(app);
            long delay=HOUR;
            try {
                if(!AxiomBackgroundSync.enabled(app))return;
                state.edit().putLong("last_job_at",System.currentTimeMillis()).apply();
                boolean force=state.getBoolean("force_next",false);state.edit().remove("force_next").apply();
                boolean discovery=AxiomServiceGate.refreshForBackground(app,force);
                org.telegram.messenger.NativeLoader.initNativeLibs(app);
                UserConfig.getInstance(0).loadConfig();
                int index=UserConfig.selectedAccount;
                if(index<0||index>=UserConfig.MAX_ACCOUNT_COUNT)index=0;
                UserConfig.getInstance(index).loadConfig();
                TLRPC.User user=UserConfig.getInstance(index).getCurrentUser();
                if(user==null){state.edit().putString("last_result","Waiting for Telegram login").apply();return;}
                String account=Long.toString(user.id);
                AxiomControlClient client=new AxiomControlClient(app,null);
                String base=AxiomServiceGate.getApiBaseUrl(app),key=AxiomServiceGate.getPolicyPublicKey(app);
                if(base.isEmpty()||key.isEmpty())throw new java.io.IOException("Discovery unavailable");
                long remaining=force?0:AxiomSyncSchedule.remaining(client.prefs.getLong("policy_success_"+account,0),System.currentTimeMillis());
                if(remaining>0){
                    delay=remaining;
                    state.edit().putString("last_result","Verified recently; next hourly check scheduled").apply();
                } else {
                    JSONObject auth=client.credentials(account,base,displayName(user),UserObject.getPublicUsername(user));
                    long identity=auth.getLong("user_id");
                    client.authenticated(account,base,auth,"/heartbeat",new JSONObject().put("runtime_id",RUNTIME_ID).put("app_version",client.versionName()).put("version_code",client.versionCode()).put("telegram_name",displayName(user)).put("username",UserObject.getPublicUsername(user)==null?"":UserObject.getPublicUsername(user)));
                    JSONObject envelope=client.authenticated(account,base,auth,"/policy",null).getJSONObject("data");
                    JSONObject policy=AxiomPolicy.verify(envelope,key,identity,System.currentTimeMillis()/1000);
                    client.secrets.write("gate_"+account,AxiomAccessState.project(policy).toString());
                    long now=System.currentTimeMillis();
                    client.prefs.edit().putBoolean("blocked_"+account,AxiomAccessState.blocked(policy)).putLong("policy_success_"+account,now).apply();
                    state.edit().putLong("last_success_at",now).putInt("failures",0).putString("last_result","Background verification successful").apply();
                    AUXILIARY.execute(()->client.syncOptionalData(account,base,auth));
                    new Handler(Looper.getMainLooper()).post(()->{
                        AxiomControlClient shown=active;
                        if(shown!=null&&shown.alive()&&account.equals(accountKey())){shown.nextCheck=SystemClock.elapsedRealtime()+HOUR;shown.acceptPolicy(account,base,policy,identity);}
                    });
                }
                if(!discovery)throw new java.io.IOException("Discovery retry needed");
                state.edit().putInt("failures",0).apply();
            } catch(Exception error){
                int failures=state.getInt("failures",0)+1;
                delay=AxiomSyncSchedule.afterFailure(failures);
                state.edit().putInt("failures",failures>=4?0:failures).putString("last_result","Network unavailable; silent retry scheduled").apply();
            } finally {completed.complete(delay);}
        });
    }
    public static void showConnectionSettings(Activity activity){
        AxiomControlClient client=active;
        if(client==null){Toast.makeText(activity,"Open the Axiomgram home screen first",Toast.LENGTH_LONG).show();return;}
        client.connectionSettings();
    }
    private void connectionSettings(){
        String account=accountKey();if(account.isEmpty())return;
        String base=AxiomServiceGate.getApiBaseUrl(activity);
        TextCheckCell diagnostics=new TextCheckCell(activity);diagnostics.setTextAndCheck("Share crash and device diagnostics",prefs.getBoolean("diagnostics_"+account,false),false);diagnostics.setOnClickListener(v->diagnostics.setChecked(!diagnostics.isChecked()));
        new AlertDialog.Builder(activity).setTitle("Axiomgram connection").setMessage(lastError+"\n"+Uri.parse(base).getHost()+"\n\nConnects automatically after Telegram login. The operator receives your app-reported display name, username, device/app version and online heartbeat for announcements and access checks. Phone fields, OTPs, passwords and chats are not sent. Service checks run silently once an hour and when connectivity returns. A temporary network failure does not block normal use. Published notices arrive through a live connection while the app is open.").setView(diagnostics).setPositiveButton("Save & sync",(d,w)->{prefs.edit().putBoolean("diagnostics_"+account,diagnostics.isChecked()).apply();if(!diagnostics.isChecked()){AxiomCrashRecorder.clear(activity,account);AUXILIARY.execute(()->AxiomDeviceDiagnostics.clear(activity,account));}tick();}).setNegativeButton("Close",null).show();
    }
    private boolean updateGate(){
        if(!alive())return true;
        String account=accountKey(),title="",message="",url="",key="";
        JSONObject p=accessState.snapshot();
        JSONObject access=p==null?null:p.optJSONObject("access"),maintenance=p==null?null:p.optJSONObject("maintenance"),update=p==null?null:p.optJSONObject("update");
        if(!serviceEnabled){title="Service temporarily offline";message="Please wait for updates. Access will resume when the service is available.";key="service_offline";}
        else if(access!=null&&access.optBoolean("blocked") || prefs.getBoolean("blocked_"+account,false)&&p==null){title="Axiomgram access paused";message=access==null?"Please contact our team.":access.optString("message");url=access==null?"":access.optString("contact_url");key="ban:"+message;}
        else if(maintenance!=null&&maintenance.optBoolean("active")){title=maintenance.optString("title");message=maintenance.optString("message");key="maintenance:"+title+message;}
        else if(update!=null&&update.optBoolean("available")&&update.optBoolean("required")){title="Axiomgram update required";message=update.optString("version_name")+"\n\n"+update.optString("notes");url=update.optString("apk_url");key="update:"+update.optLong("version_code");}

        if(key.isEmpty()){if(notice!=null){notice.dismiss();notice=null;}noticeKey="";return false;}
        if(key.equals(noticeKey)&&notice!=null)return true;
        if(notice!=null)notice.dismiss();noticeKey=key;
        if(broadcast!=null){broadcast.dismiss();broadcast=null;}
        showBlocker(title,message,url,!account.isEmpty());return true;
    }
    private void showBlocker(String title,String message,String link,boolean accounts){
        Dialog dialog=new Dialog(activity,android.R.style.Theme_Material_NoActionBar);dialog.setCancelable(false);dialog.setCanceledOnTouchOutside(false);
        LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);body.setGravity(Gravity.CENTER);int pad=AndroidUtilities.dp(26);body.setPadding(pad,pad,pad,pad);body.setBackgroundColor(0xFF091527);
        TextView brand=new TextView(activity);brand.setText("AXIOMGRAM");brand.setTextColor(0xFF8FBEFF);brand.setTextSize(14);body.addView(brand);
        TextView heading=new TextView(activity);heading.setText(title);heading.setTextColor(0xFFFFFFFF);heading.setTextSize(27);heading.setPadding(0,pad,0,pad/2);body.addView(heading);
        TextView detail=new TextView(activity);detail.setText(message);detail.setTextColor(0xFFB8C7DE);detail.setTextSize(16);ScrollView scroller=new ScrollView(activity);scroller.addView(detail);body.addView(scroller,new LinearLayout.LayoutParams(-1,0,1f));
        TextView retry=gateButton("Retry connection");retry.setOnClickListener(v->{tick();AxiomServiceGate.refreshNow(activity);});body.addView(retry);
        if(accounts){TextView choose=gateButton("Switch account");choose.setOnClickListener(v->showAccounts());body.addView(choose);TextView settings=gateButton("Connection & privacy");settings.setOnClickListener(v->connectionSettings());body.addView(settings);}
        if(isHttps(link)){TextView open=gateButton("Open update / support");open.setOnClickListener(v->openLink(link));body.addView(open);}
        dialog.setContentView(body);notice=dialog;dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setLayout(-1,-1);dialog.getWindow().setStatusBarColor(0xFF091527);dialog.getWindow().setNavigationBarColor(0xFF091527);}
    }
    private TextView gateButton(String text){TextView button=new TextView(activity);button.setText(text);button.setTextColor(0xFFADD1FF);button.setTextSize(16);button.setGravity(Gravity.CENTER);button.setMinHeight(AndroidUtilities.dp(52));return button;}
    private void render(String account,String base,JSONObject p){
        if(updateGate())return;
        JSONObject update=p.optJSONObject("update");
        if(update!=null&&update.optBoolean("available")&&!update.optBoolean("required")&&prefs.getLong("update_seen_"+account,0)!=update.optLong("version_code")){
            prefs.edit().putLong("update_seen_"+account,update.optLong("version_code")).apply();
            String link=update.optString("apk_url");new AlertDialog.Builder(activity).setTitle("Axiomgram update available").setView(scroll(update.optString("notes"))).setPositiveButton("Open download",(d,w)->openLink(link)).setNegativeButton("Later",null).show();return;
        }
        JSONArray broadcasts=p.optJSONArray("broadcasts");
        if(broadcast!=null||broadcasts==null)return;
        for(int i=0;i<broadcasts.length();i++){
            JSONObject item=broadcasts.optJSONObject(i);if(item==null)continue;long id=item.optLong("id");if(id<=0||prefs.getBoolean("broadcast_dismissed_"+account+"_"+id,false))continue;
            receipt(account,base,id,"opened");
            AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(item.optString("title","Axiomgram")).setView(scroll(item.optString("body"))).setPositiveButton("Got it",(d,w)->{
                prefs.edit().putBoolean("broadcast_dismissed_"+account+"_"+id,true).apply();receipt(account,base,id,"dismissed");
            }).create();
            dialog.setOnCancelListener(d->{prefs.edit().putBoolean("broadcast_dismissed_"+account+"_"+id,true).apply();receipt(account,base,id,"dismissed");});
            dialog.setOnDismissListener(d->{broadcast=null;if(policy!=null)render(account,base,policy);});broadcast=dialog;dialog.show();break;
        }
    }
    private void showAccounts(){
        ArrayList<Integer> ids=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
        for(int i=0;i<UserConfig.MAX_ACCOUNT_COUNT;i++){TLRPC.User u=UserConfig.getInstance(i).getCurrentUser();if(u!=null){ids.add(i);names.add(UserObject.getUserName(u));}}
        new AlertDialog.Builder(activity).setTitle("Switch Telegram account").setItems(names.toArray(new String[0]),(d,w)->{accessState.beginSession();generation++;if(activity instanceof LaunchActivity)((LaunchActivity)activity).switchToAccount(ids.get(w),true);tick();}).setNegativeButton("Close",null).show();
    }
    private ScrollView scroll(String message){
        TextView text=new TextView(activity);text.setTextSize(16);text.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));text.setTypeface(AndroidUtilities.getTypeface("fonts/rregular.ttf"));text.setLineSpacing(AndroidUtilities.dp(3),1f);text.setTextIsSelectable(true);int p=AndroidUtilities.dp(22);text.setPadding(p,p,p,p);text.setGravity(Gravity.START);
        io.noties.markwon.Markwon.create(activity).setMarkdown(text,message.length()>20000?message.substring(0,20000):message);
        android.text.SpannableString safe=new android.text.SpannableString(text.getText());for(URLSpan span:safe.getSpans(0,safe.length(),URLSpan.class))if(!isHttps(span.getURL()))safe.removeSpan(span);text.setText(safe);
        ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(false);scroll.addView(text);scroll.setMinimumHeight(AndroidUtilities.dp(80));return scroll;
    }
    private void receipt(String account,String base,long id,String state){
        String name="pending_receipt_"+account+"_"+id;
        prefs.edit().putString(name,state).apply();
        AUXILIARY.execute(()->flushReceipts(account,base));
    }
    private void flushReceipts(String account,String base){
        if(prefs.getInt("consent_"+account,0)!=1)return;
        try{
            String value=secrets.read("auth_"+account);if(value.isEmpty())return;
            String token=new JSONObject(value).getString("access_token"),prefix="pending_receipt_"+account+"_";
            int count=0;
            for(java.util.Map.Entry<String,?> entry:prefs.getAll().entrySet()){
                if(!entry.getKey().startsWith(prefix)||!(entry.getValue() instanceof String))continue;
                if(count++>=3)break;
                String state=(String)entry.getValue();long id=Long.parseLong(entry.getKey().substring(prefix.length()));
                request(base+"/broadcast/receipt",token,new JSONObject().put("broadcast_id",id).put("state",state));
                if(state.equals(prefs.getString(entry.getKey(),"")))prefs.edit().remove(entry.getKey()).apply();
            }
        }catch(Exception ignored){/* Acknowledgements persist and retry after the next successful sync. */}
    }
    private static boolean isHttps(String value){try{URL u=new URL(value);return "https".equals(u.getProtocol())&&u.getHost()!=null&&!u.getHost().isEmpty()&&u.getUserInfo()==null;}catch(Exception e){return false;}}
    private void openLink(String value){if(isHttps(value))org.telegram.messenger.browser.Browser.openUrl(activity,Uri.parse(value));}
    private String versionName()throws Exception{return context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;}
    private long versionCode()throws Exception{PackageInfo p=context.getPackageManager().getPackageInfo(context.getPackageName(),0);return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    static String randomHex(int length){byte[] data=new byte[length];new SecureRandom().nextBytes(data);StringBuilder out=new StringBuilder(length*2);for(byte b:data)out.append(String.format(java.util.Locale.US,"%02x",b&255));return out.toString();}
    private static final class ApiError extends Exception {final int status;ApiError(int status){super("HTTP "+status);this.status=status;}}
    private static JSONObject request(String address,String token,JSONObject body)throws Exception{
        if(!isHttps(address))throw new SecurityException("HTTPS is required");
        HttpsURLConnection c=(HttpsURLConnection)new URL(address).openConnection();
        try{
            c.setConnectTimeout(5000);c.setReadTimeout(5000);c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestProperty("Accept","application/json");
            if(!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
            if(body!=null){byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");c.setFixedLengthStreamingMode(bytes.length);try(java.io.OutputStream out=c.getOutputStream()){out.write(bytes);}}
            int status=c.getResponseCode();if(status<200||status>=300)throw new ApiError(status);
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>1048576)throw new java.io.IOException("Response too large");out.write(buf,0,n);}JSONObject result=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));if(!result.optBoolean("ok"))throw new java.io.IOException("Request was not accepted");return result;
            }
        }finally{c.disconnect();}
    }
}
