package cn.bigblackdog.backpacks.integration;

import java.util.*;
import java.util.function.BooleanSupplier;
import org.bukkit.*;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.event.*;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.plugin.Plugin;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

/** No material cache or side journal. Rediscover operations from already-loaded block entities only. */
final class Recovery52 implements Listener,AutoCloseable {
    private record Key(UUID world,long pos){}
    private record Cell(UUID world,int x,int z){}
    private record Active(Expanded46.Reservation lock,int since,BooleanSupplier authorized){}
    private final LinkedHashSet<Cell> chunks=new LinkedHashSet<>();
    private final LinkedHashMap<Key,Integer> waiting=new LinkedHashMap<>();
    private final Map<Key,Active> active=new HashMap<>();
    private final Plugin plugin;
    private final Expanded46 api;
    private final Expanded46.Host host;
    private int pulse;
    private Chunk[] initial;
    private int index;
    private boolean started;
    private final Deque<UUID> initialWorlds=new ArrayDeque<>();
    Recovery52(Plugin plugin,Expanded46 api,Expanded46.Host host){
        this.plugin=plugin;this.api=api;this.host=host;
        plugin.getServer().getPluginManager().registerEvents(this,plugin);
    }
    @EventHandler public void load(ChunkLoadEvent event){
        if(enabled()&&api.scope().includes(event.getWorld().getUID())){
            var c=event.getChunk();chunks.add(new Cell(event.getWorld().getUID(),c.getX(),c.getZ()));
        }
    }
    private boolean enabled(){return api.collecting();}
    private void scan(Cell key){
        if(!(Bukkit.getWorld(key.world) instanceof CraftWorld w))return;
        var chunk=w.getHandle().getChunkSource().getChunkNow(key.x,key.z);
        if(chunk==null)return;
        for(var tile:chunk.getBlockEntities().values())
            if(tile instanceof ShulkerBoxBlockEntity box&&Capacity46.marked(box))
                waiting.putIfAbsent(new Key(key.world,box.getBlockPos().asLong()),pulse);
    }
    private void retire(Key key,Active a){
        if(active.remove(key,a)){a.lock.releaseLease();waiting.put(key,pulse+4);}
    }
    void submit(ShulkerBoxBlockEntity box,Collect46.Ticket t,Expanded46.Reservation lock,BooleanSupplier authorized){
        var key=new Key(t.world(),t.pos().asLong());
        var a=new Active(lock,pulse,authorized);
        if(active.putIfAbsent(key,a)!=null){lock.releaseLease();return;}
        waiting.remove(key);
        try{api.drive(box,t,lock,()->active.get(key)==a&&authorized.getAsBoolean());}
        catch(RuntimeException|LinkageError failed){retire(key,a);}
    }
    private void retry(Key key){
        if(!(Bukkit.getWorld(key.world) instanceof CraftWorld w))return;
        var pos=BlockPos.of(key.pos);
        var chunk=w.getHandle().getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if(chunk==null||!(chunk.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity box)
            ||!Capacity46.marked(box)||!api.capacity.pending(box))return;
        var t=api.collect.ticket(box);
        if(!api.scope().includes(key.world)||!t.world().equals(key.world)||!api.scope().acceptsIntent(api.collect.recordedMode(box,t)))return;
        var c=api.collect.context(box,t);
        waiting.put(key,pulse+12);
        if(!w.isChunkLoaded(t.cx(),t.cz()))return;
        var p=Bukkit.getPlayer(t.owner());if(p==null)return;
        var origin=new Location(w,c.x(),c.y(),c.z());
        var anchor=new Location(w,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5);
        var proof=api.proof(p,anchor,origin);
        if(proof==null||!Collect46.permitted(c,t,proof.domain()))return;
        var lock=host.resume(box,t,origin,p);if(lock==null)return;
        submit(box,t,lock,()->lock.getAsBoolean()&&proof.equals(api.proof(p,anchor,origin)));
    }
    void tick(){
        pulse++;
        for(var k:List.copyOf(active.keySet())){
            var a=active.get(k);
            try{if(!enabled()||pulse-a.since>20||!a.lock.getAsBoolean()||!a.authorized.getAsBoolean())retire(k,a);}
            catch(RuntimeException|LinkageError denied){retire(k,a);}
        }
        if(!enabled()){started=false;initial=null;initialWorlds.clear();index=0;return;}
        if(!started){
            initialWorlds.addAll(api.scope().worlds());started=true;
        }
        if((initial==null||index>=initial.length)&&!initialWorlds.isEmpty()){
            var w=Bukkit.getWorld(initialWorlds.removeFirst());
            initial=w==null?null:w.getLoadedChunks();index=0;
        }
        for(int n=0;n<2;n++){
            if(initial!=null&&index<initial.length){
                var c=initial[index];initial[index++]=null;
                scan(new Cell(c.getWorld().getUID(),c.getX(),c.getZ()));
            }else if(!chunks.isEmpty()){initial=null;scan(chunks.removeFirst());}
            else{initial=null;break;}
        }
        int count=Math.min(waiting.size(),8);
        while(count-->0&&active.size()<2){
            var e=waiting.pollFirstEntry();var k=e.getKey();
            if(active.containsKey(k))continue;
            if(pulse-e.getValue()<0){waiting.put(k,e.getValue());continue;}
            try{retry(k);}
            catch(RuntimeException|LinkageError invalid){
                if(waiting.containsKey(k))continue;
                plugin.getLogger().warning("Unverified or older collection record held at "+BlockPos.of(k.pos));
            }
        }
    }
    boolean available(){return active.size()<2;}
    @Override public void close(){
        HandlerList.unregisterAll(this);
        active.values().forEach(a->a.lock.releaseLease());
        active.clear();waiting.clear();chunks.clear();initialWorlds.clear();initial=null;
    }
}
