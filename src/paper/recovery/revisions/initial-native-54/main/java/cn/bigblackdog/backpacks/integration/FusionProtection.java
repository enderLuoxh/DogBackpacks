package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Crafter;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.SmithingInventory;
import org.bukkit.plugin.Plugin;

/** Native damage and death handling are not replaced. Unknown workstation loss is denied only for fused stacks. */
final class FusionProtection implements Listener {
    interface Slots {int size(); ItemStack at(int slot); void set(int slot, ItemStack item);}
    private final Plugin plugin;
    private final ArmorFusion fusion;
    private final CreativeBagMoves creativeMoves;
    FusionProtection(Plugin plugin,ArmorFusion fusion){this(plugin,fusion,null);}
    FusionProtection(Plugin plugin,ArmorFusion fusion,BackpackEngine engine){
        creativeMoves=engine==null?null:new CreativeBagMoves(engine,fusion);
        this.plugin=Objects.requireNonNull(plugin);this.fusion=Objects.requireNonNull(fusion);
    }
    @EventHandler(priority=EventPriority.MONITOR) public void forgetClosed(InventoryCloseEvent e){if(creativeMoves!=null)creativeMoves.forget(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR) public void forgetQuit(PlayerQuitEvent e){if(creativeMoves!=null)creativeMoves.forget(e.getPlayer().getUniqueId());}
    static boolean fused(org.bukkit.inventory.ItemStack b) {
        return b!=null&&!b.isEmpty()&&ArmorFusion.isFused(CraftItemStack.unwrap(b));
    }
    static boolean protectCreative(org.bukkit.inventory.ItemStack b) {
        if(b==null||b.isEmpty())return false;
        var n=CraftItemStack.unwrap(b);return ArmorFusion.isFused(n)||NmsMenuData.mightBeBackpack(n);
    }
    private static boolean fusedInput(Inventory inventory,int end){
        for(int i=0;i<Math.min(end,inventory.getSize());i++)if(fused(inventory.getItem(i)))return true;
        return false;
    }
    static boolean matrix(org.bukkit.inventory.ItemStack[] input){
        for(var i:input)if(fused(i))return true;
        return false;
    }
    static boolean protectedWork(Inventory top){
        if(top instanceof CraftingInventory c)return matrix(c.getMatrix()); // Never inspect a legal fusion recipe's output.
        if(top instanceof SmithingInventory s)return fusedInput(s,3) && !FusionRecipes.splitOnly(s);
        return switch(top.getType()){
            case ANVIL,GRINDSTONE,MERCHANT,CARTOGRAPHY->fusedInput(top,2);
            case LOOM->fusedInput(top,3);
            case STONECUTTER->fusedInput(top,1);
            default->false;
        };
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void prepareCraft(PrepareItemCraftEvent e){
        if(matrix(e.getInventory().getMatrix()))e.getInventory().setResult(null);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void prepareSmith(PrepareSmithingEvent e){
        if(protectedWork(e.getInventory()))e.setResult(null);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void prepareAnvil(PrepareAnvilEvent e){
        if(fusedInput(e.getInventory(),2))e.setResult(null);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void prepareGrind(PrepareGrindstoneEvent e){
        if(fusedInput(e.getInventory(),2))e.setResult(null);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void click(InventoryClickEvent e){
        if(e instanceof InventoryCreativeEvent creative){
            if(creativeMoves!=null&&creativeMoves.handle(creative))return;
            // Creative set-slot packets do not prove item possession or a matching source/destination pair.
            if(protectCreative(creative.getCursor())||protectCreative(e.getCurrentItem()))e.setCancelled(true);
            return;
        }
        if((e.getAction()==InventoryAction.CLONE_STACK||e.getClick()==ClickType.MIDDLE)
                &&protectCreative(e.getCurrentItem())){e.setCancelled(true);return;}
        if(e.getSlotType()==InventoryType.SlotType.RESULT&&e.getClickedInventory()==e.getView().getTopInventory()
                &&protectedWork(e.getView().getTopInventory()))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void drag(InventoryDragEvent e){
        if(e.getView() instanceof CraftInventoryView<?,?> v&&v.getHandle().quickcraftType==2
                &&protectCreative(e.getOldCursor()))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cook(BlockCookEvent e){
        if(fused(e.getSource()))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void burn(FurnaceBurnEvent e){
        if(fused(e.getFuel()))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void brew(BrewEvent e){
        if(fusedInput(e.getContents(),e.getContents().getSize()))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void enchant(EnchantItemEvent e){
        if(fused(e.getItem()))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craftBlock(CrafterCraftEvent e){
        if(e.getBlock().getState(false) instanceof Crafter c && fusedInput(c.getInventory(),9))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void dispense(BlockDispenseEvent e){
        if(e.getBlock().getType()==Material.DISPENSER&&fused(e.getItem()))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void stand(PlayerArmorStandManipulateEvent e){
        if(fused(e.getPlayerItem()))e.setCancelled(true); // retrieving existing gear from a stand remains possible
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void pickup(EntityPickupItemEvent e){
        if(!(e.getEntity() instanceof Player)&&fused(e.getItem().getItemStack()))e.setCancelled(true);
    }

    // Called on the native BREAK notification, not a prediction based on raw damage or the damage event.
    // Paper 26.3 calls this with a mirror of the same NMS reference after setDamageValue and before shrink(1).
    // One authoritative source slot is replaced first; shrinking the detached shell cannot shrink the loose bag.
    static int release(ArmorFusion codec,PlayerItemBreakEvent event,Slots slots){
        if(!(event.getBrokenItem() instanceof CraftItemStack mirror))return -1;
        var old=mirror.handle;
        if(old==null||old.getCount()!=1||!old.isBroken()||!ArmorFusion.isFused(old))return -1;
        int at=-1;
        for(int i=0;i<slots.size();i++)if(slots.at(i)==old){if(at>=0)return -1;at=i;}
        if(at<0)return -1;
        var bag=codec.bag(old);
        if(bag.isEmpty()||bag.getCount()!=1||!NmsMenuData.mightBeBackpack(bag))return -1;
        if(slots.at(at)!=old)return -1;
        slots.set(at,bag);
        if(slots.at(at)!=bag)throw new IllegalStateException("break return did not replace the actual slot");
        // Hands/storage keep their position. When equipped, move the very same stack to an empty main slot if possible.
        if(at<36)return at;
        for(int i=0;i<36;i++)if(slots.at(i).isEmpty()){
            if(slots.at(at)!=bag)return at;
            slots.set(at,ItemStack.EMPTY);
            try{
                if(!slots.at(at).isEmpty()||!slots.at(i).isEmpty())throw new IllegalStateException("slot changed");
                slots.set(i,bag);
                if(slots.at(i)!=bag)throw new IllegalStateException("bag not received");
                return i;
            }catch(RuntimeException|LinkageError failure){
                // A setter can throw after doing the write. Never publish a second copy.
                if(slots.at(i)==bag)return i;
                if(slots.at(at).isEmpty())slots.set(at,bag);
                if(slots.at(at)!=bag)throw failure;
                return at;
            }
        }
        return at; // full player inventory: keep one loose bag in the just-freed equipment slot, not on the ground
    }
    @EventHandler(priority=EventPriority.MONITOR) public void broken(PlayerItemBreakEvent e){
        if(!Bukkit.isPrimaryThread()||!fused(e.getBrokenItem())||!(e.getPlayer() instanceof CraftPlayer player))return;
        var inv=player.getHandle().getInventory();
        var slots=new Slots(){
            public int size(){return inv.getContainerSize();}
            public ItemStack at(int n){return inv.getItem(n);}
            public void set(int n,ItemStack item){inv.setItem(n,item);}
        };
        try{if(release(fusion,e,slots)>=0)inv.setChanged();}
        catch(RuntimeException|LinkageError malformed){plugin.getLogger().severe("A fused armor break could not be reconciled for "+player.getUniqueId()+"; check player inventory and backups.");}
    }
}
