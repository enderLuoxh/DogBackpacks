package cn.bigblackdog.backpacks.integration;
import java.util.*;import java.util.concurrent.atomic.*;import java.lang.reflect.*;import java.util.logging.Logger;
import org.bukkit.*;import org.bukkit.plugin.Plugin;import org.bukkit.scheduler.BukkitScheduler;
import net.minecraft.SharedConstants;import net.minecraft.server.Bootstrap;import net.minecraft.nbt.*;import net.minecraft.resources.RegistryOps;
import static cn.bigblackdog.backpacks.integration.GroundRadius62Core.*;
class LiveDriverR4Checks {
 static final UUID W=u(1),OWNER=u(2),BAG=u(3),PLACED=u(4);
 static UUID u(int n){return new UUID(0,n);}
 static int checks; static void ck(boolean b,String w){if(!b)throw new AssertionError(w);checks++;System.out.println("PASS "+w);}
 interface Handle{Object call(String m,Object[] a);}
 static <X>X proxy(Class<X> c,Handle h){return c.cast(Proxy.newProxyInstance(c.getClassLoader(),new Class<?>[]{c},(p,m,a)->h.call(m.getName(),a)));}
 static Object field(Object a,String f)throws Exception{var x=a.getClass().getDeclaredField(f);x.setAccessible(true);return x.get(a);}
 static Ticket ticket(int id){return new Ticket(u(20+id),new Target(W,OWNER,BAG,PLACED,1,15,60,1,"fixture"),
   new Origin(W,OWNER,null,u(30+id),SourceKind.PUBLIC_ELIGIBLE,true,16.5,60.5,1.5),1,"0".repeat(64),"1".repeat(64));}
 public static void main(String[] args)throws Exception{
  if(Bukkit.getServer()!=null)throw new AssertionError("live server");
  SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var look=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
  var nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,look));var tick=new AtomicInteger(100);
  var enabled=new AtomicBoolean(true);var flush=new ArrayDeque<Runnable>();var delayed=new ArrayDeque<Runnable>();
  var logger=Logger.getLogger("fixture");var scheduler=proxy(BukkitScheduler.class,(n,a)->switch(n){
    case "runTask"->{flush.add((Runnable)a[1]);yield null;}case "runTaskLater"->{delayed.add((Runnable)a[1]);yield null;} default->null;});
  var world=proxy(World.class,(n,a)->switch(n){case "isChunkLoaded"->true;case "getUID"->W;default->null;});
  var server=proxy(Server.class,(n,a)->switch(n){case "isPrimaryThread"->true;case "getCurrentTick"->tick.get();case "getWorld"->world;case "getScheduler"->scheduler;case "getLogger"->logger;case "getName","getVersion","getBukkitVersion"->"offline-fixture";default->null;});
  Bukkit.setServer(server);
  var plugin=proxy(Plugin.class,(n,a)->switch(n){case "isEnabled"->enabled.get();case "getLogger"->logger;default->null;});
  var driver=new GroundRadius62Driver[1];var liveCalls=new AtomicInteger();
  var h=proxy(GroundRadius62Driver.Host.class,(n,a)->{
    if(n.equals("live")){if(liveCalls.incrementAndGet()==1)driver[0].pulse();return true;}
    throw new AssertionError("state mutation with no native evidence: "+n);
  });
  var impl=new GroundRadius62Driver(plugin,nbt,h);driver[0]=impl;var a=ticket(0);var b=ticket(1);var c=ticket(2);String digest="a".repeat(64);
  ck(impl.submit(a,digest)&&impl.submit(b,digest,true)&&impl.submit(c,digest),"three prepared watches queued");
  impl.pulse();ck(a.operation().equals(field(impl,"running"))&&delayed.size()==1,"reentrant preflight coalesces: one read owner and one fallback scheduled");
  impl.endTick();ck(flush.size()==1&&a.operation().equals(field(impl,"running")),"real driver requests native evidence and hands the failed read to scheduler");
  impl.pulse();ck(flush.size()==1&&a.operation().equals(field(impl,"running")),"pending evidence blocks a second worker");
  flush.remove().run();ck(field(impl,"running")==null,"on-time failed callback releases read ownership only");
  delayed.remove().run();ck(flush.isEmpty(),"end-tick fallback cannot rerun consumed work");
  impl.pulse();ck(b.operation().equals(field(impl,"running"))&&delayed.size()==1,"slow recovery job gets actual delayed read");
  delayed.remove().run();ck(flush.size()==1,"slow recovery job requests native evidence");
  tick.addAndGet(201);impl.pulse();ck(impl.admissionBlocked()&&b.operation().equals(field(impl,"running")),"overdue completion retains worker and pauses admission");
  flush.remove().run();ck(!impl.admissionBlocked()&&field(impl,"running")==null,"late return retires worker, without source/target phase invocation");
  impl.pulse();ck(c.operation().equals(field(impl,"running")),"unrelated prepared watch makes progress once previous read retired");
  impl.endTick();ck(flush.size()==1,"third read reaches scheduler");enabled.set(false);flush.remove().run();
  ck(field(impl,"running")==null,"already queued callback retires ownership on shutdown; no phase mutations");
  impl.pulse();ck(field(impl,"running")==null&&flush.isEmpty(),"disabled service starts no native work");
  System.out.println("PASS actual candidate driver: "+checks+" assertions, failed native reads and real asynchronous callback scheduling seam; no writes");
 }
}

