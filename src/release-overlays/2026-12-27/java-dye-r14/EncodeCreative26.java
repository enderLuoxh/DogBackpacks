import java.nio.file.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.Bootstrap;

class EncodeCreative26 {
 public static void main(String[] args)throws Exception{
  net.minecraft.SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var regs=VanillaRegistries.createWorldLookup();
  BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(DataComponentInitializers.PendingComponents::apply);
  var reg=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
  var ops=RegistryOps.create(NbtOps.INSTANCE,regs);
  var tag=NbtIo.readCompressed(Path.of(args[0]),NbtAccounter.create(16*1024*1024));
  for(var v:tag.getList("Inventory").orElseThrow())if(v instanceof CompoundTag t) {
    int k=t.getByte("Slot").orElse((byte)-1);
    if(k!=1&&k!=10&&k!=29)continue;
    var item=ItemStack.CODEC.parse(ops,t).getOrThrow();
    var buf=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),reg);
    try{
     ServerboundSetCreativeModeSlotPacket.STREAM_CODEC.encode(buf,new ServerboundSetCreativeModeSlotPacket(6,item));
     var bytes=new byte[buf.readableBytes()];buf.readBytes(bytes);
     Files.write(Path.of(args[1],"creative-slot-"+k+".bin"),bytes);
     System.out.println("native client packet for existing slot "+k+" bytes="+bytes.length);
    }finally{buf.release();}
  }
 }
}
