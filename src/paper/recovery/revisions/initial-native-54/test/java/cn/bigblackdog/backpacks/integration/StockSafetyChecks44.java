package cn.bigblackdog.backpacks.integration;
import java.lang.reflect.Proxy;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.craftbukkit.persistence.*;
import org.bukkit.persistence.PersistentDataType;
import io.papermc.paper.event.player.PlayerPickBlockEvent;
import cn.bigblackdog.backpacks.integration.BackpackNbt;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import cn.bigblackdog.backpacks.menu.MenuRules;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.Items;

class StockSafetyChecks44 {
 static int checks;
 static final UUID WORLD=new UUID(4,4), PLAYER=new UUID(5,5);
 static void eq(boolean b,String s){if(!b)throw new AssertionError(s);checks++;}
 static <T>T proxy(Class<T> cls, java.util.function.Function<String,Object> f){
   return cls.cast(Proxy.newProxyInstance(cls.getClassLoader(),new Class[]{cls},(self,m,a)->f.apply(m.getName())));
 }
 static final StockSafety44.BreakDecision KEEP=StockSafety44.BreakDecision.KEEP,V=StockSafety44.BreakDecision.VANILLA,E=StockSafety44.BreakDecision.RESERVE_EMPTY;
 static void policy(){
   for(GameMode m:GameMode.values())for(boolean marked:new boolean[]{false,true})
     eq(StockSafety44.protectPick(marked,m)==(marked&&m==GameMode.CREATIVE),"only marked creative pick");
   for(int i=0;i<64;i++){
     boolean mark=(i&1)!=0,allowed=(i&2)!=0,rule=(i&4)!=0,template=(i&8)!=0,creative=(i&16)!=0,empty=(i&32)!=0;
     var expected=!mark?V:!allowed||!rule||!template?KEEP:creative&&empty?E:V;
     eq(StockSafety44.breakPolicy(mark,allowed,rule,template,creative,empty)==expected,"selection truth table "+i);
   }
   var g=new StockSafety44();var k=new StockSafety44.Key(WORLD,1,2,3,PLAYER);var m=new byte[]{4,4};
   eq(!g.reserve(k,1,null),"missing marker can't schedule");
   eq(!g.reserve(k,1,new byte[0]),"empty marker can't schedule");
   eq(g.reserve(k,9,m),"one same-tick empty support promise");
   eq(!g.reserve(k,9,m),"duplicate promise denied");
   m[0]=3;
   eq(!g.claim(k,9,m,true,true,true,true),"not aliasing caller marker");
   m[0]=4;
   for(var wrong:List.of(new StockSafety44.Key(WORLD,2,2,3,PLAYER),new StockSafety44.Key(WORLD,1,2,3,UUID.randomUUID()),
       new StockSafety44.Key(UUID.randomUUID(),1,2,3,PLAYER)))
     eq(!g.claim(wrong,9,m,true,true,true,true),"different source cannot claim");
   eq(!g.claim(k,10,m,true,true,true,true),"never a later-tick payout");
   eq(!g.claim(k,9,m,false,true,true,true),"not creative");
   eq(!g.claim(k,9,m,true,false,true,true),"not native empty");
   eq(!g.claim(k,9,m,true,true,false,true),"block remains occupied");
   eq(!g.claim(k,9,m,true,true,true,false),"original native drop not empty");
   eq(g.claim(k,9,m,true,true,true,true),"one exact same-call return allowed");
   eq(!g.claim(k,9,m,true,true,true,true),"no second return");
   eq(g.reserve(k,9,m)&&g.reserve(k,10,m),"bounded old reservations are retired");
 }
 static void actualInputEvents()throws Exception{
   var data=new CraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());
   var unloaded=proxy(World.class,n->n.equals("isChunkLoaded")?false:n.equals("getUID")?WORLD:null);
   var world=proxy(World.class,n->n.equals("isChunkLoaded")||n.equals("getGameRuleValue")?true:n.equals("getUID")?WORLD:null);
   var storage=proxy(Inventory.class,n->n.equals("isEmpty")?true:null);
   var state=proxy(ShulkerBox.class,n->n.equals("getPersistentDataContainer")?data:n.equals("getInventory")?storage:null);
   var block=proxy(Block.class,n->switch(n){
       case "getWorld"->world;case "getType"->Material.SHULKER_BOX;case "getState"->state;
       case "getX","getY","getZ"->1;default->null;});
   var held=proxy(PlayerInventory.class,n->n.equals("firstEmpty")?-1:null);
   var who=proxy(Player.class,n->n.equals("getGameMode")?GameMode.CREATIVE:n.equals("getUniqueId")?PLAYER:n.equals("getInventory")?held:null);
   var survival=proxy(Player.class,n->n.equals("getGameMode")?GameMode.SURVIVAL:null);
   var plugin=proxy(Plugin.class,n->null);
   var bridge=Expanded46Checks.cap;
   var listener=new Ground46(plugin,bridge);
   var em=listener.getClass().getDeclaredMethod("emptyCreative",BlockDropItemEvent.class).getAnnotation(EventHandler.class);
   eq(em!=null&&em.ignoreCancelled()&&em.priority()==EventPriority.HIGHEST,"uses native drop phase and preserves foreign cancellation");
   var pm=listener.getClass().getDeclaredMethod("protectCreativePick",PlayerPickBlockEvent.class).getAnnotation(EventHandler.class);
   eq(pm!=null&&pm.ignoreCancelled()&&pm.priority()==EventPriority.HIGHEST,"real Paper pick event attached");
   var outside=new PlayerPickBlockEvent(who,block,null,false,0,-1);
   listener.protectCreativePick(outside);eq(!outside.isCancelled(),"ordinary stock shulker stays untouched by creative protection");
   var bag=NmsMenuData.create(MenuRules.Tier.LEATHER,PLAYER,new UUID(6,6));
   var userData=bag.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
   var slot=new net.minecraft.nbt.CompoundTag();slot.putString("kind","PICKUP");slot.putInt("on",1);
   var upgrades=new net.minecraft.nbt.CompoundTag();upgrades.put("0",slot);
   userData.put("dogbackpacks_carried_v1",upgrades);
   bag.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(userData));
   var marker=bridge.prepare(bag,PLAYER).marker();
   data.set(Capacity46.KEY,PersistentDataType.BYTE_ARRAY,marker);
   var protectedPick=new PlayerPickBlockEvent(who,block,null,false,0,-1);
   listener.protectCreativePick(protectedPick);eq(protectedPick.isCancelled(),"marked stock shulker native pick protection active");
   var survivePick=new PlayerPickBlockEvent(survival,block,null,false,0,-1);
   listener.protectCreativePick(survivePick);eq(!survivePick.isCancelled(),"normal survival matching preserved");
   Bukkit.setServer(proxy(Server.class,n->switch(n){
    case "getCurrentTick"->33;
    case "getName"->"OfflineFixture";
    case "getVersion","getBukkitVersion","getMinecraftVersion"->"26.3";
    case "getLogger"->java.util.logging.Logger.getLogger("StockSafety44-fixture");
    default->null;
   }));
   var emptyDrop=new BlockBreakEvent(block,who);
   listener.keepOrReserve(emptyDrop);eq(!emptyDrop.isCancelled(),"full inventory still permits actual marked empty box ground drop");
   var sameBreak=new BlockBreakEvent(block,who);listener.keepOrReserve(sameBreak);
   eq(sameBreak.isCancelled(),"second competing break at the same endpoint denied");
   var foreign=new BlockBreakEvent(block,who);
   foreign.setDropItems(false);listener.keepOrReserve(foreign);eq(foreign.isCancelled(),"native no-drop veto leaves actual marker and contents");
   data.remove(Capacity46.KEY);
   var normal=new BlockBreakEvent(block,who);
   listener.keepOrReserve(normal);eq(!normal.isCancelled(),"unmarked stock empty creative original semantics");
   var restored=listener.emptyReturn(marker);
   eq(restored!=null&&restored.getCount()==1&&NmsMenuData.read(restored).instance().equals(NmsMenuData.read(bag).instance())&&NmsMenuData.read(restored).slots().stream().allMatch(s->s.isEmpty()),"empty return has one exact logical bag and no materials");
   eq(restored.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag()
           .getCompound("dogbackpacks_carried_v1").orElseThrow().equals(upgrades),"ground drop preserves installed upgrade and state");
   eq(listener.template(marker)&&!listener.template(new byte[]{1,2,3})&&!listener.template(null),"only valid recoverable marker admitted");
 }
 static void drops()throws Exception{
   var cap=Expanded46Checks.cap;
   var world=proxy(World.class,n->n.equals("isChunkLoaded")||n.equals("getGameRuleValue")?true:n.equals("getUID")?WORLD:null);
   var plugin=proxy(Plugin.class,n->null);
   var listener=new Ground46(plugin,cap); // no pilot bound: existing boxes must still break
   var held=proxy(PlayerInventory.class,n->{throw new AssertionError("drop accessed inventory: "+n);});
   var pilot=proxy(Player.class,n->n.equals("getWorld")?world:n.equals("getUniqueId")?PLAYER:null);
   var gate=new Ground46(plugin,cap);
   eq(!gate.admitted(pilot),"pilot closed by default");
   var choice=GroundAdmission48.select(true,false,WORLD.toString(),PLAYER.toString(),List.of(),WORLD::equals,WORLD::equals);
   eq(choice.admits(WORLD,PLAYER),"configured pilot");
   eq(!choice.admits(WORLD,WORLD),"other player excluded");
   var domain=new CarriedProtectionDomain.Domain(WORLD,"home",2,true,false,true);
   eq(CarriedProtectionDomain.same(domain,domain,false),"authorized pickup");
   eq(!CarriedProtectionDomain.same(domain,null,false),"unknown claim");
   for(var other:List.of(new CarriedProtectionDomain.Domain(WORLD,"home",2,true,true,false),
      new CarriedProtectionDomain.Domain(WORLD,"other",2,true,false,true),
      new CarriedProtectionDomain.Domain(WORLD,"home",3,true,false,true),
      new CarriedProtectionDomain.Domain(WORLD,"home",2,false,false,true),
      new CarriedProtectionDomain.Domain(PLAYER,"home",2,true,false,true)))
       eq(!CarriedProtectionDomain.same(domain,other,false),"unproven pickup excluded");
   for(var tier:MenuRules.Tier.values()){
     var b=Expanded46Checks.box(tier,3);
     var restored=cap.rejoin(b,b.getContents());
  
     var items=b.getContents().stream().map(org.bukkit.craftbukkit.inventory.CraftItemStack::asBukkitCopy).toArray(org.bukkit.inventory.ItemStack[]::new);
     var storage=proxy(Inventory.class,n->n.equals("getContents")?items:n.equals("isEmpty")?false:null);
     var state=proxy(ShulkerBox.class,n->n.equals("getPersistentDataContainer")?b.persistentDataContainer:n.equals("getInventory")||n.equals("getSnapshotInventory")?storage:null);
     var block=proxy(Block.class,n->switch(n){
       case "getWorld"->world;case "getType"->Material.SHULKER_BOX;case "getState"->state;
       case "getX","getY","getZ"->1;default->null;});
     for(var mode:List.of(GameMode.SURVIVAL,GameMode.CREATIVE)){
       var who=proxy(Player.class,n->n.equals("getGameMode")?mode:n.equals("getUniqueId")?PLAYER:n.equals("getInventory")?held:null);
       var event=new BlockBreakEvent(block,who);listener.keepOrReserve(event);eq(!event.isCancelled(),"no capacity gate");
       var vanilla=new net.minecraft.world.item.ItemStack(Items.SHULKER_BOX);
       vanilla.set(net.minecraft.core.component.DataComponents.CONTAINER,b.collectComponents().get(net.minecraft.core.component.DataComponents.CONTAINER));
       var stack=new java.util.concurrent.atomic.AtomicReference<>(org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(vanilla));
       var calls=new java.util.concurrent.atomic.AtomicInteger();
       var entity=(org.bukkit.entity.Item)Proxy.newProxyInstance(StockSafetyChecks44.class.getClassLoader(),new Class[]{org.bukkit.entity.Item.class},(obj,m,args)->{
         if(m.getName().equals("getItemStack"))return stack.get();
         if(m.getName().equals("setItemStack")){calls.incrementAndGet();stack.set((org.bukkit.inventory.ItemStack)args[0]);return null;}
         return null;});
       var list=new ArrayList<>(List.of(entity));var drop=new BlockDropItemEvent(block,state,who,list);
       listener.convert(drop);
       eq(list.size()==1&&list.getFirst()==entity&&calls.get()==1,"single original ground entity");
       eq(net.minecraft.world.item.ItemStack.matches(restored,org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(stack.get())),"identity, modules, items and tint");
     }
   }
 }
}
