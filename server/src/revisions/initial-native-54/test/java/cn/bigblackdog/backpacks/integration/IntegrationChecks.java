package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import cn.bigblackdog.backpacks.upgrades.PaperNativePickup;
import cn.bigblackdog.backpacks.upgrades.UpgradeRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.inventory.CraftItemStack;

/**
 * Offline integration checks. They bootstrap the real Paper 26.3 component
 * registry and encode/decode the real item NBT, but start no server and open
 * no real inventory or network connection.
 */
public final class IntegrationChecks {
    private static final int HELD = 8;
    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000011");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-000000000012");
    private static final UUID INSTANCE = UUID.fromString("00000000-0000-0000-0000-000000000021");
    private static final UUID INSTANCE_B = UUID.fromString("00000000-0000-0000-0000-000000000022");
    private static final UUID INSTANCE_C = UUID.fromString("00000000-0000-0000-0000-000000000023");
    private static int checks;
    private static int scenarios;
    private static BackpackNbt codec;
    private static final UpgradeRules.Stacks<org.bukkit.inventory.ItemStack> BUKKIT_STACKS =
            new UpgradeRules.Stacks<>() {
                public boolean empty(org.bukkit.inventory.ItemStack x) { return x == null || x.isEmpty(); }
                public int count(org.bukkit.inventory.ItemStack x) { return x.getAmount(); }
                public int max(org.bukkit.inventory.ItemStack x) { return x.getMaxStackSize(); }
                public boolean similar(org.bukkit.inventory.ItemStack a, org.bukkit.inventory.ItemStack b) {
                    return a.isSimilar(b);
                }
                public org.bukkit.inventory.ItemStack withCount(org.bukkit.inventory.ItemStack x, int count) {
                    if (count == 0) return null;
                    org.bukkit.inventory.ItemStack copy = x.clone();
                    copy.setAmount(count);
                    return copy;
                }
                public org.bukkit.inventory.ItemStack copy(org.bukkit.inventory.ItemStack x) {
                    return x == null ? null : x.clone();
                }
            };

    public static void main(String[] args) {
        try {
            if (Bukkit.getServer() != null) throw new IllegalStateException("offline checks refuse a live Bukkit server");
            codec = new BackpackNbt(offlineRuntime());
            scenario("wear-and-resources",IntegrationChecks::wearAndResources);
            scenario("manual-player-inventory-wear",IntegrationChecks::manualWearChecks);
            scenario("ordinary-click-cursor",IntegrationChecks::cursorChecks);
            scenario("native-recipe-map",IntegrationChecks::nativeRecipeMap);
            scenario("survival-pickup-recipes",IntegrationChecks::pickupCraftRoutes);
            scenario("workbench-dye-native",IntegrationChecks::workbenchDye);
            scenario("native-upgrade-stations",IntegrationChecks::nativeUpgradeStations);
            scenario("paid-menu-upgrade",IntegrationChecks::paidMenuUpgrade);
            scenario("verified-pickup-context",IntegrationChecks::verifiedPickupContext);
            scenario("paper-carried-events",IntegrationChecks::paperCarriedEvents);
            scenario("paper-recipe-events",IntegrationChecks::paperRecipeEvents);
            scenario("craft-routes-batch",IntegrationChecks::craftRoutes);
            scenario("carried-disc-and-pickup",IntegrationChecks::carriedSeven);
            scenario("tiers-and-nbt", IntegrationChecks::tiersAndNbt);
            scenario("upgrade-dye-and-normal-conservation", IntegrationChecks::upgradeDyeAndMoves);
            scenario("sort-search-lock-memory-filters", IntegrationChecks::menuOperations);
            scenario("sort-stacks-across-pages", IntegrationChecks::sortStacksAcrossPages);
            scenario("identity-sessions-restart", IntegrationChecks::identityAndRestart);
            scenario("clock-nested-and-thread-guards", IntegrationChecks::guards);
            scenario("budgets-and-capacity-boundaries", IntegrationChecks::budgets);
            scenario("native-pickup-adapter-and-transaction", IntegrationChecks::nativePickup);
            scenario("portable-disc-dedicated-slot", IntegrationChecks::portableDiscSlot);
            scenario("full-bag-full-player-lifecycle", IntegrationChecks::fullLifecycle);
            scenario("write-failure-stale-and-rollback", IntegrationChecks::writeFailure);
            scenario("plain-vanilla-chest", IntegrationChecks::emptyVanillaChest);
            scenario("successful-open-is-silent", IntegrationChecks::silentSuccessfulOpen);
            new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8).println("INTEGRATION_CANDIDATE_CHECKS_OK checks=" + checks + " scenarios=" + scenarios);
        } catch (Throwable error) {
            System.out.println("INTEGRATION_CANDIDATE_CHECKS_FAILED checks=" + checks + " scenarios=" + scenarios);
            error.printStackTrace(System.out);
            System.exit(1);
        }
    }

    private static void emptyVanillaChest(){
        var actor=engine();
        var plain=new ItemStack(Items.CHEST,16);
        var filled=new ItemStack(Items.CHEST);
        filled.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(stone(3))));
        var custom=new ItemStack(Items.CHEST);
        custom.remove(DataComponents.CONTAINER);
        var payload=new CompoundTag();
        payload.putString("fixture_custom_marker","not-vanilla");
        custom.set(DataComponents.CUSTOM_DATA,CustomData.of(payload));
        var shulker=new ItemStack(Items.SHULKER_BOX);
        shulker.remove(DataComponents.CONTAINER);
        check(actor.acceptable(plain),"plain empty vanilla chest passes the shared pickup gate");
        check(!actor.acceptable(filled)&&!actor.acceptable(custom)&&!actor.acceptable(shulker)
            &&!actor.acceptable(new ItemStack(Items.BUNDLE)),"filled and modified chest, shulker, bundle remain rejected");
        var root=NmsMenuData.create(MenuRules.Tier.LEATHER,OWNER,INSTANCE);
        var s=new FakeStorage(single(root,plain,filled,custom,shulker));
        var open=actor.open(OWNER,s);
        check(open.ok(),"opens fixture containing external chest inputs");
        var blocked=actor.submit(open.session(),s,0,request(MenuRules.Action.DEPOSIT,1,false));
        check(blocked.refusal()==BackpackEngine.Refusal.NESTED_ITEM&&ItemStack.matches(s.get(1),filled)
            &&s.setCalls==0,"filled chest rejection remains a no-op");
        var result=actor.submit(open.session(),s,0,request(MenuRules.Action.DEPOSIT,0,false));
        check(result.ok()&&s.get(0).isEmpty()&&ItemStack.matches(bagOf(s.get(HELD)).get(0),plain),
            "shift-deposit keeps all 16 vanilla chests and no extra copy");
        s.cursor(new ItemStack(Items.CHEST,2));
        var click=actor.cursor(open.session(),s,1,request(MenuRules.Action.TAKE,0,false),true,plain,s.cursor());
        check(click.ok()&&bagOf(s.get(HELD)).get(0).getCount()==17&&s.cursor().getCount()==1,
            "ordinary cursor deposits one empty vanilla chest");
        s.cursor(filled);
        var denied=actor.cursor(open.session(),s,2,request(MenuRules.Action.TAKE,1,false),false,ItemStack.EMPTY,s.cursor());
        check(!denied.ok()&&ItemStack.matches(s.cursor(),filled)&&bagOf(s.get(HELD)).get(1).isEmpty(),
            "ordinary cursor still cannot deposit a dirty chest");
        check(roundTrip(s.snapshot(),"vanilla-chest"),"vanilla chest storage preserves exact components after encoding");
        actor.close(open.session());
    }

    /** Genuine Bukkit event and menu controller against a process-local fake server facade.
     * This runs last because Bukkit's static server binding is single-assignment. */
    private static void silentSuccessfulOpen(){
        var contents=emptyBag(MenuRules.Tier.LEATHER);
        contents.set(1,stone(4)); // locked
        contents.set(3,stone(12)); // remembered and occupied
        contents.set(7,stone(1));
        contents.set(9,stone(1));
        contents.set(10,new ItemStack(Items.SNOWBALL,12));
        contents.set(13,new ItemStack(Items.SNOWBALL,9));
        var gemA=customEmerald(3);
        var gemB=gemA.copyWithCount(4);
        var variantData=gemB.get(DataComponents.CUSTOM_DATA).copyTag();
        variantData.putString("fixture_custom","different hidden ID");
        gemB.set(DataComponents.CUSTOM_DATA,CustomData.of(variantData));
        contents.set(14,gemA);
        contents.set(17,gemB);
        contents.set(19,gemA.copyWithCount(6));
        var sword=new ItemStack(Items.IRON_SWORD);
        contents.set(21,sword);
        contents.set(23,sword.copy());
        var dirt=new ItemStack(Items.DIRT,63);
        contents.set(24,dirt);
        contents.set(25,dirt.copyWithCount(3));
        var limited=dirt.copyWithCount(2);
        limited.set(DataComponents.MAX_STACK_SIZE,16);
        contents.set(26,limited);
        var root=withProfile(rootWith(MenuRules.Tier.LEATHER,OTHER,INSTANCE,contents),
            new int[]{1},3,"minecraft:stone");
        var rootData=root.get(DataComponents.CUSTOM_DATA).copyTag();
        var profileTag=rootData.getCompound(NmsMenuData.ROOT_KEY).orElseThrow();
        profileTag.getCompound("memory").orElseThrow().putString("5","minecraft:stone");
        profileTag.putString("future_fixture_state","preserve inside format");
        rootData.putString("outside_owner_data","preserve outside format");
        root.set(DataComponents.CUSTOM_DATA,CustomData.of(rootData));
        var log=java.util.logging.Logger.getLogger("offline-backpack-open");
        var paints=new int[]{0};
        var scheduled=new java.util.ArrayDeque<Runnable>();
        var scheduler=seam(org.bukkit.scheduler.BukkitScheduler.class,(n,a)->{
            if(n.equals("runTask"))scheduled.addLast((Runnable)a[1]);
            return null;
        });
        var titles=new ArrayList<net.kyori.adventure.text.Component>();
        var createdTop=new org.bukkit.inventory.Inventory[1];
        var api=seam(org.bukkit.Server.class,(name,args)->switch(name){
            case "getLogger"->log;
            case "getName","getVersion","getBukkitVersion"->"offline fixture";
            case "isPrimaryThread"->true;
            case "getItemFactory"->org.bukkit.craftbukkit.inventory.CraftItemFactory.instance();
            case "getUnsafe"->org.bukkit.craftbukkit.util.CraftMagicNumbers.INSTANCE;
            case "getScheduler"->scheduler;
            case "createInventory"->{
                var holder=(org.bukkit.inventory.InventoryHolder)args[0];
                int size=(int)args[1];
                titles.add((net.kyori.adventure.text.Component)args[2]);
                createdTop[0]=seam(org.bukkit.inventory.Inventory.class,(n,a)->switch(n){
                    case "getHolder"->holder;
                    case "getSize"->size;
                    case "setItem"->{paints[0]++;yield null;}
                    default->null;
                });
                yield createdTop[0];
            }
            default->null;
        });
        Bukkit.setServer(api);
        var plugin=seam(org.bukkit.plugin.Plugin.class,(n,a)->n.equals("getLogger")?log:null);
        var messages=new ArrayList<net.kyori.adventure.text.Component>();
        var opened=new ArrayList<org.bukkit.inventory.Inventory>();
        var failOpen=new AtomicBoolean();
        var storage=new FakeStorage(single(root,apple(8),stone(20)));
        var inv=seam(org.bukkit.inventory.PlayerInventory.class,(name,args)->
            name.equals("getItemInMainHand")?bukkit(storage.get(HELD)):null);
        var clickedView=new org.bukkit.inventory.InventoryView[1];
        var closedViews=new int[]{0};
        var testMode=new org.bukkit.GameMode[]{org.bukkit.GameMode.SURVIVAL};
        var viewer=seam(org.bukkit.entity.Player.class,(name,args)->switch(name){
            case "getUniqueId"->OWNER;
            case "getInventory"->inv;
            case "getOpenInventory"->clickedView[0];
            case "closeInventory"->{closedViews[0]++;yield null;}
            case "isOnline","hasPermission"->true;
            case "getGameMode"->testMode[0];case "isDead"->false;
            case "openInventory"->{
                if(failOpen.get())throw new IllegalStateException("fixture open refusal");
                opened.add((org.bukkit.inventory.Inventory)args[0]);
                yield null;
            }
            case "sendMessage"->{messages.add((net.kyori.adventure.text.Component)args[0]);yield null;}
            default->null;
        });
        var service=new BackpackService(plugin,engine(),
            new MenuRules<>(NmsMenuData.items(x->false,(x,t)->false,x->true)),p->storage);
        var rightClick=new org.bukkit.event.player.PlayerInteractEvent(viewer,
            org.bukkit.event.block.Action.RIGHT_CLICK_AIR,bukkit(root),null,
            org.bukkit.block.BlockFace.UP,org.bukkit.inventory.EquipmentSlot.HAND);
        service.onPlayerInteract(rightClick);
        check(service.hasOpenMenu(OWNER)&&opened.size()==1&&opened.getFirst()==createdTop[0],
            "right-click opens the existing Paper backpack inventory exactly once");
        check(rightClick.useItemInHand()==org.bukkit.event.Event.Result.DENY&&
            paints[0]==cn.bigblackdog.backpacks.menu.MenuScreen.SIZE&&
            titles.getFirst().equals(net.kyori.adventure.text.Component.text(MenuRules.Tier.LEATHER.label)),
            "right-click retains vanilla cancellation, title and full menu painting");
        check(messages.isEmpty(),"successful right-click emits no chat confirmation");
        check(ItemStack.matches(root,storage.get(HELD))&&storage.setCalls==0,"opening does not modify the bag");
        check(!service.open(viewer)&&messages.size()==1&&messages.getFirst().equals(
            net.kyori.adventure.text.Component.text("你已经打开了一个背包菜单。",net.kyori.adventure.text.format.NamedTextColor.GOLD)),
            "already-open warning remains");
        service.shutdown();
        messages.clear();
        storage.set(HELD,ItemStack.EMPTY);
        check(!service.open(viewer)&&messages.size()==1&&
            messages.getFirst().color()==net.kyori.adventure.text.format.NamedTextColor.RED,
            "empty hand still refuses with a red error");
        messages.clear();
        storage.set(HELD,root);
        failOpen.set(true);
        check(!service.open(viewer)&&!service.hasOpenMenu(OWNER)&&messages.size()==1&&messages.getFirst().equals(
            net.kyori.adventure.text.Component.text("无法打开背包菜单，请稍后重试。",net.kyori.adventure.text.format.NamedTextColor.RED)),
            "client-open failure still cleans up the session and reports a red error");
        failOpen.set(false);
        messages.clear();
        check(service.open(viewer)&&service.hasOpenMenu(OWNER)&&messages.isEmpty(),
            "shared command entry opens successfully and silently after failure");

        var top=createdTop[0];
        clickedView[0]=seam(org.bukkit.inventory.InventoryView.class,(n,a)->switch(n){
            case "getType"->org.bukkit.event.inventory.InventoryType.CHEST;
            case "getTopInventory","getInventory"->top;
            case "getBottomInventory"->inv;
            case "getPlayer"->viewer;
            case "getCursor"->bukkit(storage.cursor());
            case "convertSlot"->{int raw=(int)a[0];yield raw<54?raw:(raw-54+9)%36;}
            default->null;
        });
        var sortClick=new org.bukkit.event.inventory.InventoryClickEvent(clickedView[0],
            org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER,48,
            org.bukkit.event.inventory.ClickType.LEFT,org.bukkit.event.inventory.InventoryAction.NOTHING);
        var prior=storage.snapshot();
        int writes=storage.setCalls, draws=paints[0];
        service.onInventoryClick(sortClick);
        check(sortClick.isCancelled()&&scheduled.size()==1&&storage.setCalls==writes,
            "player's sort button uses a genuine deferred Bukkit click without a vanilla inventory write");
        scheduled.removeFirst().run();
        var result=storage.snapshot();
        var after=NmsMenuData.read(result.get(HELD));
        check(after.revision()==1&&storage.setCalls==writes+1&&paints[0]==draws+54&&service.hasOpenMenu(OWNER),
            "sort commits one authoritative root and repaints the same menu");
        check(hasCount(after.slots(),stone(2)),
            "sort button merges two single stones before sorting");
        check(hasCount(after.slots(),new ItemStack(Items.SNOWBALL,16))
            &&hasCount(after.slots(),new ItemStack(Items.SNOWBALL,5)),
            "native maximum 16 is respected and overflow preserved");
        check(hasCount(after.slots(),dirt.copyWithCount(64))&&hasCount(after.slots(),dirt.copyWithCount(2))
            &&hasCount(after.slots(),limited),
            "native 64 cap and component-defined limit are not confused");
        check(hasCount(after.slots(),gemA.copyWithCount(9))&&hasCount(after.slots(),gemB)
            &&countIn(after.slots(),gemA)==9&&countIn(after.slots(),gemB)==4,
            "same visible name with a different hidden ID does not merge; exact custom components do");
        check(after.slots().stream().filter(stack->ItemStack.matches(stack,sword)).count()==2,
            "unstackable swords are never merged even if their exact data matches");
        check(ItemStack.matches(after.slots().get(1),stone(4))&&ItemStack.matches(after.slots().get(3),stone(12))
            &&after.slots().get(5).isEmpty()&&after.profile().equals(NmsMenuData.read(root).profile()),
            "occupied locked and remembered slots stay untouched and no item fills the empty reservation");
        check(contentTotals(prior).equals(contentTotals(result))&&roundTrip(result,"sort button"),
            "sort preserves exact NMS content totals across serialization");
        var actualData=result.get(HELD).get(DataComponents.CUSTOM_DATA).copyTag();
        actualData.getCompound(NmsMenuData.ROOT_KEY).orElseThrow().putLong("revision",0);
        var beforeApartFromInventory=result.get(HELD).copy();
        beforeApartFromInventory.set(DataComponents.CUSTOM_DATA,CustomData.of(actualData));
        beforeApartFromInventory.set(DataComponents.CONTAINER,root.get(DataComponents.CONTAINER));
        check(ItemStack.matches(root,beforeApartFromInventory),"sort preserves root identity and all unrelated hidden components");
        boolean inventoryUntouched=true;
        for(int i=0;i<MenuRules.PLAYER;i++)if(i!=HELD)inventoryUntouched &= ItemStack.matches(prior.get(i),result.get(i));
        check(inventoryUntouched&&storage.cursor().isEmpty(),"sort touches neither ordinary player slots nor cursor");
        var doubleClick=new org.bukkit.event.inventory.InventoryClickEvent(clickedView[0],
            org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER,48,
            org.bukkit.event.inventory.ClickType.DOUBLE_CLICK,org.bukkit.event.inventory.InventoryAction.COLLECT_TO_CURSOR);
        service.onInventoryClick(doubleClick);
        check(doubleClick.isCancelled()&&scheduled.isEmpty(),"nonordinary click does not run sort");
        // A real Bukkit drag carries old and proposed cursors; the handle resets to OLD on DENY.
        // Model that lifecycle around onInventoryDrag, then exercise the actual scheduled backend commit.
        var afterSort=equalityFixtureEmptySlots(after.slots(),after.profile());
        int a=afterSort.get(0), b=afterSort.get(1);
        var packets=java.util.Map.of(a,bukkit(stone(1)),b,bukkit(stone(1)));
        storage.cursor(stone(6)); // temporary server cursor DURING drag event
        var drag=new org.bukkit.event.inventory.InventoryDragEvent(clickedView[0],bukkit(stone(6)),bukkit(stone(8)),true,packets);
        service.onInventoryDrag(drag);
        check(drag.isCancelled()&&scheduled.size()==1,"right drag canceled natively and queued exactly once");
        storage.cursor(stone(8)); // NMS restores original when plugin denied native event
        scheduled.removeFirst().run();
        check(bagOf(storage.get(HELD)).get(a).getCount()==1&&bagOf(storage.get(HELD)).get(b).getCount()==1&&storage.cursor().getCount()==6,"actual listener commits one per hovered cell on next tick");
        testMode[0]=org.bukkit.GameMode.CREATIVE;
        var evenEvent=new org.bukkit.event.inventory.InventoryDragEvent(clickedView[0],bukkit(ItemStack.EMPTY),bukkit(stone(6)),false,
            java.util.Map.of(a,bukkit(stone(3)),b,bukkit(stone(3)),54,bukkit(stone(2))));
        storage.cursor(ItemStack.EMPTY);service.onInventoryDrag(evenEvent);
        check(evenEvent.isCancelled()&&scheduled.size()==1,"creative left drag in open backpack dispatches once");
        storage.cursor(stone(6));scheduled.removeFirst().run();
        check(bagOf(storage.get(HELD)).get(a).getCount()==3&&bagOf(storage.get(HELD)).get(b).getCount()==3&&storage.get(9).getCount()==2&&storage.cursor().isEmpty(),"creative even drag spans real main inventory slot 9, not hotbar 0");
        testMode[0]=org.bukkit.GameMode.SURVIVAL;
        var blocked=new org.bukkit.event.inventory.InventoryDragEvent(clickedView[0],bukkit(stone(5)),bukkit(stone(6)),true,java.util.Map.of(48,bukkit(stone(1))));
        service.onInventoryDrag(blocked);
        check(blocked.isCancelled()&&scheduled.isEmpty(),"toolbar never acts as item storage on drag");
        var number=new org.bukkit.event.inventory.InventoryClickEvent(clickedView[0],org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER,a,
            org.bukkit.event.inventory.ClickType.NUMBER_KEY,org.bukkit.event.inventory.InventoryAction.HOTBAR_SWAP,0);
        storage.cursor(ItemStack.EMPTY);service.onInventoryClick(number);check(number.isCancelled()&&scheduled.size()==1,"number key dispatches via real Paper click");
        scheduled.removeFirst().run();
        check(storage.get(0).is(Items.STONE)&&bagOf(storage.get(HELD)).get(a).is(Items.APPLE),"number key swaps real lower stack with target");
        storage.set(9,prior.get(9)); // reset the extra bottom slot for the independent paid-upgrade fixture
        storage.cursor(ItemStack.EMPTY);
        service.shutdown();
        // Shared listener + controller; test both ordinary click shapes, no actual client launch.
        for(var clickType:List.of(org.bukkit.event.inventory.ClickType.LEFT,org.bukkit.event.inventory.ClickType.RIGHT)){
            boolean tryShortfall=clickType==org.bukkit.event.inventory.ClickType.LEFT;
            int supplied=tryShortfall?7:9;
            storage.set(HELD,root);
            storage.set(0,new ItemStack(Items.COPPER_INGOT,supplied));
            check(service.open(viewer),"opens same shared backpack view for ordinary "+clickType);
            var paidTop=createdTop[0];
            var view=seam(org.bukkit.inventory.InventoryView.class,(name,args)->switch(name){
                case "getTopInventory"->paidTop;case "getBottomInventory"->inv;
                case "getInventory"->(int)args[0]<54?paidTop:inv;
                case "getPlayer"->viewer;case "convertSlot"->args[0];default->null;
            });
            clickedView[0]=view;
            int closedBefore=closedViews[0];
            java.util.function.IntConsumer tap=raw->{
                var click=new org.bukkit.event.inventory.InventoryClickEvent(view,
                    org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER,raw,clickType,
                    org.bukkit.event.inventory.InventoryAction.PICKUP_ALL);
                service.onInventoryClick(click);
                check(click.isCancelled()&&scheduled.size()==1,"shared event cancels and queues once raw="+raw+" "+clickType);
                scheduled.removeFirst().run();
            };
            for(int raw:new int[]{53,14,25}){
                int startWrites=storage.setCalls; messages.clear(); tap.accept(raw);
                check(storage.setCalls==startWrites&&storage.get(0).getCount()==supplied,"guide read is free "+raw);
                if(raw==25)check(messages.size()==1,"intentional recipe hint is one chat message");
            }
            if(tryShortfall){
                int writesBefore=storage.setCalls;
                tap.accept(51);
                check(storage.setCalls==writesBefore&&closedViews[0]==closedBefore
                    &&sameList(storage.snapshot(),single(root,new ItemStack(Items.COPPER_INGOT,7),stone(20))),
                    "too few pure ingots does not charge, alter backpack or close the live guide");
                storage.set(0,new ItemStack(Items.COPPER_INGOT,9));
                writesBefore=storage.setCalls;
                tap.accept(51);
                check(storage.setCalls==writesBefore&&closedViews[0]==closedBefore,
                    "changed inventory repaints guide without charge or close");
            }
            tap.accept(51);
            check(NmsMenuData.read(storage.get(HELD)).profile().tier()==MenuRules.Tier.COPPER
                &&storage.get(0).getCount()==1&&closedViews[0]==closedBefore+1&&scheduled.isEmpty(),
                "paid upgrade debits eight then closes old titled window once, queues nothing for "+clickType);
            service.onInventoryClose(new org.bukkit.event.inventory.InventoryCloseEvent(view));
            int writesAtReopen=storage.setCalls;
            check(service.open(viewer)&&titles.getLast().equals(net.kyori.adventure.text.Component.text(MenuRules.Tier.COPPER.label))
                &&storage.setCalls==writesAtReopen,"ordinary reopen shows upgraded tier title and charges nothing");
            service.shutdown();
        }
    }

    private static RegistryOps<Tag> offlineRuntime() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var lookup = net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup)
                .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        CraftRegistry.setMinecraftRegistry(registries);
        return RegistryOps.create(NbtOps.INSTANCE, lookup);
    }

    private static void scenario(String name, Runnable body) {
        int before = checks;
        System.out.println("SCENARIO_START " + name);
        try {
            body.run();
            scenarios++;
            System.out.println("SCENARIO_OK " + name + " checks=" + (checks - before));
        } catch (Throwable error) {
            System.out.println("SCENARIO_FAILED " + name + " checks=" + (checks - before));
            throw error;
        }
    }

    private static void check(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError("CHECK_FAILED " + label);
        System.out.println("PASS[" + checks + "] " + label);
    }

    private static void eq(long actual, long expected, String label) {
        check(actual == expected, label + " (actual=" + actual + ", expected=" + expected + ")");
    }

    private static MenuRules.Request request(MenuRules.Action action, int slot, boolean single) {
        return new MenuRules.Request(action, slot, single, MenuRules.Filter.ALL, "");
    }

    private static MenuRules.Request request(MenuRules.Action action, int slot, boolean single,
                                             MenuRules.Filter filter, String query) {
        return new MenuRules.Request(action, slot, single, filter, query);
    }

    private static List<ItemStack> empty36() {
        return new ArrayList<>(Collections.nCopies(BackpackEngine.PLAYER_SLOTS, ItemStack.EMPTY));
    }

    private static List<ItemStack> emptyBag(MenuRules.Tier tier) {
        return new ArrayList<>(Collections.nCopies(tier.slots, ItemStack.EMPTY));
    }

    private static List<ItemStack> copyList(List<ItemStack> source) {
        List<ItemStack> copy = new ArrayList<>(source.size());
        for (ItemStack stack : source) copy.add(stack == null ? ItemStack.EMPTY : stack.copy());
        return copy;
    }

    private static boolean sameList(List<ItemStack> left, List<ItemStack> right) {
        if (left == null || right == null || left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) {
            if (!ItemStack.matches(left.get(i), right.get(i))) return false;
        }
        return true;
    }

    private static ItemStack stone(int count) {
        return new ItemStack(Items.STONE).copyWithCount(count);
    }

    private static ItemStack apple(int count) {
        return new ItemStack(Items.APPLE).copyWithCount(count);
    }

    private static ItemStack payload(char prefix, int length) {
        ItemStack stack = new ItemStack(Items.PAPER);
        CompoundTag data = new CompoundTag();
        data.putString("fixture_payload", prefix + "x".repeat(Math.max(0, length - 1)));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    private static ItemStack clock(int count) {
        return new ItemStack(Items.CLOCK).copyWithCount(count);
    }

    private static ItemStack customEmerald(int count) {
        ItemStack stack = new ItemStack(Items.EMERALD).copyWithCount(count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("集成原型·翡翠"));
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(
                List.of(7001.0f), List.of(true), List.of("emerald_component_fixture"), List.of(1)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("组件往返测试一"), Component.literal("组件往返测试二"))));
        CompoundTag data = new CompoundTag();
        data.putString("fixture_custom", "emerald");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    private static ItemStack customSword(int count) {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD).copyWithCount(count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("集成原型·剑"));
        stack.set(DataComponents.DAMAGE, 7);
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(
                List.of(7002.0f), List.of(false), List.of("sword_component_fixture"), List.of(2)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("自定义剑一"), Component.literal("自定义剑二"))));
        CompoundTag data = new CompoundTag();
        data.putString("fixture_custom", "sword");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    /** A real tier-3 NMS root with supplied container items, edited directly only for fixtures. */
    private static ItemStack rootWith(MenuRules.Tier tier, UUID owner, UUID instance, List<ItemStack> bag) {
        if (bag.size() != tier.slots) throw new IllegalArgumentException("fixture bag size");
        ItemStack root = NmsMenuData.create(tier, owner, instance);
        root.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(bag.stream().map(ItemStack::copy).toList()));
        return root;
    }

    private static List<ItemStack> bagOf(ItemStack root) {
        return new ArrayList<>(NmsMenuData.read(root).slots());
    }

    private static boolean hasCount(List<ItemStack> stacks, ItemStack expected) {
        for (ItemStack stack : stacks) if (ItemStack.matches(stack, expected)) return true;
        return false;
    }

    private static int countIn(List<ItemStack> stacks, ItemStack expected) {
        int count = 0;
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, expected)) count += stack.getCount();
        }
        return count;
    }

    /** Every carried stack, bag contents included, keyed by item plus full component hash. */
    private static Map<String, Integer> contentTotals(List<ItemStack> regular) {
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (int i = 0; i < regular.size(); i++) {
            if (i == HELD) continue;
            addTotal(totals, regular.get(i));
        }
        NmsMenuData.Bag bag = NmsMenuData.read(regular.get(HELD));
        for (ItemStack stack : bag.slots()) addTotal(totals, stack);
        return totals;
    }

    private static void addTotal(Map<String, Integer> totals, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        String key = BuiltInRegistries.ITEM.getKey(stack.getItem()) + "#" + stack.getComponents().hashCode();
        totals.merge(key, stack.getCount(), Integer::sum);
    }

    private static BackpackEngine engine(BooleanSupplier mainThread) {
        return new BackpackEngine(codec, BackpackEngine.Limits.CONSERVATIVE,
                stack -> stack.is(Items.CLOCK), mainThread,
                (stack, next) -> stack.is(Items.DIAMOND_BLOCK));
    }

    private static BackpackEngine engine() {
        return engine(() -> true);
    }

    private static List<ItemStack> single(ItemStack held, ItemStack... regular) {
        List<ItemStack> slots = empty36();
        slots.set(HELD, held);
        for (int i = 0; i < regular.length && i < HELD; i++) slots.set(i, regular[i]);
        return slots;
    }

    private static boolean roundTrip(List<ItemStack> state, String label) {
        byte[] encoded = codec.encodeInventory(state, BackpackEngine.Limits.CONSERVATIVE.inventoryBytes());
        List<ItemStack> decoded = codec.decodeInventory(encoded, BackpackEngine.Limits.CONSERVATIVE.inventoryBytes());
        return sameList(decoded, state);
    }

    private static void expectRefusal(BackpackEngine.Result result, BackpackEngine.Refusal refusal, String label) {
        check(!result.accepted() && result.refusal() == refusal,
                label + " (accepted=" + result.accepted() + ", refusal=" + result.refusal()
                        + ", detail=" + result.detail() + ")");
    }

    private static int findMatching(List<ItemStack> stacks, ItemStack expected) {
        for (int i = 0; i < stacks.size(); i++) {
            if (ItemStack.matches(stacks.get(i), expected)) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------
    // Six fixed layouts and real NMS round trips
    // ------------------------------------------------------------------
    private static ItemStack equipped(UUID id,boolean full){
        var contents=emptyBag(MenuRules.Tier.LEATHER);
        contents.set(0,customEmerald(7));
        if(full)for(int i=1;i<contents.size();i++)contents.set(i,apple(64));
        var root=withProfile(rootWith(MenuRules.Tier.LEATHER,OWNER,id,contents),new int[]{0},1,"minecraft:apple");
        var data=root.get(DataComponents.CUSTOM_DATA).copyTag();
        var tag=data.getCompound(NmsMenuData.ROOT_KEY).orElseThrow();
        tag.putString("color","BLUE");data.put(NmsMenuData.ROOT_KEY,tag);
        root.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        var token=CarriedModules.token(CarriedModules.Kind.PICKUP);
        var cat=new ItemStack(Items.MUSIC_DISC_CAT);
        var installed=CarriedModules.plan(single(root,token,cat),HELD,0,CarriedModules.Change.install(0,0,token));
        var on=CarriedModules.plan(installed.next(),HELD,1,CarriedModules.Change.toggle(CarriedModules.Kind.PICKUP));
        return PortableDiscSlot.plan(on.next(),HELD,2,PortableDiscSlot.Change.store(1,cat),codec).root();
    }
    private static List<ItemStack> matrix(String layout,ItemStack bag,int count){
        var grid=new ArrayList<ItemStack>();
        for(char c:layout.toCharArray()){
            if(c=='B')grid.add(bag);
            else if(c==' ')grid.add(ItemStack.EMPTY);
            else grid.add(new ItemStack(switch(c){
                case 'L'->Items.LEATHER;case 'S'->Items.STRING;case 'C'->Items.CHEST;
                case 'U'->Items.COPPER_INGOT;case 'I'->Items.IRON_INGOT;case 'G'->Items.GOLD_INGOT;
                case 'D'->Items.DIAMOND;case 'T'->Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE;
                case 'N'->Items.NETHERITE_INGOT;default->throw new AssertionError();
            },count));
        }
        return grid;
    }
    private static <T> T seam(Class<T> api,java.util.function.BiFunction<String,Object[],Object> handler){
        return api.cast(java.lang.reflect.Proxy.newProxyInstance(api.getClassLoader(),new Class<?>[]{api},
                (proxy,method,args)->handler.apply(method.getName(),args)));
    }
    // Paper overload annotations reference an optional IDE-only jar outside the locked runtime.
    private static org.bukkit.event.player.PlayerQuitEvent quitEvent(org.bukkit.entity.Player player){
        try{
            return org.bukkit.event.player.PlayerQuitEvent.class
                .getConstructor(org.bukkit.entity.Player.class,net.kyori.adventure.text.Component.class)
                .newInstance(player,null);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static void verifiedPickupContext(){
        // If ordinary pickup is enabled without magnet, startup never talks to the server/scheduler.
        var dormantPlugin=seam(org.bukkit.plugin.Plugin.class,(n,a)->{throw new AssertionError("pickup did periodic work at start: "+n);});
        new CarriedRuntime(dormantPlugin,engine(),false,true,true,java.util.Set.of("fixture-survival")).start();
        check(true,"ordinary pickup runtime starts without a scheduler, player polling or world scans");
        var world=seam(org.bukkit.World.class,(n,a)->n.equals("getUID")?OWNER:null);
        var actor=seam(org.bukkit.entity.Player.class,(n,a)->n.equals("getUniqueId")?OWNER:null);
        var snapshot=new AtomicBoolean(false);
        var storedOwner=new AtomicBoolean(false);
        var lobby=new AtomicBoolean(false);
        var active=new AtomicBoolean(false);
        var ownsWorld=new AtomicBoolean(false);
        var throwing=new AtomicBoolean(false);
        var mode=seam(cn.dogserver.warzone.api.WarzoneMode.class,(n,a)->switch(n){
            case "id"->"fixture";
            case "ownsWorld"->{if(throwing.get())throw new IllegalStateException("fixture dependency error");yield ownsWorld.get();}
            case "isActive"->active.get();default->null;
        });
        var state=seam(cn.dogserver.warzone.api.PlayerStateService.class,(n,a)->switch(n){
            case "hasSnapshot"->snapshot.get();
            case "owner"->storedOwner.get()?java.util.Optional.of("arena"):java.util.Optional.empty();
            default->null;
        });
        // Platform deliberately mimics methods that do not report errors from a mode.
        var platform=seam(cn.dogserver.warzone.api.WarzonePlatform.class,(n,a)->switch(n){
            case "isWarzoneWorld"->lobby.get();case "activeMode"->java.util.Optional.empty();
            case "playerStates"->state;default->null;
        });
        java.util.function.BooleanSupplier passes=()->OwnedClaimPickupDomain.outsideCompetitive(actor,world,platform,List.of(mode));
        check(passes.getAsBoolean(),"world and actor known outside the configured competitive modes");
        lobby.set(true);check(!passes.getAsBoolean(),"Warzone lobby closes route");lobby.set(false);
        ownsWorld.set(true);check(!passes.getAsBoolean(),"individual mode's owned world closes route");ownsWorld.set(false);
        active.set(true);check(!passes.getAsBoolean(),"individual active session closes route");active.set(false);
        snapshot.set(true);check(!passes.getAsBoolean(),"unrestored competitive snapshot closes route");snapshot.set(false);
        storedOwner.set(true);check(!passes.getAsBoolean(),"snapshot owner marker closes route");storedOwner.set(false);
        throwing.set(true);check(!passes.getAsBoolean(),"mode error is unknown, never ordinary survival");throwing.set(false);
        check(!OwnedClaimPickupDomain.outsideCompetitive(actor,world,platform,List.of()),"empty mode registry is not authority");
        check(!OwnedClaimPickupDomain.outsideCompetitive(actor,world,platform,List.of(mode,mode)),"ambiguous mode registration is not authority");
    }

    private static void paperCarriedEvents(){
        var tasks=new Runnable[2];
        int[] counts=new int[3];
        var task=seam(org.bukkit.scheduler.BukkitTask.class,(n,a)->{if(n.equals("cancel"))counts[2]++;return null;});
        var scheduler=seam(org.bukkit.scheduler.BukkitScheduler.class,(n,a)->{
            tasks[n.equals("runTaskTimer")?1:0]=(Runnable)a[1];return task;
        });
        var storage=new FakeStorage(empty36());storage.set(35,equipped(INSTANCE,false));
        var inv=seam(org.bukkit.inventory.PlayerInventory.class,(n,a)->switch(n){
            case "getStorageContents"->bukkitList(storage.snapshot()).toArray(org.bukkit.inventory.ItemStack[]::new);
            case "getSize"->41;
            case "getItem"->(int)a[0]<36?bukkit(storage.get((int)a[0])):null;
            case "setItem"->{storage.set((int)a[0],CraftItemStack.asNMSCopy((org.bukkit.inventory.ItemStack)a[1]));yield null;}
            case "getHeldItemSlot"->HELD;default->null;
        });
        var mode=new java.util.concurrent.atomic.AtomicReference<>(org.bukkit.GameMode.SURVIVAL);var tick=new java.util.concurrent.atomic.AtomicInteger(42);var ground=new java.util.concurrent.atomic.AtomicInteger(5);var player=seam(org.bukkit.entity.Player.class,(n,a)->switch(n){
            case "getInventory"->inv;case "getUniqueId"->OWNER;case "isOnline","hasPermission"->true;
            case "isDead"->false;case "getGameMode"->mode.get();
            case "playSound"->{counts[0]++;yield null;}case "stopSound"->{counts[1]++;yield null;}default->null;
        });
        var server=seam(org.bukkit.Server.class,(n,a)->switch(n){
            case "getScheduler"->scheduler;case "isPrimaryThread"->true;case "getCurrentTick"->tick.get();case "getPlayer"->player;default->null;
        });
        var plugin=seam(org.bukkit.plugin.Plugin.class,(n,a)->switch(n){
            case "getServer"->server;case "isEnabled"->true;default->null;
        });
        var engine=engine();
        var proof=new AtomicBoolean(false);
        var port=new NativePickupAdapter(engine,p->NativePickupAdapter.carried(engine,OWNER,new BackpackService.BukkitStorage(p)),
            p->true,(p,l)->proof.get()?INSTANCE:null);
        var listener=new PaperNativePickup(plugin,port);
        var privateDrop=new AtomicBoolean(false);
        var pdc=seam(org.bukkit.persistence.PersistentDataContainer.class,(n,a)->n.equals("isEmpty")?true:null);
        var entityKey=new java.util.concurrent.atomic.AtomicReference<>(INSTANCE_C);var drop=seam(org.bukkit.entity.Item.class,(n,a)->switch(n){
            case "getOwner"->privateDrop.get()?OTHER:null;
            case "getPickupDelay"->0;case "canPlayerPickup","isValid"->true;case "isDead"->false;case "getPersistentDataContainer"->pdc;
            case "getItemStack"->bukkit(apple(ground.get()));case "getLocation"->new org.bukkit.Location(null,0,0,0);
            case "getUniqueId"->entityKey.get();default->null;
        });
        var observe=new org.bukkit.event.entity.EntityPickupItemEvent(player,drop,0);
        var removed=new org.bukkit.event.entity.EntityRemoveEvent(drop,org.bukkit.event.entity.EntityRemoveEvent.Cause.PICKUP);
        listener.observe(observe);storage.set(2,apple(5));listener.removed(removed);
        check(tasks[0]==null&&!observe.isCancelled(),"missing proof preserves native pickup");
        proof.set(true);
        privateDrop.set(true);
        listener.observe(observe);listener.removed(removed);
        check(tasks[0]==null&&!observe.isCancelled(),"private item and its original native behavior untouched");
        privateDrop.set(false);
        var partial=new org.bukkit.event.entity.EntityPickupItemEvent(player,drop,1);
        listener.observe(partial);listener.removed(removed);
        check(tasks[0]!=null&&!partial.isCancelled(),"partial pickup is observational only");tasks[0].run();tasks[0]=null;listener.quit(quitEvent(player));
        int saved=storage.get(2).getCount();for(var game:java.util.List.of(org.bukkit.GameMode.SURVIVAL,org.bukkit.GameMode.CREATIVE)){mode.set(game);ground.set(5);listener.observe(partial);check(tasks[0]!=null,"partial native receipt queued "+game);storage.set(2,apple(saved+5));ground.set(1);tick.incrementAndGet();tasks[0].run();check(storage.get(2).getCount()==saved&&ground.get()==1&&!partial.isCancelled(),"only observed native increase routed in "+game);int rev=(int)NmsMenuData.read(storage.get(35)).revision();tasks[0].run();check(rev==NmsMenuData.read(storage.get(35)).revision(),"partial receipt single use");tasks[0]=null;listener.quit(quitEvent(player));}mode.set(org.bukkit.GameMode.SURVIVAL);ground.set(5);storage.set(35,equipped(INSTANCE,false));
        observe.setCancelled(true);
        listener.observe(observe);listener.removed(removed);
        check(tasks[0]==null&&observe.isCancelled(),"third-party cancellation remains intact");
        observe.setCancelled(false);
        listener.observe(observe);listener.observe(observe);listener.observe(observe);listener.removed(removed);
        check(tasks[0]==null,"same-tick ambiguous entity claims suppress routing");
        listener.quit(quitEvent(player));
        listener.observe(observe);storage.set(2,apple(10));listener.removed(removed);
        check(tasks[0]!=null&&!observe.isCancelled(),"normal complete pickup queues once");
        tasks[0].run();listener.removed(removed);
        check(storage.get(2).getCount()==5&&NmsMenuData.read(storage.get(35)).slots().get(1).getCount()==5,"Paper event delta through Bukkit storage");
        listener.quit(quitEvent(player));
        tasks[0]=null;listener.observe(observe);storage.set(2,apple(10));listener.removed(removed);
        proof.set(false);tasks[0].run();
        check(storage.get(2).getCount()==10&&NmsMenuData.read(storage.get(35)).slots().get(1).getCount()==5,"permission withdrawn before commit keeps native pickup");
        proof.set(true);listener.quit(quitEvent(player));tasks[0]=null;ground.set(2);int baseCount=storage.get(2).getCount();
        listener.observe(observe);storage.set(2,apple(baseCount+2));listener.removed(removed);var batchTask=tasks[0];entityKey.set(UUID.randomUUID());ground.set(3);listener.observe(observe);storage.set(2,apple(baseCount+5));listener.removed(removed);check(tasks[0]==batchTask&&batchTask!=null,"two same-tick native piles schedule one transaction");batchTask.run();check(storage.get(2).getCount()==baseCount&&NmsMenuData.read(storage.get(35)).slots().get(1).getCount()==10,"same-tick pile quantities routed once");
        var music=new cn.bigblackdog.backpacks.upgrades.PaperPortableDisc(plugin,new cn.bigblackdog.backpacks.upgrades.PaperPortableDisc.Port(){
            public cn.bigblackdog.backpacks.upgrades.PaperPortableDisc.Disc disc(org.bukkit.entity.Player p){
                return new cn.bigblackdog.backpacks.upgrades.PaperPortableDisc.Disc(INSTANCE,4,bukkit(new ItemStack(Items.MUSIC_DISC_CAT)));
            }
            public boolean retains(org.bukkit.entity.Player p,UUID id,org.bukkit.Material type){return engine.retainsDisc(storage,OWNER,id,type);}
        });
        music.play(player,INSTANCE,4);
        check(counts[0]==1&&music.isPlaying(OWNER,INSTANCE),"play through owner API");
        tasks[1].run();check(counts[1]==0,"retained during carry");
        music.stop(player);check(counts[1]==1&&counts[2]==1&&!music.isPlaying(OWNER,INSTANCE),"manual stop");
        music.play(player,INSTANCE,4);music.play(player,INSTANCE,4);
        check(counts[1]==2&&counts[0]==3,"single song at a time");
        var root=storage.get(35);storage.set(35,ItemStack.EMPTY);tasks[1].run();
        check(counts[1]==3&&counts[2]==3,"loss stops and cancels");
        storage.set(35,root);music.play(player,INSTANCE,4);music.shutdown();
        check(counts[1]==4&&counts[2]==4&&!music.isPlaying(OWNER,INSTANCE),"shutdown stops playback");
        music.play(player,INSTANCE,4);music.quit(quitEvent(player));
        check(counts[1]==5&&counts[2]==5&&!music.isPlaying(OWNER,INSTANCE),"quit stops playback");
    }
    private static void manualWearChecks(){
        var engine=engine();
        class SlotsFixture implements WearSwap.Slots {
            final List<ItemStack> slots=new ArrayList<>(Collections.nCopies(WearSwap.SIZE,ItemStack.EMPTY));
            ItemStack cursor=ItemStack.EMPTY;
            int writes,failAt;
            boolean ready=true;
            public int hand(){return HELD;}
            public ItemStack get(int slot){return slots.get(slot).copy();}
            public void put(int slot,ItemStack item){slots.set(slot,item.copy());wrote();}
            public ItemStack cursor(){return cursor.copy();}
            public void putCursor(ItemStack item){cursor=item.copy();wrote();}
            public boolean ready(){return ready;}
            void wrote(){if(++writes==failAt)throw new IllegalStateException("fixture write failed");}
        }
        var fixture=new SlotsFixture();
        var bag=equipped(INSTANCE,false);
        var another=equipped(INSTANCE_B,false);
        var armor=new ItemStack(Items.IRON_CHESTPLATE);
        var elytra=new ItemStack(Items.ELYTRA);
        var empty=ItemStack.EMPTY;
        var left=org.bukkit.event.inventory.ClickType.LEFT;
        var right=org.bukkit.event.inventory.ClickType.RIGHT;
        var shift=org.bukkit.event.inventory.ClickType.SHIFT_LEFT;
        var offhand=org.bukkit.event.inventory.ClickType.SWAP_OFFHAND;
        var view=seam(org.bukkit.inventory.InventoryView.class,(name,args)->switch(name){
            case "getType"->org.bukkit.event.inventory.InventoryType.CRAFTING;
            case "convertSlot"->WearSwap.CHEST;
            default->null;
        });
        var ordinary=new org.bukkit.event.inventory.InventoryClickEvent(view,
            org.bukkit.event.inventory.InventoryType.SlotType.ARMOR, 6, left,
            org.bukkit.event.inventory.InventoryAction.NOTHING);
        check(ManualWear.route(ordinary.getRawSlot(),ordinary.getClick(),empty,bag,true)==ManualWear.Action.EQUIP,
            "Paper player inventory ordinary click maps raw chest 6 even if vanilla action is NOTHING");
        check(ManualWear.route(6,right,empty,bag,true)==ManualWear.Action.EQUIP,"ordinary right tap uses same path");
        check(ManualWear.route(6,left,empty,bag,false)==ManualWear.Action.BLOCK,"wear false by default");
        check(ManualWear.route(6,left,armor,bag,true)==ManualWear.Action.BLOCK,"do not replace chestplate");
        check(ManualWear.route(6,right,elytra,bag,true)==ManualWear.Action.BLOCK,"do not replace elytra");
        check(ManualWear.route(6,left,another,bag,true)==ManualWear.Action.BLOCK,"manual route needs empty chest, not another bag");
        check(ManualWear.route(6,left,armor,empty,true)==ManualWear.Action.IGNORE,"normal armor unchanged");
        check(ManualWear.route(5,left,empty,bag,true)==ManualWear.Action.IGNORE,"not helmet/offhand");
        check(ManualWear.route(6,shift,bag,empty,false)==ManualWear.Action.REMOVE,"worn bag can be retrieved when disabled");
        check(ManualWear.route(6,left,bag,empty,true)==ManualWear.Action.REMOVE_CURSOR,"ordinary click takes bag to the cursor");
        check(ManualWear.route(6,offhand,bag,empty,true)==ManualWear.Action.BLOCK,"no alternate chest swap");
        fixture.cursor=bag;
        fixture.slots.set(WearSwap.CHEST,armor);
        check(WearSwap.placeFromCursor(engine,OWNER,fixture,bag)==WearSwap.Status.OCCUPIED&&fixture.writes==0
            &&ItemStack.matches(fixture.get(WearSwap.CHEST),armor),"occupied chest refuses before writes");
        fixture.slots.set(WearSwap.CHEST,empty);
        fixture.ready=false;
        check(WearSwap.placeFromCursor(engine,OWNER,fixture,bag)==WearSwap.Status.BUSY&&fixture.writes==0,
            "blocked live context does not write");
        fixture.ready=true;
        var recipient=new SlotsFixture();recipient.cursor=bag;
        check(WearSwap.placeFromCursor(engine,OTHER,recipient,bag)==WearSwap.Status.OK&&recipient.cursor.isEmpty(),
            "recipient can wear physical bag from cursor");
        check(WearSwap.placeFromCursor(engine,OWNER,fixture,another)==WearSwap.Status.DENIED&&fixture.writes==0,
            "operation rejects changed cursor");
        var heldLease=engine.open(OWNER,new FakeStorage(single(bag)));
        check(heldLease.ok()&&WearSwap.placeFromCursor(engine,OWNER,fixture,bag)==WearSwap.Status.BUSY&&fixture.writes==0,
            "equipment refused while owner has backpack menu lease");
        engine.close(heldLease.session());
        fixture.failAt=2;
        check(WearSwap.placeFromCursor(engine,OWNER,fixture,bag)==WearSwap.Status.UNCHANGED
            &&ItemStack.matches(fixture.cursor(),bag)&&fixture.get(WearSwap.CHEST).isEmpty(),
            "equipment write failure restores cursor and empty armor slot");
        check(WearSwap.placeFromCursor(engine,OWNER,fixture,bag)==WearSwap.Status.OK&&fixture.cursor().isEmpty(),
            "equipment writes chest once and consumes authoritative cursor");
        var dressed=fixture.get(WearSwap.CHEST);
        check(dressed.has(DataComponents.EQUIPPABLE)&&ItemStack.matches(NmsMenuData.undress(dressed),bag),
            "valid unwear restores exact bag payload and item components");
        check(WearSwap.placeFromCursor(engine,OWNER,fixture,bag)==WearSwap.Status.OCCUPIED,
            "repeated placement does not replace equipment or write another copy");
        for(int i=0;i<36;i++)fixture.slots.set(i,stone(64));
        check(WearSwap.run(engine,OWNER,fixture,false)==WearSwap.Status.FULL
            &&ItemStack.matches(fixture.get(WearSwap.CHEST),dressed),"full player inventory retains worn bag");
        fixture.slots.set(35,empty);
        check(WearSwap.run(engine,OWNER,fixture,false)==WearSwap.Status.OK&&fixture.get(WearSwap.CHEST).isEmpty()
            &&ItemStack.matches(fixture.get(35),bag)&&fixture.cursor().isEmpty(),
            "take off puts bag in open persistent storage slot, not volatile cursor");
    }

    private static void wearAndResources(){
        var plugin=seam(org.bukkit.plugin.Plugin.class,(name,args)->name.equals("getName")?"DogBackpacksIntegration":null);
        var event=new net.momirealms.craftengine.bukkit.api.event.AsyncExternalItemModelsCollectEvent(
            net.momirealms.craftengine.core.util.MinecraftVersion.V26_3);
        new ModelBindings(plugin).collect(event);
        var models=event.freeze().get("DogBackpacksIntegration");
        check(models!=null&&models.size()==6,"actual CraftEngine 26.11 event collected six models");
        var actor=engine();
        class Wardrobe implements WearSwap.Slots{
            List<ItemStack> items=new ArrayList<>(Collections.nCopies(41,ItemStack.EMPTY));
            int writes,failAt;boolean ready=true;
            public int hand(){return HELD;}
            public ItemStack get(int i){return items.get(i).copy();}
            public void put(int i,ItemStack stack){items.set(i,stack.copy());if(++writes==failAt)throw new IllegalStateException("fixture failure");}
            public boolean ready(){return ready;}
        }
        var w=new Wardrobe();
        var original=equipped(INSTANCE,false);
        w.items.set(HELD,original);
        w.items.set(38,new ItemStack(Items.ELYTRA));
        check(WearSwap.run(actor,OWNER,w,true)==WearSwap.Status.OCCUPIED&&w.writes==0,"elytra is never displaced");
        w.items.set(38,ItemStack.EMPTY);w.items.set(40,original.copy());
        check(WearSwap.run(actor,OWNER,w,true)==WearSwap.Status.DENIED&&w.writes==0,"duplicate offhand identity");
        w.items.set(40,ItemStack.EMPTY);w.ready=false;
        check(WearSwap.run(actor,OWNER,w,true)==WearSwap.Status.BUSY&&w.writes==0,"blocked context");
        w.ready=true;
        var transferredWear=new Wardrobe();transferredWear.items.set(HELD,original.copy());
        check(WearSwap.run(actor,OTHER,transferredWear,true)==WearSwap.Status.OK,"recipient can wear held backpack");
        var open=actor.open(OWNER,new FakeStorage(single(original)));
        check(open.ok()&&WearSwap.run(actor,OWNER,w,true)==WearSwap.Status.BUSY&&w.writes==0,"menu lease blocks equipment changes");
        actor.close(open.session());
        w.failAt=2;
        check(WearSwap.run(actor,OWNER,w,true)==WearSwap.Status.UNCHANGED&&ItemStack.matches(original,w.get(HELD))&&w.get(38).isEmpty(),"second write rollback verified");
        check(WearSwap.run(actor,OWNER,w,true)==WearSwap.Status.OK&&w.get(HELD).isEmpty(),"equip legacy root in real chest index");
        var chest=w.get(38);
        var gear=chest.get(DataComponents.EQUIPPABLE);
        check(gear.slot()==net.minecraft.world.entity.EquipmentSlot.CHEST&&!gear.damageOnHurt()&&!gear.dispensable()&&!gear.swappable(),"non-damaging chest component");
        check(original.get(DataComponents.CUSTOM_DATA).equals(chest.get(DataComponents.CUSTOM_DATA))
            &&original.get(DataComponents.CONTAINER).equals(chest.get(DataComponents.CONTAINER)),"contents owner generation dye locks memory token and disc exact");
        check(roundTrip(single(chest),"wearable chest"),"chest components survive NBT codec");
        w.items.set(HELD,equipped(INSTANCE_B,false));
        check(WearSwap.run(actor,OWNER,w,true)==WearSwap.Status.OK&&ItemStack.matches(w.get(HELD),original)
            &&NmsMenuData.read(w.get(38)).instance().equals(INSTANCE_B),"exchange two owned bags");
        for(int i=0;i<36;i++)if(i!=HELD)w.items.set(i,stone(64));
        var second=w.get(38);
        check(WearSwap.run(actor,OWNER,w,false)==WearSwap.Status.FULL&&ItemStack.matches(second,w.get(38)),"full inventory retains equipped bag");
        w.items.set(35,ItemStack.EMPTY);
        check(WearSwap.run(actor,OWNER,w,false)==WearSwap.Status.OK&&ItemStack.matches(NmsMenuData.undress(second),w.get(35))&&w.get(38).isEmpty(),"remove into sole free regular slot");
        check(WearSwap.run(actor,OWNER,w,false)==WearSwap.Status.DENIED,"second remove gives nothing");
        check(w.get(35).has(DataComponents.EQUIPPABLE)&&w.get(HELD).has(DataComponents.EQUIPPABLE),"both carried bags remain eligible for the real chest slot");
        var inv=seam(org.bukkit.inventory.PlayerInventory.class,(n,a)->switch(n){
            case "getHeldItemSlot"->HELD;
            case "getItem"->bukkit(w.get((int)a[0]));
            case "setItem"->{w.put((int)a[0],CraftItemStack.asNMSCopy((org.bukkit.inventory.ItemStack)a[1]));yield null;}
            default->null;
        });
        org.bukkit.entity.Player[] wearOwner=new org.bukkit.entity.Player[1];var view=seam(org.bukkit.inventory.InventoryView.class,(n,a)->n.equals("getType")?org.bukkit.event.inventory.InventoryType.CRAFTING:n.equals("getPlayer")?wearOwner[0]:null);
        var player=seam(org.bukkit.entity.Player.class,(n,a)->switch(n){
            case "getUniqueId"->OWNER;case "getInventory"->inv;case "getOpenInventory"->view;
            case "isOnline","hasPermission"->true;case "isDead"->false;case "getGameMode"->org.bukkit.GameMode.SURVIVAL;
            case "getItemOnCursor"->CraftItemStack.asBukkitCopy(ItemStack.EMPTY);default->null;
        });
        wearOwner[0]=player;check(WearSwap.command(actor,player,true,false)==WearSwap.Status.DENIED&&w.get(38).isEmpty(),"wear command off by default");
        check(WearSwap.command(actor,player,true,true)==WearSwap.Status.OK&&w.get(HELD).isEmpty()&&ItemStack.matches(w.get(38),chest),"wear command through PlayerInventory");
        check(WearSwap.command(actor,player,false,false)==WearSwap.Status.OK&&w.get(38).isEmpty()&&ItemStack.matches(w.get(HELD),original),"unwear recovery even when disabled");
        check(WearSwap.command(actor,player,true,true)==WearSwap.Status.OK,"repeat after safe removal");
        w.failAt=w.writes+2;
        check(WearSwap.command(actor,player,false,true)==WearSwap.Status.UNCHANGED&&ItemStack.matches(w.get(38),chest)&&w.get(HELD).isEmpty(),"remove rollback retains chest");
        var south=BackProjection.anchor(new org.bukkit.Location(null,1,2,3),0,false);
        var west=BackProjection.anchor(new org.bukkit.Location(null,1,2,3),90,true);
        check(south.getZ()<3&&west.getX()>1&&west.getY()<south.getY(),"body yaw and crouch anchor");
        // One authoritative position/yaw, including wrap and negatives; these are not rendered client tests.
        for(int playerYaw:new int[]{0,90,180,270,-90,359}){
            var at=BackProjection.anchor(new org.bukkit.Location(null,0,0,0),playerYaw,false);
            double r=Math.toRadians(playerYaw);
            check(Math.abs(at.getX()-ModelProjection.BACK_OFFSET*Math.sin(r))<0.00001
                &&Math.abs(at.getZ()+ModelProjection.BACK_OFFSET*Math.cos(r))<0.00001
                &&at.getYaw()==playerYaw+180f,"worn outer pocket must face away without moving the model, yaw="+playerYaw);
        }
        var projectionWorld=seam(org.bukkit.World.class,(n,a)->n.equals("getUID")?OWNER:null);
        var otherProjectionWorld=seam(org.bukkit.World.class,(n,a)->n.equals("getUID")?INSTANCE:null);
        for(var tier:MenuRules.Tier.values()){
            for(int front=0;front<4;front++){
                var placedView=new PlacedBackpackVisual.CommittedView(INSTANCE,5,
                    new cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Site(OWNER,-17,65,23),tier,front);
                var at=placedView.anchor(projectionWorld);
                check(at.getWorld()==projectionWorld&&at.getX()==-16.5d&&at.getY()==65.5d&&at.getZ()==23.5d
                    &&at.getYaw()==(front+2)%4*90f,"ground bounded anchor "+tier+" "+front);
            }
        }
        var placedView=new PlacedBackpackVisual.CommittedView(INSTANCE,5,
            new cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.Site(OWNER,-17,65,23),MenuRules.Tier.LEATHER,1);
        boolean refused=false;
        try{placedView.anchor(otherProjectionWorld);}catch(IllegalArgumentException wrong){refused=true;}
        check(refused,"cross-world committed projection refused");
        refused=false;
        try{new PlacedBackpackVisual.CommittedView(INSTANCE,5,placedView.site(),MenuRules.Tier.LEATHER,4);}
        catch(IllegalArgumentException wrong){refused=true;}
        check(refused,"out of range facing refused");
        var worn=ModelProjection.scale(ModelProjection.WORN_SCALE);
        check(worn.getScale().x()==worn.getScale().y()&&worn.getScale().y()==worn.getScale().z()
            &&worn.getTranslation().lengthSquared()==0f,"projection transformation is uniform inert scale");
        NmsMenuData.models(true);
        try{
            for(var tier:MenuRules.Tier.values()){
                var root=NmsMenuData.create(tier,OWNER,INSTANCE);
                var visual=NmsMenuData.projection(tier);
                var mapping=models.get(tier.ordinal());
                check(mapping.itemModel().toString().equals(root.get(DataComponents.ITEM_MODEL).toString())
                    &&mapping.baseItem().toString().equals(BuiltInRegistries.ITEM.getKey(root.getItem()).toString()),tier+" exact base and item_model binding");
                check(!visual.has(DataComponents.CUSTOM_DATA)&&!visual.has(DataComponents.CONTAINER)
                    &&!visual.has(DataComponents.EQUIPPABLE)&&!NmsMenuData.mightBeBackpack(visual)
                    &&visual.get(DataComponents.ITEM_MODEL).equals(root.get(DataComponents.ITEM_MODEL)),tier+" render copy is inert");
                check(roundTrip(single(NmsMenuData.dress(root,tier)),tier.name()),tier+" wearable NBT");
            }
        }finally{NmsMenuData.models(false);}
    }
    private static List<Integer> equalityFixtureEmptySlots(List<ItemStack> contents, MenuRules.Profile profile){
        return java.util.stream.IntStream.range(0,contents.size()).filter(i->contents.get(i).isEmpty()&&!profile.locked().contains(i)&&!profile.remembered().containsKey(i)).boxed().toList();
    }
    private static void chestGestures(){
        var e=engine();
        var root=withProfile(NmsMenuData.create(MenuRules.Tier.GOLD,OWNER,INSTANCE),new int[]{2},3,"minecraft:apple");
        var s=new FakeStorage(single(root,stone(62),apple(9)));
        var session=e.open(OTHER,s).session();
        var one=cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture.Kind.DRAG_ONE;
        var even=cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture.Kind.DRAG_EVEN;
        var collect=cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture.Kind.COLLECT;
        var swap=cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture.Kind.SWAP;
        java.util.function.BiFunction<cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture.Kind,List<Integer>,BackpackEngine.Result> apply=(kind,slots)->
                e.gesture(session,s,new cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture(kind,slots,-1),e.snapshot(session,s),s.cursor());
        s.cursor(stone(10)); check(apply.apply(one,List.of(45,46,100)).ok(),"right drag crosses page two and player inventory");
        check(s.cursor().getCount()==7&&bagOf(s.get(HELD)).get(45).getCount()==1&&bagOf(s.get(HELD)).get(46).getCount()==1&&s.get(0).getCount()==63,"one per slot, preserving cursor");
        check(apply.apply(even,List.of(45,46,100,3)).ok(),"even drag skips nonmatching reservation");
        check(s.cursor().getCount()==2&&bagOf(s.get(HELD)).get(45).getCount()==3&&bagOf(s.get(HELD)).get(46).getCount()==3&&s.get(0).getCount()==64&&bagOf(s.get(HELD)).get(3).isEmpty(),"even split floor plus native cap and remainder");
        var snapshot=e.snapshot(session,s);
        check(!apply.apply(one,List.of(108)).ok()&&!apply.apply(one,List.of(2)).ok(),"held slot and fixed slots immutable");
        s.cursor(NmsMenuData.create(MenuRules.Tier.GOLD,OWNER,INSTANCE_B));check(!apply.apply(one,List.of(45)).ok(),"bag cannot be dragged inside");
        s.cursor(stone(2));s.failCursor=true;check(!apply.apply(one,List.of(45,46)).ok()&&s.cursor().getCount()==2&&sameList(snapshot.player(),s.snapshot()),"aborted drag rolls back every touched slot and cursor");
        check(apply.apply(collect,List.of(100,45,46)).ok()&&s.cursor().getCount()==64&&s.get(0).getCount()==8&&bagOf(s.get(HELD)).get(45).isEmpty(),"double click collects partial stacks first, no overflow");
        check(!e.gesture(session,s,new cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture(one,List.of(47),-1),snapshot,stone(2)).ok(),"stale snapshot cannot write");
        s.cursor(ItemStack.EMPTY);
        var hot=new cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture(swap,List.of(45),1);
        check(e.gesture(session,s,hot,e.snapshot(session,s),ItemStack.EMPTY).ok()&&s.get(1).isEmpty()&&bagOf(s.get(HELD)).get(45).getCount()==9,"hotbar number key deposits entire native stack");
        check(e.gesture(session,s,hot,e.snapshot(session,s),ItemStack.EMPTY).ok()&&s.get(1).getCount()==9&&bagOf(s.get(HELD)).get(45).isEmpty(),"repeat key takes stack back");
        s.cursor(new ItemStack(Items.SNOWBALL,13));
        check(apply.apply(even,List.of(0,1,4)).ok()&&s.cursor().getCount()==1&&bagOf(s.get(HELD)).get(1).getCount()==4,"left drag divides 13 into four each plus one");
        check(roundTrip(s.snapshot(),"drag/collect/swap"),"new root survives reload with exact contents");
        e.close(session);
    }
    private static void cursorChecks(){
        chestGestures();
        var engine=engine();
        var root=withProfile(NmsMenuData.create(MenuRules.Tier.LEATHER,OWNER,INSTANCE),new int[]{2},3,"minecraft:apple");
        var s=new FakeStorage(single(root,stone(60),apple(10),ItemStack.EMPTY,clock(1)));
        var session=engine.open(OWNER,s).session();
        var take=request(MenuRules.Action.TAKE,0,false);var deposit=request(MenuRules.Action.DEPOSIT,0,false);
        for(var click:List.of(org.bukkit.event.inventory.ClickType.LEFT,org.bukkit.event.inventory.ClickType.RIGHT))
            check(cn.bigblackdog.backpacks.menu.PaperMenuUi.cursorAction(click,take)&&cn.bigblackdog.backpacks.menu.PaperMenuUi.cursorAction(click,deposit),"cursor action "+click);
        for(var click:List.of(org.bukkit.event.inventory.ClickType.SHIFT_LEFT,org.bukkit.event.inventory.ClickType.SHIFT_RIGHT))
            check(!cn.bigblackdog.backpacks.menu.PaperMenuUi.cursorAction(click,take)&&!cn.bigblackdog.backpacks.menu.PaperMenuUi.cursorAction(click,deposit),"quick move "+click);
        check(engine.cursor(session,s,0,deposit,false,stone(60),ItemStack.EMPTY).ok()&&s.get(0).isEmpty()&&s.cursor().getCount()==60
            &&engine.snapshot(session,s).bag().get(0).isEmpty(),"ordinary left picks up sixty without auto deposit");
        check(!engine.cursor(session,s,0,request(MenuRules.Action.TAKE,2,false),false,ItemStack.EMPTY,s.cursor()).ok(),"locked target protected");
        check(!engine.cursor(session,s,0,request(MenuRules.Action.TAKE,3,false),false,ItemStack.EMPTY,s.cursor()).ok(),"memory mismatch protected");
        check(engine.cursor(session,s,0,take,true,ItemStack.EMPTY,s.cursor()).ok()&&s.cursor().getCount()==59
                &&engine.snapshot(session,s).bag().get(0).getCount()==1,"right places one");
        check(engine.cursor(session,s,1,take,false,stone(1),s.cursor()).ok()&&s.cursor().isEmpty()
                &&engine.snapshot(session,s).bag().get(0).getCount()==60,"left merges rest");
        s.failCursor=true;
        check(!engine.cursor(session,s,2,take,true,stone(60),s.cursor()).ok()&&s.cursor().isEmpty()
                &&engine.snapshot(session,s).bag().get(0).getCount()==60,"cursor write rollback");
        check(engine.cursor(session,s,2,take,true,stone(60),s.cursor()).ok()&&s.cursor().getCount()==30
                &&engine.snapshot(session,s).bag().get(0).getCount()==30,"right picks up half");
        check(engine.cursor(session,s,3,request(MenuRules.Action.DEPOSIT,1,false),false,apple(10),s.cursor()).ok()
                &&s.cursor().is(Items.APPLE)&&s.get(1).getCount()==30,"swap player slot");
        check(engine.cursor(session,s,3,deposit,false,ItemStack.EMPTY,s.cursor()).ok()&&s.get(0).getCount()==10&&s.cursor().isEmpty(),"place in empty bottom");
        check(!engine.cursor(session,s,3,request(MenuRules.Action.DEPOSIT,3,false),false,clock(1),s.cursor()).ok(),"service clock protected");
        check(!engine.cursor(session,s,3,request(MenuRules.Action.DEPOSIT,HELD,false),false,s.get(HELD),s.cursor()).ok(),"root slot protected");
        check(engine.submit(session,s,3,take).ok()&&s.get(1).getCount()==60&&s.cursor().isEmpty(),"shift takes remaining stack");
        var names=List.of("背包","铜制背包","铁制背包","金制背包","钻石背包","下界合金背包");
        for(var tier:MenuRules.Tier.values()){
            var stack=NmsMenuData.create(tier,OWNER,INSTANCE_B);var name=stack.get(DataComponents.CUSTOM_NAME);
            check(name.getString().equals(names.get(tier.ordinal()))&&!name.getStyle().isItalic()&&stack.getOrDefault(DataComponents.LORE,ItemLore.EMPTY).lines().isEmpty(),"plain title "+tier);
        }
        for(var kind:CarriedModules.Kind.values()){
            var token=CarriedModules.token(kind);
            check(token.get(DataComponents.CUSTOM_NAME).getString().equals(kind==CarriedModules.Kind.PICKUP?"拾取升级":"磁铁升级")&&token.getOrDefault(DataComponents.LORE,ItemLore.EMPTY).lines().isEmpty(),"upgrade name "+kind);
            token.set(DataComponents.CUSTOM_NAME,Component.literal(kind==CarriedModules.Kind.PICKUP?"普通拾取模块":"磁铁模块"));
            check(CarriedModules.canonical(token)==kind,"exact legacy upgrade "+kind);
        }
    }
    private static void paidMenuUpgrade(){
        for(var route:BackpackRecipes.Route.values()){
            if(route.from==null)continue;
            var engine=engine();
            UUID id=UUID.randomUUID();
            var root=NmsMenuData.create(route.from,OWNER,id);
            var inBag=new ArrayList<>(Collections.nCopies(route.from.slots,ItemStack.EMPTY));
            inBag.set(route.from.slots-1,stone(19));
            root.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(inBag));
            var f=new FakeStorage(single(root));
            var material=route.ingredient('X');
            int needed=route.definition.materialCount();
            f.slots.set(0,new ItemStack(material,1));
            if(needed>1)f.slots.set(9,new ItemStack(material,needed-1+3));
            if(route.definition.smithing())f.slots.set(1,new ItemStack(route.ingredient('T'),2));
            var custom=new ItemStack(material,7);
            custom.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("fixture custom stack"));
            f.slots.set(2,custom);
            var open=engine.open(OWNER,f);
            check(open.ok(),"paid upgrade opens valid "+route+" "+open.detail());
            var upgrade=engine.menuUpgrade(open.session(),f,0,route.definition,f.snapshot(),()->true);
            check(upgrade.ok()&&upgrade.moved()==needed+(route.definition.smithing()?1:0)&&upgrade.revision()==1,
                "paid upgrade consumes exactly registered ingredients "+route);
            var after=NmsMenuData.read(f.get(HELD));
            check(after.profile().tier()==route.to&&after.instance().equals(id)&&after.owner().equals(OWNER)
                &&ItemStack.matches(after.slots().get(route.from.slots-1),stone(19))
                &&after.slots().subList(route.from.slots,route.to.slots).stream().allMatch(ItemStack::isEmpty),
                "paid upgrade retains owner, bag ID, occupied tail and empty new slots "+route);
            check(f.get(0).isEmpty()&&ItemStack.matches(f.get(2),custom)
                &&(needed<=1||f.get(9).getCount()==3)
                &&(!route.definition.smithing()||f.get(1).getCount()==1),"exact debit leaves custom or excess items unchanged "+route);
            int writes=f.setCalls;
            expectRefusal(engine.menuUpgrade(open.session(),f,0,route.definition,f.snapshot(),()->true),
                BackpackEngine.Refusal.STALE,"second stale click refuses "+route);
            check(writes==f.setCalls,"repeated upgrade wrote nothing "+route);
            engine.close(open.session());
        }
        var engine=engine();
        var bag=NmsMenuData.create(MenuRules.Tier.LEATHER,OWNER,INSTANCE);
        var lacks=new FakeStorage(single(bag));
        lacks.slots.set(0,new ItemStack(Items.COPPER_INGOT,7));
        var tagged=new ItemStack(Items.COPPER_INGOT,2);
        tagged.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("not standard"));
        lacks.slots.set(1,tagged);
        var under=engine.open(OWNER,lacks);
        var saved=lacks.snapshot();
        expectRefusal(engine.menuUpgrade(under.session(),lacks,0,cn.bigblackdog.backpacks.menu.CapacityRecipes.COPPER,saved,()->true),
            BackpackEngine.Refusal.EMPTY,"custom components do not pay and too few ordinary ingots refuse");
        check(lacks.setCalls==0&&sameList(saved,lacks.snapshot()),"shortfall leaves the whole inventory unchanged");
        engine.close(under.session());
        var staged=new FakeStorage(single(bag));
        staged.slots.set(0,new ItemStack(Items.COPPER_INGOT,3));
        staged.slots.set(9,new ItemStack(Items.COPPER_INGOT,5));
        var post=engine.open(OWNER,staged);var before=staged.snapshot();
        expectRefusal(engine.menuUpgrade(post.session(),staged,0,cn.bigblackdog.backpacks.menu.CapacityRecipes.COPPER,before,()->false),
            BackpackEngine.Refusal.INVALID_REQUEST,"permission denied before any debit");
        var permissionChecks=new int[]{0};
        expectRefusal(engine.menuUpgrade(post.session(),staged,0,cn.bigblackdog.backpacks.menu.CapacityRecipes.COPPER,before,()->++permissionChecks[0]==1),
            BackpackEngine.Refusal.STALE,"permission revoked before commit");
        staged.cursor(stone(1));
        expectRefusal(engine.menuUpgrade(post.session(),staged,0,cn.bigblackdog.backpacks.menu.CapacityRecipes.COPPER,before,()->true),
            BackpackEngine.Refusal.STALE,"held cursor prevents unexpected transaction");
        staged.cursor(ItemStack.EMPTY);
        check(staged.setCalls==0&&sameList(before,staged.snapshot()),"permission/cursor changes write nothing");
        staged.failOnCall=3; // first ingredient and root write occur before second ingredient reaches storage
        expectRefusal(engine.menuUpgrade(post.session(),staged,0,cn.bigblackdog.backpacks.menu.CapacityRecipes.COPPER,before,()->true),
            BackpackEngine.Refusal.WRITE_FAILED,"third slot write failure triggers rollback");
        check(staged.setCalls>=6&&sameList(before,staged.snapshot())&&post.session().revision()==0,
            "rollback restores even the already-promoted root and debited material");
        check(engine.menuUpgrade(post.session(),staged,0,cn.bigblackdog.backpacks.menu.CapacityRecipes.COPPER,staged.snapshot(),()->true).ok(),
            "after verified rollback one lawful retry succeeds");
        engine.close(post.session());
    }

    private static void nativeUpgradeStations(){
        var plugin=seam(org.bukkit.plugin.Plugin.class,(n,a)->null);
        var rules=new MenuRules<ItemStack>(NmsMenuData.items(x->false,(x,t)->false,x->true));
        var service=new BackpackService(plugin,engine(),rules);
        var root=NmsMenuData.create(MenuRules.Tier.LEATHER,OWNER,INSTANCE);
        var seized=new int[]{0};
        var inv=seam(org.bukkit.inventory.PlayerInventory.class,(n,a)->{
            if(n.equals("getItemInMainHand")){seized[0]++;return bukkit(root);}
            return null;
        });
        var crouch=new AtomicBoolean();
        var viewer=seam(org.bukkit.entity.Player.class,(n,a)->switch(n){
            case "getUniqueId"->OWNER;case "getInventory"->inv;case "isSneaking"->crouch.get();default->null;
        });
        for(var material:List.of(org.bukkit.Material.CRAFTING_TABLE,org.bukkit.Material.SMITHING_TABLE)){
            var block=seam(org.bukkit.block.Block.class,(n,a)->n.equals("getType")?material:null);
            var event=new org.bukkit.event.player.PlayerInteractEvent(viewer,org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                bukkit(root),block,org.bukkit.block.BlockFace.UP,org.bukkit.inventory.EquipmentSlot.HAND);
            service.onPlayerInteract(event);
            check(seized[0]==0&&!event.isCancelled()&&event.useInteractedBlock()!=org.bukkit.event.Event.Result.DENY,
                "real listener leaves native station click alone: "+material);
            crouch.set(true);
            check(!BackpackService.opensNativeUpgradeStation(event),"crouch does not go to native station: "+material);
            crouch.set(false);
        }
        var chest=seam(org.bukkit.block.Block.class,(n,a)->n.equals("getType")?org.bukkit.Material.CHEST:null);
        var chestClick=new org.bukkit.event.player.PlayerInteractEvent(viewer,org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
            bukkit(root),chest,org.bukkit.block.BlockFace.UP,org.bukkit.inventory.EquipmentSlot.HAND);
        check(!BackpackService.opensNativeUpgradeStation(chestClick),"other blocks keep prior right-click routing");
    }

    private static void pickupCraftRoutes(){
        var plugin=seam(org.bukkit.plugin.Plugin.class,(n,a)->"namespace".equals(n)?"dogbackpacksintegration":null);
        var permit=new java.util.concurrent.atomic.AtomicBoolean(true);
        var recipes=new CarriedModuleRecipes(plugin,p->permit.get());
        var registered=new ArrayList<org.bukkit.inventory.Recipe>();
        var p=seam(org.bukkit.entity.Player.class,(n,a)->switch(n){case "getUniqueId"->OWNER;case "getGameMode"->org.bukkit.GameMode.SURVIVAL;default->null;});
        check(!recipes.showGuide(p,key->{throw new AssertionError("disabled listener must not query server recipes");}),
            "off by default: no recipe availability queries or pickup crafting guide");
        var map=net.minecraft.world.item.crafting.RecipeMap.createEmpty();
        recipes.register(r->{registered.add(r);map.addRecipe(org.bukkit.craftbukkit.inventory.CraftShapedRecipe.fromBukkitRecipe(
                (org.bukkit.inventory.ShapedRecipe)r).toMinecraftRecipe());return true;});
        check(registered.size()==2&&map.values().size()==2,"only actionable blank and pickup recipes");
        check(recipes.showGuide(p,key->true),"authorized opted-in player with both registered recipes sees guide");
        check(!recipes.showGuide(p,key->!key.getKey().equals("upgrade_base")),
            "recipe removed from Paper invalidates the guide even when the player is authorized");
        permit.set(false);
        check(!recipes.showGuide(p,key->true),"out-of-scope or permission-revoked player does not see recipe guide");
        permit.set(true);
        var output=new org.bukkit.inventory.ItemStack[1]; var grid=new ArrayList<ItemStack>();
        var current=new org.bukkit.inventory.Recipe[1];
        var inv=seam(org.bukkit.inventory.CraftingInventory.class,(n,a)->switch(n){
            case "getMatrix"->bukkitList(grid).toArray(org.bukkit.inventory.ItemStack[]::new);
            case "getRecipe"->current[0]; case "setResult"->{output[0]=(org.bukkit.inventory.ItemStack)a[0];yield null;}
            case "getResult"->output[0];default->null;});
        var view=seam(org.bukkit.inventory.InventoryView.class,(n,a)->switch(n){case "getTopInventory"->inv;
            case "getPlayer"->p;case "getItem"->output[0];case "convertSlot"->0;default->null;});
        for(var r:CarriedModuleRecipes.Route.values()){
            grid.clear();for(var row:r.rows)for(char c:row.toCharArray())grid.add(CarriedModuleRecipes.ingredient(c));
            var input=net.minecraft.world.item.crafting.CraftingInput.of(3,3,grid);
            check(map.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,input,null).anyMatch(
                    h->h.id().identifier().getPath().equals(r.id)),"Paper RecipeMap matches official layout "+r.id);
            current[0]=registered.get(r.ordinal());output[0]=bukkit(CarriedModuleRecipes.output(r));
            final var original=output[0].clone();var preview=new org.bukkit.event.inventory.PrepareItemCraftEvent(inv,view,false);
            recipes.preview(preview);check(original.equals(output[0]),"Paper prepare kept exact canonical result "+r.id);
            var click=new org.bukkit.event.inventory.CraftItemEvent(current[0],view,
                    org.bukkit.event.inventory.InventoryType.SlotType.RESULT,0,org.bukkit.event.inventory.ClickType.LEFT,
                    org.bukkit.event.inventory.InventoryAction.PICKUP_ALL);
            recipes.take(click);check(!click.isCancelled()&&grid.get(4).getCount()==1,"native takes are permitted, no manual debit "+r.id);
            permit.set(false);recipes.take(click);check(click.isCancelled(),"revalidate rights at native take "+r.id);
            recipes.preview(preview);check(output[0]==null,"denied preview clears result "+r.id);permit.set(true);
            recipes.preview(preview);check(output[0]==null,"do not recreate another listener's suppressed result "+r.id);
            output[0]=original;
            grid.get(4).set(DataComponents.CUSTOM_NAME,Component.literal("other item"));
            check(!map.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,net.minecraft.world.item.crafting.CraftingInput.of(3,3,grid),null)
                    .anyMatch(h->h.id().identifier().getPath().equals(r.id)),"native exact matcher rejects unrelated custom ingredient "+r.id);
            recipes.preview(preview);check(output[0]==null,"server-side grid validation independently rejects custom ingredient "+r.id);
            grid.set(4,CarriedModuleRecipes.ingredient(r.rows[1].charAt(1)));output[0]=bukkit(new ItemStack(Items.STICK));
            recipes.preview(preview);check(output[0]==null,"unexpected result never treated as paid module "+r.id);
        }
        check(CarriedModules.canonical(CarriedModuleRecipes.output(CarriedModuleRecipes.Route.PICKUP))==CarriedModules.Kind.PICKUP,
                "survival crafted token is accepted by existing module installer");
        current[0]=null;grid.clear();for(int i=0;i<9;i++)grid.add(CarriedModuleRecipes.blank());
        output[0]=bukkit(new ItemStack(Items.MUSIC_DISC_5));recipes.preview(new org.bukkit.event.inventory.PrepareItemCraftEvent(inv,view,false));
        check(output[0]==null,"normal disc recipe cannot eat blank upgrades");
        grid.clear();for(int i=0;i<9;i++)grid.add(new ItemStack(Items.DISC_FRAGMENT_5));
        output[0]=bukkit(new ItemStack(Items.MUSIC_DISC_5));recipes.preview(new org.bukkit.event.inventory.PrepareItemCraftEvent(inv,view,false));
        check(output[0]!=null,"vanilla disc crafting untouched");
        var vanilla=new org.bukkit.inventory.ShapedRecipe(org.bukkit.NamespacedKey.minecraft("prismarine"),
            bukkit(new ItemStack(Items.PRISMARINE)));
        current[0]=vanilla;
        grid.clear();for(int i=0;i<9;i++)grid.add(new ItemStack(Items.PRISMARINE_SHARD));
        grid.set(0,CarriedModules.token(CarriedModules.Kind.PICKUP));
        var disabled=new CarriedModuleRecipes(plugin,p2->{throw new AssertionError("guard is not crafting authorization");});
        output[0]=vanilla.getResult();
        disabled.preview(new org.bukkit.event.inventory.PrepareItemCraftEvent(inv,view,false));
        check(output[0]==null,"manual crafting cannot misconsume a legacy pickup token even when pilot is off");
        output[0]=vanilla.getResult();
        var manual=new org.bukkit.event.inventory.CraftItemEvent(vanilla,view,
            org.bukkit.event.inventory.InventoryType.SlotType.RESULT,0,org.bukkit.event.inventory.ClickType.LEFT,
            org.bukkit.event.inventory.InventoryAction.PICKUP_ALL);
        disabled.take(manual);check(manual.isCancelled(),"preexisting clicked result cannot consume a marked token");
        grid.set(0,new ItemStack(Items.PRISMARINE_SHARD));
        manual.setCancelled(false);disabled.take(manual);check(!manual.isCancelled(),"ordinary manual shards unchanged");
        var stack=new org.bukkit.inventory.ItemStack[9];
        var reads=new int[1];
        var crafterInv=seam(org.bukkit.inventory.Inventory.class,(n,a)->"getContents".equals(n)?stack:null);
        var crafter=seam(org.bukkit.block.Crafter.class,(n,a)->"getInventory".equals(n)?crafterInv:null);
        var block=seam(org.bukkit.block.Block.class,(n,a)->{
            if(n.equals("getState")){
                reads[0]++;
                if(a==null||a.length!=1||!Boolean.FALSE.equals(a[0]))throw new AssertionError("unnecessary block snapshot");
                return crafter;
            }
            return null;
        });
        var auto=new org.bukkit.event.block.CrafterCraftEvent(block,vanilla,vanilla.getResult());
        stack[0]=bukkit(CarriedModules.token(CarriedModules.Kind.PICKUP));
        disabled.automated(auto);
        check(auto.isCancelled()&&reads[0]==1,"legacy pickup cannot be burned as a shard by a crafter with pilot off");
        auto.setCancelled(false);stack[0]=bukkit(new ItemStack(Items.PRISMARINE_SHARD));
        disabled.automated(auto);
        check(!auto.isCancelled()&&reads[0]==2,"ordinary automatic shard crafting unaffected; no snapshot copy");
        for(var route:registered){
            var nativeAuto=new org.bukkit.event.block.CrafterCraftEvent(block,
                (org.bukkit.inventory.CraftingRecipe)route,route.getResult());
            recipes.automated(nativeAuto);
            check(nativeAuto.isCancelled()&&reads[0]==2,"actor-less crafter cannot create either authorized recipe");
        }
    }
    private static void workbenchDye(){
        var plugin=seam(org.bukkit.plugin.Plugin.class,(n,a)->"namespace".equals(n)?"dogbackpacksintegration":null);
        var eng=engine();var recipes=new BackpackRecipes(plugin,eng);
        var map=net.minecraft.world.item.crafting.RecipeMap.createEmpty();
        recipes.register(r->{if(r instanceof org.bukkit.inventory.ShapelessRecipe x)
            map.addRecipe(org.bukkit.craftbukkit.inventory.CraftShapelessRecipe.fromBukkitRecipe(x).toMinecraftRecipe());return true;});
        var permit=new AtomicBoolean(true);
        var carried=new org.bukkit.inventory.ItemStack[]{null};var cursor=new org.bukkit.inventory.ItemStack[]{null};
        var slots=seam(org.bukkit.inventory.PlayerInventory.class,(n,a)->"getContents".equals(n)?carried:null);
        var actor=seam(org.bukkit.entity.HumanEntity.class,(n,a)->switch(n){
            case "getUniqueId"->OTHER;case "getGameMode"->org.bukkit.GameMode.SURVIVAL;case "hasPermission"->permit.get();
            case "getInventory"->slots;case "getItemOnCursor"->cursor[0];default->null;});
        var matrix=new net.minecraft.world.inventory.TransientCraftingContainer(null,3,3);
        var result=new net.minecraft.world.inventory.ResultContainer();
        var inv=new org.bukkit.craftbukkit.inventory.CraftInventoryCrafting(matrix,result);
        var view=seam(org.bukkit.inventory.InventoryView.class,(n,a)->switch(n){case "getTopInventory"->inv;case "getPlayer"->actor;
            case "getItem"->inv.getResult();case "convertSlot"->0;default->null;});
        var bag=equipped(INSTANCE,false);var before=bag.copy();
        var red=new ItemStack(Items.DYE.red(),37);var blue=new ItemStack(Items.DYE.blue(),11);
        var green=new ItemStack(Items.DYE.green(),6);
        matrix.getContents().set(4,bag.copy());matrix.getContents().set(3,red.copy());matrix.getContents().set(5,blue.copy());
        var input=matrix.asCraftInput();var h=map.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,input,null).findFirst().orElseThrow();
        check(h.id().identifier().getPath().equals("backpack_dye_2"),"native shapeless 2-dye holder from actual 3x3 matrix");
        matrix.setCurrentRecipe(h);result.setItem(0,h.value().assemble(input));
        var preview=new org.bukkit.event.inventory.PrepareItemCraftEvent(inv,view,false);
        recipes.preview(preview);var out=result.getItem(0).copy();
        var a=NmsMenuData.projectionHeader(before);var b=NmsMenuData.projectionHeader(out);var tint=b.tint();
        check(a.owner().equals(OWNER)&&b.owner().equals(OWNER)&&!a.owner().equals(actor.getUniqueId()),"recipient dyes transferred original via real Paper crafting event without changing historical creator");
        var coloredStore=new FakeStorage(single(out));var coloredLease=eng.open(OTHER,coloredStore);
        check(coloredLease.ok()&&eng.snapshot(coloredLease.session(),coloredStore).profile().equals(a.profile()),"colored root remains usable by recipient");
        var movedColor=coloredStore.get(HELD);coloredStore.set(HELD,ItemStack.EMPTY);
        expectRefusal(eng.submit(coloredLease.session(),coloredStore,b.revision(),request(MenuRules.Action.TAKE,0,false)),BackpackEngine.Refusal.STALE,"removed dyed root cannot be mutated via stale GUI");
        var nextHands=new FakeStorage(single(movedColor));var nextLease=eng.open(OWNER,nextHands);
        check(nextLease.ok()&&!eng.isActive(coloredLease.session())&&ItemStack.matches(nextHands.get(HELD),out),"handing colored root back retires old lease without touching tint or contents");
        eng.close(nextLease.session());
        int rr=net.minecraft.world.item.DyeColor.RED.getTextureDiffuseColor()&0xffffff,bb=net.minecraft.world.item.DyeColor.BLUE.getTextureDiffuseColor()&0xffffff;
        check(tint.main()==rr&&tint.trim()==bb&&out.get(DataComponents.CUSTOM_MODEL_DATA).colors().equals(List.of(0xff000000|rr,0xff000000|bb)),"position relative to backpack: left main, right trim, opaque render components");
        check(a.instance().equals(b.instance())&&a.owner().equals(b.owner())&&b.revision()==a.revision()+1&&a.profile().equals(b.profile()),"same identity owner tier and layout; increment once");
        check(before.get(DataComponents.CONTAINER).equals(out.get(DataComponents.CONTAINER))&&ItemStack.matches(bag,before)
            &&ItemStack.matches(matrix.getItem(4),before)&&matrix.getItem(3).getCount()==37&&matrix.getItem(5).getCount()==11,"preview does not touch ingredients or storage");
        var x=before.get(DataComponents.CUSTOM_DATA).copyTag();var y=out.get(DataComponents.CUSTOM_DATA).copyTag();
        var bx=x.getCompound(NmsMenuData.ROOT_KEY).orElseThrow();var by=y.getCompound(NmsMenuData.ROOT_KEY).orElseThrow();
        for(String key:List.of("dye_main","dye_trim","revision"))by.remove(key);bx.remove("revision");
        check(x.equals(y),"all other tags (modules, jukebox, remembered slots etc) remain identical");
        for(var clickType:List.of(org.bukkit.event.inventory.ClickType.LEFT,org.bukkit.event.inventory.ClickType.SHIFT_LEFT)){
            var click=new org.bukkit.event.inventory.CraftItemEvent(inv.getRecipe(),view,org.bukkit.event.inventory.InventoryType.SlotType.RESULT,0,clickType,
                clickType==org.bukkit.event.inventory.ClickType.LEFT?org.bukkit.event.inventory.InventoryAction.PICKUP_ALL:org.bukkit.event.inventory.InventoryAction.MOVE_TO_OTHER_INVENTORY);
            recipes.take(click);check(!click.isCancelled(),"native normal and quick result take; Paper handles debit");
            permit.set(false);recipes.take(click);check(click.isCancelled(),"lost permission blocks result take");permit.set(true);click.setCancelled(false);
            matrix.getContents().set(5,green.copy());recipes.take(click);check(click.isCancelled(),"replaced dye invalidates stale result");matrix.getContents().set(5,blue.copy());click.setCancelled(false);
            carried[0]=bukkit(before);recipes.take(click);check(click.isCancelled(),"duplicate id in carried slots refused");carried[0]=null;click.setCancelled(false);
            cursor[0]=bukkit(before);recipes.take(click);check(click.isCancelled(),"duplicate id on cursor refused");cursor[0]=null;
        }
        var lease=eng.open(OWNER,new FakeStorage(single(bag)));check(lease.ok(),"open authentic bag for lease contention");
        recipes.preview(preview);check(result.getItem(0).isEmpty(),"leased bag cannot be dyed");eng.close(lease.session());
        matrix.getContents().set(5,before.copy());result.setItem(0,CraftDyes.placeholder());recipes.preview(preview);
        check(result.getItem(0).isEmpty(),"two matrix bags refused");
        matrix.getContents().set(5,blue.copy());matrix.getItem(5).set(DataComponents.CUSTOM_NAME,Component.literal("reserved"));
        result.setItem(0,CraftDyes.placeholder());recipes.preview(preview);check(result.getItem(0).isEmpty(),"modified dye refused");
        matrix.getContents().set(5,blue.copy());matrix.getContents().set(4,new ItemStack(Items.LEATHER));
        result.setItem(0,CraftDyes.placeholder());recipes.preview(preview);check(result.getItem(0).isEmpty(),"plain carrier is not a backpack");
        for(int n=1;n<=8;n++){
            var values=new ArrayList<ItemStack>(Collections.nCopies(9,ItemStack.EMPTY));values.set(4,before.copy());
            for(int j=0,k=0;j<9&&k<n;j++)if(j!=4){values.set(j,k++%2==0?red.copy():blue.copy());}
            var in=net.minecraft.world.item.crafting.CraftingInput.of(3,3,values);
            var holder=map.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,in,null).findFirst().orElseThrow();
            check(holder.id().identifier().getPath().equals("backpack_dye_"+n)&&!CraftDyes.prepare(eng,OWNER,values).isEmpty(),"all dye arities: "+n);
        }
        for(var color:org.bukkit.DyeColor.values()){var parts=new ArrayList<ItemStack>(Collections.nCopies(4,ItemStack.EMPTY));var d=CraftItemStack.asNMSCopy(new org.bukkit.inventory.ItemStack(org.bukkit.Material.valueOf(color.name()+"_DYE")));parts.set(0,bag.copy());parts.set(2,d);var tint2=NmsMenuData.projectionHeader(CraftDyes.prepare(eng,OWNER,parts)).tint();check(tint2.main()==(d.get(DataComponents.DYE).getTextureDiffuseColor()&0xffffff)&&tint2.main()==tint2.trim(),"two-by-two dye "+color);}
        var same=new ArrayList<ItemStack>(Collections.nCopies(9,ItemStack.EMPTY));same.set(1,red.copy());same.set(4,bag.copy());
        var both=NmsMenuData.projectionHeader(CraftDyes.prepare(eng,OWNER,same)).tint();check(both.main()==rr&&both.trim()==rr,"same column dyes both layers");
        same.set(1,ItemStack.EMPTY);same.set(5,blue.copy());var one=CraftDyes.prepare(eng,OWNER,same);var partial=NmsMenuData.projectionHeader(one).tint();
        check(partial.main()==-1&&partial.trim()==bb&&one.get(DataComponents.CUSTOM_MODEL_DATA).getColor(0)==0xffcc613a,"trim-only keeps original body tint");
        same.set(4,one);same.set(5,red.copy());var mixed=CraftDyes.prepare(eng,OWNER,same);
        check(NmsMenuData.projectionHeader(mixed).tint().trim()!=rr&&NmsMenuData.projectionHeader(mixed).tint().trim()!=bb,"subsequent dye mixes with existing layer");
        var promoted=NmsMenuData.promote(mixed,MenuRules.Tier.COPPER);
        check(NmsMenuData.projectionHeader(promoted).tint().equals(NmsMenuData.projectionHeader(mixed).tint())
                &&promoted.get(DataComponents.CUSTOM_MODEL_DATA).equals(mixed.get(DataComponents.CUSTOM_MODEL_DATA)),"tier promotion preserves both colors");
    }
    private static void nativeRecipeMap(){
        var plugin=seam(org.bukkit.plugin.Plugin.class,(n,a)->"namespace".equals(n)?"dogbackpacksintegration":null);
        var routes=new BackpackRecipes(plugin,engine());
        var map=net.minecraft.world.item.crafting.RecipeMap.createEmpty();
        routes.register(recipe->{
            var holder=recipe instanceof org.bukkit.inventory.ShapedRecipe shaped
                ?org.bukkit.craftbukkit.inventory.CraftShapedRecipe.fromBukkitRecipe(shaped).toMinecraftRecipe()
                :recipe instanceof org.bukkit.inventory.ShapelessRecipe mix?org.bukkit.craftbukkit.inventory.CraftShapelessRecipe.fromBukkitRecipe(mix).toMinecraftRecipe()
                :org.bukkit.craftbukkit.inventory.CraftSmithingTransformRecipe.fromBukkitRecipe(
                        (org.bukkit.inventory.SmithingTransformRecipe)recipe).toMinecraftRecipe();
            map.addRecipe(holder);return true;
        });
        check(map.values().size()==15,"Paper converted seven tier recipes and eight dye arities");
        for(var route:BackpackRecipes.Route.values()){
            if(route.from==null)continue;
            var carried=NmsMenuData.create(route.from,OWNER,INSTANCE);
            List<ItemStack> ingredients=new ArrayList<>();
            for(String row:route.definition.rows)for(char c:row.toCharArray())
                ingredients.add(c==' '?ItemStack.EMPTY:c=='B'?carried.copy():new ItemStack(route.ingredient(c)));
            String routeName="backpack_"+route.name().toLowerCase(java.util.Locale.ROOT);
            boolean matched=route.definition.smithing()
                ? map.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.SMITHING,
                    new net.minecraft.world.item.crafting.SmithingRecipeInput(ingredients.get(0),ingredients.get(1),ingredients.get(2)),null)
                    .anyMatch(r->r.id().identifier().getPath().equals(routeName))
                : map.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
                    net.minecraft.world.item.crafting.CraftingInput.of(3,3,ingredients),null)
                    .anyMatch(r->r.id().identifier().getPath().equals(routeName));
            check(matched,"native Paper RecipeMap matches exact displayed ingredients for "+routeName);
            var upgraded=NmsMenuData.read(BackpackRecipes.prepare(engine(),route,OWNER,ingredients,INSTANCE));
            check(upgraded.instance().equals(INSTANCE)&&upgraded.profile().tier()==route.to,
                "registered upgrade built from displayed guide preserves backpack identity for "+routeName);
        }
        var legacy=NmsMenuData.create(MenuRules.Tier.GOLD,OWNER,INSTANCE).transmuteCopy(Items.LEATHER,1);
        var legacyTag=legacy.get(DataComponents.CUSTOM_DATA).copyTag();
        var legacyIdentity=legacyTag.getCompound(NmsMenuData.ROOT_KEY).orElseThrow();
        legacyIdentity.putInt("format",2);legacyIdentity.putString("tier","MEDIUM");
        legacy.set(DataComponents.CUSTOM_DATA,CustomData.of(legacyTag));
        var inventory=new ArrayList<>(Collections.nCopies(54,ItemStack.EMPTY));
        inventory.set(53,stone(4));
        legacy.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(inventory));
        var legacyGrid=matrix("DDDDBDDDD",legacy,1);
        var legacyInput=net.minecraft.world.item.crafting.CraftingInput.of(3,3,legacyGrid);
        check(map.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,legacyInput,null)
            .anyMatch(r->r.id().identifier().getPath().equals("backpack_diamond")),
            "Paper RecipeMap routes the old gold backpack's leather carrier to diamond");
        var legacyUp=NmsMenuData.read(BackpackRecipes.prepare(engine(),BackpackRecipes.Route.DIAMOND,OWNER,legacyGrid,INSTANCE));
        check(legacyUp.profile().tier()==MenuRules.Tier.DIAMOND&&legacyUp.instance().equals(INSTANCE)
            &&legacyUp.owner().equals(OWNER)&&legacyUp.revision()==1&&legacyUp.slots().get(53).getCount()==4,
            "legacy upgrade preserves identity, revision and tail contents");
        check(!BackpackRecipes.prepare(engine(),BackpackRecipes.Route.DIAMOND,OTHER,legacyGrid,INSTANCE).isEmpty()
            && BackpackRecipes.prepare(engine(),BackpackRecipes.Route.DIAMOND,OWNER,
                matrix("DDDDBDDDD",new ItemStack(Items.LEATHER),1),INSTANCE).isEmpty(),
            "native recipe accepts a transferred backpack but not plain leather");
        var mode=new org.bukkit.GameMode[]{org.bukkit.GameMode.SURVIVAL};
        var permitted=new AtomicBoolean(true);
        var actor=seam(org.bukkit.entity.HumanEntity.class,(n,a)->switch(n){
            case "hasPermission"->permitted.get();case "getGameMode"->mode[0];case "getUniqueId"->OWNER;default->null;
        });
        var grid=matrix("SLSSCSLLL",null,3);
        var matrix=new net.minecraft.world.inventory.TransientCraftingContainer(null,3,3);
        var result=new net.minecraft.world.inventory.ResultContainer();
        var inv=new org.bukkit.craftbukkit.inventory.CraftInventoryCrafting(matrix,result);
        var view=seam(org.bukkit.inventory.InventoryView.class,(n,a)->switch(n){
            case "getTopInventory"->inv;case "getPlayer"->actor;case "getItem"->inv.getResult();case "convertSlot"->0;default->null;
        });
        for(var gm:List.of(org.bukkit.GameMode.SURVIVAL,org.bukkit.GameMode.CREATIVE,org.bukkit.GameMode.ADVENTURE)){
            mode[0]=gm;
            var ids=new java.util.HashSet<UUID>();
            for(int i=0;i<3;i++){
                for(int j=0;j<9;j++)matrix.getContents().set(j,grid.get(j).copy());
                var input=matrix.asCraftInput();
                var holder=map.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,input,null).findFirst().orElseThrow();
                matrix.setCurrentRecipe(holder);
                result.setItem(0,holder.value().assemble(input));
                check(holder.id().identifier().getPath().equals("backpack_base")&&result.getItem(0).is(Items.LEATHER),gm+" actual 3x3 registered holder");
                var event=new org.bukkit.event.inventory.PrepareItemCraftEvent(inv,view,false);
                routes.preview(event);
                var out=result.getItem(0);
                check(!out.isEmpty()&&ids.add(NmsMenuData.read(out).instance()),gm+" actual output slot "+i);
                var click=new org.bukkit.event.inventory.CraftItemEvent(inv.getRecipe(),view,
                    org.bukkit.event.inventory.InventoryType.SlotType.RESULT,0,
                    i==0?org.bukkit.event.inventory.ClickType.LEFT:org.bukkit.event.inventory.ClickType.SHIFT_LEFT,
                    i==0?org.bukkit.event.inventory.InventoryAction.PICKUP_ALL:org.bukkit.event.inventory.InventoryAction.MOVE_TO_OTHER_INVENTORY);
                routes.take(click);check(!click.isCancelled(),gm+" result take "+i);
                permitted.set(false);routes.take(click);check(click.isCancelled(),gm+" permission rechecked");
                routes.preview(event);check(result.getItem(0).isEmpty(),gm+" permission denied hides result");
                permitted.set(true);
                for(var item:grid)item.shrink(1);
            }
            grid=matrix("SLSSCSLLL",null,3);
        }
    }
    private static void paperRecipeEvents(){
        for(var mode:List.of(org.bukkit.GameMode.SURVIVAL,org.bukkit.GameMode.CREATIVE,org.bukkit.GameMode.ADVENTURE))paperRecipeEvents(mode);
    }
    private static void paperRecipeEvents(org.bukkit.GameMode mode){
        var plugin=seam(org.bukkit.plugin.Plugin.class,(name,args)->"namespace".equals(name)?"dogbackpacksintegration":null);
        var recipes=new BackpackRecipes(plugin,engine());
        var registered=new ArrayList<org.bukkit.inventory.Recipe>();
        recipes.register(registered::add);
        check(registered.size()==15&&registered.get(6) instanceof org.bukkit.inventory.SmithingTransformRecipe,"registered six shaped and one smithing recipe");
        var actor=seam(org.bukkit.entity.HumanEntity.class,(name,args)->switch(name){
            case "hasPermission"->true;case "getGameMode"->mode;case "getUniqueId"->OWNER;default->null;
        });
        var result=new org.bukkit.inventory.ItemStack[1];
        var grid=matrix("SLSSCSLLL",null,3);
        int[] recipeIndex={0};
        var inventory=seam(org.bukkit.inventory.CraftingInventory.class,(name,args)->switch(name){
            case "getMatrix"->bukkitList(grid).toArray(org.bukkit.inventory.ItemStack[]::new);
            case "setResult"->{result[0]=(org.bukkit.inventory.ItemStack)args[0];yield null;}
            case "getResult"->result[0];case "getRecipe"->registered.get(recipeIndex[0]);default->null;
        });
        var view=seam(org.bukkit.inventory.InventoryView.class,(name,args)->switch(name){
            case "getTopInventory"->inventory;case "getPlayer"->actor;case "getItem"->result[0];case "convertSlot"->0;default->null;
        });
        var ids=new java.util.HashSet<UUID>();
        for(int i=0;i<3;i++){
            recipes.preview(new org.bukkit.event.inventory.PrepareItemCraftEvent(inventory,view,false));
            check(ids.add(NmsMenuData.read(CraftItemStack.asNMSCopy(result[0])).instance()),"Paper preview unique "+i);
            var click=new org.bukkit.event.inventory.CraftItemEvent(registered.get(0),view,
                    org.bukkit.event.inventory.InventoryType.SlotType.RESULT,0,
                    i==0?org.bukkit.event.inventory.ClickType.LEFT:org.bukkit.event.inventory.ClickType.SHIFT_LEFT,
                    i==0?org.bukkit.event.inventory.InventoryAction.PICKUP_ALL:org.bukkit.event.inventory.InventoryAction.MOVE_TO_OTHER_INVENTORY);
            recipes.take(click);
            check(!click.isCancelled(),"Paper result click "+i);
            for(var s:grid)s.shrink(1);
        }
        var leather=equipped(INSTANCE,false);
        var prev=leather;
        String[] layouts={"UUUUBUUUU","IIIIBIIII"," I IBI I ","GGGGBGGGG","DDDDBDDDD"};
        for(int i=1;i<=5;i++){
            recipeIndex[0]=i;grid.clear();grid.addAll(matrix(layouts[i-1],i==2?leather:prev,1));
            recipes.preview(new org.bukkit.event.inventory.PrepareItemCraftEvent(inventory,view,false));
            var out=CraftItemStack.asNMSCopy(result[0]);
            check(NmsMenuData.read(out).instance().equals(INSTANCE),"prepared owned upgrade "+i);
            var click=new org.bukkit.event.inventory.CraftItemEvent(registered.get(i),view,
                    org.bukkit.event.inventory.InventoryType.SlotType.RESULT,0,
                    org.bukkit.event.inventory.ClickType.SHIFT_LEFT,org.bukkit.event.inventory.InventoryAction.MOVE_TO_OTHER_INVENTORY);
            recipes.take(click);check(!click.isCancelled(),"Paper upgrade shift take "+i);
            if(i!=2)prev=out;
        }
        var smithGrid=matrix("TBN",prev,1);
        var smith=seam(org.bukkit.inventory.SmithingInventory.class,(name,args)->switch(name){
            case "getInputTemplate"->bukkit(smithGrid.get(0));case "getInputEquipment"->bukkit(smithGrid.get(1));
            case "getInputMineral"->bukkit(smithGrid.get(2));case "getRecipe"->registered.get(6);default->null;
        });
        var smithView=seam(org.bukkit.inventory.InventoryView.class,(name,args)->switch(name){
            case "getTopInventory"->smith;case "getPlayer"->actor;case "getItem"->result[0];case "convertSlot"->3;default->null;
        });
        var event=new org.bukkit.event.inventory.PrepareSmithingEvent(smithView,null);
        recipes.previewSmith(event);result[0]=event.getResult();
        check(NmsMenuData.read(CraftItemStack.asNMSCopy(result[0])).slots().size()==81,"Paper smithing preview");
        var click=new org.bukkit.event.inventory.SmithItemEvent(smithView,org.bukkit.event.inventory.InventoryType.SlotType.RESULT,3,
                org.bukkit.event.inventory.ClickType.LEFT,org.bukkit.event.inventory.InventoryAction.PICKUP_ALL);
        recipes.takeSmith(click);check(!click.isCancelled(),"Paper smithing take");
    }
    private static void craftRoutes(){
        var e=engine();
        var base=BackpackRecipes.Route.BASE;
        var grid=matrix("SLSSCSLLL",null,4);
        var ids=new java.util.HashSet<UUID>();
        for(int i=4;i>0;i--){
            var out=BackpackRecipes.prepare(e,base,OWNER,grid,UUID.randomUUID());
            var bag=NmsMenuData.read(out);
            check(bag.owner().equals(OWNER)&&bag.slots().size()==27&&ids.add(bag.instance()),"unique batch output "+i);
            check(ItemStack.matches(out,BackpackRecipes.prepare(e,base,OWNER,grid,bag.instance())),"same click output "+i);
            for(var item:grid)item.shrink(1);
        }
        check(BackpackRecipes.prepare(e,base,OWNER,grid,INSTANCE).isEmpty(),"exhausted batch stops");
        ItemStack leather=equipped(INSTANCE,false);
        ItemStack direct=BackpackRecipes.prepare(e,BackpackRecipes.Route.IRON,OWNER,matrix("IIIIBIIII",leather,1),INSTANCE_B);
        check(NmsMenuData.read(direct).profile().tier()==MenuRules.Tier.IRON&&NmsMenuData.read(direct).instance().equals(INSTANCE),"direct iron path");
        ItemStack root=leather;
        int index=0;
        String[] shapes={"UUUUBUUUU"," I IBI I ","GGGGBGGGG","DDDDBDDDD","TBN"};
        for(var r:List.of(BackpackRecipes.Route.COPPER,BackpackRecipes.Route.IRON_FROM_COPPER,BackpackRecipes.Route.GOLD,
                BackpackRecipes.Route.DIAMOND,BackpackRecipes.Route.NETHERITE)){
            var in=matrix(shapes[index++],root,1);
            check(ItemStack.matches(BackpackRecipes.prepare(e,r,OTHER,in,INSTANCE_B),BackpackRecipes.prepare(e,r,OWNER,in,INSTANCE_B)),r+" transferred input preserves provenance");
            var result=BackpackRecipes.prepare(e,r,OWNER,in,INSTANCE_B);
            var b=NmsMenuData.read(result);
            check(b.instance().equals(INSTANCE)&&b.owner().equals(OWNER)&&b.revision()==3+index&&b.slots().size()==r.to.slots,r+" identity revision capacity");
            check(b.profile().color()==MenuRules.Color.BLUE&&b.profile().locked().contains(0)
                &&"minecraft:apple".equals(b.profile().remembered().get(1))&&ItemStack.matches(b.slots().get(0),customEmerald(7)),r+" profile and contents");
            check(CarriedModules.isOn(CarriedModules.read(result,r.to.modules),CarriedModules.Kind.PICKUP)
                &&PortableDiscSlot.read(result,codec).is(Items.MUSIC_DISC_CAT),r+" enabled pickup and record retained");
            in.set(0,stone(1));
            check(BackpackRecipes.prepare(e,r,OWNER,in,INSTANCE_B).isEmpty(),r+" incomplete or wrong layout refused");
            root=result;
        }
        check(roundTrip(single(root),"upgraded carried"),"final upgraded NBT roundtrip");
    }
    private static void carriedSeven(){
        var e=engine();var root=equipped(INSTANCE,false);
        var storage=new FakeStorage(single(root));
        var opened=e.open(OWNER,storage);check(opened.ok(),"disc bag opens");e.close(opened.session());
        var cat=org.bukkit.Material.MUSIC_DISC_CAT;
        check(e.retainsDisc(storage,OWNER,INSTANCE,cat),"menu close retains song");
        storage.set(35,root);storage.set(HELD,stone(1));
        check(e.retainsDisc(storage,OWNER,INSTANCE,cat),"moved to last ordinary slot");
        check(!e.retainsDisc(storage,OWNER,INSTANCE,org.bukkit.Material.MUSIC_DISC_CHIRP),"different song stops");
        storage.set(35,PortableDiscSlot.plan(storage.snapshot(),35,3,PortableDiscSlot.Change.take(),codec).root());
        check(!e.retainsDisc(storage,OWNER,INSTANCE,cat),"removed song stops");
        storage.set(35,ItemStack.EMPTY);
        check(!e.retainsDisc(storage,OWNER,INSTANCE,cat)&&NativePickupAdapter.carried(e,OWNER,storage)==null,"removed bag stops playback and pickup");
        check(e.retainsDisc(storage,OWNER,INSTANCE,cat,root),"offhand keeps music only");
        storage.set(35,root);storage.set(12,equipped(INSTANCE_B,false));
        check(NativePickupAdapter.carried(e,OWNER,storage).heldSlot()==12,"lowest equipped index");
        storage.set(12,root);
        check(NativePickupAdapter.carried(e,OWNER,storage)==null,"ambiguous identity declined");
        storage.set(12,ItemStack.EMPTY);
        var before=storage.snapshot();storage.set(3,apple(9));
        var selected=NativePickupAdapter.carried(e,OWNER,storage);
        var adapter=new NativePickupAdapter(e,p->null,p->true);
        var v=adapter.capture(OWNER,selected);
        check(v!=null&&v.heldSlot()==35,"non-hand adapter capture");
        var plan=UpgradeRules.nativePickup(BUKKIT_STACKS,bukkitList(before),bukkitList(storage.snapshot()),v.contents(),35,bukkit(apple(9)),9).orElseThrow();
        check(adapter.apply(OWNER,selected,v,plan)==PaperNativePickup.Result.APPLIED,"non-hand adapter commit");
        check(storage.get(3).isEmpty()&&storage.get(HELD).is(Items.STONE)&&NmsMenuData.read(storage.get(35)).slots().get(1).getCount()==9,"exact gain routed once");
        check(adapter.apply(OWNER,selected,v,plan)==PaperNativePickup.Result.UNCHANGED,"no repeated transfer");
        storage.set(35,equipped(INSTANCE,true));before=storage.snapshot();storage.set(3,apple(9));
        v=adapter.capture(OWNER,selected);
        check(UpgradeRules.nativePickup(BUKKIT_STACKS,bukkitList(before),bukkitList(storage.snapshot()),v.contents(),35,bukkit(apple(9)),9).isEmpty()&&storage.get(3).getCount()==9,"full bag leaves vanilla gain");
    }

    private static void tiersAndNbt() {
        int[] capacities = {27, 36, 45, 54, 63, 81};
        int[] modules = {1, 1, 2, 3, 5, 7};
        MenuRules.Tier[] tiers = MenuRules.Tier.values();
        String[] materials = {"leather", "copper_ingot", "iron_ingot", "gold_ingot", "diamond", "netherite_ingot"};
        eq(tiers.length, capacities.length, "six tiers declared");
        for (int i = 0; i < tiers.length; i++) {
            MenuRules.Tier tier = tiers[i];
            eq(tier.slots, capacities[i], tier.name() + " slots");
            eq(tier.modules, modules[i], tier.name() + " module slots");
            ItemStack root = NmsMenuData.create(tier, OWNER, INSTANCE);
            NmsMenuData.Bag bag = NmsMenuData.read(root);
            check(bag.instance().equals(INSTANCE) && bag.owner().equals(OWNER) && bag.revision() == 0,
                    tier.name() + " create stamps identity, owner and revision");
            check(bag.profile().tier() == tier && bag.profile().color() == MenuRules.Color.UNDYED
                            && bag.profile().locked().isEmpty() && bag.profile().remembered().isEmpty(),
                    tier.name() + " create starts with default profile");
            eq(bag.slots().size(), capacities[i], tier.name() + " decoded container has fixed capacity");
            check(BuiltInRegistries.ITEM.getKey(root.getItem()).getPath().equals(materials[i]),
                    tier.name() + " uses its distinct vanilla material");
            List<ItemStack> inventory = single(root);
            check(roundTrip(inventory, tier.name()), tier.name() + " external item NBT round trip is exact");
        }

        List<ItemStack> deep = emptyBag(MenuRules.Tier.NETHERITE);
        deep.set(0, customEmerald(17));
        deep.set(40, stone(12));
        deep.set(80, customSword(1));
        ItemStack root = rootWith(MenuRules.Tier.NETHERITE, OWNER, INSTANCE, deep);
        List<ItemStack> decoded = codec.decodeInventory(
                codec.encodeInventory(single(root), BackpackEngine.Limits.CONSERVATIVE.inventoryBytes()),
                BackpackEngine.Limits.CONSERVATIVE.inventoryBytes());
        NmsMenuData.Bag bag = NmsMenuData.read(decoded.get(HELD));
        check(ItemStack.matches(bag.slots().get(0), customEmerald(17))
                        && ItemStack.matches(bag.slots().get(80), customSword(1))
                        && bag.slots().get(80).getCount() == 1,
                "netherite preserves custom components at first and last slots through real NBT");
        check(bag.slots().size() == 81 && bag.slots().stream().filter(ItemStack::isEmpty).count() == 78,
                "netherite NBT restores all 81 positions including middle and trailing empties");
    }

    // ------------------------------------------------------------------
    // All five upgrades, dye, normal deposit/withdraw, metadata conservation
    // ------------------------------------------------------------------
    private static void upgradeDyeAndMoves() {
        ItemStack root = NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE);
        CompoundTag outer = root.get(DataComponents.CUSTOM_DATA).copyTag();
        outer.putString("fixture_other_plugin", "preserved");
        root.set(DataComponents.CUSTOM_DATA, CustomData.of(outer));
        List<ItemStack> inventory = single(root,
                new ItemStack(Items.DIAMOND_BLOCK, 10), stone(30), customEmerald(17), customSword(1),
                clock(1), new ItemStack(Items.DYE.red(), 2));
        FakeStorage storage = new FakeStorage(inventory);
        Map<String, Integer> initial = contentTotals(storage.slots);
        BackpackEngine engine = engine();
        BackpackEngine.Opened opened = engine.open(OWNER, storage);
        check(opened.ok(), "leather backpack opens");
        BackpackEngine.Session session = opened.session();
        eq(opened.slots().size(), 27, "opened leather exposes 27 slots");

        Map<String, Integer> before = contentTotals(storage.slots);
        BackpackEngine.Result deposit = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.DEPOSIT, 2, false));
        check(deposit.ok() && deposit.moved() == 17 && deposit.revision() == 1,
                "depositing custom emerald moves 17 and advances revision");
        check(contentTotals(storage.slots).equals(before), "emerald deposit conserves every component stack");
        check(hasCount(bagOf(storage.slots.get(HELD)), customEmerald(17)),
                "custom emerald in bag is component-identical");
        check(roundTrip(storage.slots, "after custom emerald deposit"),
                "custom emerald survives actual NBT after deposit");

        before = contentTotals(storage.slots);
        BackpackEngine.Result sword = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.DEPOSIT, 3, false));
        check(sword.ok() && sword.moved() == 1 && sword.revision() == 2,
                "depositing custom sword moves one and advances revision");
        check(contentTotals(storage.slots).equals(before), "sword deposit conserves every component stack");
        check(hasCount(bagOf(storage.slots.get(HELD)), customSword(1))
                        && hasCount(bagOf(storage.slots.get(HELD)), customEmerald(17)),
                "both custom items are present after separate deposits");
        List<ItemStack> beforeUpgradeBag = bagOf(storage.slots.get(HELD));
        int diamondCount = 10;
        long revision = session.revision();

        for (MenuRules.Tier next : new MenuRules.Tier[]{MenuRules.Tier.COPPER, MenuRules.Tier.IRON,
                MenuRules.Tier.GOLD, MenuRules.Tier.DIAMOND, MenuRules.Tier.NETHERITE}) {
            BackpackEngine.Result upgrade = engine.submit(session, storage, session.revision(),
                    request(MenuRules.Action.UPGRADE, 0, false));
            revision++;
            diamondCount--;
            check(upgrade.ok() && upgrade.moved() == 1 && upgrade.revision() == revision,
                    "upgrade consumes exactly one block and is accepted to " + next);
            eq(storage.slots.get(0).getCount(), diamondCount, next + " upgrade leaves configured token count");
            MenuRules.Snapshot<ItemStack> snapshot = engine.snapshot(session, storage);
            check(snapshot.profile().tier() == next && snapshot.bag().size() == next.slots,
                    next + " upgrade expands profile and container to exact capacity");
            check(sameList(snapshot.bag().subList(0, beforeUpgradeBag.size()), beforeUpgradeBag),
                    next + " upgrade preserves every pre-existing bag position");
            CompoundTag currentOuter = storage.slots.get(HELD).get(DataComponents.CUSTOM_DATA).copyTag();
            check("preserved".equals(currentOuter.getStringOr("fixture_other_plugin", "")),
                    next + " upgrade preserves non-plugin custom data on root");
            check(roundTrip(storage.slots, "after " + next + " upgrade"),
                    next + " upgraded tier survives actual NBT");
        }
        check(engine.snapshot(session, storage).bag().size() == 81, "five upgrades end at 81 slots");
        check(roundTrip(storage.slots, "netherite with custom items"), "netherite custom bag is NBT-stable");

        long atMax = session.revision();
        BackpackEngine.Result maxUpgrade = engine.submit(session, storage, atMax,
                request(MenuRules.Action.UPGRADE, 0, false));
        check(maxUpgrade.ok() && maxUpgrade.moved() == 0 && maxUpgrade.revision() == atMax,
                "upgrade at netherite is a no-write no-op");
        eq(storage.slots.get(0).getCount(), diamondCount, "max-tier no-op consumes no extra token");

        long beforeDye = session.revision();
        BackpackEngine.Result dye = engine.submit(session, storage, beforeDye,
                request(MenuRules.Action.DYE, 5, false));
        check(dye.ok() && dye.moved() == 1 && dye.revision() == beforeDye + 1,
                "vanilla red dye changes the profile and consumes one");
        check(engine.snapshot(session, storage).profile().color() == MenuRules.Color.RED,
                "dye color is RED on the materialized lower-tier menu profile");
        eq(storage.slots.get(5).getCount(), 1, "one of two dye items remains");
        check(sameList(engine.snapshot(session, storage).bag().subList(0, beforeUpgradeBag.size()),
                        beforeUpgradeBag),
                "dye does not reorder existing items");
        long afterDye = session.revision();
        BackpackEngine.Result sameDye = engine.submit(session, storage, afterDye,
                request(MenuRules.Action.DYE, 5, false));
        check(sameDye.ok() && sameDye.moved() == 0 && sameDye.revision() == afterDye,
                "dye to the already-current color is a no-write no-op");
        check(engine.snapshot(session, storage).profile().color() == MenuRules.Color.RED,
                "duplicate dye leaves color unchanged");

        List<ItemStack> currentBag = bagOf(storage.slots.get(HELD));
        int emeraldSlot = findMatching(currentBag, customEmerald(17));
        check(emeraldSlot >= 0, "custom emerald remains findable after upgrades and dye");
        before = contentTotals(storage.slots);
        long beforeTake = session.revision();
        BackpackEngine.Result take = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.TAKE, emeraldSlot, false));
        check(take.ok() && take.moved() == 17 && take.revision() == beforeTake + 1,
                "withdrawing full custom emerald stack is accepted");
        check(contentTotals(storage.slots).equals(before), "custom emerald withdrawal conserves components");
        check(countIn(storage.slots, customEmerald(1)) == 17, "withdrawn emerald is back in the player inventory");
        check(countIn(bagOf(storage.slots.get(HELD)), customEmerald(1)) == 0, "withdrawn emerald leaves the bag");

        int playerEmeraldSlot = findMatching(storage.slots, customEmerald(17));
        check(playerEmeraldSlot >= 0 && playerEmeraldSlot < 36 && playerEmeraldSlot != HELD,
                "withdrawn emerald occupies an ordinary player slot");
        before = contentTotals(storage.slots);
        BackpackEngine.Result redeposit = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.DEPOSIT, playerEmeraldSlot, false));
        check(redeposit.ok() && redeposit.moved() == 17,
                "custom emerald deposits again after a real NBT round trip");
        check(contentTotals(storage.slots).equals(before), "re-deposit conserves all component stacks");
        check(hasCount(bagOf(storage.slots.get(HELD)), customEmerald(17)),
                "returned emerald matches every custom component exactly");
        check(hasCount(bagOf(storage.slots.get(HELD)), customSword(1)),
                "custom sword still matches after all moves");
        check(roundTrip(storage.slots, "normal moves complete"), "final normal-move state survives actual NBT");
        engine.close(session);
    }

    // ------------------------------------------------------------------
    // Sort/search/lock/remember/filtered bulk operations on a 54-slot bag
    // ------------------------------------------------------------------
    private static void sortStacksAcrossPages() {
        List<ItemStack> bag=emptyBag(MenuRules.Tier.NETHERITE);
        var shortLimit=apple(7);
        shortLimit.set(DataComponents.MAX_STACK_SIZE,10);
        bag.set(0,shortLimit);
        bag.set(1,stone(1)); // locked and also has a matching stack on page 2.
        bag.set(2,stone(17)); // remembered, must not supply or receive any sorting.
        bag.set(37,stone(63));
        bag.set(44,apple(3));
        bag.set(65,stone(8));
        bag.set(79,stone(64));
        bag.set(80,shortLimit.copyWithCount(9));
        var root=withProfile(rootWith(MenuRules.Tier.NETHERITE,OWNER,INSTANCE,bag),
            new int[]{1},2,"minecraft:stone");
        var storage=new FakeStorage(single(root,stone(21),apple(1)));
        var engine=engine();
        var opened=engine.open(OWNER,storage);
        check(opened.ok(),"81-slot bag opened for cross-page sort");
        var request=request(MenuRules.Action.SORT,-1,false);
        var before=storage.snapshot();
        storage.failOnCall=1;
        var failure=engine.submit(opened.session(),storage,0,request);
        check(!failure.ok()&&failure.refusal()==BackpackEngine.Refusal.WRITE_FAILED
            &&sameList(storage.snapshot(),before),"failed root write leaves every previous stack and revision intact");
        var sorted=engine.submit(opened.session(),storage,0,request);
        var slots=NmsMenuData.read(storage.get(HELD)).slots();
        check(sorted.ok()&&sorted.revision()==1&&sorted.moved()==0&&slots.size()==81,"sort combines both pages without a player transfer");
        check(ItemStack.matches(slots.get(0),shortLimit.copyWithCount(10))
            &&ItemStack.matches(slots.get(3),apple(3))&&ItemStack.matches(slots.get(4),shortLimit.copyWithCount(6)),
            "custom max-10 applies across pages and retains stable order of identical labels with different components");
        check(slots.stream().filter(s->ItemStack.matches(s,stone(64))).count()==2&&hasCount(slots,stone(7))
            &&countIn(slots,stone(1))==153&&ItemStack.matches(slots.get(1),stone(1))&&ItemStack.matches(slots.get(2),stone(17)),
            "stone overflow makes two full 64 stacks and a remainder; fixed and reserved stacks are unchanged");
        check(contentTotals(before).equals(contentTotals(storage.snapshot())),"largest bag preserves every identity and quantity");
        int writes=storage.setCalls;
        var again=engine.submit(opened.session(),storage,sorted.revision(),request);
        check(again.ok()&&again.revision()==sorted.revision()&&storage.setCalls==writes,"repeat sort is idempotent and does not rewrite the bag");
        var stale=engine.submit(opened.session(),storage,0,request);
        check(!stale.ok()&&stale.refusal()==BackpackEngine.Refusal.STALE&&storage.setCalls==writes,
            "old menu revision cannot repeat the write");
        engine.close(opened.session());
    }

    private static void menuOperations() {
        List<ItemStack> bag = emptyBag(MenuRules.Tier.GOLD);
        bag.set(0, stone(50));
        bag.set(40, apple(10));
        List<ItemStack> inventory = single(rootWith(MenuRules.Tier.GOLD, OWNER, INSTANCE, bag),
                ItemStack.EMPTY, stone(20), apple(30), new ItemStack(Items.EMERALD).copyWithCount(7));
        FakeStorage storage = new FakeStorage(inventory);
        BackpackEngine engine = engine();
        BackpackEngine.Opened opened = engine.open(OWNER, storage);
        check(opened.ok(), "54-slot gold backpack opens");
        BackpackEngine.Session session = opened.session();
        eq(opened.slots().size(), 54, "gold menu exposes 54 slots");

        BackpackEngine.Result remember = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.REMEMBER, 0, false));
        check(remember.ok() && remember.revision() == 1 && remember.moved() == 0,
                "remember slot records a preference without moving an item");
        check("minecraft:stone".equals(engine.snapshot(session, storage).profile().remembered().get(0)),
                "remembered preference stores the stone item key");
        Map<String, Integer> before = contentTotals(storage.slots);
        BackpackEngine.Result lock = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.LOCK, 0, false));
        check(lock.ok() && lock.revision() == 2
                        && engine.snapshot(session, storage).profile().locked().contains(0),
                "lock slot marks stone slot locked on the bag profile");
        check(contentTotals(storage.slots).equals(before), "lock leaves item content unchanged");
        List<ItemStack> lockedState = copyList(storage.slots);
        BackpackEngine.Result lockedTake = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.TAKE, 0, true));
        check(lockedTake.ok() && lockedTake.moved() == 0 && lockedTake.revision() == 2,
                "taking from a locked slot is a no-op");
        check(sameList(storage.slots, lockedState), "locked take leaves stored stone unchanged");

        before = contentTotals(storage.slots);
        BackpackEngine.Result rememberedStore = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.STORE_ALL, 0, false, MenuRules.Filter.REMEMBERED, ""));
        check(rememberedStore.ok() && rememberedStore.moved() == 20 && rememberedStore.revision() == 3,
                "filtered STORE_ALL moves only the remembered stone stack");
        check(contentTotals(storage.slots).equals(before), "remembered STORE_ALL conserves content");
        check(countIn(bagOf(storage.slots.get(HELD)), stone(1)) == 70
                        && countIn(bagOf(storage.slots.get(HELD)), apple(1)) == 10,
                "remembered STORE_ALL deposits stone20 beside locked stone50 and leaves apple");
        check(ItemStack.matches(storage.slots.get(3), new ItemStack(Items.EMERALD).copyWithCount(7)),
                "remembered STORE_ALL leaves unrelated emerald in the player inventory");

        before = contentTotals(storage.slots);
        BackpackEngine.Result search = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.STORE_ALL, 0, false, MenuRules.Filter.ALL, "apple"));
        check(search.ok() && search.moved() == 30 && search.revision() == 4,
                "search-filtered STORE_ALL deposits exactly the apple stack");
        check(contentTotals(storage.slots).equals(before), "search STORE_ALL conserves content");
        check(countIn(bagOf(storage.slots.get(HELD)), apple(1)) == 40,
                "apple10 merges into apple30 in the searched bag");
        check(ItemStack.matches(storage.slots.get(3), new ItemStack(Items.EMERALD).copyWithCount(7)),
                "search STORE_ALL does not move emerald in another player slot");

        BackpackEngine.Result sort = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.SORT, 0, false));
        check(sort.ok() && sort.revision() == 5 && sort.moved() == 0,
                "SORT reorders free bag positions and remains accepted");
        List<ItemStack> sorted = bagOf(storage.slots.get(HELD));
        check(ItemStack.matches(sorted.get(0), stone(50))
                        && ItemStack.matches(sorted.get(1), apple(40))
                        && ItemStack.matches(sorted.get(2), stone(20)),
                "SORT keeps locked slot0 and places apple40 then stone20 in ascending free order");

        BackpackEngine.Result takeApple = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.TAKE, 1, true));
        check(takeApple.ok() && takeApple.moved() == 1 && takeApple.revision() == 6,
                "single take withdraws one apple from the sorted apple stack");
        check(ItemStack.matches(storage.slots.get(0), apple(1)), "withdrawn apple fills first empty player slot");
        check(ItemStack.matches(bagOf(storage.slots.get(HELD)).get(1), apple(39)),
                "sorted apple stack is reduced by exactly one");
        BackpackEngine.Result takeStone = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.TAKE, 2, true));
        check(takeStone.ok() && takeStone.moved() == 1 && takeStone.revision() == 7,
                "single take withdraws one stone from the sorted stone stack");
        check(ItemStack.matches(storage.slots.get(1), stone(1)), "withdrawn stone fills next empty player slot");

        before = contentTotals(storage.slots);
        BackpackEngine.Result restock = engine.submit(session, storage, session.revision(),
                request(MenuRules.Action.RESTOCK, 0, false));
        check(restock.ok() && restock.moved() == 58 && restock.revision() == 8,
                "RESTOCK moves remaining apple39 and stone19 into matching player stacks");
        check(contentTotals(storage.slots).equals(before), "RESTOCK conserves all item components");
        check(ItemStack.matches(storage.slots.get(0), apple(40))
                        && ItemStack.matches(storage.slots.get(1), stone(20)),
                "restocked player stacks are apple40 and stone20");
        List<ItemStack> finalBag = bagOf(storage.slots.get(HELD));
        check(ItemStack.matches(finalBag.get(0), stone(50))
                        && finalBag.subList(1, 27).stream().allMatch(ItemStack::isEmpty),
                "locked stone50 remains in slot0 and restock empties free bag slots");
        MenuRules.Profile profile = engine.snapshot(session, storage).profile();
        check(profile.locked().contains(0) && "minecraft:stone".equals(profile.remembered().get(0)),
                "lock and remembered key persist in the reopened snapshot profile");
        check(profile.tier() == MenuRules.Tier.GOLD, "sort/search operations preserve the gold tier");
        check(roundTrip(storage.slots, "after sort/search/lock/memory/restock"),
                "profile and computed bag survive actual NBT round trip");
        engine.close(session);
    }

    // ------------------------------------------------------------------
    // Identity/session isolation and a real NBT restart simulation
    // ------------------------------------------------------------------
    private static void identityAndRestart() {
        BackpackEngine engine = engine();
        List<ItemStack> first = single(NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE), stone(7));
        FakeStorage firstStorage = new FakeStorage(first);
        BackpackEngine.Opened opened = engine.open(OWNER, firstStorage);
        check(opened.ok(), "owner opens the first backpack");
        BackpackEngine.Session firstSession = opened.session();
        expectOpenRefusal(engine.open(OWNER, firstStorage), BackpackEngine.Refusal.SESSION_BUSY,
                "same viewer cannot open a second session over the same inventory/backpack");
        expectOpenRefusal(engine.open(OTHER, firstStorage), BackpackEngine.Refusal.SESSION_BUSY,
                "two players cannot lease the same instance");

        List<ItemStack> second = single(NmsMenuData.create(MenuRules.Tier.LEATHER, OTHER, INSTANCE_B), apple(9));
        FakeStorage secondStorage = new FakeStorage(second);
        BackpackEngine.Opened other = engine.open(OTHER, secondStorage);
        check(other.ok(), "a different owner and instance can be open concurrently");
        check(!other.session().instance().equals(firstSession.instance()),
                "two open backpacks have distinct instance identities");
        BackpackEngine.Result firstDeposit = engine.submit(firstSession, firstStorage, 0,
                request(MenuRules.Action.DEPOSIT, 0, false));
        check(firstDeposit.ok() && firstDeposit.moved() == 7 && firstDeposit.revision() == 1,
                "first owner's deposit succeeds");
        List<ItemStack> firstBeforeSecond = copyList(firstStorage.slots);
        BackpackEngine.Result secondDeposit = engine.submit(other.session(), secondStorage, 0,
                request(MenuRules.Action.DEPOSIT, 0, false));
        check(secondDeposit.ok() && secondDeposit.moved() == 9 && secondDeposit.revision() == 1,
                "second owner's deposit succeeds independently");
        check(sameList(firstStorage.slots, firstBeforeSecond),
                "writing second backpack does not touch first inventory state");
        check(hasCount(bagOf(firstStorage.slots.get(HELD)), stone(7))
                        && hasCount(bagOf(secondStorage.slots.get(HELD)), apple(9)),
                "each session wrote only its own owner/instance bag");

        check(engine.close(firstSession), "closing the first session reports success");
        check(!engine.isActive(firstSession), "closed first session is no longer active");
        check(!engine.close(firstSession), "closing the same session again is a harmless false");
        List<ItemStack> closedBefore = copyList(firstStorage.slots);
        BackpackEngine.Result closed = engine.submit(firstSession, firstStorage, 1,
                request(MenuRules.Action.DEPOSIT, 1, false));
        expectRefusal(closed, BackpackEngine.Refusal.SESSION_CLOSED, "closed session cannot mutate inventory");
        check(sameList(firstStorage.slots, closedBefore), "closed-session refusal leaves inventory unchanged");

        BackpackEngine.Opened reopened = engine.open(OWNER, firstStorage);
        check(reopened.ok() && reopened.session().instance().equals(INSTANCE)
                        && reopened.session().revision() == 1,
                "closed backpack reopens with saved instance and revision");
        check(hasCount(bagOf(firstStorage.slots.get(HELD)), stone(7)),
                "reopened first backpack still contains its stone");
        check(engine.close(reopened.session()), "reopened session closes cleanly");

        List<ItemStack> decoded = codec.decodeInventory(
                codec.encodeInventory(firstStorage.slots, BackpackEngine.Limits.CONSERVATIVE.inventoryBytes()),
                BackpackEngine.Limits.CONSERVATIVE.inventoryBytes());
        check(sameList(decoded, firstStorage.slots), "closed state survives real NBT encode/decode");
        FakeStorage afterRestart = new FakeStorage(decoded);
        BackpackEngine restarted = engine();
        BackpackEngine.Opened restart = restarted.open(OWNER, afterRestart);
        check(restart.ok() && restart.session().revision() == 1
                        && hasCount(bagOf(afterRestart.slots.get(HELD)), stone(7)),
                "fresh engine reopens NBT-restored backpack with content and revision");
        List<ItemStack> stable = copyList(afterRestart.slots);
        BackpackEngine.Result staleRevision = restarted.submit(restart.session(), afterRestart, 0,
                request(MenuRules.Action.DEPOSIT, 2, false));
        expectRefusal(staleRevision, BackpackEngine.Refusal.STALE, "wrong expected revision is stale");
        check(sameList(afterRestart.slots, stable), "stale-revision refusal leaves state unchanged");

        afterRestart.slots.set(HELD, NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE_C));
        List<ItemStack> swapped = copyList(afterRestart.slots);
        BackpackEngine.Result staleRoot = restarted.submit(restart.session(), afterRestart, 1,
                request(MenuRules.Action.DEPOSIT, 2, false));
        expectRefusal(staleRoot, BackpackEngine.Refusal.STALE, "swapping in another valid backpack is stale");
        check(sameList(afterRestart.slots, swapped), "swapped-root refusal leaves the replacement untouched");
        check(restarted.close(restart.session()), "stale session can still be closed after a root swap");

        BackpackEngine.Opened invalid = restarted.open(OWNER,
                new FakeStorage(single(new ItemStack(Items.STONE))));
        expectOpenRefusal(invalid, BackpackEngine.Refusal.INVALID_ITEM, "non-backpack held item cannot open");
        var physical=new FakeStorage(single(NmsMenuData.create(MenuRules.Tier.LEATHER, OTHER, INSTANCE_C)));
        var previous=restarted.open(OTHER,physical);
        var received=physical.get(HELD); physical.set(HELD,ItemStack.EMPTY);
        var recipient=new FakeStorage(single(received,stone(9)));
        var handed=restarted.open(OWNER,recipient);
        check(handed.ok()&&!restarted.isActive(previous.session()),"real handoff releases old lease and grants new holder");
        var detachedView=new FakeStorage(recipient.snapshot());
        expectRefusal(restarted.submit(handed.session(),detachedView,0,request(MenuRules.Action.DEPOSIT,0,false)),BackpackEngine.Refusal.INVALID_SESSION,"lease cannot operate on a different inventory with identical contents");
        var deposited=restarted.submit(handed.session(),recipient,0,request(MenuRules.Action.DEPOSIT,0,false));
        check(deposited.ok()&&deposited.moved()==9&&NmsMenuData.read(recipient.get(HELD)).owner().equals(OTHER),"recipient can write; legacy creator unchanged");
        expectRefusal(restarted.submit(previous.session(),physical,0,request(MenuRules.Action.TAKE,0,false)),BackpackEngine.Refusal.SESSION_CLOSED,"old GUI cannot use bag after transfer");
        expectOpenRefusal(restarted.open(OTHER,physical),BackpackEngine.Refusal.INVALID_ITEM,"former creator cannot remotely reopen");
        restarted.close(handed.session());
        recipient.set(0,recipient.get(HELD));
        expectOpenRefusal(restarted.open(OWNER,recipient),BackpackEngine.Refusal.INVALID_ITEM,"duplicate local instance refused");
        recipient.set(0,ItemStack.EMPTY);
        var malformed=received.copy();var badTag=malformed.get(DataComponents.CUSTOM_DATA).copyTag();
        badTag.getCompound(NmsMenuData.ROOT_KEY).orElseThrow().putString("instance","invalid ID");
        malformed.set(DataComponents.CUSTOM_DATA,CustomData.of(badTag));recipient.set(HELD,malformed);
        expectOpenRefusal(restarted.open(OWNER,recipient),BackpackEngine.Refusal.INVALID_ITEM,"malformed identity refused");
    }

    private static void expectOpenRefusal(BackpackEngine.Opened opened, BackpackEngine.Refusal refusal,
                                          String label) {
        check(!opened.ok() && opened.refusal() == refusal,
                label + " (accepted=" + opened.accepted() + ", refusal=" + opened.refusal()
                        + ", detail=" + opened.detail() + ")");
    }

    // ------------------------------------------------------------------
    // Menu clock, nested container and main-thread guards
    // ------------------------------------------------------------------
    private static void guards() {
        BackpackEngine engine = engine();
        List<ItemStack> inventory = single(NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE),
                ItemStack.EMPTY, clock(1), stone(5));
        FakeStorage storage = new FakeStorage(inventory);
        BackpackEngine.Opened opened = engine.open(OWNER, storage);
        check(opened.ok(), "regular inventory held clock does not block opening its backpack");
        BackpackEngine.Session session = opened.session();
        List<ItemStack> before = copyList(storage.slots);
        BackpackEngine.Result clockRefusal = engine.submit(session, storage, 0,
                request(MenuRules.Action.DEPOSIT, 1, false));
        expectRefusal(clockRefusal, BackpackEngine.Refusal.MENU_CLOCK,
                "depositing a clock protected by the menu clock guard is refused");
        check(sameList(storage.slots, before) && engine.isActive(session) && session.revision() == 0,
                "menu clock refusal leaves state and active session unchanged");
        BackpackEngine.Result stoneDeposit = engine.submit(session, storage, 0,
                request(MenuRules.Action.DEPOSIT, 2, false));
        check(stoneDeposit.ok() && stoneDeposit.moved() == 5 && stoneDeposit.revision() == 1,
                "ordinary stone still deposits after clock refusal");
        check(ItemStack.matches(storage.slots.get(1), clock(1)),
                "refused clock remains in its player slot");
        engine.close(session);

        List<ItemStack> bagWithClock = emptyBag(MenuRules.Tier.LEATHER);
        bagWithClock.set(2, clock(1));
        FakeStorage clockBag = new FakeStorage(
                single(rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE_C, bagWithClock)));
        expectOpenRefusal(engine.open(OWNER, clockBag), BackpackEngine.Refusal.MENU_CLOCK,
                "bag already containing a guarded clock cannot open");

        List<ItemStack> bagWithBag = emptyBag(MenuRules.Tier.LEATHER);
        bagWithBag.set(3, NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE_B));
        FakeStorage nestedBag = new FakeStorage(
                single(rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE, bagWithBag)));
        expectOpenRefusal(engine.open(OWNER, nestedBag), BackpackEngine.Refusal.NESTED_ITEM,
                "bag containing another backpack cannot open");

        List<ItemStack> nestedInventory = single(NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE),
                ItemStack.EMPTY,
                NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE_B), stone(6));
        FakeStorage nestedDeposit = new FakeStorage(nestedInventory);
        BackpackEngine.Opened nestedOpen = engine.open(OWNER, nestedDeposit);
        check(nestedOpen.ok(), "holding a second backpack in a normal slot does not block opening first");
        List<ItemStack> nestedBefore = copyList(nestedDeposit.slots);
        BackpackEngine.Result nestedRefusal = engine.submit(nestedOpen.session(), nestedDeposit, 0,
                request(MenuRules.Action.DEPOSIT, 1, false));
        expectRefusal(nestedRefusal, BackpackEngine.Refusal.NESTED_ITEM,
                "nested backpack offered to a bag is refused");
        check(sameList(nestedDeposit.slots, nestedBefore) && engine.isActive(nestedOpen.session()),
                "nested-backpack refusal leaves the inventory and session unchanged");
        BackpackEngine.Result ordinaryAfterNested = engine.submit(nestedOpen.session(), nestedDeposit, 0,
                request(MenuRules.Action.DEPOSIT, 2, false));
        check(ordinaryAfterNested.ok() && ordinaryAfterNested.moved() == 6
                        && ordinaryAfterNested.revision() == 1,
                "ordinary item still deposits after nested-backpack no-op");
        engine.close(nestedOpen.session());

        AtomicBoolean mainThread = new AtomicBoolean(false);
        BackpackEngine threaded = engine(mainThread::get);
        List<ItemStack> threadInventory = single(NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE),
                ItemStack.EMPTY, stone(4));
        FakeStorage threadStorage = new FakeStorage(threadInventory);
        expectOpenRefusal(threaded.open(OWNER, threadStorage), BackpackEngine.Refusal.WRONG_THREAD,
                "open from a non-main thread is refused");
        mainThread.set(true);
        BackpackEngine.Opened threadOpen = threaded.open(OWNER, threadStorage);
        check(threadOpen.ok(), "same state opens after returning to the main thread");
        mainThread.set(false);
        List<ItemStack> threadBefore = copyList(threadStorage.slots);
        BackpackEngine.Result threadRefusal = threaded.submit(threadOpen.session(), threadStorage, 0,
                request(MenuRules.Action.DEPOSIT, 1, false));
        expectRefusal(threadRefusal, BackpackEngine.Refusal.WRONG_THREAD,
                "mutation from a non-main thread is refused");
        check(sameList(threadStorage.slots, threadBefore) && threaded.isActive(threadOpen.session())
                        && threadOpen.session().revision() == 0,
                "thread refusal leaves inventory and session unchanged");
        mainThread.set(true);
        BackpackEngine.Result threadAccepted = threaded.submit(threadOpen.session(), threadStorage, 0,
                request(MenuRules.Action.DEPOSIT, 1, false));
        check(threadAccepted.ok() && threadAccepted.moved() == 4 && threadAccepted.revision() == 1,
                "same operation succeeds after returning to the main thread");
        threaded.close(threadOpen.session());
    }

    // ------------------------------------------------------------------
    // Optional native pickup adapter: pure rule -> same fenced transaction
    // ------------------------------------------------------------------
    private static org.bukkit.inventory.ItemStack bukkit(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : CraftItemStack.asBukkitCopy(stack);
    }

    private static List<org.bukkit.inventory.ItemStack> bukkitList(List<ItemStack> source) {
        List<org.bukkit.inventory.ItemStack> result = new ArrayList<>(source.size());
        for (ItemStack stack : source) result.add(bukkit(stack));
        return result;
    }

    private static ItemStack withProfile(ItemStack root, int[] locked, int memorySlot, String memoryKey) {
        CompoundTag data = root.get(DataComponents.CUSTOM_DATA).copyTag();
        CompoundTag tag = data.getCompound(NmsMenuData.ROOT_KEY).orElseThrow();
        tag.putIntArray("locked", locked);
        CompoundTag memory = new CompoundTag();
        if (memorySlot >= 0) memory.putString(Integer.toString(memorySlot), memoryKey);
        tag.put("memory", memory);
        root.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return root;
    }

    /** Counts one item kind across the 35 carried slots plus the worn backpack's contents. */
    private static int carriedCount(List<ItemStack> regular, ItemStack sample) {
        int total = 0;
        for (int i = 0; i < regular.size(); i++) {
            if (i == HELD) continue;
            ItemStack stack = regular.get(i);
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, sample)) total += stack.getCount();
        }
        NmsMenuData.Bag bag = NmsMenuData.read(regular.get(HELD));
        for (ItemStack stack : bag.slots()) {
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, sample)) total += stack.getCount();
        }
        return total;
    }

    private static void nativePickup() {
        MenuRules.Tier tier = MenuRules.Tier.DIAMOND;
        List<ItemStack> bag = emptyBag(tier);
        bag.set(0, stone(60));
        bag.set(1, apple(5));
        bag.set(53, customSword(1));
        List<ItemStack> before = single(rootWith(tier, OWNER, INSTANCE, bag), stone(10), stone(64));
        before.set(3, customEmerald(7));
        before.set(5, apple(5));
        List<ItemStack> after = copyList(before);
        after.set(0, stone(19)); // vanilla already completed the pickup of nine stone
        FakeStorage storage = new FakeStorage(after);
        BackpackEngine engine = engine();
        NativePickupAdapter adapter = new NativePickupAdapter(engine, player -> null, player -> true);
        PaperNativePickup.View view = adapter.capture(OWNER, storage);
        check(view != null && view.authority() == engine && view.revision() == 0 && view.heldSlot() == HELD
                        && view.bag().equals(INSTANCE) && view.contents().size() == tier.slots,
                "adapter captures the worn 54-slot bag with identity, revision and held slot");
        check(view.contents().get(0) != null && view.contents().get(0).getAmount() == 60
                        && view.contents().get(1).getAmount() == 5
                        && view.contents().get(53) != null && view.contents().get(53).getAmount() == 1
                        && view.contents().get(2) == null && view.contents().get(52) == null,
                "capture preserves first/last custom item, middle and trailing empty positions");
        check(adapter.capture(OTHER, storage) != null, "recipient can capture the physically held bag");
        check(adapter.ordinaryItem(bukkit(stone(3))), "ordinary stone passes adapter classification");
        check(!adapter.ordinaryItem(bukkit(customEmerald(2))), "non-vanilla metadata is kept on the native route");
        check(!adapter.ordinaryItem(bukkit(clock(1))), "deprecated clock is rejected by native pickup");
        check(!adapter.ordinaryItem(bukkit(NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE_B))),
                "a nested backpack is rejected by native pickup");
        check(!adapter.ordinaryItem(bukkit(payload('n', 9000))),
                "an item over the item budget is rejected by native pickup");

        var found = UpgradeRules.nativePickup(BUKKIT_STACKS, bukkitList(before), bukkitList(after),
                view.contents(), HELD, bukkit(stone(9)), 9);
        check(found.isPresent(), "real Bukkit stacks produce an all-or-nothing pickup plan");
        UpgradeRules.PickupPlan<org.bukkit.inventory.ItemStack> plan = found.orElseThrow();
        check(plan.moved() == 9 && plan.expectedStorage().equals(bukkitList(after))
                        && plan.expectedBag().equals(view.contents()),
                "pickup plan uses the post-pickup storage and captured bag as expectations");
        check(plan.nextStorage().equals(bukkitList(before)),
                "pickup plan relocates the vanilla-observed gain out of the player inventory");
        check(plan.nextBag().get(0).getAmount() == 64 && plan.nextBag().get(1).getAmount() == 5
                        && plan.nextBag().get(2).getAmount() == 5 && plan.nextBag().get(53).getAmount() == 1,
                "pickup plan fills the existing stack, then the first empty position, preserving neighbours");

        FakeStorage wrongAuthority = new FakeStorage(after);
        PaperNativePickup.View wrongView = new PaperNativePickup.View(view.bag(), view.revision(),
                view.heldSlot(), new Object(), view.contents());
        check(adapter.apply(OWNER, wrongAuthority, wrongView, plan) == PaperNativePickup.Result.UNCHANGED
                        && wrongAuthority.setCalls == 0,
                "adapter refuses a view from a different authority without writes");
        FakeStorage wrongRevision = new FakeStorage(after);
        PaperNativePickup.View futureView = new PaperNativePickup.View(view.bag(), view.revision() + 1,
                view.heldSlot(), view.authority(), view.contents());
        check(adapter.apply(OWNER, wrongRevision, futureView, plan) == PaperNativePickup.Result.UNCHANGED
                        && wrongRevision.setCalls == 0,
                "adapter refuses a stale revision without writes");
        FakeStorage changed = new FakeStorage(after);
        changed.slots.set(0, stone(18));
        check(adapter.apply(OWNER, changed, view, plan) == PaperNativePickup.Result.UNCHANGED
                        && changed.setCalls == 0,
                "adapter refuses when the post-pickup player inventory changed again");

        FakeStorage success = new FakeStorage(after);
        PaperNativePickup.Result applied = adapter.apply(OWNER, success, view, plan);
        check(applied == PaperNativePickup.Result.APPLIED, "adapter commits a normal pickup plan as APPLIED");
        check(success.setCalls == 2, "normal pickup commits exactly the changed player slot and root slot");
        List<ItemStack> moved = success.snapshot();
        boolean unchangedOthers = true;
        for (int i = 0; i < BackpackEngine.PLAYER_SLOTS; i++) {
            if (i != HELD && !ItemStack.matches(moved.get(i), before.get(i))) unchangedOthers = false;
        }
        check(unchangedOthers, "pickup restores every unchanged player slot exactly");
        NmsMenuData.Bag updated = NmsMenuData.read(moved.get(HELD));
        check(updated.instance().equals(INSTANCE) && updated.owner().equals(OWNER) && updated.revision() == 1,
                "pickup keeps bag identity and owner and advances revision once");
        check(updated.slots().get(0).getCount() == 64 && updated.slots().get(1).getCount() == 5
                        && updated.slots().get(2).getCount() == 5 && updated.slots().get(53).getCount() == 1,
                "committed bag contains the native gain in fixed slots without disturbing custom items");
        check(carriedCount(moved, stone(1)) == 143
                        && carriedCount(moved, customEmerald(1)) == 7
                        && carriedCount(moved, customSword(1)) == 1,
                "pickup transaction conserves stone, custom emerald and custom sword totals");
        int stableCalls = success.setCalls;
        check(adapter.apply(OWNER, success, view, plan) == PaperNativePickup.Result.UNCHANGED
                        && success.setCalls == stableCalls,
                "replaying the old pickup view after commit is refused without writes");
        PaperNativePickup.View afterPickup = adapter.capture(OWNER, success);
        check(afterPickup != null && afterPickup.revision() == 1
                        && afterPickup.contents().get(0).getAmount() == 64
                        && afterPickup.contents().get(2).getAmount() == 5,
                "fresh capture after pickup observes revision one and the committed contents");

        List<ItemStack> lockedBag = emptyBag(MenuRules.Tier.LEATHER);
        lockedBag.set(0, stone(63));
        ItemStack lockedRoot = withProfile(rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE_B, lockedBag),
                new int[]{0}, -1, "");
        List<ItemStack> lockedBefore = single(lockedRoot, stone(10));
        List<ItemStack> lockedAfter = copyList(lockedBefore);
        lockedAfter.set(0, stone(19));
        FakeStorage lockedStorage = new FakeStorage(lockedAfter);
        NativePickupAdapter lockedAdapter = new NativePickupAdapter(engine(), player -> null, player -> true);
        PaperNativePickup.View lockedView = lockedAdapter.capture(OWNER, lockedStorage);
        check(lockedView != null && NmsMenuData.read(lockedStorage.slots.get(HELD)).profile().locked().contains(0),
                "locked pickup fixture is a valid backpack with slot zero locked");
        var lockedFound = UpgradeRules.nativePickup(BUKKIT_STACKS, bukkitList(lockedBefore), bukkitList(lockedAfter),
                lockedView.contents(), HELD, bukkit(stone(9)), 9);
        check(lockedFound.isPresent() && lockedFound.get().nextBag().get(0).getAmount() == 64
                        && lockedFound.get().nextBag().get(1).getAmount() == 8,
                "pure pickup rule proposes touching a locked slot before the adapter guard");
        check(lockedAdapter.apply(OWNER, lockedStorage, lockedView, lockedFound.orElseThrow())
                        == PaperNativePickup.Result.UNCHANGED
                        && lockedStorage.setCalls == 0 && sameList(lockedStorage.snapshot(), lockedAfter),
                "adapter refuses pickup into a locked bag slot with zero writes");

        List<ItemStack> rememberedBag = emptyBag(MenuRules.Tier.LEATHER);
        rememberedBag.set(0, stone(63));
        ItemStack rememberedRoot = withProfile(rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE_C, rememberedBag),
                new int[]{}, 1, "minecraft:apple");
        List<ItemStack> rememberedBefore = single(rememberedRoot, stone(10));
        List<ItemStack> rememberedAfter = copyList(rememberedBefore);
        rememberedAfter.set(0, stone(19));
        FakeStorage rememberedStorage = new FakeStorage(rememberedAfter);
        NativePickupAdapter rememberedAdapter = new NativePickupAdapter(engine(), player -> null, player -> true);
        PaperNativePickup.View rememberedView = rememberedAdapter.capture(OWNER, rememberedStorage);
        check(rememberedView != null && "minecraft:apple".equals(
                        NmsMenuData.read(rememberedStorage.slots.get(HELD)).profile().remembered().get(1)),
                "memory pickup fixture records slot one as apple-only");
        var rememberedFound = UpgradeRules.nativePickup(BUKKIT_STACKS, bukkitList(rememberedBefore),
                bukkitList(rememberedAfter), rememberedView.contents(), HELD, bukkit(stone(9)), 9);
        check(rememberedFound.isPresent() && rememberedFound.get().nextBag().get(0).getAmount() == 64
                        && rememberedFound.get().nextBag().get(1).getAmount() == 8,
                "pure pickup rule proposes writing stone into the remembered slot before the adapter guard");
        check(rememberedAdapter.apply(OWNER, rememberedStorage, rememberedView, rememberedFound.orElseThrow())
                        == PaperNativePickup.Result.UNCHANGED
                        && rememberedStorage.setCalls == 0 && sameList(rememberedStorage.snapshot(), rememberedAfter),
                "adapter refuses pickup into a remembered slot for another item with zero writes");

        List<ItemStack> brokenBefore = single(NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE_C), stone(10));
        List<ItemStack> brokenAfter = copyList(brokenBefore);
        brokenAfter.set(0, stone(19));
        FakeStorage broken = new FakeStorage(brokenAfter);
        BackpackEngine brokenEngine = engine();
        NativePickupAdapter brokenAdapter = new NativePickupAdapter(brokenEngine, player -> null, player -> true);
        PaperNativePickup.View brokenView = brokenAdapter.capture(OWNER, broken);
        var brokenFound = UpgradeRules.nativePickup(BUKKIT_STACKS, bukkitList(brokenBefore), bukkitList(brokenAfter),
                brokenView.contents(), HELD, bukkit(stone(9)), 9).orElseThrow();
        broken.failFromCall = 2;
        check(brokenAdapter.apply(OWNER, broken, brokenView, brokenFound) == PaperNativePickup.Result.QUARANTINED,
                "pickup adapter reports QUARANTINED when rollback is incomplete");
        check(broken.setCalls >= 2, "pickup rollback failure occurred after a partial storage write");
        expectOpenRefusal(brokenEngine.open(OWNER, broken), BackpackEngine.Refusal.ROLLBACK_FAILED,
                "pickup rollback failure quarantines that bag instance in the same engine");
        int brokenCalls = broken.setCalls;
        check(brokenAdapter.apply(OWNER, broken, brokenView, brokenFound) == PaperNativePickup.Result.UNCHANGED
                        && broken.setCalls == brokenCalls,
                "quarantined pickup bag refuses retry without rewriting uncertain storage");
    }

    // ------------------------------------------------------------------
    // Conservative raw-NBT budgets: exact-cap accepted, over-cap refused
    // ------------------------------------------------------------------
    private static void budgets() {
        BackpackEngine.Limits limits = BackpackEngine.Limits.CONSERVATIVE;
        ItemStack big = payload('q', 9000);
        int bigBytes = codec.measureItem(big, Integer.MAX_VALUE);
        check(bigBytes > limits.itemBytes(), "item fixture exceeds 8192 bytes (actual=" + bigBytes + ")");
        List<ItemStack> itemInventory = single(NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE),
                ItemStack.EMPTY, big);
        FakeStorage itemState = new FakeStorage(itemInventory);
        List<ItemStack> itemBefore = copyList(itemState.slots);
        BackpackEngine itemEngine = engine();
        BackpackEngine.Opened itemOpened = itemEngine.open(OWNER, itemState);
        expectOpenRefusal(itemOpened, BackpackEngine.Refusal.BUDGET, "oversized ordinary item is refused");
        check(itemOpened.detail() != null && itemOpened.detail().contains("8192"),
                "ordinary item budget detail names 8192");
        check(itemOpened.session() == null && sameList(itemState.slots, itemBefore),
                "oversized item open creates no session and leaves state unchanged");

        int lo = 1, hi = 1;
        while (measureBagPayload(hi, 27) <= limits.bagBytes()) {
            lo = hi;
            hi *= 2;
            if (hi > 500000) throw new AssertionError("no bag boundary found");
        }
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (measureBagPayload(mid, 27) > limits.bagBytes()) hi = mid;
            else lo = mid;
        }
        int bagLen = hi;
        int fits26 = measureBagPayload(bagLen, 26);
        int over27 = measureBagPayload(bagLen, 27);
        check(fits26 <= limits.bagBytes(),
                "bag boundary: 26 payloads fit (bytes=" + fits26 + ")");
        check(over27 > limits.bagBytes(),
                "bag boundary: adding 27th payload exceeds 65536 (bytes=" + over27 + ")");
        System.out.println("INFO bag-boundary payloadLength=" + bagLen + " root26=" + fits26 + " root27=" + over27);

        List<ItemStack> bag26 = payloadBag(26, bagLen);
        ItemStack boundaryRoot = rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE, bag26);
        FakeStorage bagState = new FakeStorage(single(boundaryRoot, payload('a', bagLen), stone(3)));
        BackpackEngine bagEngine = engine();
        BackpackEngine.Opened bagOpened = bagEngine.open(OWNER, bagState);
        check(bagOpened.ok(), "boundary backpack with 26 payloads opens; detail=" + bagOpened.detail());
        List<ItemStack> bagBefore = copyList(bagState.slots);
        BackpackEngine.Result bagTooBig = bagEngine.submit(bagOpened.session(), bagState, 0,
                request(MenuRules.Action.DEPOSIT, 0, false));
        expectRefusal(bagTooBig, BackpackEngine.Refusal.BUDGET,
                "depositing the 27th payload would exceed the root cap");
        check(bagTooBig.detail() != null && bagTooBig.detail().contains("65536"),
                "bag budget detail names 65536");
        check(sameList(bagState.slots, bagBefore), "bag budget refusal leaves state unchanged");
        check(bagEngine.isActive(bagOpened.session()) && bagOpened.session().revision() == 0,
                "bag budget refusal leaves session active at revision zero");
        Map<String, Integer> bagTotals = contentTotals(bagState.slots);
        BackpackEngine.Result bagStone = bagEngine.submit(bagOpened.session(), bagState, 0,
                request(MenuRules.Action.DEPOSIT, 1, false));
        check(bagStone.ok() && bagStone.moved() == 3 && bagStone.revision() == 1,
                "ordinary stone deposits after the bag budget refusal");
        check(contentTotals(bagState.slots).equals(bagTotals), "bag recovery deposit conserves totals");
        check(ItemStack.matches(bagOf(bagState.slots.get(HELD)).get(26), stone(3)),
                "stone lands in the otherwise empty 27th slot");
        check(roundTrip(bagState.slots, "bag budget recovery"), "bag budget recovery state survives NBT");
        bagEngine.close(bagOpened.session());

        int baseLo = 1, baseHi = 1;
        while (measureInventoryFixture(baseHi, 0) <= limits.inventoryBytes()) {
            baseLo = baseHi;
            baseHi *= 2;
            if (baseHi > 500000) throw new AssertionError("no inventory boundary found");
        }
        while (baseLo + 1 < baseHi) {
            int mid = (baseLo + baseHi) >>> 1;
            if (measureInventoryFixture(mid, 0) <= limits.inventoryBytes()) baseLo = mid;
            else baseHi = mid;
        }
        int invLen = baseLo;
        int base = measureInventoryFixture(invLen, 0);
        int slack = limits.inventoryBytes() - base;
        int withSlack = measureInventoryFixture(invLen, slack);
        check(withSlack == limits.inventoryBytes(),
                "inventory fixture reaches exact cap (bytes=" + withSlack + ", base=" + base + ", slack=" + slack + ")");
        System.out.println("INFO inventory-boundary payloadLength=" + invLen + " slack=" + slack
                + " before=" + withSlack);

        FakeStorage invState = new FakeStorage(inventoryFixture(invLen, slack));
        Map<String, Integer> invTotals = contentTotals(invState.slots);
        BackpackEngine invEngine = engine();
        BackpackEngine.Opened invOpened = invEngine.open(OWNER, invState);
        check(invOpened.ok(), "inventory exactly at 131072 bytes opens; detail=" + invOpened.detail());
        List<ItemStack> invBefore = copyList(invState.slots);
        check(bagOf(invBefore.get(HELD)).get(25).getCount() == 2,
                "inventory boundary source stack in bag slot25 has count two");
        BackpackEngine.Result invTooBig = invEngine.submit(invOpened.session(), invState, 0,
                request(MenuRules.Action.TAKE, 25, true));
        expectRefusal(invTooBig, BackpackEngine.Refusal.BUDGET,
                "single withdraw at the inventory budget boundary is refused");
        check(invTooBig.detail() != null && invTooBig.detail().contains("131072"),
                "inventory budget detail names 131072");
        check(sameList(invState.slots, invBefore), "inventory budget refusal leaves state unchanged");
        check(invEngine.isActive(invOpened.session()) && invOpened.session().revision() == 0,
                "inventory budget refusal leaves session active at revision zero");
        BackpackEngine.Result mergeAfterRefusal = invEngine.submit(invOpened.session(), invState, 0,
                request(MenuRules.Action.DEPOSIT, 1, false));
        check(mergeAfterRefusal.ok() && mergeAfterRefusal.moved() == 1
                        && mergeAfterRefusal.revision() == 1,
                "different-size filler deposits after inventory budget refusal");
        check(ItemStack.matches(invState.slots.get(1), ItemStack.EMPTY),
                "large filler leaves its player slot after the accepted deposit");
        check(bagOf(invState.slots.get(HELD)).get(25).getCount() == 2
                        && ItemStack.matches(bagOf(invState.slots.get(HELD)).get(26), invBefore.get(1)),
                "count-two source stays intact and filler lands in empty bag slot26");
        check(contentTotals(invState.slots).equals(invTotals), "inventory boundary content totals conserved");
        check(roundTrip(invState.slots, "inventory budget recovery"),
                "inventory budget recovery state survives actual NBT");
        invEngine.close(invOpened.session());
    }

    private static List<ItemStack> payloadBag(int count, int length) {
        List<ItemStack> bag = emptyBag(MenuRules.Tier.LEATHER);
        for (int i = 0; i < count; i++) bag.set(i, payload((char) ('A' + i), length));
        return bag;
    }

    private static int measureBagPayload(int length, int count) {
        return codec.measureItem(rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE,
                payloadBag(count, length)), Integer.MAX_VALUE);
    }

    /**
     * 26 payload stacks in the bag (slot25 has count 2), 33 regular payload
     * fillers, and regular slot1 is the same data as bag slot25 with an
     * adjustable extra string length. Withdraw-single creates a new regular
     * stack, while depositing the filler lands in the single remaining bag slot.
     */
    private static List<ItemStack> inventoryFixture(int length, int extra) {
        List<ItemStack> bag = payloadBag(26, length);
        bag.set(25, payload('Z', length).copyWithCount(2));
        ItemStack root = rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE, bag);
        List<ItemStack> regular = empty36();
        regular.set(HELD, root);
        int marker = 0;
        for (int slot = 0; slot < BackpackEngine.PLAYER_SLOTS; slot++) {
            if (slot == HELD || slot == 0 || slot == 35) continue;
            regular.set(slot, payload((char) ('a' + marker++), length));
        }
        regular.set(1, payload('Z', length + extra));
        return regular;
    }

    private static int measureInventoryFixture(int length, int extra) {
        return codec.measureInventory(inventoryFixture(length, extra), Integer.MAX_VALUE);
    }

    // ------------------------------------------------------------------
    // Full bag/full player no-loss behavior and close/reopen
    // ------------------------------------------------------------------
    private static void fullLifecycle() {
        List<ItemStack> fullBag = emptyBag(MenuRules.Tier.LEATHER);
        for (int i = 0; i < fullBag.size(); i++) fullBag.set(i, stone(64));
        FakeStorage state = new FakeStorage(
                single(rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE, fullBag), ItemStack.EMPTY, stone(5)));
        BackpackEngine engine = engine();
        BackpackEngine.Opened opened = engine.open(OWNER, state);
        check(opened.ok(), "full backpack opens");
        BackpackEngine.Session session = opened.session();
        List<ItemStack> before = copyList(state.slots);
        BackpackEngine.Result depositFull = engine.submit(session, state, 0,
                request(MenuRules.Action.DEPOSIT, 1, false));
        check(depositFull.ok() && depositFull.moved() == 0 && depositFull.revision() == 0,
                "depositing into a full bag is an accepted no-write no-op");
        check(sameList(state.slots, before), "full-bag deposit leaves all stacks unchanged");
        Map<String, Integer> totals = contentTotals(state.slots);
        BackpackEngine.Result take = engine.submit(session, state, 0,
                request(MenuRules.Action.TAKE, 0, true));
        check(take.ok() && take.moved() == 1 && take.revision() == 1,
                "single take from full bag moves one and advances revision");
        check(ItemStack.matches(state.slots.get(0), ItemStack.EMPTY)
                        && ItemStack.matches(state.slots.get(1), stone(6))
                        && ItemStack.matches(bagOf(state.slots.get(HELD)).get(0), stone(63)),
                "take fills player stone5 to6 and leaves stone63 in bag slot0");
        check(contentTotals(state.slots).equals(totals), "full-bag take conserves stone total");
        List<ItemStack> decoded = codec.decodeInventory(
                codec.encodeInventory(state.slots, BackpackEngine.Limits.CONSERVATIVE.inventoryBytes()),
                BackpackEngine.Limits.CONSERVATIVE.inventoryBytes());
        check(sameList(decoded, state.slots), "full-bag recovery state survives real NBT");
        check(engine.close(session), "full-bag session closes");
        BackpackEngine reopenedEngine = engine();
        FakeStorage reopenedStorage = new FakeStorage(decoded);
        BackpackEngine.Opened reopened = reopenedEngine.open(OWNER, reopenedStorage);
        check(reopened.ok() && reopened.session().revision() == 1
                        && ItemStack.matches(bagOf(reopenedStorage.slots.get(HELD)).get(0), stone(63)),
                "reopened full-bag fixture retains revision and stack count");
        reopenedEngine.close(reopened.session());

        List<ItemStack> fullInventory = single(
                rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE_C, emptyBag(MenuRules.Tier.LEATHER)), stone(64));
        for (int slot = 0; slot < BackpackEngine.PLAYER_SLOTS; slot++) {
            if (slot != HELD) fullInventory.set(slot, stone(64));
        }
        fullInventory.set(HELD, rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE_C,
                withSlot(emptyBag(MenuRules.Tier.LEATHER), 0, stone(64))));
        FakeStorage playerFull = new FakeStorage(fullInventory);
        BackpackEngine fullEngine = engine();
        BackpackEngine.Opened fullOpened = fullEngine.open(OWNER, playerFull);
        check(fullOpened.ok(), "backpack opens when every other player slot is full");
        List<ItemStack> fullBefore = copyList(playerFull.slots);
        BackpackEngine.Result fullTake = fullEngine.submit(fullOpened.session(), playerFull, 0,
                request(MenuRules.Action.TAKE, 0, true));
        check(fullTake.ok() && fullTake.moved() == 0 && fullTake.revision() == 0
                        && sameList(playerFull.slots, fullBefore),
                "taking from bag into a full player inventory is a no-write no-op");
        check(fullEngine.isActive(fullOpened.session()), "full-player no-op leaves the session active");
        fullEngine.close(fullOpened.session());
    }

    private static List<ItemStack> withSlot(List<ItemStack> source, int slot, ItemStack stack) {
        List<ItemStack> result = copyList(source);
        result.set(slot, stack);
        return result;
    }

    // ------------------------------------------------------------------
    // Injected storage failure: complete rollback, and honest rollback loss
    // ------------------------------------------------------------------
    private static void writeFailure() {
        BackpackEngine engine = engine();
        FakeStorage storage = new FakeStorage(single(
                NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE), ItemStack.EMPTY, stone(7)));
        BackpackEngine.Opened opened = engine.open(OWNER, storage);
        check(opened.ok(), "transaction fixture opens");
        BackpackEngine.Session session = opened.session();
        List<ItemStack> before = copyList(storage.slots);
        storage.setCalls = 0;
        storage.failOnCall = 2;
        BackpackEngine.Result transientFailure = engine.submit(session, storage, 0,
                request(MenuRules.Action.DEPOSIT, 1, false));
        expectRefusal(transientFailure, BackpackEngine.Refusal.WRITE_FAILED,
                "a thrown second write is reported as fully rolled back");
        check(sameList(storage.slots, before), "transient write failure restores both changed slots");
        check(storage.setCalls >= 4, "rollback wrote original player and backpack slots");
        check(engine.isActive(session) && session.revision() == 0,
                "transient failure keeps session active at prior revision");
        storage.failOnCall = -1;
        storage.setCalls = 0;
        BackpackEngine.Result retry = engine.submit(session, storage, 0,
                request(MenuRules.Action.DEPOSIT, 1, false));
        check(retry.ok() && retry.moved() == 7 && retry.revision() == 1
                        && hasCount(bagOf(storage.slots.get(HELD)), stone(7)),
                "same operation succeeds after transient storage recovers");
        engine.close(session);

        BackpackEngine brokenEngine = engine();
        FakeStorage broken = new FakeStorage(single(
                NmsMenuData.create(MenuRules.Tier.LEATHER, OWNER, INSTANCE_C), stone(7)));
        BackpackEngine.Opened brokenOpen = brokenEngine.open(OWNER, broken);
        check(brokenOpen.ok(), "rollback-failure fixture opens");
        broken.setCalls = 0;
        broken.failFromCall = 2;
        BackpackEngine.Result brokenResult = brokenEngine.submit(brokenOpen.session(), broken, 0,
                request(MenuRules.Action.DEPOSIT, 0, false));
        expectRefusal(brokenResult, BackpackEngine.Refusal.ROLLBACK_FAILED,
                "persistent write failure reports incomplete rollback");
        check(!brokenEngine.isActive(brokenOpen.session()),
                "incomplete rollback deactivates the session");
        BackpackEngine.Result afterBroken = brokenEngine.submit(brokenOpen.session(), broken, 0,
                request(MenuRules.Action.DEPOSIT, 0, false));
        expectRefusal(afterBroken, BackpackEngine.Refusal.SESSION_CLOSED,
                "session from incomplete rollback cannot be reused");
        List<ItemStack> brokenAfter = broken.snapshot();
        expectOpenRefusal(brokenEngine.open(OWNER, broken), BackpackEngine.Refusal.ROLLBACK_FAILED,
                "incomplete rollback quarantines the same backpack instance in this engine");
        check(sameList(broken.slots, brokenAfter),
                "quarantine refusal does not write or rewrite the uncertain storage");
    }

    private static void portableDiscSlot() {
        ItemStack cat = new ItemStack(Items.MUSIC_DISC_CAT);
        ItemStack chirp = new ItemStack(Items.MUSIC_DISC_CHIRP);
        check(PortableDiscSlot.validOriginalDisc(cat) && PortableDiscSlot.validOriginalDisc(chirp),
                "original single jukebox discs satisfy the dedicated-slot contract");
        check(!PortableDiscSlot.validOriginalDisc(stone(1))
                        && !PortableDiscSlot.validOriginalDisc(cat.copyWithCount(2)),
                "non-disc and stacked disc are refused by the dedicated-slot contract");
        ItemStack altered = cat.copy();
        altered.set(DataComponents.CUSTOM_NAME, Component.literal("modified disc"));
        check(!PortableDiscSlot.validOriginalDisc(altered),
                "a component-modified disc is refused by the dedicated-slot contract");

        for (MenuRules.Tier tier : MenuRules.Tier.values()) {
            BackpackEngine tierEngine = engine();
            List<ItemStack> fullBag = emptyBag(tier);
            for (int i = 0; i < fullBag.size(); i++) fullBag.set(i, stone(64));
            ItemStack root = rootWith(tier, OWNER, INSTANCE, fullBag);
            FakeStorage storage = new FakeStorage(single(root, cat.copy()));
            BackpackEngine.Opened opened = tierEngine.open(OWNER, storage);
            check(opened.ok() && opened.session().revision() == 0,
                    tier.name() + " dedicated-slot fixture opens at revision zero");
            if (!opened.ok()) continue;
            BackpackEngine.Session session = opened.session();
            check(tierEngine.portableDisc(session, storage).disc().isEmpty(),
                    tier.name() + " ordinary full-capacity bag starts with an empty dedicated slot");
            BackpackEngine.DiscTransfer stored = tierEngine.submitDisc(session, storage, 0,
                    PortableDiscSlot.Change.store(0, cat.copy()), () -> true);
            check(stored.transaction().ok() && stored.transaction().revision() == 1
                            && storage.slots.get(0).isEmpty(),
                    tier.name() + " stores one disc in the dedicated slot and consumes its exact source");
            check(ItemStack.matches(tierEngine.portableDisc(session, storage).disc(), cat)
                            && tierEngine.portableDisc(session, storage).revision() == 1,
                    tier.name() + " dedicated slot exposes the stored disc at the new revision");
            check(sameList(bagOf(storage.slots.get(HELD)), fullBag)
                            && bagOf(storage.slots.get(HELD)).size() == tier.slots,
                    tier.name() + " dedicated slot does not consume or resize ordinary capacity");
            List<ItemStack> roundTripped = codec.decodeInventory(
                    codec.encodeInventory(storage.slots, BackpackEngine.Limits.CONSERVATIVE.inventoryBytes()),
                    BackpackEngine.Limits.CONSERVATIVE.inventoryBytes());
            check(sameList(roundTripped, storage.slots)
                            && ItemStack.matches(PortableDiscSlot.read(roundTripped.get(HELD), codec), cat),
                    tier.name() + " dedicated slot and full bag survive real item NBT roundtrip");
            tierEngine.close(session);
        }

        BackpackEngine engine = engine();
        List<ItemStack> ordinaryBag = emptyBag(MenuRules.Tier.LEATHER);
        ordinaryBag.set(4, cat.copy());
        ItemStack root = rootWith(MenuRules.Tier.LEATHER, OWNER, INSTANCE, ordinaryBag);
        List<ItemStack> inventory = single(root, chirp.copy());
        FakeStorage storage = new FakeStorage(inventory);
        BackpackEngine.Opened wrongOwner = engine.open(OTHER, storage);
        check(wrongOwner.ok() && engine.close(wrongOwner.session()),"dedicated-slot menu accepts the real holder");
        BackpackEngine.Opened opened = engine.open(OWNER, storage);
        check(opened.ok(), "dedicated-slot lifecycle fixture opens for its holder");
        if (!opened.ok()) return;
        BackpackEngine.Session session = opened.session();
        check(engine.portableDisc(session, storage).disc().isEmpty()
                        && ItemStack.matches(bagOf(storage.slots.get(HELD)).get(4), cat),
                "a disc already in ordinary bag inventory is never promoted to the dedicated slot");

        storage.setCalls = 0;
        List<ItemStack> before = copyList(storage.slots);
        BackpackEngine.DiscTransfer cancelled = engine.submitDisc(session, storage, 0,
                PortableDiscSlot.Change.store(0, chirp.copy()), () -> false);
        check(!cancelled.transaction().ok()
                        && cancelled.transaction().refusal() == BackpackEngine.Refusal.INVALID_REQUEST
                        && sameList(storage.slots, before) && storage.setCalls == 0,
                "denied dedicated-slot store performs no write");
        BackpackEngine.DiscTransfer wrongRevision = engine.submitDisc(session, storage, 1,
                PortableDiscSlot.Change.store(0, chirp.copy()), () -> true);
        check(!wrongRevision.transaction().ok()
                        && wrongRevision.transaction().refusal() == BackpackEngine.Refusal.STALE
                        && sameList(storage.slots, before) && storage.setCalls == 0,
                "stale dedicated-slot revision leaves the state and source untouched");

        ItemStack[] invalid = {stone(1), cat.copyWithCount(2), altered.copy()};
        for (ItemStack bad : invalid) {
            storage.slots.set(0, bad.copy());
            List<ItemStack> invalidBefore = copyList(storage.slots);
            BackpackEngine.DiscTransfer refused = engine.submitDisc(session, storage, 0,
                    PortableDiscSlot.Change.store(0, bad.copy()), () -> true);
            BackpackEngine.Refusal expectedRefusal = bad.getCount() == 2
                    ? BackpackEngine.Refusal.INVALID_ITEM : BackpackEngine.Refusal.INVALID_REQUEST;
            check(!refused.transaction().ok()
                            && refused.transaction().refusal() == expectedRefusal
                            && sameList(storage.slots, invalidBefore) && storage.setCalls == 0,
                    "dedicated-slot store refuses " + bad.getItem() + " without mutation");
        }
        storage.slots.set(0, chirp.copy());
        AtomicBoolean permit = new AtomicBoolean(true);
        List<ItemStack> lateBefore = copyList(storage.slots);
        BackpackEngine.DiscTransfer late = engine.submitDisc(session, storage, 0,
                PortableDiscSlot.Change.store(0, chirp.copy()), () -> permit.getAndSet(false));
        check(!late.transaction().ok()
                        && late.transaction().refusal() == BackpackEngine.Refusal.STALE
                        && sameList(storage.slots, lateBefore) && storage.setCalls == 0,
                "late dedicated-slot permission revocation leaves the transaction unwritten");
        storage.slots.set(0, cat.copy());
        List<ItemStack> changedSource = copyList(storage.slots);
        BackpackEngine.DiscTransfer sourceChanged = engine.submitDisc(session, storage, 0,
                PortableDiscSlot.Change.store(0, chirp.copy()), () -> true);
        check(!sourceChanged.transaction().ok()
                        && sourceChanged.transaction().refusal() == BackpackEngine.Refusal.INVALID_REQUEST
                        && sameList(storage.slots, changedSource) && storage.setCalls == 0,
                "dedicated-slot store rechecks the exact detached source stack");
        storage.slots.set(0, chirp.copy());

        BackpackEngine.DiscTransfer stored = engine.submitDisc(session, storage, 0,
                PortableDiscSlot.Change.store(0, chirp.copy()), () -> true);
        check(stored.transaction().ok() && stored.transaction().revision() == 1
                        && storage.slots.get(0).isEmpty()
                        && ItemStack.matches(engine.portableDisc(session, storage).disc(), chirp),
                "dedicated-slot store commits the exact disc from the same root transaction");
        check(sameList(bagOf(storage.slots.get(HELD)), ordinaryBag),
                "storing a dedicated disc preserves an existing ordinary-bag disc and every bag slot");
        storage.slots.set(0, cat.copy());
        storage.setCalls = 0;
        List<ItemStack> occupiedBefore = copyList(storage.slots);
        BackpackEngine.DiscTransfer occupied = engine.submitDisc(session, storage, 1,
                PortableDiscSlot.Change.store(0, cat.copy()), () -> true);
        check(!occupied.transaction().ok()
                        && occupied.transaction().refusal() == BackpackEngine.Refusal.INVALID_REQUEST
                        && sameList(storage.slots, occupiedBefore) && storage.setCalls == 0,
                "a second disc cannot overwrite the occupied dedicated slot");
        storage.slots.set(0, stone(3));
        BackpackEngine.Result menuMove = engine.submit(session, storage, 1,
                request(MenuRules.Action.DEPOSIT, 0, false));
        check(menuMove.ok() && menuMove.revision() == 2
                        && countIn(bagOf(storage.slots.get(HELD)), stone(3)) == 3
                        && ItemStack.matches(engine.portableDisc(session, storage).disc(), chirp)
                        && engine.portableDisc(session, storage).revision() == 2,
                "ordinary menu transaction reencodes the root without losing the dedicated disc");

        byte[] encoded = codec.encodeInventory(storage.slots, BackpackEngine.Limits.CONSERVATIVE.inventoryBytes());
        List<ItemStack> decoded = codec.decodeInventory(encoded, BackpackEngine.Limits.CONSERVATIVE.inventoryBytes());
        check(sameList(decoded, storage.slots)
                        && ItemStack.matches(PortableDiscSlot.read(decoded.get(HELD), codec), chirp)
                        && ItemStack.matches(bagOf(decoded.get(HELD)).get(4), cat),
                "real NBT roundtrip preserves both the dedicated disc and the ordinary bag disc");

        for (int slot = 0; slot < BackpackEngine.PLAYER_SLOTS; slot++) {
            if (slot != HELD) storage.slots.set(slot, stone(64));
        }
        storage.setCalls = 0;
        List<ItemStack> fullBefore = copyList(storage.slots);
        BackpackEngine.DiscTransfer full = engine.submitDisc(session, storage, 2,
                PortableDiscSlot.Change.take(), () -> true);
        check(!full.transaction().ok()
                        && full.transaction().refusal() == BackpackEngine.Refusal.INVALID_REQUEST
                        && sameList(storage.slots, fullBefore) && storage.setCalls == 0
                        && ItemStack.matches(engine.portableDisc(session, storage).disc(), chirp),
                "taking a disc with a full player inventory preserves the dedicated slot and leaves no partial move");
        storage.slots.set(7, ItemStack.EMPTY);
        BackpackEngine.DiscTransfer taken = engine.submitDisc(session, storage, 2,
                PortableDiscSlot.Change.take(), () -> true);
        check(taken.transaction().ok() && taken.transaction().revision() == 3
                        && storage.slots.get(7).is(Items.MUSIC_DISC_CHIRP)
                        && countIn(storage.slots, chirp) == 1
                        && engine.portableDisc(session, storage).disc().isEmpty()
                        && ItemStack.matches(bagOf(storage.slots.get(HELD)).get(4), cat),
                "taking a disc moves exactly one stack to the first empty slot and clears only the dedicated slot");
        storage.setCalls = 0;
        List<ItemStack> emptyBefore = copyList(storage.slots);
        BackpackEngine.DiscTransfer takeEmpty = engine.submitDisc(session, storage, 3,
                PortableDiscSlot.Change.take(), () -> true);
        check(!takeEmpty.transaction().ok()
                        && takeEmpty.transaction().refusal() == BackpackEngine.Refusal.INVALID_REQUEST
                        && sameList(storage.slots, emptyBefore) && storage.setCalls == 0,
                "taking from an empty dedicated slot is a rejected no-write operation");
        engine.close(session);

        ItemStack malformed = storage.slots.get(HELD).copy();
        CompoundTag raw = malformed.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        raw.putString(PortableDiscSlot.KEY, "not-an-item");
        malformed.set(DataComponents.CUSTOM_DATA, CustomData.of(raw));
        FakeStorage dirty = new FakeStorage(single(malformed));
        BackpackEngine.Opened refused = engine.open(OWNER, dirty);
        check(!refused.ok() && refused.refusal() == BackpackEngine.Refusal.INVALID_ITEM
                        && dirty.setCalls == 0,
                "malformed dedicated-slot data is refused on open and never treated as empty");
    }

    private static final class FakeStorage implements BackpackEngine.Storage {
        private final List<ItemStack> slots;
        private final int heldIndex = HELD;
        ItemStack cursor=ItemStack.EMPTY;
        boolean failCursor;
        @Override public ItemStack cursor(){return cursor.copy();}
        @Override public void cursor(ItemStack value){
            cursor=value.copy();
            if(failCursor){failCursor=false;throw new IllegalStateException("injected cursor failure");}
        }
        int setCalls;
        int failOnCall = -1;
        int failFromCall = Integer.MAX_VALUE;

        private FakeStorage(List<ItemStack> source) {
            if (source == null || source.size() != BackpackEngine.PLAYER_SLOTS)
                throw new IllegalArgumentException("fake storage needs 36 slots");
            slots = copyList(source);
        }

        @Override public int heldSlot() { return heldIndex; }

        @Override public ItemStack get(int slot) {
            return slots.get(slot).copy();
        }

        @Override public void set(int slot, ItemStack value) {
            setCalls++;
            if (setCalls == failOnCall || setCalls >= failFromCall)
                throw new IllegalStateException("injected storage write failure");
            slots.set(slot, value == null || value.isEmpty() ? ItemStack.EMPTY : value.copy());
        }

        List<ItemStack> snapshot() {
            return copyList(slots);
        }
    }
}


