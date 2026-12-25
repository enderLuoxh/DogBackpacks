package cn.dogserver.warzone.compat;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

/** Scoped only to exact DogWarzone travel calls, not Bukkit-wide teleport interception. */
public final class BackpackTravel {
    static final String MOUNTED="cn.bigblackdog.backpacks.integration.MountedBackProjection";
    static final String MOUNTED_SHA="055abe315f2cdd9a90eb7954ac48fa441ffba197a82845ec7ae2516ff436af61";
    static final String VIEW_SHA="cddf5f1d4ce50b44508fed1b78c3beb16712909955071f1aad2363eb476818c0";
    private static Travel online;
    private BackpackTravel() {}

    public static CompletableFuture<Boolean> teleportAsync(Player p,Location target) {
        return requestAsync(p,target,prepare(p,target));
    }

    public static boolean teleport(Player p,Location target,TeleportCause cause) {
        return requestSync(p,target,cause,prepare(p,target));
    }

    static CompletableFuture<Boolean> requestAsync(Player p,Location target,Lease lease) {
        try {
            var original=p.teleportAsync(target);
            if(lease!=null) original.whenComplete((result,failure)->lease.close());
            return original; // identity, value, cancellation and exceptions stay native
        } catch(RuntimeException | Error failure) {
            if(lease!=null) lease.close();
            throw failure;
        }
    }

    static boolean requestSync(Player p,Location target,TeleportCause cause,Lease lease) {
        try { return p.teleport(target,cause); }
        finally { if(lease!=null) lease.close(); }
    }

    private static Lease prepare(Player p,Location target) {
        try {
            if(!Bukkit.isPrimaryThread() || !crossWorld(p,target)) return null;
            var manager=Bukkit.getPluginManager();
            var warzone=manager.getPlugin("DogWarzone");
            var backpacks=manager.getPlugin("DogBackpacks");
            if(warzone==null || !warzone.isEnabled()
                    || !"2.2.9".equals(warzone.getPluginMeta().getVersion())
                    || warzone.getClass().getClassLoader()!=BackpackTravel.class.getClassLoader()
                    || backpacks==null || !backpacks.isEnabled()) return null;
            var projection=find(backpacks);
            if(projection==null) return null;
            if(online==null) {
                var bridge=new Travel(warzone);
                manager.registerEvents(bridge,warzone);
                online=bridge;
            }
            if(online.plugin!=warzone) return null;
            return online.begin(p,target,projection);
        } catch(RuntimeException|LinkageError ignored) {
            // Absence/change of an optional projection must not prevent native travel.
            return null;
        }
    }

    static boolean crossWorld(Player p,Location to) {
        if(p==null||to==null) return false;
        var world=to.getWorld();
        return world!=null && p.getWorld()!=world;
    }

    static Projection find(Plugin backpacks) {
        Object owner=null;
        for(var handler:HandlerList.getRegisteredListeners(backpacks)) {
            var candidate=handler.getListener();
            var type=candidate.getClass();
            if(!type.getName().equals(MOUNTED) || type.getClassLoader()!=backpacks.getClass().getClassLoader()) continue;
            if(owner!=null && owner!=candidate) return null;
            owner=candidate;
        }
        if(owner==null) return null;
        var reflector=INSPECTION.get(owner.getClass());
        return reflector==null?null:reflector.bind(owner);
    }

    interface Projection {
        ItemDisplay display(Player player) throws ReflectiveOperationException;
        void remove(Player player) throws ReflectiveOperationException;
    }

    private static final ClassValue<Inspector> INSPECTION=new ClassValue<>() {
        @Override protected Inspector computeValue(Class<?> type) {
            try {
                if(!type.getName().equals(MOUNTED)||!MOUNTED_SHA.equals(sha(type))) return null;
                var v=Class.forName(MOUNTED+"$View",false,type.getClassLoader());
                if(!VIEW_SHA.equals(sha(v))) return null;
                var views=type.getDeclaredField("views");
                var display=v.getDeclaredField("display");
                var wearer=v.getDeclaredField("wearer");
                var remove=type.getDeclaredMethod("remove",UUID.class);
                if(views.getType()!=Map.class || display.getType()!=ItemDisplay.class || wearer.getType()!=Player.class
                        ||remove.getReturnType()!=void.class || !views.trySetAccessible() || !display.trySetAccessible()
                        || !wearer.trySetAccessible() || !remove.trySetAccessible()) return null;
                return new Inspector(views,display,wearer,remove);
            }catch(ReflectiveOperationException|IOException|java.security.GeneralSecurityException|RuntimeException|LinkageError ignored){
                return null;
            }
        }
    };

    static String sha(Class<?> type) throws IOException,java.security.GeneralSecurityException {
        try(var in=type.getResourceAsStream("/"+type.getName().replace('.','/')+".class")) {
            if(in==null)throw new IOException("Missing class");
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(in.readAllBytes()));
        }
    }

    private record Inspector(Field views,Field display,Field wearer,Method remove) {
        Projection bind(Object owner) {
            return new Projection() {
                public ItemDisplay display(Player p)throws ReflectiveOperationException {
                    var entry=((Map<?,?>)views.get(owner)).get(p.getUniqueId());
                    return entry!=null&&wearer.get(entry)==p?(ItemDisplay)display.get(entry):null;
                }
                public void remove(Player p)throws ReflectiveOperationException {
                    remove.invoke(owner,p.getUniqueId());
                }
            };
        }
    }

    static final class Travel implements Listener {
        private final Plugin plugin;
        // Map locks protect only small bookkeeping, never Bukkit access. Completion can happen off-main.
        private final IdentityHashMap<Player,Pending> pending=new IdentityHashMap<>();
        Travel(Plugin plugin){this.plugin=plugin;}

        Lease begin(Player player,Location target,Projection projection) {
            if(projection==null||!crossWorld(player,target)) return null;
            var entry=retain(player,projection);
            var lease=new Lease(this,player,entry);
            try {
                var display=entry.projection.display(player);
                if(display!=null&&display.isValid()&&display.getVehicle()==player) {
                    var riders=player.getPassengers();
                    if(riders.size()==1&&riders.getFirst()==display&&display.getPassengers().isEmpty()) entry.projection.remove(player);
                }
            }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored) {
                lease.close();return null;
            }
            return lease;
        }

        private synchronized Pending retain(Player player,Projection projection) {
            var entry=pending.get(player);
            if(entry==null){entry=new Pending(projection);pending.put(player,entry);}
            entry.count++;
            return entry;
        }

        private synchronized Pending get(Player player){return pending.get(player);}
        private synchronized void release(Player player,Pending entry) {
            if(pending.get(player)==entry && --entry.count==0) pending.remove(player);
        }
        private synchronized void clear(){pending.clear();}
        private synchronized void clear(Player player){pending.remove(player);}

        @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
        public void mount(EntityMountEvent event) {
            if(event.getMount() instanceof Player wearer && forbidMount(wearer,event.getEntity())) event.setCancelled(true);
        }
        boolean forbidMount(Player p,Entity passenger) {
            if(!(passenger instanceof ItemDisplay))return false;
            var entry=get(p);
            if(entry==null)return false;
            try{return entry.projection.display(p)==passenger;}
            catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){return false;}
        }
        @EventHandler public void quit(PlayerQuitEvent event){clear(event.getPlayer());}
        @EventHandler public void disable(PluginDisableEvent event){
            if(event.getPlugin()==plugin){clear();if(online==this)online=null;}
        }
    }

    static final class Pending {
        final Projection projection;
        int count;
        Pending(Projection projection){this.projection=projection;}
    }
    static final class Lease implements AutoCloseable {
        private final Travel bridge;private final Player player;private final Pending entry;
        private final java.util.concurrent.atomic.AtomicBoolean active=new java.util.concurrent.atomic.AtomicBoolean(true);
        Lease(Travel bridge,Player player,Pending entry){this.bridge=bridge;this.player=player;this.entry=entry;}
        @Override public void close(){if(active.getAndSet(false)) bridge.release(player,entry);}
    }
}
