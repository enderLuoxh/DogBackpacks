package org.geysermc.geyser.session;
import java.security.MessageDigest;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EquipmentSlot;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.cloudburstmc.protocol.bedrock.data.entity.*;
import org.cloudburstmc.protocol.bedrock.packet.*;
import org.geysermc.api.util.BedrockPlatform;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.network.AuthType;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.event.type.SessionLoadResourcePacksEventImpl;

/** All original actors/links/positions remain. Opt-in cosmetic bit, only to the observed owner's Windows session. */
public final class WearNative138 {
 public static final String FLAG="dogbackpacks.wear138.nativeModel", HIDE="dogbackpacks.wear138.hideVerified", XUID="dogbackpacks.wear138.xuid";
 public static final String INTEGRATED="dogbackpacks.wear140.nativeOrdinary";
 public static final String SHELL_HIDE="dogbackpacks.wear145.ordinaryOnly";
 public static final UUID SHELL_PACK=UUID.fromString("b1514e8f-f0d7-4660-8473-5c6859c26e61");
 static final byte[] HASH_SHELL=HexFormat.of().parseHex("9b0f08508ff0071e4c426461f174bbe9191a5df952c3b0d12eee9f8bb6dc9c2c");
 public static boolean shellOnly(){
   return Boolean.getBoolean(SHELL_HIDE)&&Boolean.getBoolean("dogbackpacks.wear145.shellProof")&&
       Boolean.getBoolean(INTEGRATED)&&!Boolean.getBoolean(HIDE)&&!Boolean.getBoolean(FUSED_HIDE);
 }
 static boolean exactShell(ResourcePack p){
   if(p==null||!SHELL_PACK.equals(p.uuid()))return false;
   var v=p.manifest().header().version();
   return v.major()==1&&v.minor()==0&&v.patch()==0&&MessageDigest.isEqual(HASH_SHELL,p.codec().sha256());
 }
 public static final String FAST="dogbackpacks.wear145.fastHandoff";
 static boolean fastOnly(){return Boolean.getBoolean(FAST)&&shellOnly();}
 static boolean legacyWrite(){return Boolean.getBoolean(HIDE)&&!Boolean.getBoolean(SHELL_HIDE);}
 static boolean canWrite(){return legacyWrite()||shellOnly();}
 public static final String FUSED_HIDE="dogbackpacks.wear143.fusedDedupeLocal";
 public static final UUID FUSED_PACK=UUID.fromString("0f80bfe9-841a-4e98-b50d-dcff7165ea29");
 static final byte[] HASH_FUSED=HexFormat.of().parseHex("ac6fe38c644d353e032b7cba9f02676f9e7dc257cb1694c8ee7d16b9542016e7");
 static final long FUSED_TTL=TimeUnit.MILLISECONDS.toNanos(350);
 public record FusedTicket(UUID owner,UUID carrier,UUID world,long epoch,UUID bag,long revision,int tier,
                           int javaArmorId,NbtMap gear,long generation,long paperTime) {}
 public static final UUID PACK140=UUID.fromString("e1bacbd0-6a98-4369-ab1a-e48c50338fea");
 static final byte[] HASH140=HexFormat.of().parseHex("e5a67a267e8c43d93645bdb6c90e242704303b4cc5f3fe8709b11b95b551aa81");
 public static final UUID PACK=UUID.fromString("3fef5f79-e68b-4790-a4d9-56ffa2ffd2fd");
 static final byte[] HASH=HexFormat.of().parseHex("2bb86d3856f40ed72dc670097327605d8f37ba528e4f84fa09ce32d0683d822e");
 static final int NETHERITE=1330, BIT=4;
 static final long WAIT=TimeUnit.MILLISECONDS.toNanos(400L);
 record Fields(int style,int shape,int w){}
 static final class Carrier {
   final WearIdentity114.Identity mark;final long id;final Fields fields;
   int shape=-1,style=-1; float w=Float.NaN;
   boolean hidden;
   Carrier(WearIdentity114.Identity m,long n,Fields fs){mark=m;id=n;fields=fs;}
   boolean verified(){return verified(NETHERITE);}
   boolean verified(int expected){return expected>=1320&&expected<=NETHERITE&&shape==expected&&fixed(style)&&w==-1f;}
 }
 static final class View {
   boolean value,r10,fusedPack,shellPack; FusedTicket fused; FastTicket fast;
   int integratedTier; long generation;
   Carrier c;
   WearIdentity114.Identity permitted;
   long since;
 }
 static final Map<GeyserSession,View> VIEWS=Collections.synchronizedMap(new WeakHashMap<>());
 public static boolean exactPack(ResourcePack p){
   if(p==null||!PACK.equals(p.uuid()))return false;var v=p.manifest().header().version();
   return v.major()==1&&v.minor()==0&&v.patch()==0&&MessageDigest.isEqual(HASH,p.codec().sha256());
 }
 public static boolean exactIntegratedPack(ResourcePack p){
   if(p==null||!PACK140.equals(p.uuid()))return false;var v=p.manifest().header().version();
   return v.major()==1&&v.minor()==0&&v.patch()==0&&MessageDigest.isEqual(HASH140,p.codec().sha256());
 }
 static boolean exactFused(ResourcePack p){
   if(p==null||!FUSED_PACK.equals(p.uuid()))return false;
   var version=p.manifest().header().version();
   return version.major()==1&&version.minor()==0&&version.patch()==0&&MessageDigest.isEqual(HASH_FUSED,p.codec().sha256());
 }
 public static boolean scope(GeyserSession s){return selected(s);}
 static boolean selected(GeyserSession s) {
   return Boolean.getBoolean(FLAG)&&s!=null&&!s.isClosed()&&s.protocolVersion()==2259&&s.platform()==BedrockPlatform.WIN32
      &&s.xuid()!=null&&s.xuid().matches("[0-9]{12,20}")&&s.xuid().equals(System.getProperty(XUID,""));
 }
 public static void completion(GeyserSession s,boolean sent,boolean finished,ResourcePackClientResponsePacket p,SessionLoadResourcePacksEventImpl plan){
   if(!Boolean.getBoolean(FLAG)||!sent||!finished||p==null||p.getStatus()!=ResourcePackClientResponsePacket.Status.COMPLETED||plan==null)return;
   try {
     if(!selected(s))return;
     var holder=plan.getPacks().get(PACK);
     if(holder!=null&&exactPack(holder.resourcePack())){
       var v=new View();
       var overlay=plan.getPacks().get(PACK140);
       v.r10=Boolean.getBoolean(INTEGRATED)&&overlay!=null&&exactIntegratedPack(overlay.resourcePack());
       var fused=plan.getPacks().get(FUSED_PACK);
       v.fusedPack=v.r10&&fused!=null&&exactFused(fused.resourcePack());
       var shell=plan.getPacks().get(SHELL_PACK);
       v.shellPack=v.r10&&shellOnly()&&shell!=null&&exactShell(shell.resourcePack());
       VIEWS.put(s,v);
     }
   }catch(RuntimeException|LinkageError ignored){}
 }
 public static boolean ready(GeyserSession s){
   return selected(s)&&s.isLoggedIn()&&s.getTickEventLoop()!=null&&s.getTickEventLoop().inEventLoop()
      &&s.remoteServer()!=null&&s.remoteServer().authType()==AuthType.FLOODGATE
      &&new UUID(0L,Long.parseLong(s.xuid())).equals(s.javaUuid())&&VIEWS.containsKey(s);
 }
 static boolean fixed(int style){return style>=0&&style<=2047&&(style&3)==0;}
 static int effective(int stock,boolean hidden){return hidden?(stock|BIT):stock;}
 public static boolean integratedReady(GeyserSession s){
   if(!ready(s))return false;
   var v=VIEWS.get(s);return v!=null&&v.r10;
 }
 public static long integratedGeneration(GeyserSession s){
   if(!integratedReady(s))return -1;
   return VIEWS.get(s).generation;
 }
 static final String BASIC="dogbackpacks_basic", FUSION="dogbackpacks:armor_fusion_v1";
 static final String[] TIERS={"","LEATHER","COPPER","IRON","GOLD","DIAMOND","NETHERITE"};
 static final String[] NATIVE_CHANNEL={"native_worn140","main_rgb140","trim_rgb140"};
 static final int[] CHANNEL_MIN={0,-1,-1}, CHANNEL_MAX={6,0xffffff,0xffffff}, CHANNEL_DEFAULT={0,-1,-1};
 record FastTicket(GeyserItemStack stack,NbtMap gear,Object player,long epoch,int tier){}
 public static boolean fastReady(GeyserSession s){
   if(!fastOnly()||!integratedReady(s))return false;
   var v=VIEWS.get(s);var u=s.getUpstream();
   return v!=null&&v.shellPack&&u!=null&&!u.isClosed();
 }
 static GeyserItemStack liveChest(GeyserSession s){
   return s.isSpawned()&&s.getPlayerInventory()!=null?s.getPlayerInventory().getItem(6):null;
 }
 static boolean validTicket(FastTicket f,GeyserItemStack live,Object player,long epoch,int tier) {
   return f!=null&&live!=null&&live==f.stack()&&!live.isEmpty()&&live.getAmount()==1&&
      live.getComponent(DataComponentTypes.CUSTOM_DATA)==f.gear()&&f.player()==player&&f.epoch()==epoch&&f.tier()==tier;
 }
 public static boolean fastCurrent(GeyserSession s){
   if(!fastReady(s))return false;
   var v=VIEWS.get(s);
   return v!=null&&validTicket(v.fast,liveChest(s),s.getPlayerEntity(),v.generation,v.integratedTier);
 }
 static boolean exactRGB(NbtMap b,String key,int expected){
   return b.containsKey(key)?b.get(key) instanceof Integer value&&value==expected:expected==-1;
 }
 static boolean exactOrdinary(NbtMap gear,int tier,int body,int trim){
   return tier>=1&&tier<=6&&gear!=null&&!gear.containsKey(FUSION)&&gear.get(BASIC) instanceof NbtMap b&&
      TIERS[tier].equals(b.get("tier"))&&exactRGB(b,"dye_main",body)&&exactRGB(b,"dye_trim",trim);
 }
 static SetEntityDataPacket fastColorPacket(long id,List<?> defs,GeyserIntEntityProperty t,GeyserIntEntityProperty b,
      GeyserIntEntityProperty r,int tier,int body,int trim) {
   if(defs.size()>32||(tier==0&&(body!=-1||trim!=-1)))return null;
   var props=new GeyserIntEntityProperty[]{t,b,r};
   int[] vals={tier,body,trim};int seen=0;
   var packet=new SetEntityDataPacket();packet.setRuntimeEntityId(id);
   for(int i=0;i<3;i++){
     var prop=props[i];
     if(prop==null||!"dogbackpacks".equals(prop.identifier().namespace())||!NATIVE_CHANNEL[i].equals(prop.identifier().path())||
        prop.min()!=CHANNEL_MIN[i]||prop.max()!=CHANNEL_MAX[i]||!Objects.equals(prop.defaultValue(),CHANNEL_DEFAULT[i])||
        vals[i]<CHANNEL_MIN[i]||vals[i]>CHANNEL_MAX[i])return null;
     int index=defs.indexOf(prop);
     if(index<0||defs.get(index)!=prop||(seen&(1<<index))!=0)return null;
     seen|=1<<index;
     packet.getProperties().getIntProperties().add(new IntEntityProperty(index,vals[i]));
   }
   return packet;
 }
 /**
  * Same ordinary writer / same player props, explicit bounded packet to the real upstream queue.
  * A fast mask must not be authorized merely because a callback with a swallowed exception returned.
  * Only stores in-memory eligibility after queuing the exact tier and both RGB values.
  */
 public static boolean fastChannels(GeyserSession s,GeyserIntEntityProperty t,GeyserIntEntityProperty b,
       GeyserIntEntityProperty r,GeyserItemStack expected,int tier,int body,int trim){
   if(!fastReady(s))return false;
   var v=VIEWS.get(s);var player=s.getPlayerEntity();var u=s.getUpstream();
   if(v==null||player==null||!player.isValid()||!Objects.equals(player.uuid(),s.javaUuid())||player.bedrockDefinition()==null)return false;
   var packet=fastColorPacket(player.geyserId(),player.bedrockDefinition().registeredProperties().getProperties(),t,b,r,tier,body,trim);
   if(packet==null)return false;
   FastTicket next=null;
   if(tier>0){
     var live=liveChest(s);
     if(live==null||live!=expected||live.isEmpty()||live.getAmount()!=1)return false;
     var eq=live.getComponent(DataComponentTypes.EQUIPPABLE);var model=live.getComponent(DataComponentTypes.ITEM_MODEL);
     var gear=live.getComponent(DataComponentTypes.CUSTOM_DATA);
     if(eq==null||eq.slot()!=EquipmentSlot.CHESTPLATE||model==null||
        !model.asString().equals("dogbackpacks:backpack/"+TIERS[tier].toLowerCase(Locale.ROOT))||
        !exactOrdinary(gear,tier,body,trim))return false;
     next=new FastTicket(live,gear,player,v.generation,tier);
   }
   if(u.isClosed())return false;
   u.sendPacket(packet); // joins the same Cloudburst queue as carrier spawn/link, never jumps ahead of it
   if(u.isClosed())return false;
   v.fast=next;
   return true;
 }
 static int target(View v){
   if(v.r10&&v.integratedTier>=1&&v.integratedTier<=6)return 1320+2*(v.integratedTier-1);
   return v.value?NETHERITE:-1;
 }
 static boolean verified(View v,Carrier c){return v!=null&&c!=null&&c.verified(target(v));}
 static boolean ticketValid(FusedTicket f,UUID owner,UUID carrier,UUID world,long epoch,long generation,
                            int javaArmorId,NbtMap currentGear,long now){
   return f!=null&&owner!=null&&owner.equals(f.owner())&&carrier!=null&&carrier.equals(f.carrier())&&
      world!=null&&world.equals(f.world())&&f.epoch()>0&&f.epoch()==epoch&&f.generation()==generation&&
      f.bag()!=null&&f.revision()>=0&&f.tier()>=1&&f.tier()<=6&&javaArmorId>0&&f.javaArmorId()==javaArmorId&&
      currentGear!=null&&f.gear()==currentGear&&now-f.paperTime()>=0&&now-f.paperTime()<=FUSED_TTL;
 }
 static boolean sameTarget(FusedTicket a,FusedTicket b){
   return a==b || (a!=null&&b!=null&&Objects.equals(a.owner(),b.owner())&&Objects.equals(a.carrier(),b.carrier())&&
     Objects.equals(a.world(),b.world())&&a.epoch()==b.epoch()&&Objects.equals(a.bag(),b.bag())&&
     a.revision()==b.revision()&&a.tier()==b.tier()&&a.javaArmorId()==b.javaArmorId()&&a.gear()==b.gear()&&
     a.generation()==b.generation());
 }
 static boolean verifiedFused(GeyserSession s,View v,Carrier c,long now){
   if(!Boolean.getBoolean(FUSED_HIDE)||v==null||!v.fusedPack||v.fused==null||c==null||
       !s.isSpawned()||s.getPlayerInventory()==null)return false;
   var f=v.fused;var stack=s.getPlayerInventory().getItem(6);
   return stack!=null&&!stack.isEmpty()&&stack.getAmount()==1&&
      ticketValid(f,s.javaUuid(),c.mark.carrier(),c.mark.world(),c.mark.epoch(),v.generation,
         stack.getJavaId(),stack.getComponent(DataComponentTypes.CUSTOM_DATA),now)&&c.verified(1320+2*(f.tier()-1));
 }
 static boolean armed(View v,Carrier c,long now){
   return verified(v,c)&&c.mark.equals(v.permitted)&&now-v.since>=WAIT;
 }
 static boolean rendering(GeyserSession s,View v,Carrier c,long now){
   if(shellOnly())return v!=null&&v.shellPack&&v.r10&&v.integratedTier>0&&verified(v,c)&&(!fastOnly()||fastCurrent(s));
   return legacyWrite()&&(verifiedFused(s,v,c,now)||verified(v,c));
 }
 static boolean armed(GeyserSession s,View v,Carrier c,long now){
   return rendering(s,v,c,now)&&c.mark.equals(v.permitted)&&(fastOnly()||now-v.since>=WAIT);
 }
 /** Same packet writer as ordinary, but a distinct observed and revocable source. */
 public static void fusedAppearance(GeyserSession s,FusedTicket next){
   if(!legacyWrite())return;
   try{
     if(!integratedReady(s))return;
     var v=VIEWS.get(s);
     if(!Boolean.getBoolean(FUSED_HIDE)||!v.fusedPack)next=null;
     if(!sameTarget(v.fused,next))revoke(s,v);
     v.fused=next;
     if(next!=null)evaluate(s,v);
   }catch(RuntimeException|LinkageError ignored){
     var v=VIEWS.get(s);if(v!=null){v.fused=null;revoke(s,v);}
   }
 }
 static Fields fields(Entity actor) {
   var def=actor.bedrockDefinition();
   if(def==null||!"ce".equals(def.identifier().namespace())||!"item_display".equals(def.identifier().path()))return null;
   var ps=def.registeredProperties().getProperties();
   if(ps.size()!=32)return null;
   var n=WearNativeSeat134.layout(ps);if(n==null)return null;
   int style=-1;
   for(int i=0;i<ps.size();i++)if("ce".equals(ps.get(i).identifier().namespace())&&"display_style".equals(ps.get(i).identifier().path())){
     if(style>=0||!(ps.get(i) instanceof GeyserIntEntityProperty p)||p.min()!=0||p.max()<7)return null;style=i;
   }
   return style<0?null:new Fields(style,n.shape(),n.w());
 }
 static Entity same(GeyserSession s,Carrier c){
   if(c==null)return null;
   var a=s.getEntityCache().getEntityByGeyserId(c.id);
   return a!=null&&a.getSession()==s&&WearNativeSeat134.TYPE.equals(a.getClass().getName())&&c.mark.carrier().equals(a.uuid())?a:null;
 }
 static boolean current(GeyserSession s,Carrier c){
   var a=same(s,c);
   return a!=null&&a.getVehicle()==s.getPlayerEntity()&&a.getFlag(EntityFlag.RIDING)
       &&c.mark.equals(WearIdentity114.claim(s.javaUuid(),a.uuid()));
 }
 static void send(GeyserSession s,Carrier c,boolean hide) {
   if(c==null||c.hidden==hide||!fixed(c.style)||same(s,c)==null)return;
   // Validate again before altering that recipient's copy. Restore may run after detach/revocation.
   if(hide&&!current(s,c))return;
   var p=new SetEntityDataPacket();p.setRuntimeEntityId(c.id);
   p.getProperties().getIntProperties().add(new IntEntityProperty(c.fields.style(),effective(c.style,hide)));
   if(fastOnly()){
     var u=s.getUpstream();
     if(u==null||u.isClosed())return;
     u.sendPacket(p); // ordered with fast tier/RGB, spawn, and stock restoration
   }else s.sendUpstreamPacketImmediately(p);
   c.hidden=hide;
 }
 static void revoke(GeyserSession s,View v){
   send(s,v.c,false);v.permitted=null;v.since=0;
 }
 static void evaluate(GeyserSession s,View v){
   var c=v.c;
   if(!rendering(s,v,c,System.nanoTime())||!current(s,c)){revoke(s,v);return;}
   long now=System.nanoTime();
   if(!c.mark.equals(v.permitted)){v.permitted=c.mark;v.since=now;if(!fastOnly())return;}
   if(armed(s,v,c,now))send(s,c,true);
 }
 // R8 baseline caller still works unchanged on old sessions and when the R10 overlay is absent.
 public static void appearance(GeyserSession s,boolean linkedNative){
   if(!legacyWrite())return;
   try {
     if(!ready(s))return;
     var v=VIEWS.get(s);if(v==null)return;
     v.value=linkedNative;
     if(v.integratedTier>0)return;
     if(linkedNative||verifiedFused(s,v,v.c,System.nanoTime()))evaluate(s,v);else revoke(s,v);
   }catch(RuntimeException|LinkageError ignored){}
 }
 // Nonzero only after the exact player's tier + both channels have committed to the native writer.
 // Clearing happens before change/reset so a new RGB, tier or bag cannot inherit a hidden epoch.
 public static void integratedAppearance(GeyserSession s,int tier){
   if(!canWrite())return;
   try {
     if(!integratedReady(s))return;
     var v=VIEWS.get(s);
     if(!Boolean.getBoolean(INTEGRATED)||(shellOnly()&&!v.shellPack)||tier<1||tier>6)tier=0;
     if(tier==0)v.fast=null;
     if(v.integratedTier!=tier){
       if(!verifiedFused(s,v,v.c,System.nanoTime()))revoke(s,v);v.integratedTier=tier;
     }
     if(tier>0)evaluate(s,v);
   }catch(RuntimeException|LinkageError ignored){}
 }
 static void observe(GeyserSession s,BedrockPacket p){
   if(!canWrite())return;
   try {
     if(!ready(s))return;
     var v=VIEWS.get(s);if(v==null)return;
     if(p instanceof ChangeDimensionPacket){v.c=null;v.value=false;v.integratedTier=0;v.fused=null;v.fast=null;v.generation++;v.permitted=null;v.since=0;return;}
     if(p instanceof RemoveEntityPacket removed){
       if(v.c!=null&&v.c.id==removed.getUniqueEntityId()){v.c=null;v.permitted=null;v.since=0;}
       return;
     }
     long id;EntityDataMap m;EntityProperties ps;boolean spawn;
     if(p instanceof AddEntityPacket spawnPacket){id=spawnPacket.getRuntimeEntityId();m=spawnPacket.getMetadata();ps=spawnPacket.getProperties();spawn=true;}
     else if(p instanceof SetEntityDataPacket metaPacket){id=metaPacket.getRuntimeEntityId();m=metaPacket.getMetadata();ps=metaPacket.getProperties();spawn=false;}
     else return;
     if(ps==null||id==s.getPlayerEntity().geyserId())return;
     var a=s.getEntityCache().getEntityByGeyserId(id);
     if(a==null||a.getSession()!=s||!WearNativeSeat134.TYPE.equals(a.getClass().getName()))return;
     var mark=WearIdentity114.claim(s.javaUuid(),a.uuid());
     if(mark==null||(a.getVehicle()!=null&&a.getVehicle()!=s.getPlayerEntity())){
       if(v.c!=null&&v.c.id==id&&v.c.mark.carrier().equals(a.uuid())){revoke(s,v);v.c=null;}
       return;
     }
     if(v.c==null||v.c.id!=id||!v.c.mark.equals(mark)||spawn){
       var f=fields(a);if(f==null)return;
       if(!spawn)revoke(s,v);
       v.c=new Carrier(mark,id,f);v.permitted=null;v.since=0;
     }
     var c=v.c;int styleSlot=-1;
     var ints=ps.getIntProperties();
     for(int i=0;i<ints.size();i++){
       var v0=ints.get(i);
       if(v0.getIndex()==c.fields.style()){if(styleSlot>=0)return;styleSlot=i;c.style=v0.getValue();}
       if(v0.getIndex()==c.fields.shape())c.shape=v0.getValue();
     }
     for(var item:ps.getFloatProperties())if(item.getIndex()==c.fields.w())c.w=item.getValue();
     if(spawn)return; // Vanilla old projection always spawns; never suppress the original packet/link.
     if(!current(s,c)||!rendering(s,v,c,System.nanoTime())||(m!=null&&m.isFlagPresent(EntityFlag.RIDING)&&!m.getFlag(EntityFlag.RIDING))){
       revoke(s,v);return;
     }
     if(fastOnly()){
       applyFastMeta(v,c,styleSlot,ints);
       return;
     }
     if(styleSlot>=0&&c.hidden){
       if(armed(s,v,c,System.nanoTime()))ints.set(styleSlot,new IntEntityProperty(c.fields.style(),effective(c.style,true)));
       else {c.hidden=false;v.permitted=null;v.since=0;} // outgoing full stock style restores
     }
   }catch(RuntimeException|LinkageError ignored){}
 }
 // Only reached after live chest, carrier ownership, current RIDING flag and real outbound packet all match.
 static void applyFastMeta(View v,Carrier c,int slot,List<IntEntityProperty> ints){
   if(!c.mark.equals(v.permitted)){v.permitted=c.mark;v.since=System.nanoTime();}
   if(slot<0&&c.hidden)return;
   var changed=new IntEntityProperty(c.fields.style(),effective(c.style,true));
   if(slot>=0)ints.set(slot,changed);else ints.add(changed);
   c.hidden=true;
 }
}
