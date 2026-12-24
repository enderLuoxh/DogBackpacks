package org.geysermc.geyser.inventory.recipe;
import java.util.*;
import org.cloudburstmc.nbt.*;
import org.cloudburstmc.protocol.bedrock.data.definitions.*;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.geyser.item.type.*;
import org.geysermc.geyser.registry.type.ItemMapping;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.platform.spigot.shaded.net.kyori.adventure.text.Component;
import org.geysermc.geyser.platform.spigot.shaded.it.unimi.dsi.fastutil.Pair;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.*;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.*;

public class OfflineFusionPreviewChecks {
    static Item source;
    static ItemData translated;
    static int checks;
    public static Pair<Item,ItemData> translatedOutput(GeyserSession session, SlotDisplay display) {
        if(session!=null)throw new AssertionError("offline only");return Pair.of(source,translated);
    }
    public static List<?> translatedInput(GeyserSession session, SlotDisplay display) {
         return List.of(org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptorWithCount.fromItem(translated));
    }
    static void ck(boolean ok,String s){checks++;if(!ok)throw new AssertionError(s);}
    static SlotDisplay javaOutput(String material,boolean envelope,boolean presentation,int amount){
        var c=new DataComponents(new HashMap<>());
        var n=NbtMap.builder();
        if(envelope)n.putCompound("dogbackpacks:armor_fusion_v1",NbtMap.builder().putByteArray("bag",new byte[]{1}).putByteArray("seal",new byte[]{2}).putBoolean("had_data",false).build());
        if(presentation)n.putCompound("dogbackpacks:fused_presentation_v1",NbtMap.builder().putString("kind","dogbackpacks_fusion_tooltip_v1").build());
        c.put(DataComponentTypes.CUSTOM_DATA,n.build());
        c.put(DataComponentTypes.ITEM_NAME,Component.empty().append(Component.translatable("item.minecraft."+material)).append(Component.text("（背包）")));
        return new ItemStackSlotDisplay(new ItemStack(200,amount,c));
    }
    static ItemData bedrock(String material,String name,String lore,int count){
        var tag=NbtMap.builder().putInt("Damage",12).putCompound("persist_do_not_forward",NbtMap.EMPTY)
          .putCompound("display",NbtMap.builder().putString("Name",name).putList("Lore",NbtType.STRING,List.of(lore)).putInt("color",99).build()).build();
        return ItemData.builder().definition(new SimpleItemDefinition("minecraft:"+material,500,false)).count(count).tag(tag).build();
    }
    static ItemData dynamic(SlotDisplay view) {
        var r=new GeyserShapedRecipe(1,2,1,1,List.of(EmptySlotDisplay.INSTANCE),view);
        return DogBackpackFusionPreview.fromServerSlot(r,null).getFirst().getResults().getFirst();
    }
    static final String[] TIERS={"leather_chestplate","copper_chestplate","iron_chestplate","golden_chestplate","diamond_chestplate","netherite_chestplate"};
    public static void main(String[] args) {
        for(var tier:TIERS){
            source=new ArmorItem("minecraft:"+tier,Item.builder());
            var marked=javaOutput(tier,true,true,1);
            var exact=((ItemStackSlotDisplay)marked).itemStack().getDataComponentsPatch();
            var hover=source.javaName(null,exact);
            ck(hover.equals(exact.get(DataComponentTypes.ITEM_NAME)),"installed translator accepts existing item name");
            String first=tier.equals("netherite_chestplate")?"下界合金胸甲（背包）":"原名（背包）";
            for(var name:List.of(first,"玩家自定义名称")){
                translated=bedrock(tier,name,"已装配背包",1);
                ck(RecipeUtil.combinations(null,marked,List.of(EmptySlotDisplay.INSTANCE)).right().getTag()==null,"static recipes untouched");
                var out=dynamic(marked);
                ck(out.getDefinition().equals(translated.getDefinition())&&out.getCount()==1,"material and count unchanged");
                ck(out.getTag().keySet().equals(Set.of("display")),"no arbitrary NBT");
                var ds=out.getTag().getCompound("display");
                ck(ds.keySet().equals(Set.of("Name","Lore"))&&ds.getString("Name").equals(name)&&ds.getList("Lore",NbtType.STRING).equals(List.of("已装配背包")),"translated name/lore only");
                ck(RecipeUtil.combinations(null,marked,List.of(EmptySlotDisplay.INSTANCE)).right().getTag()==null,"dynamic context released");
            }
            for(var flags:new boolean[][]{{true,false},{false,true},{false,false}})
                ck(dynamic(javaOutput(tier,flags[0],flags[1],1)).getTag()==null,"no mark no tag");
            ck(dynamic(javaOutput(tier,true,true,2)).getTag()==null,"unexpected count");
            translated=bedrock("netherite_pickaxe","不应透传","测试",1);
            ck(dynamic(marked).getTag()==null,"different runtime item");
        }
        System.out.println("REAL_GEYSER_COMBINATIONS_AND_DYNAMIC_SHAPED_FIXTURE_OK checks="+checks);
    }
}
