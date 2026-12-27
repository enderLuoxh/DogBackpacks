package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import java.util.function.BiFunction;
import net.minecraft.world.item.ItemStack;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.geysermc.geyser.api.GeyserApi;

/** Appearance only: samples server-owned mainhand/offhand independently on the existing two-tick visual pulse. */
final class BedrockHandColor13 {
 record Hand(int tier,int main,int trim) {}
 private static final Hand EMPTY=new Hand(0,-1,-1);
 private static final int[] CLEAR={0,-1,-1,0,-1,-1};
 record Ward(int entity,UUID world,Set<UUID> viewers) {}
 private static final Map<UUID,Ward> previous=new HashMap<>();
 private BedrockHandColor13(){}
 static Hand sample(ItemStack stack) {
  if(stack.isEmpty()||ArmorFusion.isFused(stack))return EMPTY;
  var view=NmsMenuData.projectionHeader(stack);
  if(view==null)return EMPTY;
  var tint=view.tint();
  if(tint.main()<0&&tint.trim()<0)return EMPTY;
  int tier=switch(view.profile().tier()){
   case LEATHER->1;case COPPER->2;case IRON->3;case GOLD->4;case DIAMOND->5;case NETHERITE->6;
  };
  return new Hand(tier,tint.main(),tint.trim());
 }
 static int[] slots(Hand main,Hand off){return new int[]{main.tier,main.main,main.trim,off.tier,off.main,off.trim};}
 @SuppressWarnings("unchecked") static void pulse(Collection<? extends Player> players) {
  try {
   var api=GeyserApi.api();
   if(api==null){previous.clear();return;}
   var ext=api.extensionManager().extension("dogbackpacks");
   if(!(ext instanceof BiFunction<?,?,?> fn)||!ext.isEnabled()){previous.clear();return;}
   var sink=(BiFunction<UUID,Object[],Boolean>)fn;
   Set<UUID> consumers=new HashSet<>();
   for(Player p:players)if(api.connectionByUuid(p.getUniqueId())!=null)consumers.add(p.getUniqueId());
   if(consumers.isEmpty()){previous.clear();return;}
   Set<UUID> active=new HashSet<>();
   for(Player p:players) {
    UUID wearer=p.getUniqueId();
    active.add(wearer);
    Ward old=previous.get(wearer);
    var live=((CraftPlayer)p).getHandle();
    Hand main=p.isDead()?EMPTY:sample(live.getMainHandItem());
    Hand off=p.isDead()?EMPTY:sample(live.getOffhandItem());
    int id=p.getEntityId(); UUID world=p.getWorld().getUID();
    Set<UUID> viewers=new HashSet<>();
    if(main.tier!=0||off.tier!=0) {
     if(consumers.contains(wearer))viewers.add(wearer);
     for(Player viewer:p.getTrackedBy())if(consumers.contains(viewer.getUniqueId())&&viewer.getWorld()==p.getWorld())viewers.add(viewer.getUniqueId());
    }
    if(old!=null)for(UUID viewer:old.viewers)if(consumers.contains(viewer)&&(id!=old.entity||!world.equals(old.world)||!viewers.contains(viewer)))send(sink,viewer,wearer,old.entity,old.world,CLEAR);
    if(viewers.isEmpty())previous.remove(wearer);
    else {
     int[] state=slots(main,off);
     for(UUID viewer:viewers)send(sink,viewer,wearer,id,world,state);
     previous.put(wearer,new Ward(id,world,viewers));
    }
   }
   for (var i=previous.entrySet().iterator();i.hasNext();) {
    var entry=i.next();
    if(active.contains(entry.getKey()))continue;
    Ward old=entry.getValue();
    for(UUID viewer:old.viewers)if(consumers.contains(viewer))send(sink,viewer,entry.getKey(),old.entity,old.world,CLEAR);
    i.remove();
   }
  } catch(RuntimeException|LinkageError ignored) {
   // Visual sync must not interrupt the existing inventory/wear pulse.
  }
 }
 static void clear(){previous.clear();}
 private static void send(BiFunction<UUID,Object[],Boolean> sink,UUID viewer,UUID wearer,int id,UUID world,int[] data){
   sink.apply(viewer,new Object[]{"dbp-hand13",wearer,id,world,data});
 }
}
