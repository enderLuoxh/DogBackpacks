package org.geysermc.geyser.session;
import java.util.*;
import java.security.MessageDigest;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackClientResponsePacket;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.entity.property.type.GeyserBooleanEntityProperty;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.api.util.Identifier;

public final class WearBody118 {
 public static final String FLAG="dogbackpacks.wear118.body";
 public static final Identifier ENTITY=org.geysermc.geyser.impl.IdentifierImpl.of("minecraft","player");
 public static final Identifier BODY=org.geysermc.geyser.impl.IdentifierImpl.of("dogbackpacks","body_native117");
 static final UUID PACK_UUID=UUID.fromString("c94d1eb9-d08d-303a-9758-95f5ee52319d");
 static final byte[] PACK_SHA=HexFormat.of().parseHex("344dccacd15259d13cf37b54d008402b5613ff321494198ca450a34e7abd12cc");
 private static final Map<GeyserSession,Boolean> READY=Collections.synchronizedMap(new WeakHashMap<>());
 private static volatile GeyserBooleanEntityProperty PROP;
 private static final String CE="net.momirealms.craftengine.bedrock.geyser.entity.display.GeyserModelDisplayEntity";
 private record Quiet(UUID carrier,long actorId,WearIdentity114.Identity mark){}
 private static final Map<GeyserSession,Quiet> QUIET=Collections.synchronizedMap(new WeakHashMap<>());

 public static void register(GeyserDefineEntityPropertiesEvent e){
  if(Boolean.getBoolean(FLAG))PROP=e.registerBooleanProperty(ENTITY,BODY,false);
 }
 public static void nativeCompletion(GeyserSession s,boolean sent,boolean finished,
                                     ResourcePackClientResponsePacket packet,
                                     org.geysermc.geyser.event.type.SessionLoadResourcePacksEventImpl plan){
  if(!Boolean.getBoolean(FLAG)||!sent||!finished||plan==null||packet==null||packet.getStatus()!=ResourcePackClientResponsePacket.Status.COMPLETED)return;
  try{
   var entry=plan.getPacks().get(PACK_UUID);
   if(entry==null)return;
   completed(s,sent,finished,packet.getStatus(),entry.resourcePack());
  }catch(RuntimeException|LinkageError ignored){} // never interrupt stock login for a cosmetic
 }
 /** Called only from the successful completed response branch after stock marks it finished. */
 public static void completed(GeyserSession s, boolean sentStack, boolean finished,
                              ResourcePackClientResponsePacket.Status status, ResourcePack pack){
  if(s==null||!Boolean.getBoolean(FLAG)||!sentStack||!finished||status!=ResourcePackClientResponsePacket.Status.COMPLETED||
     pack==null||s.isClosed())return;
  var h=pack.manifest().header();var v=h.version();
  if(PACK_UUID.equals(h.uuid())&&v.major()==1&&v.minor()==0&&v.patch()==0&&
      MessageDigest.isEqual(PACK_SHA,pack.codec().sha256()))READY.put(s,true);
 }
 static boolean ready(GeyserSession s){
  var id=s.javaUuid();
  return Boolean.getBoolean(FLAG)&&!s.isClosed()&&s.isLoggedIn()&&id!=null&&
      id.toString().equalsIgnoreCase(System.getProperty("dogbackpacks.wear118.viewer",""))&&READY.containsKey(s);
 }
 /** One viewer and the current exact Paper mark only; no helmet/hand/fused inventory changes. */
 static boolean writeAtPresentationBoundary(GeyserSession s,WearIdentity114.Identity mark, boolean visible){
  var p=PROP;
  if(p==null||s==null||!ready(s))return false;
  var self=s.getPlayerEntity();
  if(self==null||!self.isValid()||!s.javaUuid().equals(self.uuid())||self.getPropertyManager()==null||
     self.bedrockDefinition()==null||!self.bedrockDefinition().registeredProperties().getProperties().contains(p))return false;
  if(visible&&(mark==null||!self.uuid().equals(mark.owner())||
     !WearIdentity114.scopedEligible(mark)))return false;
  self.updatePropertiesBatched(u->u.update(p,visible),true);
  return true;
 }
 public static void spawn(GeyserSession s,org.cloudburstmc.protocol.bedrock.packet.BedrockPacket packet,
                           org.geysermc.geyser.entity.type.Entity actor) {
  if(packet instanceof org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket add&&
     add.getRuntimeEntityId()==actor.geyserId()&&eligibleAtSpawn(s,actor))return;
  s.sendUpstreamPacket(packet);
 }
 private static boolean eligibleAtSpawn(GeyserSession s,org.geysermc.geyser.entity.type.Entity actor){
  if(!Boolean.getBoolean(FLAG)||!actor.getClass().getName().equals(CE)||actor.getSession()!=s||!ready(s)||
     s.getTickEventLoop()==null||!s.getTickEventLoop().inEventLoop())return false;
  var mark=WearIdentity114.claim(s.javaUuid(),actor.uuid());
  var old=QUIET.get(s);
  if(old!=null)return old.actorId==actor.geyserId()&&old.carrier.equals(actor.uuid());
  try{
   if(!writeAtPresentationBoundary(s,mark,true))return false;
   QUIET.put(s,new Quiet(actor.uuid(),actor.geyserId(),mark));
   return true;
  }catch(RuntimeException|LinkageError cosmeticFailure){return false;}
 }
 public static void despawn(GeyserSession s,org.cloudburstmc.protocol.bedrock.packet.BedrockPacket packet,
                             org.geysermc.geyser.entity.type.Entity actor){
  var q=QUIET.get(s);
  if(q!=null&&q.actorId==actor.geyserId()&&q.carrier.equals(actor.uuid())){
   QUIET.remove(s);
   try{writeAtPresentationBoundary(s,q.mark,false);}catch(RuntimeException|LinkageError cosmeticFailure){}
   return;
  }
  s.sendUpstreamPacket(packet);
 }
 /** Secondary packets only; excludes AddEntity/Delete so only the exact presentation hooks may switch. */
 public static boolean suppressSecondary(GeyserSession s,org.cloudburstmc.protocol.bedrock.packet.BedrockPacket p){
  var q=QUIET.get(s);if(q==null)return false;
  if(p instanceof org.cloudburstmc.protocol.bedrock.packet.ChangeDimensionPacket){
   QUIET.remove(s);
   try{writeAtPresentationBoundary(s,q.mark,false);}catch(RuntimeException|LinkageError ignored){}
   return false;
  }
  long id=q.actorId;
  if(p instanceof org.cloudburstmc.protocol.bedrock.packet.SetEntityLinkPacket v)
   return v.getEntityLink().getTo()==id||v.getEntityLink().getFrom()==id;
  if(p instanceof org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket v)return v.getRuntimeEntityId()==id;
  if(p instanceof org.cloudburstmc.protocol.bedrock.packet.MoveEntityAbsolutePacket v)return v.getRuntimeEntityId()==id;
  if(p instanceof org.cloudburstmc.protocol.bedrock.packet.MoveEntityDeltaPacket v)return v.getRuntimeEntityId()==id;
  if(p instanceof org.cloudburstmc.protocol.bedrock.packet.MobEquipmentPacket v)return v.getRuntimeEntityId()==id;
  if(p instanceof org.cloudburstmc.protocol.bedrock.packet.MobArmorEquipmentPacket v)return v.getRuntimeEntityId()==id;
  if(p instanceof org.cloudburstmc.protocol.bedrock.packet.SetEntityMotionPacket v)return v.getRuntimeEntityId()==id;
  if(p instanceof org.cloudburstmc.protocol.bedrock.packet.RemoveEntityPacket v)return v.getUniqueEntityId()==id; // CE local reconstruction, not base despawn
  return false;
 }
}







