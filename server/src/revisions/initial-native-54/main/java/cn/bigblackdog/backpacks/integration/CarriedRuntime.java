package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import cn.bigblackdog.backpacks.upgrades.PaperMagnet;
import java.util.Objects;
import java.util.UUID;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** Runtime wiring for carried modules only. No item, world, or chunk mutations outside approved operations. */
final class CarriedRuntime implements AutoCloseable {
    private final Plugin plugin;
    private final BackpackEngine engine;
    private final boolean magnetEnabled,pickupEnabled,installation;
    private final Set<String> worlds;
    private final PaperMagnet magnet;
    private BukkitTask pulse;
    private ArmorFusion fusion;
    private FusionPassiveAccess.MagnetProof activePulse;
    void enableArmorFusion(ArmorFusion codec){fusion=Objects.requireNonNull(codec);}
    CarriedRuntime(Plugin plugin,BackpackEngine engine,boolean magnetEnabled,boolean pickupEnabled,
                   boolean installation,Set<String> explicitWorlds) {
        this.plugin=Objects.requireNonNull(plugin);this.engine=Objects.requireNonNull(engine);
        this.magnetEnabled=magnetEnabled;this.pickupEnabled=pickupEnabled;this.installation=installation;
        this.worlds=Set.copyOf(explicitWorlds);
        magnet=new PaperMagnet(new PaperMagnet.Rights(){
            public boolean enabled(Player p){return active(p,CarriedModules.Kind.MAGNET)&&scope(p,p.getLocation(),CarriedModules.Kind.MAGNET)!=null;}
            public String claimAt(Player p,Location loc){
                Scope at=scope(p,loc,CarriedModules.Kind.MAGNET);
                return at==null?null:at.domain().world()+":"+at.domain().generation()+":"+at.domain().claim();
            }
            public boolean eligible(Player p,Item i,Location loc){
                // PaperMagnet separately checks vanilla owner, pickup delay and wall collision.
                return active(p,CarriedModules.Kind.MAGNET)&&scope(p,loc,CarriedModules.Kind.MAGNET)!=null
                        &&engine.acceptable(CraftItemStack.asNMSCopy(i.getItemStack()));
            }
        });
    }
    void start() {
        if(!magnetEnabled||worlds.isEmpty()||pulse!=null)return;
        Bukkit.getPluginManager().registerEvents(magnet,plugin);
        pulse=Bukkit.getScheduler().runTaskTimer(plugin,()->{
            if(provider()==null)return; // No entity scans without an explicit protection owner.
            for(Player p:Bukkit.getOnlinePlayers()) {
                if(!worlds.contains(p.getWorld().getName())||!p.hasPermission(CarriedModules.Kind.MAGNET.permission)||!canUse(p))continue;
                try{
                    if(fusion!=null){activePulse=FusionPassiveAccess.magnet(engine,p.getUniqueId(),new BackpackService.BukkitStorage(p),fusion,()->p.getInventory().getSize());if(activePulse==null)continue;}
                    magnet.pulse(p);
                }catch(RuntimeException|LinkageError invalid){/* A bad carrier never grants a magnet. */}finally{activePulse=null;}
            }
        },8L,8L);
    }
    public void close() {
        if(pulse!=null){pulse.cancel();pulse=null;}
        org.bukkit.event.HandlerList.unregisterAll(magnet);
    }
    boolean canInstall(Player p){return installation&&canModify(p);} boolean canModify(Player p){return canUse(p)&&(scope(p,p.getLocation(),CarriedModules.Kind.MAGNET)!=null||scope(p,p.getLocation(),CarriedModules.Kind.PICKUP)!=null);}
    boolean active(Player p,CarriedModules.Kind kind){
        try{
            if(!canUse(p)||!p.hasPermission(kind.permission)||!(kind==CarriedModules.Kind.MAGNET?magnetEnabled:pickupEnabled))return false;
            if(kind==CarriedModules.Kind.PICKUP)
                return worlds.contains(p.getWorld().getName())&&provider()!=null; // Selection is repeated at capture and commit.
            if(fusion!=null){
                if(activePulse!=null)return activePulse.still(p.getUniqueId());
                return FusionPassiveAccess.magnet(engine,p.getUniqueId(),new BackpackService.BukkitStorage(p),fusion,()->p.getInventory().getSize())!=null;
            }
            var hand=p.getInventory().getItemInMainHand();
            if(hand.isEmpty()||hand.getAmount()!=1||!hand.hasItemMeta())return false;
            var root=CraftItemStack.asNMSCopy(hand);
            if(!NmsMenuData.mightBeBackpack(root))return false;
            var bag=NmsMenuData.read(root);
            return engine.permitsPassive(bag.instance())
                    &&CarriedModules.isOn(CarriedModules.read(root,bag.profile().tier().modules),kind);
        }catch(RuntimeException|LinkageError unknown){return false;}
    }
    BackpackEngine.Storage pickupStorage(Player p){
        var real=new BackpackService.BukkitStorage(p);
        return fusion==null?NativePickupAdapter.carried(engine,p.getUniqueId(),real):FusionPassiveAccess.pickup(engine,p.getUniqueId(),real,fusion,()->p.getInventory().getSize());
    }
    private static boolean canUse(Player p){
        return Bukkit.isPrimaryThread()&&p!=null&&p.isOnline()&&!p.isDead()&&(p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.CREATIVE)
                &&p.hasPermission("dogbackpacks.integration.use");
    }
    private static CarriedProtectionDomain provider(){
        var all=Bukkit.getServicesManager().getRegistrations(CarriedProtectionDomain.class);
        if(all.size()!=1)return null;
        var one=all.iterator().next();
        return one.getPlugin().isEnabled()?one.getProvider():null;
    }
    // Identity is used for provider continuity. Region generations never silently default.
    private record Scope(CarriedProtectionDomain authority,CarriedProtectionDomain.Domain domain){
        @Override public boolean equals(Object other) {return other instanceof Scope s&&authority==s.authority&&domain.equals(s.domain);}
        @Override public int hashCode(){return System.identityHashCode(authority)^domain.hashCode();}
    }
    Object pickupProof(Player p,Location point){
        return active(p,CarriedModules.Kind.PICKUP)?scope(p,point,CarriedModules.Kind.PICKUP):null;
    }
    boolean canCraftOwnedPickup(Player p,CarriedProtectionDomain pilot){
        try{
            if(!installation||!pickupEnabled||pilot==null||p==null
                    ||!p.hasPermission(CarriedModules.Kind.PICKUP.permission))return false;
            var proof=scope(p,p.getLocation(),CarriedModules.Kind.PICKUP);
            return proof!=null&&proof.authority()==pilot;
        }catch(RuntimeException|LinkageError unknown){return false;}
    }
    boolean canEnable(Player p,CarriedModules.Kind kind){
        return p!=null&&p.hasPermission(kind.permission)&&(kind==CarriedModules.Kind.MAGNET?magnetEnabled:pickupEnabled)
                &&scope(p,p.getLocation(),kind)!=null;
    }
    private Scope scope(Player p,Location point,CarriedModules.Kind kind){
        try{
            if(!canUse(p)||(kind==CarriedModules.Kind.MAGNET&&p.getGameMode()!=GameMode.SURVIVAL)||point==null||point.getWorld()==null||!p.getWorld().equals(point.getWorld())
                    ||!worlds.contains(p.getWorld().getName())||!loaded(point))return null;
            Location actor=p.getLocation();if(!loaded(actor))return null;
            var bound=provider();if(bound==null)return null;
            var a=bound.at(p,actor.clone());var b=bound.at(p,point.clone());
            if(a==null||!a.world().equals(p.getWorld().getUID())
                    ||!CarriedProtectionDomain.same(a,b,kind==CarriedModules.Kind.MAGNET))return null;
            return new Scope(bound,a);
        }catch(RuntimeException|LinkageError unknown){return null;}
    }
    private static boolean loaded(Location p){return p.getWorld().isChunkLoaded(p.getBlockX()>>4,p.getBlockZ()>>4);}
}
