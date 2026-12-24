package cn.bigblackdog.backpacks.upgrades.highcapacity;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Detached rules for one canonical placed bag; a menu page or block marker holds no storage. */
public final class PlacedBank {
    private PlacedBank() {}

    public enum Tier {
        LEATHER(27,1), COPPER(36,1), IRON(45,2), GOLD(54,3), DIAMOND(63,5), NETHERITE(81,7);
        public final int capacity, upgradeSlots;
        Tier(int capacity,int upgradeSlots) { this.capacity=capacity; this.upgradeSlots=upgradeSlots; }
    }
    public record Site(UUID world,int x,int y,int z) {
        public Site { Objects.requireNonNull(world); }
        public boolean sameChunk(Site b) {
            return world.equals(b.world) && (x>>4)==(b.x>>4) && (z>>4)==(b.z>>4);
        }
    }
    public record Marker(UUID bag, UUID owner, Site at) {
        public Marker { Objects.requireNonNull(bag); Objects.requireNonNull(owner); Objects.requireNonNull(at); }
    }
    /** Full server-supplied item identity, sans count. components is opaque to this module. */
    public record Stack(String itemKey, String components, int count, int max) {
        public static final Stack EMPTY=new Stack("minecraft:air","",0,0);
        public Stack {
            Objects.requireNonNull(itemKey); Objects.requireNonNull(components);
            if (itemKey.length()>128 || !itemKey.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                    || components.length()>8192 || components.indexOf('\0')>=0
                    || count<0 || count>max || max>99
                    || (count==0 && (!"minecraft:air".equals(itemKey) || !components.isEmpty() || max!=0))
                    || (count>0 && ("minecraft:air".equals(itemKey) || max<1))) throw new IllegalArgumentException("stack");
        }
        public boolean empty() { return count==0; }
        public boolean similar(Stack x) { return itemKey.equals(x.itemKey) && components.equals(x.components) && max==x.max; }
        public Stack withCount(int next) { return next==0 ? EMPTY : new Stack(itemKey,components,next,max); }
    }
    /** Immutable authoritative state exposed only through one Store. */
    public record Bag(Marker marker, Tier tier, List<Stack> items) {
        public Bag {
            Objects.requireNonNull(marker); Objects.requireNonNull(tier);
            items=List.copyOf(items);
            if(items.size()!=tier.capacity) throw new IllegalArgumentException("capacity");
        }
        /** Read-only view for a menu; 45 data cells maximum per page. */
        public List<Stack> page(int page) {
            if (page<0 || page>(items.size()-1)/45) throw new IllegalArgumentException("page");
            return List.copyOf(items.subList(page*45,Math.min(items.size(),page*45+45)));
        }
    }
    /**
     * The trusted counterpart in the SAME proven durable commit domain as the bag.
     * This is not permission to shadow a regular Paper hopper in a second persistent store.
     */
    public record Peer(Site site, List<Stack> items, long lastEpoch, long nextTick) {
        public Peer {
            Objects.requireNonNull(site); items=List.copyOf(items);
            if(items.size()!=5||lastEpoch < -1||nextTick<0) throw new IllegalArgumentException("peer");
        }
    }
    public record Image(long revision, Bag bag, Peer peer) {
        public Image {
            Objects.requireNonNull(bag); Objects.requireNonNull(peer);
            if(revision<0||!bag.marker.at.sameChunk(peer.site)) throw new IllegalArgumentException("domain");
        }
    }
    public enum Direction { INTO_BAG, OUT_OF_BAG }
    public enum Result { APPLIED, DENIED, NO_SPACE, NOT_READY, CONFLICT, STORAGE_UNCERTAIN }
    @FunctionalInterface public interface Permit {
        /** Fail closed for unloaded inventory, unknown claims, world, item legality or revoked fence.
         * Called before planning and inside the final storage commit fence. Never load a chunk. */
        boolean allow(Image expected, Direction direction, Stack item);
    }
    public interface Store {
        Image read(UUID bagId);
        /** Compare expected and publish both sides together, or neither. Guard sees this exact preimage.
         * Callers may not take recovered contents if a persistent commit outcome is uncertain. */
        Result commit(Image expected, Image next, java.util.function.BooleanSupplier guard);
    }
    public static boolean geometry(Site bag,Site hopper,Direction dir) {
        if(!bag.sameChunk(hopper)) return false;
        long dx=(long)bag.x-hopper.x,dy=(long)bag.y-hopper.y,dz=(long)bag.z-hopper.z;
        if(dir==Direction.OUT_OF_BAG) return dx==0 && dz==0 && dy==1; // hopper sucks from above.
        return (Math.abs(dx)+Math.abs(dz)==1 && dy==0) || (dx==0 && dz==0 && dy==-1);
    }

    /**
     * One item per ordinary due hopper pulse, no scan or secondary timer.
     * The backing store must provide a SAME-domain two-sided commit (unavailable
     * for a vanilla hopper backed by a separately saved disk record).
     */
    public static Result hop(Store store,UUID bagId,long expectedRevision,Direction dir,int sourceSlot,
                             long tickEpoch,long tick,boolean vanillaDue,boolean allowedByNative,Permit permit) {
        if(!vanillaDue||!allowedByNative||dir==null||tickEpoch<0||tick<0||tick>Long.MAX_VALUE-8) return Result.NOT_READY;
        try {
            Image old=store.read(bagId);
            if(old==null||old.revision!=expectedRevision||old.revision==Long.MAX_VALUE) return Result.CONFLICT;
            if(!geometry(old.bag.marker.at,old.peer.site,dir)) return Result.DENIED;
            if(old.peer.lastEpoch==tickEpoch && tick<old.peer.nextTick) return Result.NOT_READY;
            boolean pushed=dir==Direction.INTO_BAG;
            List<Stack> source=pushed?old.peer.items:old.bag.items, target=pushed?old.bag.items:old.peer.items;
            if(sourceSlot<0||sourceSlot>=source.size()) return Result.DENIED;
            Stack x=source.get(sourceSlot);
            if(x.empty()||!permit.allow(old,dir,x)) return Result.DENIED;
            int to=targetSlot(target,x);
            if(to<0) return Result.NO_SPACE;
            List<Stack> newSource=new ArrayList<>(source),newTarget=new ArrayList<>(target);
            newSource.set(sourceSlot,x.withCount(x.count()-1));
            Stack prev=target.get(to);
            newTarget.set(to,x.withCount(prev.count()+1));
            Image next=new Image(old.revision+1,
                    new Bag(old.bag.marker,old.bag.tier,pushed?newTarget:newSource),
                    new Peer(old.peer.site,pushed?newSource:newTarget,tickEpoch,tick+8));
            return store.commit(old,next,()->permit.allow(old,dir,x));
        } catch (RuntimeException | LinkageError unavailable) {
            return Result.STORAGE_UNCERTAIN;
        }
    }

    /** Normal menu mutation using the same store, with an exact expected revision. */
    public static Result moveSlot(Store store,UUID bagId,UUID user,long expected,int from,int to,
                                  java.util.function.BooleanSupplier allowed) {
        try {
            Image old=store.read(bagId);
            if(old==null||old.revision!=expected||old.revision==Long.MAX_VALUE) return Result.CONFLICT;
            if(!old.bag.marker.owner.equals(user)||!allowed.getAsBoolean()||from==to||from<0||to<0
                    ||from>=old.bag.items.size()||to>=old.bag.items.size()) return Result.DENIED;
            Stack a=old.bag.items.get(from), b=old.bag.items.get(to);
            if(a.empty()||(!b.empty()&&!a.similar(b))) return Result.DENIED;
            if(!b.empty()&&a.count()+b.count()>a.max()) return Result.NO_SPACE;
            List<Stack> next=new ArrayList<>(old.bag.items);
            next.set(from,Stack.EMPTY); next.set(to,a.withCount(a.count()+b.count()));
            return store.commit(old,new Image(old.revision+1,new Bag(old.bag.marker,old.bag.tier,next),old.peer),allowed);
        } catch (RuntimeException | LinkageError unavailable) {
            return Result.STORAGE_UNCERTAIN;
        }
    }
    private static int targetSlot(List<Stack> items,Stack v) {
        int empty=-1;
        for(int i=0;i<items.size();i++) {
            Stack s=items.get(i);
            if(s.empty()){if(empty<0)empty=i;}
            else if(v.similar(s)&&s.count()<s.max())return i;
        }
        return empty;
    }
}
