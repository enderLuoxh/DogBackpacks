package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.kyori.adventure.text.Component;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Crouch + use in air moves an ordinary held backpack to the real, empty chest slot. */
final class HandWear150 {
    private HandWear150() {}

    static boolean handle(BackpackEngine engine, PlayerInteractEvent event, ItemStack expected) {
        if (event.getAction()!=Action.RIGHT_CLICK_AIR || event.getHand()!=EquipmentSlot.HAND
                || !event.getPlayer().isSneaking() || ArmorFusion.isFused(expected)
                || !NmsMenuData.mightBeBackpack(expected)) return false;
        var player=event.getPlayer();
        try {
            var live=WearSwap.live(player);
            int source=live.hand();
            if (!Bukkit.isPrimaryThread() || source<0 || source>8 || !live.ready()
                    || expected.getCount()!=1 || !ItemStack.matches(live.get(source),expected)) return true;
            if (!live.get(WearSwap.CHEST).isEmpty()) {
                player.sendActionBar(Component.text("请先腾出胸甲格"));
                return true;
            }
            var gate=new FusionEquip.ScreenGate(player,CraftItemStack.asBukkitCopy(expected),
                    new org.bukkit.inventory.ItemStack(org.bukkit.Material.AIR));
            if (!gate.callEvent()) return true;
            // A permission listener may have changed the selected slot or chest item.
            var exact=new WearSwap.Slots() {
                public int physicalSize(){return live.physicalSize();}
                public int hand(){return live.hand();}
                public ItemStack get(int slot){return live.get(slot);}
                public void put(int slot,ItemStack stack){live.put(slot,stack);}
                public boolean ready(){return live.ready() && live.hand()==source
                    && live.get(WearSwap.CHEST).isEmpty()
                    && ItemStack.matches(live.get(source),expected);}
            };
            var result=WearSwap.run(engine,player.getUniqueId(),exact,true);
            if (result==WearSwap.Status.OK) {
                player.updateInventory();
                player.sendActionBar(Component.text("已背上背包"));
            } else if (result==WearSwap.Status.QUARANTINED) {
                player.updateInventory();
                Bukkit.getLogger().warning("Backpack chest transfer requires inventory reconciliation");
            }
        } catch (RuntimeException | LinkageError invalid) {
            // A denied gesture does not fall through into a different action.
        }
        return true;
    }
}
