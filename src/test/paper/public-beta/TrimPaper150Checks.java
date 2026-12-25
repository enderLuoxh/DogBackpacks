package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.BiFunction;
import java.util.logging.Logger;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.inventory.CraftItemFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;

/** Offline verifier using actual Paper item components and the real held dispatcher, never a server. */
public final class TrimPaper150Checks {
    static final UUID OWNER=new UUID(0,1);
    static int assertions;
    static void check(boolean valid,String details){
        if(!valid) throw new AssertionError(details);
        ++assertions;
    }
    static ItemStack payload(char marker,int bytes){
        var item=new ItemStack(Items.PAPER);
        var tag=new CompoundTag(); tag.putString("offline_fixture",String.valueOf(marker).repeat(bytes));
        item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        return item;
    }
    static ItemStack bag(){return NmsMenuData.create(MenuRules.Tier.LEATHER,OWNER,UUID.randomUUID());}
    static ItemStack oversizedRoot(){
        var root=bag(); var slots=new ArrayList<>(NmsMenuData.read(root).slots());
        for(int i=0;i<8;i++)slots.set(i,payload((char)('a'+i),9200));
        return NmsMenuData.reencode(root,1,slots);
    }
    record Storage(List<ItemStack> slots) implements BackpackEngine.Storage {
        public int heldSlot(){return 0;}
        public ItemStack get(int i){return slots.get(i);}
        public void set(int i,ItemStack next){slots.set(i,next);}
    }
    static Storage storage(ItemStack root, ItemStack extra){
        var slots=new ArrayList<>(Collections.nCopies(36,ItemStack.EMPTY));
        slots.set(0,root);slots.set(27,extra);
        return new Storage(slots);
    }
    static void budgets(BackpackNbt codec,BackpackEngine engine,boolean baseline) {
        var shulker=new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(payload('s',9000))));
        check(codec.measureItem(shulker,Integer.MAX_VALUE)>8192,"fixture must hit old single-item budget");
        check(!engine.acceptable(shulker),"open ignores the shulker, but does not make nested storage insertable");
        var root=bag();
        var real=storage(root,shulker);
        var attempt=engine.open(OWNER,real);
        if(baseline) {
            check(!attempt.ok() && attempt.refusal()==BackpackEngine.Refusal.BUDGET,
                    "exact baseline reproduces unrelated shulker false refusal: "+attempt);
        } else {
            check(attempt.ok(),"unrelated genuine shulker no longer blocks open: "+attempt.detail());
            check(engine.snapshot(attempt.session(),real)!=null,"existing session also tolerates unrelated item");
            engine.close(attempt.session());
        }
        check(ItemStack.matches(real.get(0),root)&&ItemStack.matches(real.get(27),shulker),"opening does not touch inventory");
        var duplicate=engine.open(OWNER,storage(root,root.copy()));
        check(!duplicate.ok()&&duplicate.refusal()==BackpackEngine.Refusal.INVALID_ITEM,"duplicated canonical root refused");
        var heavy=oversizedRoot();
        check(codec.measureItem(heavy,Integer.MAX_VALUE)>65536,"oversize root fixture");
        var denied=engine.open(OWNER,storage(heavy,ItemStack.EMPTY));
        check(!denied.ok()&&denied.refusal()==BackpackEngine.Refusal.BUDGET,"actual target root ceiling retained");
        if(!baseline) {
            var large=payload('x',14000);
            var move=storage(bag(),large);
            var opened=engine.open(OWNER,move);
            check(opened.ok()&&engine.acceptable(large),"legitimate large non-container item accepted");
            var paid=engine.submit(opened.session(),move,0,new MenuRules.Request(MenuRules.Action.DEPOSIT,27,false,MenuRules.Filter.ALL,""));
            check(paid.ok()&&move.get(27).isEmpty(),"exact service commits large valid item once");
            check(ItemStack.matches(NmsMenuData.read(move.get(0)).slots().get(0),large),"written item components conserved");
            engine.close(opened.session());
        }
    }

    static <T>T seam(Class<T> type,BiFunction<String,Object[],Object> callback){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(self,m,args)->{
            if(m.getName().equals("equals"))return self==args[0];
            if(m.getName().equals("hashCode"))return System.identityHashCode(self);
            var value=callback.apply(m.getName(),args);
            if(value!=null)return value;
            if(m.getReturnType()==boolean.class)return false;
            if(m.getReturnType()==int.class)return 0;
            if(m.getReturnType()==long.class)return 0L;
            if(m.getReturnType()==float.class)return 0f;
            if(m.getReturnType()==double.class)return 0d;
            return null;
        }));
    }
    static org.bukkit.inventory.ItemStack b(ItemStack item) {
        return item.isEmpty()?new org.bukkit.inventory.ItemStack(Material.AIR):CraftItemStack.asBukkitCopy(item);
    }
    static ItemStack n(org.bukkit.inventory.ItemStack item){return CraftItemStack.asNMSCopy(item);}
    static Inventory menu(InventoryHolder holder,int size){
        var boxes=new org.bukkit.inventory.ItemStack[size];
        return seam(Inventory.class,(key,args)->switch(key){
            case "getHolder"->holder; case "getSize"->size; case "getItem"->boxes[(int)args[0]];
            case "setItem"->{boxes[(int)args[0]]=(org.bukkit.inventory.ItemStack)args[1];yield null;}
            default->null;
        });
    }
    static final class Actor {
        final org.bukkit.inventory.ItemStack[] slots=new org.bukkit.inventory.ItemStack[43];
        GameMode mode=GameMode.SURVIVAL;
        int selected,equipEvents,syncs,hopperEvents;
        boolean hopperCancel,hopperRetarget;
        boolean permission=true,sneak,reject,shift;
        final PlayerInventory inv=seam(PlayerInventory.class,(key,args)->switch(key){
            case "getSize"->slots.length; case "getHeldItemSlot"->selected;
            case "getItem"->slots[(int)args[0]]; case "getItemInMainHand"->slots[selected];
            case "getItemInOffHand"->slots[40]; case "getChestplate"->slots[38];
            case "setItem"->{slots[(int)args[0]]=(org.bukkit.inventory.ItemStack)args[1];yield null;}
            default->null;
        });
        final Player player;
        final Plugin plugin;
        final List<Runnable> nextTick=new ArrayList<>();
        int nativeWorkbenchOpens;
        org.bukkit.inventory.ItemStack cursor=b(ItemStack.EMPTY);
        CraftingInventory station;
        final BackpackService service;
        InventoryView current;
        Actor(BackpackNbt codec,BackpackEngine engine) {
            var dispatcher=seam(PluginManager.class,(key,a)->{
                if (key.equals("callEvent")&&a[0] instanceof FusionEquip.ScreenGate gate) {
                    equipEvents++;
                    if(reject)gate.setCancelled(true);
                    if(shift)selected=1;
                }
                if (key.equals("callEvent")&&a[0] instanceof InventoryMoveItemEvent transfer) {
                    hopperEvents++;
                    if(hopperCancel)transfer.setCancelled(true);
                    if(hopperRetarget)transfer.setItem(b(new ItemStack(Items.DIAMOND)));
                }
                return null;
            });
            Bukkit.setServer(seam(Server.class,(key,a)->switch(key){
                case "getLogger"->Logger.getLogger("BackpackOffline");
                case "getPluginManager"->dispatcher;
                case "getItemFactory"->CraftItemFactory.instance();
                case "getScheduler"->seam(BukkitScheduler.class,(method,args)->{
                    if(method.equals("runTask")&&args[1] instanceof Runnable task)nextTick.add(task);
                    return null;
                });
                case "isPrimaryThread"->true;
                case "createInventory"->menu((InventoryHolder)a[0],(int)a[1]);
                case "getVersion","getName","getBukkitVersion","getMinecraftVersion"->"Offline";
                default->null;
            }));
            plugin=seam(Plugin.class,(key,a)->switch(key){
                case "namespace","getName"->"dogbackpacksintegration";case "isEnabled"->true;default->null;
            });
            service=new BackpackService(plugin,engine,new MenuRules<>(NmsMenuData.items(i->false,(i,t)->false,i->true)));
            service.enableArmorFusion(new ArmorFusion(codec));
            player=seam(Player.class,(key,a)->switch(key){
                case "getUniqueId"->OWNER;case "getInventory"->inv;case "getOpenInventory"->current;
                case "getGameMode"->mode;case "isOnline"->true;case "isSneaking"->sneak;
                case "getItemOnCursor"->cursor;case "hasPermission"->permission;
                case "openInventory"->{current=view((Inventory)a[0]);yield current;}
                case "closeInventory"->{close();yield null;}
                case "getLocation"->new Location(null,0,64,0);
                case "openWorkbench"->{
                    check(Boolean.TRUE.equals(a[1]),"workbench can open without a physical block");
                    check(station!=null,"workbench gets native fixture");
                    nativeWorkbenchOpens++;
                    close();
                    current=view(station);
                    yield current;
                }
                case "updateInventory"->{syncs++;yield null;}
                default->null;
            });
            current=view(null);
        }
        InventoryView view(Inventory top) {
            return seam(InventoryView.class,(key,args)->switch(key){
                case "getPlayer"->player;case "getTopInventory"->top;case "getBottomInventory"->inv;
                case "getCursor"->cursor;
                case "getType"->top instanceof CraftingInventory?InventoryType.WORKBENCH:top!=null?InventoryType.CHEST:
                        mode==GameMode.CREATIVE?InventoryType.CREATIVE:InventoryType.CRAFTING;
                case "getInventory"->(int)args[0]<0?null:(top!=null&&(int)args[0]<top.getSize())?top:inv;
                case "getItem"->top!=null&&(int)args[0]<top.getSize()?top.getItem((int)args[0]):null;
                case "countSlots"->(top!=null?top.getSize():5)+36;
                default->null;
            });
        }
        void close(){
            if(current.getTopInventory()!=null)service.onInventoryClose(new InventoryCloseEvent(current));
            current=view(null);
        }
        void load(ItemStack hand,ItemStack chest,ItemStack head,ItemStack off) {
            close();Arrays.fill(slots,null);selected=0;permission=true;reject=false;shift=false;cursor=b(ItemStack.EMPTY);nextTick.clear();
            slots[0]=b(hand);slots[38]=b(chest);slots[39]=b(head);slots[40]=b(off);
        }
        void click(Action action,EquipmentSlot hand,ItemStack expected,boolean denied) {
            var block=action==Action.RIGHT_CLICK_BLOCK?seam(Block.class,(m,a)->m.equals("getType")?Material.STONE:null):null;
            var event=new PlayerInteractEvent(player,action,b(expected),block,block==null?BlockFace.SELF:BlockFace.UP,hand);
            event.setUseItemInHand(denied?Event.Result.DENY:Event.Result.DEFAULT);
            service.onPlayerInteract(event);
        }
        boolean open(){return service.hasOpenMenu(OWNER);}
    }

    static void gestures(Actor p,boolean baseline) {
        for(var mode:List.of(GameMode.SURVIVAL,GameMode.CREATIVE)){
            p.mode=mode;
            var bag=bag(); var helmet=new ItemStack(Items.IRON_HELMET); var off=new ItemStack(Items.SHIELD);
            p.load(bag,ItemStack.EMPTY,helmet,off);
            p.sneak=false; p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,bag,false);
            check(p.open()&&ItemStack.matches(n(p.slots[0]),bag)&&n(p.slots[38]).isEmpty(),"standing air still opens, does not wear in "+mode);
            p.close();
            p.sneak=true; p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,bag,false);
            if(baseline){
                check(p.open()&&ItemStack.matches(n(p.slots[0]),bag)&&n(p.slots[38]).isEmpty(),"exact baseline has no direct wear");
                continue;
            }
            check(!p.open()&&n(p.slots[0]).isEmpty(),"crouch-air wears, never opens UI in "+mode);
            var chest=n(p.slots[38]); var equipped=chest.get(DataComponents.EQUIPPABLE);
            check(equipped!=null&&equipped.slot()==net.minecraft.world.entity.EquipmentSlot.CHEST,"only chest equip component");
            check(NmsMenuData.read(chest).instance().equals(NmsMenuData.read(bag).instance()),"same real bag instance moved");
            check(ItemStack.matches(n(p.slots[39]),helmet)&&ItemStack.matches(n(p.slots[40]),off),"head and offhand unchanged");
            p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,bag,false);
            check(n(p.slots[0]).isEmpty()&&ItemStack.matches(n(p.slots[38]),chest),"replayed hand notice cannot copy bag");
            p.load(bag,new ItemStack(Items.IRON_CHESTPLATE),helmet,off);
            p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,bag,false);
            check(!p.open()&&n(p.slots[38]).is(Items.IRON_CHESTPLATE)&&ItemStack.matches(n(p.slots[0]),bag),"occupied chest stays occupied");
            p.load(bag,ItemStack.EMPTY,helmet,off);
            p.reject=true; p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,bag,false);
            check(!p.open()&&n(p.slots[38]).isEmpty()&&ItemStack.matches(n(p.slots[0]),bag),"equipment listener may deny");
            p.load(bag,ItemStack.EMPTY,helmet,off);
            p.shift=true; p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,bag,false);
            check(!p.open()&&n(p.slots[38]).isEmpty()&&ItemStack.matches(n(p.slots[0]),bag),"listener changing hand invalidates move");
            p.load(bag,ItemStack.EMPTY,helmet,off);
            p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,bag,true);
            check(!p.open()&&n(p.slots[38]).isEmpty()&&ItemStack.matches(n(p.slots[0]),bag),"cancelled use leaves state");
            p.click(Action.RIGHT_CLICK_BLOCK,EquipmentSlot.HAND,bag,false);
            check(n(p.slots[38]).isEmpty()&&ItemStack.matches(n(p.slots[0]),bag),"crouch-block never enters wear handler");
            p.load(ItemStack.EMPTY,ItemStack.EMPTY,helmet,bag);
            p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.OFF_HAND,bag,false);
            check(n(p.slots[38]).isEmpty()&&ItemStack.matches(n(p.slots[40]),bag),"offhand is never moved via main-hand gesture");
        }
    }

    static void craftedWithUnrelatedShulker(Actor p,BackpackEngine engine,boolean baseline) {
        p.mode=GameMode.SURVIVAL;p.sneak=false;
        var route=BackpackRecipes.Route.BASE;
        var grid=Arrays.stream(route.rows).flatMapToInt(String::chars)
            .mapToObj(c->c==' '?ItemStack.EMPTY:new ItemStack(route.ingredient((char)c))).toList();
        var crafted=BackpackRecipes.prepare(engine,route,OWNER,grid,UUID.randomUUID());
        check(NmsMenuData.mightBeBackpack(crafted),"native starter recipe generates a real backpack");
        var unrelated=new ItemStack(Items.DYED_SHULKER_BOX.blue());
        unrelated.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(payload('w',9900))));
        for (var actual:List.of(crafted,bag())) {
            p.load(actual,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY);
            p.slots[27]=b(unrelated);
            p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,actual,false);
            check(p.open()!=baseline,"crafted or command-generated bag opens through right-click despite unrelated shulker only in candidate");
            check(ItemStack.matches(n(p.slots[27]),unrelated)&&ItemStack.matches(n(p.slots[0]),actual),
                "shulker and source untouched across held dispatch");
            p.close();
        }
    }

    static void armorDestinations(Actor p,BackpackNbt codec,boolean baseline) {
        p.mode=GameMode.SURVIVAL;
        var bag=NmsMenuData.dress(bag(),MenuRules.Tier.LEATHER);
        var helmet=new ItemStack(Items.IRON_HELMET);
        p.load(bag,ItemStack.EMPTY,helmet,bag);
        var view=new org.bukkit.craftbukkit.inventory.CraftAbstractInventoryView() {
            final Inventory top=menu(null,5);
            public Inventory getTopInventory(){return top;}
            public Inventory getBottomInventory(){return p.inv;}
            public org.bukkit.entity.HumanEntity getPlayer(){return p.player;}
            public InventoryType getType(){return InventoryType.CRAFTING;}
            public String getTitle(){return "personal";}
            public String getOriginalTitle(){return "personal";}
            public void setTitle(String ignored){}
            public org.bukkit.inventory.MenuType getMenuType(){return null;}
        };
        var protection=new FusionProtection(p.plugin,new ArmorFusion(codec));
        p.current=view;
        p.cursor=b(bag);
        for(int raw:List.of(5,6,7,8,45)) {
            var click=new InventoryClickEvent(view,view.getSlotType(raw),raw,ClickType.LEFT,InventoryAction.SWAP_WITH_CURSOR);
            protection.click(click);
            check(click.isCancelled()==(!baseline&&List.of(5,7,8).contains(raw)),
                "only illegal destination blocked; separate offhand holding allowed, raw "+raw);
        }
        p.cursor=b(ItemStack.EMPTY);
        var number=new InventoryClickEvent(view,view.getSlotType(5),5,ClickType.NUMBER_KEY,InventoryAction.HOTBAR_SWAP,0);
        var swapOff=new InventoryClickEvent(view,view.getSlotType(5),5,ClickType.SWAP_OFFHAND,InventoryAction.HOTBAR_SWAP);
        protection.click(number);protection.click(swapOff);
        check(number.isCancelled()==!baseline&&swapOff.isCancelled()==!baseline,"hotbar key and offhand key use real incoming stack");
        var drag=new InventoryDragEvent(view,b(ItemStack.EMPTY),b(bag),false,Map.of(5,b(bag)));
        protection.drag(drag);
        check(drag.isCancelled()==!baseline,"armor drag guarded from actual slot image");
        check(ItemStack.matches(n(p.slots[39]),helmet),"no existing armor is destroyed or extracted");
        p.cursor=b(helmet);
        var vanilla=new InventoryClickEvent(view,view.getSlotType(5),5,ClickType.RIGHT,InventoryAction.SWAP_WITH_CURSOR);
        protection.click(vanilla);
        check(!vanilla.isCancelled(),"ordinary vanilla helmet equip still allowed");
        p.current=p.view(null);
    }

    static void portableWorkbench(Actor p,BackpackNbt codec,BackpackEngine engine,boolean baseline) {
        p.mode=GameMode.SURVIVAL;p.sneak=false;
        var sessionBag=bag();var ingredient=bag();
        p.load(sessionBag,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY);
        p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,sessionBag,false);
        check(p.open(),"open the actual backpack UI");
        var initialView=p.current;
        p.service.onInventoryClick(new InventoryClickEvent(initialView,InventoryType.SlotType.CONTAINER,53,
            ClickType.LEFT,InventoryAction.PICKUP_ALL));
        check(p.nextTick.size()==1,"real Settings button queues one job");
        p.nextTick.removeFirst().run();
        var settings=p.current.getTopInventory().getItem(24);
        if (baseline) {
            check(settings==null||settings.isEmpty(),"baseline has no portable workbench in backpack settings");
            p.close();return;
        }
        check(settings!=null&&settings.getType()==Material.CRAFTING_TABLE,"actual settings slot paints native workbench shortcut");
        // Build a normal 3x3 view fixture; stock paper placeholder can only become a signed union through official FusionRecipes.
        var recipe=new ShapelessRecipe(new NamespacedKey("dogbackpacksintegration","fuse_leather"),
            b(new ItemStack(Items.PAPER)));
        org.bukkit.inventory.ItemStack[] grid=new org.bukkit.inventory.ItemStack[9];
        Arrays.fill(grid,b(ItemStack.EMPTY));
        grid[2]=b(ingredient);grid[7]=b(new ItemStack(Items.LEATHER_CHESTPLATE));
        var result=new org.bukkit.inventory.ItemStack[]{b(new ItemStack(Items.PAPER))};
        p.station=seam(CraftingInventory.class,(key,args)->switch(key){
            case "getType"->InventoryType.WORKBENCH;case "getSize"->10;
            case "getMatrix"->grid;case "getRecipe"->recipe;
            case "getResult","getItem"->result[0];case "setResult"->{result[0]=(org.bukkit.inventory.ItemStack)args[0];yield null;}
            default->null;
        });
        p.service.onInventoryClick(new InventoryClickEvent(p.current,InventoryType.SlotType.CONTAINER,24,
            ClickType.LEFT,InventoryAction.PICKUP_ALL));
        check(p.nextTick.size()==1&&p.nativeWorkbenchOpens==0,"workbench is queued after click");
        p.nextTick.removeFirst().run();
        check(p.nativeWorkbenchOpens==1&&p.current.getType()==InventoryType.WORKBENCH&&!p.open(),
            "native workbench replaces backpack and releases old session");
        var handler=new FusionRecipes(p.plugin,engine,new ArmorFusion(codec));
        handler.prepare(new PrepareItemCraftEvent(p.station,p.current,false));
        check(ArmorFusion.isFused(n(result[0])),"same official fusion handler produces signed armor in 3x3 view");
        var collect=new CraftItemEvent(recipe,p.current,InventoryType.SlotType.RESULT,0,ClickType.LEFT,InventoryAction.PICKUP_ALL);
        handler.craft(collect);
        check(!collect.isCancelled(),"matching native workbench craft uses ordinary vanilla consumption");
        check(ItemStack.matches(n(p.slots[0]),sessionBag),"opening workbench does not consume source backpack");
        p.close();
        p.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,sessionBag,false);
        p.service.onInventoryClick(new InventoryClickEvent(p.current,InventoryType.SlotType.CONTAINER,53,
            ClickType.LEFT,InventoryAction.PICKUP_ALL));
        p.nextTick.removeFirst().run();
        p.service.onInventoryClick(new InventoryClickEvent(p.current,InventoryType.SlotType.CONTAINER,24,
            ClickType.LEFT,InventoryAction.PICKUP_ALL));
        check(p.nextTick.size()==1,"second native shortcut queued");
        p.close();
        p.nextTick.removeFirst().run();
        check(p.nativeWorkbenchOpens==1&&!p.open(),"close before workbench tick prevents stale reopen");
    }

    static void equipmentIdentity(Actor actor) {
        actor.mode=GameMode.SURVIVAL;
        actor.sneak=false;
        var primary=bag();var offhand=bag();var worn=NmsMenuData.dress(bag(),MenuRules.Tier.LEATHER);
        var helmet=new ItemStack(Items.IRON_HELMET);
        actor.load(primary,worn,helmet,offhand);
        var playerView=new org.bukkit.craftbukkit.inventory.CraftAbstractInventoryView() {
            public Inventory getTopInventory(){return menu(null,5);}
            public Inventory getBottomInventory(){return actor.inv;}
            public org.bukkit.entity.HumanEntity getPlayer(){return actor.player;}
            public InventoryType getType(){return InventoryType.CRAFTING;}
            public String getTitle(){return "fixture";}
            public String getOriginalTitle(){return "fixture";}
            public void setTitle(String ignored){}
            public org.bukkit.inventory.MenuType getMenuType(){return null;}
        };
        check(playerView.convertSlot(5)==39&&playerView.convertSlot(6)==38
                &&playerView.convertSlot(36)==0&&playerView.convertSlot(45)==40,
                "Paper raw helmet/chest/main/offhand locations are distinct");
        var simultaneously=List.of(n(actor.slots[0]),n(actor.slots[38]),n(actor.slots[40]));
        check(simultaneously.stream().map(i->NmsMenuData.read(i).instance()).distinct().count()==3,
                "legitimate simultaneous bags have three distinct instances");
        check(Objects.equals(primary.get(DataComponents.ITEM_MODEL),offhand.get(DataComponents.ITEM_MODEL)),
                "two distinct ordinary bags can have exactly the same visual-model key");
        actor.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,primary,false);
        check(actor.open()&&ItemStack.matches(n(actor.slots[0]),primary)&&ItemStack.matches(n(actor.slots[38]),worn)
                &&ItemStack.matches(n(actor.slots[39]),helmet)&&ItemStack.matches(n(actor.slots[40]),offhand),
                "opening one of two visually identical hand bags never copies it to armor");
        actor.load(primary,worn,helmet,primary.copy());
        actor.click(Action.RIGHT_CLICK_AIR,EquipmentSlot.HAND,primary,false);
        check(!actor.open(),"similar appearance valid, actual same instance twice refused");
        check(ItemStack.matches(n(actor.slots[39]),helmet),"diagnostic never alters helmet");
    }

    static Block blockAt(Location location) {
        return seam(Block.class,(key,a)->switch(key){
            case "getWorld"->location.getWorld();case "getX"->location.getBlockX();
            case "getY"->location.getBlockY();case "getZ"->location.getBlockZ();default->null;
        });
    }
    static Inventory at(Location location){return seam(Inventory.class,(key,a)->key.equals("getLocation")?location.clone():null);}
    static void hoppers(Actor actor) {
        var w=seam(World.class,(m,a)->null);
        var from=new Location(w,2,64,2);var to=new Location(w,2,63,2);
        var stone=new ItemStack(Items.STONE,1);
        var source=blockAt(from);var dest=blockAt(to);
        check(GroundHopper65Native.permitsMove(new InventoryMoveItemEvent(at(from),b(stone),at(to),true),source,dest,stone),
                "truthful same-chunk source and destination passed to protection listeners");
        actor.hopperCancel=true;
        check(!GroundHopper65Native.permitsMove(new InventoryMoveItemEvent(at(to),b(stone),at(from),false),dest,source,stone),
                "native protection cancellation respected in reverse direction");
        actor.hopperCancel=false;actor.hopperRetarget=true;
        check(!GroundHopper65Native.permitsMove(new InventoryMoveItemEvent(at(from),b(stone),at(to),true),source,dest,stone),
                "substituted item is not paid from stale hopper plan");
        int before=actor.hopperEvents;
        check(!GroundHopper65Native.permitsMove(new InventoryMoveItemEvent(at(from),b(stone),at(from),true),source,dest,stone)
                &&actor.hopperEvents==before,"mismatched location cannot stand in for actual destination");

        UUID world=new UUID(0,2);
        var hopper=new GroundHopper65Core.Endpoint(world,new BlockPos(2,64,2));
        var below=new GroundHopper65Core.Endpoint(world,new BlockPos(2,63,2));
        var above=new GroundHopper65Core.Endpoint(world,new BlockPos(2,65,2));
        var push=GroundHopper65Core.route(hopper,below,GroundHopper65Core.Flow.IN,Direction.DOWN);
        var pull=GroundHopper65Core.route(hopper,above,GroundHopper65Core.Flow.OUT,Direction.DOWN);
        var signals=new java.util.LinkedHashMap<GroundHopper65Core.Route,String>();
        check(GroundHopper65Native.offerRoute(signals,push,"in") &&
                !GroundHopper65Native.offerRoute(signals,push,"duplicate") &&
                GroundHopper65Native.offerRoute(signals,pull,"out") &&
                List.copyOf(signals.values()).equals(List.of("in","out")),
                "same hopper retains distinct native routes and coalesces duplicate route");
        check(GroundHopper65Core.failedVanillaWindow(1,true,true,1,1,8) &&
                !GroundHopper65Core.failedVanillaWindow(1,true,true,8,1,8) &&
                !GroundHopper65Core.failedVanillaWindow(1,true,false,1,1,8),
                "competing signal can run only with intact snapshot and failed vanilla cooldown");
        var edge=new GroundHopper65Core.Endpoint(world,new BlockPos(15,64,2));
        var cross=new GroundHopper65Core.Endpoint(world,new BlockPos(16,64,2));
        check(push!=null&&pull!=null&&GroundHopper65Core.route(edge,cross,GroundHopper65Core.Flow.IN,Direction.EAST)==null,
                "native routing works in both local directions and rejects cross-chunk payments");
        var items=new ArrayList<>(Collections.nCopies(5,ItemStack.EMPTY));items.set(0,stone.copyWithCount(32));
        var bag=bag();
        var plan=GroundHopper65Core.plan(push,bag,items,1,99,slot->true,item->true).orElseThrow();
        check(plan.afterHopper().get(0).getCount()==31&&NmsMenuData.read(plan.afterRoot()).slots().get(0).getCount()==1,
                "one item conserved entering backpack");
        var back=GroundHopper65Core.plan(pull,plan.afterRoot(),plan.afterHopper(),1,99,slot->true,item->true).orElseThrow();
        check(back.afterHopper().get(0).getCount()==32&&NmsMenuData.read(back.afterRoot()).slots().get(0).isEmpty(),
                "one item conserved returning to hopper");
        check(GroundHopper65Core.plan(push,bag,items,1,99,slot->false,item->true).isEmpty(),"native prepare slot veto respected");

        class Port implements GroundHopper65Core.Port {
            byte[] data={1}; List<ItemStack> slots=items; boolean fail,ready=true; int sharedSaves;
            public boolean jointLease(){return ready;}
            public byte[] root(){return data;}
            public List<ItemStack> hopper(){return slots;}
            public void applyHopper(List<ItemStack> target){slots=target;}
            public void applyRoot(byte[] target){if(fail){fail=false;throw new IllegalStateException("fixture");}data=target;}
            public void markSharedChunk(){++sharedSaves;}
        }
        var port=new Port();port.fail=true;
        check(GroundHopper65Core.commit(port,plan,new byte[]{1},new byte[]{2})==GroundHopper65Core.Commit.RESTORED
                &&port.slots.get(0).getCount()==32&&Arrays.equals(port.data,new byte[]{1}),"one failed write rolls both sides back");
        port.ready=false;
        check(GroundHopper65Core.commit(port,plan,new byte[]{1},new byte[]{2})==GroundHopper65Core.Commit.STALE
                &&port.slots.get(0).getCount()==32,"stale lease cannot move items");
        port.ready=true;
        check(GroundHopper65Core.commit(port,plan,new byte[]{1},new byte[]{2})==GroundHopper65Core.Commit.MOVED
                &&port.slots.get(0).getCount()==31&&Arrays.equals(port.data,new byte[]{2}),"both sides read back before shared save");
        check(port.sharedSaves==2,"only successful/verified rollback marks the common chunk");
    }

    interface SyntheticHatPlugin extends Plugin,TabExecutor {}
    static PluginCommand pluginCommand(Plugin owner,String name) throws Exception {
        var ct=PluginCommand.class.getDeclaredConstructor(String.class,Plugin.class);
        ct.setAccessible(true);
        return ct.newInstance(name,owner);
    }
    static void essentialsHat(Actor actor,ArmorFusion codec) throws Exception {
        var bag=bag();
        var dressed=NmsMenuData.dress(bag,MenuRules.Tier.LEATHER);
        var raw=new net.minecraft.world.entity.EntityEquipment();
        raw.set(net.minecraft.world.entity.EquipmentSlot.HEAD,dressed);
        check(raw.get(net.minecraft.world.entity.EquipmentSlot.HEAD)==dressed
                &&dressed.get(DataComponents.EQUIPPABLE).slot()==net.minecraft.world.entity.EquipmentSlot.CHEST,
            "server direct setter genuinely permits an independent head copy even with CHEST equip component");
        var routes=new HashMap<String,Command>();var calls=new ArrayList<String>();
        var registry=seam(CommandMap.class,(m,a)->switch(m){
            case "getKnownCommands"->routes;
            case "getCommand"->routes.get(a[0]);
            default->null;
        });
        var current=new String[]{EssentialsHat151.VERSION};
        var available=seam(PluginMeta.class,(m,a)->m.equals("getVersion")?current[0]:null);
        var owner=seam(SyntheticHatPlugin.class,(m,a)->switch(m){
            case "getName"->"Essentials";case "isEnabled"->true;case "getPluginMeta"->available;
            case "onCommand"->{calls.add((String)a[2]);yield true;}
            case "onTabComplete"->List.of("remove");default->null;
        });
        var foreign=seam(SyntheticHatPlugin.class,(m,a)->switch(m){
            case "getName"->"OtherHats";case "isEnabled"->true;
            case "onCommand"->{calls.add("foreign");yield true;}default->null;
        });
        var command=pluginCommand(owner,"hat");
        var other=pluginCommand(foreign,"hat");
        routes.put("essentials:hat",other);
        check(EssentialsHat151.Guard.attach(registry,owner)==null&&other.getExecutor()==foreign,"foreign namespace binding not touched");
        routes.put("essentials:hat",command);
        current[0]="other-version";
        check(EssentialsHat151.Guard.attach(registry,owner)==null&&command.getExecutor()==owner,"changed Essentials contract not assumed");
        current[0]=EssentialsHat151.VERSION;
        for(var label:List.of("hat","ehat","head","ehead","essentials:ehat","essentials:head","essentials:ehead"))routes.put(label,command);
        var guard=EssentialsHat151.Guard.attach(registry,owner);
        check(guard!=null&&command.getExecutor()==guard&&other.getExecutor()==foreign,"only exact Essentials-owned PluginCommand bound");
        check(EssentialsHat151.Guard.attach(registry,owner)==null,"never recursively wraps any executor");
        actor.load(bag,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY);
        for(var label:routes.keySet()){
            check(command.execute(actor.player,label,new String[]{}),"real Bukkit dispatch handled for "+label);
            check(calls.isEmpty(),"Essentials direct-head delegate untouched for held backpack");
        }
        var wrapped=codec.combine(new ItemStack(Items.LEATHER_CHESTPLATE),bag());
        actor.slots[0]=b(wrapped);
        command.execute(actor.player,"essentials:hat",new String[]{"wear"});
        check(calls.isEmpty(),"fused armor cannot be redirected to head");
        actor.slots[0]=b(bag);
        for(var remove:List.of("remove","off","0","rem")) command.execute(actor.player,"hat",new String[]{remove});
        check(calls.size()==4,"leave legacy remove commands unchanged");
        calls.clear();
        actor.load(new ItemStack(Items.LEATHER),ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY);
        command.execute(actor.player,"hat",new String[]{});
        check(calls.equals(List.of("hat")),"ordinary item of same material remains wearable with Essentials");
        check(command.tabComplete(actor.player,"hat",new String[]{""}).equals(List.of("remove")),"original tab completion fallback retained");
        command.setTabCompleter((sender,cmd,label,args)->List.of("explicit"));
        check(command.tabComplete(actor.player,"hat",new String[]{""}).equals(List.of("explicit")),"explicit tab completion untouched");
        calls.clear();actor.slots[0]=b(bag);
        routes.put("otherhats:hat",other);
        command.execute(actor.player,"hat",new String[]{});
        check(calls.equals(List.of("hat")),"do not block Essentials alternate forwarding path");
        command.execute(actor.player,"essentials:hat",new String[]{});
        check(calls.size()==1,"namespaced canonical route still refused");
        routes.remove("otherhats:hat");
        var console=seam(CommandSender.class,(m,a)->null);
        command.execute(console,"hat",new String[]{});
        check(calls.size()==2,"non-player path delegated unchanged");
        check(other.execute(actor.player,"hat",new String[]{})&&calls.getLast().equals("foreign"),"different PluginCommand untouched");
        guard.detach();
        check(command.getExecutor()==owner,"detach restores the previous owned executor");
        var again=EssentialsHat151.Guard.attach(registry,owner);
        check(again!=null,"rebind after normal detach");
        command.setExecutor(foreign);
        again.detach();
        check(command.getExecutor()==foreign,"late external override not overwritten on detach");
    }

    public static void main(String[] args) throws Exception {
    Class.forName("cn.bigblackdog.backpacks.integration.CarriedRuntime",true,TrimPaper150Checks.class.getClassLoader());
        boolean baseline=args.length==1&&args[0].equals("baseline");
        if(Bukkit.getServer()!=null)throw new AssertionError("Do not run inside live Bukkit");
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var world=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(world)
            .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        try (var metadata=BackpackEngine.class.getResourceAsStream("/plugin.yml")) {
            var description=new org.bukkit.plugin.PluginDescriptionFile(metadata);
            var permission=description.getPermissions().stream()
                    .filter(entry->entry.getName().equals("dogbackpacks.integration.range")).findFirst().orElseThrow();
            check(permission.getDefault().getValue(true) && permission.getDefault().getValue(false)!=baseline,
                    "range permission remains available to operators and candidate grants normal players by default");
        }
        var codec=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,world));
        var engine=new BackpackEngine(codec,BackpackEngine.Limits.CONSERVATIVE,i->false,()->true,(i,t)->false);
        budgets(codec,engine,baseline);
        var actor=new Actor(codec,engine);
        if(!baseline) essentialsHat(actor,new ArmorFusion(codec));
        gestures(actor,baseline);
        equipmentIdentity(actor);
        craftedWithUnrelatedShulker(actor,engine,baseline);
        armorDestinations(actor,codec,baseline);
        portableWorkbench(actor,codec,engine,baseline);
        if(!baseline) hoppers(actor);
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, java.nio.charset.StandardCharsets.UTF_8)
            .println("PAPER150_OK baseline="+baseline+" assertions="+assertions);
    }
}
