package cn.bigblackdog.backpacks.integration;
import static cn.bigblackdog.backpacks.integration.NativeBoundaryChecks.*;
import cn.bigblackdog.backpacks.menu.*;import java.util.*;import net.minecraft.world.item.*;import net.minecraft.core.component.DataComponents;import net.minecraft.world.item.component.ItemContainerContents;
final class PrinterNativeChecks extends Conservation{
 static class S implements WearSwap.Slots{
   ItemStack[] items=new ItemStack[WearSwap.SIZE];S(){Arrays.fill(items,ItemStack.EMPTY);}public boolean ready(){return true;}public int hand(){return 8;}public ItemStack get(int i){return items[i];}public void put(int i,ItemStack v){items[i]=v.copy();}
 }
 static void run(boolean reload)throws Exception{
   if(reload){var saved=load("printer-native-end");expect(FirstUseReferences.read(nbt,saved).state()==FirstUseReferences.State.CURRENT,"printer balance reloaded");return;}
   var p=new S();var b=NmsMenuData.create(MenuRules.Tier.IRON,player,UUID.randomUUID());var doc=NmsMenuData.read(b);
   var contents=new ArrayList<>(doc.slots());contents.set(2,new ItemStack(Items.STONE,17));b.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(contents));p.put(35,b);
   var result=PrinterMaterialBridge.take(engine,fusion,player,p,new ItemStack(Items.STONE),()->true);
   expect(result==PrinterMaterialBridge.Result.APPLIED&&p.get(0).is(Items.STONE)&&p.get(0).getCount()==17,"actual printer could not debit 17");
   var after=p.get(35);expect(NmsMenuData.read(after).slots().get(2).isEmpty(),"printer source retained extracted stone");expect(FirstUseReferences.read(nbt,after).state()==FirstUseReferences.State.CURRENT,"printer did not record genuine new stock");
   p.put(0,ItemStack.EMPTY);p.put(35,b);
   expect(PrinterMaterialBridge.take(engine,fusion,player,p,new ItemStack(Items.STONE),()->true)==PrinterMaterialBridge.Result.UNCHANGED&&p.get(0).isEmpty(),"printer paid a stale source");
   save("printer-native-end",after);
 }
}
