package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.inventory.InventoryView;

final class CreativeTrace14 {
 private static final AtomicInteger COUNT=new AtomicInteger();
 private static final Logger LOG=Logger.getLogger("DogBackpacks");
 private static boolean enabled(){return Boolean.getBoolean("dogbackpacks.traceCreative14")&&COUNT.get()<100;}
 private static void report(String s){ if(COUNT.incrementAndGet()<=100) LOG.info("[DogBackpacks CreativeTrace14] "+s); }
 private static String kind(ItemStack s){return s.isEmpty()?"air":CreativeBagMoves.special(s)?"backpack":"other";}
 private static List<String> diff(ItemStack a,ItemStack b){
  if(a.isEmpty()||b.isEmpty())return List.of();
  var keys=new HashSet<>(a.getComponentsPatch().map.keySet());
  keys.addAll(b.getComponentsPatch().map.keySet());
  var out=new ArrayList<String>();
  for(var key:keys)if(!Objects.equals(a.get(key),b.get(key)))out.add(String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(key)));
  Collections.sort(out);return out;
 }
 static void onEvent(InventoryCreativeEvent e,Player p,InventoryView view){
  if(!enabled())return;
  try{
   var proposal=CraftItemStack.asNMSCopy(e.getCursor());
   var cursor=CraftItemStack.asNMSCopy(view.getCursor());
   var current=CraftItemStack.asNMSCopy(e.getCurrentItem());
   if(!CreativeBagMoves.special(proposal)&&!CreativeBagMoves.special(cursor)&&!CreativeBagMoves.special(current))return;
   int raw=e.getRawSlot(),local=CreativeBagMoves.local(raw);
   var candidateSlotNames=new ArrayList<String>();
   if(CreativeBagMoves.special(proposal)&&cursor.isEmpty()){
    var inv=p.getInventory();
    for(int k=0;k<inv.getSize();k++){
     var s=CraftItemStack.asNMSCopy(inv.getItem(k));
     if(!CreativeBagMoves.special(s)||s.getItem()!=proposal.getItem()||k==local)continue;
     candidateSlotNames.add(k+":"+ItemStack.matches(s,proposal)+diff(s,proposal));
    }
   }
   report("raw="+raw+" local="+local+" mapped="+(raw>=0?view.convertSlot(raw):raw)+" view="+view.getType()+
    " result="+e.getResult()+" openView="+(p.getOpenInventory()==view)+" bottom="+(e.getClickedInventory()==view.getBottomInventory())+
    " allowUse="+p.hasPermission("dogbackpacks.integration.use")+" proposal="+kind(proposal)+" cursor="+kind(cursor)+" current="+kind(current)+
    " exactCursor="+ItemStack.matches(proposal,cursor)+" differingComponents="+diff(proposal,cursor)+" candidates="+candidateSlotNames);
  }catch(RuntimeException ignored){report("trace entry unavailable");}
 }
 static void onResult(InventoryCreativeEvent e, InventoryView view, CreativeBagMoves.Result result){
  if(!enabled())return;
  try{
   if(result==CreativeBagMoves.Result.PASS) return;
   report("routed raw="+e.getRawSlot()+" result="+result+" postCursor="+kind(CraftItemStack.asNMSCopy(view.getCursor()))+
       " postSlot="+kind(CraftItemStack.asNMSCopy(e.getCurrentItem())));
  }catch(RuntimeException ignored){report("trace result unavailable");}
 }
}
