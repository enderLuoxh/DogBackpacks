package cn.bigblackdog.backpacks.upgrades;

import java.util.Comparator;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Vector;

/** Bounded short-range attraction only; actual pickup always remains vanilla. */
public final class PaperMagnet implements Listener {
    public static final double RADIUS = 3.0, MAX_STEP = .35, STOP_DISTANCE = .75;
    public static final int MAX_CANDIDATES = 8, MIN_TICK_INTERVAL = 8;
    public interface Rights {
        /** Require enabled and equipped bag, active survival, non-Warzone, and verified claim provider. */
        boolean enabled(Player player);
        /** Return the canonical claim/region identity, a stable token for wilderness, or null for unknown. */
        String claimAt(Player p,Location location);
        /** Respect restrictions on collection of this legitimate drop. */
        boolean eligible(Player player, Item entity, Location location);
    }
    private final Rights rights;
    private final java.util.Map<UUID, Integer> last = new java.util.HashMap<>();
    public PaperMagnet(Rights rights) { this.rights = Objects.requireNonNull(rights); }

    public int pulse(Player p) {
        if (!Bukkit.isPrimaryThread() || !p.isOnline() || p.isDead() || p.getGameMode() != GameMode.SURVIVAL) return 0;
        try {
            if (!rights.enabled(p)) return 0;
            int tick = Bukkit.getCurrentTick();
            Integer prev = last.get(p.getUniqueId());
            if (prev != null && Integer.toUnsignedLong(tick - prev) < MIN_TICK_INTERVAL) return 0;
            if (prev == null && last.size() >= 4096) return 0;
            last.put(p.getUniqueId(), tick);
            Location anchor = p.getLocation().add(0, .15, 0);
            if (!PaperHopperGate.loaded(anchor)) return 0;
            String claim = rights.claimAt(p,anchor);
            if (claim == null) return 0;
            World world = p.getWorld();
            var items = world.getNearbyEntities(anchor, RADIUS, RADIUS, RADIUS, entity -> entity instanceof Item)
                    .stream().map(Item.class::cast).filter(Item::isValid)
                    .filter(item -> item.getWorld().equals(world)
                            && item.getLocation().distanceSquared(anchor) <= RADIUS * RADIUS)
                    .sorted(Comparator.comparingDouble(item -> item.getLocation().distanceSquared(anchor)))
                    .limit(MAX_CANDIDATES).toList();
            int moved = 0;
            for (Item item : items) if (pull(p, item, anchor, claim)) moved++;
            return moved;
        } catch (RuntimeException | LinkageError unknown) { return 0; }
    }
    public void forget(UUID player) { last.remove(player); }
    @EventHandler public void quit(PlayerQuitEvent event) { forget(event.getPlayer().getUniqueId()); }
    /** Segment bounding cells cover diagonal claim transitions; fail closed at corners. */
    private boolean sameBlocks(Player p,Location a, Location b, World world, String claim) {
        for (int x=Math.min(a.getBlockX(),b.getBlockX()); x<=Math.max(a.getBlockX(),b.getBlockX()); x++)
            for (int y=Math.min(a.getBlockY(),b.getBlockY()); y<=Math.max(a.getBlockY(),b.getBlockY()); y++)
                for (int z=Math.min(a.getBlockZ(),b.getBlockZ()); z<=Math.max(a.getBlockZ(),b.getBlockZ()); z++) {
                    if (!world.isChunkLoaded(x>>4,z>>4) || !claim.equals(rights.claimAt(p,new Location(world,x+.5,y+.5,z+.5)))) return false;
                }
        return true;
    }
    private boolean pull(Player p, Item item, Location anchor, String claim) {
        if (!item.isValid() || item.isDead() || item.getPickupDelay() > 0 || !item.canPlayerPickup()
                || item.getOwner() != null && !item.getOwner().equals(p.getUniqueId())
                || item.getItemStack().isEmpty() || !p.hasLineOfSight(item)) return false;
        Location at = item.getLocation();
        if (!PaperHopperGate.loaded(at) || !claim.equals(rights.claimAt(p,at)) || !rights.eligible(p, item, at)) return false;
        Vector towards = anchor.toVector().subtract(at.toVector());
        double dist = towards.length();
        if (!Double.isFinite(dist) || dist <= STOP_DISTANCE || dist > RADIUS) return false;
        Vector unit = towards.multiply(1 / dist);
        double step = Math.min(MAX_STEP, dist - STOP_DISTANCE);
        Location next = at.clone().add(unit.clone().multiply(step));
        Location mid = at.clone().add(unit.clone().multiply(step / 2));
        if (!PaperHopperGate.loaded(next) || !PaperHopperGate.loaded(mid) || !claim.equals(rights.claimAt(p,mid))
                || !claim.equals(rights.claimAt(p,next)) || !rights.eligible(p, item, next)) return false;
        World world = p.getWorld();
        if (!sameBlocks(p,at,next,world,claim)) return false;
        if (world.rayTraceBlocks(at, unit, step, FluidCollisionMode.NEVER, false) != null) return false;
        // Location only: no damage, no inventory mutation, no owner/pickup-delay changes, no force-load.
        return item.teleport(next);
    }
}
