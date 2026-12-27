package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import cn.bigblackdog.backpacks.menu.MenuRules;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
public final class HandPaperChecks {
 static int checks;
 static void require(boolean b,String msg){if(!b)throw new AssertionError(msg);checks++;}
 public static void main(String[] a) {
  SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var regs=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
  net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs)
   .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
  UUID owner=UUID.randomUUID();
  NmsMenuData.models(true);
  int i=0;
  int[] palette={16383998,16351261,13061821,3847130,16701501,8439583,15961002,4673362,10329495,1481884,8991416,3949738,8606770,6192150,11546150,1908001};
  for(var t:List.of(MenuRules.Tier.LEATHER,MenuRules.Tier.COPPER,MenuRules.Tier.IRON,MenuRules.Tier.GOLD,MenuRules.Tier.DIAMOND,MenuRules.Tier.NETHERITE)){
   int tier=++i;
   ItemStack a1=NmsMenuData.create(t,owner,UUID.randomUUID()), b1=NmsMenuData.create(t,owner,UUID.randomUUID()), chest=NmsMenuData.create(t,owner,UUID.randomUUID());
   for(int n=0;n<=16;n++){
    int v=n==16?0x123456:palette[n], e=n==16?0x60af37:palette[15-n];
    var a2=NmsMenuData.recolor(a1,new NmsMenuData.Tint(v,e));
    var b2=NmsMenuData.recolor(b1,new NmsMenuData.Tint(e,v));
    var c2=NmsMenuData.recolor(chest,new NmsMenuData.Tint(0x222222,0xdddddd));
    require(!ItemStack.isSameItemSameComponents(a2,b2),"same tier but independent physical identity");
    require(BedrockHandColor13.sample(c2).main()==0x222222,"unrelated chest RGB unchanged");
    var main=BedrockHandColor13.sample(a2);var off=BedrockHandColor13.sample(b2);
    require(Arrays.equals(BedrockHandColor13.slots(main,off),new int[]{tier,v,e,tier,e,v}),"native held source "+tier+" / "+n);
    require(Arrays.equals(BedrockHandColor13.slots(off,main),new int[]{tier,e,v,tier,v,e}),"swap native held source");
    require(Arrays.equals(BedrockHandColor13.slots(main,BedrockHandColor13.sample(ItemStack.EMPTY)),new int[]{tier,v,e,0,-1,-1}),"drop native held slot");
    var c3=new ItemStack(Items.DIAMOND_CHESTPLATE);
    require(BedrockHandColor13.sample(c3).tier()==0,"other armor cannot pick up tint");
   }
  }
  System.out.println("PASS "+checks+" real Paper NMS stack/header samples: six tiers, exact standard + mixed RGB, swap/drop, separate chest, ordinary non-backpack armor");
 }
}
