package cn.bigblackdog.backpacks.integration;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.data.registries.VanillaRegistries;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import cn.bigblackdog.backpacks.menu.*;
import static cn.bigblackdog.backpacks.integration.Delivered12.*;

class BaseRecipe15Checks {
 static List<ItemStack> grid(){
  return new ArrayList<>(List.of(new ItemStack(Items.STRING,2),new ItemStack(Items.LEATHER,2),new ItemStack(Items.STRING,2),
   new ItemStack(Items.STRING,2),new ItemStack(Items.CHEST,2),new ItemStack(Items.STRING,2),
   new ItemStack(Items.LEATHER,2),new ItemStack(Items.LEATHER,2),new ItemStack(Items.LEATHER,2)));
 }
 static ItemStack caseRun(BackpackRecipes recipe,ShapedRecipe base,boolean bedrock,GameMode mode,boolean permission,List<ItemStack> m){
  ready=bedrock;
  ItemStack[] shown={ItemStack.EMPTY};
  var own=proxy(Player.class,(s,k,a)->switch(k){
   case "getUniqueId"->java.util.UUID.randomUUID();case "getGameMode"->mode;case "hasPermission"->permission;default->null;});
  var table=proxy(CraftingInventory.class,(s,k,a)->switch(k){
   case "getRecipe"->base;
   case "getResult"->b(shown[0]);
   case "getMatrix"->m.stream().map(Delivered12::b).toArray(org.bukkit.inventory.ItemStack[]::new);
   case "setResult"->{shown[0]=n((org.bukkit.inventory.ItemStack)a[0]);yield null;}
   default->null;});
  var view=proxy(InventoryView.class,(s,k,a)->switch(k){
   case "getPlayer"->own;case "getTopInventory"->table;case "getType"->InventoryType.WORKBENCH;default->null;});
  var e=new PrepareItemCraftEvent(table,view,false);
  recipe.preview(e);
  if(!shown[0].isEmpty()) {
   expect(NmsMenuData.read(shown[0]).profile().tier()==MenuRules.Tier.LEATHER,"BASE tier wrong");
   expect(shown[0].get(DataComponents.ITEM_MODEL).toString().equals("dogbackpacks:backpack/leather"),"BASE held preview key");
  }
  return shown[0];
 }
 public static void main(String[] args)throws Exception{
  net.minecraft.SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var regs=VanillaRegistries.createWorldLookup();
  BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
  org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
  System.setProperty("dogbackpacks.offline.journal",args[0]);
  var nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,regs));
  var eng=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
  NmsMenuData.models(true);bridge();
  var plug=proxy(Plugin.class,(s,k,a)->k.equals("getName")?"DogBackpacks":k.equals("namespace")?"dogbackpacks":null);
  var r=new BackpackRecipes(plug,eng);
  var seen=new ArrayList<org.bukkit.inventory.Recipe>();
  r.register(seen::add);
  var base=seen.stream().filter(x->x instanceof ShapedRecipe s&&Arrays.equals(s.getShape(),new String[]{"SLS","SCS","LLL"})).map(x->(ShapedRecipe)x).findFirst().orElseThrow();
  System.out.println("BASE declaration "+base.getKey()+" "+Arrays.toString(base.getShape()));
  var s=base.getChoiceMap();
  expect(s.get('S').test(new org.bukkit.inventory.ItemStack(org.bukkit.Material.STRING)) &&
         s.get('L').test(new org.bukkit.inventory.ItemStack(org.bukkit.Material.LEATHER)) &&
         s.get('C').test(new org.bukkit.inventory.ItemStack(org.bukkit.Material.CHEST)), "wrong registered ingredients");
  for(boolean bedrock:new boolean[]{false,true}){
   for(var mode:List.of(GameMode.SURVIVAL,GameMode.CREATIVE)) {
    expect(!caseRun(r,base,bedrock,mode,true,grid()).isEmpty(),"exact vanilla recipe failed");
    expect(caseRun(r,base,bedrock,mode,false,grid()).isEmpty(),"denied permission changed");
    var renamed=grid();renamed.get(4).set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Renamed"));expect(caseRun(r,base,bedrock,mode,true,renamed).isEmpty(),"non-vanilla chest escaped exact matching");
    var trap=grid();trap.set(4,new ItemStack(Items.TRAPPED_CHEST));expect(caseRun(r,base,bedrock,mode,true,trap).isEmpty(),"wrong chest passed");
    var wrong=grid();Collections.swap(wrong,2,8);expect(caseRun(r,base,bedrock,mode,true,wrong).isEmpty(),"wrong pattern passed");
   }
   expect(caseRun(r,base,bedrock,GameMode.SPECTATOR,true,grid()).isEmpty(),"spectator changed");
  }
  System.out.println("PASS "+checks+" exact active entry and actual Recipe Preview listener checks");
 }
}
