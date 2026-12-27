package cn.bigblackdog.backpacks.integration;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.*;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.Bootstrap;
import cn.bigblackdog.backpacks.menu.*;

class ExactCreativeProbe {
 static ItemStack packet(ItemStack x,net.minecraft.core.RegistryAccess reg,int slot) {
  var buf=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),reg);
  try {
    var p=new ServerboundSetCreativeModeSlotPacket(slot,x);
    ServerboundSetCreativeModeSlotPacket.STREAM_CODEC.encode(buf,p);
    return ServerboundSetCreativeModeSlotPacket.STREAM_CODEC.decode(buf).itemStack();
  } finally {buf.release();}
 }
 public static void main(String[] args)throws Exception{
  net.minecraft.SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var regs=VanillaRegistries.createWorldLookup();
  BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(DataComponentInitializers.PendingComponents::apply);
  var reg=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
  org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(reg);
  System.setProperty("dogbackpacks.offline.journal",args[1]);
  var ops=RegistryOps.create(NbtOps.INSTANCE,regs);
  var nbt=new BackpackNbt(ops);
  var fusion=new ArmorFusion(nbt,new byte[32]);
  var eng=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
  NmsMenuData.models(true);
  var data=NbtIo.readCompressed(Path.of(args[0]),NbtAccounter.create(16*1024*1024));
  var u=UUID.fromString("2dd9e47f-ca82-3843-a134-9aa95fbed4c3");
  var inv=data.getList("Inventory").orElseThrow();
  for(var tag:inv)if(tag instanceof CompoundTag t){
   int k=t.getByte("Slot").orElse((byte)-1);
   if(k!=1&&k!=10&&k!=29)continue;
   var bag=ItemStack.CODEC.parse(ops,t).getOrThrow();
   var h=NmsMenuData.projectionHeader(bag);
   if(h==null)continue;
      if(args.length<=2){throw new IllegalArgumentException("packet directory required");}
   var file=Path.of(args[2],"via-slot-"+k+".bin"); if(!Files.isRegularFile(file))continue; var payload=Files.readAllBytes(file);
   var buf=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(payload),reg);
   ItemStack proposed;try{
     proposed=ServerboundSetCreativeModeSlotPacket.STREAM_CODEC.decode(buf).itemStack();
     if(buf.readableBytes()!=0)throw new IllegalStateException("trailing bytes");
   }catch(RuntimeException e){System.out.println("packet decode failed slot="+k+" "+e.getMessage());continue;}finally{buf.release();}
   var ac=bag.get(DataComponents.CUSTOM_MODEL_DATA);var bc=proposed.get(DataComponents.CUSTOM_MODEL_DATA);if(ac!=null&&bc!=null)System.out.println("float match="+ac.floats().equals(bc.floats())+" flag match="+ac.flags().equals(bc.flags())+" string match="+ac.strings().equals(bc.strings())+" source RGB/ARGB="+ac.colors().stream().map(Integer::toHexString).toList()+" proposed RGB/ARGB="+bc.colors().stream().map(Integer::toHexString).toList()); var keys=new HashSet<net.minecraft.core.component.DataComponentType<?>>();keys.addAll(bag.getComponentsPatch().map.keySet());keys.addAll(proposed.getComponentsPatch().map.keySet());
   for(var key:keys)if(!Objects.equals(bag.get(key),proposed.get(key)))System.out.println("component differs "+BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(key));
   System.out.println("slot="+k+" "+h.profile().tier()+" tint="+h.tint()+" wireExact="+ItemStack.matches(bag,proposed)+" deltaBits="+bag.getComponentsPatch().size()+" vs "+proposed.getComponentsPatch().size()+" auth="+FirstUseReferences.read(nbt,bag).state());
   try{eng.checkCraftRoot(bag,u);System.out.println("check ROOT good");}catch(RuntimeException e){System.out.println("ROOT REJECT "+e.getClass().getSimpleName()+" "+e.getMessage());}
   var moves=new CreativeBagMoves(eng,fusion);var live=new Personal14.Live(ItemStack.EMPTY);live.put(k,bag);
   int raw=k<9?36+k:k;
   var r0=moves.route(u,live,raw,ItemStack.EMPTY);
   var r1=moves.route(u,live,6,proposed);
   System.out.println("source="+r0+" dest="+r1+" cursor="+!live.get(-1).isEmpty()+" chest="+!live.get(38).isEmpty());
  }
 }
}
