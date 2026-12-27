package cn.bigblackdog.backpacks.unified;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiFunction;
import org.geysermc.event.PostOrder;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.event.bedrock.*;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.pack.*;
import org.geysermc.geyser.api.pack.option.PriorityOption;
import org.geysermc.geyser.api.util.Identifier;

public final class Unified implements Extension, BiFunction<UUID,Object[],Boolean> {
 static final String KNOWN_BASE="D2127B919E6B144B13905406C1232C401329AAA1AD919054C0649B076C75FE10";
 static final String[] KEYS={"native_ordinary138","native_worn140","main_rgb140","trim_rgb140","fused_tier142","fused_main_rgb142","fused_trim_rgb142"};
 private volatile GeyserIntEntityProperty[] properties;
 private final Set<GeyserConnection> offered=Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
 private final Set<GeyserConnection> initialized=Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
 private final Map<GeyserConnection,ConcurrentMap<UUID,Sent>> sent=Collections.synchronizedMap(new IdentityHashMap<>());
 private record Sent(int id,int[] data,long at){}
 private ResourcePack pack;
 private boolean loggedMismatch;
 private final GroundTint ground=new GroundTint(); private final HandTint13 hands=new HandTint13();
 @Subscribe public void defineGround(org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent e){ground.defineActor(e);}
 @Subscribe(postOrder=PostOrder.LAST) public void spawnGround(org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent e){ground.spawn(e,readyForNative(e.connection()));}
 private Boolean groundCall(UUID actor,Object[] p){
  var action=(String)p[0];
  return switch(action){
   case "dbp-ground.ready" -> {
    final var target=geyserApi().connectionByUuid(actor);
    yield target!=null&&readyForNative(target)&&ground.ready();
   }
   case "dbp-ground.preview" -> {
    final var target=geyserApi().connectionByUuid(actor);
    yield target!=null&&readyForNative(target);
   }
   case "dbp-ground.register" -> p.length==3 && p[1] instanceof Integer id &&
        p[2] instanceof int[] app && ground.register(actor,id,app);
   case "dbp-ground.visible" -> {
    final var target=geyserApi().connectionByUuid(actor);
    yield target!=null&&p.length==3&&p[1] instanceof UUID id&&p[2] instanceof Integer n&&
      readyForNative(target)&&ground.visible(target,id,n);
   }
   case "dbp-ground.forget" -> p.length==2&&p[1] instanceof Integer id&&ground.forget(actor,id);
   default -> false;
  };
 }

 @Subscribe public void define(GeyserDefineEntityPropertiesEvent e){
  var player=Identifier.of("minecraft","player");
  var created=new GeyserIntEntityProperty[KEYS.length];
  for(int i=0;i<KEYS.length;i++){
   boolean rgb=KEYS[i].contains("rgb");
   created[i]=e.registerIntegerProperty(player,Identifier.of("dogbackpacks",KEYS[i]),rgb?-1:0,rgb?0xffffff:6,rgb?-1:0);
  }
  properties=created; ground.defineProperties(e); hands.define(e);
 }

 private static byte[] embedded(String path)throws IOException{
  try(InputStream in=Unified.class.getResourceAsStream(path)){
   if(in==null)throw new FileNotFoundException(path);
   return in.readAllBytes();
  }
 }
 static String hash(byte[] bytes)throws NoSuchAlgorithmException{
  return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
 }
 private synchronized ResourcePack pack()throws Exception{
  if(pack==null){
   var bytes=embedded("/DogBackpacks.mcpack");
   var expected=new String(embedded("/pack.sha256"),java.nio.charset.StandardCharsets.US_ASCII).strip();
   if(!hash(bytes).equals(expected))throw new IOException("Bad embedded DogBackpacks pack hash");
   Files.createDirectories(dataFolder());
   var path=dataFolder().resolve("DogBackpacks-"+expected.substring(0,16)+".mcpack");
   if(!Files.isRegularFile(path)||!Arrays.equals(Files.readAllBytes(path),bytes)){
    var temp=Files.createTempFile(dataFolder(),"pack-", ".tmp");
    try{Files.write(temp,bytes);Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(temp);}
   }
   pack=ResourcePack.create(PackCodec.path(path));
  }
  return pack;
 }
 @Subscribe(postOrder=PostOrder.LAST) public void offer(SessionLoadResourcePacksEvent e){
  try{
   String legacy="027D585FCF679B20088F82B3DF7D219722ACB849681E9E9A41F147E3C100245B";
   boolean base=false;
   for(var other:e.resourcePacks()){
    String sha=HexFormat.of().withUpperCase().formatHex(other.codec().sha256());
    if(legacy.equals(sha))throw new IllegalStateException("old combined pack present; don't run two models");
    if(KNOWN_BASE.equals(sha))base=true;
   }
   if(!base)throw new IllegalStateException("unverified CraftEngine generated base resource pack");
   var ours=pack();
   boolean present=false;
   for(var other:e.resourcePacks())if(other.uuid().equals(ours.uuid())){
    if(!Arrays.equals(other.codec().sha256(),ours.codec().sha256()))throw new IllegalStateException("DogBackpacks pack UUID conflict");
    present=true;
   }
   if(!present)e.register(ours,PriorityOption.HIGHEST);
   if(e.resourcePacks().stream().noneMatch(r->r.uuid().equals(ours.uuid())&&Arrays.equals(r.codec().sha256(),ours.codec().sha256())))throw new IllegalStateException("register did not retain pack");
   recordPackOffer(e.connection());
  }catch(Exception ex){warn("DogBackpacks pack not selected; Paper visual fallback stays active",ex);}
 }
 private synchronized void warn(String msg,Throwable ex){
  if(!loggedMismatch){loggedMismatch=true;logger().error(msg,ex);}
 }

 void recordPackOffer(GeyserConnection connection){offered.add(connection);}
 boolean readyForNative(GeyserConnection connection){return initialized.contains(connection);}
 // b1352 Initialize fires before pack negotiation. Join fires when the client signals local player ready.
 @Subscribe public void joined(SessionJoinEvent e){if(offered.contains(e.connection()))initialized.add(e.connection());}
 @Subscribe public void disconnected(SessionDisconnectEvent e){offered.remove(e.connection());initialized.remove(e.connection());sent.remove(e.connection());hands.disconnect(e.connection());}
 static int[] values(int[] a){
  if(a==null||a.length!=4||a[0]<0||a[0]>2||a[1]<0||a[1]>6||(a[0]==0)!=(a[1]==0)||a[2]<-1||a[2]>0xffffff||a[3]<-1||a[3]>0xffffff||a[0]==0&&(a[2]!=-1||a[3]!=-1))throw new IllegalArgumentException("appearance");
  return switch(a[0]){case 1->new int[]{a[1],a[1],a[2],a[3],0,-1,-1};case 2->new int[]{0,0,-1,-1,a[1],a[2],a[3]};default->new int[]{0,0,-1,-1,0,-1,-1};};
 }
 static boolean current(Sent sent,Sent expected){return sent==expected;}
 @Override public Boolean apply(UUID viewer,Object[] p){
  if(p!=null&&p.length==5&&"dbp-hand13".equals(p[0])&&p[1] instanceof UUID wearer&&p[2] instanceof Integer id&&p[3] instanceof UUID world&&p[4] instanceof int[] data){
   var client=geyserApi().connectionByUuid(viewer);
   return client!=null&&readyForNative(client)&&hands.apply(client,wearer,id,world,data);
  }
  if(p!=null&&p.length>0&&p[0] instanceof String tag&&tag.startsWith("dbp-ground."))return groundCall(viewer,p);
  if(p==null||p.length!=3||!(p[0] instanceof UUID wearer)||!(p[1] instanceof Integer id)||id<0||!(p[2] instanceof int[] appearance))return false;
  final var target=geyserApi().connectionByUuid(viewer);
  final var props=properties;
  if(target==null||props==null||!readyForNative(target))return false;
  final int[] data=values(appearance);
  synchronized(sent){
   if(!initialized.contains(target))return false;
   final var state=sent.computeIfAbsent(target,k->new ConcurrentHashMap<>());
   long now=System.nanoTime();
   var previous=state.get(wearer);
   if(previous!=null&&previous.id()==id&&Arrays.equals(previous.data(),data)&&now-previous.at()<750_000_000L)return true;
   var next=new Sent(id,data,now);state.put(wearer,next);
   var entity=viewer.equals(wearer)?target.playerEntity():target.entities().byUuid(wearer);
   return deliver(target,entity,wearer,state,next,props);
  }
 }
 private boolean deliver(GeyserConnection target,GeyserEntity ent,UUID wearer,ConcurrentMap<UUID,Sent> state,Sent next,GeyserIntEntityProperty[] props){
  if(!initialized.contains(target)||!current(state.get(wearer),next))return false;
  if(ent==null||!wearer.equals(ent.uuid())||ent.javaId()!=next.id()){state.remove(wearer,next);return false;}
  try{
   ent.updatePropertiesBatched(batch->{
    if(!initialized.contains(target)||!current(state.get(wearer),next))return;
    for(int i=0;i<props.length;i++)batch.update(props[i],next.data()[i]);
    if(next.data()[0]==0&&next.data()[4]==0)state.remove(wearer,next);
   },true);
   return true;
  }catch(RuntimeException e){state.remove(wearer,next);warn("DogBackpacks public property update failed",e);return false;}
 }
}
