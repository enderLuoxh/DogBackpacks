package cn.bigblackdog.backpacks.unified;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.event.lifecycle.*;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.geyser.api.util.Identifier;

/** The one self-developed fixed-model actor. Never touches CE or global entity mappings. */
final class GroundTint {
 static final Identifier ID=Identifier.of("dogbackpacks","ground_r9");
 static final Identifier CARRIER=Identifier.of("minecraft","area_effect_cloud");
 private final ConcurrentHashMap<UUID,Brush> brushes=new ConcurrentHashMap<>();
 private volatile GeyserIntEntityProperty[] properties;
 private volatile CustomEntityDefinition definition;
 static final int[] STANDARD={16383998,16351261,13061821,3847130,16701501,8439583,15961002,4673362,10329495,1481884,8991416,3949738,8606770,6192150,11546150,1908001};
 static int palette(int rgb){for(int i=0;i<STANDARD.length;i++)if(STANDARD[i]==rgb)return i+1;return 0;}
 static record Brush(int nativeId,int tier,int heading,int main,int trim) {
  Brush {
   if(nativeId<0 || tier<1 || tier>6 || heading<0 || heading>7 ||
      main< -1 || main>0xffffff || trim< -1 || trim>0xffffff || (main==-1 && trim==-1)) {
    throw new IllegalArgumentException("appearance");
   }
  }
  int yaw(){return (heading % 4)*90;}
 }
 void defineActor(GeyserDefineEntitiesEvent e){
  var id=CustomEntityDefinition.of(ID);
  e.register(id);
  definition=id;
 }
 void defineProperties(GeyserDefineEntityPropertiesEvent e){
  var keys=new String[]{"ground_tier_r9","ground_heading_r9","ground_yaw_r9","ground_main_r9","ground_trim_r9","ground_main_index12","ground_trim_index12"};
  var maxima=new int[]{6,7,270,0xffffff,0xffffff,16,16};
  var p=new GeyserIntEntityProperty[keys.length];
  for(int i=0;i<p.length;i++){
   int initial=i==3||i==4?-1:0;
   p[i]=e.registerIntegerProperty(ID,Identifier.of("dogbackpacks",keys[i]),initial,maxima[i],initial);
  }
  properties=p;
 }
 boolean ready(){return definition!=null && definition.registered() && properties!=null;}
 boolean register(UUID actor,int nativeId,int[] appearance){
  if(!ready()||actor==null||appearance==null||appearance.length!=4)return false;
  Brush next;
  try {next=new Brush(nativeId,appearance[0],appearance[1],appearance[2],appearance[3]);}
  catch(IllegalArgumentException wrong){return false;}
  Brush old=brushes.putIfAbsent(actor,next);
  return old==null||old.equals(next);
 }
 boolean forget(UUID actor,int nativeId){
  var b=brushes.get(actor);
  return b!=null&&b.nativeId()==nativeId&&brushes.remove(actor,b);
 }
 boolean visible(GeyserConnection viewer,UUID actor,int nativeId){
  Brush b=brushes.get(actor);
  if(b==null||b.nativeId()!=nativeId)return false;
  var ent=viewer.entities().byUuid(actor);
  if(ent==null||nativeId!=ent.javaId()||!actor.equals(ent.uuid())||!ID.equals(ent.definition().identifier()))return false;
  var props=properties;
  if(props==null||brushes.get(actor)!=b)return false;
  ent.updatePropertiesBatched(batch->paint(batch,props,b),true);
  return true;
 }
 void spawn(ServerSpawnEntityEvent e,boolean readyForViewer){
  UUID id=e.uuid();
  var b=brushes.get(id);
  var props=properties;
  var def=definition;
  if(b==null||b.nativeId()!=e.entityId()||!e.entityType().is(CARRIER))return;
  if(!readyForViewer||def==null||props==null){ e.setCancelled(true); return; }
  if(e.isCancelled())return;
  e.definition(def);
  e.preSpawnConsumer(ent->ent.updatePropertiesBatched(batch->{
   if(!id.equals(ent.uuid())||ent.javaId()!=b.nativeId()||!ID.equals(ent.definition().identifier())
      ||brushes.get(id)!=b)return;
   paint(batch,props,b);
  },false));
 }
 static void paint(org.geysermc.geyser.api.entity.property.BatchPropertyUpdater batch,GeyserIntEntityProperty[] props,Brush b){
   batch.update(props[0],b.tier());
   batch.update(props[1],b.heading());
   batch.update(props[2],b.yaw());
   batch.update(props[3],b.main());
   batch.update(props[4],b.trim());
   batch.update(props[5],palette(b.main()));
   batch.update(props[6],palette(b.trim()));
 }
}
