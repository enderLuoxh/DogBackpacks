package org.geysermc.geyser.inventory.recipe;
import java.util.*;
import org.cloudburstmc.nbt.*;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.platform.spigot.shaded.net.kyori.adventure.key.Key;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.*;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.*;
public class DyePreviewChecks {
    static final String[] MATERIAL={"leather","copper_ingot","iron_ingot","gold_ingot","diamond","netherite_ingot"};
    static final String[] TIER={"LEATHER","COPPER","IRON","GOLD","DIAMOND","NETHERITE"};
    static final String[] ID={
        "a82dd59c-0381-31ca-b1c2-1d88f008b461","e3c22e68-2d44-31e6-b2c4-823e92860f18",
        "38abbf6e-afd7-3e1a-9c73-bb42425b6ca5","5330cc08-edc5-39c4-95fe-70ef1c33d1d3",
        "2acf8fc5-aec2-3ee7-9680-59faac9e0cd1","95e48c2a-a444-321e-9448-74580cbab740"};
    static int checks;
    static void ck(boolean b,String label){checks++;if(!b)throw new AssertionError(label);}
    static SlotDisplay j(int n,int a,int b,boolean marked,boolean forged,boolean noDye,int amount) {
        return javaSlot(n,a,b,marked,forged,noDye,amount);
    }
    static SlotDisplay javaSlot(int n,int a,int b,boolean marked,boolean forged,boolean noDye,int amount) {
        var h=new DataComponents(new HashMap<>());
        var custom=NbtMap.builder();
        if(marked) {
            var bag=NbtMap.builder().putInt("format",3).putString("tier",TIER[n]).putString("instance","private");
            if(!noDye)bag.putInt("dye_main",a).putInt("dye_trim",b);
            custom.putCompound("dogbackpacks_basic",bag.build());
        }
        var colors=List.of(0xff000000|(a<0?0xcc613a:a),0xff000000|(b<0?0x622e1a:b));
        h.put(DataComponentTypes.CUSTOM_DATA,custom.build());
        h.put(DataComponentTypes.CUSTOM_MODEL_DATA,new CustomModelData(List.of(),List.of(),List.of(),colors));
        h.put(DataComponentTypes.ITEM_MODEL,Key.key("dogbackpacks:backpack/"+TIER[forged?(n+1)%6:n].toLowerCase(Locale.ROOT)));
        return new ItemStackSlotDisplay(new ItemStack(100+n,amount,h));
    }
    static ItemData b(String bedrockId,int rgb) {
        var tag=NbtMap.builder().putByteArray("private_input",new byte[]{1,2,3});
        tag.putCompound("display",NbtMap.builder().putString("Name","Dyed Backpack")
                .putList("Lore",NbtType.STRING,List.of("dyed")).putInt("other",13).build());
        if(rgb>=0)tag.putInt("customColor",rgb);
        return ItemData.builder().definition(new SimpleItemDefinition(bedrockId,500,false)).count(1).tag(tag.build()).build();
    }
    public static void main(String[] args) {
        for(int i=0;i<TIER.length;i++) {
            OfflineFusionPreviewChecks.source=new Item("minecraft:"+MATERIAL[i],Item.builder());
            for(var colors:new int[][]{{0x55af01,0x3202b4},{-1,0x3202b4},{0,0xffffff},{0xf08000,-1}}) {
                var main=colors[0];var trim=colors[1];var want=main<0?0xcc613a:main;
                var marked=j(i,main,trim,true,false,false,1);
                var exact=((ItemStackSlotDisplay)marked).itemStack();
                var onJava=exact.getDataComponentsPatch().get(DataComponentTypes.CUSTOM_DATA);
                for(int provided:new int[]{want,-1}) {
                    var orig=b("ce:external/"+ID[i],provided);
                    OfflineFusionPreviewChecks.translated=orig;
                    ck(RecipeUtil.combinations(null,marked,List.of(EmptySlotDisplay.INSTANCE)).right().getTag()==null,"static recipe");
                    var displayed=OfflineFusionPreviewChecks.dynamic(marked);
                    ck(displayed.getDefinition().equals(orig.getDefinition())&&displayed.getCount()==1,"physical mapping");
                    ck(displayed.getTag().keySet().equals(Set.of("customColor","display")),"egress allowlist");
                    ck(displayed.getTag().getInt("customColor")==want,"correct body value");
                    ck(displayed.getTag().getCompound("display").keySet().equals(Set.of("Name","Lore")),"name and lore");
                    ck(orig.getTag().containsKey("private_input")&&onJava.equals(exact.getDataComponentsPatch().get(DataComponentTypes.CUSTOM_DATA)),"immutable source");
                    ck(RecipeUtil.combinations(null,marked,List.of(EmptySlotDisplay.INSTANCE)).right().getTag()==null,"released context");
                }
                OfflineFusionPreviewChecks.translated=b("ce:external/"+ID[i],want^1);
                ck(OfflineFusionPreviewChecks.dynamic(marked).getTag()==null,"disagreeing packet");
                OfflineFusionPreviewChecks.translated=b("ce:external/"+ID[i]+"_view_on_shelf",want);
                ck(OfflineFusionPreviewChecks.dynamic(marked).getTag()==null,"not shelf");
                OfflineFusionPreviewChecks.translated=b("minecraft:"+MATERIAL[i],want);
                ck(OfflineFusionPreviewChecks.dynamic(marked).getTag()==null,"not vanilla carrier");
                OfflineFusionPreviewChecks.translated=b("ce:external/"+ID[i],want);
                ck(OfflineFusionPreviewChecks.dynamic(j(i,main,trim,false,false,false,1)).getTag()==null,"not marker-free");
                ck(OfflineFusionPreviewChecks.dynamic(j(i,main,trim,true,true,false,1)).getTag()==null,"not cross tier model");
                ck(OfflineFusionPreviewChecks.dynamic(j(i,main,trim,true,false,true,1)).getTag()==null,"not undyed");
                ck(OfflineFusionPreviewChecks.dynamic(j(i,main,trim,true,false,false,2)).getTag()==null,"not invalid count");
            }
        }
        for(int i=0;i<TIER.length;i++) {
            var preview=j(i,0x002233,0x110022,true,false,false,1);
            OfflineFusionPreviewChecks.source=new Item("minecraft:"+MATERIAL[i],Item.builder());
            var exact=b("ce:external/"+ID[i],0x002233);
            for(var name:List.of("", " ", "\t")) {
                var blank=NbtMap.builder().putCompound("display",NbtMap.builder().putString("Name",name).build()).build();
                OfflineFusionPreviewChecks.translated=exact.toBuilder().tag(blank).build();
                ck(OfflineFusionPreviewChecks.dynamic(preview).getTag()==null,"blank names rejected");
            }
            var noLore=NbtMap.builder().putCompound("display",NbtMap.builder().putString("Name","  Bag  ").putInt("color",99).build()).build();
            OfflineFusionPreviewChecks.translated=exact.toBuilder().tag(noLore).build();
            var out=OfflineFusionPreviewChecks.dynamic(preview).getTag().getCompound("display");
            ck(out.keySet().equals(Set.of("Name"))&&out.getString("Name").equals("  Bag  "),"without lore or arbitrary data");
        }
        OfflineFusionPreviewChecks.main(args);
        System.out.println("DYNAMIC_DYED_OUTPUT_ALLOWLIST_PASS checks="+checks);
    }
}
