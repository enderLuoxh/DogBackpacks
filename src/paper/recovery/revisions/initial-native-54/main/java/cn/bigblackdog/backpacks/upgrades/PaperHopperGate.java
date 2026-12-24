package cn.bigblackdog.backpacks.upgrades;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import cn.bigblackdog.backpacks.upgrades.PlacementCoordinator.Position;

/** Passes permitted marked native-container transfers through vanilla unchanged. */
public final class PaperHopperGate implements Listener {
    public record Mark(UUID bag, UUID owner) {}
    @FunctionalInterface public interface Rights {
        /** Provider must verify normal-world claims for BOTH blocks and that mark is current.
         * Apply all storage restrictions (nested bags, protected clock, bounds/storage budget).
         * No I/O or world loads. False for unknown authority. */
        boolean allow(Mark mark, Position bag, Position hopper, boolean intoBag, ItemStack copy);
    }
    private volatile Map<Position, Mark> placedIndex = Map.of();
    private final Rights rights;
    public PaperHopperGate(Rights rights) { this.rights = Objects.requireNonNull(rights); }

    /** Publish atomically from the authority; include unavailable/quarantined markers. */
    public void publishIndex(Map<Position, Mark> complete) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("placed bag index must publish on main");
        placedIndex = Map.copyOf(complete);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void move(InventoryMoveItemEvent e) {
        Position from = at(e.getSource()), to = at(e.getDestination());
        // The owning placement authority supplies a complete, memory-only known-bag index
        // including blocked/quarantined markers. Start no placed carriers without it.
        Map<Position, Mark> index = placedIndex;
        Mark source = from == null ? null : index.get(from), dest = to == null ? null : index.get(to);
        if (source == null && dest == null) return; // Ordinary hoppers are never touched.
        try {
            if (!Bukkit.isPrimaryThread() || source != null && dest != null
                    || from == null || to == null || !from.world().equals(to.world())
                    || !loaded(e.getSource().getLocation()) || !loaded(e.getDestination().getLocation())) {
                e.setCancelled(true); return;
            }
            final boolean intoBag = dest != null;
            Inventory hopper = intoBag ? e.getSource() : e.getDestination();
            Inventory bag = intoBag ? e.getDestination() : e.getSource();
            Position peer = intoBag ? from : to;
            if (hopper.getType() != InventoryType.HOPPER || bag.getType() != InventoryType.BARREL
                    || !transferEventsAvailable(hopper.getLocation().getWorld())
                    || hopper.getLocation().getBlock().getType() != Material.HOPPER
                    || bag.getLocation().getBlock().getType() != Material.BARREL
                    || !peer.equals(at(e.getInitiator()))
                    || !rights.allow(intoBag ? dest : source, intoBag ? to : from, peer, intoBag, e.getItem().clone())) {
                e.setCancelled(true);
            }
            // No event.setItem, manual write, ticking, or custom cooldown. Vanilla owns rollback
            // of its own transfer on cancellation and all behavior on permission granted.
        } catch (RuntimeException | LinkageError unavailable) { e.setCancelled(true); }
    }
    private static Position at(Inventory i) {
        Location l = i.getLocation();
        World w = l == null ? null : l.getWorld();
        return w == null ? null : new Position(w.getUID(), l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }
    /** Placement authority's preflight: do not create carriers in worlds bypassing the event. */
    public static boolean transferEventsAvailable(World world) {
        try { return Bukkit.isPrimaryThread() && world instanceof CraftWorld craft
                && !craft.getHandle().paperConfig().hopper.disableMoveEvent; }
        catch (RuntimeException | LinkageError unknown) { return false; }
    }
    static boolean loaded(Location l) {
        World w = l == null ? null : l.getWorld();
        return w != null && w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4);
    }
}
