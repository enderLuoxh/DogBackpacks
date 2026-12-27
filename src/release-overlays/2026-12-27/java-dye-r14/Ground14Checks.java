package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.*;
import net.minecraft.resources.Identifier;

public final class Ground14Checks {
 static void ck(boolean b,String why){if(!b)throw new AssertionError(why);n++;}
 static int n;
 public static void main(String[] args) throws Exception {
  SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var regs=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
  net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
    NmsMenuData.models(true);
  var nbt=new BackpackNbt(net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE,regs));
  var bodyStore=new OriginalGroundBody56(nbt);
  var engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
  ck(GroundAssetContract26121.javaPack(Path.of(args[0]),GroundDye140.OLD,"26.12.1"),"Java authored/ground models rejected by actual CE runtime gate");
  var cosmetic=OriginalGroundProjection57.class.getDeclaredMethod("cosmetic",MenuRules.Tier.class,int.class);
  cosmetic.setAccessible(true);
  ck(!Boolean.getBoolean(GroundDye140.FLAG),"must verify default launch");
  for(var tier:MenuRules.Tier.values())for(int heading=0;heading<8;heading++)for(int m=0;m<4;m++){
   var actor=UUID.randomUUID(); var source=NmsMenuData.create(tier,actor,UUID.randomUUID());
   var slots=new ArrayList<>(NmsMenuData.read(source).slots()); slots.set(0,new ItemStack(Items.APPLE,11));
   source=NmsMenuData.reencode(source,NmsMenuData.read(source).revision()+1,slots);
   int main=(m&1)==0?-1:0x3c44aa, trim=(m&2)==0?-1:0xb02e26;
   if(m!=0)source=NmsMenuData.recolor(source,new NmsMenuData.Tint(main,trim));
      var before=source.copy();
   var site=new OriginalGroundBody56.Site(UUID.randomUUID(),new net.minecraft.core.BlockPos(0,70,0));
   var paint=new OriginalGroundBody56.Paint(tier,heading,1,2,"dogbackpacks:placed_original_anchor");
   var stored=bodyStore.begin(engine,site,paint,source,actor);
   var bodyBytes=bodyStore.bytes(stored);
   var loaded=bodyStore.readAnchored(bodyBytes,site,paint);
   ck(loaded!=null&&loaded.placement().equals(stored.placement())&&ItemStack.matches(loaded.root(),source),"durable placement anchor/root");
   ck(NmsMenuData.projectionHeader(loaded.root()).tint().equals(new NmsMenuData.Tint(main,trim)),"rebuilt ground anchor lost saved tint");
   var draft=(ItemStack)cosmetic.invoke(null,tier,heading);
   String expected="dogbackpacks:ground_original/"+tier.name().toLowerCase(Locale.ROOT)+(heading>=4?"_diagonal":"");
   ck(draft.get(DataComponents.ITEM_MODEL).toString().equals(expected),"cosmetic model mismatch "+draft.get(DataComponents.ITEM_MODEL)+" "+expected);
   var render=GroundDye140.project(draft,GroundDye140.read(loaded.root()));
   var p=render.get(DataComponents.CUSTOM_MODEL_DATA);
   if(m==0)ck(p==null||p.flags().isEmpty(),"unstyled bag must stay on neutral ground");
   else{
    ck(p!=null&&p.flags().equals(List.of(main>=0,trim>=0)),"palette selection failed");
    ck((p.colors().get(0)&0xffffff)==(main<0?0xCC613A:main),"main RGB");
    ck((p.colors().get(1)&0xffffff)==(trim<0?0x622E1A:trim),"trim RGB");
   }
   ck(ItemStack.matches(source,before)&&NmsMenuData.read(source).slots().get(0).getCount()==11,"ground tint touched physical content");
  }
  String result="PASS "+n+" exact default-launch Java ground storage, model IDs, branch flags and both RGB"; java.nio.file.Files.writeString(Path.of(args[1]),result); System.out.println(result);
 }
}
