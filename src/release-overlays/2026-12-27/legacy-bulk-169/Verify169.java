package cn.bigblackdog.backpacks.integration;
import java.nio.file.*;
import java.util.*;
import cn.bigblackdog.backpacks.menu.*;
import net.minecraft.world.item.*;
class Verify169 {
 public static void main(String[] a)throws Exception{
  var nbt=OldImages.bootstrap();System.setProperty("dogbackpacks.offline.journal",a[1]);
  var current=nbt.decodeInventory(Files.readAllBytes(Path.of(a[0])),1048576).stream().filter(x->!x.isEmpty()).findFirst().orElseThrow();
  var doc=NmsMenuData.read(current);
  if(FirstUseReferences.read(nbt,current).state()!=FirstUseReferences.State.CURRENT)throw new AssertionError("migration lost old items");
  var restored=NmsMenuData.create(MenuRules.Tier.LEATHER,doc.owner(),doc.instance());
  if(FirstUseReferences.read(nbt,restored).usable())throw new AssertionError("restored old copy accepted");
  try{FirstUseReferences.bindForMutation(nbt,restored);throw new AssertionError("restored old copy changed authority");}catch(IllegalStateException expected){}
  var issued=NmsMenuData.create(MenuRules.Tier.LEATHER,doc.owner(),UUID.randomUUID());
  FirstUseReferences.bindForMutation(nbt,issued);
  if(FirstUseReferences.read(nbt,issued).state()!=FirstUseReferences.State.CURRENT)throw new AssertionError("normal pristine issuance");
  System.out.println("VERIFY169 exact imported image CURRENT; same-ID older restored carrier rejected; new synthetic pristine issuance CURRENT");
 }
}
