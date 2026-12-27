import java.util.*;
import java.io.*;
import java.util.zip.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.client.ClientBootstrap;
import net.minecraft.client.renderer.item.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;

class GroundClient14 {
 public static void main(String[] args)throws Exception {
  SharedConstants.tryDetectVersion();Bootstrap.bootStrap();ClientBootstrap.bootstrap();
  ((net.minecraft.core.Holder.Reference<Item>)Items.NETHERITE_INGOT.builtInRegistryHolder()).bindComponents(DataComponentMap.EMPTY);
  int count=0;
  try(var z=new ZipFile(args[0])){
   for(var tier:List.of("leather","copper","iron","gold","diamond","netherite"))for(var suffix:List.of("","_diagonal")){
    var basename=tier+suffix;
    var data=z.getInputStream(z.getEntry("assets/dogbackpacks/items/ground_original/"+basename+".json")).readAllBytes();
    var node=ClientItem.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString(new String(data,java.nio.charset.StandardCharsets.UTF_8))).getOrThrow();
    for(int mask=0;mask<4;mask++)for(var v:ItemDisplayContext.values()){
     var stack=new ItemStack(Items.NETHERITE_INGOT);
     if(mask>0) stack.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(List.of(),List.of((mask&1)!=0,(mask&2)!=0),List.of(),List.of(0xFF3C44AA,0xFFB02E26)));
     var model=node.model();
     while(model instanceof ConditionalItemModel.Unbaked b)model=b.property().get(stack,null,null,0,v)?b.onTrue():b.onFalse();
     var m=(CuboidItemModelWrapper.Unbaked)model;
     String id="dogbackpacks:item/ground_original/"+basename+(mask==0?"":"_dye_"+mask);
     if(!m.model().toString().equals(id))throw new AssertionError(m.model()+" != "+id);
     if(z.getEntry("assets/"+m.model().getNamespace()+"/models/"+m.model().getPath()+".json")==null)throw new AssertionError("Missing model "+id);
     if((mask&1)!=0&&(m.tints().get(0).calculate(stack,null,null)&0xffffff)!=0x3c44aa)throw new AssertionError("Body");
     if((mask&2)!=0&&(m.tints().get(1).calculate(stack,null,null)&0xffffff)!=0xb02e26)throw new AssertionError("Trim");
     count++;
    }
   }
  }
  System.out.println("PASS "+count+" genuine Java codec and placed-item RGB/model checks");
 }
}
