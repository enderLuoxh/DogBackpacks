package cn.bigblackdog.backpacks.unified;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.util.Identifier;
import java.util.*;
final class HandTint13 {
 static final String[] KEYS={"hand_main_tier13","hand_main_body13","hand_main_edge13","hand_off_tier13","hand_off_body13","hand_off_edge13"};
 private volatile GeyserIntEntityProperty[] props;
 record Seen(GeyserEntity entity,UUID world,int[] data){}
 private final Map<GeyserConnection,Map<UUID,Seen>> sessions=new IdentityHashMap<>();
 void define(GeyserDefineEntityPropertiesEvent e){
  var player=Identifier.of("minecraft","player");
  var out=new GeyserIntEntityProperty[KEYS.length];
  for(int i=0;i<out.length;i++) {
   boolean tier=i%3==0;
   out[i]=e.registerIntegerProperty(player,Identifier.of("dogbackpacks",KEYS[i]),tier?0:-1,tier?6:0xffffff,tier?0:-1);
  }
  props=out;
 }
 synchronized void disconnect(GeyserConnection client){sessions.remove(client);}
 static boolean valid(int[] v) {
  if(v.length!=6)return false;
  for(int i:new int[]{0,3}) {
   if(v[i]<0||v[i]>6||v[i+1]<-1||v[i+1]>0xffffff||v[i+2]<-1||v[i+2]>0xffffff)return false;
   if((v[i]==0)!=(v[i+1]==-1&&v[i+2]==-1))return false;
  }
  return true;
 }
 synchronized boolean apply(GeyserConnection client,UUID wearer,int id,UUID world,int[] data) {
  var p=props;
  if(p==null||!valid(data))return false;
  var current=sessions.get(client);
  var prior=current==null?null:current.get(wearer);
  boolean empty=data[0]==0&&data[3]==0;
  GeyserEntity entity=client.playerEntity();
  if(entity==null||!wearer.equals(entity.uuid()))entity=client.entities().byUuid(wearer);
  if(entity==null||entity.javaId()!=id||!wearer.equals(entity.uuid())) {
   if(prior!=null&&prior.entity.javaId()==id)current.remove(wearer);
   return false;
  }
  if(prior==null&&empty)return true;
  if(prior!=null&&prior.entity==entity&&prior.world.equals(world)&&Arrays.equals(prior.data,data))return true;
  var next=new Seen(entity,world,data.clone());
  Map<UUID,Seen> active=current==null?sessions.computeIfAbsent(client,k->new HashMap<>()):current;
  active.put(wearer,next);
  try{
   entity.updatePropertiesBatched(batch->{
    synchronized(this){
     if(sessions.get(client)!=active||active.get(wearer)!=next)return;
     GeyserEntity now=client.playerEntity();
     if(now==null||!wearer.equals(now.uuid()))now=client.entities().byUuid(wearer);
     if(now!=next.entity){active.remove(wearer,next);return;}
     for(int i=0;i<p.length;i++)batch.update(p[i],next.data[i]);
     if(empty)active.remove(wearer,next);
    }
   },true);
   return true;
  }catch(RuntimeException e){active.remove(wearer,next);return false;}
 }
}
