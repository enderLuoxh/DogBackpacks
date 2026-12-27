package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.*;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.inventory.*;
import org.bukkit.event.inventory.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import static cn.bigblackdog.backpacks.integration.DyeWear14.*;
import static cn.bigblackdog.backpacks.integration.NativeBoundaryChecks.expect;

public class Personal14 extends Conservation {
 static void ordinary(ItemStack a) {
  ItemStack[] carrying={ItemStack.EMPTY},slot={a};
  InventoryView[] self={null};
  var inv=proxy(PlayerInventory.class,(s,m,v)->null);
  var top=proxy(CraftingInventory.class,(s,m,v)->null);
  var actor=proxy(Player.class,(s,m,v)->switch(m){
   case "getUniqueId"->player;case "getOpenInventory"->self[0];case "getGameMode"->org.bukkit.GameMode.SURVIVAL;
   case "getInventory"->inv;case "hasPermission","isOnline"->true;default->null;});
  self[0]=proxy(InventoryView.class,(s,m,v)->switch(m){
   case "getPlayer"->actor;case "getBottomInventory"->inv;case "getTopInventory"->top;
   case "getInventory"->inv;case "getCursor"->b(carrying[0]);case "getItem"->b(slot[0]);
   case "getType"->InventoryType.CRAFTING;case "getSlotType"->InventoryType.SlotType.CONTAINER;
   case "convertSlot"->v[0];default->null;});
  var plug=proxy(Plugin.class,(s,m,v)->m.equals("getName")?"DogBackpacks":null);
  var p=new FusionProtection(plug,fusion,engine);
  var wear=new ManualWear(plug,engine,true);
  for(var mode:List.of(InventoryAction.PICKUP_ALL,InventoryAction.PLACE_ALL,InventoryAction.SWAP_WITH_CURSOR)){
   if(mode!=InventoryAction.PICKUP_ALL)carrying[0]=a;
   if(mode==InventoryAction.PLACE_ALL)slot[0]=ItemStack.EMPTY;
   if(mode==InventoryAction.SWAP_WITH_CURSOR)slot[0]=new ItemStack(Items.APPLE,1);
   var ev=new InventoryClickEvent(self[0],InventoryType.SlotType.CONTAINER,10,ClickType.LEFT,mode);
   p.click(ev);wear.click(ev);WearTakeoffView.click(ev);
   expect(!ev.isCancelled(),"normal event is cancelled: "+mode);
  }
  var drag=new InventoryDragEvent(self[0],b(ItemStack.EMPTY),b(a),false,Map.of(11,b(a)));
  p.drag(drag);wear.drag(drag);WearTakeoffView.drag(drag);
  expect(!drag.isCancelled(),"normal storage drag is cancelled");
 }
 static class Live implements CreativeBagMoves.Slots{
  ItemStack[] s=new ItemStack[41];ItemStack c=ItemStack.EMPTY;
  Live(ItemStack x){Arrays.fill(s,ItemStack.EMPTY);s[9]=x.copy();}
  public boolean ready(){return true;}public int size(){return s.length;}
  public ItemStack get(int i){return (i==-1?c:s[i]).copy();}
  public void put(int i,ItemStack v){if(i==-1)c=v.copy();else s[i]=v.copy();}
 }
 static void creative(ItemStack a){
  var m=new CreativeBagMoves(engine,fusion);var live=new Live(a);
  for(int raw:new int[]{9,10,10,6,6,12}){
   boolean take=!live.get(raw==6?38:raw).isEmpty();
   expect(m.route(player,live,raw,take?ItemStack.EMPTY:a)==CreativeBagMoves.Result.ACCEPT,"creative move "+raw);
  }
  expect(ItemStack.matches(live.get(12),a)&&live.get(38).isEmpty()&&live.get(-1).isEmpty(),"creative move lost exact stack");
  var first=new Live(a);
  expect(m.route(player,first,10,a)==CreativeBagMoves.Result.ACCEPT&&first.get(9).isEmpty()&&ItemStack.matches(first.get(10),a),"creative destination-first");
 }
 public static void main(String[] args)throws Exception{
  net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
  var regs=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
  NativeBoundaryChecks.registries=regs;
  net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
  org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
  dir=java.nio.file.Path.of(args[0]);System.setProperty("dogbackpacks.offline.journal",dir.toString());
  nbt=new BackpackNbt(net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE,regs));fusion=new ArmorFusion(nbt,new byte[32]);
  engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
  NmsMenuData.models(true);
  var plain=NativeBoundaryChecks.deposit();var dyed=load("dyed-LEFT");
  for(var x:List.of(plain,dyed,fusion.combine(new ItemStack(Items.GOLDEN_CHESTPLATE),dyed))){
   ordinary(x);creative(x);
  }
  System.out.println("PASS "+NativeBoundaryChecks.checks+" personal inventory event and Creative move checks: plain, dyed, fused");
 }
}
