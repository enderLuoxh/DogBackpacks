package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.bukkit.*;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Detached experiment: a real passenger of the wearer, never an absolute-position follower.
 * The caller supplies the existing verifier/codec instance: return null for an ordinary chestplate.
 * Does not inspect a private key, change armor, paint a fake equipment slot, or force-ride another entity.
 */
final class MountedBackProjection implements Listener,AutoCloseable {
    interface Seat {Vector3f offset(Player p,ItemDisplay d);}
    interface Header {NmsMenuData.BagHeader read(Player p);default void forget(UUID id){} default void close(){}}
    private static final int RETRY_PERIOD=40; // two-second cool-down after a rejected or conflicting mount
    private final Plugin plugin;private final BackpackEngine engine;private final Header headers;private final Seat seat;
    private final boolean showToWearer;private final java.util.function.Predicate<Player> allowedHere;
    private final Map<UUID,View> views=new HashMap<>();private final Map<UUID,Long> retry=new HashMap<>();
    private BukkitTask task;private long tick;
    MountedBackProjection(Plugin plugin,BackpackEngine engine,Function<ItemStack,ItemStack> verifiedBag,boolean showToWearer){
        this(plugin,engine,verifiedBag,showToWearer,p->true);
    }
    MountedBackProjection(Plugin plugin,BackpackEngine engine,Function<ItemStack,ItemStack> verifiedBag,boolean showToWearer,java.util.function.Predicate<Player> allowedHere){
        this(plugin,engine,new ChestHeaders(verifiedBag),MountedBackProjection::actualSeat,showToWearer,allowedHere);
    }
    MountedBackProjection(Plugin plugin,BackpackEngine engine,Header headers,Seat seat,boolean self){
        this(plugin,engine,headers,seat,self,p->true);
    }
    MountedBackProjection(Plugin plugin,BackpackEngine engine,Header headers,Seat seat,boolean self,java.util.function.Predicate<Player> allowedHere){
        this.allowedHere=Objects.requireNonNull(allowedHere);
        this.plugin=Objects.requireNonNull(plugin);this.engine=Objects.requireNonNull(engine);this.headers=Objects.requireNonNull(headers);this.seat=Objects.requireNonNull(seat);this.showToWearer=self;
    }
    static final class ChestHeaders implements Header {
        private record Entry(Item item,int count,DataComponentPatch patch,NmsMenuData.BagHeader header){}
        private final Map<UUID,Entry> cache=new HashMap<>();
        private final Function<ItemStack,ItemStack> unwrap;
        ChestHeaders(Function<ItemStack,ItemStack> unwrap){this.unwrap=Objects.requireNonNull(unwrap);}
        public NmsMenuData.BagHeader read(Player p){
            return read(p.getUniqueId(),((CraftPlayer)p).getHandle().getItemBySlot(EquipmentSlot.CHEST));
        }
        NmsMenuData.BagHeader read(UUID id,ItemStack chest){
            // Read a COW snapshot of the component map, not a copy of a full bag for every movement update.
            if(chest==null||chest.isEmpty()||chest.getCount()!=1||!chest.has(DataComponents.CUSTOM_DATA)){cache.remove(id);return null;}
            var patch=chest.getComponentsPatch();var old=cache.get(id);
            if(old!=null&&old.item==chest.getItem()&&old.count==chest.getCount()&&old.patch.equals(patch))return old.header;
            NmsMenuData.BagHeader h=null;
            try{var inner=unwrap.apply(chest);if(inner!=null)h=NmsMenuData.projectionHeader(inner);}catch(IllegalArgumentException|IllegalStateException invalid){/* visual only, hide */}
            cache.put(id,new Entry(chest.getItem(),chest.getCount(),patch,h));return h;
        }
        public void forget(UUID id){cache.remove(id);} public void close(){cache.clear();}
    }
    static final class View {
        final Player wearer;final Turn turn=new Turn();final Location samplePosition=new Location(null,0,0,0);final ItemDisplay display;final UUID instance;final MenuRules.Tier tier;final NmsMenuData.Tint tint;
        final Set<UUID> visible=new HashSet<>();final Set<UUID> desired=new HashSet<>();
        float yaw=Float.NaN;boolean crouch;org.bukkit.entity.Pose pose=null;float height=Float.NaN;
        View(Player wearer,ItemDisplay d,NmsMenuData.BagHeader h){this.wearer=wearer;display=d;instance=h.instance();tier=h.profile().tier();tint=h.tint();}
        boolean same(NmsMenuData.BagHeader b){return instance.equals(b.instance())&&tier==b.profile().tier()&&tint.equals(b.tint());}
    }
    static Vector3f actualSeat(Player p,ItemDisplay d){
        var wearer=((CraftPlayer)p).getHandle();var passenger=((CraftEntity)d).getHandle();
        var r=wearer.getPassengerRidingPosition(passenger).subtract(passenger.getVehicleAttachmentPoint(wearer)).subtract(wearer.position());
        return new Vector3f((float)r.x(),(float)r.y(),(float)r.z());
    }
    static Transformation pose(float yaw,boolean crouch,Vector3f seat) {
        float rad=(float)Math.toRadians(yaw),back=(float)ModelProjection.BACK_OFFSET;
        var local=new Vector3f(back*(float)Math.sin(rad)-seat.x,(crouch?1.025f:1.235f)-seat.y,-back*(float)Math.cos(rad)-seat.z);
        return new Transformation(local,new Quaternionf().rotationY((float)-Math.toRadians(yaw+180f)),new Vector3f(ModelProjection.WORN_SCALE),new Quaternionf());
    }
    void start(){
        if(task!=null)throw new IllegalStateException("already enabled");
        Bukkit.getPluginManager().registerEvents(this,plugin);task=Bukkit.getScheduler().runTaskTimer(plugin,this::pulse,2,2);
    }
    void pulse(){
        tick+=2;var online=Bukkit.getOnlinePlayers();boolean crowd=online.size()>1;
        for(Player p:online){try{update(p,crowd);}catch(RuntimeException|LinkageError invalid){remove(p.getUniqueId());cooldown(p.getUniqueId());}}
    }
    private void update(Player p,boolean crowd){
        var id=p.getUniqueId();if(!p.hasPermission("dogbackpacks.integration.use")||!CarriedWear.wearableMode(p.getGameMode())||p.isDead()||p.isInvisible()||p.isGliding()||p.isSwimming()
            ||p.isRiptiding()||p.isSleeping()||p.isInsideVehicle()||p.hasMetadata("vanished")){remove(id);headers.forget(id);return;}
        Long limit=retry.get(id);if(limit!=null){if(tick<limit)return;retry.remove(id);}
        var h=headers.read(p);if(h==null||!engine.permitsPassive(h.instance())||!allowedHere.test(p)){remove(id);return;}
        var v=views.get(id);var pax=p.getPassengers();
        if(v!=null&&(!v.display.isValid()||v.display.getVehicle()!=p||!pax.contains(v.display))){remove(id);cooldown(id);return;}
        if(pax.size()>(v==null?0:1)){remove(id);cooldown(id);return;} // never remove other passengers
        if(v!=null&&(!v.same(h)||v.display.getWorld()!=p.getWorld())){remove(id);v=null;}
        var at=p.getLocation();
        if(!p.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4)){remove(id);return;}
        if(v==null){
            var spawn=at.clone();spawn.setYaw(0f);spawn.setPitch(0f);
            var d=ModelProjection.spawn(spawn,h.profile().tier(),true,0,ModelProjection.WORN_SCALE,h.tint());
            if(d==null){cooldown(id);return;}
            v=new View(p,d,h);views.put(id,v); // tracked before adding so exception cleanup also removes it
            if(!p.addPassenger(d)||d.getVehicle()!=p){remove(id);cooldown(id);return;}
        }
        // Spawn with initial pose before exposing the display. Later samples run at tick end, only for active wearers.
        if(!Float.isFinite(v.yaw))sample(v);
        var need=v.desired;need.clear();if(showToWearer)need.add(id);
        if(crowd)for(var viewer:p.getWorld().getNearbyPlayers(at,48))if(viewer!=p&&viewer.canSee(p))need.add(viewer.getUniqueId());
        for(var vid:need)if(!v.visible.contains(vid)){var viewer=Bukkit.getPlayer(vid);if(viewer!=null){viewer.showEntity(plugin,v.display);v.visible.add(vid);}}
        for(var it=v.visible.iterator();it.hasNext();){var vid=it.next();if(!need.contains(vid)){it.remove();var viewer=Bukkit.getPlayer(vid);if(viewer!=null)viewer.hideEntity(plugin,v.display);}}
    }
    static float wrap(float degrees){return org.bukkit.Location.normalizeYaw(degrees);}
    /** A player can pan their head without turning their torso. A substantial, stationary pivot is
     * different: vanilla can leave the server body yaw at its max head offset until the next step.
     * In that case keep the last settled turn, not a temporary hint that expires back to stale yaw. */
    static final class Turn {
        private static final float PIVOT=70f;
        private static final double STEP_SQUARED=.0025000002; // vanilla torso-motion floor: 0.05 blocks horizontal
        private static final int STABLE_TICKS=4;
        private double x=Double.NaN,z=Double.NaN;
        private float neutral, target=Float.NaN, lastLook=Float.NaN;
        private int stable;
        float next(float body,float look,double nowX,double nowZ){
            body=wrap(body);look=wrap(look);
            double dx=nowX-x,dz=nowZ-z;
            if(!Double.isFinite(x)||dx*dx+dz*dz>=STEP_SQUARED){
                // Keep a position anchor, not the previous sample: slow shuffles still eventually count.
                x=nowX;z=nowZ;neutral=look;lastLook=look;target=Float.NaN;stable=0;
                return body;
            }
            boolean pinned=Float.isFinite(target);
            float distance=Math.abs(wrap(look-(pinned?target:neutral)));
            float sampleChange=Math.abs(wrap(look-lastLook));lastLook=look;
            if(distance>=PIVOT&&(!pinned||stable>=STABLE_TICKS)){
                target=look;stable=0;return target;
            }
            if(!pinned)return body;
            if(stable<STABLE_TICKS){
                // Follow this turn until it stops. The final stable sample removes fractional residual
                // error; later small head-only motions cannot move a settled backpack.
                stable=sampleChange<=.4f?stable+1:0;
                if(distance>=3f||stable==STABLE_TICKS)target=look;
            }
            return target;
        }
    }
    private void sample(View v){
        Player p=v.wearer;float body=p.getBodyYaw(),look=p.getYaw(),height=(float)p.getHeight();
        if(!Float.isFinite(body)||!Float.isFinite(look)||!Float.isFinite(height))return;
        Location position=p.getLocation(v.samplePosition);
        if(position==null||!Double.isFinite(position.getX())||!Double.isFinite(position.getZ()))return;
        float yaw=v.turn.next(body,look,position.getX(),position.getZ());boolean crouch=p.isSneaking();var curPose=p.getPose();
        // 1 degree deadband. A pure camera pan, stationary wearer or straight sprint sends no extra transform.
        if(!Float.isFinite(v.yaw)||Math.abs(wrap(yaw-v.yaw))>=1f||v.crouch!=crouch||v.pose!=curPose||Float.compare(v.height,height)!=0){
            v.display.setTransformation(pose(yaw,crouch,seat.offset(p,v.display)));v.yaw=yaw;v.crouch=crouch;v.pose=curPose;v.height=height;
        }
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void tickEnd(com.destroystokyo.paper.event.server.ServerTickEndEvent event){
        // No movement-packet listener, inventory reads, nearby-player searches, or teleports on this fast path.
        // The two-tick reconciliation still owns lifecycle and audience; a bad cosmetic cannot block the rest.
        for(var it=views.entrySet().iterator();it.hasNext();){
            var en=it.next();try{sample(en.getValue());}
            catch(RuntimeException|LinkageError bad){it.remove();en.getValue().display.remove();cooldown(en.getKey());}
        }
    }
    private void cooldown(UUID id){retry.put(id,tick+RETRY_PERIOD);}
    private void remove(UUID id){var old=views.remove(id);if(old!=null)old.display.remove();} // entity removal detaches only our display
    private void forget(UUID id){remove(id);headers.forget(id);retry.remove(id);for(var v:views.values())v.visible.remove(id);}
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void teleport(PlayerTeleportEvent e){remove(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void mount(EntityMountEvent e){
        if(e.getMount() instanceof Player p){var v=views.get(p.getUniqueId());if(v!=null&&e.getEntity()!=v.display){remove(p.getUniqueId());cooldown(p.getUniqueId());}}
    }
    @EventHandler public void quit(PlayerQuitEvent e){forget(e.getPlayer().getUniqueId());}
    @EventHandler public void world(PlayerChangedWorldEvent e){forget(e.getPlayer().getUniqueId());}
    @EventHandler public void death(EntityDeathEvent e){if(e.getEntity() instanceof Player p)forget(p.getUniqueId());}
    public void close(){if(task!=null){task.cancel();task=null;}HandlerList.unregisterAll(this);for(var id:List.copyOf(views.keySet()))remove(id);headers.close();retry.clear();}
}
