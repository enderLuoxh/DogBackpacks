package cn.bigblackdog.backpacks.integration;
import static cn.bigblackdog.backpacks.integration.PreviewR11Checks.*;
import cn.bigblackdog.backpacks.menu.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.GameMode;
import org.bukkit.entity.*;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;
class StandChecks {
 static void run(){
 var fusion=new ArmorFusion(nbt);
 var handler=new FusionProtection(proxy(Plugin.class,(s,m,a)->null),fusion,engine);
 for(GameMode mode:new GameMode[]{GameMode.CREATIVE,GameMode.SURVIVAL})for(boolean fused:new boolean[]{false,true})for(var slot:new EquipmentSlot[]{EquipmentSlot.HAND,EquipmentSlot.OFF_HAND}){
 var bag=seed(MenuRules.Tier.NETHERITE);
 var item=fused?fusion.combine(new ItemStack(Items.NETHERITE_CHESTPLATE),bag):bag;
 ItemStack[] live={item.copy(),ItemStack.EMPTY};
 var inv=proxy(PlayerInventory.class,(s,m,a)->switch(m){
 case "getItem"->{expect(a[0]==slot,"read correct hand");yield b(live[0]);}
 case "setItem"->{expect(a[0]==slot,"write correct hand");live[0]=n((org.bukkit.inventory.ItemStack)a[1]);yield null;}
 default->null;});
 var equip=proxy(EntityEquipment.class,(s,m,a)->switch(m){
 case "getChestplate"->b(live[1]);
 case "setChestplate"->{live[1]=n((org.bukkit.inventory.ItemStack)a[0]);yield null;}
 default->null;});
 var actor=proxy(Player.class,(s,m,a)->switch(m){case "getInventory"->inv;case "getGameMode"->mode;case "getUniqueId"->PLAYER;default->null;});
 var stand=proxy(ArmorStand.class,(s,m,a)->m.equals("getEquipment")?equip:null);
 var swap=seed(MenuRules.Tier.LEATHER);
 for(int step=0;step<4;step++){
  if(step==1)live[0]=swap.copy();
  if(step==3)live[0]=ItemStack.EMPTY;
  var prev=live.clone();
  var event=new PlayerArmorStandManipulateEvent(actor,stand,b(live[0]),b(live[1]),EquipmentSlot.CHEST,slot);
  handler.stand(event);
  expect(event.isCancelled()==(step==0&&mode==GameMode.CREATIVE),"manual transfer only for empty creative");
  if(!event.isCancelled()){live[0]=prev[1];live[1]=prev[0];}
  expect(ItemStack.matches(live[0],prev[1])&&ItemStack.matches(live[1],prev[0]),"exchange conservation");
 }
 expect(live[1].isEmpty()&&ItemStack.matches(item,live[0]),"take back exact item");
 var restored=fused?fusion.bag(live[0]):live[0];
 expect(NmsMenuData.read(restored).slots().get(0).getCount()==11,"11 apples returned");
 }
 System.out.println("Stand event checks passed, native swaps simulated");
 }
}
