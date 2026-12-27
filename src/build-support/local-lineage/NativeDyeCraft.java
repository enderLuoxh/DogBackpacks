package cn.bigblackdog.backpacks.integration;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.DyeItem;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.ClickType;

final class NativeDyeCraft {
 enum Outcome { APPLIED, UNCHANGED, PENDING }
 interface Port {
    List<ItemStack> grid(); void grid(List<ItemStack> next);
    ItemStack output(); void output(ItemStack next);
    boolean active();
 }
 static boolean checkedTake(ItemStack wanted,ItemStack shown,CraftItemEvent e,List<ItemStack> grid,BackpackEngine engine){
    if(!ItemStack.matches(wanted,shown))return false;
    live(e,grid,wanted,engine);return true;
 }

 static void live(CraftItemEvent event,List<ItemStack> expected,ItemStack dyed,BackpackEngine engine){
    if(event.isCancelled()||!(event.getWhoClicked() instanceof Player player))return;
    // Cancel native handling: this single path now owns both material debit and delivery.
    event.setCancelled(true);
    var click=event.getClick();
    boolean shift=click==ClickType.SHIFT_LEFT||click==ClickType.SHIFT_RIGHT;
    if(!shift&&click!=ClickType.LEFT&&click!=ClickType.RIGHT)return;
    var gui=event.getInventory();var inv=player.getInventory();var view=event.getView();
    int dest=-1;
    if(shift){
       for(int i=8;i>=0;i--)if(CraftItemStack.asNMSCopy(inv.getItem(i)).isEmpty()){dest=i;break;}
       if(dest<0)for(int i=35;i>=9;i--)if(CraftItemStack.asNMSCopy(inv.getItem(i)).isEmpty()){dest=i;break;}
       if(dest<0)return;
    }
    int slot=dest;
    transact(engine.wornCodec(),new Port(){
      public List<ItemStack> grid(){return Arrays.stream(gui.getMatrix()).map(CraftItemStack::asNMSCopy).toList();}
      public void grid(List<ItemStack> x){gui.setMatrix(x.stream().map(CraftItemStack::asBukkitCopy).toArray(org.bukkit.inventory.ItemStack[]::new));}
      public ItemStack output(){return CraftItemStack.asNMSCopy(slot<0?player.getItemOnCursor():inv.getItem(slot));}
      public void output(ItemStack x){var copy=CraftItemStack.asBukkitCopy(x);if(slot<0)player.setItemOnCursor(copy);else inv.setItem(slot,copy);}
      public boolean active(){return player.isOnline()&&player.getOpenInventory().getTopInventory().equals(view.getTopInventory());}
    },expected,dyed);
 }
 static Outcome transact(BackpackNbt codec,Port port,List<ItemStack> prior,ItemStack next){
    if(!port.active()||!port.output().isEmpty()||!ItemStack.listMatches(prior,port.grid()))return Outcome.UNCHANGED;
    var remaining=new ArrayList<ItemStack>(prior.size());ItemStack old=null;
    for(var i:prior){
       if(i.isEmpty()){remaining.add(ItemStack.EMPTY);continue;}
       if(NmsMenuData.mightBeBackpack(i)){
          if(old!=null||i.getCount()!=1||ArmorFusion.isFused(i))return Outcome.UNCHANGED;
          old=i;remaining.add(ItemStack.EMPTY);
       }else{
          if(!(i.getItem() instanceof DyeItem)&&!i.has(DataComponents.DYE))return Outcome.UNCHANGED;
          remaining.add(i.copyWithCount(i.getCount()-1));
       }
    }
    if(old==null||next.getCount()!=1||ArmorFusion.isFused(next)||
      !ItemStack.listMatches(NmsMenuData.read(old).slots(),NmsMenuData.read(next).slots()))return Outcome.UNCHANGED;
    MenuJournal ticket;
    try{ticket=NativeTicketBridge.reserve(codec,old,next,null,List.of(),List.of());}
    catch(IllegalStateException no){return Outcome.UNCHANGED;}
    if(!port.active()||!port.output().isEmpty()||!ItemStack.listMatches(prior,port.grid())){
      NativeCuts.finish(ticket,false);return Outcome.UNCHANGED;
    }
    try{
      port.grid(remaining);
      if(!port.active()||!port.output().isEmpty()||!ItemStack.listMatches(remaining,port.grid()))throw new IllegalStateException("craft input readback");
      port.output(next.copy());
      if(!port.active()||!ItemStack.matches(port.output(),next)||!ItemStack.listMatches(remaining,port.grid()))throw new IllegalStateException("craft delivery readback");
      return NativeCuts.finish(ticket,true)?Outcome.APPLIED:Outcome.PENDING;
    }catch(RuntimeException ex){
      try{
       if(!port.active())return Outcome.PENDING;
       var output=port.output();if(!output.isEmpty()&&!ItemStack.matches(output,next))return Outcome.PENDING;
       var now=port.grid();if(now.size()!=prior.size())return Outcome.PENDING;
       for(int i=0;i<now.size();i++)if(!ItemStack.matches(now.get(i),prior.get(i))&&!ItemStack.matches(now.get(i),remaining.get(i)))return Outcome.PENDING;
       if(!output.isEmpty())port.output(ItemStack.EMPTY);
       if(!port.output().isEmpty())return Outcome.PENDING;
       if(!ItemStack.listMatches(now,prior))port.grid(prior);
       if(port.output().isEmpty()&&ItemStack.listMatches(prior,port.grid())&&NativeCuts.finish(ticket,false))return Outcome.UNCHANGED;
      }catch(RuntimeException uncertain){/* native player state unchanged by any later retry */}
      return Outcome.PENDING;
    }
 }
}
