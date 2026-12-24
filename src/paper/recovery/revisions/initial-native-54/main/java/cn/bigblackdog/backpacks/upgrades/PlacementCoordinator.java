package cn.bigblackdog.backpacks.upgrades;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Relocation contract. Never creates a second persistent copy of a bag. */
public final class PlacementCoordinator<T> {
    public record Position(UUID world, int x, int y, int z) {
        public Position { Objects.requireNonNull(world); }
    }
    public record Bag<T>(UUID id, UUID owner, long revision, List<T> slots) {
        public Bag { Objects.requireNonNull(id); Objects.requireNonNull(owner); slots = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(slots)); }
    }
    public enum Result { APPLIED, UNCHANGED, QUARANTINED, DENIED }

    /**
     * Authoritative bridge. inspect is detached, read-only and never loads a chunk.
     * relocate must compare expected bag id/owner, revision, player slot, current contents,
     * occupancy and rights again; use the same root/authority as menus.
     * APPLIED leaves exactly one owner: the placed native container OR the player root;
     * UNCHANGED fully restores original; QUARANTINED disables both visible routes until
     * the durable recovery reconciles. A Bukkit block save plus a player save is NOT
     * an atomic durable commit. Do not wire an adapter lacking a recoverable journal.
     */
    public interface Port<T> {
        boolean mainThread();
        boolean permits(UUID actor, Position pos, boolean place);
        boolean isLoaded(Position pos);
        Bag<T> inspect(UUID actor, int playerSlot, Position pos, boolean place);
        Result relocate(UUID actor, int playerSlot, Position pos, boolean place,
                        Bag<T> expected, long nextRevision);
    }
    private final Port<T> port;
    public PlacementCoordinator(Port<T> port) { this.port = Objects.requireNonNull(port); }

    public Result exchange(UUID actor, int playerSlot, Position position, boolean place) {
        if (actor == null || position == null || playerSlot < 0 || playerSlot >= 36) return Result.DENIED;
        Bag<T> bag;
        try {
            if (!port.mainThread() || !port.isLoaded(position) || !port.permits(actor, position, place)) return Result.DENIED;
            bag = port.inspect(actor, playerSlot, position, place);
            if (bag == null || !bag.owner().equals(actor) || bag.revision() < 0
                    || bag.revision() == Long.MAX_VALUE || bag.slots().size() != 27) return Result.DENIED;
        } catch (RuntimeException | LinkageError unavailable) {
            return Result.DENIED; // No mutation requested.
        }
        try {
            Result result = port.relocate(actor, playerSlot, position, place, bag, bag.revision() + 1);
            return result != null ? result : Result.QUARANTINED;
        } catch (RuntimeException | LinkageError uncertain) {
            return Result.QUARANTINED; // Never retry automatically or fabricate a bag.
        }
    }
}
