package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.kyori.adventure.text.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.bukkit.GameMode;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.plugin.Plugin;

/** Plain clicks in the real self inventory, never in the backpack's fake chest. */
final class ManualWear implements Listener {
    static final int RAW_CHEST = 6;
    enum Action { IGNORE, BLOCK, EQUIP, REMOVE, REMOVE_CURSOR }

    private final Plugin plugin;
    private final BackpackEngine engine;
    private final boolean enabled;

    ManualWear(Plugin plugin, BackpackEngine engine, boolean enabled) {
        this.plugin = plugin;
        this.engine = engine;
        this.enabled = enabled;
    }

    static Action route(int raw, ClickType click, ItemStack chest, ItemStack cursor, boolean enabled) {
        if (raw != RAW_CHEST) return Action.IGNORE;
        boolean wearing = NmsMenuData.mightBeBackpack(chest);
        boolean holding = NmsMenuData.mightBeBackpack(cursor);
        if (!wearing && !holding) return Action.IGNORE;
        boolean plain = click == ClickType.LEFT || click == ClickType.RIGHT;
        if (wearing && cursor.isEmpty()) {
            if (plain) return Action.REMOVE_CURSOR;
            if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) return Action.REMOVE;
        }
        return enabled && plain && holding && chest.isEmpty() ? Action.EQUIP : Action.BLOCK;
    }

    private static boolean own(Player player, InventoryView view) {
        return player.getOpenInventory() == view && view.getPlayer() == player
                && (view.getType() == InventoryType.CRAFTING || view.getType()==InventoryType.CREATIVE)
                && view instanceof CraftInventoryView<?, ?> craft && craft.getHandle() instanceof InventoryMenu;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        if (event instanceof org.bukkit.event.inventory.InventoryCreativeEvent || event.getRawSlot() != RAW_CHEST || !(event.getWhoClicked() instanceof Player player)
                || !own(player, event.getView()) || event.getSlotType() != InventoryType.SlotType.ARMOR) return;
        clickPersonal(event,player);
    }
    void clickPersonal(InventoryClickEvent event,Player player){
        var view=event.getView();if(!samePersonal(view,player)||event.isCancelled()||event instanceof org.bukkit.event.inventory.InventoryCreativeEvent||event.getRawSlot()!=RAW_CHEST||event.getSlotType()!=InventoryType.SlotType.ARMOR||view.convertSlot(RAW_CHEST)!=WearSwap.CHEST||event.getClickedInventory()!=view.getBottomInventory())return;
        var cursor = CraftItemStack.asNMSCopy(view.getCursor());
        var chest = CraftItemStack.asNMSCopy(player.getInventory().getChestplate());
        var action = route(event.getRawSlot(), event.getClick(), chest, cursor, enabled);
        if (action == Action.IGNORE) return;
        event.setCancelled(true);
        if (action == Action.BLOCK) {
            if (NmsMenuData.mightBeBackpack(cursor))
                player.sendActionBar(Component.text("请先腾出胸甲格。"));
            return;
        }
        var permission=new FusionEquip.ScreenGate(player,action==Action.EQUIP?CraftItemStack.asBukkitCopy(cursor):new org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR),CraftItemStack.asBukkitCopy(chest));
        if(!permission.callEvent())return;
        // CraftBukkit's cancelled click will not apply the client's predicted slot updates.
        // Use the live view's cursor, never InventoryClickEvent#setCursor or a later queued click.
        var slots = WearSwap.live(player);
        var cursorSlots = new WearSwap.Slots() {
                    public int hand() { return slots.hand(); }
                    public int physicalSize() {return slots.physicalSize();}
                    public ItemStack get(int slot) { return slots.get(slot); }
                    public void put(int slot, ItemStack item) { slots.put(slot, item); }
                    public ItemStack cursor() { return CraftItemStack.asNMSCopy(view.getCursor()); }
                    public void putCursor(ItemStack item) {
                        view.setCursor(item.isEmpty() ? null : CraftItemStack.asBukkitCopy(item));
                    }
                    public boolean ready() {
                        return plugin.isEnabled() && samePersonal(view,player) && player.isOnline() && !player.isDead()
                                && CarriedWear.wearableMode(player.getGameMode())
                                && player.hasPermission("dogbackpacks.integration.use");
                    }
                };
        var status = switch(action) {
            case EQUIP -> WearSwap.placeFromCursor(engine,player.getUniqueId(),cursorSlots,cursor);
            case REMOVE_CURSOR -> WearSwap.takeToCursor(engine,player.getUniqueId(),cursorSlots,chest);
            case REMOVE -> WearSwap.takeToInventory(engine,player.getUniqueId(),cursorSlots,chest);
            default -> WearSwap.Status.UNCHANGED;
        };
        if (status == WearSwap.Status.OK || status == WearSwap.Status.QUARANTINED) player.updateInventory();
        if (status == WearSwap.Status.FULL) player.sendActionBar(Component.text("物品栏没有空位，背包没有取下。"));
        if (status == WearSwap.Status.QUARANTINED) {
            plugin.getLogger().severe("Manual backpack equipment transaction uncertain; reconcile before further use.");
            player.sendActionBar(Component.text("背包状态需要检查，暂时不能再操作。"));
        }
    }

    private static boolean samePersonal(InventoryView v,Player p){return v!=null&&v==p.getOpenInventory()&&v.getPlayer()==p&&(v.getType()==InventoryType.CREATIVE||v.getType()==InventoryType.CRAFTING);}
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {
        if (!event.getRawSlots().contains(RAW_CHEST) || !(event.getWhoClicked() instanceof Player player)
                || !own(player, event.getView())) return;
        dragPersonal(event,player);
    }
    void dragPersonal(InventoryDragEvent event,Player player){
        if(event.isCancelled()||!samePersonal(event.getView(),player)||!event.getRawSlots().contains(RAW_CHEST)||event.getView().convertSlot(RAW_CHEST)!=WearSwap.CHEST)return;
        if (NmsMenuData.mightBeBackpack(CraftItemStack.asNMSCopy(event.getOldCursor()))
                || NmsMenuData.mightBeBackpack(CraftItemStack.asNMSCopy(player.getInventory().getChestplate()))) {
            // Let one fully verified native armor-slot drag finish itself, not a synthetic second write.
            var old=CraftItemStack.asNMSCopy(event.getOldCursor());var chest=CraftItemStack.asNMSCopy(player.getInventory().getChestplate());var placed=CraftItemStack.asNMSCopy(event.getNewItems().get(RAW_CHEST));
            try{if(enabled&&player.isOnline()&&!player.isDead()&&player.hasPermission("dogbackpacks.integration.use")&&CarriedWear.wearableMode(player.getGameMode())&&event.getRawSlots().size()==1&&chest.isEmpty()&&NmsMenuData.mightBeBackpack(old)&&old.getCount()==1&&ItemStack.matches(old,placed)&&old.has(net.minecraft.core.component.DataComponents.EQUIPPABLE)&&(event.getCursor()==null||event.getCursor().isEmpty())){
                engine.checkCraftRoot(old,player.getUniqueId());if(new FusionEquip.ScreenGate(player,CraftItemStack.asBukkitCopy(old),new org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR)).callEvent())return;}
            }catch(RuntimeException|LinkageError unknown){/* fall back without applying a partial gesture */}
            event.setCancelled(true);
        }
    }
}

