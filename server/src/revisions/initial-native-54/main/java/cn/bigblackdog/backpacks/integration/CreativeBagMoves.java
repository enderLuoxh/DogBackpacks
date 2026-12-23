package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import org.bukkit.GameMode;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import net.minecraft.world.inventory.InventoryMenu;

/** Server-owned item/cursor transfers for the personal creative inventory. Proposed client data is only compared, never minted. */
final class CreativeBagMoves {
    static final int CURSOR=-1,CHEST=38;
    interface Slots {int size();boolean ready();default boolean allowed(int a,int b,ItemStack from,ItemStack to){return true;}ItemStack get(int s);void put(int s,ItemStack item);}
    enum Result {PASS,ACCEPT,DENY,UNCERTAIN}
    // Boolean ownership marker only; game cursor always holds the real item, never an auxiliary inventory.
    private final Set<UUID> managed=new HashSet<>();
    void forget(UUID actor){managed.remove(actor);}
    final BackpackEngine engine;final ArmorFusion fusion;
    CreativeBagMoves(BackpackEngine e,ArmorFusion f){engine=e;fusion=f;}
    static boolean special(ItemStack i){return i!=null&&!i.isEmpty()&&(ArmorFusion.isFused(i)||NmsMenuData.mightBeBackpack(i));}
    static boolean same(ItemStack a,ItemStack b){return ItemStack.matches(a,b);}
    static int local(int raw){if(raw==6)return CHEST;if(raw>=9&&raw<=35)return raw;if(raw>=36&&raw<=44)return raw-36;if(raw==45)return 40;return -2;}
    private ItemStack root(ItemStack i){return ArmorFusion.isFused(i)?fusion.bag(i):i;}
    private static boolean accepts(int slot,ItemStack item){return slot!=CHEST||item.isEmpty()||ArmorFusion.isFused(item)||NmsMenuData.mightBeBackpack(item);}
    private List<ItemStack> image(Slots s){var a=new ArrayList<ItemStack>();a.add(s.get(CURSOR).copy());for(int i=0;i<s.size();i++)a.add(s.get(i).copy());return a;}
    private boolean matches(Slots s,List<ItemStack> image){if(s.size()+1!=image.size())return false;for(int i=CURSOR;i<s.size();i++)if(!same(s.get(i),image.get(i+1)))return false;return true;}
    private boolean unique(UUID actor,List<ItemStack> items,Set<UUID> ids){
        int seen=0;for(var a:items)if(special(a)){var b=root(a);var id=NmsMenuData.read(b).instance();
            if(ids.contains(id)){if(a.getCount()!=1)return false;engine.checkCraftRoot(b,actor);seen++;}}
        return seen==ids.size();
    }
    Result route(UUID actor,Slots s,int raw,ItemStack proposed){
        if(!s.ready()||s.size()<41||s.size()>43)return Result.DENY;
        int dest=local(raw);if(dest<0)return Result.DENY;
        var before=image(s);var existing=before.get(dest+1);var cursor=before.get(0);
        if(cursor.isEmpty())forget(actor);
        boolean tracking=managed.contains(actor)&&!cursor.isEmpty();
        if(!special(proposed)&&!special(existing)&&!special(cursor)&&!tracking)return Result.PASS;
        if(!engine.canDress(actor)||(!proposed.isEmpty()&&proposed.getCount()!=1&&special(proposed)))return Result.DENY;
        if(same(existing,proposed))return Result.ACCEPT; // harmless native acknowledgement, caller reuses the real slot
        var ids=new HashSet<UUID>();int source=CURSOR;
        try{
            boolean pick=proposed.isEmpty()&&special(existing)&&cursor.isEmpty();
            if(!pick){
                boolean ordinaryPortion=tracking&&!special(cursor)&&!cursor.isEmpty()&&!special(existing)&&!proposed.isEmpty()&&ItemStack.isSameItemSameComponents(cursor,proposed)&&(existing.isEmpty()||ItemStack.isSameItemSameComponents(cursor,existing));
                if(!ordinaryPortion&&(!same(proposed,cursor)||cursor.isEmpty())){
                    // Some clients report the new slot first. Only an unambiguous real item can move into an empty slot.
                    if(!cursor.isEmpty()||!existing.isEmpty()||!special(proposed))return Result.DENY;
                    source=-2;
                    for(int i=0;i<s.size();i++)if(i!=dest&&same(before.get(i+1),proposed)){if(source!=-2)return Result.DENY;source=i;}
                    if(source<0)return Result.DENY;
                }
                if(!accepts(dest,before.get(source+1))||(dest==CHEST&&!existing.isEmpty()&&NmsMenuData.mightBeBackpack(before.get(source+1))))return Result.DENY;
            }
            int a=pick?dest:source,b=pick?CURSOR:dest;var send=before.get(a+1);var back=before.get(b+1);
            if(special(send))ids.add(NmsMenuData.read(root(send)).instance());if(special(back))ids.add(NmsMenuData.read(root(back)).instance());
            if((ids.isEmpty()&&!tracking)||!unique(actor,before,ids)||!s.allowed(a,b,send,back))return Result.DENY;
            var targetAfter=send;var sourceAfter=back;
            if(tracking&&a==CURSOR&&!special(send)&&!special(back)&&!proposed.isEmpty()&&ItemStack.isSameItemSameComponents(send,proposed)&&(back.isEmpty()||ItemStack.isSameItemSameComponents(back,send))){
                int old=back.isEmpty()?0:back.getCount(),n=proposed.getCount()-old;
                if(n<=0||n>send.getCount()||proposed.getCount()>send.getMaxStackSize())return Result.DENY;
                targetAfter=send.copyWithCount(old+n);sourceAfter=send.copyWithCount(send.getCount()-n);
            }
            var blank=new ArrayList<>(before);blank.set(a+1,ItemStack.EMPTY);var placed=new ArrayList<>(blank);placed.set(b+1,targetAfter);
            var after=new ArrayList<>(placed);after.set(a+1,sourceAfter);
            if(!s.ready()||!matches(s,before))return Result.DENY;
            try{s.put(a,ItemStack.EMPTY);if(!matches(s,blank))throw new IllegalStateException();
                s.put(b,targetAfter.copy());if(!matches(s,placed))throw new IllegalStateException();
                if(!sourceAfter.isEmpty())s.put(a,sourceAfter.copy());
                if(!matches(s,after))throw new IllegalStateException();
                if(s.get(CURSOR).isEmpty())forget(actor);else managed.add(actor);return Result.ACCEPT;
            }catch(RuntimeException|LinkageError failed){
                try{if(matches(s,before))return Result.DENY;
                    if(matches(s,after)&&!sourceAfter.isEmpty())s.put(a,ItemStack.EMPTY);
                    if(matches(s,placed))s.put(b,back.copy());
                    if(matches(s,blank))s.put(a,send.copy());
                    if(matches(s,before))return Result.DENY;
                }catch(RuntimeException|LinkageError unknown){}
                ids.forEach(engine::freezeWear);return Result.UNCERTAIN;
            }
        }catch(RuntimeException|LinkageError invalid){return Result.DENY;}
    }
    boolean handle(InventoryCreativeEvent e){
        if(!(e.getWhoClicked() instanceof Player p)||p.getGameMode()!=GameMode.CREATIVE||
            !(e.getView() instanceof CraftInventoryView<?,?> view)||!(view.getHandle() instanceof InventoryMenu)||
            p.getOpenInventory()!=view||view.getPlayer()!=p)return false;
        return handlePersonal(e,p,view);
    }
    boolean handlePersonal(InventoryCreativeEvent e,Player p,org.bukkit.inventory.InventoryView view){
        if(e.isCancelled()||e.getWhoClicked()!=p||e.getView()!=view||view!=p.getOpenInventory()||view.getPlayer()!=p||p.getGameMode()!=GameMode.CREATIVE||(view.getType()!=org.bukkit.event.inventory.InventoryType.CREATIVE&&view.getType()!=org.bukkit.event.inventory.InventoryType.CRAFTING))return false;
        int raw=e.getRawSlot(),at=local(raw);var proposed=CraftItemStack.asNMSCopy(e.getCursor());
        var cursor=CraftItemStack.asNMSCopy(view.getCursor());var current=CraftItemStack.asNMSCopy(e.getCurrentItem());
        var actor=p.getUniqueId();if(cursor.isEmpty())forget(actor);
        if(!special(proposed)&&!special(current)&&!special(cursor)&&!managed.contains(actor))return false;
        if(at<0||view.convertSlot(raw)!=at||e.getClickedInventory()!=view.getBottomInventory()){e.setCancelled(true);return true;}
        var inv=p.getInventory();var slots=new Slots(){
            public int size(){return inv.getSize();}public boolean ready(){return p.isOnline()&&!p.isDead()&&p.getOpenInventory()==view
                    &&p.hasPermission("dogbackpacks.integration.use")&&p.getGameMode()==GameMode.CREATIVE;}
            public boolean allowed(int a,int b,ItemStack from,ItemStack to){if(a!=CHEST&&b!=CHEST)return true;var gate=new FusionEquip.ScreenGate(p,CraftItemStack.asBukkitCopy(a==CHEST?to:from),CraftItemStack.asBukkitCopy(a==CHEST?from:to));return gate.callEvent();}
            public ItemStack get(int i){return CraftItemStack.asNMSCopy(i==CURSOR?view.getCursor():inv.getItem(i));}
            public void put(int i,ItemStack val){var data=val.isEmpty()?null:CraftItemStack.asBukkitCopy(val);
                if(i==CURSOR)view.setCursor(data);else inv.setItem(i,data);}
        };
        Result r=route(p.getUniqueId(),slots,raw,proposed);
        if(r==Result.ACCEPT){
            // Permit only the authoritative final slot through vanilla's normal path. Cancellation would unconditionally clear the client mouse.
            e.setCursor(CraftItemStack.asBukkitCopy(slots.get(at)));
        }else if(r!=Result.PASS){e.setCancelled(true);if(!slots.get(CURSOR).isEmpty())org.bukkit.Bukkit.getScheduler().runTask(
            pluginForSync(),()->{if(p.getOpenInventory()==view&&p instanceof CraftPlayer c)c.getHandle().containerMenu.sendAllDataToRemote();});}
        return true;
    }
    private org.bukkit.plugin.Plugin pluginForSync(){return org.bukkit.plugin.java.JavaPlugin.getProvidingPlugin(CreativeBagMoves.class);}
}
