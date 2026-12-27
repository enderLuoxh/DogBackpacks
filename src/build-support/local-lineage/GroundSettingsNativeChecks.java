package cn.bigblackdog.backpacks.integration;
import static cn.bigblackdog.backpacks.integration.NativeBoundaryChecks.*;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.minecraft.world.item.*;
import org.bukkit.persistence.PersistentDataType;
final class GroundSettingsNativeChecks extends Conservation{
 static ItemStack edit(ItemStack p){
   var doc=NmsMenuData.read(p);
   var result=GroundRadius62Settings.edit(nbt,p,doc.revision(),GroundRadius62Settings.Change.TOGGLE,ItemStack.EMPTY,engine::acceptable);
   expect(result.changed(),"actual range settings editor toggle did not change");
   return result.root();
 }
 static void run(String phase)throws Exception{
   Class.forName("cn.bigblackdog.backpacks.integration.GroundRadius62Native",true,GroundSettingsNativeChecks.class.getClassLoader());
   if(phase.equals("reopen")){var root=load("ground-setting-after");expect(take(root,true)==10,"settings, hopper then restarted menu must conserve 11");return;}
   boolean fixed=phase.equals("fixed");var p=new Physical(deposit());var old=p.item();var after=edit(old);
   expect(total(old)==total(after)&&NmsMenuData.read(after).revision()==NmsMenuData.read(old).revision()+1,"real toggle changes metadata but no stock");
   Runnable apply=()->{p.pdc.set(site.key(),PersistentDataType.BYTE_ARRAY,p.bytes(after));p.dirty=true;};
   if(fixed){
     try{NativeGroundSettings.commit(nbt,old,after,p::item,()->{throw new IllegalStateException("injected prewrite");});throw new AssertionError("expected injected failure");}
     catch(IllegalStateException checked){expect(FirstUseReferences.read(nbt,p.item()).state()==FirstUseReferences.State.CURRENT,"prewrite failure locked original");}
     NativeGroundSettings.commit(nbt,old,after,p::item,apply);
   }else apply.run(); // exact pre-existing independent CAS effect, without the live world.
   expect(fixed==(FirstUseReferences.read(nbt,p.item()).state()==FirstUseReferences.State.CURRENT),"settings vs authority mismatch");
   expect(p.dirty&&ItemStack.matches(p.item(),after),"actual native chunk value readback");
   var route=GroundHopper65Core.Commit.MOVED;
   expect(fixed==(p.transfer()==route),"settings then actual hopper must track authority");
   if(fixed){
      expect(p.hopper().get(0).is(Items.APPLE)&&p.hopper().get(0).getCount()==1,"hopper credit after settings");
      save("ground-setting-after",p.item());
   }else expect(total(p.item())==11&&p.hopper().get(0).isEmpty(),"baseline failure did not debit");
 }
 public static void main(String[] args)throws Exception {
   net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
   var regs=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();registries=regs;
   net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
   org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
   dir=java.nio.file.Path.of(args[1]);System.setProperty("dogbackpacks.offline.journal",dir.toString());
   nbt=new BackpackNbt(net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE,regs));
   fusion=new ArmorFusion(nbt,new byte[32]);
   engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
   run(args[0]);
   System.out.println("GROUND_SETTINGS_"+args[0]+"_CHECKS="+NativeBoundaryChecks.checks);
 }
}
