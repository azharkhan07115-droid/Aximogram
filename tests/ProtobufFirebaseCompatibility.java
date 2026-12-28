import com.google.protobuf.*;
import com.google.firebase.perf.v1.*;
import java.util.jar.*;
public class ProtobufFirebaseCompatibility {
 public static void main(String[] args)throws Exception {
  int count=0;
  try(var jar=new JarFile(args[0])) {
   var entries=jar.entries();
   while(entries.hasMoreElements()) {
    String n=entries.nextElement().getName();
    if(!n.startsWith("com/google/firebase/perf/v1/")||!n.endsWith(".class")||n.contains("$"))continue;
    Class<?> c=Class.forName(n.substring(0,n.length()-6).replace('/','.'));
    if(!GeneratedMessageLite.class.isAssignableFrom(c))continue;
    MessageLite message=(MessageLite)c.getMethod("getDefaultInstance").invoke(null);
    if(!message.equals(message.getParserForType().parseFrom(message.toByteArray())))throw new AssertionError(n);
    count++;
   }
  }
  TraceMetric trace=TraceMetric.newBuilder().setName("compatibility_test").setClientStartTimeUs(1).setDurationUs(30_000).putCounters("load_count",1).build();
  PerfMetric metric=PerfMetric.newBuilder().setTraceMetric(trace).build();
  if(!metric.equals(PerfMetric.parseFrom(metric.toByteArray())))throw new AssertionError("nested trace roundtrip");
  if(count<10)throw new AssertionError("insufficient coverage");
  System.out.println("PASS: "+count+" actual Firebase Performance message types and nested map/trace serialization with the full protobuf runtime");
 }
}
