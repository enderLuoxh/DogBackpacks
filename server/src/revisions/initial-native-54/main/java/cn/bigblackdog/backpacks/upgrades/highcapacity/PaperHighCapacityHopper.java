package cn.bigblackdog.backpacks.upgrades.highcapacity;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.world.Container;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Directional;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.inventory.CraftInventory;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.HopperInventorySearchEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.*;

/**
 * Paper 26.3 search/move adapter. Does not construct a shadow Bukkit inventory.
 * Only a canonical native Container supplied by a real verified durability
 * owner may be given to the ordinary hopper's vanilla search/timing path.
 */
public final class PaperHighCapacityHopper implements Listener {
    public interface DurableWorldAuthority {
        /** Reprove shared persistence fencing for this exact bag+ordinary hopper.
         * Same chunk is only a precondition, not evidence of atomic durability.
         * Never pass true for a SimpleContainer mirroring SQLite or a player item. */
        boolean proven(Marker marker, Tier tier, Container canonical, Site hopper, Direction direction);
        /** Check world, both claims, ownership, current placement fence and protection. */
        boolean mayConnect(Marker marker, Site hopper, Direction direction);
        /** Check current allowed item (nested bag, menu clock, budgets, etc.). */
        boolean mayMove(Marker marker, Site hopper, Direction direction, ItemStack detached);
    }
    public record Mounted(Marker marker, Tier tier, Container canonical) {
        public Mounted {
            Objects.requireNonNull(marker); Objects.requireNonNull(tier);
            if(canonical!=null && canonical.getContainerSize()!=tier.capacity)
                throw new IllegalArgumentException("canonical carrier capacity mismatch");
        }
    }
    private static final DurableWorldAuthority DISABLED = new DurableWorldAuthority() {
        @Override public boolean proven(Marker a,Tier t,Container c,Site h,Direction d){return false;}
        @Override public boolean mayConnect(Marker a,Site h,Direction d){return false;}
        @Override public boolean mayMove(Marker a,Site h,Direction d,ItemStack x){return false;}
    };
    private record Index(Map<Site,Mounted> placed, Map<Container,Mounted> nativeOwners, Map<Container,CraftInventory> views) {}
    private volatile Index index = new Index(Map.of(),Map.of(),Map.of());
    private final DurableWorldAuthority authority;
    public PaperHighCapacityHopper() { this(DISABLED); }
    public PaperHighCapacityHopper(DurableWorldAuthority authority) { this.authority=Objects.requireNonNull(authority); }

    /** Use complete authenticated in-memory registry; include quarantined markers with null containers. */
    public void publish(Map<Site,Mounted> state) {
        if(!Bukkit.isPrimaryThread())throw new IllegalStateException("main thread expected");
        var owners=new IdentityHashMap<Container,Mounted>();
        var ids=new HashMap<UUID,Site>();
        var snapshot=Map.copyOf(state);
        snapshot.forEach((site,m)->{
            if(!site.equals(m.marker().at())||ids.putIfAbsent(m.marker().bag(),site)!=null)
                throw new IllegalArgumentException("multiple or inconsistent bag locations");
            if(m.canonical()!=null && owners.putIfAbsent(m.canonical(),m)!=null)
                throw new IllegalArgumentException("shared native identity");
        });
        // Do not use Map.copyOf on IdentityHashMap: identity is the ownership test.
        var views=new IdentityHashMap<Container,CraftInventory>();
        owners.keySet().forEach(c->views.put(c,new CraftInventory(c)));
        index=new Index(snapshot,java.util.Collections.unmodifiableMap(owners),java.util.Collections.unmodifiableMap(views));
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void onSearch(HopperInventorySearchEvent e) {
        Block marker=e.getSearchBlock();
        Index current=index;
        Mounted owner=current.placed().get(site(marker));
        if(owner==null)return; // Native behavior for unmarked inventories.
        Inventory previous=e.getInventory();
        e.setInventory(null);
        try {
            // The marker is decorative; it must not hide a second usable chest
            // or route another plugin supplied. Never replace somebody else's container.
            if(previous!=null || !Bukkit.isPrimaryThread() || owner.canonical()==null) return;
            Direction dir=e.getContainerType()==HopperInventorySearchEvent.ContainerType.SOURCE
                    ?Direction.OUT_OF_BAG:Direction.INTO_BAG;
            Block hopper=e.getBlock();
            Site from=site(hopper);
            if(!ready(owner,marker,hopper,from,dir))return;
            e.setInventory(current.views().get(owner.canonical()));
            // Vanilla controls offsets, cooldown and the single actual transfer.
        } catch(RuntimeException|LinkageError unavailable) { /* Null is deny. */ }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onMove(InventoryMoveItemEvent e) {
        Index current=index;
        Mounted src=owned(current,e.getSource()),dst=owned(current,e.getDestination());
        if(src==null&&dst==null)return;
        try {
            if(!Bukkit.isPrimaryThread()||src!=null&&dst!=null){e.setCancelled(true);return;}
            final boolean into=dst!=null;
            Mounted owner=into?dst:src;
            Direction dir=into?Direction.INTO_BAG:Direction.OUT_OF_BAG;
            Inventory peer=into?e.getSource():e.getDestination();
            Location peerLoc=peer.getLocation(), initiator=e.getInitiator().getLocation();
            if(peer.getType()!=InventoryType.HOPPER || peerLoc==null || initiator==null
                    || !site(peerLoc).equals(site(initiator)) || peerLoc.getWorld()==null) {
                e.setCancelled(true);return;
            }
            Site h=site(peerLoc), pos=owner.marker().at();
            World w=peerLoc.getWorld();
            if(!geometry(pos,h,dir) || !w.isChunkLoaded(h.x()>>4,h.z()>>4) || !w.isChunkLoaded(pos.x()>>4,pos.z()>>4)) {
                e.setCancelled(true);return;
            }
            Block hb=w.getBlockAt(h.x(),h.y(),h.z()), marker=w.getBlockAt(pos.x(),pos.y(),pos.z());
            if(!ready(owner,marker,hb,h,dir)||!authority.mayMove(owner.marker(),h,dir,e.getItem().clone()))
                e.setCancelled(true);
            // Do not change item, timing, or holder. Any later cancellation remains effective.
        } catch(RuntimeException|LinkageError unavailable) {e.setCancelled(true);}
    }
    private boolean ready(Mounted m,Block marker,Block hopper,Site h,Direction dir) {
        Site pos=m.marker().at();
        if(!geometry(pos,h,dir)||!hopper.getWorld().isChunkLoaded(h.x()>>4,h.z()>>4)
                ||!marker.getWorld().isChunkLoaded(pos.x()>>4,pos.z()>>4)
                ||!(hopper.getWorld() instanceof CraftWorld craft)||craft.getHandle().paperConfig().hopper.disableMoveEvent
                ||hopper.getType()!=Material.HOPPER||marker.getType().isAir())return false;
        if(dir==Direction.INTO_BAG) {
            if(!(hopper.getBlockData() instanceof Directional d))return false;
            var f=d.getFacing();
            if((long)h.x()+f.getModX()!=pos.x() || (long)h.y()+f.getModY()!=pos.y() || (long)h.z()+f.getModZ()!=pos.z())return false;
        }
        return authority.proven(m.marker(),m.tier(),m.canonical(),h,dir)&&authority.mayConnect(m.marker(),h,dir);
    }
    private static Mounted owned(Index index,Inventory x) {
        return x instanceof CraftInventory craft?index.nativeOwners().get(craft.getInventory()):null;
    }
    private static Site site(Block b) { return new Site(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ()); }
    private static Site site(Location l) { return new Site(Objects.requireNonNull(l.getWorld()).getUID(),l.getBlockX(),l.getBlockY(),l.getBlockZ()); }
}
