package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import java.util.function.BiFunction;
import org.bukkit.entity.Player;
import org.geysermc.geyser.api.GeyserApi;

/** Own Paper projection is the authoritative source, including eligibility and audience. */
final class OfficialBedrockProjection {
 private record Audience(int entity,Set<UUID> viewers){}
 private static final Map<UUID,Audience> prior=new HashMap<>();
 private static final int[] CLEAR={0,0,-1,-1};
 private OfficialBedrockProjection(){}
 static boolean isJava(Player player){
  try {var api=GeyserApi.api();return api==null||api.connectionByUuid(player.getUniqueId())==null;}
  catch(RuntimeException|LinkageError absent){return true;}
 }
 @SuppressWarnings("unchecked") private static BiFunction<UUID,Object[],Boolean> sink(){
  try{
   var api=GeyserApi.api();
   if(api==null)return null;
   var extension=api.extensionManager().extension("dogbackpacks");
   return extension instanceof BiFunction<?,?,?> fn&&extension.isEnabled()?(BiFunction<UUID,Object[],Boolean>)fn:null;
  }catch(RuntimeException|LinkageError absent){return null;}
 }
 static java.util.function.Predicate<Player> javaViewer(){return OfficialBedrockProjection::isJava;}
 static void reconcile(Player player,NmsMenuData.BagHeader header,Set<UUID> viewers){
  var wearer=player.getUniqueId();
  var consumer=sink();if(consumer==null){prior.remove(wearer);return;}
  var old=prior.get(wearer);
  int id=player.getEntityId();
  if(old!=null)for(var viewer:old.viewers())if(old.entity()!=id||!viewers.contains(viewer))send(consumer,viewer,wearer,old.entity(),CLEAR);
  boolean fused=ArmorFusion.isFused(WearSwap.live(player).get(WearSwap.CHEST));
  int tier=switch(header.profile().tier()){case LEATHER->1;case COPPER->2;case IRON->3;case GOLD->4;case DIAMOND->5;case NETHERITE->6;};
  var tint=header.tint();
  int[] data={fused?2:1,tier,tint.main(),tint.trim()};
  Set<UUID> nativeView=new HashSet<>();
  for(var i=viewers.iterator();i.hasNext();){
   var viewer=i.next();
   if(send(consumer,viewer,wearer,id,data)){
    nativeView.add(viewer);
    i.remove();
   }
  }
  if(nativeView.isEmpty())prior.remove(wearer);
  else prior.put(wearer,new Audience(id,Set.copyOf(nativeView)));
 }
 private static boolean send(BiFunction<UUID,Object[],Boolean> fn,UUID viewer,UUID wearer,int id,int[] state){
  try{return Boolean.TRUE.equals(fn.apply(viewer,new Object[]{wearer,id,state}));}
  catch(RuntimeException|LinkageError bad){return false;}
 }
 static void clear(UUID wearer){
  var old=prior.remove(wearer);if(old==null)return;
  var consumer=sink();if(consumer!=null)for(var viewer:old.viewers())send(consumer,viewer,wearer,old.entity(),CLEAR);
 }
 static void clearAll(){
  for(var wearer:List.copyOf(prior.keySet()))clear(wearer);
 }
}
