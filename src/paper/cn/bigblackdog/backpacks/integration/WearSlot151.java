package cn.bigblackdog.backpacks.integration;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

/** Stop invalid equipment placement without stripping a legacy or externally equipped item. */
final class WearSlot151 {
    private WearSlot151() {}

    static boolean invalidDestination(InventoryView view,int raw) {
        if (view.getType()!=InventoryType.CRAFTING && view.getType()!=InventoryType.CREATIVE) return false;
        if ((raw!=5 && raw!=7 && raw!=8) || view.getSlotType(raw)!=InventoryType.SlotType.ARMOR
                || view.getInventory(raw)!=view.getBottomInventory()) return false;
        // Paper b273 personal view: raw head/legs/boots to Bukkit 39/37/36.
        return view.convertSlot(raw)==44-raw;
    }

    static void click(InventoryClickEvent event) {
        var view=event.getView();
        if (event.isCancelled() || !(event.getWhoClicked() instanceof Player p) || view.getPlayer()!=p
                || p.getOpenInventory()!=view || !invalidDestination(view,event.getRawSlot())) return;
        ItemStack incoming=event.getCursor();
        if (!(event instanceof InventoryCreativeEvent)) {
            if (event.getClick()==ClickType.NUMBER_KEY) {
                int selected=event.getHotbarButton();
                if(selected<0||selected>8)return;
                incoming=p.getInventory().getItem(selected);
            } else if (event.getClick()==ClickType.SWAP_OFFHAND) incoming=p.getInventory().getItemInOffHand();
            else if (event.getClick()!=ClickType.LEFT && event.getClick()!=ClickType.RIGHT) return;
        }
        if (FusionProtection.protectCreative(incoming)) event.setCancelled(true);
    }

    static void drag(InventoryDragEvent event) {
        var view=event.getView();
        if (event.isCancelled() || !(event.getWhoClicked() instanceof Player p)
                || view.getPlayer()!=p || p.getOpenInventory()!=view) return;
        for (var cell:event.getNewItems().entrySet()) {
            if(invalidDestination(view,cell.getKey()) && FusionProtection.protectCreative(cell.getValue())) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
