package cn.bigblackdog.backpacks.integration;
import java.util.*;import java.nio.file.*;
import net.minecraft.core.*;import net.minecraft.core.registries.*;import net.minecraft.nbt.*;import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.*;import net.minecraft.world.item.component.*;import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntityEquipment;import net.minecraft.world.entity.player.Inventory;import net.minecraft.world.inventory.*;
import net.minecraft.world.level.*;import net.minecraft.world.level.block.Blocks;import net.minecraft.world.level.block.entity.*;import net.minecraft.world.level.chunk.storage.*;
import cn.bigblackdog.backpacks.menu.*;
import org.bukkit.craftbukkit.CraftRegistry;
import static cn.bigblackdog.backpacks.integration.Collect46.*;
public final class Expanded46Checks {
 static int n;
 static HolderLookup.Provider look;static Expanded46 api;static Capacity46 cap;static Collect46 col;static BackpackNbt codec;
 static final BlockPos POS=new BlockPos(8,65,8);
 static final ChunkPos CHUNK=new ChunkPos(0,0);
 static final UUID ID=new UUID(1,21),OWNER=new UUID(2,31),WORLD=new UUID(3,41),DROP=new UUID(4,51);
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);n++;}
 static void deny(Runnable r){try{r.run();}catch(IllegalStateException|IllegalArgumentException ok){n++;return;}throw new AssertionError("expected refusal");}
 static void boot(){net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();look=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(look).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
   CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
   codec=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,look));
   api=Expanded46.entry(null,codec,new BackpackEngine(codec,BackpackEngine.Limits.CONSERVATIVE,s->s.is(Items.CLOCK),()->true,(s,t)->false));
   cap=api.capacity;col=api.collect;
 }
 static ItemStack stone(int count){return new ItemStack(Items.STONE,count);}
 static ShulkerBoxBlockEntity box(MenuRules.Tier tier,int last){
   var root=NmsMenuData.create(tier,OWNER,ID);
   var slots=NonNullList.withSize(tier.slots,ItemStack.EMPTY);
   for(int i=0;i<tier.slots-1;i++)slots.set(i,stone(64));
   var sword=new ItemStack(Items.DIAMOND_SWORD);
   sword.enchant(look.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS),3);
   sword.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("unchanged"));
   slots.set(0,sword);if(tier.slots>27)slots.set(27,sword.copy());if(last>0)slots.set(tier.slots-1,stone(last));
   root=NmsMenuData.recolor(NmsMenuData.reencode(root,NmsMenuData.read(root).revision()+1,slots),new NmsMenuData.Tint(0x111177,0x338866));
   var data=root.get(DataComponents.CUSTOM_DATA).copyTag();
   var module=new CompoundTag();module.putString("kind","PICKUP");module.putInt("on",1);
   var upgrades=new CompoundTag();upgrades.put("0",module);data.put("dogbackpacks_carried_v1",upgrades);
   root.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
   var box=new ShulkerBoxBlockEntity(POS,Blocks.SHULKER_BOX.defaultBlockState());
   var noServer=(org.bukkit.plugin.Plugin)java.lang.reflect.Proxy.newProxyInstance(Expanded46Checks.class.getClassLoader(),new Class[]{org.bukkit.plugin.Plugin.class},
       (obj,method,args)->{throw new UnsupportedOperationException(method.getName());});
   var proxy=new Ground46(noServer,cap).payload(root,OWNER);var head=proxy.item();
   check(head.get(DataComponents.CONTAINER).size()<=27&&head.get(DataComponents.BLOCK_ENTITY_DATA).loadInto(box,look),"native typed metadata");
   box.applyComponentsFromItemStack(head);
   check(cap.placed(box,proxy),"placement check");
   var loot=new ItemStack(Items.SHULKER_BOX);loot.set(DataComponents.CONTAINER,box.collectComponents().get(DataComponents.CONTAINER));
   check(Capacity46.same(NmsMenuData.read(cap.fromDrop(proxy.marker(),box.getContents(),loot)).slots(),slots),"native drop join");
   check(cap.id(box).equals(ID)&&box.getContainerSize()==27,"head and UUID");
   check(cap.rejoin(box,box.getContents()).get(DataComponents.CUSTOM_DATA).copyTag().getCompoundOrEmpty("dogbackpacks_carried_v1").equals(upgrades),"installed upgrade preserved");
   var restored=NmsMenuData.read(cap.rejoin(box,box.getContents()));
   check(Capacity46.same(restored.slots(),slots)&&NmsMenuData.projectionHeader(cap.rejoin(box,box.getContents())).tint().equals(NmsMenuData.projectionHeader(root).tint()),"tint and enchanted swords");
   return box;
 }
 static ShulkerBoxBlockEntity reload(CompoundTag tag){
   return (ShulkerBoxBlockEntity)BlockEntity.loadStatic(POS,Blocks.SHULKER_BOX.defaultBlockState(),tag,look);
 }
 static void capacities(){
   for(var tier:MenuRules.Tier.values()){
     if(tier.slots==27){
       var basic=box(tier,0);
       for(int i=0;i<4;i++)check(api.segment(basic,true,()->true)==basic,"stock only");
       continue;
     }
     var b=box(tier,0);int size=tier.slots-27,last=size-1;
     check(api.segment(b,true,()->true)==b&&api.segment(b,false,()->true)==b,"head first");
     var tail=(Capacity46.Tail)api.segment(b,true,()->true);
     check(tail.getContainerSize()==size&&tail.getSlotsForFace(Direction.DOWN)[last]==last&&last<64,"local indices");
     var hopper=new HopperBlockEntity(POS.above(),Blocks.HOPPER.defaultBlockState());
     check(HopperBlockEntity.addItem(hopper,tail,stone(3),Direction.UP).isEmpty(),"native insert");
     check(cap.read(b).all().get(tier.slots-1).getCount()==3,"last item persisted");
     var back=(Capacity46.Tail)api.segment(b,false,()->true);
     hopper.setItem(0,stone(3));var single=back.removeItem(last,1);
     check(HopperBlockEntity.addItem(back,hopper,single,Direction.UP).isEmpty()&&hopper.getItem(0).getCount()==4,"native output");
     check(!tail.current()&&cap.read(b).all().get(tier.slots-1).getCount()==2,"stale page invalid");
     var type=switch(size){case 9->MenuType.GENERIC_9x1;case 18->MenuType.GENERIC_9x2;case 27->MenuType.GENERIC_9x3;case 36->MenuType.GENERIC_9x4;default->MenuType.GENERIC_9x6;};
     var menu=new ChestMenu(type,1,new Inventory(null,new EntityEquipment()),back,size/9);
     var slot=menu.getSlot(last);var cursor=slot.remove(2);
     check(cursor.getCount()==2&&cap.read(b).all().get(tier.slots-1).isEmpty(),"normal pickup");
     slot.setByPlayer(cursor);check(cap.read(b).all().get(tier.slots-1).getCount()==2,"normal place");
     var view=new org.bukkit.craftbukkit.inventory.CraftInventory(back);
     check(api.allowDrag(back,Map.of(last,stone(4),last-1,stone(64))),"drag accepted");
     var top=(org.bukkit.inventory.InventoryView)java.lang.reflect.Proxy.newProxyInstance(Expanded46Checks.class.getClassLoader(),
         new Class[]{org.bukkit.inventory.InventoryView.class},(obj,m,args)->switch(m.getName()){
           case "getTopInventory"->view;case "convertSlot"->args[0];case "setItem"->{view.setItem((Integer)args[0],(org.bukkit.inventory.ItemStack)args[1]);yield null;}
           default->throw new UnsupportedOperationException(m.getName());});
     var held=menu.getSlot(last-1).remove(4);
     check(held.getCount()==4,"pickup for split drag");
     api.track(back,null);
     var drag=new org.bukkit.event.inventory.InventoryDragEvent(top,null,org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(held),false,
         Map.of(last,org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(stone(4)),last-1,org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(stone(62))));
     api.drag(drag);check(!drag.isCancelled(),"plugin drag handler");
     drag.getNewItems().forEach(top::setItem);check(cap.read(b).all().get(tier.slots-2).getCount()==62,"drag persisted both cells");
     check(!api.allowDrag(back,Map.of(last,new ItemStack(Items.CLOCK))),"clock denied");
     var fresh=reload(b.saveWithFullMetadata(look));
     var copy=NmsMenuData.read(cap.rejoin(fresh,fresh.getContents())).slots();
     check(copy.size()==tier.slots&&copy.get(tier.slots-1).getCount()==4&&copy.get(27).isEnchanted(),"reload");
     if(size==54)for(int i=62;i<=65;i++)check(copy.get(i).getCount()==64,"bit boundary "+i);
   }
 }
 static Source src(double x,UUID by,UUID reserved,ItemStack sample){return new Source(DROP,WORLD,by,reserved,x,65.5,8.5,sample);}
 static CompoundTag entity(UUID id,boolean marker){
   var tag=new CompoundTag();tag.putString("id",marker?"minecraft:marker":"minecraft:item");
   tag.putIntArray("UUID",new int[]{(int)(id.getMostSignificantBits()>>32),(int)id.getMostSignificantBits(),(int)(id.getLeastSignificantBits()>>32),(int)id.getLeastSignificantBits()});
   var pos=new ListTag();for(double d:new double[]{13.5,65.5,8.5})pos.add(DoubleTag.valueOf(d));tag.put("Pos",pos);return tag;
 }
 static CompoundTag entities(Ticket t,int amount,boolean marker){
   var data=new CompoundTag();data.putIntArray("Position",new int[]{0,0});var l=new ListTag();
   if(amount>0){var tag=entity(DROP,false);tag.put("Thrower",UUIDUtil.CODEC.encodeStart(NbtOps.INSTANCE,OWNER).getOrThrow());tag.put("Item",codec.itemTag(stone(amount)));if(marker){var freeze=new CompoundTag();freeze.putString("dogbackpacks:frozen46",t.op().toString());tag.put("BukkitValues",freeze);}l.add(tag);}
   if(marker){var tag=entity(t.op(),true);var values=new CompoundTag();values.putString("dogbackpacks:collector_receipt",t.seal());tag.put("BukkitValues",values);l.add(tag);}
   data.put("Entities",l);return data;
 }
 static void save(RegionFileStorage io,ShulkerBoxBlockEntity b)throws Exception{
   var data=new CompoundTag();data.putInt("xPos",0);data.putInt("zPos",0);var list=new ListTag();
   list.add(b.saveWithFullMetadata(look));data.put("block_entities",list);io.write(CHUNK,data);io.flush();
 }
 static void stage(Path dir,int phase,int start)throws Exception{
   var region=Files.createDirectories(dir.resolve(start+"/region"));var entities=Files.createDirectories(dir.resolve(start+"/entities"));
   var be=new RegionFileStorage(new RegionStorageInfo("offline46",Level.OVERWORLD,"chunk"),region,true);
   var en=new RegionFileStorage(new RegionStorageInfo("offline46",Level.OVERWORLD,"entities"),entities,true);
   int left=Math.max(0,start+6-64);
   if(phase==0){
     var b=box(MenuRules.Tier.NETHERITE,start);
     var source=src(13.5,OWNER,null,stone(6));
     deny(()->col.begin(b,WORLD,5,source,"home",()->true));
     deny(()->col.filter(b,DROP,stone(1),()->true));
     col.filter(b,OWNER,stone(3),()->true);
     deny(()->col.begin(b,WORLD,5,source,"home",()->false));
     var named=stone(6);named.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("different"));
     for(var bad:List.of(src(13.501,OWNER,null,stone(6)),src(13.5,DROP,null,stone(6)),src(13.5,OWNER,DROP,stone(6)),
       src(13.5,null,null,stone(6)),src(13.5,OWNER,null,named)))deny(()->col.begin(b,WORLD,5,bad,"home",()->true));
     var t=col.begin(b,WORLD,5,source,"home",start==62?"STANDARD":"PILOT",()->true);check(t.remainder()==left&&cap.pending(b),"amount and pending");
     deny(()->cap.rejoin(b,b.getContents()));check(api.segment(b,true,()->true)==null,"pending hopper blocked");
     save(be,b);en.write(CHUNK,entities(t,6,false));en.flush();return;
   }
   var data=be.read(CHUNK);var b=reload((CompoundTag)data.getList("block_entities").orElseThrow().get(0));
   if(phase==6){
     check(!cap.pending(b),"settled persisted");
     var all=NmsMenuData.read(cap.rejoin(b,b.getContents())).slots();
     var list=en.read(CHUNK).getList("Entities").orElseThrow();int onGround=0;
     for(var e:list)if(((CompoundTag)e).contains("Item"))onGround+=codec.decodeItem(((CompoundTag)e).get("Item")).getCount();
     check(all.get(80).getCount()+onGround==start+6&&onGround==left,"conservation");
     if(left>0)deny(()->col.begin(b,WORLD,5,src(13.5,OWNER,null,stone(left)),"home",()->true));
     col.filter(b,OWNER,ItemStack.EMPTY,()->true);check(col.sample(cap.read(b)).isEmpty(),"clear");
     return;
   }
   var t=col.ticket(b);check(col.recordedMode(b,t).equals(start==62?"STANDARD":"PILOT"),"cold mode identity");var context=col.context(b,t);
   check(Collect46.permitted(context,t,new CarriedProtectionDomain.Domain(WORLD,"home",42,true,false,true)),"renewed authority");
   check(!Collect46.permitted(context,t,new CarriedProtectionDomain.Domain(WORLD,"other",42,true,false,true)),"changed claim");
   check(!Collect46.permitted(context,t,null),"missing proof");
   check(!Collect46.permitted(context,t,new CarriedProtectionDomain.Domain(WORLD,"home",42,false,false,true)),"warzone blocked");
   check(context.x()==13.5&&context.y()==65.5&&context.z()==8.5,"persisted origin");
   var disk=col.evidence(t,new NativeChunkRead46.Snap(WORLD,0,0,data),new NativeChunkRead46.Snap(WORLD,0,0,en.read(CHUNK)),look);
   check(col.advance(b,t,disk,()->false)==Next.HOLD,"revoked");
   check(col.advance(b,t,new Disk(WORLD,0,0,entities(t,left,false),disk.persisted()),()->true)==Next.HOLD,"no receipt");
   check(col.advance(b,t,new Disk(WORLD,0,0,disk.entities(),b),()->true)==Next.HOLD,"no live shortcut");
   if(phase==1){
     var cancelled=reload((CompoundTag)data.getList("block_entities").orElseThrow().get(0));
     check(col.cancelUnpaid(cancelled,t,disk,()->true)&&!cap.pending(cancelled)&&cap.read(cancelled).all().get(80).getCount()==start,"declined pickup unlocks unchanged bag");
     var original=(CompoundTag)disk.entities().getList("Entities").orElseThrow().get(0);
     check(Collect46.owns(original,OWNER)&&!Collect46.owns(original,DROP),"exact thrower");
     var reserved=original.copy();reserved.put("Owner",UUIDUtil.CODEC.encodeStart(NbtOps.INSTANCE,DROP).getOrThrow());
     check(!Collect46.owns(reserved,OWNER)&&!Collect46.owns(new CompoundTag(),OWNER),"reserved and anonymous denied");
     var legacy=reload((CompoundTag)data.getList("block_entities").orElseThrow().get(0));
     var meta=cap.read(legacy).meta().copy();meta.getCompound("intent").orElseThrow().remove("format");
     legacy.persistentDataContainer.set(Capacity46.KEY,org.bukkit.persistence.PersistentDataType.BYTE_ARRAY,Capacity46.encode(meta));
     deny(()->col.context(legacy,col.ticket(legacy)));check(cap.pending(legacy),"legacy without claim stays fenced");
   }
   if(phase>=2)check(!col.cancelUnpaid(b,t,new Disk(WORLD,0,0,entities(t,left,false),disk.persisted()),()->true),"missing evidence cannot undo");
   var result=col.advance(b,t,disk,()->true);
   check(result==new Next[]{Next.HOLD,Next.DEBIT,Next.CREDITED_WAIT_FOR_DISK,Next.RECEIPT_WAIT_FOR_DISK,Next.RELEASE,Next.SETTLED}[phase],"phase "+phase+" got "+result);
   if(phase==1){en.write(CHUNK,entities(t,left,true));en.flush();}
   else if(phase==4){
     check(cap.pending(b)&&cap.read(b).all().get(80).getCount()==start+6-left,"release only after durable credit");
     var paid=entities(t,left,true);
     for(var e:paid.getList("Entities").orElseThrow()){
       var entry=(CompoundTag)e;
       if(entry.contains("Item"))entry.remove("BukkitValues");
       else{var values=entry.getCompoundOrEmpty("BukkitValues");values.putString("dogbackpacks:released52",t.seal());entry.put("BukkitValues",values);}
     }
     en.write(CHUNK,paid);en.flush();
   }
   else{check(col.advance(b,t,disk,()->true)==Next.HOLD,"stale replay");save(be,b);}
 }
 static void cold(Path dir,int phase)throws Exception{
   for(var tier:MenuRules.Tier.values()){
     var path=Files.createDirectories(dir.resolve("cold-"+tier.slots));
     try(var io=new RegionFileStorage(new RegionStorageInfo("offline48",Level.OVERWORLD,"chunk"),path,true)){
       if(phase==0){
         var b=box(tier,3);
         for(int i=0;i<27;i++)b.getContents().set(i,ItemStack.EMPTY);
         if(tier.slots==27){
           var state=cap.read(b);var legacy=new CompoundTag();
           legacy.putInt("schema",43);legacy.putString("placement",ID.toString());legacy.put("empty",codec.itemTag(state.shell()));
           b.persistentDataContainer.remove(Capacity46.KEY);
           b.persistentDataContainer.set(Capacity46.OLD,org.bukkit.persistence.PersistentDataType.BYTE_ARRAY,Capacity46.encode(legacy));
         }
         save(io,b);
       }else{
         var b=reload((CompoundTag)io.read(CHUNK).getList("block_entities").orElseThrow().get(0));
         check(b.isEmpty()&&Capacity46.marked(b),"empty native head after restart");
         var plugin=StockSafetyChecks44.proxy(org.bukkit.plugin.Plugin.class,n->null);
         var disabled=new Ground46(plugin,cap);
         var result=disabled.emptyReturn(Capacity46.raw(b));
         var bag=NmsMenuData.read(result);
         check(bag.instance().equals(ID)&&bag.owner().equals(OWNER)&&bag.profile().tier()==tier&&result.getCount()==1,"cold disabled restoration");
         check(result.get(DataComponents.CUSTOM_DATA).copyTag().getCompoundOrEmpty("dogbackpacks_carried_v1").contains("0"),"cold module");
         check(tier.slots==27?bag.slots().stream().allMatch(ItemStack::isEmpty):
           bag.slots().get(27).isEnchanted()&&bag.slots().get(tier.slots-1).getCount()==3,"tail-only recovery");
       }
     }
   }
 }

 public static void main(String[] a)throws Exception{
   var out=new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true);
   try{
     boot();var dir=Path.of(a[0]).toAbsolutePath().normalize();int phase=Integer.parseInt(a[1]);
     if(!dir.startsWith(Path.of("fixtures").toAbsolutePath())||org.bukkit.Bukkit.getServer()!=null)throw new IllegalStateException();
     if(phase==0){
       check(Ground46.supports(NmsMenuData.create(MenuRules.Tier.LEATHER,OWNER,ID))&&!Ground46.supports(stone(1)),"27 included, ordinary bypass");
       check(Expanded46.class.getProtectionDomain().getCodeSource().getLocation().toString().endsWith(".jar"),"tested actual artifact");
       capacities();
     }
     if(phase==0||phase==6)cold(dir,phase);
     for(int start:new int[]{62,4})stage(dir,phase,start);
     if(phase==6){StockSafetyChecks44.policy();StockSafetyChecks44.actualInputEvents();StockSafetyChecks44.drops();n+=StockSafetyChecks44.checks;}
     out.println("RECOVERY52_PASS phase="+phase+" checks="+n);
     if(phase<6)Runtime.getRuntime().halt(0);
   }catch(Throwable e){e.printStackTrace(out);System.exit(1);}
 }
}
