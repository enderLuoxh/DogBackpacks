package cn.bigblackdog.backpacks.upgrades;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Watches, rather than overrides, Paper player pickup. */
public final class PaperNativePickup implements Listener {
    public record View(UUID bag, long revision, int heldSlot, Object authority, List<ItemStack> contents) {}
    public enum Result { APPLIED, UNCHANGED, QUARANTINED }
    public interface Port {
        /** Canonical current bag, owner, enabled option, protection and survival context; detached contents.
         * Return null for no authority or unusable slot; recheck on every call. */
        View capture(Player player);
        /** Same-domain, server-owned protection receipt. Defaults to denial. */
        default Object proof(Player player,Location origin){return null;}
        /** Reject other bags, protected clocks, blocked containers and plugin items. */
        boolean ordinary(Player player, ItemStack stack);
        /** Check all changed slots, bag id/revision, authority, size/storage budgets and then write
         * all changes with the same canonical transaction as menus. Never call set twice without
         * verified rollback, and do not claim success for a best-effort player save. */
        Result apply(Player player, View expected, UpgradeRules.PickupPlan<ItemStack> plan);
    }
    private record Pending(EntityPickupItemEvent event, Player player, GameMode mode, int tick, View bag,
                           List<ItemStack> before, ItemStack loot, Location origin, Object proof) {}
    private final Plugin plugin;
    private final Port port;
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Map<UUID, UUID> ambiguous = new HashMap<>();
    private final Map<UUID, Integer> queued = new HashMap<>();
    private record Full(Pending receipt,List<ItemStack> after){}
    private static final class Batch{final java.util.ArrayList<Full> parts=new java.util.ArrayList<>();boolean denied;}
    private final Map<UUID,Batch> batches=new HashMap<>();
    private static final int MAX_PENDING = 256;
    private int pruneTick;
    public PaperNativePickup(Plugin plugin, Port port) {
        this.plugin = Objects.requireNonNull(plugin);
        this.port = Objects.requireNonNull(port);
    }
    private static final UpgradeRules.Stacks<ItemStack> OPS = new UpgradeRules.Stacks<>() {
        public boolean empty(ItemStack x) { return x == null || x.isEmpty(); }
        public int count(ItemStack x) { return x.getAmount(); }
        public int max(ItemStack x) { return x.getMaxStackSize(); }
        public boolean similar(ItemStack a, ItemStack b) { return a.isSimilar(b); }
        public ItemStack withCount(ItemStack x, int count) {
            if (count == 0) return null; ItemStack copy = x.clone(); copy.setAmount(count); return copy;
        }
        public ItemStack copy(ItemStack x) { return x == null ? null : x.clone(); }
    };

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void observe(EntityPickupItemEvent event) {
        if (!plugin.getServer().isPrimaryThread() || !(event.getEntity() instanceof Player p)
                || !usable(p) || event.isCancelled() || event.getRemaining() < 0) return;
        try {
            int tick = plugin.getServer().getCurrentTick();
            if (pruneTick != tick) {
                pruneTick = tick;
                pending.values().removeIf(x -> x.tick() != tick);
                ambiguous.clear();
                queued.values().removeIf(x -> x != tick);
            }
            if (pending.size()+ambiguous.size() >= MAX_PENDING || queued.size() >= MAX_PENDING) return;
            Item entity = event.getItem();
            if(!permittedOwner(p,entity)||!entity.canPlayerPickup()||entity.getPickupDelay()>0
                    ||!entity.getPersistentDataContainer().isEmpty())return;
            ItemStack loot = entity.getItemStack();
            if (loot.isEmpty() || !port.ordinary(p,loot.clone())) return;
            Location origin=entity.getLocation().clone();
            Object proof=port.proof(p,origin.clone());
            if(proof==null)return;
            View bag = port.capture(p);
            if (!valid(bag)) return;
            if(ambiguous.containsKey(entity.getUniqueId()))return;
            if(pending.containsKey(entity.getUniqueId())){
                ambiguous.put(entity.getUniqueId(),pending.remove(entity.getUniqueId()).player().getUniqueId());return; // Ambiguous repeated pickup observations are not proof.
            }
            var receipt=new Pending(event,p,p.getGameMode(),tick,bag,snapshot(p),loot.clone(),origin,proof);
            if(event.getRemaining()>0&&(event.getRemaining()>loot.getMaxStackSize()-loot.getAmount()||queued.containsKey(p.getUniqueId())))return;
            pending.put(entity.getUniqueId(), receipt);
            if(event.getRemaining()>0){queued.put(p.getUniqueId(),tick);plugin.getServer().getScheduler().runTask(plugin,()->partial(receipt));}
        } catch (RuntimeException | LinkageError unknown) { /* Vanilla receives unchanged behavior. */ }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void removed(EntityRemoveEvent event) {
        if (!plugin.getServer().isPrimaryThread() || !(event.getEntity() instanceof Item item)) return;
        Pending old = pending.remove(item.getUniqueId());
        if (old == null || old.event().getRemaining()!=0 || event.getCause() != EntityRemoveEvent.Cause.PICKUP
                || old.tick() != plugin.getServer().getCurrentTick() || old.event().isCancelled() || !usable(old.player()) ||old.mode()!=old.player().getGameMode()
                || queued.containsKey(old.player().getUniqueId())&&!batches.containsKey(old.player().getUniqueId())) return;
        try {
            if(old.event().getItem()!=item||!permittedOwner(old.player(),item)||!item.getPersistentDataContainer().isEmpty()
                    ||!old.proof().equals(port.proof(old.player(),old.origin().clone())))return;
            View now = port.capture(old.player());
            if (!sameBag(old.bag(),now)) return;
            var after=snapshot(old.player());var found=UpgradeRules.nativePickup(OPS,old.before(),after,now.contents(),now.heldSlot(),old.loot(),old.loot().getAmount());if(found.isEmpty())return;
            var actor=old.player().getUniqueId();var b=batches.get(actor);
            if(b!=null){if(b.denied||b.parts.size()>=16||b.parts.getFirst().receipt().tick()!=old.tick()||!sameBag(b.parts.getFirst().receipt().bag(),old.bag())||!b.parts.getLast().after().equals(old.before())){b.denied=true;return;}b.parts.add(new Full(old,after));return;}
            b=new Batch();b.parts.add(new Full(old,after));batches.put(actor,b);queued.put(actor,old.tick());final var scheduled=b;
            plugin.getServer().getScheduler().runTask(plugin,()->{if(batches.remove(actor,scheduled)&&!scheduled.denied)finishBatch(scheduled);});
        } catch (RuntimeException | LinkageError unknown) { /* No reroute. */ }
    }

    // Coalesce only a contiguous chain of checked vanilla receipts, not arbitrary inventory changes. One commit; no ground writes.
    private void finishBatch(Batch b){try{var first=b.parts.getFirst().receipt();var actor=first.player();var end=b.parts.getLast().after();if(!end.equals(snapshot(actor)))return;
        var out=new java.util.ArrayList<ItemStack>(end);var bag=first.bag().contents();int moved=0;
        for(var part:b.parts){var t=part.receipt();if(!usable(actor)||actor!=t.player()||actor.getGameMode()!=t.mode()||t.event().isCancelled()||!t.proof().equals(port.proof(actor,t.origin().clone()))||!port.ordinary(actor,t.loot().clone()))return;
            var op=UpgradeRules.nativePickup(OPS,t.before(),part.after(),bag,first.bag().heldSlot(),t.loot(),t.loot().getAmount());if(op.isEmpty())continue;var plan=op.get();
            for(int i=0;i<out.size();i++){var was=part.after().get(i);var next=plan.nextStorage().get(i);if(Objects.equals(was,next))continue;if(was==null)return;int delta=was.getAmount()-(next==null?0:next.getAmount());var total=out.get(i);if(delta<=0||total==null||!total.isSimilar(was)||total.getAmount()<delta)return;out.set(i,OPS.withCount(total,total.getAmount()-delta));}
            moved+=plan.moved();bag=plan.nextBag();}
        if(moved>0)finish(first,first.bag(),new UpgradeRules.PickupPlan<>(end,first.bag().contents(),java.util.Collections.unmodifiableList(out),bag,moved));
        }catch(RuntimeException|LinkageError unknown){/* leave all picked items in native inventory */}}
    private static boolean permittedOwner(Player p,Item i){var owner=i.getOwner();return owner==null||owner.equals(p.getUniqueId());}
    // Paper 26.3 exposes only the accepted count at EntityPickupItemEvent. A partial ground stack is NOT removed.
    // Verify the still-living exact leftover and the exact net gain on the next main-thread task, without writing that entity.
    private void partial(Pending old){try{var p=old.player();var item=old.event().getItem();if(!pending.remove(item.getUniqueId(),old)||ambiguous.containsKey(item.getUniqueId())||old.event().isCancelled()||!usable(p)||p.getGameMode()!=old.mode()||!item.isValid()||item.isDead()||!permittedOwner(p,item)||!item.getPersistentDataContainer().isEmpty()||!item.canPlayerPickup())return;
            int tick=plugin.getServer().getCurrentTick();if(tick!=old.tick()+1)return;var ground=item.getItemStack();if(ground.isEmpty()||ground.getAmount()!=old.event().getRemaining()||!ground.isSimilar(old.loot())||!old.proof().equals(port.proof(p,item.getLocation().clone()))||!old.proof().equals(port.proof(p,old.origin().clone())))return;
            var now=port.capture(p);if(!sameBag(old.bag(),now))return;var plan=UpgradeRules.nativePickup(OPS,old.before(),snapshot(p),now.contents(),now.heldSlot(),old.loot(),old.loot().getAmount());if(plan.isPresent())finish(old,now,plan.get());
        }catch(RuntimeException|LinkageError unknown){/* keep the actual native pickup unchanged */}}
    private void finish(Pending old, View expected, UpgradeRules.PickupPlan<ItemStack> plan) {
        try {
            if (!usable(old.player()) || old.mode()!=old.player().getGameMode()||old.event().isCancelled()
                    || !old.proof().equals(port.proof(old.player(),old.origin().clone()))
                    || !port.ordinary(old.player(), old.loot().clone())
                    || !plan.expectedStorage().equals(snapshot(old.player()))
                    || !sameBag(expected, port.capture(old.player()))) return;
            Result res = port.apply(old.player(), expected, plan);
            if (res == null || res == Result.QUARANTINED) plugin.getLogger().warning(
                    "DogBackpacks native pickup transfer deferred for canonical recovery.");
        } catch (RuntimeException | LinkageError unknown) {
            plugin.getLogger().warning("DogBackpacks native pickup reroute unavailable; no manual retry.");
        }
    }
    @EventHandler public void quit(PlayerQuitEvent e) {
        UUID p=e.getPlayer().getUniqueId();
        pending.values().removeIf(x -> x.player().getUniqueId().equals(p));
        ambiguous.values().removeIf(p::equals);
        queued.remove(p);batches.remove(p);
    }
    private static boolean usable(Player p) { return p.isOnline() && !p.isDead() && (p.getGameMode() == GameMode.SURVIVAL||p.getGameMode()==GameMode.CREATIVE); }
    private static boolean valid(View x) {
        return x != null && x.bag() != null && x.authority() != null && x.revision() >= 0
                && x.heldSlot() >= 0 && x.heldSlot() <= 36 && x.contents() != null;
    }
    private static boolean sameBag(View a, View b) {
        return valid(b) && a.bag().equals(b.bag()) && a.revision() == b.revision()
                && a.heldSlot() == b.heldSlot() && a.authority().equals(b.authority())
                && a.contents().equals(b.contents());
    }
    private static List<ItemStack> snapshot(Player p) {
        ItemStack[] items=p.getInventory().getStorageContents();
        if(items.length != 36) throw new IllegalStateException("Unexpected storage slot count");
        return Arrays.stream(items).map(x -> x == null || x.isEmpty() ? null : x.clone()).toList();
    }
}
