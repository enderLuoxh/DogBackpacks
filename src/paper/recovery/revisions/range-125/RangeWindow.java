package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.logging.Logger;
import static cn.bigblackdog.backpacks.integration.GroundRadius62Core.*;

/** One local sample window. Main thread only, no entity or world references. */
final class RangeWindow {
 static final String KEY="dogbackpacks.rangeWindow";
 static RangeWindow local(){
  try{
   String[] a=System.getProperty(KEY,"").split(",");
   if(a.length==4)return new RangeWindow(UUID.fromString(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]),Integer.parseInt(a[3]));
  }catch(RuntimeException disabled){}
  return new RangeWindow(null,0,0,0);
 }
 private final UUID world;private final int x,y,z;
 private boolean closed;
 private final Map<UUID,Row> rows=new LinkedHashMap<>();
 private int first;
 private static final class Row{
  int seen,delay,zero=-1,ready=-1,prepare=-1,reads,errors,requests,skipT,skipS;
  long save,io,callback;
  final int[] phases={-1,-1,-1,-1,-1};
  Row(int tick,int d){seen=tick;delay=d;}
 }
 RangeWindow(UUID w,int x,int y,int z){world=w;this.x=x;this.y=y;this.z=z;}
 boolean enabled(){return world!=null&&!closed;}
 void observe(GroundRadius62Index.Seen s,double px,double py,double pz,int delay,boolean ready,int tick){
  if(!enabled()||!world.equals(s.world())||!within(x,y,z,px,py,pz))return;
  if(rows.isEmpty())first=tick;
  Row r=rows.get(s.entity());
  if(r==null){if(rows.size()>=8)return;r=new Row(s.tick(),delay);rows.put(s.entity(),r);}
  if(delay<=0&&r.zero<0)r.zero=tick-r.seen;
  if(ready&&r.ready<0)r.ready=tick-r.seen;
 }
 private Row row(Ticket t){
  var a=t.target();
  return enabled()&&world.equals(a.world())&&x==a.x()&&y==a.y()&&z==a.z()?rows.get(t.origin().entity()):null;
 }
 void request(Ticket t,int tick,long start,boolean target,boolean source){
  var r=row(t);if(r==null)return;
  if(r.prepare<0)r.prepare=tick-r.seen;
  r.requests++;r.save+=System.nanoTime()-start;if(!target)r.skipT++;if(!source)r.skipS++;
 }
 void read(Ticket t,long start,long returned,boolean error){
  var r=row(t);if(r==null)return;
  r.reads++;r.io+=returned-start;r.callback+=System.nanoTime()-returned;if(error)r.errors++;
 }
 void step(Ticket t,int phase,int tick){
  var r=row(t);if(r!=null&&r.phases[phase]<0)r.phases[phase]=tick-r.seen;
 }
 void emit(int now,Logger log){
  if(!enabled()||rows.isEmpty()||Integer.toUnsignedLong(now-first)<600)return;
  closed=true;
  try{
   StringBuilder line=new StringBuilder("RangeWindow dt=seen-relative ticks [initialDelay,zero,ready,request,debit,credit,release,closing,unlock] counts=request/noTarget/noSource/read/error us=save/io/callback");
   for(Row r:rows.values()){
    line.append(" [").append(r.delay).append(',').append(r.zero).append(',').append(r.ready).append(',').append(r.prepare);
    for(int p:r.phases)line.append(',').append(p);
    line.append("] ").append(r.requests).append('/').append(r.skipT).append('/').append(r.skipS).append('/').append(r.reads).append('/').append(r.errors)
     .append(' ').append(r.save/1000).append('/').append(r.io/1000).append('/').append(r.callback/1000);
   }
   log.info(line.toString());
  }catch(RuntimeException ignored){}finally{rows.clear();}
 }
}
