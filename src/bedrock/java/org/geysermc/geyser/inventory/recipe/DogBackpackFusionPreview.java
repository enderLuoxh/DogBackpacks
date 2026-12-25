package org.geysermc.geyser.inventory.recipe;

import java.util.List;
import java.util.Locale;
import java.util.Map;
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
                exact.itemStack().getAmount()!=1 || translated.getCount()!=1 || translated.getDefinition()==null)return null;
        var patch=exact.itemStack().getDataComponentsPatch();
        if(patch==null)return null;
        var custom=patch.get(DataComponentTypes.CUSTOM_DATA);
        if(custom==null)return null;
        if(!SHELLS.contains(translated.getDefinition().getIdentifier()))return ordinary(patch,custom,translated);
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
    // Match the six exact installed CEDATA identifiers, never shelves, projections or carrier items.
    private static final Map<String,String> ORDINARY = Map.of(
            "LEATHER","ce:external/a82dd59c-0381-31ca-b1c2-1d88f008b461",
            "COPPER","ce:external/e3c22e68-2d44-31e6-b2c4-823e92860f18",
            "IRON","ce:external/38abbf6e-afd7-3e1a-9c73-bb42425b6ca5",
            "GOLD","ce:external/5330cc08-edc5-39c4-95fe-70ef1c33d1d3",
            "DIAMOND","ce:external/2acf8fc5-aec2-3ee7-9680-59faac9e0cd1",
            "NETHERITE","ce:external/95e48c2a-a444-321e-9448-74580cbab740");
    private static NbtMap ordinary(org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents patch,
                                   NbtMap custom, ItemData item) {
        if(!ORDINARY.containsValue(item.getDefinition().getIdentifier()) ||
                custom.containsKey("dogbackpacks:armor_fusion_v1") || custom.containsKey("dogbackpacks:fused_presentation_v1"))
            return null;
        var bag=custom.getCompound("dogbackpacks_basic",NbtMap.EMPTY);
        var tier=bag.getString("tier","");
        var model=patch.get(DataComponentTypes.ITEM_MODEL);
        if(!item.getDefinition().getIdentifier().equals(ORDINARY.get(tier)) || model==null ||
                !("dogbackpacks:backpack/"+tier.toLowerCase(Locale.ROOT)).equals(model.asString()) ||
                bag.getInt("format",-1)!=3) return null;
        boolean hasMain=bag.containsKey("dye_main"), hasTrim=bag.containsKey("dye_trim");
        if(hasMain!=hasTrim || (hasMain && (!bag.containsKey("dye_main",NbtType.INT) ||
                !bag.containsKey("dye_trim",NbtType.INT)))) return null;
        int main=bag.getInt("dye_main",-1),trim=bag.getInt("dye_trim",-1);
        if(main< -1 || main>0xffffff || trim< -1 || trim>0xffffff) return null;
        var tag=item.getTag();
        if(tag==null) return null;
        boolean dyed=main>=0 || trim>=0;
        int rgb=main<0 ? 0xcc613a : main;
        if(dyed){
            var cmd=patch.get(DataComponentTypes.CUSTOM_MODEL_DATA);
            if(cmd==null || cmd.colors().size()<2 ||
                    cmd.colors().get(0)!=(0xff000000|rgb) ||
                    cmd.colors().get(1)!=(0xff000000|(trim<0?0x622e1a:trim))) return null;
            if(tag.containsKey("customColor") && (!tag.containsKey("customColor",NbtType.INT) ||
                    tag.getInt("customColor")!=rgb)) return null;
        } else {
            // A plain upgraded backpack uses the target tier's ordinary atlas icon.
            // Do not stamp defaults into NBT or allow contradictory stack tint states.
            var cmd=patch.get(DataComponentTypes.CUSTOM_MODEL_DATA);
            if(tag.containsKey("customColor") || (cmd!=null && !cmd.colors().isEmpty())) return null;
        }
        var display=tag.getCompound("display",NbtMap.EMPTY);
        var name=display.getString("Name","");
        if(name.isBlank()) return null;
        // Never forward CUSTOM_DATA, bag payload, seal, owner, contents, or item identity NBT.
        var out=NbtMap.builder().putString("Name",name);
        var lore=display.getList("Lore",NbtType.STRING,List.of());
        if(!lore.isEmpty()) out.putList("Lore",NbtType.STRING,lore);
        var presentation=NbtMap.builder().putCompound("display",out.build());
        if(dyed) presentation.putInt("customColor",rgb);
        return presentation.build();
    }
    private DogBackpackFusionPreview(){}
}
