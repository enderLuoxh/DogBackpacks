package cn.bigblackdog.backpacks.integration;

import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Fail-closed startup boundary for the optional landed-backpack route.
 *
 * <p>The six-tier placed model and the Paper hopper adapter are packaged from
 * the reviewed high-capacity prototype, but this candidate contains no
 * concrete implementation of the durable world authority they require. A
 * configuration switch is not evidence of a protection domain or of one
 * atomic persistent authority, so even {@code landing.enabled: true} must not
 * register a listener or publish a marker index.</p>
 */
public final class LandingBackpackWiring {
    public enum State { DISABLED_BY_CONFIG, REFUSED_UNVERIFIED_AUTHORITY }

    /** Exact prerequisites missing from this candidate, not boolean proof flags. */
    public static final List<String> BLOCKERS = List.of(
            "NO_VERIFIED_DURABLE_WORLD_AUTHORITY",
            "NO_AUTHENTICATED_COMPLETE_PLACEMENT_INDEX",
            "NO_CRASH_RECOVERABLE_TAKEOVER_FENCE",
            "NO_CLAIM_PERMISSION_PROVIDER");

    public record Assessment(State state, boolean listenerInstalled, List<String> blockers) {
        public Assessment {
            Objects.requireNonNull(state);
            blockers = List.copyOf(blockers);
        }

        public boolean active() {
            return listenerInstalled;
        }
    }

    private static final Assessment CONFIG_OFF =
            new Assessment(State.DISABLED_BY_CONFIG, false, List.of());
    private static final Assessment UNVERIFIED =
            new Assessment(State.REFUSED_UNVERIFIED_AUTHORITY, false, BLOCKERS);

    public static Assessment assess(boolean requested) {
        return requested ? UNVERIFIED : CONFIG_OFF;
    }

    /**
     * Called once by the plugin entry point. No branch constructs
     * {@code PaperHighCapacityHopper}, registers a listener, or touches a
     * hopper/block inventory.
     */
    public static Assessment applyStartup(Logger logger, boolean requested) {
        Objects.requireNonNull(logger);
        Assessment assessment = assess(requested);
        if (requested) {
            logger.severe("Landing backpack/hopper route REFUSED: no verified durable world authority, "
                    + "authenticated complete placement index, recoverable takeover fence or claim/permission "
                    + "provider; blockers=" + String.join(",", assessment.blockers()));
        } else {
            logger.info("Landing backpack/hopper route disabled; no chunk-hopper listener was registered");
        }
        return assessment;
    }

    private LandingBackpackWiring() {}
}
