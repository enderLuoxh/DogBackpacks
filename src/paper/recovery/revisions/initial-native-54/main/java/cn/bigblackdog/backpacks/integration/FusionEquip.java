package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import io.papermc.paper.event.player.PlayerSwapWithEquipmentSlotEvent;
import net.minecraft.world.item.ItemStack;
import org.bukkit.GameMode;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.inventory.EquipmentSlot;
import static org.bukkit.event.inventory.InventoryType.*;
import java.util.*;

/** Paper issues this event after the vanilla armor/equipment checks. Move the one real item, regardless of mode. */
final class FusionEquip implements Listener {
    static final int CHEST=38, OFF=40;
    final BackpackEngine engine; final ArmorFusion fusion;
    FusionEquip(BackpackEngine engine,ArmorFusion fusion){this.engine=engine;this.fusion=fusion;}
    private static ItemStack n(org.bukkit.inventory.ItemStack s){return CraftItemStack.asNMSCopy(s);}
    interface Slots {int size();int hand();ItemStack get(int at);void put(int at,ItemStack v);boolean ready();}
    static boolean eq(ItemStack a,ItemStack b){return ItemStack.matches(a,b);}
    static boolean in(ItemStack a,ItemStack b,ItemStack c){return a.isEmpty()||eq(a,b)||eq(a,c);}
    static boolean canTakeOff(ItemStack chest,GameMode mode){return mode==GameMode.CREATIVE||!net.minecraft.world.item.enchantment.EnchantmentHelper.has(chest,net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);}
    enum Result {MOVED,DENIED,QUARANTINED}
    Result move(UUID actor,Slots s,ItemStack incoming,ItemStack old){
        if(!s.ready()||!engine.canDress(actor)||incoming.getCount()!=1||!ArmorFusion.isFused(incoming)||old.getCount()>1)return Result.DENIED;
        Set<UUID> affected=new HashSet<>();
        try{
            // Only current real server hand slots can supply the item; never write the event's copy.
            int hand=s.hand();if(hand<0||hand>8||s.size()<=OFF)return Result.DENIED;
            boolean main=eq(s.get(hand),incoming),off=eq(s.get(OFF),incoming);
            if(main==off||!eq(s.get(CHEST),old))return Result.DENIED;
            int src=main?hand:OFF;
            var from=s.get(src).copy();var to=s.get(CHEST).copy();
            var bag=fusion.bag(from);engine.checkCraftRoot(bag,actor);affected.add(NmsMenuData.read(bag).instance());
            if(ArmorFusion.isFused(to)||NmsMenuData.mightBeBackpack(to)){
                var other=ArmorFusion.isFused(to)?fusion.bag(to):to;engine.checkCraftRoot(other,actor);
                if(!affected.add(NmsMenuData.read(other).instance()))return Result.DENIED;
            }
            for(int i=0;i<s.size();i++)if(i!=src&&i!=CHEST){var item=s.get(i);
                if(ArmorFusion.isFused(item))item=fusion.bag(item);
                if(NmsMenuData.mightBeBackpack(item)&&affected.contains(NmsMenuData.read(item).instance()))return Result.DENIED;
            }
            if(!s.ready()||!eq(s.get(src),from)||!eq(s.get(CHEST),to))return Result.DENIED;
            try{
                s.put(src,ItemStack.EMPTY);
                if(!s.get(src).isEmpty()||!eq(s.get(CHEST),to))throw new IllegalStateException();
                s.put(CHEST,from);if(!eq(s.get(CHEST),from)||!s.get(src).isEmpty())throw new IllegalStateException();
                if(!to.isEmpty())s.put(src,to);
                if(!eq(s.get(CHEST),from)||!eq(s.get(src),to))throw new IllegalStateException();
                return Result.MOVED;
            }catch(RuntimeException|LinkageError writeFailure){
                try{
                    var a=s.get(src);var b=s.get(CHEST);
                    if(eq(a,from)&&eq(b,to))return Result.DENIED;
                    if(s.ready()&&in(a,from,to)&&in(b,from,to)){
                        s.put(src,ItemStack.EMPTY);s.put(CHEST,ItemStack.EMPTY);
                        if(!s.get(src).isEmpty()||!s.get(CHEST).isEmpty())throw new IllegalStateException();
                        if(!to.isEmpty())s.put(CHEST,to);s.put(src,from);
                        if(eq(s.get(src),from)&&eq(s.get(CHEST),to))return Result.DENIED;
                    }
                }catch(RuntimeException|LinkageError uncertain){/* retain evidence */}
                for(var id:affected)engine.freezeWear(id);return Result.QUARANTINED;
            }
        }catch(RuntimeException|LinkageError malformed){return Result.DENIED;}
    }
    static final class ScreenGate extends PlayerSwapWithEquipmentSlotEvent {ScreenGate(Player p,org.bukkit.inventory.ItemStack incoming,org.bukkit.inventory.ItemStack old){super(p,incoming,EquipmentSlot.CHEST,old);}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void equip(PlayerSwapWithEquipmentSlotEvent e){
        if(e.isCancelled()||e instanceof ScreenGate||e.getSlot()!=EquipmentSlot.CHEST)return;
        var incoming=n(e.getItemInHand());if(!ArmorFusion.isFused(incoming))return;
        e.setCancelled(true); // Paper's native return must not publish another storage-bearing stack in creative.
        Player p=e.getPlayer();var inv=p.getInventory();var old=n(e.getItemToSwap());
        var result=move(p.getUniqueId(),new Slots(){
            public int size(){return inv.getSize();}public int hand(){return inv.getHeldItemSlot();}
            public ItemStack get(int at){return n(inv.getItem(at));}
            public void put(int at,ItemStack v){inv.setItem(at,v.isEmpty()?null:CraftItemStack.asBukkitCopy(v));}
            public boolean ready(){var view=p.getOpenInventory();return org.bukkit.Bukkit.isPrimaryThread()&&p.isOnline()&&!p.isDead()&&p.getGameMode()!=GameMode.SPECTATOR
                &&view!=null&&(view.getType()==CRAFTING||view.getType()==CREATIVE)&&view.getPlayer()==p&&p.getItemOnCursor().isEmpty()
                &&p.hasPermission("dogbackpacks.integration.use");}
        },incoming,old);
        if(result==Result.QUARANTINED)org.bukkit.Bukkit.getLogger().severe("Fused equipment transaction needs inventory reconciliation for "+p.getUniqueId());
        p.updateInventory();
    }
}
