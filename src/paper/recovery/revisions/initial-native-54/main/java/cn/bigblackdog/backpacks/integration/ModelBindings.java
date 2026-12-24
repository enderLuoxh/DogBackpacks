package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import net.momirealms.craftengine.bukkit.api.event.AsyncExternalItemModelsCollectEvent;
import net.momirealms.craftengine.core.pack.ExternalItemModel;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.event.*;
import org.bukkit.plugin.Plugin;

/** The CE event may be asynchronous. No Bukkit inventories or entities in this path. */
final class ModelBindings implements Listener {
    private final Plugin plugin;
    private final List<ExternalItemModel> bindings;
    ModelBindings(Plugin plugin){
        this.plugin=plugin;
        bindings=Arrays.stream(MenuRules.Tier.values()).map(t->new ExternalItemModel(
            Key.of("minecraft",switch(t){
                case LEATHER -> "leather"; case COPPER -> "copper_ingot"; case IRON -> "iron_ingot";
                case GOLD -> "gold_ingot"; case DIAMOND -> "diamond"; case NETHERITE -> "netherite_ingot";
            }),Key.of("dogbackpacks",NmsMenuData.modelPath(t)))).toList();
    }
    @EventHandler public void collect(AsyncExternalItemModelsCollectEvent event){event.contribute(plugin,bindings);}
}
