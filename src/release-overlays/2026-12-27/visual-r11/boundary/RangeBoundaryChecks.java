package cn.bigblackdog.backpacks.integration;
import static cn.bigblackdog.backpacks.integration.NativeBoundaryChecks.*;
import cn.bigblackdog.backpacks.menu.*;import java.util.*;import net.minecraft.world.item.*;import org.bukkit.NamespacedKey;import org.bukkit.persistence.PersistentDataType;
final class RangeBoundaryChecks extends Conservation{
 static void run(boolean reload)throws Exception{
   Class.forName("cn.bigblackdog.backpacks.integration.GroundRadius62Native",true,RangeBoundaryChecks.class.getClassLoader());
   if(reload){var end=load("range-native-after");expect(take(end,true)==15,"range plus menu conserved after restart");return;}
   var old=deposit();var p=new Physical(old);var doc=NmsMenuData.read(old);var slots=new ArrayList<>(doc.slots());slots.set(3,new ItemStack(Items.APPLE,15));
   var next=NmsMenuData.reencode(old,doc.revision()+1,slots);var k=new NamespacedKey("dogbackpacks","synthetic-range-receipt");var type=PersistentDataType.BYTE_ARRAY;
   var stage0=new byte[]{1,2};var stage1=new byte[]{3,4};p.pdc.set(k,type,stage0);var prior=p.bytes(old);var newer=p.bytes(next);
   expect(NativeRangeBoundary.current(nbt,old),"genuine range source admitted");
   expect(NativeRangeBoundary.write(nbt,old,next,p.pdc,()->p.dirty=true,site.key(),k,prior,newer,stage1),"native range credit");
   expect(p.dirty&&Arrays.equals(stage1,p.pdc.get(k,type))&&total(p.item())==15,"range did not write native state/receipt");
   expect(!NativeRangeBoundary.current(nbt,old),"stale source should remain on ground before debit");
   expect(!NativeRangeBoundary.write(nbt,old,next,p.pdc,()->{},site.key(),k,prior,newer,stage1),"range reissued same credit");
   expect(FirstUseReferences.read(nbt,next).state()==FirstUseReferences.State.CURRENT,"range update misclassified a genuine bag");
   save("range-native-after",p.item());
 }
}
