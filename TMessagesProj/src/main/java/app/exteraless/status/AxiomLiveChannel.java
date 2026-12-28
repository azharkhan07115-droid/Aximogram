package app.exteraless.status;

import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import org.json.JSONObject;

/** One TLS channel for signed policy events, independent of hourly discovery. */
final class AxiomLiveChannel {
    interface Listener { void policy(String envelope); void disconnected(); }
    private static final OkHttpClient HTTP=new OkHttpClient.Builder().connectTimeout(6,TimeUnit.SECONDS).readTimeout(0,TimeUnit.MILLISECONDS).pingInterval(30,TimeUnit.SECONDS).retryOnConnectionFailure(false).build();
    private volatile boolean closed,connected;
    private WebSocket socket;
    final String identity;
    AxiomLiveChannel(String base,String token,String runtime,long version,Listener listener){
        identity=base+":"+token;
        String address=base.replaceFirst("^https:","wss:")+"/live";
        socket=HTTP.newWebSocket(new Request.Builder().url(address).build(),new WebSocketListener(){
            @Override public void onOpen(WebSocket ws,Response response){
                if(closed){ws.cancel();return;}
                try{ws.send(new JSONObject().put("token",token).put("runtime_id",runtime).put("version_code",version).toString());}catch(Exception e){ws.cancel();}
            }
            @Override public void onMessage(WebSocket ws,String value){if(!closed&&value.length()<=1048576){connected=true;listener.policy(value);}}
            @Override public void onFailure(WebSocket ws,Throwable error,Response response){connected=false;if(!closed)listener.disconnected();}
            @Override public void onClosed(WebSocket ws,int code,String reason){connected=false;if(!closed)listener.disconnected();}
        });
    }
    boolean connected(){return connected&&!closed;}
    void close(){closed=true;connected=false;if(socket!=null){socket.cancel();socket=null;}}
}
