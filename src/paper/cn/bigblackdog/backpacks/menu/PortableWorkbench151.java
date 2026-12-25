package cn.bigblackdog.backpacks.menu;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.plugin.Plugin;

/** Starts the native 3x3 workbench, not a second crafting implementation or an item clone. */
final class PortableWorkbench151 {
    static final int SLOT=24;
    private static final String LABEL="随身工作台";
    private PortableWorkbench151() {}

    static MenuScreen.Frame decorate(MenuScreen.Frame frame) {
        if (frame.state().tab()!=MenuScreen.Tab.TOOLS
                || frame.cells().get(SLOT).type()!=MenuScreen.CellType.SPACE) return frame;
        var cells=new ArrayList<>(frame.cells());
        // TOOLS supplies the resource-pack crafting-table icon; this slot is routed before normal controls.
        cells.set(SLOT,new MenuScreen.Cell(MenuScreen.CellType.CONTROL,-1,MenuScreen.Control.TOOLS,LABEL));
        return new MenuScreen.Frame(frame.state(),frame.revision(),List.copyOf(cells),frame.totalPages(),frame.extras());
    }

    static boolean click(InventoryClickEvent event,MenuScreen.Frame frame,Player viewer,Plugin host) {
        if (event.getRawSlot()!=SLOT || frame.state().tab()!=MenuScreen.Tab.TOOLS
                || !LABEL.equals(frame.cells().get(SLOT).text())) return false;
        var view=event.getView();
        if (event.getWhoClicked()!=viewer || view.getPlayer()!=viewer || event.getClickedInventory()!=view.getTopInventory()
                || event.getClick()!=ClickType.LEFT&&event.getClick()!=ClickType.RIGHT
                || !empty(view.getCursor()) || !permitted(viewer,host)) return true;
        Bukkit.getScheduler().runTask(host,()->open(view,viewer,host));
        return true;
    }

    static void open(InventoryView initial,Player player,Plugin host) {
        if (!Bukkit.isPrimaryThread() || !permitted(player,host) || !empty(player.getItemOnCursor())
                || player.getOpenInventory()!=initial) return;
        // CraftHumanEntity closes the existing window through native menu replacement; the
        // backpack close listener then releases the session. Inputs never live in these UI buttons.
        player.openWorkbench(player.getLocation(),true);
    }

    private static boolean permitted(Player p,Plugin host) {
        return host.isEnabled() && p.isOnline() && !p.isDead() && p.getGameMode()!=GameMode.SPECTATOR
                && p.hasPermission("dogbackpacks.integration.use");
    }
    private static boolean empty(org.bukkit.inventory.ItemStack stack) { return stack==null || stack.isEmpty(); }
}
