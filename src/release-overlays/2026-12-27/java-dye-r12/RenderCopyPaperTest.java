import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import cn.bigblackdog.backpacks.menu.*;

class RenderCopyPaperTest {
  private static int checks;
  private static void verify(boolean p) { if(!p)throw new AssertionError("check "+checks); checks++; }
  public static void main(String[] args) {
    SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
    var regs=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
    net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs)
       .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
    for (boolean models:new boolean[]{false,true}) {
      NmsMenuData.models(models);
      for(var tier:MenuRules.Tier.values())for(int mask=0;mask<4;mask++) {
        int main=(mask&1)==0?-1:0x3c44aa;
        int trim=(mask&2)==0?-1:0xb02e26;
        var tint=new NmsMenuData.Tint(main,trim);
        ItemStack worn=null; if(models) worn=NmsMenuData.projection(tier,tint); else { try { NmsMenuData.projection(tier,tint); throw new AssertionError("projection allowed when disabled"); } catch (IllegalStateException off) { verify(off.getMessage().equals("models off")); } }
        var preview=NmsMenuData.previewModel(tier,tint);
        for(var stack:(models?List.of(worn,preview):List.of(preview))){
          var tags=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
          var marker=tags.getCompound("dogbackpacks_render_tint");
          boolean expected=(stack==worn||models)&&(mask==1||mask==2);
          verify(marker.isPresent()==expected);
          verify(!tags.contains("dogbackpacks_basic"));
          if(expected){
            String k=mask==1?"dye_trim":"dye_main";
            verify(marker.get().size()==1);
            verify(marker.get().getInt(k).orElseThrow()==-1);
            var c=stack.get(DataComponents.CUSTOM_MODEL_DATA);
            verify(c!=null&&c.colors().size()==2);
            verify((c.colors().get(mask==1?0:1)&0xffffff)==(mask==1?main:trim));
          }
        }
        if(models&&mask>0) {
          var seed=NmsMenuData.create(tier,UUID.randomUUID(),UUID.randomUUID());
          var held=NmsMenuData.recolor(seed,tint);
          var tags=held.get(DataComponents.CUSTOM_DATA).copyTag();
          verify(!tags.contains("dogbackpacks_render_tint"));
          verify(tags.getCompound("dogbackpacks_basic").isPresent());
          verify(NmsMenuData.projectionHeader(held).tint().equals(tint));
        }
      }
    }
    System.out.println("PASS "+checks+" actual combined Paper marker / carried and worn channel checks");
  }
}
