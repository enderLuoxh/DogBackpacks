package cn.bigblackdog.backpacks.integration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.upgrades.PaperNativePickup;
import cn.bigblackdog.backpacks.upgrades.UpgradeRules;
import net.minecraft.world.item.ItemStack;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;

/**
 * Connects PaperNativePickup's pure native-pickup observation contract to the
 * same item-embedded inventory transaction as the backpack menu. It never
 * writes Bukkit inventory directly and performs no periodic inventory scan.
 */
public final class NativePickupAdapter implements PaperNativePickup.Port {
    public static final String PERMISSION = "dogbackpacks.integration.pickup";
    private final BackpackEngine engine;
    private final Function<Player, BackpackEngine.Storage> storageFactory;
    private final Predicate<Player> enabled;
    private final java.util.function.BiFunction<Player,org.bukkit.Location,Object> proof;

    public NativePickupAdapter(BackpackEngine engine,
                               Function<Player, BackpackEngine.Storage> storageFactory,
                               Predicate<Player> enabled) {
        this(engine,storageFactory,enabled,(p,l)->null);
    }

    NativePickupAdapter(BackpackEngine engine,Function<Player,BackpackEngine.Storage> storageFactory,
                        Predicate<Player> enabled,java.util.function.BiFunction<Player,org.bukkit.Location,Object> proof) {
        this.proof=Objects.requireNonNull(proof);
        this.engine = Objects.requireNonNull(engine, "engine");
        this.storageFactory = Objects.requireNonNull(storageFactory, "storageFactory");
        this.enabled = Objects.requireNonNull(enabled, "enabled");
    }

    /** Pin the first enabled, owned, unique root. Never retry a different bag after a failed transfer. */
    static BackpackEngine.Storage carried(BackpackEngine engine, UUID owner, BackpackEngine.Storage source) {
        int index=-1;
        var seen=new java.util.HashSet<UUID>();
        for(int slot=0;slot<BackpackEngine.PLAYER_SLOTS;slot++){
            var root=source.get(slot);
            if(!cn.bigblackdog.backpacks.menu.NmsMenuData.mightBeBackpack(root))continue;
            var bag=cn.bigblackdog.backpacks.menu.NmsMenuData.read(root);
            if(!seen.add(bag.instance()))return null;
            if(index<0&&owner!=null&&engine.permitsPassive(bag.instance())
                    &&CarriedModules.isOn(CarriedModules.read(root,bag.profile().tier().modules),CarriedModules.Kind.PICKUP))
                index=slot;
        }
        if(index<0)return null;
        final int selected=index;
        return new BackpackEngine.Storage(){
            public int heldSlot(){return selected;}
            public boolean extraContains(UUID instance){return source.extraContains(instance);}
            public ItemStack get(int slot){return source.get(slot);}
            public void set(int slot,ItemStack value){source.set(slot,value);}
        };
    }

    @Override
    public Object proof(Player player,org.bukkit.Location origin) {
        try { return player!=null&&enabled.test(player)?proof.apply(player,origin):null; }
        catch(RuntimeException|LinkageError unknown){return null;}
    }

    private record Physical(BackpackEngine engine,int address,boolean fused){}
    private Object authority(BackpackEngine.Storage s){return s instanceof ArmorBagStorage box?new Physical(engine,box.physicalRoot(),box.fused()):engine;}
    @Override
    public PaperNativePickup.View capture(Player player) {
        try {
            if (player == null || !enabled.test(player)) return null;
            return capture(player.getUniqueId(), storageFactory.apply(player));
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    PaperNativePickup.View capture(UUID viewer, BackpackEngine.Storage storage) {
        if (viewer == null || storage == null) return null;
        BackpackEngine.Opened opened = engine.open(viewer, storage);
        if (!opened.ok()) return null;
        try {
            MenuRules.Snapshot<ItemStack> snapshot = engine.snapshot(opened.session(), storage);
            List<org.bukkit.inventory.ItemStack> contents = new ArrayList<>(snapshot.bag().size());
            for (ItemStack stack : snapshot.bag()) contents.add(bukkit(stack));
            return new PaperNativePickup.View(opened.session().instance(), opened.session().revision(),
                    opened.session().heldSlot(), authority(storage), Collections.unmodifiableList(contents));
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        } finally {
            engine.close(opened.session());
        }
    }

    @Override
    public boolean ordinary(Player player, org.bukkit.inventory.ItemStack stack) {
        try {
            return player != null && enabled.test(player) && ordinaryItem(stack);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** Package-visible test seam; the Paper port additionally checks enablement and permission. */
    boolean ordinaryItem(org.bukkit.inventory.ItemStack stack) {
        if (stack == null || stack.getAmount() <= 0 || stack.getType().isAir()) return false;
        try {
            ItemStack nms = CraftItemStack.asNMSCopy(stack);
            return nms != null && ItemStack.isSameItemSameComponents(nms,new ItemStack(nms.getItem()))
                    && !CarriedModules.tokenMarker(nms) && engine.acceptable(nms);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    @Override
    public PaperNativePickup.Result apply(Player player, PaperNativePickup.View expected,
                                         UpgradeRules.PickupPlan<org.bukkit.inventory.ItemStack> plan) {
        try {
            if (player == null || !enabled.test(player)) return PaperNativePickup.Result.UNCHANGED;
            return apply(player.getUniqueId(), storageFactory.apply(player), expected, plan);
        } catch (RuntimeException | LinkageError unavailable) {
            return PaperNativePickup.Result.UNCHANGED;
        }
    }

    PaperNativePickup.Result apply(UUID viewer, BackpackEngine.Storage storage,
                                   PaperNativePickup.View expected,
                                   UpgradeRules.PickupPlan<org.bukkit.inventory.ItemStack> plan) {
        if (viewer == null || storage == null || expected == null || plan == null
                || !Objects.equals(expected.authority(),authority(storage)) || expected.contents() == null) {
            return PaperNativePickup.Result.UNCHANGED;
        }
        BackpackEngine.Opened opened = engine.open(viewer, storage);
        if (!opened.ok()) return PaperNativePickup.Result.UNCHANGED;
        try {
            BackpackEngine.Session session = opened.session();
            if (!session.instance().equals(expected.bag())
                    || session.revision() != expected.revision()
                    || session.heldSlot() != expected.heldSlot()) {
                return PaperNativePickup.Result.UNCHANGED;
            }
            List<ItemStack> expectedBag = nmsList(expected.contents());
            if (!sameNms(expectedBag, nmsList(plan.expectedBag()))) {
                return PaperNativePickup.Result.UNCHANGED;
            }
            BackpackEngine.Result result = engine.submitPickup(session, storage, expected.revision(),
                    nmsList(plan.expectedStorage()), expectedBag,
                    nmsList(plan.nextStorage()), nmsList(plan.nextBag()), plan.moved());
            if (result.ok()) return PaperNativePickup.Result.APPLIED;
            if (result.refusal() == BackpackEngine.Refusal.ROLLBACK_FAILED) {
                return PaperNativePickup.Result.QUARANTINED;
            }
            return PaperNativePickup.Result.UNCHANGED;
        } catch (RuntimeException | LinkageError unavailable) {
            return PaperNativePickup.Result.UNCHANGED;
        } finally {
            engine.close(opened.session());
        }
    }

    private static org.bukkit.inventory.ItemStack bukkit(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        org.bukkit.inventory.ItemStack bukkit = CraftItemStack.asBukkitCopy(stack);
        return bukkit == null || bukkit.getAmount() <= 0 || bukkit.getType().isAir() ? null : bukkit;
    }

    private static List<ItemStack> nmsList(List<org.bukkit.inventory.ItemStack> source) {
        if (source == null) throw new IllegalArgumentException("missing item list");
        List<ItemStack> result = new ArrayList<>(source.size());
        for (org.bukkit.inventory.ItemStack stack : source) {
            if (stack == null || stack.getAmount() <= 0 || stack.getType().isAir()) {
                result.add(ItemStack.EMPTY);
                continue;
            }
            ItemStack nms = CraftItemStack.asNMSCopy(stack);
            result.add(nms == null || nms.isEmpty() ? ItemStack.EMPTY : nms);
        }
        return result;
    }

    private static boolean sameNms(List<ItemStack> left, List<ItemStack> right) {
        if (left == null || right == null || left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) {
            if (!ItemStack.matches(left.get(i), right.get(i))) return false;
        }
        return true;
    }
}
