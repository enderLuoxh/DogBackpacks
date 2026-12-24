package cn.bigblackdog.backpacks.menu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Detached NMS-friendly planning; returns no writable Paper inventory references. */
public final class MenuRules<T> {
    public static final int PLAYER = 36;
    public enum Tier {
        LEATHER("背包",27,1), COPPER("铜制背包",36,1), IRON("铁制背包",45,2),
        GOLD("金制背包",54,3), DIAMOND("钻石背包",63,5), NETHERITE("下界合金背包",81,7);
        public final String label;
        public final int slots, modules;
        Tier(String label,int slots,int modules) { this.label=label; this.slots=slots; this.modules=modules; }
        public Tier next() { return this == NETHERITE ? this : values()[ordinal()+1]; }
    }
    public enum Color {
        UNDYED, WHITE, ORANGE, MAGENTA, LIGHT_BLUE, YELLOW, LIME, PINK, GRAY,
        LIGHT_GRAY, CYAN, PURPLE, BLUE, BROWN, GREEN, RED, BLACK
    }
    public enum Filter { ALL, EXISTING, REMEMBERED }
    public enum Action { DEPOSIT, TAKE, SORT, STORE_ALL, RESTOCK, LOCK, REMEMBER, UPGRADE, DYE }
    public record Request(Action action, int slot, boolean single, Filter filter, String query) {
        public Request {
            Objects.requireNonNull(action); Objects.requireNonNull(filter);
            query = normalize(query);
        }
    }
    public record Profile(Tier tier, Color color, Set<Integer> locked, Map<Integer,String> remembered) {
        public Profile {
            Objects.requireNonNull(tier); Objects.requireNonNull(color);
            locked = Set.copyOf(locked); remembered = Map.copyOf(remembered);
            for (int pos : locked) check(pos, tier.slots);
            for (var e : remembered.entrySet()) {
                check(e.getKey(), tier.slots);
                if (!e.getValue().matches("[a-z0-9_.-]{1,32}:[a-z0-9_/.-]{1,90}")) {
                    throw new IllegalArgumentException("invalid memory key");
                }
            }
        }
        public static Profile defaults() { return new Profile(Tier.LEATHER, Color.UNDYED, Set.of(), Map.of()); }
    }
    public record Snapshot<T>(long revision, int held, Profile profile, List<T> bag, List<T> player, T wornRoot) {
        public Snapshot(long revision,int held,Profile profile,List<T> bag,List<T> player){
            this(revision,held,profile,bag,player,null);
        }
        public T root(){return held==PLAYER?wornRoot:player.get(held);}
        public Snapshot {
            if (revision < 0) throw new IllegalArgumentException("revision");
            Objects.requireNonNull(profile);
            bag = List.copyOf(bag); player = List.copyOf(player);
            if(held==PLAYER){Objects.requireNonNull(wornRoot,"independent worn root");}
            else {check(held,PLAYER);if(wornRoot!=null)throw new IllegalArgumentException("ambiguous root");}
            if (bag.size() != profile.tier.slots || player.size() != PLAYER) throw new IllegalArgumentException("shape");
        }
    }
    public record Plan<T>(Snapshot<T> expected, Snapshot<T> proposed, int moved) {
        public boolean changed() { return expected.revision() != proposed.revision(); }
    }

    public interface Items<T> {
        T empty();
        boolean empty(T item);
        int count(T item);
        int max(T item);
        boolean same(T a, T b);
        /** Must create a fresh detached value; never change item. */
        T count(T item, int next);
        String key(T item);
        /** Search text may include display name. The namespaced material key is always searched. */
        default String search(T item) { return key(item); }
        /** Must reject nesting, protected clocks and any fail-closed plugin dependencies. */
        boolean storable(T item);
        /** Server-configured, verified token rule; don't identify items by names/lore. */
        boolean upgrade(T item, Tier next);
        /** Return null for disallowed, non-vanilla or otherwise protected dyes. */
        Color dye(T item);
    }

    private final Items<T> items;
    public MenuRules(Items<T> items) { this.items = Objects.requireNonNull(items); }

    public Plan<T> plan(Snapshot<T> state, Request request) {
        var bag = new ArrayList<>(state.bag);
        var player = new ArrayList<>(state.player);
        Profile original = state.profile;
        Profile profile = original;
        for (T item : bag) if (!items.empty(item)) validate(item);
        for (T item : player) if (!items.empty(item)) validate(item);
        var act = request.action;
        int slot = request.slot;
        int moved = 0;
        boolean sorted = false;
        switch (act) {
            case DEPOSIT -> {
                if (playerSlot(slot, state)) moved = deposit(bag, player, profile, slot, request.single);
            }
            case TAKE -> {
                if (valid(slot, bag.size()) && !profile.locked.contains(slot)) {
                    T source = bag.get(slot);
                    if (!items.empty(source)) {
                        int limit = request.single ? 1 : items.count(source);
                        moved = offerPlayer(player, state.held, source, limit, true);
                        if (moved > 0) bag.set(slot, left(source, moved));
                    }
                }
            }
            case SORT -> sorted = sort(bag, profile);
            case STORE_ALL -> {
                for (int p = 0; p < player.size(); p++) {
                    if (p == state.held) continue;
                    T source = player.get(p);
                    if (items.empty(source) || !matches(source, request.query)) continue;
                    if (request.filter == Filter.EXISTING && !existing(bag, source)) continue;
                    if (request.filter == Filter.REMEMBERED && !profile.remembered.containsValue(items.key(source))) continue;
                    moved += deposit(bag, player, profile, p, false);
                }
            }
            case RESTOCK -> {
                for (int p = 0; p < bag.size(); p++) {
                    if (profile.locked.contains(p)) continue;
                    T source = bag.get(p);
                    if (items.empty(source) || !matches(source, request.query)) continue;
                    if (request.filter == Filter.REMEMBERED && !profile.remembered.containsValue(items.key(source))) continue;
                    int add = offerPlayer(player, state.held, source, items.count(source), false);
                    if (add > 0) bag.set(p, left(source, add));
                    moved += add;
                }
            }
            case LOCK -> {
                if (valid(slot, bag.size())) {
                    var lock = new HashSet<>(profile.locked);
                    if (!lock.add(slot)) lock.remove(slot);
                    profile = new Profile(profile.tier, profile.color, lock, profile.remembered);
                }
            }
            case REMEMBER -> {
                if (valid(slot, bag.size()) && !profile.locked.contains(slot)) {
                    var memory = new HashMap<>(profile.remembered);
                    if (memory.remove(slot) != null) {
                        profile = new Profile(profile.tier, profile.color, profile.locked, memory);
                    } else if (!items.empty(bag.get(slot))) {
                        memory.put(slot, items.key(bag.get(slot)));
                        profile = new Profile(profile.tier, profile.color, profile.locked, memory);
                    }
                }
            }
            case UPGRADE -> {
                if (playerSlot(slot, state) && profile.tier.next() != profile.tier) {
                    T source = player.get(slot);
                    Tier next = profile.tier.next();
                    if (!items.empty(source) && items.storable(source) && items.upgrade(source, next)) {
                        while (bag.size() < next.slots) bag.add(items.empty());
                        profile = new Profile(next, profile.color, profile.locked, profile.remembered);
                        player.set(slot, left(source, 1)); moved = 1;
                    }
                }
            }
            case DYE -> {
                if (playerSlot(slot, state)) {
                    T source = player.get(slot);
                    Color color = items.empty(source) || !items.storable(source) ? null : items.dye(source);
                    if (color != null && color != Color.UNDYED && color != profile.color) {
                        profile = new Profile(profile.tier, color, profile.locked, profile.remembered);
                        player.set(slot, left(source, 1)); moved = 1;
                    }
                }
            }
        }
        if (moved == 0 && !sorted && original.equals(profile)) return new Plan<>(state, state, 0);
        return new Plan<>(state, new Snapshot<>(Math.incrementExact(state.revision), state.held, profile, bag, player, state.wornRoot), moved);
    }

    private static boolean valid(int pos, int size) { return pos >= 0 && pos < size; }
    private static void check(int pos, int size) {
        if (!valid(pos, size)) throw new IllegalArgumentException("slot out of range");
    }
    private static boolean playerSlot(int pos, Snapshot<?> state) { return valid(pos, PLAYER) && pos != state.held; }

    public static String normalize(String query) {
        if (query == null) return "";
        String clean = query.strip().toLowerCase(Locale.ROOT);
        if (clean.length() > 64 || clean.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("invalid search");
        }
        return clean;
    }
    public boolean matches(T source, String query) {
        return query.isEmpty() || items.key(source).toLowerCase(Locale.ROOT).contains(query)
                || items.search(source).toLowerCase(Locale.ROOT).contains(query);
    }
    public boolean empty(T item) { return items.empty(item); }
    private void validate(T item) {
        int count = items.count(item), max = items.max(item);
        if (max < 1 || max > 99 || count < 1 || count > max) throw new IllegalArgumentException("invalid stack");
    }
    private boolean existing(List<T> bag, T source) {
        return bag.stream().anyMatch(target -> !items.empty(target) && items.same(target, source));
    }
    private T left(T source, int taken) {
        return taken == items.count(source) ? items.empty() : items.count(source, items.count(source) - taken);
    }
    private boolean allowed(Profile profile, int slot, T source) {
        String memory = profile.remembered.get(slot);
        return !profile.locked.contains(slot) && (memory == null || memory.equals(items.key(source)));
    }
    private int deposit(List<T> bag, List<T> player, Profile profile, int slot, boolean single) {
        T source = player.get(slot);
        if (items.empty(source) || !items.storable(source)) return 0;
        int want = single ? 1 : items.count(source), left = want;
        for (int i = 0; i < bag.size() && left > 0; i++) {
            T target = bag.get(i);
            if (!allowed(profile, i, source) || items.empty(target) || !items.same(target, source)) continue;
            int add = Math.min(left, items.max(target) - items.count(target));
            if (add > 0) bag.set(i, items.count(target, items.count(target) + add));
            left -= add;
        }
        // Reserve the remembered empty slot for its own item before consuming ordinary space.
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = 0; i < bag.size() && left > 0; i++) {
                if (profile.remembered.containsKey(i) != (pass == 0) || !allowed(profile, i, source)
                        || !items.empty(bag.get(i))) continue;
                int add = Math.min(left, items.max(source));
                bag.set(i, items.count(source, add)); left -= add;
            }
        }
        int moved = want - left;
        if (moved > 0) player.set(slot, left(source, moved));
        return moved;
    }
    private int offerPlayer(List<T> player, int held, T source, int limit, boolean emptySlots) {
        int left = limit;
        for (int i = 0; i < player.size() && left > 0; i++) {
            T target = player.get(i);
            if (i == held || items.empty(target) || !items.same(target, source)) continue;
            int add = Math.min(left, items.max(target) - items.count(target));
            if (add > 0) player.set(i, items.count(target, items.count(target) + add));
            left -= add;
        }
        if (emptySlots) {
            for (int i = 0; i < player.size() && left > 0; i++) {
                if (i == held || !items.empty(player.get(i))) continue;
                int add = Math.min(left, items.max(source));
                player.set(i, items.count(source, add)); left -= add;
            }
        }
        return limit - left;
    }
    private void mergeForSort(List<T> contents, T source) {
        int remaining = items.count(source), limit = items.max(source);
        if (limit > 1) {
            for (int i = 0; i < contents.size() && remaining > 0; i++) {
                T target = contents.get(i);
                int count = items.count(target);
                if (count >= limit || items.max(target) != limit || !items.same(target, source)) continue;
                int add = Math.min(remaining, limit - count);
                contents.set(i, items.count(target, count + add));
                remaining -= add;
            }
        }
        if (remaining == items.count(source)) contents.add(source);
        else if (remaining > 0) contents.add(items.count(source, remaining));
    }

    private boolean sort(List<T> bag, Profile profile) {
        List<Integer> free = new ArrayList<>();
        List<T> contents = new ArrayList<>();
        for (int i = 0; i < bag.size(); i++) {
            if (profile.locked.contains(i) || profile.remembered.containsKey(i)) continue;
            free.add(i);
            T source = bag.get(i);
            if (!items.empty(source)) mergeForSort(contents, source);
        }
        contents.sort(Comparator.comparing(items::key).thenComparing(items::search));
        boolean changed = false;
        for (int i = 0; i < free.size(); i++) {
            int slot = free.get(i);
            T next = i < contents.size() ? contents.get(i) : items.empty();
            T old = bag.get(slot);
            boolean identical = items.empty(old) ? items.empty(next)
                    : !items.empty(next) && items.same(old, next) && items.count(old) == items.count(next);
            if (!identical) { bag.set(slot, next); changed = true; }
        }
        return changed;
    }
}
