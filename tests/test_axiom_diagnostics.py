from pathlib import Path
import tempfile,subprocess,shutil,unittest
ROOT=Path(__file__).resolve().parents[1]
class Diagnostics(unittest.TestCase):
 def test_production_lifecycle(self):
  files={
'android/content/SharedPreferences.java':'''package android.content;public interface SharedPreferences {boolean getBoolean(String k,boolean d);Editor edit();interface Editor{Editor putBoolean(String k,boolean v);void apply();}}''',
'android/content/Context.java':'''package android.content;import java.util.*;public class Context {public static final int MODE_PRIVATE=0;final Map<String,Boolean> map=new HashMap<>();public SharedPreferences getSharedPreferences(String n,int m){return new SharedPreferences(){public boolean getBoolean(String k,boolean d){return map.getOrDefault(k,d);}public Editor edit(){return new Editor(){public Editor putBoolean(String k,boolean v){map.put(k,v);return this;}public void apply(){}};}};}}''',
'android/os/SystemClock.java':'''package android.os;public class SystemClock{public static long now;public static long elapsedRealtime(){return now;}}''',
'android/os/Bundle.java':'''package android.os;public class Bundle extends java.util.HashMap<String,Object>{public void putString(String k,String v){put(k,v);}public void putLong(String k,long v){put(k,v);}}''',
'org/telegram/messenger/ApplicationLoader.java':'''package org.telegram.messenger;public class ApplicationLoader {public static android.content.Context applicationContext=new android.content.Context();public static boolean mainInterfacePaused=false;}''',
'org/telegram/messenger/BuildConfig.java':'''package org.telegram.messenger;public class BuildConfig{public static boolean AXIOM_FIREBASE_ENABLED=true;}''',
'app/exteraless/general/GeneralConfig.java':'''package app.exteraless.general;public class GeneralConfig {public static Item crashReports=new Item();public static class Item{boolean value;public boolean Bool(){return value;}public void setConfigBool(boolean v){value=v;}}}''',
'com/google/firebase/analytics/FirebaseAnalytics.java':'''package com.google.firebase.analytics;import android.os.Bundle;import java.util.*;public class FirebaseAnalytics{public enum ConsentType{ANALYTICS_STORAGE,AD_STORAGE,AD_USER_DATA,AD_PERSONALIZATION}public enum ConsentStatus{GRANTED,DENIED}public static FirebaseAnalytics instance=new FirebaseAnalytics();public boolean enabled;public Map<ConsentType,ConsentStatus> consent;public List<Bundle> events=new ArrayList<>();public static FirebaseAnalytics getInstance(android.content.Context c){return instance;}public void setConsent(Map<ConsentType,ConsentStatus> v){consent=v;}public void setAnalyticsCollectionEnabled(boolean v){enabled=v;}public void logEvent(String n,Bundle b){if(enabled)events.add(b);}}''',
'com/google/firebase/crashlytics/FirebaseCrashlytics.java':'''package com.google.firebase.crashlytics;import java.util.*;public class FirebaseCrashlytics{public static FirebaseCrashlytics instance=new FirebaseCrashlytics();public boolean enabled;public int deletions;public List<Throwable> reports=new ArrayList<>();public static FirebaseCrashlytics getInstance(){return instance;}public void setCrashlyticsCollectionEnabled(boolean v){enabled=v;}public void deleteUnsentReports(){deletions++;}public void recordException(Throwable t){reports.add(t);}}''',
'com/google/firebase/perf/metrics/Trace.java':'''package com.google.firebase.perf.metrics;import java.util.*;public class Trace{public Map<String,String> attributes=new HashMap<>();public String name;public int stops;public boolean collected;public Trace(String n){name=n;}public void start(){}public void putAttribute(String k,String v){attributes.put(k,v);}public void stop(){stops++;collected=com.google.firebase.perf.FirebasePerformance.instance.enabled;}}''',
'com/google/firebase/perf/FirebasePerformance.java':'''package com.google.firebase.perf;import com.google.firebase.perf.metrics.Trace;import java.util.*;public class FirebasePerformance{public static FirebasePerformance instance=new FirebasePerformance();public boolean enabled,fail;public List<Trace> traces=new ArrayList<>();public static FirebasePerformance getInstance(){return instance;}public void setPerformanceCollectionEnabled(boolean v){enabled=v;}public Trace newTrace(String n){if(fail)throw new IllegalStateException("injected");Trace t=new Trace(n);traces.add(t);return t;}}'''}
  files['app/exteraless/status/AxiomDiagnostics.java']=(ROOT/'TMessagesProj/src/main/java/app/exteraless/status/AxiomDiagnostics.java').read_text()
  files['Regression.java']='''import app.exteraless.status.AxiomDiagnostics;import org.telegram.messenger.*;import com.google.firebase.analytics.*;import com.google.firebase.crashlytics.*;import com.google.firebase.perf.*;import java.lang.reflect.*;
public class Regression{
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static void timeout(Object op)throws Exception{Method m=op.getClass().getDeclaredMethod("finish",String.class);m.setAccessible(true);m.invoke(op,"timeout");}
 public static void main(String[] args)throws Exception{
  var analytics=FirebaseAnalytics.instance;var crash=FirebaseCrashlytics.instance;var perf=FirebasePerformance.instance;
  AxiomDiagnostics.initialize(ApplicationLoader.applicationContext);
  check(!AxiomDiagnostics.isEnabled()&&!analytics.enabled&&!crash.enabled&&!perf.enabled,"default opt-out");
  check(AxiomDiagnostics.beginChatLoad()==null&&perf.traces.isEmpty(),"no trace without consent");
  AxiomDiagnostics.sendTestReport();check(crash.reports.isEmpty(),"no test without consent");
  AxiomDiagnostics.setEnabled(true);check(analytics.enabled&&crash.enabled&&perf.enabled,"test-build collection enabled");
  check(analytics.consent.get(FirebaseAnalytics.ConsentType.AD_STORAGE)==FirebaseAnalytics.ConsentStatus.DENIED&&analytics.consent.get(FirebaseAnalytics.ConsentType.AD_PERSONALIZATION)==FirebaseAnalytics.ConsentStatus.DENIED,"no advertising consent");
  var op=AxiomDiagnostics.beginChatLoad();var trace=perf.traces.getLast();AxiomDiagnostics.finish(op,"ready");AxiomDiagnostics.finish(op,"closed");check(trace.stops==1,"double-close");
  var pending=new AxiomDiagnostics.Operation[64];for(int i=0;i<64;i++)pending[i]=AxiomDiagnostics.beginChatLoad();
  check(pending[63]!=null&&AxiomDiagnostics.beginChatLoad()==null,"bounded capacity");for(var p:pending)AxiomDiagnostics.finish(p,"closed");
  perf.fail=true;check(AxiomDiagnostics.beginChatLoad()==null,"SDK failure isolation");perf.fail=false;check(AxiomDiagnostics.beginChatLoad()!=null,"permit recovered after failure");AxiomDiagnostics.setEnabled(false);
  AxiomDiagnostics.setEnabled(true);int before=perf.traces.size();AxiomDiagnostics.beginSend(42,-54321);AxiomDiagnostics.beginSend(42,-54321);check(perf.traces.size()==before+1,"send dedup");AxiomDiagnostics.finishSend(42,-54321);check(perf.traces.getLast().attributes.get("outcome").equals("left_queue"),"does not claim success");
  AxiomDiagnostics.beginSend(42,-111);AxiomDiagnostics.cancelAccount(42);check(perf.traces.getLast().attributes.get("outcome").equals("closed"),"account cleanup");
  op=AxiomDiagnostics.beginChatLoad();trace=perf.traces.getLast();int events=analytics.events.size();AxiomDiagnostics.setEnabled(false);check(trace.stops==1&&!trace.collected&&analytics.events.size()==events,"revoke cancels without collecting trace");
  AxiomDiagnostics.initialize(ApplicationLoader.applicationContext);check(!AxiomDiagnostics.isEnabled(),"opt-out persists");AxiomDiagnostics.setEnabled(true);
  int reports=crash.reports.size();for(int i=0;i<8;i++){android.os.SystemClock.now=30_000+i*61_000;timeout(AxiomDiagnostics.beginChatLoad());}check(crash.reports.size()==reports+5,"timeout report cap");
  AxiomDiagnostics.sendTestReport();check(crash.reports.getLast().getMessage().contains("user-requested"),"explicit non-fatal test");
  for(var t:perf.traces){check(!t.attributes.toString().contains("54321")&&!t.attributes.toString().contains("42"),"no identifiers in attributes");}
  for(var e:analytics.events)for(String key:e.keySet())check(java.util.Set.of("operation","outcome","duration_ms","process_age").contains(key),"unexpected analytics data");
  AxiomDiagnostics.setEnabled(false);check(crash.deletions>0,"unsent report deletion requested");System.out.println("PASS: consent, persistence, cancellation, bounded traces, duplicate completion, SDK failures, send cleanup and rate limits");
 }
}'''
  with tempfile.TemporaryDirectory() as tmp:
   p=Path(tmp)
   for name,body in files.items():f=p/name;f.parent.mkdir(parents=True,exist_ok=True);f.write_text(body)
   compiler=[shutil.which('javac')] if shutil.which('javac') else ['java','-m','jdk.compiler/com.sun.tools.javac.Main']
   subprocess.run(compiler+['-d',str(p),*[str(f) for f in p.rglob('*.java')]],check=True,timeout=60)
   subprocess.run(['java','-cp',str(p),'Regression'],check=True,timeout=20)
if __name__=='__main__':unittest.main()
