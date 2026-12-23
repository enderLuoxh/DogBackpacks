package cn.bigblackdog.backpacks.menu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;

/** Format 3 tier extension for the item-component basic candidate. No independent writes or save hooks. */
public final class NmsMenuData {
    public static final String ROOT_KEY = "dogbackpacks_basic";
    public record Bag(UUID instance, UUID owner, long revision, MenuRules.Profile profile, List<ItemStack> slots) {
        public Bag {
            Objects.requireNonNull(instance); Objects.requireNonNull(owner); Objects.requireNonNull(profile);
            if (revision < 0 || slots.size() != profile.tier().slots) throw new IllegalArgumentException("bag layout");
            slots = slots.stream().map(ItemStack::copy).toList();
        }
    }
    public record Proposal(List<ItemStack> expected, List<ItemStack> proposed, int moves, long revision) {}
    /** Validated immutable visual identity; it owns no item or container reference. */
    /** -1 means the original undyed texture; both stored colors are straight 24-bit RGB. */
    public record Tint(int main,int trim){
        public static final Tint NONE=new Tint(-1,-1);
        public Tint{if(main < -1 || main>0xffffff || trim < -1 || trim>0xffffff)throw new IllegalArgumentException("tint");}
    }
    public record BagHeader(UUID instance, UUID owner, long revision, MenuRules.Profile profile,Tint tint) {}
    private static Tint tint(CompoundTag tag){
        var a=tag.getInt("dye_main");var b=tag.getInt("dye_trim");
        if(tag.contains("dye_main")!=a.isPresent()||tag.contains("dye_trim")!=b.isPresent())throw new IllegalArgumentException("invalid tint");
        return new Tint(a.orElse(-1),b.orElse(-1));
    }
    private static void applyTint(ItemStack out,Tint tint){
        if(tint.equals(Tint.NONE))return;
        var custom=out.getOrDefault(DataComponents.CUSTOM_MODEL_DATA,net.minecraft.world.item.component.CustomModelData.EMPTY);
        var colors=new ArrayList<>(custom.colors());while(colors.size()<2)colors.add(0xffffffff);
        colors.set(0,0xff000000 | (tint.main()<0?0xcc613a:tint.main()));
        colors.set(1,0xff000000 | (tint.trim()<0?0x622e1a:tint.trim()));
        out.set(DataComponents.CUSTOM_MODEL_DATA,new net.minecraft.world.item.component.CustomModelData(custom.floats(),custom.flags(),custom.strings(),List.copyOf(colors)));
    }
    public static ItemStack recolor(ItemStack original,Tint tint){
        var before=read(original);var out=original.copy();var data=wrapper(out);var tag=data.getCompound(ROOT_KEY).orElseThrow();
        tag.putLong("revision",Math.incrementExact(before.revision()));tag.putInt("dye_main",tint.main());tag.putInt("dye_trim",tint.trim());
        data.put(ROOT_KEY,tag);out.set(DataComponents.CUSTOM_DATA,CustomData.of(data));applyTint(out,tint);return out;
    }

    private NmsMenuData() {}

    private static Item itemFor(MenuRules.Tier tier) {
        return switch (tier) {
            case LEATHER -> Items.LEATHER;
            case COPPER -> Items.COPPER_INGOT;
            case IRON -> Items.IRON_INGOT;
            case GOLD -> Items.GOLD_INGOT;
            case DIAMOND -> Items.DIAMOND;
            case NETHERITE -> Items.NETHERITE_INGOT;
        };
    }
    private static boolean isBagMaterial(ItemStack root) {
        for (MenuRules.Tier tier : MenuRules.Tier.values()) if (root.is(itemFor(tier))) return true;
        return false;
    }
    private static void requirePhysicalRoot(ItemStack root) {
        if (root == null || root.isEmpty() || !isBagMaterial(root) || root.getCount() != 1
                || root.getMaxStackSize() != 1 || root.get(DataComponents.CONTAINER) == null) {
            throw new IllegalArgumentException("not a tier backpack");
        }
    }
    private static CompoundTag wrapper(ItemStack root) {
        requirePhysicalRoot(root);
        return root.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }
    /** True when custom data mentions our key, including a malformed legacy or tier bag. */
    public static boolean mightBeBackpack(ItemStack root) {
        if (root == null || root.isEmpty()) return false;
        try {
            return root.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                    .copyTag().contains(ROOT_KEY);
        } catch (RuntimeException failure) {
            return false;
        }
    }
    /** New bags are format 3 from the start. Legacy format 1/2 bags are read without mutation. */
    private static volatile boolean modelKeys;
    public static void models(boolean enabled){modelKeys=enabled;}
    public static String modelPath(MenuRules.Tier tier){
        return "backpack/"+tier.name().toLowerCase(java.util.Locale.ROOT);
    }
    private static ItemStack appearance(ItemStack root,MenuRules.Tier tier){
        if(modelKeys)root.set(DataComponents.ITEM_MODEL,net.minecraft.resources.Identifier.fromNamespaceAndPath("dogbackpacks",modelPath(tier)));
        else if("dogbackpacks".equals(root.get(DataComponents.ITEM_MODEL)==null?"":root.get(DataComponents.ITEM_MODEL).getNamespace()))
            root.set(DataComponents.ITEM_MODEL,new ItemStack(itemFor(tier)).get(DataComponents.ITEM_MODEL));
        return root;
    }
    public static ItemStack dress(ItemStack root,MenuRules.Tier tier){
        if(read(root).profile().tier()!=tier)throw new IllegalArgumentException("tier");
        var gear=net.minecraft.world.item.equipment.Equippable.builder(net.minecraft.world.entity.EquipmentSlot.CHEST)
            .setAllowedEntities(net.minecraft.world.entity.EntityTypes.PLAYER).setDispensable(false)
            .setDamageOnHurt(false).setSwappable(false).setEquipOnInteract(false).setCanBeSheared(false).build();
        if(root.has(DataComponents.EQUIPPABLE)&&!gear.equals(root.get(DataComponents.EQUIPPABLE)))
            throw new IllegalArgumentException("unrecognized equipment");
        root.set(DataComponents.EQUIPPABLE,gear);
        return appearance(root,tier);
    }
    public static ItemStack undress(ItemStack chest){
        if(chest.isEmpty())return ItemStack.EMPTY;
        return dress(chest.copy(),read(chest).profile().tier()); // Chest drag is available again immediately after taking off.
    }
    // An inert projection does not carry the actual container, owner, ID, or any custom data.
    public static ItemStack projection(MenuRules.Tier tier){
        if(!modelKeys)throw new IllegalStateException("models off");
        return appearance(new ItemStack(itemFor(tier)),tier);
    }
    /** Inventory illustration, never a real bag; use the configured base-material fallback if models are off. */
    public static ItemStack previewModel(MenuRules.Tier tier,Tint tint){
        var out=appearance(new ItemStack(itemFor(tier)),tier);
        if(modelKeys)applyTint(out,tint);
        return out;
    }
    public static ItemStack projection(MenuRules.Tier tier,Tint tint){var out=projection(tier);applyTint(out,tint);return out;}
    public static ItemStack create(MenuRules.Tier tier, UUID owner, UUID instance) {
        Objects.requireNonNull(tier); Objects.requireNonNull(owner); Objects.requireNonNull(instance);
        ItemStack root = new ItemStack(itemFor(tier), 1);
        root.set(DataComponents.MAX_STACK_SIZE, 1);
        CompoundTag data = new CompoundTag();
        CompoundTag tag = new CompoundTag();
        tag.putString("instance", instance.toString());
        tag.putString("owner", owner.toString());
        tag.putInt("format", 3);
        tag.putInt("slots", tier.slots);
        tag.putLong("revision", 0L);
        tag.putString("tier", tier.name());
        tag.putString("color", MenuRules.Color.UNDYED.name());
        tag.putIntArray("locked", new int[0]);
        tag.put("memory", new CompoundTag());
        data.put(ROOT_KEY, tag);
        root.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        root.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of()));
        root.set(DataComponents.CUSTOM_NAME, Component.literal(tier.label).withStyle(Style.EMPTY.withItalic(false)));
        return dress(root,tier);
    }
    public static Bag read(ItemStack root) {
        BagHeader header=readHeader(root,wrapper(root));
        NonNullList<ItemStack> values=NonNullList.withSize(header.profile().tier().slots,ItemStack.EMPTY);
        root.get(DataComponents.CONTAINER).copyInto(values);
        return new Bag(header.instance(),header.owner(),header.revision(),header.profile(),values);
    }
    /**
     * The visual pulse must use a newly read chest snapshot, not cache by item reference or revision.
     * The same shape/profile/identity validation as read(), but never materializes storage slots.
     * Returns null only for an unmarked stack. A marked but invalid stack is rejected.
     */
    public static BagHeader projectionHeader(ItemStack root) {
        if (root==null || root.isEmpty()) return null;
        CustomData data=root.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY);
        if (!data.contains(ROOT_KEY)) return null;
        requirePhysicalRoot(root);
        return readHeader(root,data.copyTag());
    }
    private static BagHeader readHeader(ItemStack root,CompoundTag data) {
        CompoundTag tag = data.getCompound(ROOT_KEY).orElseThrow();
        if (!(tag.get("format") instanceof net.minecraft.nbt.IntTag) || !(tag.get("slots") instanceof net.minecraft.nbt.IntTag)
                || !(tag.get("revision") instanceof net.minecraft.nbt.LongTag)) throw new IllegalArgumentException("ambiguous format metadata");
        int format = tag.getIntOr("format", -1);
        MenuRules.Profile profile = switch (format) {
            case 1 -> MenuRules.Profile.defaults();
            case 2 -> readProfile(tag, prototypeTier(tag));
            case 3 -> readProfile(tag, MenuRules.Tier.valueOf(tag.getStringOr("tier", "")));
            default -> throw new IllegalArgumentException("unsupported bag format");
        };
        if (((format == 1 || format == 2) && !root.is(Items.LEATHER))
                || (format == 3 && !root.is(itemFor(profile.tier())))) {
            throw new IllegalArgumentException("bag material does not match tier");
        }
        int slots = profile.tier().slots;
        long revision = tag.getLongOr("revision", -1L);
        if (revision < 0 || tag.getIntOr("slots", -1) != slots) throw new IllegalArgumentException("bag slots or revision");
        ItemContainerContents contents = root.get(DataComponents.CONTAINER);
        if (contents.items.size() > slots) throw new IllegalArgumentException("container exceeds tier");
        return new BagHeader(UUID.fromString(tag.getStringOr("instance", "")),
                UUID.fromString(tag.getStringOr("owner", "")), revision, profile,tint(tag));
    }
    private static MenuRules.Tier prototypeTier(CompoundTag tag) {
        // Never reinterpret a prototype tier ordinal. The outer read validates exact capacity.
        // 54/81 must stay 54/81; shrinking would hide or drop existing items at high indexes.
        return switch(tag.getStringOr("tier","")) {
            case "SMALL" -> MenuRules.Tier.LEATHER;
            case "MEDIUM" -> MenuRules.Tier.GOLD;
            case "LARGE" -> MenuRules.Tier.NETHERITE;
            default -> throw new IllegalArgumentException("unknown prototype tier");
        };
    }
    private static MenuRules.Profile readProfile(CompoundTag tag,MenuRules.Tier tier) {
        var color = MenuRules.Color.valueOf(tag.getStringOr("color", ""));
        Set<Integer> locked = new HashSet<>();
        for (int slot : tag.getIntArray("locked").orElseThrow()) {
            if (!locked.add(slot) || locked.size() > tier.slots) throw new IllegalArgumentException("invalid locked slots");
        }
        Map<Integer,String> remembered = new HashMap<>();
        CompoundTag memory = tag.getCompound("memory").orElseThrow();
        for (String slot : memory.keySet()) {
            int index = Integer.parseInt(slot);
            if (!slot.equals(Integer.toString(index)) || remembered.size() >= tier.slots
                    || remembered.put(index, memory.getStringOr(slot, "")) != null) {
                throw new IllegalArgumentException("invalid memory slot");
            }
        }
        return new MenuRules.Profile(tier, color, locked, remembered);
    }
    private static ItemStack encode(ItemStack original, Bag before, MenuRules.Snapshot<ItemStack> after) {
        Objects.requireNonNull(after);
        if (after.revision() != Math.incrementExact(before.revision)) throw new IllegalArgumentException("revision changed");
        var profile = after.profile();
        CompoundTag data = wrapper(original), tag = data.getCompound(ROOT_KEY).orElseThrow(), memory = new CompoundTag();
        tag.putString("instance", before.instance.toString());
        tag.putString("owner", before.owner.toString());
        tag.putInt("format", 3);
        tag.putInt("slots", profile.tier().slots);
        tag.putLong("revision", after.revision());
        tag.putString("tier", profile.tier().name());
        tag.putString("color", profile.color().name());
        tag.putIntArray("locked", profile.locked().stream().mapToInt(Integer::intValue).sorted().toArray());
        profile.remembered().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> memory.putString(Integer.toString(e.getKey()),e.getValue()));
        tag.put("memory", memory);
        data.put(ROOT_KEY, tag);
        // The tier material is part of the visible item identity. transmuteCopy keeps
        // the stack components (including unrelated custom data) while changing only
        // the item type and the requested count; all canonical fields are stamped below.
        ItemStack root = original.transmuteCopy(itemFor(profile.tier()), 1);
        root.set(DataComponents.MAX_STACK_SIZE, 1);
        root.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        root.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(after.bag().stream().map(ItemStack::copy).toList()));
        var nameStyle=Style.EMPTY.withItalic(false);
        if(profile.color()!=MenuRules.Color.UNDYED)nameStyle=nameStyle.withColor(rgb(profile.color()));
        root.set(DataComponents.CUSTOM_NAME,Component.literal(profile.tier().label).withStyle(nameStyle));
        // Remove only the old generated tooltip. Preserve unrelated custom lore.
        var previousLore=root.get(DataComponents.LORE);
        if(previousLore!=null&&previousLore.lines().size()==2
                &&previousLore.lines().get(0).getString().contains(" · 容量 ")
                &&previousLore.lines().get(1).getString().equals("手持打开，或使用 /backpack"))root.remove(DataComponents.LORE);
        return dress(root,profile.tier());
    }
    /** Only callers that matched a complete upgrade recipe may promote a root. */
    public static ItemStack promote(ItemStack root, MenuRules.Tier target) {
        Bag old=read(root);
        var p=old.profile();
        if(target.slots<=p.tier().slots)throw new IllegalArgumentException("not a promotion");
        var profile=new MenuRules.Profile(target,p.color(),p.locked(),p.remembered());
        var expanded=new java.util.ArrayList<>(old.slots());
        while(expanded.size()<target.slots)expanded.add(ItemStack.EMPTY);
        var storage=new java.util.ArrayList<>(java.util.Collections.nCopies(MenuRules.PLAYER,ItemStack.EMPTY));
        storage.set(0,root);
        return encode(root,old,new MenuRules.Snapshot<>(Math.incrementExact(old.revision()),0,profile,expanded,storage));
    }

    public static int rgb(MenuRules.Color color) {
        return switch (color) {
            case UNDYED -> 0xDAAD7D; case WHITE -> 0xF9FFFE; case ORANGE -> 0xF9801D; case MAGENTA -> 0xC74EBD;
            case LIGHT_BLUE -> 0x3AB3DA; case YELLOW -> 0xFED83D; case LIME -> 0x80C71F; case PINK -> 0xF38BAA;
            case GRAY -> 0x474F52; case LIGHT_GRAY -> 0x9D9D97; case CYAN -> 0x169C9C; case PURPLE -> 0x8932B8;
            case BLUE -> 0x3C44AA; case BROWN -> 0x835432; case GREEN -> 0x5E7C16; case RED -> 0xB02E26; case BLACK -> 0x1D1D21;
        };
    }
    public static MenuRules.Snapshot<ItemStack> snapshot(List<ItemStack> detached, int held, UUID owner) {
        boolean worn=held==MenuRules.PLAYER;
        if (detached.size() != MenuRules.PLAYER+(worn?1:0) || held < 0 || held > MenuRules.PLAYER) throw new IllegalArgumentException("invalid inventory");
        Bag bag = read(detached.get(held));
        if (!bag.owner.equals(owner)) throw new IllegalArgumentException("bag owner changed");
        return new MenuRules.Snapshot<>(bag.revision, held, bag.profile, bag.slots,
                detached.subList(0,MenuRules.PLAYER).stream().map(ItemStack::copy).toList(), worn?detached.get(held).copy():null);
    }
    /**
     * Caller must get this from the engine's verified session and run its existing post-plan item/clock
     * filters, per-item/bag/inventory budgets, fresh original compare, fenced commit and rollback.
     * This function never accepts or writes a Bukkit Storage object.
     */
    public static Proposal prepare(MenuRules.Snapshot<ItemStack> verified, MenuRules.Request request,
                                   MenuRules<ItemStack> rules) {
        ItemStack root = verified.root();
        Bag before = read(root);
        if (verified.revision() != before.revision || !verified.profile().equals(before.profile)
                || !sameSlots(verified.bag(), before.slots)) throw new IllegalArgumentException("bag snapshot changed");
        var plan = rules.plan(verified, request);
        var expected=new ArrayList<>(verified.player());
        if(verified.held()==MenuRules.PLAYER)expected.add(root);
        if (!plan.changed()) return new Proposal(List.copyOf(expected), List.copyOf(expected), 0, verified.revision());
        var next = new ArrayList<>(plan.proposed().player());
        var encoded=encode(root,before,plan.proposed());
        if(verified.held()==MenuRules.PLAYER)next.add(encoded);else next.set(verified.held(),encoded);
        return new Proposal(List.copyOf(expected), List.copyOf(next), plan.moved(), plan.proposed().revision());
    }

    /**
     * Re-encodes a verified root for a caller that has already checked the complete
     * player inventory, post-plan item/clock filters, budgets and conservation.
     * This is used by the native-pickup transaction, whose proposed bag comes from
     * UpgradeRules rather than MenuRules. It does not authorize or write storage.
     */
    public static ItemStack reencode(ItemStack original, long nextRevision, List<ItemStack> nextBag) {
        Objects.requireNonNull(original); Objects.requireNonNull(nextBag);
        Bag before = read(original);
        if (nextRevision != Math.incrementExact(before.revision())) {
            throw new IllegalArgumentException("revision changed");
        }
        if (nextBag.size() != before.slots().size()) throw new IllegalArgumentException("bag layout");
        List<ItemStack> copied = new ArrayList<>(nextBag.size());
        for (ItemStack stack : nextBag) copied.add(stack == null ? ItemStack.EMPTY : stack.copy());
        List<ItemStack> emptyPlayer = new ArrayList<>(MenuRules.PLAYER);
        for (int i = 0; i < MenuRules.PLAYER; i++) emptyPlayer.add(ItemStack.EMPTY);
        MenuRules.Snapshot<ItemStack> after = new MenuRules.Snapshot<>(
                nextRevision, 0, before.profile(), copied, emptyPlayer);
        return encode(original, before, after);
    }

    private static boolean sameSlots(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    /** One classification for inventory, transactions, and automatic pickup. */
    public static boolean nestedContainer(ItemStack item) {
        if(cn.bigblackdog.backpacks.integration.ArmorFusion.isFused(item))return true;
        // Modern vanilla chests have an EMPTY container component by default.
        // Permit only the unmodified vanilla chest; a removed component or extra
        // custom data on this material is not proof that it is a plain chest.
        if (item.is(Items.CHEST))
            return !ItemStack.isSameItemSameComponents(item, new ItemStack(Items.CHEST));
        if (item.getItem() instanceof net.minecraft.world.item.BlockItem block
                && block.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock)
            return true;
        return item.get(DataComponents.CONTAINER) != null
                || item.get(DataComponents.BUNDLE_CONTENTS) != null
                || item.get(DataComponents.BLOCK_ENTITY_DATA) != null
                || item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().contains(ROOT_KEY);
    }
    public static MenuRules.Items<ItemStack> items(Predicate<ItemStack> clockRefuses,
            BiPredicate<ItemStack,MenuRules.Tier> upgradeToken, Predicate<ItemStack> allowVanillaDye) {
        Objects.requireNonNull(clockRefuses); Objects.requireNonNull(upgradeToken); Objects.requireNonNull(allowVanillaDye);
        return new MenuRules.Items<>() {
            public ItemStack empty() { return ItemStack.EMPTY; }
            public boolean empty(ItemStack item) { return item.isEmpty(); }
            public int count(ItemStack item) { return item.getCount(); }
            public int max(ItemStack item) { return item.getMaxStackSize(); }
            public boolean same(ItemStack a, ItemStack b) { return ItemStack.isSameItemSameComponents(a,b); }
            public ItemStack count(ItemStack item, int n) { return item.copyWithCount(n); }
            public String key(ItemStack item) { return BuiltInRegistries.ITEM.getKey(item.getItem()).toString(); }
            public String search(ItemStack item) { return item.getHoverName().getString(); }
            public boolean storable(ItemStack item) {
                try {
                    return !nestedContainer(item) && !clockRefuses.test(item);
                } catch (RuntimeException | LinkageError failure) { return false; }
            }
            public boolean upgrade(ItemStack item, MenuRules.Tier next) { return upgradeToken.test(item,next); }
            public MenuRules.Color dye(ItemStack item) {
                if (!allowVanillaDye.test(item)) return null;
                String material = key(item);
                if (!material.startsWith("minecraft:") || !material.endsWith("_dye")) return null;
                ItemStack vanilla = new ItemStack(item.getItem(), 1);
                if (!ItemStack.isSameItemSameComponents(item, vanilla)) return null;
                String key = material.substring(10, material.length()-4).toUpperCase(Locale.ROOT);
                return Arrays.stream(MenuRules.Color.values()).filter(c -> c.name().equals(key)).findFirst().orElse(null);
            }
        };
    }
}
