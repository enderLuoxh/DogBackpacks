package cn.bigblackdog.backpacks.integration;
import net.minecraft.world.item.ItemStack;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.inventory.EquipmentSlot;
class Bench {
 ArmorFusion fusion;
 boolean creative,cancelled;
 ItemStack chest=ItemStack.EMPTY,hand;
 org.bukkit.inventory.ItemStack getPlayerItem(){return CraftItemStack.asBukkitMirror(hand);}
 org.bukkit.inventory.ItemStack getArmorStandItem(){return CraftItemStack.asBukkitMirror(chest);}
 EquipmentSlot getSlot(){return EquipmentSlot.CHEST;}
 void setCancelled(boolean b){cancelled=b;}
 Bench getPlayer(){return this;}
 Bench getHandle(){return this;}
 boolean hasInfiniteMaterials(){return creative;}
 void sendMessage(String s){}
 void setItemSlot(net.minecraft.world.entity.EquipmentSlot slot,ItemStack stack){chest=stack;}
 void setItemInHand(net.minecraft.world.InteractionHand slot,ItemStack stack){hand=stack;}
 void stand(Bench event){throw new AssertionError();}
 boolean swap(Bench player,net.minecraft.world.entity.EquipmentSlot slot,ItemStack held,net.minecraft.world.InteractionHand arm,ItemStack worn){throw new AssertionError();}
 void click(){cancelled=false;stand(this);if(!cancelled)Conservation.check(swap(this,net.minecraft.world.entity.EquipmentSlot.CHEST,hand,net.minecraft.world.InteractionHand.MAIN_HAND,chest),"swap");}
 static void run(ArmorFusion fusion,ItemStack stack,boolean fixed){
  for(boolean c:new boolean[]{false,true}){
   var b=new Bench();b.creative=c;b.fusion=fusion;b.hand=stack.copy();b.click();
   if(c&&fixed){Conservation.check(b.cancelled&&b.chest.isEmpty()&&ItemStack.matches(stack,b.hand),"prevent");System.out.println("creative guarded fused="+ArmorFusion.isFused(stack));continue;}
   Conservation.check(ItemStack.matches(b.chest,stack)&&!b.cancelled,"place");
   if(c){Conservation.check(ItemStack.matches(b.hand,stack),"copy");System.out.println("r9 infinite exact duplicate fused="+ArmorFusion.isFused(stack));b.hand=ItemStack.EMPTY;}
   else Conservation.check(b.hand.isEmpty(),"consumed");
   b.click();Conservation.check(b.chest.isEmpty()&&ItemStack.matches(stack,b.hand),"retrieve");
   if(!c)System.out.println("survival stand exact return fused="+ArmorFusion.isFused(stack));
  }
 }
}
