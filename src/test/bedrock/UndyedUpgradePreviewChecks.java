package org.geysermc.geyser.inventory.recipe;
import java.util.*;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.platform.spigot.shaded.net.kyori.adventure.key.Key;
import org.geysermc.geyser.platform.spigot.shaded.net.kyori.adventure.text.Component;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.*;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.*;
public final class UndyedUpgradePreviewChecks {
 static int n;
 static void check(boolean b,String description){n++;if(!b)throw new AssertionError(description);}
 static SlotDisplay javaResult(int i, int marker, String name){
   var parts=new DataComponents(new HashMap<>());
   var root=NbtMap.builder().putInt("format",3).putString("tier",DyePreviewChecks.TIER[i]).putString("instance","private");
   switch(marker){
     case 1 -> root.putInt("dye_main",-1).putInt("dye_trim",-1);
     case 2 -> root.putInt("dye_trim",-1);
     case 3 -> root.putString("dye_main","-1").putInt("dye_trim",-1);
     case 4 -> parts.put(DataComponentTypes.CUSTOM_MODEL_DATA,new CustomModelData(List.of(),List.of(),List.of(),List.of(0xffff0000,0xffffffff)));
     case 5 -> root.putInt("format",2);
     default -> { }
   }
   parts.put(DataComponentTypes.CUSTOM_DATA,NbtMap.builder().putCompound("dogbackpacks_basic",root.build()).build());
   parts.put(DataComponentTypes.ITEM_MODEL,Key.key("dogbackpacks:backpack/"+DyePreviewChecks.TIER[i].toLowerCase(Locale.ROOT)));
   parts.put(DataComponentTypes.CUSTOM_NAME,Component.text(name));
   return new ItemStackSlotDisplay(new ItemStack(100+i,1,parts));
 }
 static void verifyDiamond(boolean baseline) {
   var d=4;var label="钻石背包";
   var input=javaResult(d,0,label);
   var material="minecraft:diamond";
   OfflineFusionPreviewChecks.source=new Item(material,Item.builder());
   var original=DyePreviewChecks.b("ce:external/"+DyePreviewChecks.ID[d],-1);
   var actualName=org.geysermc.geyser.translator.item.ItemTranslator.getJavaCustomName(((ItemStackSlotDisplay)input).itemStack().getDataComponentsPatch());
   check(actualName.equals(Component.text(label)),"runtime ItemTranslator#getJavaCustomName reads authoritative upgrade label");
   var fixed=original.toBuilder().tag(NbtMap.builder().putCompound("display",NbtMap.builder().putString("Name",label).build()).build()).build();
   OfflineFusionPreviewChecks.translated=fixed;
   var shown=OfflineFusionPreviewChecks.dynamic(input);
   check(shown.getCount()==1&&shown.getDefinition().equals(original.getDefinition()),"actual Geyser preview keeps target tier identifier");
   check(baseline ? shown.getTag()==null : label.equals(shown.getTag().getCompound("display").getString("Name")),"actual Geyser dynamic recipe prediction changes only displayed title");
 }
 public static void main(String... args){
   boolean baseline=List.of(args).contains("--baseline");
   org.geysermc.geyser.registry.populator.DataComponentRegistryPopulator.load(org.geysermc.geyser.GeyserResources.DEFAULT);
   verifyDiamond(baseline);
   if(baseline){System.out.println("BASELINE_LOSES_UNDYED_UPGRADE_NAME checks="+n);return;}
   for(int i=0;i<DyePreviewChecks.TIER.length;i++){
     OfflineFusionPreviewChecks.source=new Item("minecraft:"+DyePreviewChecks.MATERIAL[i],Item.builder());
     var actual=DyePreviewChecks.b("ce:external/"+DyePreviewChecks.ID[i],-1);
     OfflineFusionPreviewChecks.translated=actual;
     for(int marker=0;marker<=1;marker++){
       var input=javaResult(i,marker,"Upgrade pack");
       check(RecipeUtil.combinations(null,input,List.of(EmptySlotDisplay.INSTANCE)).right().getTag()==null,"static recipes excluded");
       var shown=OfflineFusionPreviewChecks.dynamic(input);
       check(shown.getCount()==1&&shown.getDefinition().equals(actual.getDefinition()),"count + tier unchanged");
       check(shown.getTag().keySet().equals(Set.of("display")),"undyed preview has no customColor / private material");
       check(shown.getTag().getCompound("display").keySet().equals(Set.of("Name","Lore")),"only name & lore preserved");
       check(actual.getTag().containsKey("private_input"),"original translated item was not modified");
     }
     for(int marker:new int[]{2,3,4,5}){
       check(OfflineFusionPreviewChecks.dynamic(javaResult(i,marker,"no")).getTag()==null,"mismatched dye marker/format excluded");
     }
     OfflineFusionPreviewChecks.translated=DyePreviewChecks.b("ce:external/"+DyePreviewChecks.ID[i],0x00bb55);
     check(OfflineFusionPreviewChecks.dynamic(javaResult(i,0,"no")).getTag()==null,"unexpected translated tint fails exact check");
   }
   DyePreviewChecks.main(args);
   System.out.println("UNDYED_UPGRADE_DISPLAY_PASS checks="+n);
 }
}
