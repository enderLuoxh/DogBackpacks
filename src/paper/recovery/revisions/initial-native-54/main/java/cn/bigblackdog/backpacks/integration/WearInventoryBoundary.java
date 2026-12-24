package cn.bigblackdog.backpacks.integration;

import org.bukkit.event.*;
import org.bukkit.plugin.Plugin;
import org.mvplugins.multiverse.inventories.event.GameModeChangeShareHandlingEvent;
import org.mvplugins.multiverse.inventories.event.ReadOnlyShareHandlingEvent;
import org.mvplugins.multiverse.inventories.event.WorldChangeShareHandlingEvent;

/** Optional, pinned MVI load/change boundary. Never reads a separate inventory or writes a profile. */
final class WearInventoryBoundary implements Listener {
    private final CarriedWear wear;
    private WearInventoryBoundary(CarriedWear wear){this.wear=wear;}
    static void install(Plugin host,CarriedWear wear){
        host.getServer().getPluginManager().registerEvents(new WearInventoryBoundary(wear),host);
    }
    void invalidate(org.bukkit.entity.Player player){wear.clear(player.getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void read(ReadOnlyShareHandlingEvent e){invalidate(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void world(WorldChangeShareHandlingEvent e){invalidate(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void mode(GameModeChangeShareHandlingEvent e){invalidate(e.getPlayer());}
}
