package cn.bigblackdog.backpacks.integration;
import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.entity.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

final class SupportBlast157Checks {
    static <T> T proxy(Class<T> type, Map<String,Object> values){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},
            (p,m,a)->{if(values.containsKey(m.getName()))return values.get(m.getName());
                if(m.getName().equals("equals"))return p==a[0]; if(m.getReturnType()==boolean.class)return false;if(m.getReturnType()==int.class)return 0;
                return null;}));
    }
    static EntityExplodeEvent event(Entity entity,World world,List<Block> blocks,ExplosionResult result,float yield){
        return new EntityExplodeEvent(entity,new Location(world,7,5,7),new ArrayList<>(blocks),yield,result);
    }
    static int n;
    static void check(boolean v){if(!v)throw new AssertionError("test "+n);n++;}
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var world=proxy(World.class,Map.of("getUID",UUID.randomUUID()));
        var carrier=proxy(Block.class,Map.of("getY",64,"getWorld",world));
        var support=proxy(Block.class,Map.of("getY",63,"getWorld",world,"getRelative",carrier));
        var normal=proxy(Block.class,Map.of("getY",66,"getWorld",world));
        var actor=proxy(Player.class,Map.of("isOnline",true,"getUniqueId",UUID.randomUUID(),"getWorld",world));
        var tnt=proxy(TNTPrimed.class,Map.of("getSource",actor,"getUniqueId",UUID.randomUUID(),"getWorld",world));
        var orphan=proxy(TNTPrimed.class,Map.of("getUniqueId",UUID.randomUUID(),"getWorld",world));
        var ev=event(tnt,world,List.of(support,normal),ExplosionResult.DESTROY,1);
        List<BlockBreakEvent> seen=new ArrayList<>();
        var dir=java.nio.file.Files.createTempDirectory("blast158-check");
        var journal=new SupportDrop63(dir);var raw=new byte[]{4,8,12};
        var site=new OriginalGroundBody56.Site(world.getUID(),new net.minecraft.core.BlockPos(0,64,0));
        var row=journal.begin(site,UUID.randomUUID(),actor.getUniqueId(),raw);
        var task=proxy(org.bukkit.scheduler.BukkitTask.class,Map.of());
        var noOp=event(tnt,world,List.of(support,normal),ExplosionResult.DESTROY,1);
        SupportBlast157.handle(noOp,b->b==support||b==carrier,b->b==carrier,t->{});
        check(noOp.blockList().equals(List.of(normal))&&!noOp.isCancelled()&&noOp.getYield()==1);
        for (int invalid=0;invalid<3;invalid++) {
            int scenario=invalid;
            var unproved=event(tnt,world,List.of(support,normal),ExplosionResult.DESTROY,1);
            SupportBlast157.handle(unproved,b->b==support||b==carrier,b->b==carrier,t ->
                SupportBlast157.noteStaged(t,scenario==0?null:task,journal,row,
                    scenario==1?Set.of():Set.of(site),scenario==2?new byte[]{1}:raw));
            check(unproved.blockList().equals(List.of(normal)));
        }
        var many=new ArrayList<Block>();
        for(int i=0;i<128;i++)many.add(proxy(Block.class,Map.of("getX",i+10,"getY",66,"getWorld",world)));
        var large=event(tnt,world,many,ExplosionResult.DESTROY,1);
        var visited=new java.util.concurrent.atomic.AtomicInteger();
        SupportBlast157.handle(large,b->{visited.incrementAndGet();return false;},b->false,t->{throw new AssertionError();});
        check(large.blockList().size()==128&&visited.get()<=256);
        // True Paper event type, real persisted STAGED row and actual archived SupportDrop63 methods.
        SupportBlast157.handle(ev,b->b==support||b==carrier,b->b==carrier,t->{seen.add(t);SupportBlast157.noteStaged(t,task,journal,row,Set.of(site),raw);});
        check(ev.blockList().contains(support)&&ev.blockList().contains(normal)&&seen.size()==1);
        var view=seen.getFirst();
        check(view.getPlayer()==actor&&view.getBlock()==support&&SupportDrop63.gate(view,true,()->true,()->true,()->true));
        check(SupportDrop63.inspect(view,true,false)==SupportDrop63.FinalBreak.COMMIT);
        try{view.callEvent();throw new AssertionError("private event dispatched");}catch(UnsupportedOperationException expected){n++;}
        try{view.getHandlers();throw new AssertionError("private handler list exposed");}catch(UnsupportedOperationException expected){n++;}
        ev.setCancelled(true);check(SupportDrop63.inspect(view,true,false)==SupportDrop63.FinalBreak.KEEP_STAGED);
        check(new SupportDrop63(dir).match(site,raw).phase()==SupportDrop63.Phase.STAGED);
        check(SupportDrop63.inspect(view,true,true)==SupportDrop63.FinalBreak.RESTORE);
        ev.setCancelled(false);ev.blockList().remove(support);
        check(SupportDrop63.inspect(view,true,false)==SupportDrop63.FinalBreak.KEEP_STAGED);
        ev.blockList().add(support);ev.setYield(0);
        check(SupportDrop63.inspect(view,true,false)==SupportDrop63.FinalBreak.KEEP_STAGED);
        var denied=event(tnt,world,List.of(support,normal),ExplosionResult.DESTROY,1);
        SupportBlast157.handle(denied,b->b==support||b==carrier,b->b==carrier,t->t.setCancelled(true));
        check(!denied.isCancelled()&&denied.blockList().equals(List.of(normal)));
        var dual=event(tnt,world,List.of(support,carrier,support,normal),ExplosionResult.DESTROY,1);
        var dualViews=new ArrayList<BlockBreakEvent>();
        SupportBlast157.handle(dual,b->b==support||b==carrier,b->b==carrier,t->{
            dualViews.add(t); SupportBlast157.noteStaged(t,task,journal,row,Set.of(site),raw);
        });
        check(dualViews.size()==1&&dual.blockList().contains(support)&&!dual.blockList().contains(carrier)&&dual.blockList().contains(normal));
        dual.blockList().removeIf(b->b==support);
        check(SupportDrop63.inspect(dualViews.getFirst(),true,false)==SupportDrop63.FinalBreak.KEEP_STAGED);
        check(SupportDrop63.inspect(dualViews.getFirst(),true,true)==SupportDrop63.FinalBreak.RESTORE);
        var outer=event(tnt,world,List.of(support,carrier,normal),ExplosionResult.DESTROY,1);
        var inner=event(tnt,world,List.of(support,carrier,normal),ExplosionResult.DESTROY,1);
        SupportBlast157.handle(outer,b->b==support||b==carrier,b->b==carrier,t->{
            SupportBlast157.noteStaged(t,task,journal,row,Set.of(site),raw);
            SupportBlast157.handle(inner,b->b==support||b==carrier,b->b==carrier,attempt->{
                check(journal.hasSite(site)&&journal.match(site,raw)==row);
                attempt.setCancelled(true); // native supportFenced uses this exact positive row
            });
        });
        check(outer.blockList().contains(support)&&!outer.blockList().contains(carrier));
        check(inner.blockList().equals(List.of(normal))&&!inner.isCancelled());
        var dualDenied=event(tnt,world,List.of(support,carrier,normal),ExplosionResult.DESTROY,1);
        SupportBlast157.handle(dualDenied,b->b==support||b==carrier,b->b==carrier,t->t.setCancelled(true));
        check(dualDenied.blockList().equals(List.of(normal))&&!dualDenied.isCancelled()&&dualDenied.getYield()==1);
        for(var guarded:List.of(event(tnt,world,List.of(carrier,normal),ExplosionResult.DESTROY,1),
             event(orphan,world,List.of(support,normal),ExplosionResult.DESTROY,1),
             event(tnt,world,List.of(support,normal),ExplosionResult.TRIGGER_BLOCK,1))){
            SupportBlast157.handle(guarded,b->b==support||b==carrier,b->b==carrier,t->{throw new AssertionError("unexpected custody");});
            check(guarded.blockList().equals(List.of(normal)));
        }
        // Instantiate an inert shell solely to verify the real transformed host overload and private lambda
        // linkage. No World/Level is started, no native protection or transaction path invoked here.
        var field=sun.misc.Unsafe.class.getDeclaredField("theUnsafe");field.setAccessible(true);
        var unsafe=(sun.misc.Unsafe)field.get(null);
        var host=(OriginalGroundEvents56)unsafe.allocateInstance(OriginalGroundEvents56.class);
        var empty=event(tnt,world,List.of(),ExplosionResult.DESTROY,1);
        host.explosion(empty);check(empty.blockList().isEmpty()&&!empty.isCancelled());
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, java.nio.charset.StandardCharsets.UTF_8).println("SUPPORT_BLAST157_EVENTS checks="+n);
    }
}
