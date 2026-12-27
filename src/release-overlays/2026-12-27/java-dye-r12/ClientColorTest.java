import java.nio.file.*;
import java.io.*;
import java.util.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.ClientBootstrap;
import net.minecraft.client.renderer.item.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;

class ClientColorTest {
  public static void main(String[] args) throws Exception {
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
    ClientBootstrap.bootstrap();
    ((net.minecraft.core.Holder.Reference<Item>)Items.NETHERITE_INGOT.builtInRegistryHolder()).bindComponents(net.minecraft.core.component.DataComponentMap.EMPTY); int checks=0;
    for(String tier:List.of("leather","copper","iron","gold","diamond","netherite")) {
      Path json=Path.of(args[0],"Java-only-overlay/assets/dogbackpacks/items/backpack",tier+".json");
      var item=ClientItem.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString(Files.readString(json))).getOrThrow();
      for (int mask=0;mask<4;mask++) {
        for (int rgb: new int[]{0,0x3C44AA,0xB02E26,0xffffff,0xCC623A,0x622E1A}) {
          for(boolean renderOnly:new boolean[]{false,true}) { int main=(mask&1)==0?-1:rgb;
          int trim=(mask&2)==0?-1:rgb^0xffffff;
          ItemStack stack=new ItemStack(Items.NETHERITE_INGOT);
          var nbt=new CompoundTag(); var root=new CompoundTag();
          root.putInt("dye_main",main);
          root.putInt("dye_trim",trim);
          nbt.put(renderOnly?"dogbackpacks_render_tint":"dogbackpacks_basic",root);
          stack.set(DataComponents.CUSTOM_DATA,CustomData.of(nbt));
          if(mask!=0) stack.set(DataComponents.CUSTOM_MODEL_DATA,
            new CustomModelData(List.of(),List.of(),List.of(),
                  List.of(main<0?0xCC623A:0xff000000|main,trim<0?0x622E1A:0xff000000|trim)));
          for (var view:ItemDisplayContext.values()) {
            var model=item.model();
            while(model instanceof ConditionalItemModel.Unbaked c) {
              model=c.property().get(stack,null,null,0,view)?c.onTrue():c.onFalse();
            }
            var m=(CuboidItemModelWrapper.Unbaked) model;
            String suffix=mask==0?"":"_java_dye_"+mask;
            if (!m.model().toString().equals("dogbackpacks:item/backpack/"+tier+suffix)) throw new AssertionError(m.model()+" "+tier+" "+mask+" "+view);
            if((mask&1)!=0 &&(m.tints().get(0).calculate(stack,null,null)&0xffffff)!=main)throw new AssertionError("main");
            if((mask&2)!=0 &&(m.tints().get(1).calculate(stack,null,null)&0xffffff)!=trim)throw new AssertionError("trim");
            checks++;
          }
        }
      }
    }
    } System.out.println("PASS "+checks+" actual client codec, branch and tint context checks");
  }
}
