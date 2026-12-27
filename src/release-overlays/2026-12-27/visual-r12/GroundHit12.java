package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.function.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.*;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.*;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;

final class GroundHit12 implements Listener {
 private static final Map<Plugin,GroundHit12> ACTIVE=new IdentityHashMap<>();
 record Key(UUID world,int x,int y,int z){
  static Key of(Block b){return new Key(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ());}
 }
 record Target(ItemDisplay display,Key key,Predicate<Block> current){}
 private final Plugin host;
 private final Map<Key,Target> anchors=new HashMap<>();
 private final Map<UUID,Target> entities=new HashMap<>();
 private final Set<Key> queued=new HashSet<>();
 private final Predicate<Player> bedrock;
 GroundHit12(Plugin h,Predicate<Player> bedrock){host=h;this.bedrock=bedrock;}
 static void bind(Plugin h,ItemDisplay original,OriginalGroundEvents56 core,OriginalGroundEvents56.PaintInfo info){
  var hit=ACTIVE.computeIfAbsent(h,k->{
   var x=new GroundHit12(k,p->BedrockGroundTintR9.send(p.getUniqueId(),"dbp-ground.preview"));
   Bukkit.getPluginManager().registerEvents(x,k);return x;
  });
  var placement=info.placement();
  hit.add(original,block->{var state=core.appearance(block);return state!=null&&placement.equals(state.placement());});
 }
 void add(ItemDisplay item,Predicate<Block> current){
  var k=Key.of(item.getLocation().getBlock());
  var t=new Target(item,k,current);var old=anchors.put(k,t);
  if(old!=null)entities.remove(old.display().getUniqueId());
  entities.put(item.getUniqueId(),t);
 }
 static boolean aimed(Player p,Key k){
  var eye=p.getEyeLocation();var world=p.getWorld();
  if(eye.getWorld()!=world||!k.world.equals(world.getUID())||!world.isChunkLoaded(k.x>>4,k.z>>4))return false;
  var range=p.getAttribute(org.bukkit.attribute.Attribute.BLOCK_INTERACTION_RANGE);
  double reach=range==null?4.5:range.getValue();
  var box=new BoundingBox(k.x+.04,k.y,k.z+.04,k.x+.96,k.y+.91,k.z+.96);
  var hit=box.rayTrace(eye.toVector(),eye.getDirection(),reach);
  if(hit==null)return false;
  var obstacle=p.rayTraceBlocks(reach,FluidCollisionMode.NEVER);
  return obstacle==null||obstacle.getHitBlock()!=null&&Key.of(obstacle.getHitBlock()).equals(k)
    ||obstacle.getHitPosition().distanceSquared(eye.toVector())>hit.getHitPosition().distanceSquared(eye.toVector())+.00001;
 }
 boolean route(Player p,Target target){
  if(target==null||!bedrock.test(p)||!p.isOnline()||p.isDead()||
    (p.getGameMode()!=GameMode.SURVIVAL&&p.getGameMode()!=GameMode.CREATIVE))return false;
  var key=target.key();
  if(!target.display().isValid()||!aimed(p,key))return false;
  Block block=p.getWorld().getBlockAt(key.x,key.y,key.z);
  if(!target.current().test(block))return false;
  if(!queued.add(key))return true;
  try{
   Bukkit.getScheduler().runTask(host,()->{
    try{
     if(!p.isOnline()||p.isDead()||!bedrock.test(p)||anchors.get(key)!=target||
        (p.getGameMode()!=GameMode.CREATIVE&&p.getGameMode()!=GameMode.SURVIVAL)||
        !target.display().isValid()||!aimed(p,key)||!target.current().test(block))return;
     // Let Paper issue the real BlockBreakEvent. The original mine listener owns the single saved drop.
     p.breakBlock(block);
    }finally{queued.remove(key);}
   });
  }catch(RuntimeException ex){queued.remove(key);throw ex;}
  return true;
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void attack(PrePlayerAttackEntityEvent e){
  var entity=e.getAttacked();var original=BedrockGroundTintR9.original(host,entity.getUniqueId());
  var target=entities.get(original==null?entity.getUniqueId():original);
  if(route(e.getPlayer(),target))e.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void damage(BlockDamageEvent e){
  if(route(e.getPlayer(),anchors.get(Key.of(e.getBlock()))))e.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.HIGHEST)
 public void click(PlayerInteractEvent e){
  if(e.getHand()!=org.bukkit.inventory.EquipmentSlot.HAND||anchors.isEmpty())return;
  if(e.getAction()==Action.LEFT_CLICK_BLOCK&&e.getClickedBlock()!=null){
   if(e.useInteractedBlock()!=Event.Result.DENY&&route(e.getPlayer(),anchors.get(Key.of(e.getClickedBlock()))))e.setCancelled(true);
  }else if(e.getAction()==Action.LEFT_CLICK_AIR&&e.useItemInHand()!=Event.Result.DENY&&bedrock.test(e.getPlayer())){
   var eye=e.getPlayer().getEyeLocation();var direction=eye.getDirection().multiply(.125);
   for(int i=0;i<48;i++){
    eye.add(direction);var t=anchors.get(new Key(eye.getWorld().getUID(),eye.getBlockX(),eye.getBlockY(),eye.getBlockZ()));
    if(t!=null&&route(e.getPlayer(),t)){e.setCancelled(true);return;}
   }
  }
 }
 @EventHandler public void removed(EntityRemoveEvent e){
  var t=entities.remove(e.getEntity().getUniqueId());if(t!=null)anchors.remove(t.key(),t);
 }
 @EventHandler public void close(PluginDisableEvent e){
  if(e.getPlugin()==host){ACTIVE.remove(host);entities.clear();anchors.clear();queued.clear();}
 }
}
