package cn.bigblackdog.backpacks.integration;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.*;
import java.util.logging.Logger;
import cn.bigblackdog.backpacks.menu.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.*;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import org.bukkit.*;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.inventory.*;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;

public class FusionEventChecks{
    static int checks;static final List<Runnable> queue=new ArrayList<>();
    static void ok(boolean b,String label){if(!b)throw new AssertionError(label);checks++;}
    static Inventory chest(InventoryHolder holder,int size){var items=new org.bukkit.inventory.ItemStack[size];
        return seam(Inventory.class,(m,a)->switch(m){case "getHolder"->holder;case "getSize"->size;case "getItem"->items[(int)a[0]];
        case "setItem"->{items[(int)a[0]]=(org.bukkit.inventory.ItemStack)a[1];yield null;}default->null;});}
    static org.bukkit.inventory.ItemStack b(ItemStack i){return i.isEmpty()?new org.bukkit.inventory.ItemStack(Material.AIR):CraftItemStack.asBukkitCopy(i);}
    static ItemStack n(org.bukkit.inventory.ItemStack i){return CraftItemStack.asNMSCopy(i);}
    static <T>T seam(Class<T> t,BiFunction<String,Object[],Object> f){return t.cast(Proxy.newProxyInstance(t.getClassLoader(),new Class<?>[]{t},(p,m,a)->{
        if(m.getName().equals("equals"))return p==a[0];if(m.getName().equals("hashCode"))return System.identityHashCode(p);
        var v=f.apply(m.getName(),a);if(v!=null)return v;
        if(m.getReturnType()==boolean.class)return false;if(m.getReturnType()==int.class)return 0;if(m.getReturnType()==double.class)return 0d;
        if(m.getReturnType()==float.class)return 0f;if(m.getReturnType()==long.class)return 0L;return null;
    }));}
    static int slotCount(InventoryView view){return n(view.getTopInventory().getItem(0)).getCount();}
    static ItemStack stocked(MenuRules.Tier tier,UUID owner,int count){
        var bag=NmsMenuData.create(tier,owner,UUID.randomUUID());var h=NmsMenuData.read(bag);var slots=new ArrayList<>(h.slots());slots.set(0,new ItemStack(Items.QUARTZ,count));
        return NmsMenuData.reencode(bag,Math.incrementExact(h.revision()),slots);
    }
    static org.bukkit.event.player.PlayerInteractEvent right(Player p,ItemStack item,org.bukkit.block.Block block,EquipmentSlot hand){
        var e=new org.bukkit.event.player.PlayerInteractEvent(p,block==null?org.bukkit.event.block.Action.RIGHT_CLICK_AIR:org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
            b(item),block,block==null?org.bukkit.block.BlockFace.SELF:org.bukkit.block.BlockFace.UP,hand);
        e.setUseItemInHand(org.bukkit.event.Event.Result.DEFAULT);return e;
    }
    public static void main(String[] ignored){
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var world=VanillaRegistries.createWorldLookup();BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(world)
            .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var scheduler=seam(BukkitScheduler.class,(m,a)->{if(m.equals("runTask"))queue.add((Runnable)a[1]);return null;});
        Bukkit.setServer(seam(Server.class,(m,a)->switch(m){case "getLogger"->Logger.getLogger("FusionOffline");
            case "getPluginManager"->seam(org.bukkit.plugin.PluginManager.class,(method,args)->null);case "getItemFactory"->CraftItemFactory.instance();case "getScheduler"->scheduler;case "isPrimaryThread"->true;
            case "createInventory"->chest((InventoryHolder)a[0],(int)a[1]);
            case "getVersion","getName","getBukkitVersion","getMinecraftVersion"->"Offline";default->null;}));
        var plug=seam(Plugin.class,(m,a)->m.equals("namespace")||m.equals("getName")?"dogbackpacksintegration":m.equals("isEnabled")?true:null);
        var nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,world));var engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,i->false,()->true,(i,t)->false);
        var auth=new ArmorFusion(nbt);var h=new FusionRecipes(plug,engine,auth);
        var service=new BackpackService(plug,engine,new MenuRules<>(NmsMenuData.items(i->false,(i,t)->false,i->true)));
        service.enableArmorFusion(auth);var equipper=new FusionEquip(engine,auth);NmsMenuData.models(true);
        var recipes=new ArrayList<org.bukkit.inventory.Recipe>();var map=RecipeMap.createEmpty();h.register(r->{recipes.add(r);map.addRecipe(CraftShapelessRecipe.fromBukkitRecipe((org.bukkit.inventory.ShapelessRecipe)r).toMinecraftRecipe());return true;});
        UUID owner=UUID.randomUUID();var lower=new org.bukkit.inventory.ItemStack[43];var mouse=new org.bukkit.inventory.ItemStack[]{b(ItemStack.EMPTY)};
        var inventory=seam(PlayerInventory.class,(m,a)->switch(m){case "getSize"->43;case "getItem"->lower[(int)a[0]];case "getHeldItemSlot"->0;case "getItemInMainHand"->lower[0];case "getItemInOffHand"->lower[40];case "getChestplate"->lower[38];
            case "setItem"->{lower[(int)a[0]]=(org.bukkit.inventory.ItemStack)a[1];yield null;}default->null;});
        InventoryView[] active={null};boolean[] allow={true},sneak={false};int[] actionbars={0};GameMode[] mode={GameMode.SURVIVAL};
        var actualWorld=seam(World.class,(m,a)->null);var position=new Location(actualWorld,5,64,0);var player=new Player[1];
        var p=seam(Player.class,(m,a)->switch(m){case "getUniqueId"->owner;case "getOpenInventory"->active[0];case "getGameMode"->mode[0];
            case "getWorld"->actualWorld;case "getLocation"->position.clone();case "isSneaking"->sneak[0];case "sendActionBar"->{actionbars[0]++;yield null;}
            case "closeInventory"->{if(active[0]!=null&&active[0].getTopInventory()!=null)service.onInventoryClose(new InventoryCloseEvent(active[0]));active[0]=seam(InventoryView.class,(k,z)->switch(k){case "getType"->mode[0]==GameMode.CREATIVE?InventoryType.CREATIVE:InventoryType.CRAFTING;case "getPlayer"->player[0];default->null;});yield null;}
            case "openInventory"->{if(active[0]!=null&&active[0].getTopInventory()!=null)service.onInventoryClose(new InventoryCloseEvent(active[0]));var top=(Inventory)a[0];active[0]=seam(InventoryView.class,(k,z)->switch(k){case "getTopInventory","getInventory"->top;case "getPlayer"->player[0];
                case "getBottomInventory"->inventory;case "getCursor"->mouse[0];case "setCursor"->{mouse[0]=(org.bukkit.inventory.ItemStack)z[0];yield null;}default->null;});yield active[0];}
            case "setItemOnCursor"->{mouse[0]=(org.bukkit.inventory.ItemStack)a[0];yield null;}case "getItemOnCursor"->mouse[0]==null?b(ItemStack.EMPTY):mouse[0];case "getInventory"->inventory;case "hasPermission"->allow[0];case "isOnline"->true;default->null;});
        player[0]=p;var table=seam(org.bukkit.block.Block.class,(m,a)->switch(m){case "getType"->Material.SMITHING_TABLE;case "getWorld"->actualWorld;case "getLocation"->position.clone();default->null;});
        for(var tier:MenuRules.Tier.values())for(var gm:List.of(GameMode.SURVIVAL,GameMode.CREATIVE)){
            Arrays.fill(lower,null);mode[0]=gm;
            var bag=NmsMenuData.recolor(NmsMenuData.create(tier,owner,UUID.randomUUID()),new NmsMenuData.Tint(0x114477,0xBBAA66));var chest=new ItemStack(ArmorFusion.material(tier));chest.setDamageValue(1+tier.ordinal());var fused=auth.combine(chest,bag);
            var grid=new org.bukkit.inventory.ItemStack[9];grid[0]=b(chest);grid[7]=b(bag);
            org.bukkit.inventory.ItemStack[] result={b(new ItemStack(Items.PAPER))};var recipe=recipes.get(tier.ordinal());
            var bench=seam(CraftingInventory.class,(m,a)->switch(m){case "getResult"->result[0];case "getMatrix"->grid;case "getRecipe"->recipe;
                case "setResult"->{result[0]=(org.bukkit.inventory.ItemStack)a[0];yield null;}default->null;});
            var view=seam(InventoryView.class,(m,a)->switch(m){case "getTopInventory","getInventory"->bench;case "getType"->InventoryType.WORKBENCH;
                case "getBottomInventory"->inventory;case "getPlayer"->p;case "getItem"->result[0];case "getCursor"->b(ItemStack.EMPTY);default->null;});active[0]=view;
            ok(map.getRecipesFor(RecipeType.CRAFTING,CraftingInput.of(3,3,Arrays.stream(grid).map(CraftItemStack::asNMSCopy).toList()),null).findFirst().isPresent(),"native 3x3 shapeless accepts both actual inputs");
            var prep=new PrepareItemCraftEvent(bench,view,false);h.prepare(prep);ok(ItemStack.matches(n(result[0]),fused),"Paper prepare shows complete chestplate "+tier+" "+gm);
            var click=new CraftItemEvent(recipe,view,InventoryType.SlotType.RESULT,0,ClickType.LEFT,InventoryAction.PICKUP_ALL);h.craft(click);ok(!click.isCancelled(),"valid native payment uses vanilla consumption");
            allow[0]=false;h.craft(click);ok(click.isCancelled(),"revoked payment rejects");allow[0]=true;
            lower[0]=b(bag);h.prepare(prep);ok(result[0]==null,"duplicate bag in ordinary inventory rejects preview");lower[0]=null;
            h.prepare(prep);ok(result[0]==null,"does not resurrect externally suppressed preview");
            org.bukkit.inventory.ItemStack[] middle={b(fused)},right={null};
            var smith=seam(SmithingInventory.class,(m,a)->switch(m){case "getInputEquipment"->middle[0];case "getResult"->right[0];
                case "setInputEquipment"->{middle[0]=(org.bukkit.inventory.ItemStack)a[0];yield null;}case "setResult"->{right[0]=(org.bukkit.inventory.ItemStack)a[0];yield null;}default->null;});
            var smithView=seam(InventoryView.class,(m,a)->switch(m){case "getTopInventory","getInventory"->smith;case "getType"->InventoryType.SMITHING;
                case "getBottomInventory"->inventory;case "getPlayer"->p;case "getItem"->right[0];case "getCursor"->b(ItemStack.EMPTY);default->null;});active[0]=smithView;
            var ps=new PrepareSmithingEvent(smithView,null);h.smithPreview(ps);ok(ps.getResult()!=null&&ps.getResult().getType()==Material.SHEARS,"smith preview is ordinary, non-spendable icon");
            var retrieve=new InventoryClickEvent(smithView,InventoryType.SlotType.RESULT,3,ClickType.LEFT,InventoryAction.PICKUP_ALL);
            int beforeText=actionbars[0];h.splitClick(retrieve);ok(retrieve.isCancelled()&&queue.size()==1,"take cancels native single result");queue.removeFirst().run();
            ok(n(middle[0]).isEmpty()&&ItemStack.matches(n(lower[9]),chest)&&ItemStack.matches(n(lower[10]),bag),"smith gives both items exactly once");
            ok(actionbars[0]==beforeText,"native smithing success returns both items with no status message");h.splitClick(retrieve);ok(queue.isEmpty(),"replayed result rejected");
            Arrays.fill(lower,null);lower[0]=b(fused);
            active[0]=seam(InventoryView.class,(m,z)->switch(m){case "getType"->gm==GameMode.CREATIVE?InventoryType.CREATIVE:InventoryType.CRAFTING;case "getPlayer"->p;default->null;});
            var ask=right(p,fused,null,EquipmentSlot.HAND);service.onPlayerInteract(ask);
            ok(ask.useItemInHand()==org.bukkit.event.Event.Result.DENY&&queue.isEmpty()&&service.hasOpenMenu(owner)
                    &&ItemStack.matches(n(lower[0]),fused)&&n(lower[38]).isEmpty(),"ordinary air use opens held fusion silently and never invokes equip in "+gm);
            p.closeInventory();
            var softGround=seam(org.bukkit.block.Block.class,(m,z)->m.equals("getType")?Material.STONE:null);
            service.onPlayerInteract(right(p,fused,softGround,EquipmentSlot.HAND));
            ok(service.hasOpenMenu(owner)&&ItemStack.matches(n(lower[0]),fused)&&n(lower[38]).isEmpty(),"ordinary block use follows backpack behavior");
            p.closeInventory();
            var heldBag=stocked(tier,owner,7);var otherArmor=auth.combine(chest,heldBag);
            var carriedBag=stocked(tier,owner,3);var wornArmor=auth.combine(chest,carriedBag);
            for(var worn:List.of(carriedBag,wornArmor)){
                lower[0]=b(otherArmor);lower[38]=b(worn);
                ok(DogBackpacksIntegrationPlugin.openBackpackCommand(p,service)&&service.hasOpenMenu(owner)&&slotCount(active[0])==3,"/backpack chooses true worn backpack or fused chest over held");
                ok(ItemStack.matches(n(lower[38]),worn)&&ItemStack.matches(n(lower[0]),otherArmor)&&n(mouse[0]).isEmpty(),"opening by command never moves actual chest or held stack");
                p.closeInventory();
                service.onPlayerInteract(right(p,otherArmor,null,EquipmentSlot.HAND));
                ok(service.hasOpenMenu(owner)&&slotCount(active[0])==7&&ItemStack.matches(n(lower[38]),worn),"right-click intentionally opens the actual held bag, not an existing worn bag");
                p.closeInventory();
            }
            lower[38]=null;
            ok(DogBackpacksIntegrationPlugin.openBackpackCommand(p,service)&&slotCount(active[0])==7,"command falls back to held exact root when chest empty");p.closeInventory();
            lower[40]=b(wornArmor);
            var reverse=right(p,wornArmor,null,EquipmentSlot.OFF_HAND);
            service.onPlayerInteract(reverse);
            ok(reverse.useItemInHand()==org.bukkit.event.Event.Result.DENY&&!service.hasOpenMenu(owner),"dual-hand arrival cannot open another or auto-equip from offhand before main");
            service.onPlayerInteract(right(p,otherArmor,null,EquipmentSlot.HAND));var exact=active[0];
            service.onPlayerInteract(right(p,wornArmor,null,EquipmentSlot.OFF_HAND));
            ok(active[0]==exact&&slotCount(active[0])==7,"dual-hand arrival leaves one current session");p.closeInventory();
            lower[0]=b(chest);
            var normal=right(p,chest,null,EquipmentSlot.HAND);service.onPlayerInteract(normal);
            ok(normal.useItemInHand()==org.bukkit.event.Event.Result.DEFAULT&&!service.hasOpenMenu(owner),"unfused armor unchanged");
            service.onPlayerInteract(right(p,wornArmor,null,EquipmentSlot.OFF_HAND));
            ok(service.hasOpenMenu(owner)&&slotCount(active[0])==3&&n(lower[38]).isEmpty()&&ItemStack.matches(n(lower[40]),wornArmor),"only offhand fusion opens exact offhand root without equipping");
            p.closeInventory();
            lower[0]=b(otherArmor);lower[40]=null;allow[0]=false;
            var denied=right(p,otherArmor,null,EquipmentSlot.HAND);service.onPlayerInteract(denied);
            ok(denied.useItemInHand()==org.bukkit.event.Event.Result.DENY&&!service.hasOpenMenu(owner)&&n(lower[38]).isEmpty(),"no permission means no open and no accidental equip");
            DogBackpacksIntegrationPlugin.openBackpackCommand(p,service);
            ok(!service.hasOpenMenu(owner),"existing command permission gate intact");allow[0]=true;
            var externallyDenied=right(p,otherArmor,softGround,EquipmentSlot.HAND);externallyDenied.setCancelled(true);service.onPlayerInteract(externallyDenied);
            ok(!service.hasOpenMenu(owner),"handler respects protected or denied right click"); 
            var stale=new BackpackService(plug,engine,new MenuRules<>(NmsMenuData.items(i->false,(i,t)->false,i->true)),viewer->{lower[0]=b(chest);return new BackpackService.BukkitStorage(viewer);});
            stale.enableArmorFusion(auth);stale.onPlayerInteract(right(p,otherArmor,null,EquipmentSlot.HAND));
            ok(!stale.hasOpenMenu(owner)&&n(lower[38]).isEmpty()&&ItemStack.matches(n(lower[0]),chest),"moved item between snapshot and selection cannot fall back to unrelated inventory or equip");
            var gear=fused.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
            ok(gear!=null&&gear.swappable()&&gear.slot()==net.minecraft.world.entity.EquipmentSlot.CHEST,"keeps vanilla equipment eligibility");
            for(var src:new int[]{0,40})for(var old:List.of(ItemStack.EMPTY,new ItemStack(Items.IRON_CHESTPLATE))){
                Arrays.fill(lower,null);lower[src]=b(fused);lower[38]=b(old);
                var ev=new io.papermc.paper.event.player.PlayerSwapWithEquipmentSlotEvent(p,b(fused),EquipmentSlot.CHEST,b(old));
                ev.setCancelled(true);equipper.equip(ev);ok(ItemStack.matches(n(lower[src]),fused)&&ItemStack.matches(n(lower[38]),old),"previously cancelled event unchanged");
                ev.setCancelled(false);equipper.equip(ev);ok(ev.isCancelled()&&ItemStack.matches(n(lower[src]),old)&&ItemStack.matches(n(lower[38]),fused),"single server-owned armor swap in "+gm);
                int total=0;for(var piece:lower)if(ArmorFusion.isFused(n(piece)))total++;ok(total==1,"exactly one carried fused item after equip");
            }
            Arrays.fill(lower,null);lower[0]=b(fused);
            var use=new org.bukkit.event.player.PlayerInteractEvent(p,org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,b(fused),table,org.bukkit.block.BlockFace.UP,EquipmentSlot.HAND);
            sneak[0]=true;service.onPlayerInteract(use);ok(!service.hasOpenMenu(owner)&&!use.isCancelled(),"sneaking smithing still belongs to split route");
            h.station(use);sneak[0]=false;ok(use.isCancelled()&&queue.size()==1,"held fused item really invokes smith station");queue.removeFirst().run();
            var top=active[0].getTopInventory();ok(top!=null&&top.getSize()==9&&top.getItem(4).getType()==Material.SHEARS,"actual station draws confirmation, no real bag as preview");
            var preview=n(top.getItem(6));var hdr=NmsMenuData.projectionHeader(bag);var reference=NmsMenuData.previewModel(tier,hdr.tint());
            ok(top.getItem(2).getType()==b(chest).getType(),"smith armor preview matches tier");
            ok(preview.getItem()==reference.getItem()&&Objects.equals(preview.get(net.minecraft.core.component.DataComponents.ITEM_MODEL),reference.get(net.minecraft.core.component.DataComponents.ITEM_MODEL))
                &&Objects.equals(preview.get(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA),reference.get(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA))
                &&!NmsMenuData.mightBeBackpack(preview)&&!preview.has(net.minecraft.core.component.DataComponents.CONTAINER)&&!ArmorFusion.isFused(preview),"bag preview tint and model, inert without storage");
            var confirm=new InventoryClickEvent(active[0],InventoryType.SlotType.CONTAINER,4,ClickType.LEFT,InventoryAction.PICKUP_ALL);
            beforeText=actionbars[0];h.splitClick(confirm);ok(confirm.isCancelled()&&queue.size()==1,"confirm schedules own transfer");queue.removeFirst().run();
            ok(ItemStack.matches(n(lower[0]),chest)&&ItemStack.matches(n(lower[9]),bag),"held original chest and one real bag");
            ok(actionbars[0]==beforeText,"confirmation smithing success no status message");
            Arrays.fill(lower,null);lower[38]=b(fused);mouse[0]=b(ItemStack.EMPTY);var header=NmsMenuData.read(bag);
            var removed=WearTakeoffView.openFused(p,engine,auth,header.instance(),header.revision());
            ok(removed==WearSwap.Status.OK&&n(lower[38]).isEmpty()&&ItemStack.matches(n(mouse[0]),fused),"one fused chest under cursor without replacement armor");
            ok(active[0].getTopInventory().getHolder() instanceof WearTakeoffView,"server-owned cursor view in "+gm);
            mouse[0]=b(ItemStack.EMPTY);Arrays.fill(lower,null);lower[0]=b(bag);p.closeInventory();
            var userOpen=new org.bukkit.event.player.PlayerInteractEvent(p,org.bukkit.event.block.Action.RIGHT_CLICK_AIR,b(bag),null,org.bukkit.block.BlockFace.SELF,EquipmentSlot.HAND);userOpen.setUseItemInHand(org.bukkit.event.Event.Result.DEFAULT);service.onPlayerInteract(userOpen);
            ok(userOpen.useItemInHand()==org.bukkit.event.Event.Result.DENY&&active[0].getTopInventory()!=null&&ItemStack.matches(n(lower[0]),bag),"ordinary use opens GUI without auto-equipping");
            var wearClick=new InventoryClickEvent(active[0],InventoryType.SlotType.CONTAINER,51,ClickType.LEFT,InventoryAction.PICKUP_ALL);service.onInventoryClick(wearClick);ok(wearClick.isCancelled()&&queue.size()==1,"native wear GUI queues one real transfer");queue.removeFirst().run();
            ok(n(lower[0]).isEmpty()&&ItemStack.matches(n(lower[38]),bag)&&n(mouse[0]).isEmpty(),"native menu moves single physical bag into empty armor slot in "+gm);ok(service.openWorn(p),"real worn standalone bag opens");
            var undoClick=new InventoryClickEvent(active[0],InventoryType.SlotType.CONTAINER,51,ClickType.LEFT,InventoryAction.PICKUP_ALL);service.onInventoryClick(undoClick);ok(undoClick.isCancelled()&&queue.size()==1,"worn remove routes through actual menu");queue.removeFirst().run();ok(n(lower[38]).isEmpty()&&ItemStack.matches(n(mouse[0]),bag)&&active[0].getTopInventory().getHolder() instanceof WearTakeoffView,"real worn standalone bag returned to cursor with contents");mouse[0]=b(ItemStack.EMPTY);p.closeInventory();
            var ownTop=chest(null,5);active[0]=new org.bukkit.craftbukkit.inventory.CraftAbstractInventoryView(){public Inventory getTopInventory(){return ownTop;}public Inventory getBottomInventory(){return inventory;}public org.bukkit.entity.HumanEntity getPlayer(){return p;}public InventoryType getType(){return gm==GameMode.CREATIVE?InventoryType.CREATIVE:InventoryType.CRAFTING;}public String getTitle(){return "Inventory";}public String getOriginalTitle(){return "Inventory";}public void setTitle(String ignored){}public org.bukkit.inventory.MenuType getMenuType(){return null;}};
            var own=active[0];ok(own.convertSlot(6)==38&&own.convertSlot(43)==7&&own.getInventory(6)==inventory,"real Paper player slot mapping");var manual=new ManualWear(plug,engine,true);var creative=new CreativeBagMoves(engine,auth);var protection=new FusionProtection(plug,auth,engine);
            Arrays.fill(lower,null);mouse[0]=b(ItemStack.EMPTY);if(gm==GameMode.CREATIVE){for(var target:List.of(bag,fused)){lower[7]=b(target);
                var get=new InventoryCreativeEvent(own,InventoryType.SlotType.QUICKBAR,43,b(ItemStack.EMPTY));ok(creative.handlePersonal(get,p,own)&&!get.isCancelled()&&n(lower[7]).isEmpty()&&ItemStack.matches(n(mouse[0]),target),"raw 43 ordinary creative player inventory -> cursor");
                var put=new InventoryCreativeEvent(own,InventoryType.SlotType.ARMOR,6,b(target));ok(creative.handlePersonal(put,p,own)&&!put.isCancelled()&&ItemStack.matches(n(lower[38]),target)&&n(mouse[0]).isEmpty(),"raw 6 creative armor drop from authentic cursor");
                var take=new InventoryCreativeEvent(own,InventoryType.SlotType.ARMOR,6,b(ItemStack.EMPTY));ok(creative.handlePersonal(take,p,own)&&!take.isCancelled()&&n(lower[38]).isEmpty()&&ItemStack.matches(n(mouse[0]),target),"raw 6 creative take onto cursor");
                var pack=new InventoryCreativeEvent(own,InventoryType.SlotType.QUICKBAR,43,b(target));ok(creative.handlePersonal(pack,p,own)&&!pack.isCancelled()&&n(mouse[0]).isEmpty()&&ItemStack.matches(n(lower[7]),target),"return authentic item once");lower[7]=null;}}else{mouse[0]=b(bag);var place=new InventoryClickEvent(own,InventoryType.SlotType.ARMOR,6,ClickType.LEFT,InventoryAction.PLACE_ALL);manual.clickPersonal(place,p);ok(place.isCancelled()&&ItemStack.matches(n(lower[38]),bag)&&n(mouse[0]).isEmpty(),"real survival raw 6 left click moves owned bag from cursor");
                var take=new InventoryClickEvent(own,InventoryType.SlotType.ARMOR,6,ClickType.LEFT,InventoryAction.PICKUP_ALL);manual.clickPersonal(take,p);ok(take.isCancelled()&&n(lower[38]).isEmpty()&&ItemStack.matches(n(mouse[0]),bag),"real survival chest click takes bag onto mouse");
                var d=new InventoryDragEvent(own,b(ItemStack.EMPTY),b(bag),false,Map.of(6,b(bag)));manual.dragPersonal(d,p);ok(!d.isCancelled(),"single normal chest-slot distribution delegated to native after validation");lower[38]=b(chest);manual.dragPersonal(d,p);ok(d.isCancelled()&&ItemStack.matches(n(lower[38]),chest),"no replace of occupied chest");lower[38]=null;mouse[0]=b(fused);var fr=new InventoryClickEvent(own,InventoryType.SlotType.ARMOR,6,ClickType.LEFT,InventoryAction.PLACE_ALL);manual.clickPersonal(fr,p);protection.click(fr);ok(!fr.isCancelled()&&own.getSlotType(6)==InventoryType.SlotType.ARMOR,"genuine fused armor uses same ordinary survival native slot");mouse[0]=b(ItemStack.EMPTY);}
            for(int index:new int[]{1,2,3})for(boolean post:new boolean[]{false,true}){
                var stacks=new ItemStack[43];Arrays.fill(stacks,ItemStack.EMPTY);stacks[0]=fused.copy();stacks[38]=chest.copy();
                var port=new FusionEquip.Slots(){int writes=0;public int size(){return 43;}public int hand(){return 0;}
                    public ItemStack get(int at){return stacks[at];}public boolean ready(){return true;}
                    public void put(int at,ItemStack next){boolean fail=++writes==index;if(fail&&!post)throw new IllegalStateException("before");
                        stacks[at]=next.copy();if(fail)throw new IllegalStateException("after");}};
                ok(equipper.move(owner,port,fused,chest)==FusionEquip.Result.DENIED&&ItemStack.matches(stacks[0],fused)&&ItemStack.matches(stacks[38],chest),"transient rejected equip restores both real slots");
            }
        }
        var out=new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8);out.println("FUSION_EVENT_CHECKS_OK "+checks);
    }
}
