package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.lang.reflect.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.inventory.*;
import org.bukkit.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.plugin.Plugin;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import static cn.bigblackdog.backpacks.integration.NativeBoundaryChecks.*;
class DyeWear14 extends Conservation{
 static class Port implements NativeDyeCraft.Port {
   List<ItemStack> grid;ItemStack delivered=ItemStack.EMPTY;boolean active=true;int fault,lastFault;
   Port(List<ItemStack> slots){grid=copy(slots);}
   static List<ItemStack> copy(List<ItemStack> a){return a.stream().map(ItemStack::copy).toList();}
   public List<ItemStack> grid(){return copy(grid);}
   public void grid(List<ItemStack> x){grid=copy(x);if(fault==1&&lastFault++==0)throw new IllegalStateException("grid");}
   public ItemStack output(){return delivered.copy();}
   public void output(ItemStack x){delivered=x.copy();if(fault==2&&lastFault++==0)throw new IllegalStateException("output");}
   public boolean active(){return active;}
 }
 static List<ItemStack> recipe(ItemStack bag){
   var g=new ArrayList<ItemStack>(Collections.nCopies(9,ItemStack.EMPTY));g.set(4,bag);g.set(1,new ItemStack(Items.DYE.blue(),3));return g;
 }
 static org.bukkit.inventory.ItemStack b(ItemStack n){return CraftItemStack.asBukkitCopy(n);}
 static ItemStack n(org.bukkit.inventory.ItemStack b){return CraftItemStack.asNMSCopy(b);}
 interface Stub {Object call(Object self,String name,Object[] args)throws Throwable;}
 static <T>T proxy(Class<T> cls,Stub stub){
   return cls.cast(Proxy.newProxyInstance(cls.getClassLoader(),new Class<?>[]{cls},(self,method,x)->switch(method.getName()){
    case "equals"->self==x[0];case "hashCode"->System.identityHashCode(self);case "toString"->"fixture:"+cls.getSimpleName();
    default->stub.call(self,method.getName(),x==null?new Object[0]:x);
   }));
 }
 static void event(ClickType click, boolean cancelled, boolean closed,int fault)throws Exception {
   var original=deposit();var prior=recipe(original);var dye=CraftDyes.prepare(engine,player,prior);expect(!dye.isEmpty(),"legitimate preflight");
   Port st=new Port(prior);st.fault=fault;
   var inv=proxy(PlayerInventory.class,(s,m,a)->switch(m){
      case "getItem"->b(st.output());
      case "setItem"->{st.output(n((org.bukkit.inventory.ItemStack)a[1]));yield null;}
      default->null;
   });
   var table=proxy(CraftingInventory.class,(s,m,a)->switch(m){
      case "getMatrix"->st.grid().stream().map(DyeWear14::b).toArray(org.bukkit.inventory.ItemStack[]::new);
      case "setMatrix"->{st.grid(Arrays.stream((org.bukkit.inventory.ItemStack[])a[0]).map(DyeWear14::n).toList());yield null;}
      default->null;
   });
   InventoryView[] views=new InventoryView[1]; UUID uuid=player;
   var actor=proxy(Player.class,(s,m,a)->switch(m){
      case "getUniqueId"->uuid;case "isOnline"->!closed;case "hasPermission"->true;
      case "getGameMode"->org.bukkit.GameMode.SURVIVAL;case "getInventory"->inv;
      case "getOpenInventory"->views[0];case "getItemOnCursor"->b(st.output());
      case "setItemOnCursor"->{st.output(n((org.bukkit.inventory.ItemStack)a[0]));yield null;}
      default->null;
   });
   views[0]=proxy(InventoryView.class,(s,m,a)->switch(m){
     case "getItem"->b(dye);case "getTopInventory","getInventory"->table;case "getBottomInventory"->inv;case "getPlayer"->actor;
     case "getType"->InventoryType.WORKBENCH;case "getCursor"->b(st.output());case "convertSlot"->0;
     default->null;
   });
   var k=new org.bukkit.NamespacedKey("dogbackpacks","fixture_dye");
   var plug=proxy(Plugin.class,(s,m,a)->m.equals("getName")?"DogBackpacks":m.equals("namespace")?"dogbackpacks":null);
   var listener=new BackpackRecipes(plug,engine);var f=BackpackRecipes.class.getDeclaredField("dyes");f.setAccessible(true);
   @SuppressWarnings("unchecked") var keys=(Set<org.bukkit.NamespacedKey>)f.get(listener);keys.add(k);
   var recipe=new ShapelessRecipe(k,new org.bukkit.inventory.ItemStack(org.bukkit.Material.STONE));
   var ev=new CraftItemEvent(recipe,views[0],InventoryType.SlotType.RESULT,0,click,click.isShiftClick()?InventoryAction.MOVE_TO_OTHER_INVENTORY:InventoryAction.PICKUP_ALL);
   if(cancelled)ev.setCancelled(true);
   listener.take(ev);  // actual registered event bytecode (detached Bukkit test objects)
   expect(ev.isCancelled(),"native execution must not run following owned click");
   if(cancelled||closed||fault!=0){
      expect(st.output().isEmpty()&&ItemStack.listMatches(st.grid(),prior),"abort did not restore ingredients and delivery");
      expect(FirstUseReferences.read(nbt,original).state()==FirstUseReferences.State.CURRENT,"old bag unusable after cancelled crafting");
   }else{
      expect(ItemStack.matches(st.output(),dye)&&st.grid().get(4).isEmpty()&&st.grid().get(1).getCount()==2,"craft clicked but dye debit or destination wrong");
      expect(FirstUseReferences.read(nbt,st.output()).state()==FirstUseReferences.State.CURRENT&&total(st.output())==11,"post-craft inventory unrecognized");
      expect(FirstUseReferences.read(nbt,original).state()==FirstUseReferences.State.KNOWN_ALIAS,"old output not a separate stock");
            var dyeRoot=st.output(); var wornKey=net.minecraft.core.component.DataComponents.EQUIPPABLE;
      var plainEq=original.get(wornKey);var dyeEq=dyeRoot.get(wornKey);
      expect(plainEq!=null&&dyeEq!=null&&plainEq.equals(dyeEq)
         &&dyeEq.slot()==net.minecraft.world.entity.EquipmentSlot.CHEST
         &&dyeEq.canBeEquippedBy(net.minecraft.world.entity.EntityTypes.PLAYER.builtInRegistryHolder())
         &&!dyeEq.swappable()&&!dyeEq.equipOnInteract(),"dye changed native eligibility or wear flags");
      var model=net.minecraft.core.component.DataComponents.ITEM_MODEL;
      expect(dyeRoot.get(model)!=null&&dyeRoot.get(model).equals(original.get(model)),"dye changed Java item model key");
      if(click==ClickType.LEFT || click==ClickType.SHIFT_LEFT){
        NmsMenuData.models(true);
        var eq=org.bukkit.event.inventory.ClickType.LEFT;
        System.out.println("PASS route="+ManualWear.route(6,eq,ItemStack.EMPTY,dyeRoot,true));
        var slots=new W(dyeRoot);
        var rs=WearSwap.placeFromCursor(engine,player,slots,dyeRoot);
        System.out.println("WEAR CURSOR "+rs);
        expect(rs==WearSwap.Status.OK,"dyed cursor wear rejected");
        expect(slots.cursor().isEmpty()&&slots.get(WearSwap.CHEST).has(net.minecraft.core.component.DataComponents.EQUIPPABLE),"invalid equipped dyed item");
        expect(NmsMenuData.projectionHeader(slots.get(WearSwap.CHEST)).equals(NmsMenuData.projectionHeader(dyeRoot)),"worn identity and tint");
        rs=WearSwap.takeToCursor(engine,player,slots,slots.get(WearSwap.CHEST));
        expect(rs==WearSwap.Status.OK,"dyed cursor unequip rejected");
        expect(ItemStack.matches(slots.cursor(),dyeRoot)&&slots.get(WearSwap.CHEST).isEmpty(),"takeoff changed item "+slots.cursor().getComponentsPatch()+" vs "+dyeRoot.getComponentsPatch());
        slots.put(0,dyeRoot);slots.putCursor(ItemStack.EMPTY);
        rs=WearSwap.run(engine,player,slots,true);
        System.out.println("WEAR HAND "+rs);
        expect(rs==WearSwap.Status.OK,"dyed hand wear rejected");
        expect(NmsMenuData.projectionHeader(slots.get(WearSwap.CHEST)).equals(NmsMenuData.projectionHeader(dyeRoot)),"hand wear identity tint");
      }
      save("dyed-"+click,st.output());
   }
 }
 static final class W implements WearSwap.Slots {
    ItemStack[] slots=new ItemStack[41]; ItemStack c;
    W(ItemStack c){this.c=c.copy(); Arrays.fill(slots,ItemStack.EMPTY);}
    public int hand(){return 0;}
    public ItemStack get(int i){return slots[i].copy();}
    public void put(int i,ItemStack s){slots[i]=s.copy();}
    public ItemStack cursor(){return c.copy();}
    public void putCursor(ItemStack s){c=s.copy();}
    public boolean ready(){return true;}
 }
 static void extra()throws Exception{
   var a=deposit();var armor=new ItemStack(Items.GOLDEN_CHESTPLATE);var fused=fusion.combine(armor,a);
   var preview=CraftDyes.prepare(engine,player,recipe(fused));
   expect(preview.isEmpty()&&ItemStack.matches(fusion.bag(fused),a)&&ItemStack.matches(fusion.armor(fused),armor),"fused armor was changed by dye");
   var prior=recipe(a);CraftDyes.prepare(engine,player,prior);expect(FirstUseReferences.read(nbt,a).state()==FirstUseReferences.State.CURRENT,"preview changed authority");
 }
 public static void main(String[] args)throws Exception{
   net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
   var regs=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();registries=regs;
   net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
   org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
   dir=java.nio.file.Path.of(args[1]);System.setProperty("dogbackpacks.offline.journal",dir.toString());
   NmsMenuData.models(true); nbt=new BackpackNbt(net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE,regs));fusion=new ArmorFusion(nbt,new byte[32]);
   engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
   if(args[0].equals("prepare")){
     event(ClickType.LEFT,false,false,0);event(ClickType.RIGHT,false,false,0);event(ClickType.SHIFT_LEFT,false,false,0);event(ClickType.SHIFT_RIGHT,false,false,0);
     event(ClickType.LEFT,true,false,0);event(ClickType.LEFT,false,true,0);event(ClickType.LEFT,false,false,1);event(ClickType.SHIFT_LEFT,false,false,2);extra();
   }else for(var i:List.of(ClickType.LEFT,ClickType.RIGHT,ClickType.SHIFT_LEFT,ClickType.SHIFT_RIGHT))expect(take(load("dyed-"+i),true)==11,"restart of "+i);
   System.out.println("NATIVE_DYE_"+args[0]+"_CHECKS="+NativeBoundaryChecks.checks);
 }
}
