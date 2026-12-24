package cn.bigblackdog.backpacks.upgrades;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Detached, platform-free rules; never changes any inventory in place. */
public final class UpgradeRules {
    private UpgradeRules() {}

    public interface Stacks<T> {
        boolean empty(T stack);
        int count(T stack);
        int max(T stack);
        boolean similar(T a, T b);
        T withCount(T stack, int count); // Detached result; count==0 produces empty.
        T copy(T stack);
    }

    public record PickupPlan<T>(List<T> expectedStorage, List<T> expectedBag,
                                List<T> nextStorage, List<T> nextBag, int moved) {}

    /**
     * Relocate the exact amount already picked up by the native server.
     * The pickup receipt comes from the native completed path, not a radius scan.
     * When the pickup or capacity is ambiguous, no relocation is proposed.
     */
    public static <T> Optional<PickupPlan<T>> nativePickup(Stacks<T> stacks,
            List<T> before, List<T> after, List<T> bag, int heldSlot, T picked, int received) {
        Objects.requireNonNull(stacks);
        if (before.size() != 36 || after.size() != 36 || bag.isEmpty() || bag.size() > 256
                || heldSlot < 0 || heldSlot > 36 || stacks.empty(picked) || received <= 0
                || !valid(stacks, picked) || received != stacks.count(picked)) return Optional.empty();
        List<T> newStorage = copy(stacks, after);
        List<T> newBag = copy(stacks, bag);
        int gained = 0;
        for (int i = 0; i < after.size(); i++) {
            T a = before.get(i), b = after.get(i);
            if (!valid(stacks, a) || !valid(stacks, b)) return Optional.empty();
            if (equal(stacks, a, b)) continue;
            if (i == heldSlot || stacks.empty(b) || !stacks.similar(b, picked)
                    || (!stacks.empty(a) && !stacks.similar(a, b))) return Optional.empty();
            int original = stacks.empty(a) ? 0 : stacks.count(a);
            int delta = stacks.count(b) - original;
            if (delta <= 0 || delta > received - gained) return Optional.empty();
            gained += delta;
            newStorage.set(i, original == 0 ? stacks.withCount(b, 0) : stacks.copy(a));
        }
        if (gained != received) return Optional.empty();
        for (T piece : bag) if (!valid(stacks, piece)) return Optional.empty();
        int left = received;
        for (int i = 0; i < bag.size() && left != 0; i++) {
            T dest = bag.get(i);
            if (stacks.empty(dest) || !stacks.similar(dest, picked)) continue;
            int put = Math.min(left, Math.min(stacks.max(dest), stacks.max(picked)) - stacks.count(dest));
            if (put <= 0) continue;
            newBag.set(i, stacks.withCount(dest, stacks.count(dest) + put));
            left -= put;
        }
        for (int i = 0; i < bag.size() && left != 0; i++) {
            if (!stacks.empty(bag.get(i))) continue;
            int put = Math.min(left, stacks.max(picked));
            newBag.set(i, stacks.withCount(picked, put));
            left -= put;
        }
        int moved=received-left;if(moved<=0)return Optional.empty();
        if(left!=0){ // Capacity can be smaller than the actual pickup. Never debit pre-existing inventory.
            newStorage=copy(stacks,after);int debit=moved;
            for(int i=0;i<after.size()&&debit>0;i++){T a=before.get(i),b=after.get(i);if(equal(stacks,a,b))continue;int delta=stacks.count(b)-(stacks.empty(a)?0:stacks.count(a));int n=Math.min(delta,debit);
                newStorage.set(i,stacks.withCount(b,stacks.count(b)-n));debit-=n;}if(debit!=0)return Optional.empty();
        }
        return Optional.of(new PickupPlan<>(freeze(copy(stacks, after)), freeze(copy(stacks, bag)),
                freeze(newStorage), freeze(newBag), moved));
    }
    private static <T> boolean valid(Stacks<T> s, T x) {
        return s.empty(x) || (s.count(x) > 0 && s.max(x) > 0 && s.max(x) <= 99 && s.count(x) <= s.max(x));
    }
    private static <T> boolean equal(Stacks<T> s, T a, T b) {
        if (s.empty(a) || s.empty(b)) return s.empty(a) && s.empty(b);
        return s.count(a) == s.count(b) && s.similar(a,b);
    }
    private static <T> List<T> copy(Stacks<T> s, List<T> items) {
        List<T> clone = new ArrayList<>(items.size());
        for (T x : items) clone.add(s.copy(x));
        return clone;
    }
    private static <T> List<T> freeze(List<T> items) { return Collections.unmodifiableList(items); }
}
