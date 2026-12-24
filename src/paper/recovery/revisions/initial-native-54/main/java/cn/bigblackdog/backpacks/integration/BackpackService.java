package cn.bigblackdog.backpacks.integration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.CapacityRecipes;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import cn.bigblackdog.backpacks.menu.PaperMenuController;
import cn.bigblackdog.backpacks.menu.PaperMenuUi;
import cn.bigblackdog.backpacks.menu.MenuScreen;
import cn.bigblackdog.backpacks.upgrades.PaperPortableDisc;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.world.item.ItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.plugin.Plugin;

/**
 * The single Paper entrance for both Java inventory packets and Geyser's
 * server-side inventory translation. Ordinary clicks in PaperMenuController
 * are the only way a request reaches BackpackEngine.
 */
public final class BackpackService implements Listener, PaperPortableDisc.Port {
    private final Plugin plugin;
    private final BackpackEngine engine;
    private final MenuRules<ItemStack> rules;
    private final Function<Player, BackpackEngine.Storage> storageFactory;
    private final Map<UUID, OpenMenu> openMenus = new HashMap<>();
    private PaperPortableDisc portableDisc;
    private CarriedRuntime carried;
    private CarriedWear carriedWear;
    private ArmorFusion armorFusion;
    private Ground46 ground46;
    void enableGround46(Ground46 ground){this.ground46=java.util.Objects.requireNonNull(ground);}
    private final WornTapGate doubleSneak=new WornTapGate();
    private final Map<UUID,Object> pendingGestures=new HashMap<>();
    boolean fusionEnabled(){return armorFusion!=null;}
    void enableArmorFusion(ArmorFusion codec){armorFusion=Objects.requireNonNull(codec);}
    private final Map<UUID,Integer> wearTaps=new HashMap<>();
    void enableCarriedWear(CarriedWear wear){carriedWear=Objects.requireNonNull(wear);}
    void enableCarried(CarriedRuntime runtime){this.carried=Objects.requireNonNull(runtime);}

    public BackpackService(Plugin plugin, BackpackEngine engine, MenuRules<ItemStack> rules) {
        this(plugin, engine, rules, BukkitStorage::new);
    }
    BackpackService(Plugin plugin, BackpackEngine engine, MenuRules<ItemStack> rules,
                    Function<Player, BackpackEngine.Storage> storageFactory) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.engine = Objects.requireNonNull(engine, "engine");
        this.rules = Objects.requireNonNull(rules, "rules");
        this.storageFactory = Objects.requireNonNull(storageFactory, "storageFactory");
    }

    private enum OpenSource { COMMAND, WORN_ONLY, CLICK }
    private record HandSource(int address,ItemStack expected){}
    private static boolean carriesBag(ItemStack stack){return ArmorFusion.isFused(stack)||NmsMenuData.mightBeBackpack(stack);}
    /** Existing /backpack and /backpack open: prefer the physical chest slot, then a real hand. */
    public boolean open(Player viewer){return open(viewer,OpenSource.COMMAND,null);}
    boolean openWorn(Player viewer){return open(viewer,OpenSource.WORN_ONLY,null);}
    private boolean open(Player viewer,OpenSource source,HandSource clicked){
        Objects.requireNonNull(viewer,"viewer");
        UUID viewerId = viewer.getUniqueId();
        OpenMenu existing = openMenus.get(viewerId);
        if (existing != null) {
            if (engine.isActive(existing.session)) {
                viewer.sendMessage(Component.text("你已经打开了一个背包菜单。", NamedTextColor.GOLD));
                return false;
            }
            removeMenu(existing);
        }
        BackpackEngine.Opened opened;
        BackpackEngine.Storage storage;
        try {
            storage = Objects.requireNonNull(storageFactory.apply(viewer), "storage");
            if(armorFusion!=null){
                if(!viewer.hasPermission("dogbackpacks.integration.use")||!viewer.isOnline()||viewer.isDead()
                        ||viewer.getGameMode()==org.bukkit.GameMode.SPECTATOR)return false;
                int held=storage.heldSlot();if(held<0||held>8)return false;
                var raw=storage;
                var count=(java.util.function.IntSupplier)()->viewer.getInventory().getSize();
                if(source==OpenSource.CLICK){
                    if(clicked==null||(clicked.address()!=held&&clicked.address()!=ArmorBagStorage.OFFHAND))return false;
                    var current=raw.get(clicked.address());
                    // Event/camera/cursor snapshots select nothing: the same real source must still match.
                    if(!carriesBag(current)||!ItemStack.matches(current,clicked.expected()))return false;
                    storage=new ArmorBagStorage(raw,armorFusion,count,clicked.address()==ArmorBagStorage.OFFHAND?ArmorBagStorage.WORN:held,
                            clicked.address(),ArmorFusion.isFused(current));
                }else{
                    var chest=raw.get(ArmorBagStorage.CHEST);
                    var main=raw.get(held);
                    if(carriesBag(chest))storage=new ArmorBagStorage(raw,armorFusion,count,ArmorBagStorage.WORN,ArmorFusion.isFused(chest));
                    else if(source==OpenSource.WORN_ONLY)return false;
                    else if(carriesBag(main))storage=new ArmorBagStorage(raw,armorFusion,count,held,ArmorFusion.isFused(main));
                    else {
                        var off=raw.get(ArmorBagStorage.OFFHAND);
                        if(carriesBag(off))storage=new ArmorBagStorage(raw,armorFusion,count,ArmorBagStorage.WORN,ArmorBagStorage.OFFHAND,ArmorFusion.isFused(off));
                    }
                }
            }else if(source==OpenSource.WORN_ONLY)return false;
            opened = engine.open(viewerId, storage);
        } catch (RuntimeException | LinkageError error) {
            viewer.sendMessage(Component.text("无法读取背包所在物品栏，未打开。", NamedTextColor.RED));
            return false;
        }
        if (!opened.ok()) {
            viewer.sendMessage(Component.text(openRefusal(opened.refusal()), NamedTextColor.RED));
            return false;
        }
        try {
            SessionBackend backend = new SessionBackend(opened.session(), storage, viewer);
            PaperMenuController controller = new PaperMenuController(viewer, plugin, backend, rules);
            OpenMenu menu = new OpenMenu(viewerId, viewer, controller, opened.session(), storage);
            openMenus.put(viewerId, menu);
            try {
                viewer.openInventory(controller.inventory());
            } catch (RuntimeException | Error error) {
                openMenus.remove(viewerId, menu);
                controller.invalidate();
                engine.close(opened.session());
                throw error;
            }
            return true;
        } catch (RuntimeException | LinkageError error) {
            engine.close(opened.session());
            if (error instanceof RuntimeException runtime) {
                plugin.getLogger().warning("DogBackpacks could not open the menu: " + runtime.getClass().getSimpleName());
            }
            viewer.sendMessage(Component.text("无法打开背包菜单，请稍后重试。", NamedTextColor.RED));
            return false;
        }
    }

    public boolean hasOpenMenu(UUID viewerId) {
        OpenMenu menu = openMenus.get(viewerId);
        return menu != null && engine.isActive(menu.session);
    }
    int openMenuCount() { return openMenus.size(); }

    /** Called only after this service has been fully constructed with its storage factory. */
    void enablePortableDisc(PaperPortableDisc disc) {
        if (portableDisc != null) throw new IllegalStateException("portable disc already installed");
        portableDisc = Objects.requireNonNull(disc, "disc");
    }

    /**
     * Read-only source for the copied upstream portable-disc guard. It returns a
     * detached Bukkit copy from the currently open canonical snapshot; all
     * vanilla song and player-state checks stay in PaperPortableDisc.
     */
    @Override
    public PaperPortableDisc.Disc disc(Player player) {
        if (player == null) return null;
        OpenMenu menu = openMenus.get(player.getUniqueId());
        if (menu == null || !engine.isActive(menu.session)) return null;
        try {
            BackpackEngine.DiscView view = engine.portableDisc(menu.session, menu.storage);
            if (view.disc().isEmpty()) return null;
            org.bukkit.inventory.ItemStack copy = CraftItemStack.asBukkitCopy(view.disc().copy());
            if (copy == null || copy.isEmpty()) return null;
            return new PaperPortableDisc.Disc(view.instance(), view.revision(), copy);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        var hand=event.getHand();
        if (hand!=EquipmentSlot.HAND&&(hand!=EquipmentSlot.OFF_HAND||armorFusion==null)) return;
        if (event.getAction() == null || !event.getAction().isRightClick()) return;
        if (event.useItemInHand() == org.bukkit.event.Event.Result.DENY) return;
        if (opensNativeUpgradeStation(event)) return;
        // Paper sets useInteractedBlock=DENY for RIGHT_CLICK_AIR; isCancelled alone
        // would incorrectly reject every air use of a held backpack.
        if (event.isCancelled() && event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR) return;
        var player=event.getPlayer();var inv=player.getInventory();
        var nms=CraftItemStack.asNMSCopy(hand==EquipmentSlot.HAND?inv.getItemInMainHand():inv.getItemInOffHand());
        if(!carriesBag(nms))return; // ordinary chestplates and other vanilla items retain their normal use
        if(ground46!=null){
            if(ground46.opensNativeTarget(event))return;
            if(event.getAction()==org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK&&player.isSneaking()&&!ArmorFusion.isFused(nms)&&!hasOpenMenu(player.getUniqueId())){
                try{if(Ground46.supports(nms)){engine.checkCraftRoot(nms,player.getUniqueId());if(ground46.tryPlace(event,nms,true))return;}}catch(RuntimeException unreadable){event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);return;}
            }
        }
        boolean smithing=event.getAction()==org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK&&event.getClickedBlock()!=null
                &&event.getClickedBlock().getType()==org.bukkit.Material.SMITHING_TABLE;
        if(armorFusion!=null&&smithing&&ArmorFusion.isFused(nms)){
            if(hand==EquipmentSlot.OFF_HAND)event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            return; // leave the main-hand split listener/native table first even while sneaking
        }
        event.setCancelled(true);
        event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        if(armorFusion!=null){
            if(hasOpenMenu(player.getUniqueId()))return;
            if(hand==EquipmentSlot.OFF_HAND&&carriesBag(CraftItemStack.asNMSCopy(inv.getItemInMainHand())))return;
            if(!ItemStack.matches(nms,CraftItemStack.asNMSCopy(event.getItem())))return;
            int physical=hand==EquipmentSlot.HAND?inv.getHeldItemSlot():ArmorBagStorage.OFFHAND;
            open(player,OpenSource.CLICK,new HandSource(physical,nms));
            return;
        }
        if(ArmorFusion.isFused(nms))return;
        if(armorFusion==null&&carriedWear!=null&&player.isSneaking()&&event.getAction()==org.bukkit.event.block.Action.RIGHT_CLICK_AIR){
            // Never use event.getItem() or client-proposed creative stacks as an inventory source.
            // The same server-side main-hand item and world proof are checked as for the menu.
            try{
                // Holding the use button generates a burst; a continuous hold must never toggle back and forth.
                // Refresh even on a repeat. Tick subtraction also works across ordinary int wrap-around.
                int tick=org.bukkit.Bukkit.getCurrentTick();
                Integer previous=wearTaps.put(player.getUniqueId(),tick);
                if(previous!=null&&Integer.compareUnsigned(tick-previous,6)<=0)return;
                if(!engine.canDress(player.getUniqueId())||!player.getItemOnCursor().isEmpty())return;
                engine.checkCraftRoot(nms,player.getUniqueId());
                var h=NmsMenuData.read(nms);int slot=player.getInventory().getHeldItemSlot();
                var state=carriedWear.state(player,slot,h.instance());
                var result=state==CarriedWear.State.REMOVE?carriedWear.remove(player,slot,h.instance())
                        :carriedWear.select(player,slot,h.instance(),h.revision());
                player.sendActionBar(Component.text(result==CarriedWear.Result.WORN?"已背上背包":result==CarriedWear.Result.REMOVED?"已取下背包":"当前不能切换背包"));
            }catch(RuntimeException|LinkageError invalid){ /* No item is written by this path. */ }
            return;
        }
        open(player);
    }

    private boolean gestureReady(Player p){
        var v=p.getOpenInventory();
        return armorFusion!=null&&p.isOnline()&&!p.isDead()&&p.getGameMode()!=org.bukkit.GameMode.SPECTATOR
                &&p.hasPermission("dogbackpacks.integration.use")&&v!=null&&v.getPlayer()==p
                &&(v.getType()==org.bukkit.event.inventory.InventoryType.CRAFTING||v.getType()==org.bukkit.event.inventory.InventoryType.CREATIVE)
                &&p.getItemOnCursor().isEmpty()&&p.getLocation().getPitch()>=75f&&!p.isInsideVehicle()&&!p.isSleeping()
                &&!p.isGliding()&&!p.isSwimming()&&!p.isRiptiding()&&!p.isHandRaised()&&!hasOpenMenu(p.getUniqueId());
    }
    private UUID bagId(org.bukkit.inventory.ItemStack physical){
        if(armorFusion==null||physical==null||physical.isEmpty())return null;
        try{var item=CraftItemStack.asNMSCopy(physical);
            return NmsMenuData.read(ArmorFusion.isFused(item)?armorFusion.bag(item):item).instance();
        }catch(RuntimeException|LinkageError invalid){return null;}
    }
    @EventHandler(priority=org.bukkit.event.EventPriority.MONITOR,ignoreCancelled=true)
    public void onSneak(org.bukkit.event.player.PlayerToggleSneakEvent e){
        if(armorFusion==null)return;
        var p=e.getPlayer();UUID id=p.getUniqueId();var world=p.getWorld().getUID();var mode=p.getGameMode();
        if(!doubleSneak.edge(id,world,mode,org.bukkit.Bukkit.getCurrentTick(),e.isSneaking(),gestureReady(p)))return;
        UUID bag=bagId(p.getInventory().getChestplate());if(bag==null)return;
        Object ticket=new Object();pendingGestures.put(id,ticket);
        org.bukkit.Bukkit.getScheduler().runTask(plugin,()->{
            if(!pendingGestures.remove(id,ticket)||!gestureReady(p)||p.getGameMode()!=mode
                    ||!p.getWorld().getUID().equals(world)||!bag.equals(bagId(p.getInventory().getChestplate())))return;
            openWorn(p);
        });
    }
    @EventHandler(priority=org.bukkit.event.EventPriority.MONITOR)
    public void onEquipment(io.papermc.paper.event.entity.EntityEquipmentChangedEvent e){
        if(armorFusion==null||!(e.getEntity() instanceof Player p))return;
        var change=e.getEquipmentChanges().get(EquipmentSlot.CHEST);if(change==null)return;
        // Do not announce instructions every time the player changes equipment.
        var menu=openMenus.get(p.getUniqueId());
        if(menu!=null&&menu.storage instanceof ArmorBagStorage stored&&stored.worn()&&!stored.carriesExpected())closeViewer(p);
    }
    static boolean opensNativeUpgradeStation(PlayerInteractEvent event) {
        if (event.getAction()!=org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock()==null || event.getPlayer().isSneaking()) return false;
        var type=event.getClickedBlock().getType();
        return type==org.bukkit.Material.CRAFTING_TABLE || type==org.bukkit.Material.SMITHING_TABLE;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if(WearTakeoffView.click(event))return;
        OpenMenu menu = ownMenu(event.getView().getTopInventory());
        if (menu == null) {
            if(event.getView().getTopInventory().getHolder() instanceof PaperMenuUi.Holder)event.setCancelled(true);
            return;
        }
        if(!menu.controller.click(event))event.setCancelled(true);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if(WearTakeoffView.drag(event))return;
        OpenMenu menu = ownMenu(event.getView().getTopInventory());
        if (menu != null) menu.controller.drag(event);
        else if (event.getView().getTopInventory().getHolder() instanceof PaperMenuUi.Holder) event.setCancelled(true);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        OpenMenu menu = ownMenu(event.getView().getTopInventory());
        if (menu != null) removeMenu(menu);
    }

    @EventHandler
    public void onPlayerItemHeld(PlayerItemHeldEvent event) { closeHeld(event.getPlayer()); }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) { closeHeld(event.getPlayer()); }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (hasOpenMenu(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        wearTaps.remove(event.getPlayer().getUniqueId());
        doubleSneak.clear(event.getPlayer().getUniqueId());pendingGestures.remove(event.getPlayer().getUniqueId());
        OpenMenu menu = openMenus.get(event.getPlayer().getUniqueId());
        if (menu != null) removeMenu(menu);
    }

    private OpenMenu ownMenu(Inventory top) {
        if (top == null) return null;
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof PaperMenuUi.Holder own)) return null;
        OpenMenu menu = openMenus.get(own.viewer());
        return menu != null && menu.controller.inventory() == top ? menu : null;
    }

    private void closeHeld(Player p){
        var m=openMenus.get(p.getUniqueId());if(m==null)return;
        if(m.storage instanceof ArmorBagStorage box?!box.worn():m.session.heldSlot()!=ArmorBagStorage.WORN)closeViewer(p);
    }
    private void resetArmorView(Player p){
        doubleSneak.clear(p.getUniqueId());pendingGestures.remove(p.getUniqueId());
        var m=openMenus.get(p.getUniqueId());if(m!=null&&m.storage instanceof ArmorBagStorage)closeViewer(p);
    }
    @EventHandler(priority=org.bukkit.event.EventPriority.MONITOR)
    public void world(org.bukkit.event.player.PlayerChangedWorldEvent e){resetArmorView(e.getPlayer());}
    @EventHandler(priority=org.bukkit.event.EventPriority.MONITOR,ignoreCancelled=true)
    public void mode(org.bukkit.event.player.PlayerGameModeChangeEvent e){resetArmorView(e.getPlayer());}
    @EventHandler(priority=org.bukkit.event.EventPriority.MONITOR)
    public void death(org.bukkit.event.entity.PlayerDeathEvent e){resetArmorView(e.getEntity());}
    private void closeViewer(Player viewer) {
        OpenMenu menu = openMenus.get(viewer.getUniqueId());
        if (menu == null) return;
        removeMenu(menu);
        viewer.closeInventory();
    }

    @Override public boolean retains(Player player,UUID bag,org.bukkit.Material type) {
        if(!player.hasPermission("dogbackpacks.integration.use"))return false;
        var raw=new BukkitStorage(player);
        if(armorFusion==null)return engine.retainsDisc(raw,player.getUniqueId(),bag,type,
                CraftItemStack.asNMSCopy(player.getInventory().getItemInOffHand()),CraftItemStack.asNMSCopy(player.getInventory().getChestplate()));
        try{
            var extras=new java.util.ArrayList<ItemStack>();
            for(int slot=0;slot<player.getInventory().getSize();slot++){
                var s=raw.get(slot);
                if(ArmorFusion.isFused(s))extras.add(armorFusion.bag(s));else if(slot>=36)extras.add(s);
            }
            // A cursor alone is not a playback location; never authorize duplicate held/cursor identity.
            var cursor=raw.cursor();
            if(ArmorFusion.isFused(cursor)?BackpackEngine.sameBag(armorFusion.bag(cursor),bag):BackpackEngine.sameBag(cursor,bag))return false;
            return engine.retainsDisc(raw,player.getUniqueId(),bag,type,extras.toArray(ItemStack[]::new));
        }catch(RuntimeException|LinkageError invalid){return false;}
    }

    private void removeMenu(OpenMenu menu) {
        if (openMenus.remove(menu.viewerId, menu)) {
            menu.controller.invalidate();
            engine.close(menu.session);
        }
    }

    /** Called from onDisable. Only closes sessions; Paper owns player saves. */
    public void shutdown() {
        for (OpenMenu menu : new ArrayList<>(openMenus.values())) {
            removeMenu(menu);
            try { menu.viewer.closeInventory(); } catch (RuntimeException ignored) { }
        }
        openMenus.clear();
        wearTaps.clear();doubleSneak.clear();pendingGestures.clear();
    }

    private String openRefusal(BackpackEngine.Refusal refusal) {
        return switch (refusal) {

            case SESSION_BUSY -> "这个背包或菜单已在别处打开。";
            case INVALID_ITEM, EMPTY -> "请把有效的背包拿在主手。";
            case NESTED_ITEM -> "背包内存在不能自动处理的容器，未打开。";
            case MENU_CLOCK -> "背包内有仍受菜单钟保护的物品，未打开。";
            case BUDGET -> "背包或物品栏超出保守体积预算，未打开且未修改。";
            case WRONG_THREAD -> "背包操作没有在服务器主线程执行。";
            default -> "无法打开背包（" + refusal + "）。";
        };
    }
    private static String actionRefusal(BackpackEngine.Refusal refusal) {
        return switch (refusal) {
            case TARGET_FULL -> "背包已经满了，未移动物品。";
            case PLAYER_FULL -> "物品栏没有空位，未移动物品。";
            case SELF_SLOT -> "不能把正在打开的背包放进它自己。";
            case NESTED_ITEM -> ""; // Reject the move without advertising this routine restriction.
            case MENU_CLOCK -> "菜单钟仍受保护，未移动物品。";
            case BUDGET -> "操作后超出保守体积预算，未修改。";
            case EMPTY -> "这个栏位已经没有物品。";
            case INVALID_SLOT -> "这个栏位不属于当前背包档位。";
            case INVALID_REQUEST -> "这个操作在当前菜单里不可用。";
            case WRITE_FAILED -> "保存失败，已恢复原状态。";
            case ROLLBACK_FAILED -> "保存异常，已关闭菜单，请检查背包。";
            case STALE, SESSION_CLOSED -> "背包状态已变化，请重新打开。";
            case WRONG_THREAD -> "操作不在服务器主线程，未移动物品。";
            default -> "操作未完成（" + refusal + "）。";
        };
    }
    private static String extraRefusal(MenuScreen.Control action) {
        return switch (action) {
            case MAGNET -> "磁铁升级尚未接入，当前不会启用。";
            case AUTO_PICKUP -> "拾取升级尚未接入，当前不会启用。";
            case RECORD -> "唱片机升级未启用，请在配置中开启 portable-disc.enabled。";
            default -> "当前未启用此模块。";
        };
    }

    private PaperMenuController.Outcome toggleRecord(Player viewer, long revision) {
        UUID viewerId = viewer.getUniqueId();
        OpenMenu menu = openMenus.get(viewerId);
        if (menu == null || !engine.isActive(menu.session)) {
            return new PaperMenuController.Outcome(false, true, "背包菜单已关闭，请重新打开。");
        }
        if (portableDisc == null) {
            return new PaperMenuController.Outcome(false, false, extraRefusal(MenuScreen.Control.RECORD));
        }
        if (portableDisc.isPlaying(viewerId,menu.session.instance())) {
            PaperPortableDisc.Result stopped = portableDisc.stop(viewer);
            return new PaperMenuController.Outcome(false, false, stopped == PaperPortableDisc.Result.STOPPED
                    ? "已停止播放背包唱片。" : "停止播放未完成，请重试。");
        }
        PaperPortableDisc.Disc selected = disc(viewer);
        if (selected == null) {
            return new PaperMenuController.Outcome(false, false, "背包中没有可播放的单张原版唱片。");
        }
        if (selected.revision() != revision) {
            return new PaperMenuController.Outcome(false, false, "背包状态已变化，请重新打开。");
        }
        PaperPortableDisc.Result played = portableDisc.play(viewer, menu.session.instance(), revision);
        return new PaperMenuController.Outcome(false, false, played == PaperPortableDisc.Result.PLAYING
                ? "仅自己可听，关菜单后继续播放。再点唱片可停止。" : "无法播放：需要生存模式且物品必须是无修改原版唱片。");
    }

    private record OpenMenu(UUID viewerId, Player viewer, PaperMenuController controller,
                            BackpackEngine.Session session, BackpackEngine.Storage storage) { }

    private final class SessionBackend implements PaperMenuController.Backend {
        private final BackpackEngine.Session session;
        private final BackpackEngine.Storage storage;
        private final Player viewer;
        SessionBackend(BackpackEngine.Session session, BackpackEngine.Storage storage, Player viewer) {
            this.session = session; this.storage = storage; this.viewer = viewer;
        }
        @Override
        public MenuRules.Snapshot<ItemStack> read() {
            try { return engine.snapshot(session, storage); }
            catch (RuntimeException error) { engine.close(session); throw error; }
        }
        @Override
        public PaperMenuController.Outcome submit(long revision, MenuRules.Request request) {
            BackpackEngine.Result result = engine.submit(session, storage, revision, request);
            if (result.ok()) {
                boolean changed = result.revision() != revision;
                String message = changed
                        ? (result.moved() > 0 ? "已移动 " + result.moved() + " 个物品。" : "背包已更新。")
                        : result.detail();
                if (changed && portableDisc != null && portableDisc.isPlaying(viewer.getUniqueId(),session.instance())
                        && disc(viewer) == null) {
                    portableDisc.stop(viewer);
                    message = message + " 随身唱片已停止。";
                }
                return new PaperMenuController.Outcome(changed, false, message);
            }
            boolean close = switch (result.refusal()) {
                case STALE, SESSION_CLOSED, INVALID_SESSION, ROLLBACK_FAILED, UNEXPECTED -> true;
                default -> false;
            };
            if (close) engine.close(session);
            return new PaperMenuController.Outcome(false, close, actionRefusal(result.refusal()));
        }
        @Override public PaperMenuController.Outcome cursor(long revision,MenuRules.Request req,boolean right,ItemStack expected,ItemStack cursor){
            if(!viewer.hasPermission("dogbackpacks.integration.use"))return new PaperMenuController.Outcome(false,true,"");
            var r=engine.cursor(session,storage,revision,req,right,expected,cursor);
            if(r.ok())return new PaperMenuController.Outcome(r.moved()>0,false,"");
            boolean close=switch(r.refusal()){
                case STALE,SESSION_CLOSED,INVALID_SESSION,ROLLBACK_FAILED,UNEXPECTED -> true;
                default -> false;
            };
            return new PaperMenuController.Outcome(false,close,actionRefusal(r.refusal()));
        }
        @Override public PaperMenuController.Outcome gesture(PaperMenuController.ChestGesture input,MenuRules.Snapshot<ItemStack> shown,ItemStack cursor){
            if(!viewer.isOnline()||viewer.isDead()||viewer.getGameMode()==org.bukkit.GameMode.SPECTATOR
                    ||!viewer.hasPermission("dogbackpacks.integration.use"))return new PaperMenuController.Outcome(false,true,"");
            var result=engine.gesture(session,storage,input,shown,cursor);
            boolean close=!result.ok()&&switch(result.refusal()){
                case SESSION_CLOSED,INVALID_SESSION,ROLLBACK_FAILED,UNEXPECTED -> true; default -> false;
            };
            return new PaperMenuController.Outcome(result.ok()&&result.moved()>0,close,"");
        }
        @Override public PaperMenuController.Outcome menuUpgrade(long revision,CapacityRecipes recipe,java.util.List<ItemStack> shown){
            if(storage instanceof ArmorBagStorage s&&s.fused())return new PaperMenuController.Outcome(false,false,"先在锻造台拆分胸甲和背包，分别升级后再合成。");
            var result=engine.menuUpgrade(session,storage,revision,recipe,shown,
                ()->viewer.isOnline()&&!viewer.isDead()&&viewer.getGameMode()!=org.bukkit.GameMode.SPECTATOR
                    &&viewer.hasPermission("dogbackpacks.integration.use"));
            if(result.ok())return new PaperMenuController.Outcome(true,false,
                "已升级为"+CapacityRecipes.bagName(recipe.to));
            boolean close=switch(result.refusal()){
                case SESSION_CLOSED,INVALID_SESSION,ROLLBACK_FAILED,UNEXPECTED->true;
                default->false;
            };
            if(result.refusal()==BackpackEngine.Refusal.STALE){
                try{engine.snapshot(session,storage);}catch(RuntimeException invalid){close=true;}
            }
            if(close)engine.close(session);
            String msg=switch(result.refusal()){
                case EMPTY,INVALID_REQUEST->result.detail();
                case STALE->close?actionRefusal(result.refusal()):"物品栏已更新，确认材料后再点。";
                default->actionRefusal(result.refusal());
            };
            return new PaperMenuController.Outcome(false,close,msg);
        }
        @Override public MenuScreen.Wear wear(){
            if(armorFusion!=null)return storage instanceof ArmorBagStorage s?(s.worn()?(s.fused()?MenuScreen.Wear.FUSED_WORN:MenuScreen.Wear.REMOVE):(s.fused()?MenuScreen.Wear.FUSED:(viewer.getInventory().getChestplate()==null||viewer.getInventory().getChestplate().isEmpty()?MenuScreen.Wear.SELECT:MenuScreen.Wear.GUIDE))):MenuScreen.Wear.GUIDE;
            if(carriedWear==null)return MenuScreen.Wear.NONE;
            return switch(carriedWear.state(viewer,session.heldSlot(),session.instance())){
                case SELECT->MenuScreen.Wear.SELECT;
                case REMOVE->MenuScreen.Wear.REMOVE;
                default->MenuScreen.Wear.NONE;
            };
        }
        @Override public PaperMenuController.Outcome chooseWear(long revision,boolean remove){
            if(armorFusion!=null){
                if(!(storage instanceof ArmorBagStorage box)||!viewer.getItemOnCursor().isEmpty())return new PaperMenuController.Outcome(false,false,"先清空光标。");
                var snap=engine.snapshot(session,storage);if(snap.revision()!=revision)return new PaperMenuController.Outcome(false,false,"物品栏已变化，请重试。");
                if(!remove){
                    var real=WearSwap.live(viewer);int at=session.heldSlot();if(box.worn()||box.fused()||at<0||at>8||real.hand()!=at||!real.get(WearSwap.CHEST).isEmpty())return new PaperMenuController.Outcome(false,false,"请先腾出胸甲格。");
                    var expected=real.get(at);if(!BackpackEngine.sameBag(expected,session.instance())||box.extraContains(session.instance()))return new PaperMenuController.Outcome(false,false,"物品栏已变化。");
                    var world=viewer.getWorld();var mode=viewer.getGameMode();var gate=new FusionEquip.ScreenGate(viewer,CraftItemStack.asBukkitCopy(expected),new org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR));
                    if(!gate.callEvent())return new PaperMenuController.Outcome(false,false,"现在不能穿上背包。");
                    viewer.closeInventory(); // Releases this menu lease before moving any real item.
                    if(viewer.getWorld()!=world||viewer.getGameMode()!=mode||!real.ready()||real.hand()!=at||!ItemStack.matches(real.get(at),expected)||!real.get(WearSwap.CHEST).isEmpty()||box.extraContains(session.instance()))return new PaperMenuController.Outcome(false,false,"");
                    var status=WearSwap.run(engine,viewer.getUniqueId(),real,true);if(status==WearSwap.Status.OK)viewer.updateInventory();return new PaperMenuController.Outcome(status==WearSwap.Status.OK,false,"");
                }
                if(!box.worn())return new PaperMenuController.Outcome(false,false,"");
                var outcome=WearTakeoffView.openFused(viewer,engine,armorFusion,session.instance(),revision);
                if(outcome!=WearSwap.Status.OK)viewer.sendActionBar(Component.text("胸甲不能取下，或物品栏已变化。",NamedTextColor.GRAY));
                return new PaperMenuController.Outcome(outcome==WearSwap.Status.OK,false,"");
            }
            if(carriedWear==null||!viewer.getItemOnCursor().isEmpty())
                return new PaperMenuController.Outcome(false,false,"先清空光标。");
            var now=engine.snapshot(session,storage);
            if(now.revision()!=revision)return new PaperMenuController.Outcome(false,false,"背包已更新，请重试。");
            if(remove){
                var outcome=WearTakeoffView.open(viewer,engine,carriedWear,session.heldSlot(),session.instance(),revision);
                if(outcome!=WearSwap.Status.OK)viewer.sendActionBar(Component.text("物品栏已变化，未取下背包。"));
                return new PaperMenuController.Outcome(outcome==WearSwap.Status.OK,false,"");
            }
            var result=carriedWear.select(viewer,session.heldSlot(),session.instance(),revision);
            return switch(result){
                case WORN->new PaperMenuController.Outcome(true,false,"已背负。背包仍在原快捷栏，胸甲不变。");
                case REMOVED->new PaperMenuController.Outcome(true,false,"已取下背负显示，背包未移动。");
                case UNCHANGED->new PaperMenuController.Outcome(false,false,"当前不能背上这个背包。");
            };
        }
        @Override public boolean showPickupRecipeGuide() {
            return plugin instanceof DogBackpacksIntegrationPlugin owner&&owner.showPickupRecipeGuide(viewer);
        }
        @Override public MenuScreen.Features features() {
            if(carried==null)return new MenuScreen.Features(portableDisc!=null,false,false,false,Map.of());
            boolean allowMagnet=carried.canEnable(viewer,CarriedModules.Kind.MAGNET);
            boolean allowPickup=carried.canEnable(viewer,CarriedModules.Kind.PICKUP);
            boolean installation=(allowMagnet||allowPickup)&&carried.canInstall(viewer);
            boolean removable=carried.canModify(viewer);
            if(!allowMagnet&&!allowPickup&&!removable)
                return new MenuScreen.Features(portableDisc!=null,false,false,false,Map.of());
            var installed=engine.modules(session,storage);
            var visible=new HashMap<Integer,String>();
            if(removable)installed.forEach((i,e)->visible.put(i,e.kind().label));
            return new MenuScreen.Features(portableDisc!=null,
                allowMagnet&&installed.values().stream().anyMatch(e->e.kind()==CarriedModules.Kind.MAGNET),
                allowPickup&&installed.values().stream().anyMatch(e->e.kind()==CarriedModules.Kind.PICKUP),
                installation,visible);
        }
        @Override public boolean moduleOccupied(int index){return engine.modules(session,storage).containsKey(index);}
        @Override public boolean canInstallModule(){return carried!=null&&carried.canInstall(viewer);}
        @Override public boolean recordOccupied(){return !engine.portableDisc(session,storage).disc().isEmpty();}
        @Override public boolean canStoreRecord(){return portableDisc!=null;}
        @Override public PaperMenuController.Outcome storeRecord(long rev,int source,ItemStack expected){
            if(portableDisc==null)return new PaperMenuController.Outcome(false,false,
                    "随身唱片未启用，请在配置中开启 portable-disc.enabled。");
            return record(rev,PortableDiscSlot.Change.store(source,expected),()->portableDisc!=null);
        }
        @Override public PaperMenuController.Outcome takeRecord(long rev){
            PaperMenuController.Outcome outcome=record(rev,PortableDiscSlot.Change.take(),()->true);
            if(outcome.changed()&&portableDisc!=null&&portableDisc.isPlaying(viewer.getUniqueId(),session.instance())){
                portableDisc.stop(viewer);
                outcome=new PaperMenuController.Outcome(true,false,outcome.message()+" 随身唱片已停止。");
            }
            return outcome;
        }
        private PaperMenuController.Outcome record(long rev,PortableDiscSlot.Change change,
                                                   java.util.function.BooleanSupplier permission){
            var result=engine.submitDisc(session,storage,rev,change,permission);
            var tx=result.transaction();
            boolean close=!tx.ok()&&(tx.refusal()==BackpackEngine.Refusal.STALE
                    ||tx.refusal()==BackpackEngine.Refusal.ROLLBACK_FAILED
                    ||tx.refusal()==BackpackEngine.Refusal.SESSION_CLOSED
                    ||tx.refusal()==BackpackEngine.Refusal.UNEXPECTED);
            if(close)engine.close(session);
            return new PaperMenuController.Outcome(tx.ok(),close,result.notice());
        }
        @Override public PaperMenuController.Outcome moduleSlot(long rev,int index){
            return module(rev,CarriedModules.Change.remove(index),()->carried!=null&&carried.canModify(viewer));
        }
        @Override public PaperMenuController.Outcome installModule(long rev,int index,int source,ItemStack expected){
            return module(rev,CarriedModules.Change.install(index,source,expected),this::canInstallModule);
        }
        private PaperMenuController.Outcome module(long rev,CarriedModules.Change change,java.util.function.BooleanSupplier permission){
            var result=engine.submitModule(session,storage,rev,change,permission);
            var tx=result.transaction();
            boolean close=!tx.ok()&&(tx.refusal()==BackpackEngine.Refusal.STALE||tx.refusal()==BackpackEngine.Refusal.ROLLBACK_FAILED
                    ||tx.refusal()==BackpackEngine.Refusal.SESSION_CLOSED||tx.refusal()==BackpackEngine.Refusal.UNEXPECTED);
            return new PaperMenuController.Outcome(tx.ok(),close,result.notice());
        }
        @Override public PaperMenuController.Outcome extra(long revision, MenuScreen.Control action) {
            if(action==MenuScreen.Control.RECORD)return toggleRecord(viewer,revision);
            if(action!=MenuScreen.Control.MAGNET&&action!=MenuScreen.Control.AUTO_PICKUP)
                return new PaperMenuController.Outcome(false,false,extraRefusal(action));
            var kind=action==MenuScreen.Control.MAGNET?CarriedModules.Kind.MAGNET:CarriedModules.Kind.PICKUP;
            boolean stopping=CarriedModules.isOn(engine.modules(session,storage),kind);
            return module(revision,CarriedModules.Change.toggle(kind),
                    ()->viewer.hasPermission("dogbackpacks.integration.use")
                            &&carried!=null&&(stopping?carried.canModify(viewer):carried.canEnable(viewer,kind)));
        }
    }

    /** Actual 36-slot player inventory adapter used in-game. */
    static final class BukkitStorage implements BackpackEngine.Storage {
        private final Player player;
        BukkitStorage(Player player) { this.player = player; }
        @Override public int heldSlot() { return player.getInventory().getHeldItemSlot(); }
        @Override public boolean extraContains(UUID id){
            for(int i=36;i<player.getInventory().getSize();i++)if(BackpackEngine.sameBag(get(i),id))return true;
            return BackpackEngine.sameBag(cursor(),id);
        }
        @Override public ItemStack cursor(){return CraftItemStack.asNMSCopy(player.getItemOnCursor());}
        @Override public void cursor(ItemStack item){player.setItemOnCursor(CraftItemStack.asBukkitCopy(item));}
        @Override public ItemStack get(int slot) {
            org.bukkit.inventory.ItemStack bukkit = player.getInventory().getItem(slot);
            if (bukkit == null || bukkit.getAmount() <= 0) return ItemStack.EMPTY;
            ItemStack copied = CraftItemStack.asNMSCopy(bukkit);
            return copied == null || copied.isEmpty() ? ItemStack.EMPTY : copied;
        }
        @Override public void set(int slot, ItemStack stack) {
            player.getInventory().setItem(slot, stack == null || stack.isEmpty()
                    ? null : CraftItemStack.asBukkitCopy(stack));
        }
    }
}
