package app.exteraless.status;

import android.graphics.*;
import android.graphics.drawable.*;
import android.text.InputType;
import android.widget.*;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class AxiomBadges {
    public static final long OWNER = 7861390927L;
    public static final String[] LABEL = {"Remove badge","OG Owner","Dev Friend","Support","Helper"};
    private static final String ROOT = "https://omxueqszjezeoigzfotc.supabase.co";
    private static final String KEY = "sb_publishable_t_suu8OoDQC4zgkKYt2qXA_rN17SuQK";
    private static final ExecutorService IO = Executors.newFixedThreadPool(2);
    private static Bitmap sheet;
    public interface Callback { void done(int value); }

    public static final class Pin extends BitmapDrawable {
        final int size,role; int width; String titles;
        Pin(android.content.res.Resources res,Bitmap b,int px,int id){super(res,b);size=width=px;role=id;titles=LABEL[id];}
        @Override public int getIntrinsicWidth(){return width;}
        @Override public int getIntrinsicHeight(){return size;}
        public void explain(android.view.View anchor){
            if(!anchor.isAttachedToWindow())return;
            String info=role==1?"This is the Axiomgram owner. This badge is reserved for the app owner.":"This community role was assigned by the Axiomgram owner.";
            android.widget.Toast.makeText(anchor.getContext(),"Axiomgram · "+titles+"\n"+info+" This badge does not verify Telegram or third-party support.",android.widget.Toast.LENGTH_LONG).show();
        }
    }

    public static Drawable icon(android.content.Context c, int badge) {
        if (badge < 1 || badge > 4) return null;
        if (sheet == null) sheet = BitmapFactory.decodeResource(c.getResources(), R.drawable.axiom_pins);
        if (sheet == null) return null;
        int w = sheet.getWidth()/2, h = sheet.getHeight()/2;
        Bitmap pin = Bitmap.createBitmap(sheet, (badge-1)%2*w, (badge-1)/2*h, w, h);
        int size = AndroidUtilities.dp(23);
        return new Pin(c.getResources(),pin,size,badge);
    }

    public static String names(int bits){
        StringBuilder labels=new StringBuilder();
        for(int i=1;i<=4;i++)if((bits&(1<<(i-1)))!=0){
            if(labels.length()>0)labels.append(" · ");
            labels.append(LABEL[i]);
        }
        return labels.toString();
    }
    public static Drawable group(android.content.Context c,int bits){
        if(bits==1)return icon(c,1);
        int n=Integer.bitCount(bits&14);
        if(n==0)return null;
        if(n==1)return icon(c,Integer.numberOfTrailingZeros(bits&14)+1);
        int px=AndroidUtilities.dp(21), width=px*n;
        Bitmap image=Bitmap.createBitmap(width,px,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(image);
        int x=0;
        for(int i=2;i<=4;i++)if((bits&(1<<(i-1)))!=0){
            Drawable pin=icon(c,i);
            if(pin==null)return null;
            pin.setBounds(x,0,x+px,px);
            pin.draw(canvas); x+=px;
        }
        Pin result=new Pin(c.getResources(),image,px,2);
        result.width=width;result.titles=names(bits);
        return result;
    }
    private static final android.util.LruCache<Long,Integer> cache=new android.util.LruCache<>(256);
    private static final android.util.LruCache<Long,Long> age=new android.util.LruCache<>(256);
    private static final java.util.HashMap<Long,java.util.ArrayList<Callback>> pending=new java.util.HashMap<>();
    public static int cached(long uid){
        if(uid==OWNER)return 1;
        Integer bits=cache.get(uid);
        return bits==null?0:bits;
    }
    static String post(String path, JSONObject data, String token) throws Exception {
        HttpsURLConnection conn = (HttpsURLConnection)new URL(ROOT+path).openConnection();
        try {
            conn.setConnectTimeout(5500);
            conn.setReadTimeout(6500);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("apikey",KEY);
            conn.setRequestProperty("Content-Type","application/json");
            if (token != null) conn.setRequestProperty("Authorization","Bearer "+token);
            byte[] request=data.toString().replace("\\/","/").getBytes("UTF-8");
            conn.setDoOutput(true); conn.setFixedLengthStreamingMode(request.length);
            try(OutputStream out=conn.getOutputStream()){out.write(request);}
            if (conn.getResponseCode()!=200) throw new IOException();
            try(InputStream in=conn.getInputStream()){
                ByteArrayOutputStream buf=new ByteArrayOutputStream();
                byte[] bytes=new byte[2048];
                int n;
                while((n=in.read(bytes))!=-1){
                    if(buf.size()+n>400000)throw new IOException();
                    buf.write(bytes,0,n);
                }
                return buf.toString("UTF-8").trim();
            }
        } finally {conn.disconnect();}
    }

    public static void read(long uid, Callback cb) {
        if(uid==OWNER){cb.done(1);return;}
        if(uid<=0)return;
        Long time=age.get(uid);
        if(time!=null && cache.get(uid)!=null && android.os.SystemClock.elapsedRealtime()-time<60000){
            cb.done(cached(uid));return;
        }
        if(pending.containsKey(uid)){pending.get(uid).add(cb);return;}
        java.util.ArrayList<Callback> callbacks=new java.util.ArrayList<>();
        callbacks.add(cb);pending.put(uid,callbacks);
        IO.execute(()->{
            int bits=-1;
            try {
                int v=Integer.parseInt(post("/rest/v1/rpc/axiom_pins",new JSONObject().put("target",uid),null));
                if(v>=0 && (v&~14)==0)bits=v;
            }catch(Exception ignored){}
            int result=bits;
            AndroidUtilities.runOnUIThread(()->{
                if(pending.get(uid)!=callbacks)return;
                pending.remove(uid);
                if(result>=0){cache.put(uid,result);age.put(uid,android.os.SystemClock.elapsedRealtime());}
                for(Callback waiter:callbacks)waiter.done(cached(uid));
            });
        });
    }

    public static void choose(BaseFragment f,long uid,Callback cb) {
        if(f.getParentActivity()==null || uid<=0 || uid==OWNER || f.getUserConfig().getClientUserId()!=OWNER)return;
        int bits=cached(uid);
        int[] ids={2,3,4};
        CharSequence[] labels=new CharSequence[3];
        for(int i=0;i<3;i++){
            int b=ids[i];
            boolean assigned=(bits&(1<<(b-1)))!=0;
            if(assigned)ids[i]+=10;
            android.text.SpannableString label=new android.text.SpannableString("  "+(assigned?"Remove ":"Add ")+LABEL[b]);
            Drawable d=icon(f.getParentActivity(),b);
            if(d!=null){
                d.setBounds(0,0,d.getIntrinsicWidth(),d.getIntrinsicHeight());
                label.setSpan(new android.text.style.ImageSpan(d),0,1,33);
            }
            labels[i]=label;
        }
        f.showDialog(new AlertDialog.Builder(f.getParentActivity()).setTitle("Manage badges")
            .setItems(labels,(dialog,index)->AndroidUtilities.runOnUIThread(()->assign(f,uid,ids[index],cb),250)).create());
    }

    static synchronized java.security.KeyStore.PrivateKeyEntry device(long uid) throws Exception {
        String alias="axiom_owner_"+uid;
        java.security.KeyStore ks=java.security.KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if(!ks.containsAlias(alias)){
            java.security.KeyPairGenerator gen=java.security.KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
            gen.initialize(new android.security.keystore.KeyGenParameterSpec.Builder(alias,
                android.security.keystore.KeyProperties.PURPOSE_SIGN)
                .setKeySize(2048).setDigests("SHA-256").setSignaturePaddings("PKCS1").build());
            gen.generateKeyPair();
        }
        return (java.security.KeyStore.PrivateKeyEntry)ks.getEntry(alias,null);
    }

    private static void assign(BaseFragment f,long uid,int choice,Callback cb){
        android.app.Activity a=f.getParentActivity();
        if(a==null || f.getUserConfig().getClientUserId()!=OWNER)return;
        IO.execute(()->{
            String fingerprint="";
            boolean saved=false;
            try{
                java.security.KeyStore.PrivateKeyEntry entry=device(OWNER);
                byte[] pub=entry.getCertificate().getPublicKey().getEncoded();
                StringBuilder hex=new StringBuilder();
                for(byte b:java.security.MessageDigest.getInstance("SHA-256").digest(pub))
                    hex.append(String.format(java.util.Locale.US,"%02x",b&255));
                fingerprint=hex.toString();
                long stamp=System.currentTimeMillis();
                java.security.Signature signer=java.security.Signature.getInstance("SHA256withRSA");
                signer.initSign(entry.getPrivateKey());
                signer.update(("axiom-badge-v1|7861390927|"+stamp+"|"+uid+"|"+choice).getBytes("UTF-8"));
                JSONObject payload=new JSONObject().put("target",uid).put("stamp",stamp).put("choice",choice)
                    .put("pub",android.util.Base64.encodeToString(pub,2))
                    .put("signature",android.util.Base64.encodeToString(signer.sign(),2));
                if(f.getUserConfig().getClientUserId()!=OWNER)return;
                saved=Integer.parseInt(post("/functions/v1/assign-badge",payload,null))==choice;
            }catch(Exception ignored){}
            boolean success=saved;
            String hash=fingerprint;
            AndroidUtilities.runOnUIThread(()->{
                if(f.getParentActivity()!=a || f.getUserConfig().getClientUserId()!=OWNER)return;
                if(success){
                    int bit=1<<((choice%10)-1);
                    int next=choice>10?cached(uid)&~bit:cached(uid)|bit;
                    cache.put(uid,next);age.remove(uid);
                    pending.remove(uid);
                    cb.done(next);
                    read(uid,cb);
                    Toast.makeText(a,"Badge updated",Toast.LENGTH_SHORT).show();
                }else if(hash.isEmpty()){
                    Toast.makeText(a,"Device key unavailable",Toast.LENGTH_LONG).show();
                }else{
                    f.showDialog(new AlertDialog.Builder(a).setTitle("Badge not updated")
                        .setMessage("First use? Approve this device in Axiomgram Supabase. Otherwise check connection and clock, then retry after 3 seconds.\n\n"+hash)
                        .setPositiveButton("Copy fingerprint",(d,i)->AndroidUtilities.addToClipboard(hash))
                        .setNegativeButton("Close",null).create());
                }
            });
        });
    }
}
