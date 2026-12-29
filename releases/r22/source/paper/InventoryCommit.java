package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.minecraft.world.item.ItemStack;
import java.util.*;
import java.io.IOException;

/**
 * A host binds one physical root and the participants of one operation under its
 * existing lease. The expected image always comes from that host, never a packet.
 * There is no second balance or high-water mark. Previews never publish.
 */
final class InventoryCommit {
    enum Kind { HAND, CHEST, GROUND }
    record Site(Kind kind, UUID host, int slot) {
        Site {
            Objects.requireNonNull(kind);
            Objects.requireNonNull(host);
            if (kind == Kind.HAND && (slot < 0 || slot > 8)
                || kind == Kind.CHEST && slot != 38 || kind == Kind.GROUND && slot != 36)
                throw new IllegalArgumentException("physical slot");
        }
    }

    record Image(Site site, ItemStack carrier, List<ItemStack> peers) {
        Image {
            Objects.requireNonNull(site);
            carrier = carrier.copy();
            peers = copy(peers);
        }
        public ItemStack carrier() { return carrier.copy(); }
        public List<ItemStack> peers() { return copy(peers); }
        private static List<ItemStack> copy(List<ItemStack> slots) {
            return slots.stream().map(ItemStack::copy).toList();
        }
        boolean matches(Image other) {
            if (other == null || !site.equals(other.site) || !ItemStack.matches(carrier, other.carrier)
                    || peers.size() != other.peers.size()) return false;
            for (int i=0; i<peers.size(); i++)
                if (!ItemStack.matches(peers.get(i), other.peers.get(i))) return false;
            return true;
        }
    }

    interface Host {
        Image read() throws IOException;
        /**
         * Publish both sides only if the source is still authoritative, its lease is
         * current, the destination is available and all expected values match.
         * Return false only for a known precondition failure. On ambiguous failure
         * retain the fence until readback/recovery. Never blindly replay writes.
         */
        boolean compareAndPublish(Image expected, Image next) throws IOException;
    }
    enum Result { COMMITTED, STALE, REJECTED, UNCHANGED, INDETERMINATE }
    private final BackpackEngine engine;
    private final ArmorFusion fusion;
    private final BackpackNbt codec;
    InventoryCommit(BackpackEngine engine, ArmorFusion fusion, BackpackNbt codec) {
        this.engine=engine;
        this.fusion=fusion;
        this.codec=codec;
    }
    private ItemStack inner(Image image) {
        var carrier=image.carrier();
        return ArmorFusion.isFused(carrier) ? fusion.bag(carrier) : carrier;
    }

    /** Used by both native write hooks, never by an item preview. Unchanged
     * root is valid only for a gesture inside the player's own slots. */
    interface Reserve<T> { T reserve(ItemStack before, ItemStack after); }
    static boolean validTransition(ItemStack before, ItemStack after, boolean allowUnchanged) {
        var old=NmsMenuData.read(before); var next=NmsMenuData.read(after);
        if (!old.instance().equals(next.instance()) || !old.owner().equals(next.owner())) return false;
        if (allowUnchanged && next.revision()==old.revision()) return ItemStack.matches(before,after);
        return old.revision()!=Long.MAX_VALUE && next.revision()==old.revision()+1;
    }
    static <T> T reserveNative(ItemStack before, ItemStack after, Reserve<T> reserve) {
        if (!validTransition(before,after,true)) throw new IllegalStateException("invalid inventory version transition");
        return Objects.requireNonNull(reserve.reserve(before,after));
    }

    private Result publish(Host host, Image before, Image after) {
        if (!validTransition(inner(before),inner(after),false) || before.peers.size()!=after.peers.size()) return Result.REJECTED;
        try {
            if (!host.compareAndPublish(before,after)) return Result.STALE;
        } catch (IOException | RuntimeException failure) {
            // The host still owns the fence. The commit point might have passed.
        }
        try {
            Image observed=host.read();
            if (after.matches(observed)) return Result.COMMITTED;
            if (before.matches(observed)) return Result.UNCHANGED;
        } catch (IOException | RuntimeException unavailable) {
            // Caller must hand ambiguous ownership back to the host for recovery.
        }
        return Result.INDETERMINATE;
    }

    /** Peer slots 0..35 plus cursor 36. The bound hand position is represented once. */
    private static final class Stage implements BackpackEngine.Storage {
        final Site site;
        final List<ItemStack> slots;
        ItemStack carrier;
        Stage(Image in) {
            site=in.site;
            slots=new ArrayList<>(in.peers());
            carrier=in.carrier();
        }
        public int heldSlot() { return site.kind==Kind.HAND?site.slot:36; }
        public ItemStack get(int i) {
            if (i==site.slot) return carrier.copy();
            return i>=0 && i<36 ? slots.get(i).copy() : ItemStack.EMPTY;
        }
        public void set(int i, ItemStack item) {
            if (i==site.slot) carrier=item.copy();
            else if (i>=0 && i<36) slots.set(i,item.copy());
            else throw new IllegalArgumentException("unbound equipment");
        }
        public ItemStack cursor() { return slots.get(36).copy(); }
        public void cursor(ItemStack x) { slots.set(36,x.copy()); }
    }
    private interface Operation {
        BackpackEngine.Result apply(BackpackEngine.Session session, BackpackEngine.Storage storage);
    }
    private Result stage(Host host, Image before, UUID actor, Operation operation) {
        if (before.peers.size()!=37 || before.site.kind==Kind.HAND
                && !before.peers.get(before.site.slot).isEmpty()) return Result.REJECTED;
        var raw=new Stage(before);
        if (before.site.kind==Kind.GROUND && ArmorFusion.isFused(raw.carrier)) return Result.REJECTED;
        BackpackEngine.Storage view=before.site.kind==Kind.GROUND ? raw :
            new ArmorBagStorage(raw,fusion,()->41,raw.heldSlot(),before.site.slot,ArmorFusion.isFused(raw.carrier));
        var opened=engine.open(actor,view);
        if (!opened.ok()) return Result.REJECTED;
        try {
            var result=operation.apply(opened.session(),view);
            if (!result.ok()) return Result.REJECTED;
            var after=new Image(raw.site,raw.carrier,raw.slots);
            if (before.matches(after)) return Result.UNCHANGED;
            return publish(host,before,after);
        } finally { engine.close(opened.session()); }
    }

    Result menu(Host host,Image before,UUID actor,long revision,MenuRules.Request request) {
        return stage(host,before,actor,(session,view)->engine.submit(session,view,revision,request));
    }
    Result click(Host host,Image before,UUID actor,long revision,MenuRules.Request request,
                 boolean right,ItemStack shown,ItemStack cursor) {
        return stage(host,before,actor,(session,view)->engine.cursor(session,view,revision,request,right,shown,cursor));
    }

    Result disc(Host host,Image before,UUID actor,long revision,PortableDiscSlot.Change change,
                java.util.function.BooleanSupplier permit) {
        return stage(host,before,actor,(session,view)->
            engine.submitDisc(session,view,revision,change,permit).transaction());
    }

    Result module(Host host,Image before,UUID actor,long revision,CarriedModules.Change change,
                  java.util.function.BooleanSupplier permit) {
        return stage(host,before,actor,(session,view)->
            engine.submitModule(session,view,revision,change,permit).transaction());
    }

    Result upgrade(Host host,Image before,UUID actor,long revision,
                   cn.bigblackdog.backpacks.menu.CapacityRecipes recipe,
                   java.util.function.BooleanSupplier permit) {
        if (ArmorFusion.isFused(before.carrier)) return Result.REJECTED;
        return stage(host,before,actor,(session,view)->{
            var shown=new ArrayList<ItemStack>(36);
            for(int slot=0;slot<36;slot++) shown.add(view.get(slot));
            return engine.menuUpgrade(session,view,revision,recipe,shown,permit);
        });
    }

    /** Move an already picked-up stack from one real inventory slot into an empty bag slot. */
    Result pickup(Host host,Image before,UUID actor,int source,int destination) {
        if (before.site.kind==Kind.GROUND || source<0 || source>=36
                || before.site.slot==source) return Result.REJECTED;
        return stage(host,before,actor,(session,view)->{
            var snap=engine.snapshot(session,view);
            var player=new ArrayList<>(snap.player());
            var bag=new ArrayList<>(snap.bag());
            var stack=player.get(source);
            if (stack.isEmpty() || destination<0 || destination>=bag.size() || !bag.get(destination).isEmpty())
                return new BackpackEngine.Result(false,BackpackEngine.Refusal.INVALID_REQUEST,"",0,session.revision(),List.of());
            player.set(source,ItemStack.EMPTY);
            bag.set(destination,stack.copy());
            return engine.submitPickup(session,view,session.revision(),snap.player(),snap.bag(),player,bag,stack.getCount());
        });
    }

    /** The native caller supplies a validated route, cap, event filter and joint chunk lease. */
    Result hopper(Host host, Image before, GroundHopper65Core.Route route, int amount, int cap,
                  java.util.function.IntPredicate allowed) {
        if (before.site.kind!=Kind.GROUND || before.peers.size()!=5 || ArmorFusion.isFused(before.carrier)) return Result.REJECTED;
        var plan=GroundHopper65Core.plan(route,before.carrier(),before.peers(),amount,cap,allowed,engine::acceptable);
        if (plan.isEmpty()) return Result.UNCHANGED;
        var p=plan.get();
        return publish(host,before,new Image(before.site,p.afterRoot(),p.afterHopper()));
    }

    /** One bound source entity. The existing admission and debit lease belong to the host. */
    Result radius(Host host, Image before, GroundRadius62Core.Target target,
                  GroundRadius62Core.Origin source, GroundRadius62Core.Filter filter) {
        if (before.site.kind!=Kind.GROUND || !before.site.host.equals(target.placement())
                || before.peers.size()!=1 || ArmorFusion.isFused(before.carrier)) return Result.REJECTED;
        var item=before.peers().getFirst();
        var plan=GroundRadius62Core.plan(target,before.carrier(),source,item,filter,codec,engine::acceptable);
        if (plan.isEmpty()) return Result.UNCHANGED;
        var p=plan.get();
        if (p.amount()<1 || p.amount()>item.getCount()) return Result.REJECTED;
        item.shrink(p.amount());
        return publish(host,before,new Image(before.site,p.after(),List.of(item.isEmpty()?ItemStack.EMPTY:item)));
    }

    /** Transfer the sole root. The peer is the physical shell slot used on split/recombine. */
    Result move(Host host, Image before, Site to, boolean combine) {
        if (before.site.equals(to) || before.peers.size()!=1 || combine && to.kind==Kind.GROUND) return Result.REJECTED;
        boolean fused=ArmorFusion.isFused(before.carrier);
        if (before.site.kind==Kind.GROUND && fused) return Result.REJECTED;
        var shell=before.peers().getFirst();
        var root=inner(before);
        var state=NmsMenuData.read(root);
        if (state.revision()==Long.MAX_VALUE) return Result.REJECTED;
        var next=NmsMenuData.reencode(root,state.revision()+1,state.slots());
        if (fused && combine) next=fusion.replaceBag(before.carrier(),root,next);
        else if (fused) {
            if (!shell.isEmpty()) return Result.REJECTED;
            shell=fusion.split(before.carrier()).armor();
        } else if (combine) {
            if (shell.isEmpty()) return Result.REJECTED;
            next=fusion.combine(shell,next);
            shell=ItemStack.EMPTY;
        }
        return publish(host,before,new Image(to,next,List.of(shell)));
    }
}
