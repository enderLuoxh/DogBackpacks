package cn.bigblackdog.backpacks.integration;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Real Paper 26.3 item component/NBT encoding for budget checks and the
 * synthetic restart-roundtrip test. Paper itself remains the owner of the
 * player's actual saved inventory format.
 */
public final class BackpackNbt {
    private static final int MAX_DECODE_BYTES = 1024 * 1024;
    private final RegistryOps<Tag> ops;

    public BackpackNbt(RegistryOps<Tag> ops) {
        this.ops = Objects.requireNonNull(ops, "ops");
    }

    /** Must be called on the live server thread after the server registries exist. */
    public static BackpackNbt forLiveServer() {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) throw new IllegalStateException("MinecraftServer is not available");
        return new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE, server.registryAccess()));
    }

    public Tag itemTag(ItemStack stack) {
        return ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
    }

    /** Decode one item from a tag produced by this codec (for example a dedicated record slot). */
    public ItemStack decodeItem(Tag tag) {
        return ItemStack.CODEC.parse(ops, tag).getOrThrow();
    }

    public CompoundTag inventoryTag(List<ItemStack> regular) {
        if (regular.size() != 36) throw new IllegalArgumentException("regular36 required");
        List<ItemStackWithSlot> entries = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            if (!regular.get(i).isEmpty()) entries.add(new ItemStackWithSlot(i, regular.get(i)));
        }
        CompoundTag root = new CompoundTag();
        root.put("Inventory", ItemStackWithSlot.CODEC.listOf().encodeStart(ops, entries).getOrThrow());
        return root;
    }

    public List<ItemStack> decodeInventory(CompoundTag root) {
        Tag tag = root.get("Inventory");
        if (tag == null) throw new IllegalArgumentException("Inventory missing");
        var entries = ItemStackWithSlot.CODEC.listOf().parse(ops, tag).getOrThrow();
        List<ItemStack> out = new ArrayList<>(Collections.nCopies(36, ItemStack.EMPTY));
        boolean[] seen = new boolean[36];
        for (var entry : entries) {
            int slot = entry.slot();
            if (slot < 0 || slot >= 36 || seen[slot]) {
                throw new IllegalArgumentException("invalid/duplicate regular slot");
            }
            seen[slot] = true;
            out.set(slot, entry.stack().copy());
        }
        return out;
    }

    public int measureItem(ItemStack stack, int limit) {
        return stack.isEmpty() ? 0 : measure(itemTag(stack), limit);
    }

    public int measure(Tag tag, int limit) {
        try {
            CountingOutput counter = new CountingOutput(limit, null);
            NbtIo.writeAnyTag(tag, new DataOutputStream(counter));
            return counter.count;
        } catch (IOException error) {
            throw new IllegalArgumentException("NBT encode", error);
        }
    }

    public int measureInventory(List<ItemStack> regular, int limit) {
        try {
            CountingOutput out = new CountingOutput(limit, null);
            NbtIo.write(inventoryTag(regular), new DataOutputStream(out));
            return out.count;
        } catch (IOException error) {
            throw new IllegalArgumentException("NBT encode", error);
        }
    }

    /** Test helper only. The byte stream is synthetic, not a player or world save. */
    public byte[] encodeInventory(List<ItemStack> regular, int limit) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            CountingOutput output = new CountingOutput(limit, bytes);
            NbtIo.write(inventoryTag(regular), new DataOutputStream(output));
            return bytes.toByteArray();
        } catch (IOException error) {
            throw new IllegalArgumentException("NBT encode", error);
        }
    }

    /** Test helper only. Decodes exactly the synthetic stream from encodeInventory. */
    public List<ItemStack> decodeInventory(byte[] bytes, int limit) {
        if (bytes.length > limit) throw new BudgetExceeded("inventory NBT", bytes.length, limit);
        try {
            var in = new DataInputStream(new ByteArrayInputStream(bytes));
            var tag = NbtIo.read(in, NbtAccounter.create(MAX_DECODE_BYTES));
            if (tag == null) throw new IllegalArgumentException("NBT decode: empty");
            if (in.available() != 0) throw new IllegalArgumentException("trailing bytes");
            return decodeInventory(tag);
        } catch (IOException error) {
            throw new IllegalArgumentException("NBT decode", error);
        }
    }

    public static final class BudgetExceeded extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        public final long measured;
        public final long limit;

        public BudgetExceeded(String kind, long measured, long limit) {
            super(kind + " exceeds conservative budget " + measured + ">" + limit);
            this.measured = measured;
            this.limit = limit;
        }
    }

    private static final class CountingOutput extends OutputStream {
        final int limit;
        final OutputStream sink;
        int count;

        CountingOutput(int limit, OutputStream sink) {
            if (limit < 1) throw new IllegalArgumentException("limit");
            this.limit = limit;
            this.sink = sink;
        }

        private void add(int n) {
            long next = (long) count + n;
            if (next > limit) throw new BudgetExceeded("uncompressed NBT", next, limit);
            count = (int) next;
        }

        @Override
        public void write(int value) throws IOException {
            add(1);
            if (sink != null) sink.write(value);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            add(length);
            if (sink != null) sink.write(bytes, offset, length);
        }
    }
}
