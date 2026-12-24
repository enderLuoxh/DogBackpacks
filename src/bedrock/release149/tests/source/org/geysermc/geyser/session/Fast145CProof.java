package org.geysermc.geyser.session;

import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.entity.*;
import org.cloudburstmc.protocol.bedrock.packet.*;
import org.geysermc.api.util.BedrockPlatform;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.event.connection.ConnectionEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.network.*;
import org.geysermc.geyser.api.pack.*;
import org.geysermc.geyser.api.pack.option.PriorityOption;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.entity.BedrockEntityDefinition;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.entity.properties.GeyserEntityProperties;
import org.geysermc.geyser.entity.properties.type.*;
import org.geysermc.geyser.event.type.SessionLoadResourcePacksEventImpl;
import org.geysermc.geyser.impl.IdentifierImpl;
import org.geysermc.geyser.inventory.*;
import org.geysermc.geyser.platform.spigot.shaded.net.kyori.adventure.key.Key;
import org.geysermc.geyser.session.cache.EntityCache;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EquipmentSlot;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.*;

public final class Fast145CProof {

 public static int mobilePackets(GeyserSession s,java.util.function.Consumer<UpstreamSession> setTransport,int tier)throws Exception{
   final int previous=checks;
   org.geysermc.geyser.registry.populator.DataComponentRegistryPopulator.load(org.geysermc.geyser.GeyserResources.DEFAULT);
   T=prop("native_worn140",0,6,0);B=prop("main_rgb140",-1,0xffffff,-1);R=prop("trim_rgb140",-1,0xffffff,-1);
   var sink=new Sink();setTransport.accept(sink);
   var inv=blank(PlayerInventory.class);var slots=new GeyserItemStack[46];Arrays.fill(slots,GeyserItemStack.EMPTY);
   field(inv,Inventory.class,"items",slots);field(inv,Inventory.class,"size",slots.length);field(s,GeyserSession.class,"playerInventoryHolder",new InventoryHolder<PlayerInventory>(s,inv,null));
   var player=blank(SessionPlayerEntity.class);
   field(player,Entity.class,"session",s);field(player,Entity.class,"valid",true);
   field(player,Entity.class,"uuid",s.javaUuid());field(player,Entity.class,"geyserId",SELF);
   var props=new GeyserEntityProperties();add(props,T);add(props,B);add(props,R);
   field(player,Entity.class,"bedrockDefinition",def(IdentifierImpl.of("minecraft","player"),props));
   field(s,GeyserSession.class,"playerEntity",player);field(s,GeyserSession.class,"entityCache",new EntityCache(s));
   var actor=carrier(s,ce(),UUID.randomUUID(),SEQ,player,true);var f=WearNative138.fields(actor);
   long mark=WearIdentity114.mark(s.javaUuid(),actor.uuid(),UUID.randomUUID());ok(mark>0,"test own carrier identity");
   int body=0x00eeff, trim=0xffff00;
   GeyserItemStack stock=stack(tier,body,trim,false);slots[6]=stock;
   spawn(s,actor,f,tier);
   WearNative138.integratedAppearance(s,tier);ok(sink.fifo.size()==1,"no legacy suppression before RGB channels");
   ok(!WearNative138.fastChannels(s,T,B,R,stock,tier,body,0),"wrong trim value denies mask");
   ok(WearNative138.fastChannels(s,T,B,R,stock,tier,body,trim),"legitimate tier/body/trim queued");
   WearNative138.integratedAppearance(s,tier);
   ok(sink.fifo.size()==3&&sink.immediate.isEmpty(),"appearance before same-carrier mask in FIFO");
   rgb(sink.fifo.get(1),tier,body,trim);style(sink.fifo.get(2),f,12,true);
   slots[6]=stack(tier,body,trim,true);
   ok(!WearNative138.fastChannels(s,T,B,R,slots[6],tier,body,trim),"ordinary cannot write fused equipment");
   WearNative138.integratedAppearance(s,0);
   ok(WearNative138.fastChannels(s,T,B,R,null,0,-1,-1),"clear native ordinary channels and restore projection");
   ok(sink.fifo.size()==5,"unmount restores same actor and queue");
   style(sink.fifo.get(3),f,8,true);rgb(sink.fifo.get(4),0,-1,-1);
   WearIdentity114.unmark(s.javaUuid(),actor.uuid(),mark);
   return checks-previous;
 }



 static final String GOOD=("1234" + "000000" + "123456");
 static final long SEQ=101L, SELF=11L;
 static int checks;
 static NbtMap bag(int tier,int body,int trim){return NbtMap.builder().putCompound("dogbackpacks_basic",NbtMap.builder().putString("tier",WearNative138.TIERS[tier]).putInt("dye_main",body).putInt("dye_trim",trim).build()).build();}
 static void ok(boolean b,String m){if(!b)throw new AssertionError("check "+checks+" : "+m);checks++;}
 static <T> T blank(Class<T> c)throws Exception{
   var ctor=sun.reflect.ReflectionFactory.getReflectionFactory().newConstructorForSerialization(c,Object.class.getDeclaredConstructor());
   return c.cast(ctor.newInstance());
 }
 static void field(Object o,Class<?> c,String field,Object v)throws Exception{var f=c.getDeclaredField(field);f.setAccessible(true);f.set(o,v);}
 static class Sink extends UpstreamSession{
   final List<BedrockPacket> fifo=new ArrayList<>(),immediate=new ArrayList<>();
   boolean closed;
   Sink(){super(null);}
   public boolean isClosed(){return closed;}
   public void sendPacket(BedrockPacket p){fifo.add(p);}
   public void sendPacketImmediately(BedrockPacket p){immediate.add(p);}
 }
 static class Session extends GeyserSession {
   String account;
   BedrockPlatform os;
   PlayerInventory inv;
   GeyserItemStack[] slots;
   Session(){super(null,null,null);throw new AssertionError("no real network");}
   public boolean isClosed(){return false;}
   public boolean isLoggedIn(){return true;}
   public String xuid(){return account;}
   public UUID javaUuid(){return new UUID(0,Long.parseLong(account));}
   public BedrockPlatform platform(){return os;}
   public int protocolVersion(){return 2259;}
   public boolean isSpawned(){return true;}
   public PlayerInventory getPlayerInventory(){return inv;}
   public RemoteServer remoteServer(){return (RemoteServer)Proxy.newProxyInstance(RemoteServer.class.getClassLoader(),new Class[]{RemoteServer.class},(o,m,a)->m.getName().equals("authType")?AuthType.FLOODGATE:null);}
   public io.netty.channel.EventLoop getTickEventLoop(){var t=io.netty.channel.EventLoop.class;return (io.netty.channel.EventLoop)Proxy.newProxyInstance(t.getClassLoader(),new Class[]{t},(o,m,a)->m.getName().equals("inEventLoop")?true:null);}
 }
 static IntProperty T,B,R;
 static IntProperty prop(String n,int min,int max,int d){return new IntProperty(IdentifierImpl.of("dogbackpacks",n),max,min,d);}
 static <V> void add(GeyserEntityProperties p,PropertyType<V,?> s){p.add(s.identifier().toString(),s);}
 static BedrockEntityDefinition def(Identifier id,GeyserEntityProperties props)throws Exception{
   var c=BedrockEntityDefinition.class.getDeclaredConstructor(Identifier.class,GeyserEntityProperties.class);c.setAccessible(true);return c.newInstance(id,props);
 }
 @SuppressWarnings({"unchecked","rawtypes"})
 static BedrockEntityDefinition ce()throws Exception {
   var id=IdentifierImpl.of("ce","item_display");var props=new GeyserEntityProperties();
   var cls=Class.forName("net.momirealms.craftengine.bedrock.geyser.entity.display.ModelDisplayProperties");
   var c=cls.getDeclaredConstructor(Identifier.class);c.setAccessible(true);var ce=c.newInstance(id);
   var ev=(GeyserDefineEntityPropertiesEvent)Proxy.newProxyInstance(Fast145CProof.class.getClassLoader(),new Class[]{GeyserDefineEntityPropertiesEvent.class},(o,m,a)->{
      ok(a[0].equals(id),"native installed CE target");
      var n=(Identifier)a[1];var q=switch(m.getName()){
        case "registerIntegerProperty" -> new IntProperty(n,(int)a[3],(int)a[2],(Integer)a[4]);
        case "registerFloatProperty" -> new FloatProperty(n,(float)a[3],(float)a[2],(Float)a[4]);
        case "registerBooleanProperty" -> new BooleanProperty(n,(Boolean)a[2]);
        case "registerEnumProperty" -> new EnumProperty(n,(Class)a[2],(Enum)a[3]);
        default -> throw new AssertionError(m.getName());
      }; add(props,q);return q;
   });
   var m=cls.getDeclaredMethod("register",GeyserDefineEntityPropertiesEvent.class);m.setAccessible(true);m.invoke(ce,ev);
   ok(props.getProperties().size()==32,"installed CE exact 32-field schema");return def(id,props);
 }
 static Session session(String account,BedrockPlatform os)throws Exception{
   var s=blank(Session.class);s.account=account;s.os=os;
   field(s,GeyserSession.class,"upstream",new Sink());
   s.inv=blank(PlayerInventory.class);s.slots=new GeyserItemStack[46];Arrays.fill(s.slots,GeyserItemStack.EMPTY);field(s.inv,Inventory.class,"items",s.slots);field(s.inv,Inventory.class,"size",s.slots.length);
   var player=blank(SessionPlayerEntity.class);
   field(player,Entity.class,"session",s);field(player,Entity.class,"valid",true);field(player,Entity.class,"uuid",s.javaUuid());field(player,Entity.class,"geyserId",SELF);
   var props=new GeyserEntityProperties();add(props,T);add(props,B);add(props,R);
   field(player,Entity.class,"bedrockDefinition",def(IdentifierImpl.of("minecraft","player"),props));
   field(s,GeyserSession.class,"playerEntity",player);field(s,GeyserSession.class,"entityCache",new EntityCache(s));
   return s;
 }
 static Entity carrier(GeyserSession s,BedrockEntityDefinition ce,UUID id,long rt,Entity vehicle,boolean riding)throws Exception{
   var a=(Entity)blank(Class.forName(WearNativeSeat134.TYPE));
   field(a,Entity.class,"session",s);field(a,Entity.class,"bedrockDefinition",ce);field(a,Entity.class,"uuid",id);
   field(a,Entity.class,"geyserId",rt);field(a,Entity.class,"vehicle",vehicle);
   var flags=new EnumMap<EntityFlag,Boolean>(EntityFlag.class);flags.put(EntityFlag.RIDING,riding);field(a,Entity.class,"flags",flags);
   s.getEntityCache().getEntitiesUnsafe().put(rt,a);
   return a;
 }
 static GeyserItemStack stack(int tier,int body,int trim,boolean fused)throws Exception{
   var d=new DataComponents(new HashMap<>());var tag=bag(tier,body,trim);
   if(fused)tag=tag.toBuilder().putCompound("dogbackpacks:armor_fusion_v1",NbtMap.EMPTY).build();
   d.put(DataComponentTypes.ITEM_MODEL,Key.key("dogbackpacks:backpack/"+WearNative138.TIERS[tier].toLowerCase(Locale.ROOT)));
   d.put(DataComponentTypes.CUSTOM_DATA,tag);
   d.put(DataComponentTypes.EQUIPPABLE,new Equippable(EquipmentSlot.CHESTPLATE,null,null,null,null,false,false,false,false,false,null));
   return GeyserItemStack.of(null,123,1,d);
 }
 static void ack(Session s,ResourcePack r8,ResourcePack r10,ResourcePack r15,ResourcePackClientResponsePacket.Status status)throws Exception{
   var e=blank(SessionLoadResourcePacksEventImpl.class);field(e,ConnectionEvent.class,"connection",s);
   field(e,SessionLoadResourcePacksEventImpl.class,"session",s);
   for(String f:List.of("packs","sessionPackOptionOverrides"))field(e,SessionLoadResourcePacksEventImpl.class,f,new LinkedHashMap<>());
   e.register(r8,PriorityOption.HIGH);e.register(r10,PriorityOption.priority(90));if(r15!=null)e.register(r15,PriorityOption.HIGHEST);
   var p=new ResourcePackClientResponsePacket();p.setStatus(status);WearNative138.completion(s,true,true,p,e);
 }
 static void spawn(GeyserSession s,Entity a,WearNative138.Fields f,int tier){
   var p=new AddEntityPacket();p.setRuntimeEntityId(a.geyserId());
   p.getProperties().getIntProperties().add(new IntEntityProperty(f.shape(),1320+2*(tier-1)));
   p.getProperties().getIntProperties().add(new IntEntityProperty(f.style(),8));
   p.getProperties().getFloatProperties().add(new FloatEntityProperty(f.w(),-1));
   WearNative138.observe(s,p);
   ok(p.getProperties().getIntProperties().get(1).getValue()==8,"never hide initial actor spawn");
   s.getUpstream().sendPacket(p);
 }
 static SetEntityDataPacket meta(Session s,Entity a,WearNative138.Fields f,int tier,boolean riding){
   var p=new SetEntityDataPacket();p.setRuntimeEntityId(a.geyserId());
   p.getMetadata().setFlag(EntityFlag.RIDING,riding);
   p.getProperties().getIntProperties().add(new IntEntityProperty(f.shape(),1320+2*(tier-1)));
   p.getProperties().getIntProperties().add(new IntEntityProperty(f.style(),8));
   WearNative138.observe(s,p);s.getUpstream().sendPacket(p);
   return p;
 }
 static void style(BedrockPacket p,WearNative138.Fields f,int required,boolean only)throws Exception{
   var q=WearSeat134Proof.wire((SetEntityDataPacket)p,2259);var x=q.getProperties().getIntProperties();
   ok(x.stream().filter(i->i.getIndex()==f.style()).count()==1,"one style field");
   ok(x.stream().anyMatch(i->i.getIndex()==f.style()&&i.getValue()==required),"native decoded exact style "+required);
   if(only)ok(x.size()==1&&q.getMetadata().isEmpty(),"mask/restoration change style only");
 }
 static void rgb(BedrockPacket p,int tier,int body,int trim)throws Exception{
   var q=WearSeat134Proof.wire((SetEntityDataPacket)p,2259);
   ok(q.getRuntimeEntityId()==SELF&&q.getMetadata().isEmpty()&&q.getProperties().getFloatProperties().isEmpty(),"only self and int visual values");
   ok(q.getProperties().getIntProperties().equals(List.of(new IntEntityProperty(0,tier),new IntEntityProperty(1,body),new IntEntityProperty(2,trim))),"three exact ordered channels");
 }
 static void bootstrapQuietLogger()throws Exception{
   var impl=org.geysermc.geyser.GeyserImpl.getInstance();
   var f=org.geysermc.geyser.GeyserImpl.class.getDeclaredField("bootstrap");f.setAccessible(true);
   Object old=f.get(impl);var bt=org.geysermc.geyser.GeyserBootstrap.class;var lc=org.geysermc.geyser.GeyserLogger.class;
   Object logger=Proxy.newProxyInstance(lc.getClassLoader(),new Class[]{lc},(o,m,a)->m.getReturnType()==boolean.class?false:null);
   f.set(impl,Proxy.newProxyInstance(bt.getClassLoader(),new Class[]{bt},(o,m,a)->m.getName().equals("getGeyserLogger")?logger:m.invoke(old,a)));
 }
 public static void main(String... a)throws Exception{
   cn.bigblackdog.backpacks.proof.Single145BProof.main(new String[]{a[0],a[1]});
   System.setProperty("dogbackpacks.wear145.shellProof","true");System.setProperty(WearNative138.SHELL_HIDE,"true");
   System.setProperty(WearNative138.FAST,"true");System.setProperty(WearNative138.XUID,GOOD);
   System.setProperty(WearIdentity114.FLAG,"true");
   bootstrapQuietLogger();
   org.geysermc.geyser.registry.populator.DataComponentRegistryPopulator.load(org.geysermc.geyser.GeyserResources.DEFAULT);
   T=prop("native_worn140",0,6,0);B=prop("main_rgb140",-1,0xffffff,-1);R=prop("trim_rgb140",-1,0xffffff,-1);
   var ce=ce();
   var r8=ResourcePack.create(PackCodec.path(Path.of(a[0]+"/r13/r8/dbp-native-model-r8.mcpack")));
   var r10=ResourcePack.create(PackCodec.path(Path.of(a[0]+"/r13/r10/dbp-native-ordinary-r10.mcpack")));
   var r15=ResourcePack.create(PackCodec.path(Path.of(a[1])));
   var completed=ResourcePackClientResponsePacket.Status.COMPLETED;
   for(int tier=1;tier<=6;tier++){
     var s=session(GOOD,BedrockPlatform.WIN32);var sink=(Sink)s.getUpstream();
     ack(s,r8,r10,r15,completed);ok(WearNative138.fastReady(s),"pack exchange permits fast method");
     var actor=carrier(s,ce,UUID.randomUUID(),SEQ,s.getPlayerEntity(),true);
     var f=WearNative138.fields(actor);ok(f!=null,"real carrier schema");
     long mark=WearIdentity114.mark(s.javaUuid(),actor.uuid(),UUID.randomUUID());ok(mark>0,"valid real owner registration");
     var stock=stack(tier,0x00eeff,0,false);s.slots[6]=stock;
     spawn(s,actor,f,tier);
     WearNative138.integratedAppearance(s,tier);
     ok(sink.fifo.size()==1&&sink.immediate.isEmpty(),"legacy call alone cannot suppress without native fast ordered channels");
     ok(!WearNative138.fastChannels(s,T,B,R,stock,tier,0x00eeff,-1),"RGB mismatch denies ever putting a mask before property packet");
     ok(!WearNative138.fastChannels(s,T,R,B,stock,tier,0x00eeff,0),"property mismatch denies");
     ok(!WearNative138.fastChannels(s,T,B,R,stock,0,0x00eeff,0),"invalid clear denies");
     ok(WearNative138.fastChannels(s,T,B,R,stock,tier,0x00eeff,0),"write three actual channel ints");
     ok(sink.fifo.size()==2&&sink.immediate.isEmpty(),"only exact acknowledged RGB queued so far");
     WearNative138.integratedAppearance(s,tier);
     ok(sink.fifo.size()==3&&sink.immediate.isEmpty(),"no additional timer interval, both in same transport FIFO");
     rgb(sink.fifo.get(1),tier,0x00eeff,0);
     style(sink.fifo.get(2),f,12,true);
     var meta=meta(s,actor,f,tier,true);
     style(meta,f,12,false);ok(meta.getMetadata().getFlag(EntityFlag.RIDING),"mount metadata intact");
     var swapped=stack(tier,0x00eeff,0,false);
     s.slots[6]=swapped;
     ok(!WearNative138.fastCurrent(s),"fresh same-looking item does not inherit ticket");
     var changed=meta(s,actor,f,tier,true);
     style(changed,f,8,false);
     ok(sink.fifo.size()==6,"ordered restore precedes stock metadata, no immediate bypass");
     style(sink.fifo.get(4),f,8,true);
     ok(!WearNative138.fastChannels(s,T,B,R,stock,tier,0x00eeff,0),"old raw chest snapshot refused");
     ok(WearNative138.fastChannels(s,T,B,R,swapped,tier,0x00eeff,0),"exact material recomputed can safely resynchronize");
     WearNative138.integratedAppearance(s,tier);
     ok(sink.fifo.size()==8,"one verified re-arm");
     style(sink.fifo.get(7),f,12,true);
     s.slots[6]=stack(tier,0x00eeff,0,true);
     ok(!WearNative138.fastChannels(s,T,B,R,s.slots[6],tier,0x00eeff,0),"fused never gains ordinary ticket");
     WearNative138.integratedAppearance(s,0);
     ok(WearNative138.fastChannels(s,T,B,R,null,0,-1,-1),"same ordered queue returns player to stock state");
     style(sink.fifo.get(8),f,8,true);rgb(sink.fifo.get(9),0,-1,-1);
     WearIdentity114.unmark(s.javaUuid(),actor.uuid(),mark);
   }
   for(int kind=0;kind<4;kind++){
     var s=session(kind==0?("1234" + "56789000"):GOOD,kind==1?BedrockPlatform.GOOGLE:BedrockPlatform.WIN32);
     ack(s,r8,r10,kind==2?null:r15,kind==3?ResourcePackClientResponsePacket.Status.HAVE_ALL_PACKS:completed);
     var st=stack(6,0,-1,false);s.slots[6]=st;
     ok(!WearNative138.fastReady(s)&&!WearNative138.fastChannels(s,T,B,R,st,6,0,-1),"wrong scope, package or state cannot queue fast colors or suppress");
     ok(((Sink)s.getUpstream()).fifo.isEmpty(),"no actual packets for denied fast path");
   }
   var s=session(GOOD,BedrockPlatform.WIN32);ack(s,r8,r10,r15,completed);var sink=(Sink)s.getUpstream();
   var foreign=carrier(s,ce,UUID.randomUUID(),SEQ,s.getPlayerEntity(),true);var fs=WearNative138.fields(foreign);
   var foreignOwner=UUID.randomUUID();long otherMark=WearIdentity114.mark(foreignOwner,foreign.uuid(),UUID.randomUUID());
   s.slots[6]=stack(6,0,-1,false);
   ok(WearNative138.fastChannels(s,T,B,R,s.slots[6],6,0,-1),"color for selected receiver");
   WearNative138.integratedAppearance(s,6);spawn(s,foreign,fs,6);style(meta(s,foreign,fs,6,true),fs,8,false);
   ok(sink.fifo.size()==3,"foreign carrier unmodified");WearIdentity114.unmark(foreignOwner,foreign.uuid(),otherMark);
   var delayed=session(GOOD,BedrockPlatform.WIN32);ack(delayed,r8,r10,r15,completed);
   var delayedSink=(Sink)delayed.getUpstream();var late=carrier(delayed,ce,UUID.randomUUID(),SEQ+1,null,false);
   var lateFields=WearNative138.fields(late);var lateMark=WearIdentity114.mark(delayed.javaUuid(),late.uuid(),UUID.randomUUID());
   delayed.slots[6]=stack(6,0,-1,false);spawn(delayed,late,lateFields,6);
   ok(WearNative138.fastChannels(delayed,T,B,R,delayed.slots[6],6,0,-1),"new render can be primed before eligible carrier metadata");
   WearNative138.integratedAppearance(delayed,6);
   ok(delayedSink.fifo.size()==2,"no pre-link suppression");
   field(late,Entity.class,"vehicle",delayed.getPlayerEntity());var flags=new EnumMap<EntityFlag,Boolean>(EntityFlag.class);
   flags.put(EntityFlag.RIDING,true);field(late,Entity.class,"flags",flags);
   var rest=new SetEntityDataPacket();rest.setRuntimeEntityId(late.geyserId());rest.getMetadata().setFlag(EntityFlag.RIDING,true);
   WearNative138.observe(delayed,rest);delayed.getUpstream().sendPacket(rest);
   ok(delayedSink.fifo.size()==3,"existing qualifying packet carries mask; no third supplemental write");
   style(rest,lateFields,12,false);ok(rest.getProperties().getIntProperties().size()==1&&rest.getMetadata().getFlag(EntityFlag.RIDING),"first eligible RIDING packet keeps its stock metadata");
   long epoch=WearNative138.integratedGeneration(delayed);WearNative138.observe(delayed,new ChangeDimensionPacket());
   ok(WearNative138.integratedGeneration(delayed)>epoch&&!WearNative138.fastCurrent(delayed),"dimension cannot reuse carrier or ordinary ticket");
   WearIdentity114.unmark(delayed.javaUuid(),late.uuid(),lateMark);
   System.setProperty(WearNative138.HIDE,"true");ok(!WearNative138.fastOnly()&&!WearNative138.legacyWrite(),"conflicting operator flags fail closed");
   System.clearProperty(WearNative138.HIDE);System.clearProperty(WearNative138.FAST);ok(!WearNative138.fastOnly(),"opt-in disabled keeps R15B path");
   System.out.println("R15C_FAST_HANDOFF_PROOF_OK checks="+checks+" native_codec=2259 FIFO_same_event_turn=true client_frames=unverified no_server_started=true");
 }
}
