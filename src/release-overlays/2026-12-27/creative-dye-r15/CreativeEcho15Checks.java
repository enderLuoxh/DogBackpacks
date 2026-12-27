package cn.bigblackdog.backpacks.integration;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.*;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import cn.bigblackdog.backpacks.menu.*;

public class CreativeEcho15Checks {
 static void eventSequence(BackpackEngine engine,ArmorFusion fusion,UUID id,ItemStack a,ItemStack echo,int originalRaw,int destRaw){
  var live=new Personal14.Live(ItemStack.EMPTY);
  var cursor=new ItemStack[]{ItemStack.EMPTY};
  var self=new org.bukkit.inventory.InventoryView[1];
  var inventory=DyeWear14.proxy(org.bukkit.inventory.PlayerInventory.class,(o,m,x)->switch(m){
   case "getSize"->41;
   case "getItem"->DyeWear14.b(live.get((Integer)x[0]));
   case "setItem"->{live.put((Integer)x[0],DyeWear14.n((org.bukkit.inventory.ItemStack)x[1]));yield null;}
   default->null;});
  var actor=DyeWear14.proxy(org.bukkit.entity.Player.class,(o,m,x)->switch(m){
   case "getUniqueId"->id;case "getOpenInventory"->self[0];case "getInventory"->inventory;
   case "getGameMode"->org.bukkit.GameMode.CREATIVE;case "isOnline","hasPermission"->true;case "isDead"->false;
   default->null;});
  self[0]=DyeWear14.proxy(org.bukkit.inventory.InventoryView.class,(o,m,x)->switch(m){
   case "getCursor"->DyeWear14.b(cursor[0]);
   case "setCursor"->{cursor[0]=DyeWear14.n((org.bukkit.inventory.ItemStack)x[0]);yield null;}
   case "getPlayer"->actor;
   case "getType"->org.bukkit.event.inventory.InventoryType.CRAFTING;
   case "getBottomInventory","getInventory"->inventory;
   case "convertSlot"->CreativeBagMoves.local((Integer)x[0]);
   case "getItem"->DyeWear14.b(live.get(CreativeBagMoves.local((Integer)x[0])));
   default->null;});
  live.put(CreativeBagMoves.local(originalRaw),a);
  var moves=new CreativeBagMoves(engine,fusion);
  var cuts=List.of(originalRaw,destRaw,destRaw,originalRaw);
  for(int i=0;i<cuts.size();i++) {
   int raw=cuts.get(i);
   var slot=raw==6?org.bukkit.event.inventory.InventoryType.SlotType.ARMOR:
                   (raw>=36?org.bukkit.event.inventory.InventoryType.SlotType.QUICKBAR:org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER);
   var proposal=(i%2==0?ItemStack.EMPTY:echo);
   var evt=new org.bukkit.event.inventory.InventoryCreativeEvent(self[0],slot,raw,DyeWear14.b(proposal));
   ck(moves.handlePersonal(evt,actor,self[0])&&!evt.isCancelled(),"Paper event transaction denied at raw="+raw);
   // Paper applies event.getCursor() to the asked slot after the listener returns.
   var sent=DyeWear14.n(evt.getCursor());
   ck(ItemStack.matches(sent,i%2==0?ItemStack.EMPTY:a),"Paper was sent a proposal rather than authoritative echo");
   live.put(CreativeBagMoves.local(raw),sent);
   ck(ItemStack.matches(cursor[0],i%2==0?a:ItemStack.EMPTY),"cursor synchronization image");
  }
  ck(ItemStack.matches(live.get(CreativeBagMoves.local(originalRaw)),a)&&live.get(CreativeBagMoves.local(destRaw)).isEmpty(),"end-to-end event moved wrong source");
 }
 static int n; static final java.util.concurrent.atomic.AtomicBoolean BEDROCK=new java.util.concurrent.atomic.AtomicBoolean(false);
 static void ck(boolean p,String why){if(!p)throw new AssertionError(why);n++;}
 static ItemStack alpha(ItemStack x,int with) {
  var p=x.copy();var old=p.get(DataComponents.CUSTOM_MODEL_DATA);
  var colors=old.colors().stream().map(v->(v&0xffffff)|with).toList();
  p.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(old.floats(),old.flags(),old.strings(),colors));return p;
 }
 static void route(BackpackEngine e,ArmorFusion f,UUID id,ItemStack bag,ItemStack proposal,int src,int dst,boolean targetFirst) {
  var moves=new CreativeBagMoves(e,f);
  var live=new Personal14.Live(ItemStack.EMPTY);live.put(src,bag);
  int source=src<9?36+src:src, dest=dst==38?6:dst;
  if(!targetFirst)ck(moves.route(id,live,source,ItemStack.EMPTY)==CreativeBagMoves.Result.ACCEPT,"source pickup");
  ck(moves.route(id,live,dest,proposal)==CreativeBagMoves.Result.ACCEPT,"proposal denied "+src+">"+dst);
  ck(ItemStack.matches(live.get(dst),bag)&&live.get(src).isEmpty()&&live.get(-1).isEmpty(),"not authoritative original or leftover");
  if(targetFirst)ck(moves.route(id,live,source,ItemStack.EMPTY)!=CreativeBagMoves.Result.DENY&&ItemStack.matches(live.get(dst),bag),"source ack undid destination-first");
 }
 static void deny(BackpackEngine e,ArmorFusion f,UUID id,ItemStack bag,ItemStack proposal,int dst) {
  var moves=new CreativeBagMoves(e,f);
  var live=new Personal14.Live(ItemStack.EMPTY);live.put(-1,bag);
  ck(moves.route(id,live,dst,proposal)==CreativeBagMoves.Result.DENY,"unexpected accepted mutation");
  ck(ItemStack.matches(live.get(-1),bag)&&live.get(dst).isEmpty(),"denial changed storage");
 }
 public static void main(String[] args)throws Exception {
  net.minecraft.SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var regs=VanillaRegistries.createWorldLookup();
  BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(DataComponentInitializers.PendingComponents::apply);
  var reg=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
  org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(reg);
  System.setProperty("dogbackpacks.offline.journal",args[1]);
  var ops=RegistryOps.create(NbtOps.INSTANCE,regs);
  var nbt=new BackpackNbt(ops);
  var f=new ArmorFusion(nbt,new byte[32]);
  var e=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
  NmsMenuData.models(true);
  var mockConn=(org.geysermc.geyser.api.connection.GeyserConnection)java.lang.reflect.Proxy.newProxyInstance(CreativeEcho15Checks.class.getClassLoader(),new Class[]{org.geysermc.geyser.api.connection.GeyserConnection.class},(p,m,x)->null);
  org.geysermc.api.Geyser.set((org.geysermc.geyser.api.GeyserApi)java.lang.reflect.Proxy.newProxyInstance(CreativeEcho15Checks.class.getClassLoader(),new Class[]{org.geysermc.geyser.api.GeyserApi.class},(p,m,x)->m.getName().equals("connectionByUuid")&&BEDROCK.get()?mockConn:null));
  var listeners=DyeWear14.proxy(org.bukkit.plugin.PluginManager.class,(p,m,x)->null);
  org.bukkit.Bukkit.setServer(DyeWear14.proxy(org.bukkit.Server.class,(p,m,x)->switch(m){
   case "getLogger"->java.util.logging.Logger.getLogger("CreativeEcho15Fixture");
   case "getName","getVersion","getBukkitVersion"->"offline-fixture";
   case "getPluginManager"->listeners;
   case "isPrimaryThread"->true;
   default->null;
  }));
  var data=NbtIo.readCompressed(Path.of(args[0]),NbtAccounter.create(16*1024*1024));
  var id=UUID.fromString("2dd9e47f-ca82-3843-a134-9aa95fbed4c3");
  var inv=data.getList("Inventory").orElseThrow();
  int old=0;
  for(var tag:inv)if(tag instanceof CompoundTag t){
   int src=t.getByte("Slot").orElse((byte)-1);
   if(src!=1&&src!=10&&src!=29)continue;
   var bag=ItemStack.CODEC.parse(ops,t).getOrThrow();
   var h=NmsMenuData.projectionHeader(bag);if(h==null||h.tint().equals(NmsMenuData.Tint.NONE))continue;
   if(FirstUseReferences.read(nbt,bag).state()!=FirstUseReferences.State.CURRENT)continue;
   old++;
   for(int a:new int[]{0,0xff000000}) {
    var original=alpha(bag,a);
    var proposal=alpha(bag,a^0xff000000);
    if(!ItemStack.matches(original,bag))continue; // the exact real saved source, no changed journal bytes
    ck(!ItemStack.matches(original,proposal)&&CreativeDyeEcho15.equal(original,proposal,id),"equal only after exact echo normalization");
    route(e,f,id,original,proposal,src,38,false);
    route(e,f,id,original,proposal,src,12,false);
    route(e,f,id,original,proposal,src,38,true);
    route(e,f,id,original,proposal,src,12,true);
    eventSequence(e,f,id,original,proposal,src<9?36+src:src,6);
    eventSequence(e,f,id,original,proposal,src<9?36+src:src,12);
    var reverse=new Personal14.Live(ItemStack.EMPTY); reverse.put(38,original);
    var moves=new CreativeBagMoves(e,f);
    ck(moves.route(id,reverse,6,ItemStack.EMPTY)==CreativeBagMoves.Result.ACCEPT,"chest takeoff");
    ck(moves.route(id,reverse,12,proposal)==CreativeBagMoves.Result.ACCEPT&&ItemStack.matches(reverse.get(12),original),"takeoff to ordinary storage");
    var bad=proposal.copy();var cd=bad.get(DataComponents.CUSTOM_MODEL_DATA);
    bad.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(cd.floats(),cd.flags(),cd.strings(),List.of(cd.colors().get(0)^1,cd.colors().get(1))));
    route(e,f,id,original,bad,src,12,false);
    bad=proposal.copy();bad.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(cd.floats(),List.of(true),cd.strings(),cd.colors()));
    route(e,f,id,original,bad,src,12,false);
    bad=proposal.copy();bad.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(cd.floats(),cd.flags(),cd.strings(),List.of(cd.colors().get(0)^0x11000000,cd.colors().get(1))));
    route(e,f,id,original,bad,src,12,false);
    bad=proposal.copy();bad.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("untrusted change"));
    deny(e,f,id,original,bad,12);
    bad=proposal.copy();bad.set(DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY);
    deny(e,f,id,original,bad,12);
    bad=proposal.copy();bad.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(List.of(1f),cd.flags(),cd.strings(),cd.colors()));
    route(e,f,id,original,bad,src,12,false);
    bad=proposal.copy();bad.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(cd.floats(),cd.flags(),List.of("x"),cd.colors()));
    route(e,f,id,original,bad,src,12,false);
    bad=proposal.copy();bad.remove(DataComponents.CUSTOM_MODEL_DATA);
    route(e,f,id,original,bad,src,12,false);
    bad=proposal.copy();bad.setCount(2);deny(e,f,id,original,bad,12);
    bad=proposal.copy();bad.set(DataComponents.ITEM_MODEL,net.minecraft.resources.Identifier.fromNamespaceAndPath("dogbackpacks","backpack/gold"));deny(e,f,id,original,bad,12);
    var forgedAuthority=original.copy();forgedAuthority.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(cd.floats(),cd.flags(),cd.strings(),List.of(cd.colors().get(0)^1,cd.colors().get(1))));
    ck(!CreativeDyeEcho15.equal(forgedAuthority,proposal,id),"unrecognized server colors accepted");
    // An established Floodgate/Geyser connection must retain its prior exact comparisons.
    BEDROCK.set(true);
    ck(!CreativeDyeEcho15.equal(original,proposal,id)&&CreativeDyeEcho15.equal(original,original,id),"Bedrock comparison changed");
    BEDROCK.set(false);
    var dup=new Personal14.Live(ItemStack.EMPTY);dup.put(src,original);dup.put(src+1,original);
    ck(new CreativeBagMoves(e,f).route(id,dup,12,proposal)==CreativeBagMoves.Result.DENY,"ambiguous source accepted");
    var missing=new Personal14.Live(ItemStack.EMPTY);
    ck(new CreativeBagMoves(e,f).route(id,missing,12,proposal)==CreativeBagMoves.Result.DENY,"proposal minted");
   }
  }
  var control=NmsMenuData.create(MenuRules.Tier.LEATHER,id,UUID.randomUUID()); eventSequence(e,f,id,control,control,43,6); ck(old>0,"did not access exact current saved dyed test bag");
  System.out.println("PASS "+n+" real saved-source Creative echo checks; no authoritative mutations from packet");
 }
}
