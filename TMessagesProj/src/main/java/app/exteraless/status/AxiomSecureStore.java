package app.exteraless.status;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import android.util.Base64;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Device-bound secrets stay out of Android backups; an encrypted backup cannot outlive its key. */
final class AxiomSecureStore {
    private static final Object STORE_LOCK=new Object();
    private static final String ALIAS="axiomgram_control_v1";
    private final AtomicFile file;
    AxiomSecureStore(Context context){file=new AtomicFile(new File(context.getNoBackupFilesDir(),"axiomgram_control_secrets.json"));}
    private SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return gen.generateKey();
    }
    private JSONObject load()throws Exception{
        if(!file.getBaseFile().exists())return new JSONObject();
        if(file.getBaseFile().length()>2097152)throw new SecurityException("Invalid credential store size");
        return new JSONObject(new String(file.readFully(),StandardCharsets.UTF_8));
    }
    private void save(JSONObject values)throws Exception{
        FileOutputStream stream=null;
        try{stream=file.startWrite();stream.write(values.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(stream);}
        catch(Exception error){if(stream!=null)file.failWrite(stream);throw error;}
    }
    synchronized String read(String name) throws Exception { synchronized(STORE_LOCK) {
        String value=load().optString(name,"");if(value.isEmpty())return "";
        String[] parts=value.split(":",2);if(parts.length!=2)throw new SecurityException("Invalid stored credential");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
        return new String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
    }
    synchronized void write(String name,String value) throws Exception { synchronized(STORE_LOCK) {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
        String encoded=Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(value.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        JSONObject values=load();values.put(name,encoded);save(values);
    }
    }
    synchronized void remove(String name)throws Exception{ synchronized(STORE_LOCK) {JSONObject values=load();values.remove(name);save(values);} }
}
