package cn.bigblackdog.backpacks.integration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.ExplosionResult;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.scheduler.BukkitTask;

/** Narrow, directly player-attributed supporting-block blast.
 * Everything except authorization/view of the chosen block is native ordinary supportBreak. */
final class SupportBlast157 {
    private static final int MAX_PREPARATIONS=4;
    private record Key(UUID world,int x,int y,int z) {
        static Key of(Block b){return new Key(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ());}
    }
    private static boolean contains(EntityExplodeEvent e,Key key) {
        for (var block:e.blockList()) if (key.equals(Key.of(block))) return true;
        return false;
    }
    private static boolean allowsDrops(EntityExplodeEvent e) {
        var r=e.getExplosionResult();
        return (r==ExplosionResult.DESTROY||r==ExplosionResult.DESTROY_WITH_DECAY)
            && Float.isFinite(e.getYield())&&e.getYield()>0;
    }
    private static final class View extends BlockBreakEvent {
        private final EntityExplodeEvent explosion;
        private final Key support;
        private boolean rejected;
        private boolean staged;
        View(EntityExplodeEvent explosion,Block support,Player actor) {
            super(support,actor);
            this.explosion=explosion;this.support=Key.of(support);
        }
        @Override public boolean isCancelled() {
            return rejected||explosion.isCancelled()||!contains(explosion,support);
        }
        @Override public void setCancelled(boolean cancel) {if(cancel)rejected=true;}
        @Override public boolean isDropItems() {return allowsDrops(explosion);}
        @Override public void setDropItems(boolean drop) {if(!drop)rejected=true;}
        @Override public HandlerList getHandlers(){throw new UnsupportedOperationException("Internal ground support view");}
        @Override public boolean callEvent(){throw new UnsupportedOperationException("Internal ground support view");}
    }
    static void noteStaged(BlockBreakEvent event,BukkitTask next,SupportDrop63 wal,SupportDrop63.Row row,
                           Set<OriginalGroundBody56.Site> held,byte[] anchored) {
        if(!(event instanceof View view)||next==null||wal==null||row==null||
           row.phase()!=SupportDrop63.Phase.STAGED||!held.contains(row.key().site())||
           !view.getPlayer().getUniqueId().equals(row.actor())||!Arrays.equals(row.raw(),anchored)||
           wal.match(row.key().site(),anchored)!=row) return;
        view.staged=true;
    }
    static void handle(EntityExplodeEvent e,Predicate<Block> protects,Predicate<Block> stored,
                       Consumer<BlockBreakEvent> supportBreak) {
        var allowed=new HashSet<Key>();
        var guarded=new HashSet<Key>();
        var attempted=new HashSet<Key>();
        var snapshot=List.copyOf(e.blockList());
        for(var b:snapshot) {
            var key=Key.of(b);
            if(protects.test(b))guarded.add(key);
        }
        if(!e.isCancelled()&&allowsDrops(e)&&e.getEntity() instanceof TNTPrimed tnt &&
           tnt.getSource() instanceof Player actor && actor.isOnline()&&!actor.isDead() &&
           e.getLocation().getWorld()==actor.getWorld()&&tnt.getWorld()==actor.getWorld()) {
            int prepared=0;
            for (var support:snapshot) {
                if(prepared>=MAX_PREPARATIONS||e.isCancelled())break;
                var key=Key.of(support);
                if(support.getWorld()!=actor.getWorld()||!guarded.contains(key)||attempted.contains(key)||stored.test(support))continue;
                var carrier=support.getRelative(BlockFace.UP);
                // A listed carrier is never released to native loot; one support transaction covers both hits.
                if(!stored.test(carrier))continue;
                prepared++; if(!contains(e,key))continue;
                guarded.add(Key.of(carrier)); attempted.add(key);
                var view=new View(e,support,actor);
                try { supportBreak.accept(view); }
                catch(RuntimeException|LinkageError unknown) {view.setCancelled(true);}
                if(view.staged&&!view.isCancelled()&&view.isDropItems())allowed.add(key);
            }
        }
        // A deny only removes this protected coordinate; it never cancels unrelated native blast effects.
        e.blockList().removeIf(b->{ var key=Key.of(b); return !allowed.contains(key)&&(guarded.contains(key)||protects.test(b)); });
    }
}
