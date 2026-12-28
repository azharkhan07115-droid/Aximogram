package app.exteraless.status;

import org.json.JSONObject;

/** Last known restrictions survive offline use. Transport failures are not restrictions. */
public final class AxiomAccessState {
    private JSONObject snapshot;
    public synchronized void beginSession(){} // Reopening never revokes a known allow.
    public synchronized void restore(JSONObject cached){snapshot=cached;}
    public synchronized void accept(JSONObject verified,long nowSeconds,long elapsedMillis)throws Exception{
        verified.getJSONObject("access").getBoolean("blocked");
        verified.getJSONObject("maintenance").getBoolean("active");
        verified.getJSONObject("update").getBoolean("available");
        verified.getJSONObject("update").getBoolean("required");
        if(verified.getLong("expires_at")<=nowSeconds)throw new SecurityException("Expired incoming policy");
        snapshot=project(verified);
    }
    public synchronized boolean allows(long elapsedMillis){return elapsedMillis>=0&&!blocked(snapshot);}
    public synchronized JSONObject snapshot(){return snapshot;}
    public static boolean blocked(JSONObject p){
        if(p==null)return false;
        JSONObject a=p.optJSONObject("access"),m=p.optJSONObject("maintenance"),u=p.optJSONObject("update");
        return a!=null&&a.optBoolean("blocked") || m!=null&&m.optBoolean("active") || u!=null&&u.optBoolean("available")&&u.optBoolean("required");
    }
    public static JSONObject project(JSONObject p)throws Exception{
        JSONObject out=new JSONObject();
        for(String name:new String[]{"access","maintenance","update"})if(p.has(name))out.put(name,new JSONObject(p.getJSONObject(name).toString()));
        return out;
    }
}
