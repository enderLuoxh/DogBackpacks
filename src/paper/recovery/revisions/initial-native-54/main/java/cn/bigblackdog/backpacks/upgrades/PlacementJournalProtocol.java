package cn.bigblackdog.backpacks.upgrades;

import java.util.Objects;

/** Fail-closed choreography for a placement Port implementation. Not a second inventory. */
public final class PlacementJournalProtocol {
    private PlacementJournalProtocol() {}
    public enum Seen { BEFORE, AFTER, UNKNOWN }
    public enum Outcome { COMMITTED, RESTORED, NOT_STARTED, QUARANTINED }
    public record Observation(Seen source, Seen target) {
        public Observation { Objects.requireNonNull(source); Objects.requireNonNull(target); }
    }

    /**
     * The caller must have reserved both owner and carrier and joined the existing
     * inventory fence. The ticket binds the same original root/version, player
     * slot, carrier, world generation and two before/after fingerprints. Journal
     * snapshots are recovery-only, not items available to any menu or hopper.
     *
     * Each method that claims durability needs a verifiable persistence barrier.
     * Plain Bukkit setItem/setType/Player#saveData is not sufficient.
     * Inspection must see both authoritative durable states, not cache assumptions.
     */
    public interface Ticket {
        Outcome alreadyFinished(); // null means unresolved
        boolean fencesHeld();
        Observation durableRead();
        boolean removeSourceAndVerify();
        boolean installTargetAndVerify();
        boolean restoreSourceAndVerify();
        /** Durable terminal marker, before permitting ordinary interactions again. */
        boolean finish(Outcome finalState);
        /** Best effort observability; ordinary access must remain disabled even if logging fails. */
        void blockForRecovery();
    }
    @FunctionalInterface public interface Journal {
        /** Commit a prepared intent and retain both reservations even across restart. */
        Ticket prepare();
    }

    public static Outcome transfer(Journal journal) {
        Ticket ticket;
        try { ticket = Objects.requireNonNull(journal.prepare()); }
        catch (RuntimeException | LinkageError unknown) { return Outcome.QUARANTINED; }
        try {
            Outcome existing = ticket.alreadyFinished();
            if (existing != null) return existing;
            if (!ticket.fencesHeld() || !pair(ticket,Seen.BEFORE,Seen.BEFORE)) return blocked(ticket);
            // Removing the old authority precedes any publish of the new one.
            if (!ticket.removeSourceAndVerify() || !pair(ticket,Seen.AFTER,Seen.BEFORE)) return recover(ticket);
            if (!ticket.installTargetAndVerify()) return recover(ticket);
            return pair(ticket,Seen.AFTER,Seen.AFTER) ? finish(ticket,Outcome.COMMITTED) : blocked(ticket);
        } catch (RuntimeException | LinkageError uncertain) {
            return recover(ticket);
        }
    }

    public static Outcome recover(Ticket ticket) {
        try {
            Outcome existing = ticket.alreadyFinished();
            if (existing != null) return existing;
            if (!ticket.fencesHeld()) return blocked(ticket);
            Observation current = ticket.durableRead();
            if (current.source()==Seen.BEFORE && current.target()==Seen.BEFORE) {
                return finish(ticket,Outcome.NOT_STARTED);
            }
            if (current.source()==Seen.AFTER && current.target()==Seen.AFTER) {
                return finish(ticket,Outcome.COMMITTED);
            }
            if (current.source()==Seen.AFTER && current.target()==Seen.BEFORE) {
                return ticket.restoreSourceAndVerify() && pair(ticket,Seen.BEFORE,Seen.BEFORE)
                        ? finish(ticket,Outcome.RESTORED) : blocked(ticket);
            }
            // Both claims showing an accessible bag, or an unread/mismatched
            // observation: retain reservations; don't guess or create an item.
            return blocked(ticket);
        } catch (RuntimeException | LinkageError uncertain) {
            return blocked(ticket);
        }
    }
    private static boolean pair(Ticket t, Seen a, Seen b) {
        Observation now=t.durableRead(); return now.source()==a && now.target()==b;
    }
    private static Outcome finish(Ticket t, Outcome outcome) {
        return t.finish(outcome) ? outcome : blocked(t);
    }
    private static Outcome blocked(Ticket t) {
        try { t.blockForRecovery(); } catch (RuntimeException | LinkageError unknown) { /* retain fence */ }
        return Outcome.QUARANTINED;
    }
}
