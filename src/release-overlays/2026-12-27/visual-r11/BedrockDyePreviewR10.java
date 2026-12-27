package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import java.util.function.BiFunction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.geysermc.geyser.api.GeyserApi;

/** A result-slot decoration, not a craftable/source/storage item. */
final class BedrockDyePreviewR10 {
 static final int FLAG=7;
 private BedrockDyePreviewR10(){}
 static List<Boolean> stamp(List<Boolean> previous){
  if(previous.size()>FLAG)return previous;
  var values=new ArrayList<Boolean>(previous);
  while(values.size()<FLAG)values.add(false);
  values.add(true);
  return List.copyOf(values);
 }
 @SuppressWarnings("unchecked") private static boolean bedrockReady(HumanEntity target){
  try{
   var api=GeyserApi.api();
   if(api==null)return false;
   var e=api.extensionManager().extension("dogbackpacks");
   return e!=null&&e.isEnabled()&&e instanceof BiFunction<?,?,?> f&&
       Boolean.TRUE.equals(((BiFunction<UUID,Object[],Boolean>)f).apply(target.getUniqueId(),new Object[]{"dbp-ground.preview"}));
  }catch(RuntimeException|LinkageError unavailable){return false;}
 }
 static ItemStack decorate(ItemStack authentic,PrepareItemCraftEvent e) {
  return bedrockReady(e.getView().getPlayer())?displayCopy(authentic):authentic;
 }
 static ItemStack displayCopy(ItemStack authentic){
  if(authentic==null||authentic.isEmpty()||!NmsMenuData.mightBeBackpack(authentic)||ArmorFusion.isFused(authentic))return authentic;
  try{
   var bag=NmsMenuData.projectionHeader(authentic);
   var cmd=authentic.get(DataComponents.CUSTOM_MODEL_DATA);
   if(bag==null||bag.tint()==null||bag.tint().main()<0||cmd==null||cmd.colors().isEmpty()||
      (cmd.colors().get(0)&0xffffff)!=bag.tint().main()||cmd.flags().size()>FLAG)return authentic;
   var copy=authentic.copy();
   copy.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(cmd.floats(),stamp(cmd.flags()),cmd.strings(),cmd.colors()));
   int rgb=bag.tint().main();
   for(var color:net.minecraft.world.item.DyeColor.values()){
    if((net.minecraft.world.item.component.DyedItemColor.applyDyes((net.minecraft.world.item.component.DyedItemColor)null,List.of(color)).rgb()&0xffffff)!=rgb)continue;
    String tier=bag.profile().tier().name().toLowerCase(Locale.ROOT);
    String suffix=tier+"_"+String.format(Locale.ROOT,"%06x",rgb);
    copy.set(DataComponents.ITEM_MODEL,net.minecraft.resources.Identifier.parse("dogbackpacks:preview/"+suffix));
    String label=switch(tier){case "leather"->"皮革";case "copper"->"铜";case "iron"->"铁";case "gold"->"金";case "diamond"->"钻石";case "netherite"->"下界合金";default->throw new IllegalArgumentException(tier);};
    copy.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal(label+"背包"));
    break;
   }
   return copy;
  }catch(RuntimeException invalid){return authentic;}
 }
 static boolean shownMatches(ItemStack shown,ItemStack authentic){
  return ItemStack.matches(shown,authentic)||ItemStack.matches(shown,displayCopy(authentic));
 }
 static boolean take(ItemStack authentic,ItemStack shown,CraftItemEvent event,List<ItemStack> grid,BackpackEngine engine){
  if(!ItemStack.matches(shown,authentic)&&(!bedrockReady(event.getWhoClicked())||!shownMatches(shown,authentic)))return false;
  // Existing path retains live grid checks/reserve/commit and delivers the freshly computed, unmarked authorized result.
  return NativeDyeCraft.checkedTake(authentic,authentic,event,grid,engine);
 }
}
