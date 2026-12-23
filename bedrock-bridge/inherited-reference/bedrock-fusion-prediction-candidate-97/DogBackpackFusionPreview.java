package org.geysermc.geyser.inventory.recipe;

import java.util.List;
import java.util.Set;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapedRecipeData;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemStackSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.SlotDisplay;

/** Cosmetic compatibility only: called exclusively around dynamic workbench proof from a Java result-slot packet. */
public final class DogBackpackFusionPreview {
    private static final ThreadLocal<Boolean> DYNAMIC = new ThreadLocal<>();
    private static final Set<String> SHELLS = Set.of("minecraft:leather_chestplate","minecraft:copper_chestplate",
        "minecraft:iron_chestplate","minecraft:golden_chestplate","minecraft:diamond_chestplate","minecraft:netherite_chestplate");

    public static List<ShapedRecipeData> fromServerSlot(GeyserShapedRecipe recipe, GeyserSession session) {
        Boolean was = DYNAMIC.get();
        DYNAMIC.set(Boolean.TRUE);
        try { return recipe.asRecipeData(session); }
        finally { if(was==null) DYNAMIC.remove(); else DYNAMIC.set(was); }
    }

    public static NbtMap displayOnly(SlotDisplay result, ItemData translated) {
        if(DYNAMIC.get()!=Boolean.TRUE || !(result instanceof ItemStackSlotDisplay exact) ||
                exact.itemStack().getAmount()!=1 || translated.getCount()!=1 || translated.getDefinition()==null ||
                !SHELLS.contains(translated.getDefinition().getIdentifier()))return null;
        var patch=exact.itemStack().getDataComponentsPatch();
        if(patch==null)return null;
        var custom=patch.get(DataComponentTypes.CUSTOM_DATA);
        if(custom==null)return null;
        var fusion=custom.getCompound("dogbackpacks:armor_fusion_v1",NbtMap.EMPTY);
        var decor=custom.getCompound("dogbackpacks:fused_presentation_v1",NbtMap.EMPTY);
        // Trust the server as the source of this slot; do not read/forward bag, seal, or auth fields.
        // Require the exact two plugin markers and already-translated screen label, never all chestplates.
        if(!fusion.keySet().equals(Set.of("bag","seal","had_data"))
                ||!"dogbackpacks_fusion_tooltip_v1".equals(decor.getString("kind","")))return null;
        var tag=translated.getTag();
        if(tag==null)return null;
        var display=tag.getCompound("display",NbtMap.EMPTY);
        var name=display.getString("Name","");
        if(name.isBlank())return null;
        var out=NbtMap.builder().putString("Name",name);
        var lore=display.getList("Lore",NbtType.STRING,List.of());
        if(!lore.isEmpty())out.putList("Lore",NbtType.STRING,lore);
        return NbtMap.builder().putCompound("display",out.build()).build();
    }
    private DogBackpackFusionPreview(){}
}