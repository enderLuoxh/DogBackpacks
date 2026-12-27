package cn.bigblackdog.backpacks.integration;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import java.util.*;
import java.util.function.BiFunction;
import org.bukkit.Bukkit;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.geysermc.geyser.api.GeyserApi;

/** Fixed visual carrier only. The existing block/display remains gameplay authority, and Java never sees the extra actor. */
final class BedrockGroundTintR9 implements Listener {
 private static final Map<Plugin,BedrockGroundTintR9> ACTIVE=new IdentityHashMap<>();
 private record Colors(int tier,int heading,int body,int trim){
  int[] values(){return new int[]{tier,heading,body,trim};}
 }
 private static final class Draw {
  final ItemDisplay original;
  final Colors colors;
  AreaEffectCloud extra;
  final Set<UUID> pending=new HashSet<>();
  final Set<UUID> nativeViewers=new HashSet<>();
  Draw(ItemDisplay e,Colors c){original=e;colors=c;}
 }
 private final Plugin plugin;
 private final Map<UUID,Draw> visible=new HashMap<>();
 private final Map<UUID,Draw> proxies=new HashMap<>();
 private boolean closed;
 private BedrockGroundTintR9(Plugin p){plugin=p;}

 static void publish(Plugin host,ItemDisplay original,OriginalGroundBody56.Paint paint,long packed,OriginalGroundEvents56 core,OriginalGroundEvents56.PaintInfo info){
  if(original!=null&&info!=null)GroundHit12.bind(host,original,core,info);
  if(packed==0||original==null||paint==null)return;
  int body=(int)(packed>>>25)-1,trim=(int)(packed&0x1ffffff)-1;
  if(body < -1||body>0xffffff||trim < -1||trim>0xffffff||(body==-1&&trim==-1))return;
  int heading=paint.heading();
  if(heading<0||heading>7)return;
  int tier=switch(paint.tier()){
   case LEATHER->1;case COPPER->2;case IRON->3;case GOLD->4;case DIAMOND->5;case NETHERITE->6;
  };
  try {
   var b=ACTIVE.computeIfAbsent(host,p->{
    var n=new BedrockGroundTintR9(p);
    Bukkit.getPluginManager().registerEvents(n,p);
    return n;
   });
   b.show(original,new Colors(tier,heading,body,trim));
  }catch(RuntimeException|LinkageError ignored){
   // Visual-only extension failure must not affect gameplay, collision or the old projection.
  }
 }

 @SuppressWarnings("unchecked")
 static boolean send(UUID recipient,Object... data){
  try {
   var api=GeyserApi.api();
   if(api==null)return false;
   var e=api.extensionManager().extension("dogbackpacks");
   return e!=null&&e.isEnabled()&&e instanceof BiFunction<?,?,?> f&&
       Boolean.TRUE.equals(((BiFunction<UUID,Object[],Boolean>)f).apply(recipient,data));
  } catch(RuntimeException|LinkageError ignored){return false;}
 }

 static UUID original(Plugin host,UUID marker){
  var active=ACTIVE.get(host);if(active==null)return null;
  var draw=active.proxies.get(marker);return draw==null?null:draw.original.getUniqueId();
 }
 private void show(ItemDisplay original,Colors color){
  if(closed||!original.isValid()||visible.containsKey(original.getUniqueId()))return;
  var v=new Draw(original,color);
  visible.put(original.getUniqueId(),v);
  for(Player p:original.getTrackedBy())offer(v,p);
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
 public void track(PlayerTrackEntityEvent e){
  var v=visible.get(e.getEntity().getUniqueId());
  if(v!=null)offer(v,e.getPlayer());
 }

 private void offer(Draw v,Player p){
  UUID viewer=p.getUniqueId();
  if(closed||v.nativeViewers.contains(viewer)||!send(viewer,"dbp-ground.ready")||!v.pending.add(viewer))return;
  Bukkit.getScheduler().runTaskLater(plugin,()->tryShow(v,p,0),1);
 }
 private boolean currentlyTracked(Draw v,Player p){
  return !closed&&visible.get(v.original.getUniqueId())==v&&v.original.isValid()&&
     p.isOnline()&&p.getWorld()==v.original.getWorld()&&v.original.isTrackedBy(p);
 }
 private void tryShow(Draw v,Player p,int step){
  UUID viewer=p.getUniqueId();
  if(!currentlyTracked(v,p)||!send(viewer,"dbp-ground.ready")){discardAttempt(v,p);return;}
  if(v.extra==null||!v.extra.isValid()){
   if(!spawn(v)){discardAttempt(v,p);return;}
  }
  var marker=v.extra;
  if(step==0)p.showEntity(plugin,marker);
  if(send(viewer,"dbp-ground.visible",marker.getUniqueId(),marker.getEntityId())){
   v.pending.remove(viewer);
   v.nativeViewers.add(viewer);
   p.hideEntity(plugin,v.original);
   return;
  }
  if(step>=3){discardAttempt(v,p);return;}
  long delay=switch(step){case 0->2;case 1->8;default->20;};
  Bukkit.getScheduler().runTaskLater(plugin,()->tryShow(v,p,step+1),delay);
 }
 private void discardAttempt(Draw v,Player p){
  if(v.pending.remove(p.getUniqueId())&&v.extra!=null&&p.isOnline())p.hideEntity(plugin,v.extra);
  settleIdle(v);
 }
 private boolean spawn(Draw v){
  try{
   var marker=v.original.getWorld().spawn(v.original.getLocation(),AreaEffectCloud.class,a->{
    a.setVisibleByDefault(false);
    a.setPersistent(false);
    a.setGravity(false);
    a.setSilent(true);
    a.setInvulnerable(true);
    a.setWaitTime(0);
    a.setDuration(Integer.MAX_VALUE-100);
    a.setRadius(0.5f);
    a.setRadiusPerTick(0);
    a.setDurationOnUse(0);
    a.setRadiusOnUse(0);
    a.clearCustomEffects();  // Fresh cloud: no base potion or effects, no collision, no name.
   });
   if(!marker.isValid()||marker.getBasePotionType()!=null||
        !send(marker.getUniqueId(),"dbp-ground.register",marker.getEntityId(),v.colors.values())){
    marker.remove();
    return false;
   }
   v.extra=marker;
   proxies.put(marker.getUniqueId(),v);
   return true;
  }catch(RuntimeException|LinkageError absent){return false;}
 }
 private void settleIdle(Draw v){
  if(v.pending.isEmpty()&&v.nativeViewers.isEmpty())removeProxy(v);
 }
 private void removeProxy(Draw v){
  var e=v.extra;
  if(e==null)return;
  v.extra=null;
  proxies.remove(e.getUniqueId());
  send(e.getUniqueId(),"dbp-ground.forget",e.getEntityId());
  if(e.isValid())e.remove();
 }
 @EventHandler(priority=EventPriority.MONITOR)
 public void removed(EntityRemoveEvent event){
  var e=event.getEntity();
  var v=visible.remove(e.getUniqueId());
  if(v!=null){removeProxy(v);return;}
  v=proxies.remove(e.getUniqueId());
  if(v==null)return;
  send(e.getUniqueId(),"dbp-ground.forget",e.getEntityId());
  v.extra=null;
  restore(v);
 }
 private void restore(Draw v){
  if(v.original.isValid()){
   for(UUID viewer:v.nativeViewers){
    var p=Bukkit.getPlayer(viewer);
    if(p!=null&&p.isOnline())p.showEntity(plugin,v.original);
   }
  }
  v.nativeViewers.clear();
 }
 @EventHandler(priority=EventPriority.MONITOR)
 public void quit(PlayerQuitEvent event){
  UUID viewer=event.getPlayer().getUniqueId();
  for(var v:visible.values()){
   if(v.pending.remove(viewer)|v.nativeViewers.remove(viewer))settleIdle(v);
  }
 }
 @EventHandler(priority=EventPriority.MONITOR)
 public void disable(PluginDisableEvent event){
  if(event.getPlugin()!=plugin)return;
  closed=true;
  for(var v:List.copyOf(visible.values())){
   restore(v);
   removeProxy(v);
  }
  visible.clear();
  ACTIVE.remove(plugin);
 }
}
