package cn.bigblackdog.backpacks.integration;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.*;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.inventory.EquipmentSlot;

final class Surface implements Listener {
  final GroundHit12 owner;
  final Map<UUID,Stroke> strokes=new HashMap<>();
  Surface(GroundHit12 hits){owner=hits;}
  static void install(GroundHit12 hits){Bukkit.getPluginManager().registerEvents(new Surface(hits),hits.host);Bukkit.getPluginManager().registerEvents(new DropView(hits),hits.host);}
  static int stage(double fraction){return Math.max(1, Math.min(10,1+(int)(10*fraction)));}
  @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
  public void press(PlayerInteractEvent e){
    if(e.getHand()==EquipmentSlot.HAND && e.getAction()==Action.LEFT_CLICK_BLOCK && e.useInteractedBlock()!=Event.Result.DENY)
      begin(e.getPlayer(),e.getClickedBlock());
  }
  @EventHandler(priority=EventPriority.MONITOR)
  public void damage(BlockDamageEvent e){
    if(e.isCancelled())stop(e.getPlayer(),e.getBlock());else begin(e.getPlayer(),e.getBlock());
  }
  void begin(Player p, Block b){
    if(b==null || p.getGameMode()!=GameMode.SURVIVAL || owner.anchors.isEmpty())return;
    var key=GroundHit12.Key.of(b);
    var target=owner.anchors.get(key);
    // Bedrock can report the support/adjacent block during the same swing.
    // Only a new, eligible backpack can replace a verified backpack attempt.
    if(target==null || !owner.bedrock.test(p) || !target.current().test(b))return;
    Stroke prior=strokes.get(p.getUniqueId());
    if(prior!=null){if(prior.target==target)return;prior.close("other registered backpack");}
    Stroke stroke=new Stroke(p,b,target);
    strokes.put(p.getUniqueId(),stroke);
    stroke.task=Bukkit.getScheduler().runTaskTimer(owner.host,stroke,1L,1L);

  }
  void stop(Player p,Block b){
    var s=strokes.get(p.getUniqueId());
    if(s!=null && (b==null||s.block.equals(b)||RaisedAnchor.same(s.supportInput,b)))s.close("event stop");
  }
  @EventHandler public void abort(BlockDamageAbortEvent e){stop(e.getPlayer(),e.getBlock());}
  @EventHandler public void quit(PlayerQuitEvent e){stop(e.getPlayer(),null);}
  @EventHandler(priority=EventPriority.LOWEST) public void finish(BlockBreakEvent e){stop(e.getPlayer(),e.getBlock());}
  @EventHandler public void change(PlayerItemHeldEvent e){stop(e.getPlayer(),null);}
  // Confirmation uses raw Bedrock input, independent of any visual projection.
  boolean held(Player p,Block b,GroundHit12.Target t,long[] proof,boolean finish){
    return BedrockGroundTintR9.send(p.getUniqueId(),"dbp-ground.stage",t.display().getUniqueId(),
        t.display().getEntityId(),finish?-4:-3,b.getX(),b.getY(),b.getZ(),proof);
  }
  final class Stroke implements Runnable {
    final Player player; final Block block; final GroundHit12.Target target; Block supportInput;
    final long[] proof=new long[3]; BukkitTask task; int ticks,last,confirmed; double progress;
    final long started=System.nanoTime(); double lastSpeed;
    Stroke(Player p,Block b,GroundHit12.Target t){player=p;block=b;target=t;}
    void paint(int step){
      var tint=BedrockGroundTintR9.ACTIVE.get(owner.host);
      var draw=tint==null?null:tint.visible.get(target.display().getUniqueId());
      if(draw!=null && draw.extra!=null && draw.nativeViewers.contains(player.getUniqueId())){
        BedrockGroundTintR9.send(player.getUniqueId(),"dbp-ground.stage",draw.extra.getUniqueId(),draw.extra.getEntityId(),step);
      }else player.sendBlockDamage(block.getLocation(),step==0?0f:(step-.5f)/10,target.display().getEntityId());
    }
    private int input(boolean finish){
      if(supportInput!=null){
        // Only this backpack's true Paper first-outline hit may qualify its own support input.
        // Once a lane earns a credit, never bridge holds or combine confirmations across targets.
        if(!RaisedAnchor.same(supportInput,RaisedAnchor.support(player,block)))return -1;
        return held(player,supportInput,target,proof,finish)?(int)proof[2]:-1;
      }
      if(!held(player,block,target,proof,finish)||proof[2]<0)return -1;
      if(finish||confirmed!=0||proof[2]!=0)return (int)proof[2];
      Block under=RaisedAnchor.support(player,block);
      if(under==null)return 0;
      if(!held(player,under,target,proof,false))return -1;
      if(proof[2]>0){
        supportInput=under;
        supportQualified();
      }
      return (int)proof[2];
    }
    private void supportQualified(){}
    public void run(){
      try{
        if(!player.isOnline() || player.getGameMode()!=GameMode.SURVIVAL || player.isDead() ||
           ++ticks>200 || !target.display().isValid() || owner.anchors.get(target.key())!=target ||
           !GroundHit12.aimed(player,target.key())) {close("lost-aim/session/target");return;}
        double speed=block.getBreakSpeed(player);lastSpeed=speed;
        if(speed<=0 || !Double.isFinite(speed) || !target.current().test(block)){close("carrier-changed/or-speed-zero");return;}
        int decision=input(false);
        if(decision<0){close("input-rejected/ended");return;}
        if(decision==0)return;
        confirmed++;
        progress+=speed;
        int step=stage(progress);
        if(step!=last){paint(step);last=step;}
        if(progress>=1 && confirmed>=4){
          if(!owner.bedrock.test(player)||owner.anchors.get(target.key())!=target||
             !target.current().test(block)||input(true)!=1){close("finish-rejected");return;}
          close("breaking");
          player.breakBlock(block);
        }
      }catch(RuntimeException ex){close("stroke error");}
    }

    void close(String why){
      if(!strokes.remove(player.getUniqueId(),this))return;
      task.cancel();
      if(last!=0 && player.isOnline() && player.getWorld()==block.getWorld())paint(0);
    }
  }
}
