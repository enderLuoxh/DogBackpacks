package cn.bigblackdog.backpacks.integration;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
class Fix {
 static String explainFailure(BackpackEngine.Result r){
  if(r.refusal()!=BackpackEngine.Refusal.INVALID_ITEM)return actionRefusal(r.refusal());
  return invalidReason(r);
 }
 static String invalidReason(BackpackEngine.Result r){
  if(r.refusal()!=BackpackEngine.Refusal.INVALID_ITEM)return "";
  String d=r.detail();
  if(d==null)return "物品数据校验失败，未修改。";
  if(!d.endsWith("。"))d+="。";
  return switch(d){
   case "无法读取物品堆叠上限。","物品数量不在安全范围。","背包模块标记无效，未修改。","背包唱片专用槽标记无效，未修改。","主手背包与物品栏不一致。" -> d;
   default -> "背包或物品栏数据校验失败，未修改。";
  };
 }
 static String actionRefusal(BackpackEngine.Refusal refusal){throw new AssertionError();}
 static boolean preventCopy(PlayerArmorStandManipulateEvent event){
  if(!event.getArmorStandItem().isEmpty()||event.getPlayerItem().isEmpty())return false;
  var item=CraftItemStack.unwrap(event.getPlayerItem());
  if(!ArmorFusion.isFused(item)&&!NmsMenuData.mightBeBackpack(item))return false;
  if(!((CraftPlayer)event.getPlayer()).getHandle().hasInfiniteMaterials())return false;
  event.setCancelled(true);
  event.getPlayer().sendMessage("创造模式会复制背包。请切换生存模式后再放到空盔甲架上。");
  return true;
 }
}
