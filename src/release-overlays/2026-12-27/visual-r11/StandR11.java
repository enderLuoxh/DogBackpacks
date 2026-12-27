package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import org.bukkit.GameMode;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

final class StandR11 {
 // Vanilla copies into an empty slot with infinite materials. Move that exact stack instead.
 static boolean transfer(PlayerArmorStandManipulateEvent e,ArmorFusion fusion){
  if(e.isCancelled())return true;
  if(e.getSlot()!=EquipmentSlot.CHEST||!e.getArmorStandItem().isEmpty()||e.getPlayerItem().isEmpty()
    ||e.getPlayer().getGameMode()!=GameMode.CREATIVE)return false;
  var in=CraftItemStack.asNMSCopy(e.getPlayerItem());
  if(ArmorFusion.isFused(in)){
   try{if(fusion.bag(in).isEmpty())return false;}catch(IllegalArgumentException invalid){return false;}
  }else if(!NmsMenuData.mightBeBackpack(in))return false;
  var hand=e.getHand();
  var inv=e.getPlayer().getInventory();
  var equipment=e.getRightClicked().getEquipment();
  e.setCancelled(true);
  if((hand!=EquipmentSlot.HAND&&hand!=EquipmentSlot.OFF_HAND)||equipment==null)return true;
  ItemStack original=e.getPlayerItem().clone();
  if(original.getAmount()!=1||!same(original,inv.getItem(hand))||!empty(equipment.getChestplate()))return true;
  try{
   inv.setItem(hand,ItemStack.empty());
   if(!empty(inv.getItem(hand))||!empty(equipment.getChestplate()))return true;
   equipment.setChestplate(original.clone());
   if(!same(original,equipment.getChestplate()))throw new IllegalStateException("Stand chest write failed");
  }finally{
   if(!same(original,equipment.getChestplate())&&empty(inv.getItem(hand)))inv.setItem(hand,original);
  }
  return true;
 }
 static boolean empty(ItemStack a){return a==null||a.isEmpty();}
 static boolean same(ItemStack a,ItemStack b){return !empty(b)&&net.minecraft.world.item.ItemStack.matches(CraftItemStack.asNMSCopy(a),CraftItemStack.asNMSCopy(b));}
}
