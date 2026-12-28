package app.exteraless.status;

import android.util.Base64;
import org.json.JSONObject;
import net.i2p.crypto.eddsa.EdDSAEngine;
import net.i2p.crypto.eddsa.EdDSAPublicKey;
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable;
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Parses only the signed bytes. The envelope's separate policy object is untrusted. */
public final class AxiomPolicy {
    private AxiomPolicy() { }
    public static JSONObject verify(JSONObject envelope, String expectedKey, long userId, long now) throws Exception {
        if (!"Ed25519".equals(envelope.getString("algorithm"))) throw new SecurityException("Unsupported signature");
        byte[] key = Base64.decode(expectedKey, Base64.DEFAULT);
        byte[] offered = Base64.decode(envelope.getString("public_key_base64"), Base64.DEFAULT);
        byte[] signature = Base64.decode(envelope.getString("signature_base64"), Base64.DEFAULT);
        byte[] payload = Base64.decode(envelope.getString("payload_base64"), Base64.DEFAULT);
        if (key.length != 32 || !MessageDigest.isEqual(key, offered) || signature.length != 64 || payload.length > 262144) throw new SecurityException("Invalid policy envelope");
        // Require a canonical scalar S, including on older Android signature providers.
        byte[] order = new byte[]{(byte)0xed,(byte)0xd3,(byte)0xf5,0x5c,0x1a,0x63,0x12,0x58,(byte)0xd6,(byte)0x9c,(byte)0xf7,(byte)0xa2,(byte)0xde,(byte)0xf9,(byte)0xde,0x14,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0x10};
        boolean less = false;
        for (int i=31;i>=0;i--) {
            int a=signature[32+i]&255,b=order[i]&255;
            if(a!=b){less=a<b;break;}
        }
        if(!less) throw new SecurityException("Noncanonical signature");
        EdDSAEngine verifier = new EdDSAEngine(MessageDigest.getInstance("SHA-512"));
        verifier.initVerify(new EdDSAPublicKey(new EdDSAPublicKeySpec(key, EdDSANamedCurveTable.getByName("Ed25519"))));
        verifier.update(payload);
        if (!verifier.verify(signature)) throw new SecurityException("Invalid policy signature");
        JSONObject result = new JSONObject(new String(payload, StandardCharsets.UTF_8));
        long issued=result.getLong("issued_at"),expires=result.getLong("expires_at");
        if(result.getInt("schema_version")!=1 || result.getJSONObject("user").getLong("id")!=userId || issued>now+300 || issued<now-300 || expires<=now || expires<=issued || expires-issued>300) throw new SecurityException("Expired or mismatched policy");
        return result;
    }
}
