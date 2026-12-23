package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.component.CustomData;

/**
 * One optional record lives in the backpack root's custom data, not in any of
 * the tier's ordinary slots. It therefore survives normal slot moves without
 * changing capacity, and a full ordinary inventory cannot make it disappear.
 */
final class PortableDiscSlot {
    static final String KEY = "dogbackpacks_portable_disc_v1";

    record Change(boolean store, int source, ItemStack expected) {
        Change {
            if (!store && (source != -1 || (expected != null && !expected.isEmpty()))) {
                throw new IllegalArgumentException("invalid disc removal");
            }
            expected = expected == null || expected.isEmpty() ? ItemStack.EMPTY : expected.copy();
        }
        static Change store(int source, ItemStack expected) {
            return new Change(true, source, expected);
        }
        static Change take() { return new Change(false, -1, ItemStack.EMPTY); }
    }

    record Outcome(ItemStack root, List<ItemStack> next, String message) { }

    private PortableDiscSlot() { }

    static boolean validOriginalDisc(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getCount() != 1) return false;
        try {
            var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (key == null || !"minecraft".equals(key.getNamespace())
                    || !key.getPath().startsWith("music_disc_")) return false;
            if (JukeboxSong.fromStack(stack).isEmpty()) return false;
            return ItemStack.matches(stack, new ItemStack(stack.getItem(), 1));
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** Invalid stored data is an error, never silently treated as an empty dedicated slot. */
    static ItemStack read(ItemStack root, BackpackNbt codec) {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(codec, "codec");
        CompoundTag raw = root.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!raw.contains(KEY)) return ItemStack.EMPTY;
        ItemStack decoded;
        try {
            decoded = codec.decodeItem(Objects.requireNonNull(raw.get(KEY), "disc tag"));
        } catch (RuntimeException | LinkageError invalid) {
            throw new IllegalArgumentException("invalid portable disc tag", invalid);
        }
        if (!validOriginalDisc(decoded)) throw new IllegalArgumentException("invalid portable disc item");
        return decoded.copy();
    }

    static Outcome plan(List<ItemStack> before, int held, long revision,
                        Change change, BackpackNbt codec) {
        Objects.requireNonNull(change, "change");
        Objects.requireNonNull(codec, "codec");
        if (before == null || before.size() != BackpackEngine.ledgerSize(held)
                || held < 0 || held > BackpackEngine.PLAYER_SLOTS) {
            throw new IllegalArgumentException("无效的玩家物品栏或主手槽");
        }
        ItemStack root = before.get(held);
        NmsMenuData.Bag bag = NmsMenuData.read(root);
        if (bag.revision() != revision) throw new IllegalArgumentException("背包已变化");
        ItemStack stored = read(root, codec);
        List<ItemStack> next = new ArrayList<>(BackpackEngine.PLAYER_SLOTS);
        for (ItemStack stack : before) next.add(stack == null ? ItemStack.EMPTY : stack.copy());
        String note;
        if (change.store()) {
            if (!stored.isEmpty()) throw new IllegalArgumentException("唱片专用槽已经有一张唱片，未替换。");
            if (change.source() < 0 || change.source() >= BackpackEngine.PLAYER_SLOTS
                    || change.source() == held) {
                throw new IllegalArgumentException("唱片来源槽无效。");
            }
            ItemStack offered = before.get(change.source());
            if (offered == null) offered = ItemStack.EMPTY;
            if (!ItemStack.matches(offered, change.expected())) {
                throw new IllegalArgumentException("唱片来源槽已变化。");
            }
            if (!validOriginalDisc(offered)) {
                throw new IllegalArgumentException("专用槽只接收一张未修改的原版有效唱片。");
            }
            next.set(change.source(), ItemStack.EMPTY);
            stored = offered.copy();
            note = "已将原版唱片放入专用槽。";
        } else {
            if (stored.isEmpty()) throw new IllegalArgumentException("唱片专用槽是空的。");
            int target = -1;
            for (int i = 0; i < BackpackEngine.PLAYER_SLOTS; i++) {
                if (i != held && before.get(i).isEmpty()) { target = i; break; }
            }
            if (target < 0) {
                throw new IllegalArgumentException("物品栏没有空位，唱片仍保留在专用槽。");
            }
            next.set(target, stored.copy());
            note = "已将唱片取回物品栏，原物品保留。";
        }
        ItemStack encoded = NmsMenuData.reencode(root, Math.incrementExact(revision), bag.slots());
        CompoundTag wrap = encoded.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (change.store()) wrap.put(KEY, codec.itemTag(stored.copy()));
        else wrap.remove(KEY);
        encoded.set(DataComponents.CUSTOM_DATA, CustomData.of(wrap));
        next.set(held, encoded);
        return new Outcome(encoded, List.copyOf(next), note);
    }
}
