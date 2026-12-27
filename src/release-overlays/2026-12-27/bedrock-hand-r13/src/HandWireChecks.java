package cn.bigblackdog.backpacks.unified;
import java.util.*;
import java.lang.reflect.*;
import java.util.function.*;
import org.geysermc.api.Geyser;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.entity.EntityData;
import org.geysermc.geyser.api.entity.property.*;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.entity.type.player.GeyserPlayerEntity;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.util.Identifier;

public final class HandWireChecks {
 static int assertions;
 static void ck(boolean b,String label){if(!b)throw new AssertionError(label);assertions++;}
 @SuppressWarnings("unchecked") static <T>T proxy(Class<T> type,BiFunction<String,Object[],Object> f) {
  return (T)Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},(self,m,p)->switch(m.getName()){
   case "hashCode"->System.identityHashCode(self);case "equals"->self==p[0];case "toString"->type.getSimpleName();
   default->f.apply(m.getName(),p==null?new Object[0]:p);
  });
 }
 static final UUID W=UUID.randomUUID(), OTHER=UUID.randomUUID(), WORLD=UUID.randomUUID(), TELEPORT=UUID.randomUUID();
 static final int[] FIRST={6,0x123456,0x8010fa,6,0x0a34e7,0x96211a}, SWAP={6,0x0a34e7,0x96211a,6,0x123456,0x8010fa};
 static final int[] CLEAR={0,-1,-1,0,-1,-1}, MAIN={6,0x123456,0x8010fa,0,-1,-1}, TRIM={0,-1,-1,2,-1,0xffffff};
 static final class Actor{
  final UUID uuid;
  final GeyserPlayerEntity entity;
  final Queue<Consumer<BatchPropertyUpdater>> pending=new ArrayDeque<>();
  final List<Integer> bits=new ArrayList<>();
  Actor(UUID who,int id){
   uuid=who;
   entity=proxy(GeyserPlayerEntity.class,(m,p)->switch(m){
    case "javaId"->id;case "uuid"->who;
    case "updatePropertiesBatched"->{push(p[0]);yield null;}
    default->throw new AssertionError(m);
   });
  }
  @SuppressWarnings("unchecked") void push(Object o){pending.add((Consumer<BatchPropertyUpdater>)o);}
  void drain(){
   while(!pending.isEmpty())pending.remove().accept(new BatchPropertyUpdater(){
    public <T>void update(GeyserEntityProperty<T> p,T v){bits.add((Integer)v);}
   });
  }
  void exact(int[] expected,String label){drain();ck(bits.equals(Arrays.stream(expected).boxed().toList()),label+": "+bits);bits.clear();}
 }
 static class Audience{
  Actor self,seen;
  final GeyserConnection session;
  Audience(Actor self,Actor seen){
   this.self=self;this.seen=seen;
   var entities=proxy(EntityData.class,(m,p)->m.equals("byUuid")&&this.seen!=null&&p[0].equals(this.seen.uuid)?this.seen.entity:null);
   session=proxy(GeyserConnection.class,(m,p)->switch(m){case "playerEntity"->this.self.entity;case "entities"->entities;default->null;});
  }
 }
 public static void main(String[] a){
  Geyser.set(proxy(GeyserApi.class,(m,p)->{
   if(!m.equals("provider")||p[0]!=Identifier.class)throw new AssertionError(m);
   var args=(Object[])p[1];
   return proxy(Identifier.class,(n,q)->n.equals("namespace")?args[0]:args[1]);
  }));
  var h=new HandTint13();var keys=new ArrayList<String>();
  h.define(proxy(GeyserDefineEntityPropertiesEvent.class,(m,p)->{
   ck(m.equals("registerIntegerProperty"),m);
   var id=(Identifier)p[1];
   int i=keys.size(); keys.add(id.path());
   ck(((Identifier)p[0]).path().equals("player")&&id.namespace().equals("dogbackpacks"),"property owner");
   ck(Objects.equals(p[2],i%3==0?0:-1)&&Objects.equals(p[3],i%3==0?6:0xffffff),"RGB at full precision");
   return proxy(GeyserIntEntityProperty.class,(n,q)->n.equals("identifier")?id:null);
  }));
  ck(keys.equals(List.of(HandTint13.KEYS)),keys.toString());
  Actor own=new Actor(W,7), remote=new Actor(W,7);
  var carrier=new Audience(own,null); var spectator=new Audience(new Actor(OTHER,47),remote);
  ck(h.apply(carrier.session,W,7,WORLD,FIRST),"self");
  ck(h.apply(spectator.session,W,7,WORLD,FIRST),"spectator");
  own.exact(FIRST,"local distinct two same-tier dyes");remote.exact(FIRST,"remote distinct same-tier dyes");
  ck(h.apply(carrier.session,W,7,WORLD,FIRST),"unchanged");own.exact(new int[0],"no duplicate property packet");
  ck(h.apply(carrier.session,W,7,WORLD,SWAP),"swap");
  ck(h.apply(carrier.session,W,7,WORLD,MAIN),"drop");own.exact(MAIN,"latest queue beats stale swap");
  ck(h.apply(carrier.session,W,7,WORLD,CLEAR),"all gone");own.exact(CLEAR,"cleared");
  ck(h.apply(carrier.session,W,7,WORLD,TRIM),"trim only returned");own.exact(TRIM,"exact trim-only reappearance");
  ck(!h.apply(carrier.session,W,99,WORLD,FIRST),"stale entity id rejected");own.exact(new int[0],"wrong entity did not receive color");
  ck(h.apply(carrier.session,W,7,TELEPORT,TRIM),"teleport retains exact state");own.exact(TRIM,"same actor re-sent across world");
  ck(h.apply(spectator.session,W,7,WORLD,TRIM),"queue for old track");
  Actor retrack=new Actor(W,7);spectator.seen=retrack;
  ck(h.apply(spectator.session,W,7,WORLD,TRIM),"new actor same uuid/id");remote.exact(new int[0],"old actor cannot repaint after retrack");
  retrack.exact(TRIM,"new actor immediately receives current exact color");
  ck(h.apply(carrier.session,W,7,WORLD,FIRST),"queued before disconnect");
  h.disconnect(carrier.session);own.exact(new int[0],"disconnected session cannot paint");
  Actor respawn=new Actor(W,8);carrier.self=respawn;
  ck(h.apply(carrier.session,W,8,WORLD,FIRST),"rejoin and new self id");respawn.exact(FIRST,"new self receives independent channels");
  ck(!HandTint13.valid(new int[]{1,-1,-1,0,-1,-1}),"invalid missing tint");
  ck(!HandTint13.valid(new int[]{0,1,-1,0,-1,-1}),"invalid empty slot tint");
  System.out.println("PASS "+assertions+" public API property lifecycle and exact independent held channels; mock transport, not client render");
 }
}
