package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.entity.CraftArmorStand;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Cosmetics for an actually equipped stand. No change to equipment, item stacks, riding or contents.
 * Tracks only occupied stands between changes; chunk discovery never forces a load.
 */
final class ArmorStandBackProjection151 implements Listener {
    private static final int MAX_CHUNKS = 4, MAX_EVENTS = 64, MAX_VIEWS = 128, MAX_PENDING = 2048;
    private static final Map<BackpackService,ArmorStandBackProjection151> LIVE = new java.util.IdentityHashMap<>();
    private final Plugin plugin;
    private final BackpackEngine engine;
    private final ArmorFusion fusion;
    private final LinkedHashMap<UUID,ArmorStand> dirty = new LinkedHashMap<>();
    private final LinkedHashMap<UUID,View> active = new LinkedHashMap<>();
    private final Map<UUID,Snapshot> equipped = new HashMap<>();
    private final ArrayDeque<Chunk> discovery = new ArrayDeque<>();
    private BukkitTask pulse;
    private boolean initial = true;
    private record Snapshot(Item item, DataComponentPatch patch, NmsMenuData.BagHeader bag) {}
    private record View(ArmorStand stand, ItemDisplay drawing, NmsMenuData.BagHeader bag, Location point, float size) {}

    private ArmorStandBackProjection151(Plugin owner, BackpackEngine engine, ArmorFusion fusion) {
        plugin=owner;this.engine=engine;this.fusion=fusion;
    }

    /** Wired after existing BackpackService enables the genuine ArmorFusion object. */
    static void start(BackpackService service, Plugin plugin, BackpackEngine engine, ArmorFusion fusion) {
        if (Bukkit.getServer()==null || service==null || plugin==null || !Bukkit.isPrimaryThread() ||
                !plugin.isEnabled() || LIVE.containsKey(service)) return;
        try {
            // Use the actual model registry switch instead of cloning plugin config defaults.
            NmsMenuData.projection(cn.bigblackdog.backpacks.menu.MenuRules.Tier.LEATHER);
        } catch (RuntimeException | LinkageError noModels) { return; }
        var observer=new ArmorStandBackProjection151(plugin,engine,fusion);
        try {
            Bukkit.getPluginManager().registerEvents(observer,plugin);
            observer.pulse=Bukkit.getScheduler().runTaskTimer(plugin,observer::pulse,1L,2L);
            LIVE.put(service,observer);
        } catch (RuntimeException | LinkageError disabled) { observer.close(); }
    }

    /** Stops only projections this observer created; never touches the stand. */
    static void stop(BackpackService service) {
        var observer=LIVE.remove(service);
        if(observer!=null)observer.close();
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void spawned(EntitySpawnEvent event) {
        if (!event.isCancelled() && event.getEntity() instanceof ArmorStand stand) queue(stand);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void equipped(EntityEquipmentChangedEvent event) {
        if(event.getEntity() instanceof ArmorStand stand && event.getEquipmentChanges().containsKey(EquipmentSlot.CHEST))
            queue(stand);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void manipulated(PlayerArmorStandManipulateEvent event) {
        if(!event.isCancelled()&&event.getSlot()==EquipmentSlot.CHEST)queue(event.getRightClicked());
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void loaded(EntitiesLoadEvent event) {
        for(var entity:event.getEntities())if(entity instanceof ArmorStand stand)queue(stand);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void unloaded(EntitiesUnloadEvent event) {
        for(var entity:event.getEntities())if(entity instanceof ArmorStand stand)forget(stand.getUniqueId());
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void removed(EntityRemoveEvent event) {
        if(event.getEntity() instanceof ArmorStand stand)forget(stand.getUniqueId());
    }

    private void queue(ArmorStand stand) {
        UUID id=stand.getUniqueId();
        if(Bukkit.isPrimaryThread() && (dirty.size()<MAX_PENDING || dirty.containsKey(id)||active.containsKey(id)))
            dirty.put(id,stand);
    }

    private void pulse() {
        if(initial){
            initial=false;
            for(World world:Bukkit.getWorlds())for(var c:world.getLoadedChunks())discovery.addLast(c);
        }
        // Read a newly mutated chest only after vanilla has finished its interaction.
        for(int i=0;i<MAX_EVENTS&&!dirty.isEmpty();i++){
            var queued=dirty.pollFirstEntry();
            updateSafely(queued.getKey(),queued.getValue(),active.remove(queued.getKey()));
        }
        for(int i=0;i<MAX_CHUNKS&&!discovery.isEmpty()&&dirty.size()<=MAX_PENDING/2;i++){
            var c=discovery.removeFirst();
            if(!c.isLoaded()||!c.isEntitiesLoaded())continue;
            for(var e:c.getEntities())if(e instanceof ArmorStand stand)queue(stand);
        }
        int n=Math.min(MAX_VIEWS,active.size());
        for(int i=0;i<n;i++){
            var next=active.pollFirstEntry();
            if(next==null)break;
            updateSafely(next.getKey(),next.getValue().stand(),next.getValue());
        }
    }

    private void updateSafely(UUID id,ArmorStand stand,View existing) {
        try {
            update(id,stand,existing);
        } catch(RuntimeException | LinkageError invalid) {
            equipped.remove(id);
            if(existing!=null)remove(existing.drawing);
        }
    }

    static NmsMenuData.BagHeader readChest(ItemStack chest,ArmorFusion fusion) {
        if(chest==null||chest.isEmpty()||chest.getCount()!=1||!chest.has(DataComponents.CUSTOM_DATA))return null;
        try {
            ItemStack root=ArmorFusion.isFused(chest) ? (fusion==null?null:fusion.bag(chest)) : chest;
            return root!=null && NmsMenuData.mightBeBackpack(root) ? NmsMenuData.projectionHeader(root) : null;
        } catch(IllegalArgumentException | IllegalStateException invalid) { return null; }
    }

    private NmsMenuData.BagHeader readChest(UUID id,CraftArmorStand stand) {
        var chest=stand.getHandle().getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        if(chest.isEmpty()||chest.getCount()!=1||!chest.has(DataComponents.CUSTOM_DATA))return null;
        var previous=equipped.get(id);var patch=chest.getComponentsPatch();
        if(previous!=null&&previous.item()==chest.getItem()&&previous.patch().equals(patch))return previous.bag();
        var bag=readChest(chest,fusion);
        if(bag!=null)equipped.put(id,new Snapshot(chest.getItem(),patch,bag));
        return bag;
    }

    static float size(boolean small) { return small ? ModelProjection.WORN_SCALE*.5f : ModelProjection.WORN_SCALE; }
    static Location pose(Location feet,double bodyYaw,boolean small) {
        float yaw=Location.normalizeYaw(feet.getYaw()+(float)Math.toDegrees(bodyYaw));
        double radians=Math.toRadians(yaw), factor=small ? .5 : 1;
        return new Location(feet.getWorld(),
                feet.getX()+ModelProjection.BACK_OFFSET*factor*Math.sin(radians),
                feet.getY()+1.285*factor,
                feet.getZ()-ModelProjection.BACK_OFFSET*factor*Math.cos(radians),
                Location.normalizeYaw(yaw+180),0);
    }

    private void update(UUID id,ArmorStand stand,View existing) {
        var ready=stand instanceof CraftArmorStand craft && stand.isValid() && !stand.isDead()
            ? readChest(id,craft):null;
        if(ready==null||!engine.permitsPassive(ready.instance())){
            equipped.remove(id);
            if(existing!=null)remove(existing.drawing());
            return;
        }
        var point=pose(stand.getLocation(),stand.getBodyPose().getY(),stand.isSmall());
        var size=size(stand.isSmall());
        var world=stand.getWorld();
        if(!world.isChunkLoaded(point.getBlockX()>>4,point.getBlockZ()>>4)){
            if(existing!=null)remove(existing.drawing());
            equipped.remove(id);
            return;
        }
        if(existing!=null&&existing.drawing().isValid()&&existing.drawing().getWorld().equals(world)
                &&existing.bag().profile().tier()==ready.profile().tier()&&existing.bag().tint().equals(ready.tint())
                &&existing.size()==size){
            if(existing.point().equals(point)||existing.drawing().teleport(point)) {
                active.put(id,new View(stand,existing.drawing(),ready,point,size));
                return;
            }
        }
        if(existing!=null)remove(existing.drawing());
        var visual=ModelProjection.spawn(point,ready.profile().tier(),false,2,size,ready.tint());
        if(visual!=null)active.put(id,new View(stand,visual,ready,point,size));
        else equipped.remove(id);
    }

    private static void remove(ItemDisplay own) {
        try { own.remove(); } catch(RuntimeException | LinkageError failed) { /* only owned temporary projection */ }
    }
    private void forget(UUID id) {
        if(!Bukkit.isPrimaryThread())return;
        dirty.remove(id);equipped.remove(id);
        var view=active.remove(id);
        if(view!=null)remove(view.drawing());
    }
    private void close() {
        try { HandlerList.unregisterAll(this); } catch(RuntimeException | LinkageError ignored) { /* cosmetic only */ }
        if(pulse!=null)try { pulse.cancel(); } catch(RuntimeException | LinkageError ignored) { /* cosmetic only */ }
        active.values().forEach(v->remove(v.drawing()));active.clear();
        equipped.clear();discovery.clear();dirty.clear();
    }
}
