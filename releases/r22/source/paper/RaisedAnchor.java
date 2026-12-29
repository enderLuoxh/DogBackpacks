package cn.bigblackdog.backpacks.integration;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import org.bukkit.FluidCollisionMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.entity.Player;

final class RaisedAnchor {
 private static final Set<String> OWNED_RAISED=Set.of("craftengine:custom_2917","craftengine:custom_2918",
     "craftengine:custom_2919","craftengine:custom_2920","craftengine:custom_2921",
     "craftengine:custom_2922","craftengine:custom_2923","craftengine:custom_2924");
 static boolean registered(Block block){
  return block instanceof CraftBlock craft&&OWNED_RAISED.contains(
      BuiltInRegistries.BLOCK.getKey(craft.getBlockState().getBlock()).toString());
 }
 static boolean firstOutline(Player p,Block bag){
  var gameReach=p.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
  double distance=gameReach==null?4.5:gameReach.getValue();
  if(distance<=0||!Double.isFinite(distance))return false;
  var hit=p.rayTraceBlocks(distance,FluidCollisionMode.NEVER);
  return hit!=null && hit.getHitBlock()!=null && same(bag,hit.getHitBlock());
 }
 static boolean same(Block a,Block b){
  return a!=null&&b!=null&&a.getWorld()==b.getWorld()&&a.getX()==b.getX()&&a.getY()==b.getY()&&a.getZ()==b.getZ();
 }
 static Block support(Player p,Block bag){
  return registered(bag)&&firstOutline(p,bag)?bag.getRelative(BlockFace.DOWN):null;
 }
}