package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiFunction;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;
import org.geysermc.api.Geyser;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.extension.ExtensionManager;

public final class Delivered12 {
 static int checks;
 static boolean ready;
 static BackpackEngine engine;
 static BackpackNbt nbt;
 static final UUID PLAYER=UUID.fromString("42cc7237-25e5-41a6-9e46-80e7a8af2b71");
 interface Stub {Object call(Object self,String name,Object[] args)throws Throwable;}
 static Object proxy(Class<?>[] types,Stub handler){
  return Proxy.newProxyInstance(Delivered12.class.getClassLoader(),types,(self,m,a)->switch(m.getName()){
   case "equals"->self==a[0];case "hashCode"->System.identityHashCode(self);case "toString"->"fixture";
   default->handler.call(self,m.getName(),a==null?new Object[0]:a);
  });
 }
 static <T>T proxy(Class<T> t,Stub handler){return t.cast(proxy(new Class[]{t},handler));}
 static void expect(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
 static org.bukkit.inventory.ItemStack b(ItemStack n){return CraftItemStack.asBukkitCopy(n);}
 static ItemStack n(org.bukkit.inventory.ItemStack b){return CraftItemStack.asNMSCopy(b);}
 static boolean tagged(ItemStack s){ var c=s.get(DataComponents.CUSTOM_MODEL_DATA);return c!=null&&c.flags().size()>7&&c.flags().get(7); }
 static void bridge() {
  var ext=(Extension)proxy(new Class[]{Extension.class,BiFunction.class},(obj,m,a)->switch(m){
   case "isEnabled"->true;case "apply"->ready;default->null;
  });
  var manager=new ExtensionManager(){
  public Extension extension(String id){return ext;}
  public void enable(Extension e){}
  public void disable(Extension e){}
  public java.util.Collection<Extension> extensions(){return java.util.List.of(ext);}
  public org.geysermc.geyser.api.extension.ExtensionLoader extensionLoader(){return null;}
  public void register(Extension e){}
 };
  var g=proxy(GeyserApi.class,(obj,m,a)->m.equals("extensionManager")?manager:null);
  Geyser.set(g);
 }
 static ItemStack seed(MenuRules.Tier t){
  var s=NmsMenuData.create(t,PLAYER,UUID.randomUUID());
  var slots=new ArrayList<>(NmsMenuData.read(s).slots());slots.set(0,new ItemStack(Items.APPLE,11));
  return NmsMenuData.reencode(s,NmsMenuData.read(s).revision()+1,slots);
 }
 static void channelCases(){
  for(var tier:MenuRules.Tier.values()){
   var s=seed(tier);
   var ordinary=BedrockDyePreviewR10.displayCopy(s);
   expect(ItemStack.matches(s,ordinary)&&!tagged(ordinary),"undyed preview should be neutral");
   var trim=NmsMenuData.recolor(s,new NmsMenuData.Tint(-1,0x0badff));
   expect(ItemStack.matches(trim,BedrockDyePreviewR10.displayCopy(trim)),"trim-only must not visibly dye thumbnail");
   var authored=NmsMenuData.recolor(s,new NmsMenuData.Tint(0x3f9411,0x983011));
   var preview=BedrockDyePreviewR10.displayCopy(authored);
   expect(tagged(preview)&&!tagged(authored)&&preview!=authored,"flag isolated to exact copied result");
   var orig=authored.get(DataComponents.CUSTOM_MODEL_DATA);
   var add=preview.get(DataComponents.CUSTOM_MODEL_DATA);
   expect(orig.colors().equals(add.colors())&&orig.strings().equals(add.strings())&&orig.floats().equals(add.floats())&&
      NmsMenuData.projectionHeader(preview).tint().equals(NmsMenuData.projectionHeader(authored).tint()),"both stored RGB preserved");
   expect(ItemStack.listMatches(NmsMenuData.read(preview).slots(),NmsMenuData.read(s).slots()),"appearance never changes contents");
   expect(BedrockDyePreviewR10.shownMatches(preview,authored)&&BedrockDyePreviewR10.shownMatches(authored,authored),"valid expected slot images");
   expect(!BedrockDyePreviewR10.shownMatches(preview,s),"not a different or stale root");
  }
 }
 static void event(boolean bedrock,ClickType click,boolean wrong)throws Exception{
   ready=bedrock;
   var bag=seed(MenuRules.Tier.NETHERITE);FirstUseReferences.bindForMutation(nbt,bag);
   var grid=new ArrayList<ItemStack>(Collections.nCopies(9,ItemStack.EMPTY));
   grid.set(4,bag);grid.set(3,new ItemStack(Items.DYE.blue(),3));grid.set(5,new ItemStack(Items.DYE.blue(),3));
   var before=List.copyOf(grid);
   var authentic=CraftDyes.prepare(engine,PLAYER,before);
   expect(!authentic.isEmpty(),"authentic workbench dye expected");
   ItemStack[] output={ItemStack.EMPTY},display={CraftDyes.placeholder()};
   var key=new org.bukkit.NamespacedKey("dogbackpacks","fixture_dye");
   var recipe=new ShapelessRecipe(key,new org.bukkit.inventory.ItemStack(org.bukkit.Material.STONE));
   var inv=proxy(PlayerInventory.class,(s,m,a)->switch(m){
      case "getItem" -> b(output[0]);
      case "setItem" -> {output[0]=n((org.bukkit.inventory.ItemStack)a[1]);yield null;}
      default -> null;
   });
   var table=proxy(CraftingInventory.class,(s,m,a)->switch(m){
      case "getRecipe" -> recipe;
      case "getResult" -> b(display[0]);
      case "setResult" -> {display[0]=n((org.bukkit.inventory.ItemStack)a[0]);yield null;}
      case "getMatrix" -> grid.stream().map(Delivered12::b).toArray(org.bukkit.inventory.ItemStack[]::new);
      case "setMatrix" -> {grid.clear();grid.addAll(Arrays.stream((org.bukkit.inventory.ItemStack[])a[0]).map(Delivered12::n).toList());yield null;}
      default -> null;
   });
   InventoryView[] views=new InventoryView[1];
   var actor=proxy(Player.class,(s,m,a)->switch(m){
      case "getUniqueId"->PLAYER;case "isOnline","hasPermission"->true;
      case "getGameMode"->org.bukkit.GameMode.SURVIVAL;
      case "getOpenInventory"->views[0];
      case "getInventory"->inv;
      case "getItemOnCursor"->b(output[0]);
      case "setItemOnCursor"->{output[0]=n((org.bukkit.inventory.ItemStack)a[0]);yield null;}
      default->null;
   });
   views[0]=proxy(InventoryView.class,(s,m,a)->switch(m){
     case "getItem"->b(display[0]);case "getTopInventory","getInventory"->table;
     case "getBottomInventory"->inv;case "getPlayer"->actor;
     case "getType"->InventoryType.WORKBENCH;case "getCursor"->b(output[0]);case "convertSlot"->0;
     default->null;
   });
   var plug=proxy(Plugin.class,(s,m,a)->m.equals("getName")?"DogBackpacks":m.equals("namespace")?"dogbackpacks":null);
   var listener=new BackpackRecipes(plug,engine);
   var f=BackpackRecipes.class.getDeclaredField("dyes");f.setAccessible(true);
   @SuppressWarnings("unchecked") var keys=(Set<org.bukkit.NamespacedKey>)f.get(listener);keys.add(key);
   var prep=new PrepareItemCraftEvent(table,views[0],false);
   listener.preview(prep);if(bedrock)expect(display[0].get(DataComponents.ITEM_MODEL).toString().equals("dogbackpacks:preview/netherite_3c44aa")&&display[0].getHoverName().getString().equals("下界合金背包"),"blue netherite display name and model");
   expect(tagged(display[0])==bedrock&&BedrockDyePreviewR10.shownMatches(display[0],authentic),"result-slot selection follows client only");
   listener.preview(prep);if(bedrock)expect(display[0].get(DataComponents.ITEM_MODEL).toString().equals("dogbackpacks:preview/netherite_3c44aa")&&display[0].getHoverName().getString().equals("下界合金背包"),"blue netherite display name and model");
   expect(tagged(display[0])==bedrock&&BedrockDyePreviewR10.shownMatches(display[0],authentic),"recomputing same result does not clear normal preview");
   if(wrong)display[0]=BedrockDyePreviewR10.displayCopy(NmsMenuData.recolor(authentic,new NmsMenuData.Tint(0x123987,0x3b9abb)));
   if(!wrong){var t=NmsMenuData.projectionHeader(authentic).tint();expect(t.main()==0x3c44aa&&t.trim()==0x3c44aa,"blue in both channels");} var take=new CraftItemEvent(recipe,views[0],InventoryType.SlotType.RESULT,0,click,
      click.isShiftClick()?InventoryAction.MOVE_TO_OTHER_INVENTORY:InventoryAction.PICKUP_ALL);
   listener.take(take);
   expect(take.isCancelled(),"own route consumes native event");
   if(wrong){
    expect(output[0].isEmpty()&&ItemStack.listMatches(grid,before),"mismatched result should not pay materials");
    return;
   }
   expect(ItemStack.matches(output[0],authentic)&&!tagged(output[0]),"real inventory/cursor delivery must not get preview flag");
   expect(grid.get(4).isEmpty()&&grid.get(3).getCount()==2&&grid.get(5).getCount()==2,"material output debited once");
   var received=output[0];var title=received.getHoverName().getString();var model=received.get(DataComponents.ITEM_MODEL);
   System.out.println("Delivery: bedrock="+bedrock+" click="+click+" model="+model+" title="+title);
   var restored=nbt.decodeInventory(MenuJournal.encode(nbt,received),1048576).get(0).copy();
   expect(ItemStack.matches(received,restored)&&restored.getHoverName().getString().equals(title),"persisted drop input unchanged");
   expect(model!=null&&model.toString().equals("dogbackpacks:backpack/netherite")&&title.contains("背包"),"held title and model");
   expect(NmsMenuData.read(output[0]).slots().get(0).getCount()==11,"backpack payload lost");
 }
 public static void main(String[] argv)throws Exception{
  SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var regs=VanillaRegistries.createWorldLookup();
  BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs)
   .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
  CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
  var dir=Path.of(argv[0]);Files.createDirectories(dir);
  System.setProperty("dogbackpacks.offline.journal",dir.toString());
  nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,regs));
  engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
  NmsMenuData.models(true);bridge();channelCases();
  for(boolean bedrock:new boolean[]{false,true}){
    event(bedrock,ClickType.LEFT,false);event(bedrock,ClickType.SHIFT_LEFT,false);
  }
  event(true,ClickType.LEFT,true);
  System.out.println("R11 ACTUAL PAPER DYE EVENT OFFLINE checks="+checks);
 }
}
