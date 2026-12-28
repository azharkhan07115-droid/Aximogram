package app.exteraless.status;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

/** Background discovery; a transport failure never changes a known service decision. */
public final class AxiomServiceGate {
    private static final String STATUS_URL="https://raw.githubusercontent.com/SAADKHAN123B/axiomgram-status/main/status.txt";
    private static final String CONFIG_KEY="last_verified_endpoint_v1";
    private static final long POLL_MILLIS=3_600_000;
    private static final long[] RETRY_MILLIS={5_000,30_000,120_000};
    private static AxiomServiceGate active;
    private static final ExecutorService NETWORK=Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final AxiomControlClient controlClient;
    private final SharedPreferences preferences;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable poll=this::refresh;
    private final ConnectivityManager connectivity;
    private final ConnectivityManager.NetworkCallback networkCallback=new ConnectivityManager.NetworkCallback(){
        @Override public void onAvailable(Network network){handler.post(()->{if(running){controlClient.reconnectLive();refresh();}});}
    };
    private boolean running,checking,enabled,registered;
    private int failures;
    private long nextCheck;
    private AxiomEndpointConfig endpoint;
    public AxiomServiceGate(Activity activity){
        this.activity=activity;active=this;controlClient=new AxiomControlClient(activity);
        preferences=activity.getSharedPreferences("axiomgram_service",Context.MODE_PRIVATE);
        enabled=preferences.getBoolean("enabled",true);
        endpoint=AxiomEndpointConfig.parse(preferences.getString(CONFIG_KEY,""),null);
        if(endpoint==null)endpoint=new AxiomEndpointConfig(enabled,"","");
        endpoint=endpoint.withEnabled(enabled);
        connectivity=(ConnectivityManager)activity.getSystemService(Context.CONNECTIVITY_SERVICE);
    }
    public void resume(){
        if(running)return;
        running=true;endpoint=cached(activity);enabled=preferences.getBoolean("enabled",true);nextCheck=SystemClock.elapsedRealtime()+AxiomSyncSchedule.remaining(preferences.getLong("discovery_success_at",0),System.currentTimeMillis());AxiomBackgroundSync.ensureScheduled(activity);controlClient.onServiceState(enabled,true);controlClient.resume();
        try{if(!registered&&connectivity!=null){if(Build.VERSION.SDK_INT>=24)connectivity.registerDefaultNetworkCallback(networkCallback);else connectivity.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),networkCallback);registered=true;}}catch(RuntimeException ignored){}
        refresh();
    }
    public void pause(){running=false;handler.removeCallbacks(poll);controlClient.pause();}
    public void dispose(){pause();if(registered)try{connectivity.unregisterNetworkCallback(networkCallback);}catch(RuntimeException ignored){}registered=false;controlClient.dispose();if(active==this)active=null;}
    public static void refreshNow(Context context){AxiomServiceGate gate=active;if(gate!=null){gate.failures=0;gate.nextCheck=0;gate.controlClient.networkRestored();gate.refresh();}}
    public static void accountChanged(){Context c=org.telegram.messenger.ApplicationLoader.applicationContext;if(c!=null)AxiomBackgroundSync.ensureScheduled(c);AxiomServiceGate gate=active;if(gate!=null)gate.handler.post(gate.controlClient::accountChanged);}
    private void refresh(){
        if(!running||checking)return;
        handler.removeCallbacks(poll);
        long remaining=nextCheck-SystemClock.elapsedRealtime();
        if(remaining>0){handler.postDelayed(poll,remaining);return;}
        checking=true;AxiomEndpointConfig previous=endpoint;
        NETWORK.execute(()->{
            AxiomEndpointConfig result=null;
            try{
                AxiomEndpointConfig offered=AxiomEndpointConfig.parse(readHttps(STATUS_URL+"?v="+(System.currentTimeMillis()/POLL_MILLIS)),previous);
                if(offered!=null){
                    if(!offered.enabled)result=previous.withEnabled(false);
                    else if(offered.sameEndpoint(previous)||!offered.apiBaseUrl.isEmpty()&&offered.matchesHealth(readHttps(offered.apiBaseUrl+"/health")))result=offered;
                }
            }catch(Exception ignored){}
            AxiomEndpointConfig latest=result;
            handler.post(()->{
                checking=false;
                if(activity.isFinishing()||activity.isDestroyed())return;
                boolean changed=latest!=null&&!latest.sameEndpoint(endpoint);
                if(latest!=null){endpoint=latest;enabled=latest.enabled;preferences.edit().putBoolean("enabled",enabled).putString(CONFIG_KEY,latest.toJson()).putLong("discovery_success_at",System.currentTimeMillis()).apply();failures=0;}
                long delay=latest==null&&failures<RETRY_MILLIS.length?RETRY_MILLIS[failures++]:POLL_MILLIS;
                nextCheck=SystemClock.elapsedRealtime()+delay;
                controlClient.onServiceState(enabled,latest!=null);
                if(changed)controlClient.networkRestored();
                if(running)handler.postDelayed(poll,delay);
            });
        });
    }
    static boolean refreshForBackground(Context context,boolean force) {
        SharedPreferences p=context.getSharedPreferences("axiomgram_service",Context.MODE_PRIVATE);
        if(!force&&AxiomSyncSchedule.remaining(p.getLong("discovery_success_at",0),System.currentTimeMillis())>0)return true;
        try {
            AxiomEndpointConfig previous=cached(context);
            AxiomEndpointConfig offered=AxiomEndpointConfig.parse(readHttps(STATUS_URL+"?v="+(System.currentTimeMillis()/POLL_MILLIS)),previous);
            if(offered==null)return false;
            AxiomEndpointConfig result=!offered.enabled?previous.withEnabled(false):offered;
            if(offered.enabled&&!offered.sameEndpoint(previous)&&!offered.matchesHealth(readHttps(offered.apiBaseUrl+"/health")))return false;
            p.edit().putBoolean("enabled",result.enabled).putString(CONFIG_KEY,result.toJson()).putLong("discovery_success_at",System.currentTimeMillis()).apply();
            return true;
        } catch(Exception ignored) { return false; }
    }
    public static String getApiBaseUrl(Context context){return cached(context).apiBaseUrl;}
    public static String getPolicyPublicKey(Context context){return cached(context).policyPublicKey;}
    private static AxiomEndpointConfig cached(Context context){AxiomEndpointConfig c=AxiomEndpointConfig.parse(context.getSharedPreferences("axiomgram_service",Context.MODE_PRIVATE).getString(CONFIG_KEY,""),null);return c!=null?c:new AxiomEndpointConfig(true,"","");}
    private static String readHttps(String address)throws IOException{
        HttpsURLConnection c=(HttpsURLConnection)new URL(address).openConnection();
        try{
            c.setConnectTimeout(4000);c.setReadTimeout(4000);c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestProperty("Accept","application/json, text/plain");
            if(c.getResponseCode()!=200)throw new IOException("Discovery unavailable");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[2048];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>16384)throw new IOException("Discovery too large");out.write(buffer,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{c.disconnect();}
    }
    static Boolean parseStatus(String value){return "true".equals(value.trim())?Boolean.TRUE:"false".equals(value.trim())?Boolean.FALSE:null;}
}
