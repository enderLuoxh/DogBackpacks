package cn.bigblackdog.backpacks.integration;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.craftbukkit.inventory.CraftItemStack;

/** Update old tooltips only on a verified player's own inventory, at rest. Never inspect a world container. */
final class FusionLabelRefresh implements Listener {
    private final Plugin plugin;private final ArmorFusion fusion;private final BackpackEngine engine;
    private final Map<UUID,BitSet> queued=new HashMap<>();
    FusionLabelRefresh(Plugin p,ArmorFusion f,BackpackEngine e){plugin=p;fusion=f;engine=e;}
    void enqueue(Player player,int slot){
        var id=player.getUniqueId();boolean newQueue=!queued.containsKey(id);var bits=queued.computeIfAbsent(id,k->new BitSet(43));if(slot<0)bits.set(0,43);else bits.set(slot);if(!newQueue)return;
        Bukkit.getScheduler().runTask(plugin,()->{queued.remove(id);var p=Bukkit.getPlayer(id);
            if(p!=player||!p.isOnline()||p.isDead()||!engine.canDress(id)||!p.getItemOnCursor().isEmpty())return;
            var v=p.getOpenInventory();if(v==null||v.getPlayer()!=p||(v.getType()!=InventoryType.CRAFTING&&v.getType()!=InventoryType.CREATIVE))return;
            var inv=p.getInventory();int size=inv.getSize();if(size<41||size>43)return;
            for(int i=bits.nextSetBit(0);i>=0&&i<size;i=bits.nextSetBit(i+1)){var live=inv.getItem(i);if(live==null||live.isEmpty())continue;var n=CraftItemStack.unwrap(live);boolean loose=cn.bigblackdog.backpacks.menu.NmsMenuData.mightBeBackpack(n)&&!n.has(net.minecraft.core.component.DataComponents.EQUIPPABLE);
                if(!loose&&(!ArmorFusion.isFused(n)||!fusion.needsLabel(n)))continue;var old=CraftItemStack.asNMSCopy(live);
                try{ItemStack next;if(loose){engine.checkCraftRoot(old,id);next=cn.bigblackdog.backpacks.menu.NmsMenuData.dress(old.copy(),cn.bigblackdog.backpacks.menu.NmsMenuData.read(old).profile().tier());}else next=fusion.refreshLabel(old);
                    if(!ItemStack.matches(old,next)&&ItemStack.matches(old,CraftItemStack.asNMSCopy(inv.getItem(i))))inv.setItem(i,CraftItemStack.asBukkitCopy(next));
                }catch(RuntimeException|LinkageError invalid){/* Leave unrecognized old item exactly as it was. */}
            }
        });
    }
    @EventHandler(priority=EventPriority.MONITOR) public void joined(PlayerJoinEvent e){enqueue(e.getPlayer(),-1);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent e){enqueue(e.getPlayer(),e.getNewSlot());}
    @EventHandler(priority=EventPriority.MONITOR) public void closed(InventoryCloseEvent e){if(e.getPlayer() instanceof Player p)enqueue(p,-1);}
}
