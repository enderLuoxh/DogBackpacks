import java.nio.file.*;
import net.minecraft.nbt.*;

public class ReadEquipment {
 static void item(String slot, CompoundTag it) {
   if (it.isEmpty()) return;
   var comp=it.getCompoundOrEmpty("components");
   var data=comp.getCompoundOrEmpty("minecraft:custom_data");
   System.out.printf("%s type=%s fusion=%s ordinary=%s model=%s equippable=%s%n",slot,it.getStringOr("id",""),data.contains("dogbackpacks:armor_fusion_v1"),data.contains("dogbackpacks_basic"),comp.getStringOr("minecraft:item_model",""),comp.getCompoundOrEmpty("minecraft:equippable").getStringOr("slot",""));
 }
 public static void main(String[] args)throws Exception{
  var n=NbtIo.readCompressed(Path.of(args[0]),NbtAccounter.create(1_000_000));
  System.out.println("equipment/inventory keys "+n.keySet().stream().filter(k->k.toLowerCase().matches(".*(equip|inventory|selected|armor|items|hands).*")).toList());
  for(String k:n.keySet())if(k.toLowerCase().contains("equip")||k.toLowerCase().contains("inventory")) {
    var node=n.get(k);
    if(node instanceof CompoundTag q)System.out.println(k+" compound relevant fields: "+q.keySet().stream().filter(x->x.matches("(?i).*chest.*|.*slot.*|inventory|mainhand|offhand|ArmorItems|HandItems")).toList());
    if(node instanceof ListTag inv)System.out.printf("%s length=%d%n",k,inv.size());
  }
  var eq=n.getCompound("equipment").orElseGet(()->n.getCompoundOrEmpty("Equipment"));
  var inv=n.getList("Inventory").orElseGet(()->n.getListOrEmpty("inventory"));
  int held=n.getIntOr("SelectedItemSlot",n.getIntOr("selected_slot",0));
  for(String slot:new String[]{"chest","mainhand","offhand","head"})item("equipment."+slot,eq.getCompoundOrEmpty(slot));
  for(Tag t:inv)if(t instanceof CompoundTag x){
    int slot=x.getIntOr("Slot",x.getIntOr("slot",127)); if(slot==127){System.out.println("unresolved inventory index schema "+x.keySet().stream().filter(k->k.toLowerCase().contains("slot")).toList()); continue;}
    if(slot==held||slot==102||slot==103||slot==-106||slot==150)item("inventory.chest/held slot "+slot,x);
  }
 }
}
