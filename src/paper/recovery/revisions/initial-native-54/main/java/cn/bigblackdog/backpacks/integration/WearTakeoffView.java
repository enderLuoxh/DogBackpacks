package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;

/** An empty server-opened chest lets Java creative and Geyser use ordinary container cursor clicks.
 * The empty upper area is not storage. Nothing here is saved, displayed or cloned from client slot data. */
final class WearTakeoffView implements InventoryHolder {
    private final UUID owner;
    private Inventory top;
    private WearTakeoffView(UUID owner){this.owner=owner;}
    public Inventory getInventory(){return top;}
    private boolean owns(InventoryView view,Player player){
        return view!=null&&view.getPlayer()==player&&owner.equals(player.getUniqueId())
                &&view.getTopInventory()==top&&top.getHolder()==this;
    }
    static boolean click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof WearTakeoffView holder))return false;
        // Only ordinary clicks in the player's physical bottom inventory are passed to vanilla.
        if(e instanceof InventoryCreativeEvent||!(e.getWhoClicked() instanceof Player p)||!holder.owns(e.getView(),p)
                ||e.getClickedInventory()!=e.getView().getBottomInventory()
                ||e.getClick()!=ClickType.LEFT&&e.getClick()!=ClickType.RIGHT)e.setCancelled(true);
        return true;
    }
    static boolean drag(InventoryDragEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof WearTakeoffView holder))return false;
        if(!(e.getWhoClicked() instanceof Player p)||!holder.owns(e.getView(),p)||e.getRawSlots().stream().anyMatch(s->s<holder.top.getSize()))e.setCancelled(true);
        return true;
    }
    static WearSwap.Status openFused(Player p,BackpackEngine engine,ArmorFusion fusion,UUID id,long revision){
        if(!p.isOnline()||p.isDead()||p.getGameMode()==org.bukkit.GameMode.SPECTATOR||!p.hasPermission("dogbackpacks.integration.use")||!p.getItemOnCursor().isEmpty())return WearSwap.Status.DENIED;
        var mode=p.getGameMode();var world=p.getWorld();var expected=CraftItemStack.asNMSCopy(p.getInventory().getChestplate());
        boolean joined=ArmorFusion.isFused(expected);if(!joined&&!NmsMenuData.mightBeBackpack(expected))return WearSwap.Status.DENIED;
        var inner=NmsMenuData.read(joined?fusion.bag(expected):expected);
        if(!inner.instance().equals(id)||inner.revision()!=revision||!FusionEquip.canTakeOff(expected,mode))return WearSwap.Status.DENIED;
        var gate=new io.papermc.paper.event.player.PlayerSwapWithEquipmentSlotEvent(p,new org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR),
            org.bukkit.inventory.EquipmentSlot.CHEST,CraftItemStack.asBukkitCopy(expected));
        if(!gate.callEvent())return WearSwap.Status.DENIED;
        var holder=new WearTakeoffView(p.getUniqueId());holder.top=Bukkit.createInventory(holder,9,Component.text(joined?"把胸甲放入下方物品栏":"把背包放入下方物品栏"));
        var view=p.openInventory(holder.top);
        if(!holder.owns(view,p)||!holder.owns(p.getOpenInventory(),p))return WearSwap.Status.DENIED;
        var base=WearSwap.live(p);
        var slots=new WearSwap.Slots(){
            public int hand(){return base.hand();}public int physicalSize(){return base.physicalSize();}
            public ItemStack get(int n){return base.get(n);}public void put(int n,ItemStack v){base.put(n,v);}
            public ItemStack cursor(){return CraftItemStack.asNMSCopy(view.getCursor());}
            public void putCursor(ItemStack v){view.setCursor(v.isEmpty()?null:CraftItemStack.asBukkitCopy(v));}
            public boolean ready(){return holder.owns(p.getOpenInventory(),p)&&p.isOnline()&&!p.isDead()&&p.getWorld()==world
                &&p.getGameMode()==mode&&p.hasPermission("dogbackpacks.integration.use");}
        };
        var result=joined?WearSwap.takeFusedToCursor(engine,p.getUniqueId(),slots,expected,fusion):WearSwap.takeToCursor(engine,p.getUniqueId(),slots,expected);
        if(result==WearSwap.Status.OK)p.updateInventory();return result;
    }
    static WearSwap.Status open(Player p,BackpackEngine engine,CarriedWear wear,int source,UUID id,long revision){
        Object proof=wear.proof(p);
        if(proof==null||!p.getItemOnCursor().isEmpty()||p.getInventory().getHeldItemSlot()!=source
                ||wear.state(p,source,id)!=CarriedWear.State.REMOVE)return WearSwap.Status.DENIED;
        ItemStack expected=CraftItemStack.asNMSCopy(p.getInventory().getItem(source));
        var bag=NmsMenuData.read(expected);
        if(!bag.instance().equals(id)||bag.revision()!=revision)return WearSwap.Status.DENIED;
        var holder=new WearTakeoffView(p.getUniqueId());
        holder.top=Bukkit.createInventory(holder,9,Component.text("把背包放入下方物品栏"));
        var view=p.openInventory(holder.top);
        if(!holder.owns(view,p)||!holder.owns(p.getOpenInventory(),p))return WearSwap.Status.DENIED;
        // Native view replacement synchronously closes the old menu and releases its engine lease.
        var base=WearSwap.live(p);
        var slots=new WearSwap.Slots(){
            public int hand(){return base.hand();}
            public int physicalSize(){return base.physicalSize();}
            public ItemStack get(int n){return base.get(n);}
            public void put(int n,ItemStack value){base.put(n,value);}
            public ItemStack cursor(){return CraftItemStack.asNMSCopy(view.getCursor());}
            public void putCursor(ItemStack value){view.setCursor(value.isEmpty()?null:CraftItemStack.asBukkitCopy(value));}
            public boolean ready(){return holder.owns(p.getOpenInventory(),p)&&p.getInventory().getHeldItemSlot()==source
                    &&proof.equals(wear.proof(p));}
        };
        if(wear.state(p,source,id)!=CarriedWear.State.REMOVE)return WearSwap.Status.DENIED;
        var result=WearSwap.heldToCursor(engine,p.getUniqueId(),slots,source,expected);
        if(result==WearSwap.Status.OK){wear.remove(p,source,id);p.updateInventory();}
        return result;
    }
}
