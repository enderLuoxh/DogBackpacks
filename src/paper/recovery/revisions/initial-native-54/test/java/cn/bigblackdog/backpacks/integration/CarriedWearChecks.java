package cn.bigblackdog.backpacks.integration;

import cn.dogserver.warzone.api.*;
import cn.bigblackdog.backpacks.menu.*;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.io.PrintStream;
import java.lang.reflect.*;
import java.util.*;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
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
import org.bukkit.*;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.inventory.CraftItemFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;

public final class CarriedWearChecks {
    private static final PrintStream OUT=System.out;
    private static final Logger LOG=Logger.getLogger("CarriedWearOffline");
    private static final UUID OWNER=UUID.randomUUID(), ID=UUID.randomUUID();
    private static final Deque<Runnable> NEXT=new ArrayDeque<>();
    private static int passed,mockTick;
    private static Listener sharingListener;
    private static BackpackEngine engine;
    private static final Plugin PLUGIN=proxy(Plugin.class,(p,m,a)->switch(m.getName()){
        case "getName"->"CarriedWearOffline";case "getLogger"->LOG;case "getServer"->Bukkit.getServer();
        case "isEnabled"->true;default->fallback(p,m,a);
    });

    public static void main(String[] args) throws Exception {
        if(Bukkit.getServer()!=null)throw new IllegalStateException("offline only");
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        var lookup=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        engine=new BackpackEngine(new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup)),
                BackpackEngine.Limits.CONSERVATIVE,s->false,()->true,(s,t)->false);
        facade();
        legacy();
        pointer();
        menus();
        gameplay();
        competitive();
        snapshotBudget();
        aggregateBudget();
        OUT.println("CARRIED_WEAR_CHECKS_OK assertions="+passed);
    }
    private static void check(String label,boolean ok){if(!ok)throw new AssertionError(label);passed++;OUT.println("PASS "+label);}
    private static ItemStack bag(UUID id){return NmsMenuData.create(MenuRules.Tier.GOLD,OWNER,id);}
    private static ItemStack legacyBag(UUID id){return NmsMenuData.dress(bag(id),MenuRules.Tier.GOLD);}
    private static org.bukkit.inventory.ItemStack bukkit(ItemStack s){return s.isEmpty()?new org.bukkit.inventory.ItemStack(Material.AIR):CraftItemStack.asBukkitCopy(s);}
    private static List<ItemStack> blank(int n){return new ArrayList<>(Collections.nCopies(n,ItemStack.EMPTY));}

    private static final class Slots implements WearSwap.Slots {
        final List<ItemStack> stack=blank(43);ItemStack cursor=ItemStack.EMPTY;
        int writes; boolean failBeforeCursor,failAfterCursor,failClearingCursor;
        public int hand(){return 0;} public int physicalSize(){return stack.size();}
        public ItemStack get(int i){return stack.get(i);}
        public ItemStack cursor(){return cursor;}
        public void put(int i,ItemStack s){writes++;stack.set(i,s);}
        public void putCursor(ItemStack s){
            writes++;
            if(failBeforeCursor&&!s.isEmpty())throw new IllegalStateException("before cursor");
            if(failClearingCursor&&s.isEmpty())throw new IllegalStateException("cannot clear");
            cursor=s;
            if(failAfterCursor&&!s.isEmpty())throw new IllegalStateException("after cursor");
        }
        public boolean ready(){return true;}
    }
    private static void legacy(){
        var slots=new Slots();
        for(int i=0;i<36;i++)slots.stack.set(i,new ItemStack(Items.STONE,64));
        var old=legacyBag(ID);
        slots.stack.set(38,old);slots.stack.set(39,new ItemStack(Items.DIAMOND_HELMET));
        check("ordinary Java left takes actual chest bag to cursor",ManualWear.route(6,ClickType.LEFT,old,ItemStack.EMPTY,false)==ManualWear.Action.REMOVE_CURSOR);
        check("ordinary second tap shape can take actual chest bag",ManualWear.route(6,ClickType.RIGHT,old,ItemStack.EMPTY,false)==ManualWear.Action.REMOVE_CURSOR);
        check("shift is distinct and stays put at full inventory",ManualWear.route(6,ClickType.SHIFT_LEFT,old,ItemStack.EMPTY,false)==ManualWear.Action.REMOVE
                &&WearSwap.takeToInventory(engine,OWNER,slots,old)==WearSwap.Status.FULL&&slots.writes==0);
        slots.cursor=new ItemStack(Items.EGG);
        check("nonempty cursor neither moves nor overwrites",ManualWear.route(6,ClickType.LEFT,old,slots.cursor,false)==ManualWear.Action.BLOCK
                &&WearSwap.takeToCursor(engine,OWNER,slots,old)==WearSwap.Status.BUSY&&slots.writes==0);
        slots.cursor=ItemStack.EMPTY;slots.stack.set(42,old.copy());
        check("duplicate in Paper extra index 42 refuses",WearSwap.takeToCursor(engine,OWNER,slots,old)==WearSwap.Status.DENIED&&slots.writes==0);
        check("shift also refuses a duplicate extra-slot instance",WearSwap.takeToInventory(engine,OWNER,slots,old)==WearSwap.Status.DENIED&&slots.writes==0);
        slots.stack.set(42,ItemStack.EMPTY);
        var shiftSlots=new Slots();shiftSlots.stack.set(38,old);
        check("shift returns the real item to main inventory before hotbar and does not touch cursor",
                WearSwap.takeToInventory(engine,OWNER,shiftSlots,old)==WearSwap.Status.OK
                &&shiftSlots.get(38).isEmpty()&&shiftSlots.cursor.isEmpty()
                &&ItemStack.matches(shiftSlots.get(9),NmsMenuData.undress(old))&&shiftSlots.get(0).isEmpty());
        check("stale preview is refused",WearSwap.takeToCursor(engine,OWNER,slots,legacyBag(UUID.randomUUID()))==WearSwap.Status.DENIED&&slots.writes==0);
        check("normal click still works with 36 full slots",WearSwap.takeToCursor(engine,OWNER,slots,old)==WearSwap.Status.OK
                &&slots.get(38).isEmpty()&&ItemStack.matches(slots.cursor,NmsMenuData.undress(old))&&slots.writes==2
                &&slots.get(0).getCount()==64&&slots.get(39).is(Items.DIAMOND_HELMET));
        check("replayed click cannot take a second copy",WearSwap.takeToCursor(engine,OWNER,slots,old)!=WearSwap.Status.OK&&slots.writes==2);
        for(boolean after:new boolean[]{false,true}){
            var torn=new Slots();torn.stack.set(38,old);torn.failBeforeCursor=!after;torn.failAfterCursor=after;
            check("proved cursor absence before restoring source, after="+after,WearSwap.takeToCursor(engine,OWNER,torn,old)==WearSwap.Status.UNCHANGED
                    &&torn.cursor.isEmpty()&&ItemStack.matches(torn.get(38),old));
        }
        UUID qid=UUID.randomUUID();var q=legacyBag(qid);
        var torn=new Slots();torn.stack.set(38,q);torn.failAfterCursor=true;torn.failClearingCursor=true;
        check("uncertain cursor removal quarantines without restoring a duplicate source",
                WearSwap.takeToCursor(engine,OWNER,torn,q)==WearSwap.Status.QUARANTINED&&torn.get(38).isEmpty()
                    &&ItemStack.matches(torn.cursor,NmsMenuData.undress(q))&&!engine.permitsPassive(qid));
    }

    private static final class Actor {
        final World world=proxy(World.class,(p,m,a)->m.getName().equals("getUID")?ID:fallback(p,m,a));
        final UUID actorId;
        final List<ItemStack> slots=blank(43);
        final Player player;
        final PlayerInventory lower;
        InventoryView view;
        ItemStack cursor=ItemStack.EMPTY;
        int held,writes; boolean sneaking,mutable; GameMode mode=GameMode.SURVIVAL; BackpackService service;
        Actor(){this(OWNER);}
        Actor(UUID actorId){
            this.actorId=actorId;
            lower=proxy(PlayerInventory.class,(p,m,a)->switch(m.getName()){
                case "getHeldItemSlot"->held;
                case "getItem"->bukkit(slots.get((int)a[0]));
                case "getItemInMainHand"->bukkit(slots.get(held));
                case "getChestplate"->bukkit(slots.get(38));
                case "getStorageContents"->range(0,36);
                case "getArmorContents"->range(36,40);
                case "getExtraContents"->range(40,43);
                case "getSize"->43;
                case "setItem"->{if(!mutable)throw new AssertionError("logical wear must not write inventory");
                    slots.set((int)a[0],CraftItemStack.asNMSCopy((org.bukkit.inventory.ItemStack)a[1]));writes++;yield null;}
                case "setChestplate"->throw new AssertionError("never overwrite armor");
                default->fallback(p,m,a);
            });
            player=proxy(Player.class,(p,m,a)->switch(m.getName()){
                case "getUniqueId"->this.actorId;case "getName"->"CarriedWearTest";
                case "getInventory"->lower;case "getOpenInventory"->view;
                case "getItemOnCursor"->bukkit(cursor);
                case "getGameMode"->mode;case "isSneaking"->sneaking;case "getWorld"->world;
                case "openInventory"->{if(service!=null&&view!=null)service.onInventoryClose(new InventoryCloseEvent(view));
                    attach((Inventory)a[0]);yield view;}
                case "updateInventory"->null;
                case "hasPermission","isOnline"->true;
                case "sendActionBar","sendMessage","closeInventory"->null;
                default->fallback(p,m,a);
            });
        }
        org.bukkit.inventory.ItemStack[] range(int from,int to){return slots.subList(from,to).stream().map(CarriedWearChecks::bukkit)
                .toArray(org.bukkit.inventory.ItemStack[]::new);}
        void attach(Inventory top){
            view=proxy(InventoryView.class,(p,m,a)->switch(m.getName()){
                case "getTopInventory"->top;case "getBottomInventory"->lower;
                case "getPlayer"->player;case "getType"->InventoryType.CHEST;
                case "getCursor"->bukkit(cursor);
                case "setCursor"->{cursor=CraftItemStack.asNMSCopy((org.bukkit.inventory.ItemStack)a[0]);yield null;}
                case "getInventory"->((Integer)a[0])<0?null:((Integer)a[0])<top.getSize()?top:lower;
                case "convertSlot"->a[0] instanceof Integer n?n<54?n:n<81?n-45:n-81:0;
                default->fallback(p,m,a);
            });
        }
    }
    private static void pointer() throws Exception{
        var actor=new Actor();actor.slots.set(0,bag(ID));actor.slots.set(38,new ItemStack(Items.ELYTRA));
        Object[] scope={new Object()};
        var wear=new CarriedWear(engine,(p,durable)->scope[0]);
        check("state allows real bag while wearing elytra",wear.state(actor.player,0,ID)==CarriedWear.State.SELECT);
        actor.slots.set(42,actor.slots.get(0).copy());
        check("duplicate across all real sections cannot bind",wear.select(actor.player,0,ID,0L)==CarriedWear.Result.UNCHANGED);
        actor.slots.set(42,ItemStack.EMPTY);
        check("logical select leaves main slot and elytra unchanged",
                wear.select(actor.player,0,ID,0L)==CarriedWear.Result.WORN&&actor.slots.get(38).is(Items.ELYTRA)
                    &&NmsMenuData.read(actor.slots.get(0)).instance().equals(ID));
        actor.held=1;
        check("switching hotbar selection leaves same carried bag visible",wear.current(actor.player).instance().equals(ID));
        actor.slots.set(1,bag(UUID.randomUUID()));
        check("second bag does not replace old binding",wear.select(actor.player,1,NmsMenuData.read(actor.slots.get(1)).instance(),0L)==CarriedWear.Result.UNCHANGED);
        actor.slots.set(2,actor.slots.get(0));actor.slots.set(0,ItemStack.EMPTY);
        check("no auto-follow into another real slot, chest unaffected",wear.current(actor.player)==null&&actor.slots.get(38).is(Items.ELYTRA));
        actor.slots.set(0,actor.slots.get(2));actor.slots.set(2,ItemStack.EMPTY);actor.held=0;
        check("reinserting bag never resurrects old binding",wear.current(actor.player)==null);
        check("bind again",wear.select(actor.player,0,ID,0L)==CarriedWear.Result.WORN);
        actor.attach(menu(null,54));
        var moved=actor.slots.get(0);
        wear.slot(new PlayerInventorySlotChangeEvent(actor.player,81,bukkit(moved),bukkit(ItemStack.EMPTY)));
        check("Paper raw hotbar maps correctly and event invalidates selection",wear.current(actor.player)==null);
        check("bind for cross-inventory event",wear.select(actor.player,0,ID,0L)==CarriedWear.Result.WORN);
        WearInventoryBoundary.install(PLUGIN,wear);
        var mviListener=(WearInventoryBoundary)sharingListener;
        check("typed inventory-profile listener registered",mviListener!=null);
        mviListener.invalidate(actor.player);
        check("shared MVI listener action clears binding",wear.current(actor.player)==null);
        check("bind for world event",wear.select(actor.player,0,ID,0L)==CarriedWear.Result.WORN);
        wear.world(new PlayerChangedWorldEvent(actor.player,actor.world));
        check("world change clears, no actual state moved",wear.current(actor.player)==null&&actor.slots.get(38).is(Items.ELYTRA));
        check("bind for changing Warzone proof",wear.select(actor.player,0,ID,0L)==CarriedWear.Result.WORN);
        scope[0]=new Object();
        check("changed scope revokes even when physical item unchanged",wear.current(actor.player)==null);
        scope[0]=null;
        check("unknown Warzone scope fails closed",wear.select(actor.player,0,ID,0L)==CarriedWear.Result.UNCHANGED);
        scope[0]=new Object();actor.slots.set(38,legacyBag(UUID.randomUUID()));
        check("legacy chest bag stays intact and prevents double-display selection",wear.state(actor.player,0,ID)==CarriedWear.State.LEGACY
                &&wear.select(actor.player,0,ID,0L)==CarriedWear.Result.UNCHANGED&&NmsMenuData.mightBeBackpack(actor.slots.get(38)));
        wear.close();
    }
    private static void menus(){
        for(var click:List.of(ClickType.LEFT,ClickType.RIGHT)){
            var p=new Actor();p.slots.set(0,bag(ID));p.slots.set(38,new ItemStack(Items.DIAMOND_CHESTPLATE));
            Object scope=new Object();
            var wearable=new CarriedWear(engine,(v,durable)->scope);
            var rules=new MenuRules<ItemStack>(NmsMenuData.items(x->false,(s,t)->false,s->false));
            var backend=new PaperMenuController.Backend(){
                public MenuRules.Snapshot<ItemStack> read(){return NmsMenuData.snapshot(p.slots.subList(0,36),0,OWNER);}
                public PaperMenuController.Outcome submit(long r,MenuRules.Request q){throw new AssertionError("wear is not storage");}
                public PaperMenuController.Outcome cursor(long r,MenuRules.Request q,boolean right,ItemStack expected,ItemStack cursor){throw new AssertionError("wear is not cursor transfer");}
                public MenuScreen.Wear wear(){return wearable.current(p.player)==null?MenuScreen.Wear.SELECT:MenuScreen.Wear.REMOVE;}
                public PaperMenuController.Outcome chooseWear(long r,boolean remove){
                    var result=remove?wearable.remove(p.player,0,ID):wearable.select(p.player,0,ID,r);
                    return new PaperMenuController.Outcome(result!=CarriedWear.Result.UNCHANGED,false,"");
                }
            };
            var controller=new PaperMenuController(p.player,PLUGIN,backend,rules);
            p.attach(controller.inventory());
            tap(controller,p,53,click);
            check("settings draw a real button rather than fake armor "+click,controller.inventory().getItem(16).getType()==Material.LEATHER);
            tap(controller,p,16,click);
            check("ordinary synthetic Paper tap selects without armor write "+click,wearable.current(p.player)!=null&&p.slots.get(38).is(Items.DIAMOND_CHESTPLATE));
            tap(controller,p,16,click);
            check("same entry toggles display off without moving bag "+click,wearable.current(p.player)==null&&p.slots.get(0).is(Items.GOLD_INGOT));
        }
    }
    private static org.bukkit.event.player.PlayerInteractEvent use(Actor p,org.bukkit.inventory.EquipmentSlot hand){
        return new org.bukkit.event.player.PlayerInteractEvent(p.player,org.bukkit.event.block.Action.RIGHT_CLICK_AIR,
            bukkit(new ItemStack(Items.DIRT)),null,org.bukkit.block.BlockFace.UP,hand);
    }
    private static void gameplay(){
        for(var gm:List.of(GameMode.SURVIVAL,GameMode.CREATIVE,GameMode.ADVENTURE)){
            var p=new Actor();p.mode=gm;var id=UUID.randomUUID();var item=bag(id);
            p.slots.set(0,item);p.slots.set(38,new ItemStack(Items.DIAMOND_CHESTPLATE));p.mutable=true;
            var wearable=new CarriedWear(engine,(v,durable)->"home");
            p.service=new BackpackService(PLUGIN,engine,new MenuRules<>(NmsMenuData.items(x->false,(s,t)->false,s->true)));
            p.service.enableCarriedWear(wearable);
            p.sneaking=true;
            p.service.onPlayerInteract(use(p,org.bukkit.inventory.EquipmentSlot.OFF_HAND));
            check(gm+" ignores offhand shortcut",wearable.current(p.player)==null);
            p.service.onPlayerInteract(use(p,org.bukkit.inventory.EquipmentSlot.HAND));
            check(gm+" air use reads physical main hand not event stack; chest untouched",wearable.current(p.player)!=null&&p.writes==0&&p.view==null);
            p.service.onPlayerInteract(use(p,org.bukkit.inventory.EquipmentSlot.HAND));
            check(gm+" sustained use does not immediately toggle back off",wearable.current(p.player)!=null);
            mockTick+=10;
            p.service.onPlayerInteract(use(p,org.bukkit.inventory.EquipmentSlot.HAND));
            check(gm+" world shortcut unpins without moving any item",wearable.current(p.player)==null&&p.writes==0);
            p.sneaking=false;
            p.service.onPlayerInteract(use(p,org.bukkit.inventory.EquipmentSlot.HAND));
            check(gm+" native use opens real server container with wear visible on first page",p.service.hasOpenMenu(OWNER)&&p.view.getTopInventory().getItem(51).getType()==Material.LEATHER);
            var creative=new InventoryCreativeEvent(p.view,InventoryType.SlotType.CONTAINER,51,bukkit(new ItemStack(Items.STONE)));
            p.service.onInventoryClick(creative);
            check(gm+" creative set-slot payload never equips or queues a write",creative.isCancelled()&&NEXT.isEmpty()&&p.writes==0);
            for(int step=0;step<2;step++){
                var click=new InventoryClickEvent(p.view,InventoryType.SlotType.CONTAINER,51,ClickType.LEFT,InventoryAction.PICKUP_ALL);
                p.service.onInventoryClick(click);
                check(gm+" home tap "+step+" cancels default and queues one action",click.isCancelled()&&NEXT.size()==1);
                NEXT.remove().run();
                if(step==0)check(gm+" same stack and armor after equip",wearable.current(p.player)!=null&&p.writes==0&&ItemStack.matches(p.slots.get(0),item));
            }
            check(gm+" old bag lease closed, new ordinary chest still open",!p.service.hasOpenMenu(OWNER)&&p.view.getTopInventory().getSize()==9);
            check(gm+" exact unique bag on cursor, source emptied once",p.writes==1&&p.slots.get(0).isEmpty()&&ItemStack.matches(p.cursor,item));
            check(gm+" no armor replacement and no selected copy",p.slots.get(38).is(Items.DIAMOND_CHESTPLATE)&&wearable.current(p.player)==null);
            var normal=new InventoryClickEvent(p.view,InventoryType.SlotType.CONTAINER,9,ClickType.LEFT,InventoryAction.PLACE_ALL);
            check(gm+" physical bottom remains clickable",WearTakeoffView.click(normal)&&!normal.isCancelled());
            var top=new InventoryClickEvent(p.view,InventoryType.SlotType.CONTAINER,0,ClickType.LEFT,InventoryAction.PLACE_ALL);
            check(gm+" empty upper does not accept items",WearTakeoffView.click(top)&&top.isCancelled());
            var proposed=new InventoryCreativeEvent(p.view,InventoryType.SlotType.CONTAINER,9,bukkit(item));
            check(gm+" client creative payload forbidden in handoff",WearTakeoffView.click(proposed)&&proposed.isCancelled()&&p.writes==1);
        }
        var s=new Actor();s.mode=GameMode.SPECTATOR;s.slots.set(0,bag(ID));
        var wear=new CarriedWear(engine,(p,durable)->"home");check("spectator cannot select",wear.select(s.player,0,ID,0L)==CarriedWear.Result.UNCHANGED);
        var t=new Slots();t.stack.set(0,bag(ID));t.stack.set(38,new ItemStack(Items.ELYTRA));t.stack.set(42,t.get(0).copy());
        check("duplicate in alternate physical slot refuses handoff",WearSwap.heldToCursor(engine,OWNER,t,0,t.get(0))==WearSwap.Status.DENIED&&t.writes==0);
        t.stack.set(42,ItemStack.EMPTY);t.cursor=new ItemStack(Items.APPLE);
        check("existing cursor not overwritten",WearSwap.heldToCursor(engine,OWNER,t,0,t.get(0))==WearSwap.Status.BUSY&&t.writes==0);
        t.cursor=ItemStack.EMPTY;t.failAfterCursor=true;var before=t.get(0).copy();
        check("failed cursor write rolls real bag back with armor unchanged",WearSwap.heldToCursor(engine,OWNER,t,0,t.get(0))==WearSwap.Status.UNCHANGED&&t.cursor.isEmpty()&&ItemStack.matches(t.get(0),before)&&t.get(38).is(Items.ELYTRA));
    }
    private static void tap(PaperMenuController ctl,Actor p,int slot,ClickType click){
        var e=new InventoryClickEvent(p.view,InventoryType.SlotType.CONTAINER,slot,click,
                click==ClickType.RIGHT?InventoryAction.PICKUP_HALF:InventoryAction.PICKUP_ALL);
        check("exact synthetic Paper view consumes only its click",ctl.click(e)&&e.isCancelled()&&NEXT.size()==1);
        NEXT.remove().run();
    }
    private static void competitive(){
        var actor=new Actor();boolean[] flag=new boolean[5];
        PlayerStateService saved=proxy(PlayerStateService.class,(p,m,a)->switch(m.getName()){
            case "hasSnapshot"->flag[1];case "owner"->throw new AssertionError("durable owner must not be read");
            default->fallback(p,m,a);
        });
        WarzoneMode mode=proxy(WarzoneMode.class,(p,m,a)->switch(m.getName()){
            case "id"->"demo";case "ownsWorld"->flag[3];case "isActive"->flag[4];default->fallback(p,m,a);
        });
        WarzonePlatform platform=proxy(WarzonePlatform.class,(p,m,a)->switch(m.getName()){
            case "isWarzoneWorld"->flag[0];case "activeMode"->flag[2]?Optional.of(mode):Optional.empty();case "playerStates"->saved;
            default->fallback(p,m,a);
        });
        check("fully proven noncompetitive context",WearWarzoneScope.outside(actor.player,actor.world,platform,List.of(mode),saved,true));
        for(int i=0;i<flag.length;i++){
            flag[i]=true;
            check("blocks competitive world/activity/snapshot gate "+i,!WearWarzoneScope.outside(actor.player,actor.world,platform,List.of(mode),saved,true));
            flag[i]=false;
        }
        check("unregistered or ambiguous modes fail closed",!WearWarzoneScope.outside(actor.player,actor.world,platform,List.of(),saved,true)
                && !WearWarzoneScope.outside(actor.player,actor.world,platform,List.of(mode,mode),saved,true));
    }
    private static void snapshotBudget(){
        var p=new Actor();p.slots.set(0,bag(ID));
        final long SECOND=1_000_000_000L;
        long[] when={0};
        int[] calls={0,0};
        boolean[] unsafe={false,false};
        Object key=new Object();
        var wear=new CarriedWear(engine,(viewer,durable)->{
            if(durable){calls[0]++;if(unsafe[0])return null;}
            else calls[1]++;
            return unsafe[1]?null:key;
        },()->when[0]);
        check("selection makes one fresh durable proof",wear.select(p.player,0,ID,0L)==CarriedWear.Result.WORN&&calls[0]==1);
        for(int i=1;i<=9;i++){
            when[0]=i*SECOND/10;
            check("subsecond pulse remains valid "+i,wear.current(p.player)!=null);
        }
        check("nine movement pulses do not re-read durable snapshot",calls[0]==1&&calls[1]>9);
        when[0]=SECOND;
        check("one periodic durable check at the boundary",wear.current(p.player)!=null&&calls[0]==2);
        for(int i=0;i<20;i++)wear.current(p.player);
        check("same timestamp cannot trigger repeated durable calls",calls[0]==2);
        unsafe[1]=true; when[0]+=SECOND/20;
        check("actual world/mode denial is checked immediately without waiting for disk",wear.current(p.player)==null&&calls[0]==2);
        unsafe[1]=false;unsafe[0]=true;
        check("new selection still denied on fresh durable uncertainty",wear.select(p.player,0,ID,0L)==CarriedWear.Result.UNCHANGED&&calls[0]==3);
        unsafe[0]=false;
        check("rebind after safe proof",wear.select(p.player,0,ID,0L)==CarriedWear.Result.WORN&&calls[0]==4);
        unsafe[0]=true;when[0]+=SECOND;
        check("durable-only change revokes on bounded heartbeat",wear.current(p.player)==null&&calls[0]==5);
    }
    private static void aggregateBudget(){
        int[] tick={10};
        long[] time={0};
        int[] calls={0};
        Object scope=new Object();
        var wear=new CarriedWear(engine,(a,durable)->{if(durable)calls[0]++;return scope;},
                ()->time[0],()->tick[0]);
        var actors=new ArrayList<Actor>();
        var ids=new ArrayList<UUID>();
        for(int i=0;i<7;i++){
            var a=new Actor(UUID.randomUUID());actors.add(a);
            UUID id=UUID.randomUUID();ids.add(id);
            a.slots.set(0,NmsMenuData.create(MenuRules.Tier.GOLD,a.actorId,id));
            var result=wear.select(a.player,0,id,0L);
            check("selection respects aggregate tick quota "+i,result==(i<6?CarriedWear.Result.WORN:CarriedWear.Result.UNCHANGED));
        }
        check("selection burst bounded to six fresh checks",calls[0]==6);
        tick[0]++;
        var last=actors.getLast();
        check("next server tick admits with a new proof",wear.select(last.player,0,ids.getLast(),0L)==CarriedWear.Result.WORN);
        time[0]=1_000_000_000L; tick[0]++;
        int before=calls[0];
        for(int i=0;i<6;i++)check("first six due visuals renew "+i,wear.current(actors.get(i).player)!=null);
        check("seventh visual hidden rather than using an expired proof",wear.current(last.player)==null
                &&wear.state(last.player,0,ids.getLast())==CarriedWear.State.REMOVE&&calls[0]-before==6);
        tick[0]++;
        check("next tick renews pending visual without moving its item",wear.current(last.player)!=null
                &&NmsMenuData.read(last.slots.get(0)).instance().equals(ids.getLast()));
    }
    private static Inventory menu(InventoryHolder holder,int size){
        var contents=new org.bukkit.inventory.ItemStack[size];
        return proxy(Inventory.class,(p,m,a)->switch(m.getName()){
            case "getHolder"->holder;case "getSize"->size;
            case "getItem"->contents[(int)a[0]];
            case "setItem"->{contents[(int)a[0]]=(org.bukkit.inventory.ItemStack)a[1];yield null;}
            default->fallback(p,m,a);
        });
    }
    private static void facade(){
        var pm=proxy(PluginManager.class,(p,m,a)->switch(m.getName()){
            case "registerEvents"->{sharingListener=(Listener)a[0];yield null;}default->fallback(p,m,a);
        });
        var scheduler=proxy(BukkitScheduler.class,(p,m,a)->switch(m.getName()){
            case "runTask"->{NEXT.add((Runnable)a[1]);yield null;}default->fallback(p,m,a);
        });
        Bukkit.setServer(proxy(Server.class,(p,m,a)->switch(m.getName()){
            case "getName","getVersion","getBukkitVersion","getMinecraftVersion"->"Offline wearable fixture";
            case "getLogger"->LOG;case "isPrimaryThread"->true;case "getCurrentTick"->++mockTick;
            case "getPluginManager"->pm;case "getScheduler"->scheduler;
            case "getItemFactory"->CraftItemFactory.instance();
            case "createInventory"->menu((InventoryHolder)a[0],(Integer)a[1]);
            default->fallback(p,m,a);
        }));
    }
    private static <T>T proxy(Class<T> type,InvocationHandler h){return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},h));}
    private static Object fallback(Object p,Method m,Object[] a){
        return switch(m.getName()){
            case "equals"->p==a[0];case "hashCode"->System.identityHashCode(p);case "toString"->"Offline:"+p.getClass().getInterfaces()[0].getSimpleName();
            default->{var t=m.getReturnType();if(t==boolean.class)yield false;if(t==int.class)yield 0;if(t==long.class)yield 0L;
                if(t==double.class)yield 0d;if(t==float.class)yield 0f;
                if(t==short.class)yield (short)0;if(t==byte.class)yield (byte)0;if(t==char.class)yield '\u0000';yield null;}
        };
    }
}
