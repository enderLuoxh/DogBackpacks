package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.function.Supplier;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.minecraft.world.item.ItemStack;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
final class NativeGroundSettings {
 static void live(OriginalGroundEvents56 events,Player player,Block block,OriginalGroundBody56.Paint paint,UUID placement,ItemStack next,ItemStack prior){
   commit(events.engine.wornCodec(),prior,next,()->events.view(player,block,paint,placement),()->events.update(player,block,paint,placement,next,prior));
 }
 static void commit(BackpackNbt codec,ItemStack prior,ItemStack next,Supplier<ItemStack> physical,Runnable write){
   // Native edit is metadata only. No copy/move to player, hopper, or source entity.
   var a=NmsMenuData.read(prior).slots();var b=NmsMenuData.read(next).slots();
   if(a.size()!=b.size()||!ItemStack.listMatches(a,b)||!ItemStack.matches(physical.get(),prior))
        throw new IllegalStateException(MenuJournal.CONFLICT);
   var ticket=NativeTicketBridge.reserve(codec,prior,next,null,List.of(),List.of());
   try{
      write.run(); // same OriginalGroundEvents56 CAS, markUnsaved and readback
      if(!ItemStack.matches(physical.get(),next)||!NativeCuts.finish(ticket,true))throw new IllegalStateException(MenuJournal.PENDING);
   }catch(RuntimeException ex){
      // Only the same scoped original before-image proves it is safe to abort.
      try{if(ItemStack.matches(physical.get(),prior))NativeCuts.finish(ticket,false);}catch(RuntimeException again){ex.addSuppressed(again);}
      throw ex;
   }
 }
}
