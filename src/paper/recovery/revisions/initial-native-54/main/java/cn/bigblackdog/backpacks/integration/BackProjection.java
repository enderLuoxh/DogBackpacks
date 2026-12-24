package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;

import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** One inert ITEM_DISPLAY, shared by Java and the CE Geyser translator. */
final class BackProjection implements Listener {
    private record Visual(ItemDisplay display,UUID instance,MenuRules.Tier tier,NmsMenuData.Tint tint,Audience audience){}
    private static final class Seen {
        long pass;
        Seen(long pass){this.pass=pass;}
    }
    /** Retains only actually shown viewers. No transient sets, and live visibility is rechecked each pulse. */
    private static final class Audience {
        final Map<UUID,Seen> shown=new HashMap<>();
        final List<UUID> revoked=new ArrayList<>();
        long pass;
        void refresh(Plugin plugin,ItemDisplay display,Player owner,Collection<? extends Player> nearby){
            long now=++pass;
            UUID wearer=owner.getUniqueId();
            allow(plugin,display,owner,wearer,now);
            for(Player viewer:nearby){
                UUID id=viewer.getUniqueId();
                if(id.equals(wearer)) continue;
                Seen known=shown.get(id);
                if(known!=null && known.pass==now) continue;
                if(viewer.canSee(owner)) allow(plugin,display,viewer,id,now);
            }
            // Do not hold a map iterator across Bukkit visibility callbacks (e.g. a synchronous quit).
            revoked.clear();
            for(var it=shown.entrySet().iterator();it.hasNext();){
                var old=it.next();
                if(old.getValue().pass==now) continue;
                revoked.add(old.getKey());
                it.remove();
            }
            try {
                for(UUID id:revoked){
                    Player viewer=Bukkit.getPlayer(id);
                    if(viewer!=null)viewer.hideEntity(plugin,display);
                }
            } finally {revoked.clear();}
        }
        void allow(Plugin plugin,ItemDisplay display,Player viewer,UUID id,long now){
            Seen old=shown.get(id);
            if(old==null){shown.put(id,new Seen(now));viewer.showEntity(plugin,display);}
            else old.pass=now;
        }
        void forget(UUID id){shown.remove(id);}
    }
    private final Map<UUID,Visual> shown=new HashMap<>();
    private final Plugin plugin;
    private final BackpackEngine engine;
    private final CarriedWear carriedWear;
    private BukkitTask task;

    BackProjection(Plugin plugin,BackpackEngine engine){this(plugin,engine,null);}
    BackProjection(Plugin plugin,BackpackEngine engine,CarriedWear carriedWear){
        this.plugin=plugin;this.engine=engine;this.carriedWear=carriedWear;
    }
    void start(){
        Bukkit.getPluginManager().registerEvents(this,plugin);
        task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,2,2);
    }
    static Location anchor(Location feet,float yaw,boolean crouch){
        return ModelProjection.back(feet,yaw,crouch);
    }
    private void tick(){
        var online=Bukkit.getOnlinePlayers();
        boolean otherViewers=online.size()>1;
        for(Player p:online){
            try{update(p,otherViewers);}catch(RuntimeException|LinkageError invalid){clear(p.getUniqueId());}
        }
        for(UUID id:List.copyOf(shown.keySet()))if(Bukkit.getPlayer(id)==null)clear(id);
    }
    private void update(Player p,boolean otherViewers){
        UUID id=p.getUniqueId();
        // Invisibility and pose suppress drawing, not validation of the carried slot/scope.
        var selected=carriedWear==null?null:carriedWear.current(p);
        var chest=p.getInventory().getChestplate();
        boolean hasChestMeta=chest!=null&&chest.hasItemMeta();
        if((!hasChestMeta&&selected==null)||!p.hasPermission("dogbackpacks.integration.use")
                ||!CarriedWear.wearableMode(p.getGameMode())||p.isDead()||p.isInvisible()||p.isGliding()
                ||p.isSwimming()||p.isRiptiding()||p.isSleeping()||p.isInsideVehicle()||p.hasMetadata("vanished")){
            clear(id);return;
        }
        var legacy=hasChestMeta?NmsMenuData.projectionHeader(CraftItemStack.asNMSCopy(chest)):null;
        var bag=legacy==null?selected:legacy;
        if(bag==null||!engine.permitsPassive(bag.instance())){clear(id);return;}
        var tier=bag.profile().tier();
        var at=anchor(p.getLocation(),p.getBodyYaw(),p.isSneaking());
        if(!p.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4)){clear(id);return;}
        Visual v=shown.get(id);
        if(v==null||v.tier()!=tier||!bag.tint().equals(v.tint())||!bag.instance().equals(v.instance())||!v.display().isValid()
                ||v.display().getWorld()!=p.getWorld()){
            clear(id);
            var display=ModelProjection.spawn(at,tier,true,2,ModelProjection.WORN_SCALE,bag.tint());
            if(display==null)return;
            v=new Visual(display,bag.instance(),tier,bag.tint(),new Audience());shown.put(id,v);
        }else if(!v.display().getLocation().equals(at)&&!v.display().teleport(at)){clear(id);return;}
        // The owner is always considered separately. With nobody else online the Paper box query cannot
        // discover any additional viewer; otherwise use the original radius and revocation cadence.
        Collection<? extends Player> nearby=otherViewers?p.getWorld().getNearbyPlayers(at,48):List.of();
        v.audience().refresh(plugin,v.display(),p,nearby);
    }
    private void clear(UUID id){
        var old=shown.remove(id);
        if(old!=null)old.display().remove();
    }
    @EventHandler public void quit(PlayerQuitEvent event){
        UUID id=event.getPlayer().getUniqueId();clear(id);
        for(var v:shown.values())v.audience().forget(id);
    }
    @EventHandler public void world(PlayerChangedWorldEvent event){clear(event.getPlayer().getUniqueId());}
    @EventHandler public void death(EntityDeathEvent event){
        if(event.getEntity() instanceof Player p)clear(p.getUniqueId());
    }
    void close(){
        if(task!=null)task.cancel();
        HandlerList.unregisterAll(this);
        for(UUID id:List.copyOf(shown.keySet()))clear(id);
    }
}
