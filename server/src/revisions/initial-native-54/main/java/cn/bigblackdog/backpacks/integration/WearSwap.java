package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;

/** Chest is a real PlayerInventory slot. No second bag or save path. */
final class WearSwap {
    static final int CHEST=38, SIZE=41, CURSOR=SIZE;
    enum Status { OK, DENIED, BUSY, FULL, OCCUPIED, UNCHANGED, QUARANTINED }
    interface Slots {
        int hand();
        default int physicalSize(){return SIZE;}
        ItemStack get(int slot);
        void put(int slot,ItemStack item);
        default ItemStack cursor(){return ItemStack.EMPTY;}
        default void putCursor(ItemStack item){throw new IllegalStateException("no cursor");}
        boolean ready();
    }
    static Status command(BackpackEngine engine,Player player,boolean wear,boolean enabled){
        if(wear&&!enabled)return Status.DENIED;
        return run(engine,player.getUniqueId(),live(player),wear);
    }
    static Slots live(Player p){
        return new Slots(){
            public int hand(){return p.getInventory().getHeldItemSlot();}
            public int physicalSize(){return p.getInventory().getSize();}
            public ItemStack get(int slot){return CraftItemStack.asNMSCopy(p.getInventory().getItem(slot));}
            public void put(int slot,ItemStack value){p.getInventory().setItem(slot,CraftItemStack.asBukkitCopy(value));}
            public boolean ready(){
                return p.isOnline()&&!p.isDead()&&(p.getGameMode()==org.bukkit.GameMode.SURVIVAL||p.getGameMode()==org.bukkit.GameMode.CREATIVE)
                    &&(p.getOpenInventory().getType()==InventoryType.CRAFTING||p.getOpenInventory().getType()==InventoryType.CREATIVE)&&p.getOpenInventory().getPlayer()==p&&p.getItemOnCursor().isEmpty()
                    &&p.hasPermission("dogbackpacks.integration.use");
            }
        };
    }
    private static ItemStack get(Slots s,int slot){return slot==CURSOR?s.cursor():s.get(slot);}
    private static void put(Slots s,int slot,ItemStack item){
        if(slot==CURSOR)s.putCursor(item);else s.put(slot,item);
    }
    private static boolean same(Slots s,List<ItemStack> items){
        for(int i=0;i<items.size();i++)if(!ItemStack.matches(get(s,i),items.get(i)))return false;
        return true;
    }
    private static List<ItemStack> snapshot(Slots slots,boolean includeCursor){
        var items=new ArrayList<ItemStack>();
        var ids=new HashSet<UUID>();
        for(int i=0;i<SIZE+(includeCursor?1:0);i++){
            var item=get(slots,i).copy();
            if(NmsMenuData.mightBeBackpack(item)&&!ids.add(NmsMenuData.read(item).instance()))
                throw new IllegalArgumentException("duplicate backpack");
            items.add(item);
        }
        return items;
    }
    static Status run(BackpackEngine engine,UUID actor,Slots s,boolean wear){
        try{
            if(!s.ready()||!engine.canDress(actor))return Status.BUSY;
            int hand=s.hand();
            if(hand<0||hand>8)return Status.DENIED;
            var before=snapshot(s,false);
            var chest=before.get(CHEST);
            int target=hand;
            var after=new ArrayList<>(before);
            if(wear){
                var bag=before.get(hand);
                if(!NmsMenuData.mightBeBackpack(bag))return Status.DENIED;
                if(!chest.isEmpty()&&!NmsMenuData.mightBeBackpack(chest))return Status.OCCUPIED;
                engine.checkCraftRoot(bag,actor);
                if(!chest.isEmpty())engine.checkCraftRoot(chest,actor);
                var equipped=NmsMenuData.dress(bag.copy(),NmsMenuData.read(bag).profile().tier());
                engine.checkCraftRoot(equipped,actor);
                after.set(CHEST,equipped);after.set(target,NmsMenuData.undress(chest));
            }else{
                if(!NmsMenuData.mightBeBackpack(chest))return Status.DENIED;
                engine.checkCraftRoot(chest,actor);
                if(!before.get(hand).isEmpty()){
                    for(target=0;target<36&&!before.get(target).isEmpty();target++){}
                    if(target==36)return Status.FULL;
                }
                after.set(target,NmsMenuData.undress(chest));after.set(CHEST,ItemStack.EMPTY);
            }
            if(!s.ready()||s.hand()!=hand||!engine.canDress(actor)||!same(s,before))return Status.UNCHANGED;
            int first=wear?target:CHEST,second=wear?CHEST:target;
            return commit(engine,s,before,after,first,second);
        }catch(RuntimeException|LinkageError invalid){return Status.DENIED;}
    }

    /** Move the one authoritative cursor item to an empty chest slot. */
    static Status placeFromCursor(BackpackEngine engine,UUID actor,Slots s,ItemStack expected){
        try{
            if(!s.ready()||!engine.canDress(actor))return Status.BUSY;
            var before=snapshot(s,true);
            if(!before.get(CHEST).isEmpty())return Status.OCCUPIED;
            var bag=before.get(CURSOR);
            if(!NmsMenuData.mightBeBackpack(bag)||!ItemStack.matches(expected,bag))return Status.DENIED;
            engine.checkCraftRoot(bag,actor);
            var dressed=NmsMenuData.dress(bag.copy(),NmsMenuData.read(bag).profile().tier());
            engine.checkCraftRoot(dressed,actor);
            var after=new ArrayList<>(before);
            after.set(CURSOR,ItemStack.EMPTY);
            after.set(CHEST,dressed);
            if(!s.ready()||!engine.canDress(actor)||!same(s,before))return Status.UNCHANGED;
            return commit(engine,s,before,after,CURSOR,CHEST);
        }catch(RuntimeException|LinkageError invalid){return Status.DENIED;}
    }

    /** Ordinary take from the real legacy chest slot, even when normal inventory is full. */
    static Status takeToCursor(BackpackEngine engine,UUID actor,Slots s,ItemStack expectedChest) {
        return takePhysical(engine,actor,s,expectedChest,true,CHEST);
    }
    static Status takeToInventory(BackpackEngine engine,UUID actor,Slots s,ItemStack expectedChest) {
        return takePhysical(engine,actor,s,expectedChest,false,CHEST);
    }
    private static int findRegular(List<ItemStack> inventory){
        for(int i=9;i<36;i++)if(inventory.get(i).isEmpty())return i;
        for(int i=0;i<9;i++)if(inventory.get(i).isEmpty())return i;
        return -1;
    }
    static Status heldToCursor(BackpackEngine engine,UUID actor,Slots slots,int source,ItemStack expected){
        if(source<0||source>8||slots.hand()!=source)return Status.DENIED;
        return takePhysical(engine,actor,slots,expected,true,source);
    }
    static Status takeFusedToCursor(BackpackEngine engine,UUID actor,Slots s,ItemStack expected,ArmorFusion codec){
        if(codec==null||!ArmorFusion.isFused(expected))return Status.DENIED;
        return takePhysical(engine,actor,s,expected,true,CHEST,codec);
    }
    private static Status takePhysical(BackpackEngine engine,UUID actor,Slots s,ItemStack expectedChest,boolean cursor,int source) {
        return takePhysical(engine,actor,s,expectedChest,cursor,source,null);
    }
    private static Status takePhysical(BackpackEngine engine,UUID actor,Slots s,ItemStack expectedChest,boolean cursor,int source,ArmorFusion codec) {
        try {
            if(!s.ready()||!engine.canDress(actor)||!s.cursor().isEmpty()) return Status.BUSY;
            var before=cursorImage(s);
            var chest=before.inventory.get(source);
            if(!before.cursor.isEmpty()||!ItemStack.matches(expectedChest,chest)
                    ||(codec==null?!NmsMenuData.mightBeBackpack(chest):!ArmorFusion.isFused(chest))) return Status.DENIED;
            var root=codec==null?chest:codec.bag(chest);
            engine.checkCraftRoot(root,actor);
            UUID id=NmsMenuData.read(root).instance();
            if(codec!=null){
                for(int i=0;i<before.inventory.size();i++)if(i!=source){var other=before.inventory.get(i);
                    if(ArmorFusion.isFused(other))other=codec.bag(other);
                    if(NmsMenuData.mightBeBackpack(other)&&NmsMenuData.read(other).instance().equals(id))return Status.DENIED;
                }
            }
            var result=(codec==null&&source==CHEST)?NmsMenuData.undress(chest):chest.copy();
            engine.checkCraftRoot(codec==null?result:codec.bag(result),actor);
            int destination=cursor?-1:findRegular(before.inventory);
            if(!cursor&&destination<0)return Status.FULL;
            var slotsCleared=new ArrayList<>(before.inventory);
            slotsCleared.set(source,ItemStack.EMPTY);
            var cleared=new CursorImage(slotsCleared,ItemStack.EMPTY);
            var slotsAfter=new ArrayList<>(slotsCleared);
            if(!cursor)slotsAfter.set(destination,result);
            var after=new CursorImage(slotsAfter,cursor?result:ItemStack.EMPTY);
            if(!s.ready()||!engine.canDress(actor)||!matchesCursorImage(s,before))return Status.UNCHANGED;
            try {
                s.put(source,ItemStack.EMPTY);
                if(!s.ready()||!matchesCursorImage(s,cleared))throw new IllegalStateException("chest take source readback");
                if(cursor)s.putCursor(result.copy());else s.put(destination,result.copy());
                if(!s.ready()||!matchesCursorImage(s,after))throw new IllegalStateException("chest take result readback");
                return Status.OK;
            }catch(RuntimeException|LinkageError failed){
                // Restore a source only after the exact view is still current and we have
                // proved the transferred bag is absent from the receiver. Otherwise quarantine.
                try {
                    if(s.ready()&&matchesCursorImage(s,before))return Status.UNCHANGED;
                    if(s.ready()&&matchesCursorImage(s,after)){
                        if(cursor)s.putCursor(ItemStack.EMPTY);else s.put(destination,ItemStack.EMPTY);
                    }
                    if(s.ready()&&matchesCursorImage(s,cleared)){
                        s.put(source,chest.copy());
                        if(s.ready()&&matchesCursorImage(s,before))return Status.UNCHANGED;
                    }
                }catch(RuntimeException|LinkageError uncertain){ /* No blind restoration. */ }
                engine.freezeWear(id);
                return Status.QUARANTINED;
            }
        }catch(RuntimeException|LinkageError invalid){return Status.DENIED;}
    }

    private record CursorImage(List<ItemStack> inventory,ItemStack cursor) {}
    private static CursorImage cursorImage(Slots slots){
        int size=slots.physicalSize();
        if(size<41||size>43)throw new IllegalArgumentException("unsupported Paper inventory layout");
        var seen=new HashSet<UUID>();
        var inventory=new ArrayList<ItemStack>(size);
        for(int i=0;i<size;i++)inventory.add(copyUnique(slots.get(i),seen));
        return new CursorImage(inventory,copyUnique(slots.cursor(),seen));
    }
    private static ItemStack copyUnique(ItemStack item,Set<UUID> seen){
        var copy=item.copy();
        if(NmsMenuData.mightBeBackpack(copy)&&!seen.add(NmsMenuData.read(copy).instance()))
            throw new IllegalArgumentException("duplicate backpack");
        return copy;
    }
    private static boolean matchesCursorImage(Slots slots,CursorImage expected){
        if(slots.physicalSize()!=expected.inventory.size()||!ItemStack.matches(slots.cursor(),expected.cursor))return false;
        for(int i=0;i<expected.inventory.size();i++)if(!ItemStack.matches(slots.get(i),expected.inventory.get(i)))return false;
        return true;
    }

    private static Status commit(BackpackEngine engine,Slots s,List<ItemStack> before,List<ItemStack> after,
                                 int first,int second){
        try{
            put(s,first,after.get(first).copy());
            put(s,second,after.get(second).copy());
            if(!same(s,after))throw new IllegalStateException("wear readback");
            return Status.OK;
        }catch(RuntimeException|LinkageError failure){
            for(int i:new int[]{second,first}){
                try{put(s,i,before.get(i).copy());}catch(RuntimeException|LinkageError ignored){}
            }
            try{if(same(s,before))return Status.UNCHANGED;}catch(RuntimeException|LinkageError ignored){}
            for(int i:new int[]{first,second})if(NmsMenuData.mightBeBackpack(before.get(i)))
                engine.freezeWear(NmsMenuData.read(before.get(i)).instance());
            return Status.QUARANTINED;
        }
    }
}

