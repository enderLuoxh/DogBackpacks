package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.upgrades.highcapacity.PaperHighCapacityHopper;
import cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank;
import cn.bigblackdog.backpacks.upgrades.highcapacity.SqlitePlacedDomain;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Bag;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Direction;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Image;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Marker;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Peer;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Permit;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Result;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Site;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Stack;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Tier;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.geometry;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.hop;

/**
 * Offline integration boundary checks for the landed-backpack work package.
 *
 * <p>These checks use the real copied PlacedBank/SqlitePlacedDomain classes
 * and an actual temporary SQLite file. They do not create a Bukkit server,
 * block, world, inventory or hopper.</p>
 */
public final class LandingChecks {
    private static int checks;

    public static void main(String[] args) throws Exception {
        try {
            activationBoundary();
            tierContract();
            directionAndThrottle(Path.of(args[0]));
            new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8).println("LANDING_INTEGRATION_CHECKS_OK " + checks);
        } catch (Throwable error) {
            System.out.println("LANDING_INTEGRATION_CHECKS_FAILED checks=" + checks);
            error.printStackTrace(System.out);
            System.exit(1);
        }
    }

    private static void check(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError("CHECK_FAILED " + label);
        System.out.println("PASS[" + checks + "] " + label);
    }

    private static void activationBoundary() {
        LandingBackpackWiring.Assessment off = LandingBackpackWiring.assess(false);
        check(off.state() == LandingBackpackWiring.State.DISABLED_BY_CONFIG,
                "landing defaults to config-disabled");
        check(!off.active() && !off.listenerInstalled() && off.blockers().isEmpty(),
                "config-disabled route installs no listener and names no missing evidence");
        LandingBackpackWiring.Assessment forced = LandingBackpackWiring.assess(true);
        check(forced.state() == LandingBackpackWiring.State.REFUSED_UNVERIFIED_AUTHORITY,
                "landing.enabled=true is still refused without verified world authority");
        check(!forced.active() && !forced.listenerInstalled(),
                "forced configuration installs no PaperHighCapacityHopper listener");
        check(forced.blockers().equals(LandingBackpackWiring.BLOCKERS)
                        && forced.blockers().size() == 4,
                "refusal exposes all four exact missing authority prerequisites");
        check(LandingBackpackWiring.assess(true).equals(forced),
                "refusal is stable and has no mutable activation state");
        try {
            forced.blockers().add("X");
            check(false, "refusal blocker list must be immutable");
        } catch (UnsupportedOperationException expected) {
            check(true, "refusal blocker list is immutable");
        }
        boolean adapterHeldByPlugin = false;
        for (java.lang.reflect.Field field : DogBackpacksIntegrationPlugin.class.getDeclaredFields()) {
            if (field.getType().getName().contains("highcapacity")) adapterHeldByPlugin = true;
        }
        check(!adapterHeldByPlugin,
                "plugin holds no high-capacity hopper listener field, so cannot register one");
        check(new PaperHighCapacityHopper() != null,
                "reviewed fail-closed adapter class is present and loadable offline");
    }

    private static void tierContract() {
        int[] capacities = {27, 36, 45, 54, 63, 81};
        int[] modules = {1, 1, 2, 3, 5, 7};
        UUID owner = UUID.randomUUID();
        Site at = new Site(UUID.randomUUID(), 2, 50, 2);
        for (int i = 0; i < capacities.length; i++) {
            MenuRules.Tier menuTier = MenuRules.Tier.values()[i];
            Tier placedTier = Tier.values()[i];
            check(menuTier.name().equals(placedTier.name())
                            && menuTier.slots == capacities[i] && menuTier.modules == modules[i]
                            && placedTier.capacity == menuTier.slots
                            && placedTier.upgradeSlots == menuTier.modules,
                    "tier contract " + menuTier.name() + " capacity=" + capacities[i]
                            + " modules=" + modules[i]);
            List<Stack> slots = slots(capacities[i]);
            slots.set(13, plain(2));
            slots.set(capacities[i] - 1, named(7));
            Bag bag = new Bag(new Marker(UUID.randomUUID(), owner, at), placedTier, slots);
            check(bag.items().size() == placedTier.capacity
                            && bag.items().get(13).equals(plain(2))
                            && bag.items().get(placedTier.capacity - 1).equals(named(7)),
                    "placed model keeps middle empty slots and full tail " + placedTier.name());
            check(bag.page(0).size() == Math.min(45, placedTier.capacity),
                    "menu page is read-only bounded to 45 for " + placedTier.name());
            if (placedTier.capacity > 45) {
                check(bag.page(1).size() == placedTier.capacity - 45
                                && bag.page(1).get(placedTier.capacity - 46).equals(named(7)),
                        "tail page preserves final slot for " + placedTier.name());
            }
        }
        try {
            new Bag(new Marker(UUID.randomUUID(), owner, at), Tier.COPPER, slots(27));
            check(false, "a short slot list must never be accepted for a 36-slot tier");
        } catch (IllegalArgumentException expected) {
            check(true, "placed model rejects capacity mismatch instead of truncating");
        }
    }

    private static void directionAndThrottle(Path db) throws Exception {
        UUID world = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Permit ownerOnly = (image, direction, item) -> image.bag().marker().owner().equals(owner);
        Permit deny = (image, direction, item) -> false;
        Permit foreignOwner = (image, direction, item) -> image.bag().marker().owner().equals(other);
        try (SqlitePlacedDomain store = new SqlitePlacedDomain(db)) {
            Site bagSite = new Site(world, 20, 60, 20);
            Site sideHopper = new Site(world, 21, 60, 20);
            List<Stack> bagSlots = slots(36);
            bagSlots.set(13, named(2));
            bagSlots.set(35, named(3));
            List<Stack> hopperSlots = slots(5);
            hopperSlots.set(0, plain(4));
            Image initial = image(Tier.COPPER, bagSite, sideHopper, owner, bagSlots, hopperSlots);
            UUID id = initial.bag().marker().bag();
            check(store.admitDetached(initial), "admit one side-adjacent 36-slot placed bag");
            check(geometry(bagSite, sideHopper, Direction.INTO_BAG),
                    "hopper beside bag is an allowed INTO_BAG direction");
            check(hop(store, id, 0, Direction.INTO_BAG, 0, 9, 100, false, true, ownerOnly)
                            == Result.NOT_READY
                            && store.read(id).equals(initial),
                    "not-yet-due vanilla pulse is refused without mutation");
            check(hop(store, id, 0, Direction.INTO_BAG, 0, 9, 100, true, false, ownerOnly)
                            == Result.NOT_READY
                            && store.read(id).equals(initial),
                    "native cancellation flag is refused without mutation");
            check(hop(store, id, 0, Direction.INTO_BAG, 0, 9, 100, true, true, deny)
                            == Result.DENIED
                            && store.read(id).equals(initial),
                    "unverified authority permit is refused without mutation");
            check(hop(store, id, 0, Direction.INTO_BAG, 0, 9, 100, true, true, foreignOwner)
                            == Result.DENIED
                            && store.read(id).equals(initial),
                    "a different owner permit is refused without mutation");
            check(hop(store, id, 0, Direction.INTO_BAG, 0, 9, 100, true, true, ownerOnly)
                            == Result.APPLIED,
                    "side input applies exactly one due hopper item");
            Image after = store.read(id);
            check(after.revision() == 1 && after.bag().items().get(0).equals(plain(1))
                            && after.peer().items().get(0).equals(plain(3))
                            && after.bag().items().size() == 36
                            && after.bag().items().get(13).equals(named(2))
                            && after.bag().items().get(20).empty()
                            && after.bag().items().get(35).equals(named(3)),
                    "one item crosses the two sides and all other slots stay intact");
            check(total(initial, plain(1)) == total(after, plain(1))
                            && total(initial, named(1)) == total(after, named(1)),
                    "both full item identities are conserved across push");
            check(hop(store, id, 1, Direction.INTO_BAG, 0, 9, 107, true, true, ownerOnly)
                            == Result.NOT_READY && store.read(id).equals(after),
                    "same epoch seventh tick is throttled and unchanged");
            check(hop(store, id, 1, Direction.INTO_BAG, 0, 9, 108, true, true, ownerOnly)
                            == Result.APPLIED,
                    "same epoch eighth tick is available");
            Image afterSecond = store.read(id);
            check(afterSecond.revision() == 2
                            && afterSecond.bag().items().get(0).equals(plain(2))
                            && afterSecond.peer().items().get(0).equals(plain(2))
                            && total(after, plain(1)) == total(afterSecond, plain(1)),
                    "second one-item push increments revision and conserves count");
            check(hop(store, id, 1, Direction.INTO_BAG, 0, 9, 116, true, true, ownerOnly)
                            == Result.CONFLICT && store.read(id).equals(afterSecond),
                    "stale revision is refused without mutation");
            check(hop(store, id, 2, Direction.OUT_OF_BAG, 0, 9, 116, true, true, ownerOnly)
                            == Result.DENIED && store.read(id).equals(afterSecond),
                    "side extraction is not a vanilla output direction and is refused");

            Site upper = new Site(world, 30, 71, 30);
            Site lowerBag = new Site(world, 30, 70, 30);
            List<Stack> downBag = slots(63);
            downBag.set(62, named(5));
            List<Stack> downPeer = slots(5);
            downPeer.set(4, named(1));
            Image downInitial = image(Tier.DIAMOND, lowerBag, upper, owner, downBag, downPeer);
            UUID downId = downInitial.bag().marker().bag();
            check(store.admitDetached(downInitial), "admit hopper-above 63-slot placed bag");
            check(geometry(lowerBag, upper, Direction.INTO_BAG)
                            && !geometry(lowerBag, upper, Direction.OUT_OF_BAG),
                    "hopper above bag is allowed only as INTO_BAG");
            check(hop(store, downId, 0, Direction.OUT_OF_BAG, 4, 10, 5, true, true, ownerOnly)
                            == Result.DENIED && store.read(downId).equals(downInitial),
                    "wrong vertical direction is refused without mutation");
            check(hop(store, downId, 0, Direction.INTO_BAG, 4, 10, 5, true, true, ownerOnly)
                            == Result.APPLIED,
                    "hopper-above downward input consumes one item");
            Image downAfter = store.read(downId);
            check(downAfter.bag().items().size() == 63
                            && downAfter.bag().items().get(62).equals(named(6))
                            && downAfter.bag().items().get(30).empty()
                            && downAfter.peer().items().get(4).empty()
                            && total(downInitial, named(1)) == total(downAfter, named(1)),
                    "downward input reaches the tail stack without truncating or duplicating");

            Site pullBag = new Site(world, 40, 60, 40);
            Site lower = new Site(world, 40, 59, 40);
            List<Stack> pullSlots = slots(81);
            pullSlots.set(80, named(5));
            Image pullInitial = image(Tier.NETHERITE, pullBag, lower, owner, pullSlots, slots(5));
            UUID pullId = pullInitial.bag().marker().bag();
            check(store.admitDetached(pullInitial), "admit hopper-below 81-slot placed bag");
            check(geometry(pullBag, lower, Direction.OUT_OF_BAG)
                            && !geometry(pullBag, lower, Direction.INTO_BAG),
                    "hopper below bag is allowed only as OUT_OF_BAG");
            check(hop(store, pullId, 0, Direction.OUT_OF_BAG, 80, 11, 0, true, true, ownerOnly)
                            == Result.APPLIED,
                    "hopper-below extraction from the 81st slot applies");
            Image pullAfter = store.read(pullId);
            check(pullAfter.bag().items().size() == 81
                            && pullAfter.bag().items().get(80).equals(named(4))
                            && pullAfter.peer().items().get(0).equals(named(1))
                            && pullAfter.bag().items().get(40).empty()
                            && total(pullInitial, named(1)) == total(pullAfter, named(1)),
                    "output consumes final slot and moves exactly one item to the five-slot peer");

            check(!geometry(new Site(world, 15, 80, 15), new Site(world, 16, 80, 15),
                    Direction.INTO_BAG)
                            && !geometry(new Site(world, 16, 80, 15), new Site(world, 15, 80, 15),
                    Direction.OUT_OF_BAG),
                    "hoppers across a chunk boundary are outside the allowed range");
            check(!geometry(new Site(world, 12, 80, 12), new Site(world, 13, 80, 13),
                    Direction.INTO_BAG)
                            && !geometry(new Site(world, 12, 80, 12), new Site(world, 12, 80, 12),
                    Direction.INTO_BAG),
                    "diagonal and same-block peers are outside the vanilla geometry");
        }
    }

    private static List<Stack> slots(int count) {
        return new ArrayList<>(Collections.nCopies(count, Stack.EMPTY));
    }

    private static Stack plain(int count) {
        return new Stack("minecraft:iron_ingot", "", count, 64);
    }

    private static Stack named(int count) {
        return new Stack("minecraft:iron_ingot", "custom-name=integration-check", count, 64);
    }

    private static Image image(Tier tier, Site at, Site peer, UUID owner,
                               List<Stack> bagItems, List<Stack> peerItems) {
        return new Image(0, new Bag(new Marker(UUID.randomUUID(), owner, at), tier, bagItems),
                new Peer(peer, peerItems, -1, 0));
    }

    private static int total(Image image, Stack similar) {
        return java.util.stream.Stream.concat(image.bag().items().stream(), image.peer().items().stream())
                .filter(similar::similar).mapToInt(Stack::count).sum();
    }
}
