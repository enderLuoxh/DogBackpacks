package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;

/** A session-only visual pointer. No inventory writes, persistence or extra copy of a bag. */
final class CarriedWear implements Listener {
    enum State { SELECT, REMOVE, UNAVAILABLE, ALREADY, LEGACY }
    enum Result { WORN, REMOVED, UNCHANGED }
    private static final long SNAPSHOT_RECHECK_NANOS=1_000_000_000L;
    private static final int SNAPSHOT_BUDGET_PER_TICK=6;
    private record Pin(int slot,UUID instance,Object boundary,long checkedAt) {}
    interface Authority { Object prove(Player player,boolean includeDurableSnapshot); }
    private final BackpackEngine engine;
    private final Authority authority;
    private final java.util.function.LongSupplier clock;
    private final java.util.function.IntSupplier ticks;
    private int budgetTick,snapshotCalls;
    private final Map<UUID,Pin> pins=new HashMap<>();
    private record VisualProof(Object scope,long time){}
    private final Map<UUID,VisualProof> visuals=new HashMap<>();

    CarriedWear(BackpackEngine engine,Authority authority){this(engine,authority,System::nanoTime,Bukkit::getCurrentTick);}
    CarriedWear(BackpackEngine engine,Authority authority,java.util.function.LongSupplier clock){
        this(engine,authority,clock,Bukkit::getCurrentTick);
    }
    CarriedWear(BackpackEngine engine,Authority authority,java.util.function.LongSupplier clock,
                java.util.function.IntSupplier ticks){
        this.engine=Objects.requireNonNull(engine);this.authority=Objects.requireNonNull(authority);
        this.clock=Objects.requireNonNull(clock);this.ticks=Objects.requireNonNull(ticks);
    }

    private boolean reserveSnapshotCheck(){
        int tick=ticks.getAsInt();
        if(tick!=budgetTick){budgetTick=tick;snapshotCalls=0;}
        if(snapshotCalls>=SNAPSHOT_BUDGET_PER_TICK)return false;
        snapshotCalls++;
        return true;
    }

    State state(Player p,int slot,UUID bag){
        if(!Bukkit.isPrimaryThread())return State.UNAVAILABLE;
        var owner=p.getUniqueId();
        current(p);
        var pin=pins.get(owner);
        // A pin waiting for budget is still an explicit selection; a new bag must not replace it.
        if(pin!=null)return pin.slot()==slot && pin.instance().equals(bag)?State.REMOVE:State.ALREADY;
        try{
            if(legacy(p)) return State.LEGACY;
            return safeBoundary(p,false)==null ? State.UNAVAILABLE : State.SELECT;
        }catch(RuntimeException|LinkageError unknown){return State.UNAVAILABLE;}
    }

    Result select(Player p,int slot,UUID bag,Long revision){
        if(!Bukkit.isPrimaryThread()||p==null||slot<0||slot>8||bag==null)return Result.UNCHANGED;
        try{
            UUID owner=p.getUniqueId();
            if(state(p,slot,bag)!=State.SELECT||p.getInventory().getHeldItemSlot()!=slot
                    ||!p.getItemOnCursor().isEmpty())return Result.UNCHANGED;
            var header=header(p.getInventory().getItem(slot));
            if(!matches(header,owner,bag)||revision!=null&&header.revision()!=revision
                    ||!engine.permitsPassive(bag)||!unique(p,bag)||!reserveSnapshotCheck())return Result.UNCHANGED;
            Object proof=safeBoundary(p,true);
            if(proof==null)return Result.UNCHANGED;
            // More work above never grants a lease. Keep only slot and identity after the last live proof.
            if(!proof.equals(safeBoundary(p,false))||legacy(p)||p.getInventory().getHeldItemSlot()!=slot
                    ||!p.getItemOnCursor().isEmpty()||!Objects.equals(header,header(p.getInventory().getItem(slot))))return Result.UNCHANGED;
            pins.put(owner,new Pin(slot,bag,proof,clock.getAsLong()));
            return Result.WORN;
        }catch(RuntimeException|LinkageError invalid){return Result.UNCHANGED;}
    }

    Result remove(Player p,int slot,UUID bag){
        if(!Bukkit.isPrimaryThread()||p==null)return Result.UNCHANGED;
        var pin=pins.get(p.getUniqueId());
        // Removing a matching visual pin has no item side effect, including while preview is hidden.
        if(pin==null||pin.slot()!=slot||!pin.instance().equals(bag))return Result.UNCHANGED;
        pins.remove(p.getUniqueId(),pin);
        return Result.REMOVED;
    }

    boolean clear(UUID owner){visuals.remove(owner);return pins.remove(owner)!=null;}
    void close(){visuals.clear();pins.clear();HandlerList.unregisterAll(this);}

    /** Recheck the physical slot and protection context, even when pose/visibility suppresses rendering. */
    NmsMenuData.BagHeader current(Player p){
        if(!Bukkit.isPrimaryThread()||p==null)return null;
        UUID owner=p.getUniqueId();
        var pin=pins.get(owner);
        if(pin==null)return null;
        try{
            long time=clock.getAsLong();
            Object now=safeBoundary(p,false);
            if(now!=null&&pin.boundary().equals(now)&&!legacy(p)&&engine.permitsPassive(pin.instance())){
                var header=header(p.getInventory().getItem(pin.slot()));
                if(matches(header,owner,pin.instance())){
                    if(time-pin.checkedAt()<SNAPSHOT_RECHECK_NANOS)return header;
                    // Until a fresh proof fits this tick's budget, hide only the visual,
                    // while retaining the user's explicit pin to retry on the next pulse.
                    if(!reserveSnapshotCheck())return null;
                    Object checked=safeBoundary(p,true);
                    if(checked!=null&&now.equals(checked)){
                        pins.replace(owner,pin,new Pin(pin.slot(),pin.instance(),checked,time));
                        return header;
                    }
                }
            }
        }catch(RuntimeException|LinkageError invalid){ /* Drop, never retarget or lend authority. */ }
        pins.remove(owner,pin);
        return null;
    }

    boolean visualAllowed(Player p){
        if(p==null||!Bukkit.isPrimaryThread())return false;
        var id=p.getUniqueId();var fast=safeBoundary(p,false);
        if(fast==null){visuals.remove(id);return false;}
        var last=visuals.get(id);long now=clock.getAsLong();
        if(last!=null&&last.scope().equals(fast)&&now-last.time()<SNAPSHOT_RECHECK_NANOS)return true;
        if(!reserveSnapshotCheck()||!fast.equals(safeBoundary(p,true))){visuals.remove(id);return false;}
        visuals.put(id,new VisualProof(fast,now));return true;
    }
    Object proof(Player p){return safeBoundary(p,false);}

    static boolean wearableMode(GameMode mode){return mode==GameMode.SURVIVAL||mode==GameMode.CREATIVE||mode==GameMode.ADVENTURE;}

    private Object safeBoundary(Player p,boolean includeDurableSnapshot){
        try{
            if(!Bukkit.isPrimaryThread()||!p.isOnline()||p.isDead()||!wearableMode(p.getGameMode())
                    ||!p.hasPermission("dogbackpacks.integration.use")||p.hasMetadata("NPC"))return null;
            return authority.prove(p,includeDurableSnapshot);
        }catch(RuntimeException|LinkageError unknown){return null;}
    }

    private static boolean legacy(Player p){
        var stack=p.getInventory().getChestplate();
        return NmsMenuData.mightBeBackpack(CraftItemStack.asNMSCopy(stack));
    }
    private static boolean matches(NmsMenuData.BagHeader h,UUID owner,UUID bag){
        return h!=null&&owner!=null&&h.instance().equals(bag);
    }
    private static NmsMenuData.BagHeader header(org.bukkit.inventory.ItemStack item){
        return NmsMenuData.projectionHeader(CraftItemStack.asNMSCopy(item));
    }
    private static boolean unique(Player p,UUID instance){
        var inv=p.getInventory();
        int n=0;
        for(var group:new org.bukkit.inventory.ItemStack[][]{
                inv.getStorageContents(),inv.getArmorContents(),inv.getExtraContents(),
                new org.bukkit.inventory.ItemStack[]{p.getItemOnCursor()}}){
            for(var item:group){
                var h=header(item);
                if(h!=null&&h.instance().equals(instance)&&++n>1)return false;
            }
        }
        return n==1;
    }

    @EventHandler(priority=EventPriority.MONITOR) public void slot(PlayerInventorySlotChangeEvent e){
        var p=e.getPlayer();var owner=p.getUniqueId();var pin=pins.get(owner);
        if(pin==null)return;
        try{
            var entered=header(e.getNewItemStack());
            if(e.getSlot()==pin.slot()){
                // Revision/content changes by menu writes or authorized pickup preserve identity.
                if(!matches(entered,owner,pin.instance()))pins.remove(owner,pin);
            }else if(entered!=null&&entered.instance().equals(pin.instance()))pins.remove(owner,pin);
        }catch(RuntimeException|LinkageError invalid){pins.remove(owner,pin);}
    }
    @EventHandler(priority=EventPriority.MONITOR) public void quit(PlayerQuitEvent e){clear(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR) public void death(PlayerDeathEvent e){clear(e.getEntity().getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR) public void respawn(PlayerRespawnEvent e){clear(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR) public void world(PlayerChangedWorldEvent e){clear(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void mode(PlayerGameModeChangeEvent e){clear(e.getPlayer().getUniqueId());}
}
