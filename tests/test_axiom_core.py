#!/usr/bin/env python3
"""Host regressions for production code. Does not replace Android/SQLite/device tests."""
from pathlib import Path
import subprocess,tempfile,shutil,unittest
ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'TMessagesProj/src/main/java'
def method(source,signature):
    start=source.index(signature);a=source.index('{',start);depth=1;i=a+1
    while depth:
        if source[i]=='{':depth+=1
        elif source[i]=='}':depth-=1
        i+=1
    return source[start:i]
class Core(unittest.TestCase):
 def test_production_core_and_archive_dispatch(self):
  with tempfile.TemporaryDirectory() as tmp:
   t=Path(tmp);files={
'android/content/SharedPreferences.java':'''package android.content;import java.util.Map;public interface SharedPreferences {Map<String,?> getAll();int getInt(String key,int d);Editor edit();void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l);interface OnSharedPreferenceChangeListener{void onSharedPreferenceChanged(SharedPreferences p,String key);}interface Editor{Editor putInt(String k,int v);Editor remove(String k);void apply();}}''',
'android/content/Context.java':'''package android.content;import java.util.*;public class Context {public static final int MODE_PRIVATE=0;public final Memory p=new Memory();public SharedPreferences getSharedPreferences(String n,int mode){return p;}public static class Memory implements SharedPreferences {public Map<String,Object> values=new HashMap<>();public OnSharedPreferenceChangeListener listener;public Map<String,?> getAll(){return new HashMap<>(values);}public int getInt(String k,int d){return values.containsKey(k)?(Integer)values.get(k):d;}public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){listener=l;}public Editor edit(){return new Editor(){String key;Object value;public Editor putInt(String k,int v){key=k;value=v;return this;}public Editor remove(String k){key=k;value=null;return this;}public void apply(){if(value==null)values.remove(key);else values.put(key,value);if(listener!=null)listener.onSharedPreferenceChanged(Memory.this,key);}};}}}''',
'org/telegram/messenger/ApplicationLoader.java':'''package org.telegram.messenger;public class ApplicationLoader {public static android.content.Context applicationContext=new android.content.Context();}''',
'org/telegram/messenger/UserConfig.java':'''package org.telegram.messenger;public class UserConfig {public static UserConfig[] accounts=new UserConfig[128];public long id;public static UserConfig getInstance(int a){if(accounts[a]==null)accounts[a]=new UserConfig();return accounts[a];}public long getClientUserId(){return id;}}'''}
   for name in ['AxiomLocalNameColors','AxiomVoiceCompat','AxiomSyncSchedule']:
    files['app/exteraless/status/'+name+'.java']=(JAVA/'app/exteraless/status'/f'{name}.java').read_text()
   dispatch=method((JAVA/'com/radolyn/ayugram/messages/AyuMessagesController.java').read_text(),'public void onMessageDeleted(AyuSavePreferences prefs, boolean useQueue)')
   files['Regression.java']='''import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;import app.exteraless.status.*;import org.telegram.messenger.*;
public class Regression {
 static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
 public static void main(String[] a)throws Exception {
  var prefs=ApplicationLoader.applicationContext.p;
  for(long i=1;i<=260;i++)prefs.values.put("name_color_"+i,(int)(i%7));
  prefs.values.put("name_color_900",9);prefs.values.put("name_color_901","invalid");
  for(long i=1;i<=260;i++)check(AxiomLocalNameColors.colorForUser(i)==i%7,"historical identity "+i);
  check(AxiomLocalNameColors.colorForUser(900)==null,"invalid saved range");check(AxiomLocalNameColors.colorForUser(901)==null,"wrong preference type");
  UserConfig.getInstance(0).id=501;UserConfig.getInstance(1).id=502;
  check(AxiomLocalNameColors.setCurrentColor(0,2),"set color");check(AxiomLocalNameColors.setCurrentColor(1,6),"second account");
  check(AxiomLocalNameColors.currentColor(0)==2 && AxiomLocalNameColors.currentColor(1)==6,"account isolation");
  check(!AxiomLocalNameColors.setCurrentColor(0,7),"reject range");check(AxiomLocalNameColors.setCurrentColor(0,-1)&&AxiomLocalNameColors.currentColor(0)==-1,"reset");
  check(AxiomSyncSchedule.remaining(0,500)==0,"first sync");check(AxiomSyncSchedule.remaining(100,50)==0,"clock rollback");
  check(AxiomSyncSchedule.remaining(100,100)==3600000,"hour");check(AxiomSyncSchedule.remaining(100,3600101)==0,"due");
  check(AxiomSyncSchedule.afterFailure(1)==5000&&AxiomSyncSchedule.afterFailure(2)==30000&&AxiomSyncSchedule.afterFailure(3)==120000&&AxiomSyncSchedule.afterFailure(4)==3600000,"bounded retries");
  check(AxiomVoiceCompat.waveform(null)==null&&AxiomVoiceCompat.waveform(new short[0])==null,"empty wave");
  check(Arrays.equals(AxiomVoiceCompat.waveform(new short[100]),new byte[63]),"silence");
  short[] pcm=new short[100];Arrays.fill(pcm,Short.MIN_VALUE);byte[] wave=AxiomVoiceCompat.waveform(pcm);
  check(wave.length==63&&(wave[62]&0xf0)==0,"wave packing bounds");check(!Arrays.equals(wave,new byte[63]),"signed minimum peak");
  check(!AxiomVoiceCompat.useModernRecorder(29,true)&&AxiomVoiceCompat.useModernRecorder(30,true)&&!AxiomVoiceCompat.useModernRecorder(36,false),"recorder gate");
  Queue storage=new Queue("storage");Archive arch=new Archive(storage);
  for(boolean legacy:new boolean[]{false,true}){
   CountDownLatch called=new CountDownLatch(1);arch.done=new CountDownLatch(1);arch.fail=false;
   storage.postRunnable(()->{arch.onMessageDeleted(new AyuSavePreferences(),legacy);called.countDown();});
   check(called.await(1,TimeUnit.SECONDS),"storage dispatcher blocked: "+legacy);
   check(arch.done.await(2,TimeUnit.SECONDS),"archive/storage lookup progress: "+legacy);
  }
  arch.fail=true;arch.onMessageDeleted(new AyuSavePreferences(),false);
  CountDownLatch barrier=new CountDownLatch(1);arch.ayuIoQueue.postRunnable(barrier::countDown);check(barrier.await(2,TimeUnit.SECONDS),"queue died after exception");
  arch.fail=false;arch.done=new CountDownLatch(1);arch.onMessageDeleted(new AyuSavePreferences(),false);check(arch.done.await(2,TimeUnit.SECONDS),"no recovery after exception");
  check(arch.max.get()==1,"archive must serialize");System.out.println("PASS: colors, scheduling, waveform, real archive dispatch progress and recovery");
 }
 static class Queue extends Thread {final BlockingQueue<Runnable> q=new LinkedBlockingQueue<>();Queue(String name){super(name);setDaemon(true);start();}void postRunnable(Runnable r){q.add(r);}public void run(){try{while(true)q.take().run();}catch(InterruptedException e){interrupt();}}}
 static class AyuSavePreferences{Object getMessage(){return this;}}
 static class FileLog{static void e(String s,Exception e){}}
 static class Archive {final Queue ayuIoQueue=new Queue("archive");final Queue storage;volatile CountDownLatch done;volatile boolean fail;AtomicInteger active=new AtomicInteger(),max=new AtomicInteger();Archive(Queue s){storage=s;}
 void onMessageDeletedInner(AyuSavePreferences p){if(fail)throw new IllegalStateException("injected");int n=active.incrementAndGet();max.accumulateAndGet(n,Math::max);try{CountDownLatch lookup=new CountDownLatch(1);storage.postRunnable(lookup::countDown);if(!lookup.await(1,TimeUnit.SECONDS))throw new AssertionError("storage lookup blocked");done.countDown();}catch(InterruptedException e){throw new RuntimeException(e);}finally{active.decrementAndGet();}}
'''+dispatch+'\n}}'
   for name,body in files.items():p=t/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body)
   sources=[str(p) for p in t.rglob('*.java')]
   javac=shutil.which('javac');compiler=[javac] if javac else ['java','-m','jdk.compiler/com.sun.tools.javac.Main']
   subprocess.run(compiler+['-d',str(t),*sources],check=True,timeout=90)
   subprocess.run(['java','-cp',str(t),'Regression'],check=True,timeout=20)
if __name__=='__main__':unittest.main()
