package cn.bigblackdog.backpacks.integration;
import java.util.*;
import org.bukkit.*;
import org.bukkit.plugin.Plugin;
import static cn.bigblackdog.backpacks.integration.GroundRadius62Core.*;

/** Main-thread and native asynchronous read coordinator, kept unregistered pending live host proof. */
final class GroundRadius62Driver {
 interface Host {
  /** Must revalidate exact anchor, same-placement native state, player/claim and overlap lock. */
  boolean live(Ticket ticket);
  void nextReady();
  /** Uses the real current placed carrier, never inferred from an expected state file. */
  OriginalGroundBody56.Paint paint(Ticket ticket);
  /** Check live UUID/position/components and vanilla/protection before an exact source debit. */
  boolean debit(Ticket ticket,String sample);
  /** Atomic main-thread root+stage write in that one native target chunk, after positive disk debit. */
  boolean credit(Ticket ticket,String sample);
  /** Exact native marker identity/receipt still exists; release only after durable target credit. */
  boolean release(Ticket ticket,String sample);
  /** Clear only the matching pending owned anchor after durable release; no material changes. */
  boolean finish(Ticket ticket,String sample);
  /** Delete exact released source marker only after live and disk target both visibly closed. */
  boolean removeReleased(Ticket ticket,String sample);
 }
 record Job(Ticket ticket,String sample,boolean closing,int tries,boolean slow){}
 private final Plugin plugin;
 private final BackpackNbt codec;
 private final Host host;
 private final NativeChunkRead46 io=new NativeChunkRead46();
 final RangeWindow timing=RangeWindow.local();
 private final LinkedHashMap<UUID,Job> queue=new LinkedHashMap<>();
 private boolean reading; private UUID running;
 private final RangeReadWatch126 watch=new RangeReadWatch126();
 boolean admissionBlocked(){return watch.blocking();}
 private boolean begin(Job j){
  if(reading)return false;
  watch.start(Bukkit.getCurrentTick());
  running=j.ticket.operation();reading=true;return true;
 }
 private boolean finish(){boolean accepted=watch.finish(Bukkit.getCurrentTick());reading=false;running=null;return accepted;}
 private static final int MAX_JOBS=16, MAX_TRIES=24;
 GroundRadius62Driver(Plugin p,BackpackNbt n,Host h){plugin=Objects.requireNonNull(p);codec=Objects.requireNonNull(n);host=Objects.requireNonNull(h);}
 /** Called only after exact PREPARED or recovered persisted intent path has been created on main thread. */
 boolean submit(Ticket t,String sample){return enqueue(t,sample,false,false);}
 boolean submit(Ticket t,String sample,boolean closing){return enqueue(t,sample,closing,true);}
 private boolean enqueue(Ticket t,String sample,boolean closing,boolean recovery){
  if(!Bukkit.isPrimaryThread()||t==null||sample==null||!sample.matches("[a-f0-9]{64}")||queue.size()>=MAX_JOBS)return false;
  if(t.operation().equals(running))return true; queue.putIfAbsent(t.operation(),new Job(t,sample,closing,0,recovery));return true;
 }
 private boolean pulsing,applying;
 void pulse(){
  if(pulsing||applying)return;
  pulsing=true;
  try{pulseOnce();}finally{pulsing=false;}
 }
 private void pulseOnce(){
  if(!plugin.isEnabled()||!Bukkit.isPrimaryThread())return;
  if(reading){
   if(watch.expire(Bukkit.getCurrentTick()))
    plugin.getLogger().warning("Backpack range paused: a native evidence read has not returned. No debit, credit, or fence release based on its timeout; pending receipts retained.");
   return;
  }
  if(queue.isEmpty())return;
  var first=queue.pollFirstEntry().getValue();Ticket t=first.ticket;
  if(first.tries>=MAX_TRIES||!host.live(t))return; // Never abandon the persistent pending fence.
  var a=t.target();var s=t.origin();World w=Bukkit.getWorld(a.world());
  int tx=a.x()>>4,tz=a.z()>>4,sx=((int)Math.floor(s.x()))>>4,sz=((int)Math.floor(s.z()))>>4;
  if(w==null||!w.isChunkLoaded(tx,tz)||!w.isChunkLoaded(sx,sz)){retry(first,false);return;}
  if(!begin(first)){queue.putIfAbsent(t.operation(),first);return;}
  long start=System.nanoTime();
  boolean target=NativeChunkRead46.request(w,tx,tz,false);
  boolean source=NativeChunkRead46.request(w,sx,sz,true);
  timing.request(t,Bukkit.getCurrentTick(),start,target,source);
  Runnable read=()->readPair(first,w,tx,tz,sx,sz,!first.slow);
  if(first.slow){Bukkit.getScheduler().runTaskLater(plugin,read,8L);return;}
  // End-of-tick is an opportunity to read, never evidence that either write completed.
  endRead=read;
  Bukkit.getScheduler().runTaskLater(plugin,()->{if(endRead==read)endTick();},1L);
 }
 private Runnable endRead;
 void endTick(){
  Runnable work=endRead;
  if(work!=null&&Bukkit.isPrimaryThread()){endRead=null;work.run();}
 }
 private void readPair(Job first,World w,int tx,int tz,int sx,int sz,boolean secondChance){
  var t=first.ticket;
  if(!plugin.isEnabled()||!host.live(t)){finish();return;}
  long begin=System.nanoTime();
  var pending=io.persisted(w,tx,tz,false).thenCombine(io.persisted(w,sx,sz,true),List::of);
  pending.whenComplete((proof,problem)->{
   long returned=System.nanoTime();
   if(!plugin.isEnabled())return;
   Bukkit.getScheduler().runTask(plugin,()->{
    if(!Bukkit.isPrimaryThread()||applying||!reading||!t.operation().equals(running))return;
    boolean advanceQueue=false;applying=true;
    try{
     boolean onTime=finish();if(!plugin.isEnabled()||!host.live(t))return;
     if(!onTime){retry(first,false);return;}
     timing.read(t,begin,returned,problem!=null);
     if(problem!=null){retry(first,false);return;}
     var m=GroundRadius62Proof.source(t,first.sample,proof.get(1),codec);
     if(first.closing){
      boolean closed=m.proofPositive()&&(m.proof()==SourceProof.RELEASED||m.proof()==SourceProof.ABSENT)&&
       host.live(t)&&GroundRadius62Proof.closedTarget(t,first.sample,m.proof()==SourceProof.ABSENT,proof.get(0),host.paint(t),codec);
      if(closed&&host.removeReleased(t,first.sample)){
       timing.step(t,4,Bukkit.getCurrentTick());
       advanceQueue=true;host.nextReady();return;
      }
      if(!closed&&secondChance){reread(first,w,tx,tz,sx,sz);return;}
      retry(first,false);return;
     }
     var d=GroundRadius62Proof.target(t,first.sample,proof.get(0),host.paint(t),codec);
     Action decision=advance(t,d,m,host.live(t),true);
     if(!host.live(t))return;
     // Only a new, uninterrupted job has a known next transition. A stale snapshot
     // gets one additional physical read without another save or any live mutation.
     if(!first.slow&&decision!=expected(first.tries)){
      if(secondChance)reread(first,w,tx,tz,sx,sz);else retry(first,false);
      return;
     }
     boolean advanced=switch(decision){
       case DEBIT -> host.debit(t,first.sample);
       case CREDIT -> host.credit(t,first.sample);
       case RELEASE_RECEIPT -> host.release(t,first.sample);
       case FINISH -> host.finish(t,first.sample);
       case HOLD -> false;
     };
     if(advanced)timing.step(t,switch(decision){case DEBIT->0;case CREDIT->1;case RELEASE_RECEIPT->2;default->3;},Bukkit.getCurrentTick());
     retry(first,advanced&&decision==Action.FINISH,advanced);
     advanceQueue=advanced;
    }catch(RuntimeException|LinkageError unknown){retry(first,false);}finally{applying=false;if(advanceQueue)pulse();}
   });
  });
 }
 private static Action expected(int step){
   return switch(step){case 0->Action.DEBIT;case 1->Action.CREDIT;case 2->Action.RELEASE_RECEIPT;case 3->Action.FINISH;default->Action.HOLD;};
 }
 private void reread(Job j,World w,int tx,int tz,int sx,int sz){
  if(!begin(j)){retry(j,false);return;}
  try{readPair(j,w,tx,tz,sx,sz,false);}
  catch(RuntimeException|LinkageError failed){plugin.getLogger().warning("Backpack range unable to start paired evidence read; worker held for safe recovery.");}
 }
 private void retry(Job j,boolean closing){retry(j,closing,false);}
 private void retry(Job j,boolean closing,boolean advanced){if(j.tries+1<MAX_TRIES&&queue.size()<MAX_JOBS&&host.live(j.ticket))queue.putIfAbsent(j.ticket.operation(),new Job(j.ticket,j.sample,j.closing||closing,j.tries+1,j.slow||!advanced));}
}



