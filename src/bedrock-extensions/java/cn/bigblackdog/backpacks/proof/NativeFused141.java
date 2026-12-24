package cn.bigblackdog.backpacks.proof;

import java.lang.reflect.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.geysermc.event.PostOrder;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.pack.*;
import org.geysermc.geyser.api.pack.option.PriorityOption;
import org.geysermc.geyser.api.event.bedrock.*;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.event.type.SessionLoadResourcePacksEventImpl;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.network.bedrock.UpstreamPacketHandler;
import org.geysermc.geyser.session.*;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EquipmentSlot;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;

/** Optional authenticated local fused tier witness; unavailable stock assets fail closed. No actor/style/equipment suppression or mutation. */
public final class NativeFused141 implements Extension{
 static final String FLAG="dogbackpacks.wear142.fusedTiersProof", FILE="dbp-native-fused-r13.mcpack";
 static final String CARRIER="net.momirealms.craftengine.bedrock.geyser.entity.display.GeyserModelDisplayEntity";
 static final UUID PACK=UUID.fromString("0f80bfe9-841a-4e98-b50d-dcff7165ea29");
 static final byte[] HASH=HexFormat.of().parseHex("ac6fe38c644d353e032b7cba9f02676f9e7dc257cb1694c8ee7d16b9542016e7");
 static final UUID OLD_R11=UUID.fromString("1d959ff1-ad63-4ee5-8a63-2b54c5b365e5");
 static final UUID OLD_R12=UUID.fromString("c8b22d1a-0b61-4275-a986-ef5e99f6912a");
 static final long TTL=TimeUnit.MILLISECONDS.toNanos(350);
 static final int MAX=0xffffff;
 static final String TRACE="dogbackpacks.wear142.traceAB";
 record Render(int tier,int main,int trim){static final Render OFF=new Render(0,-1,-1);}
 final Set<GeyserConnection> offered=Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));
 volatile GeyserIntEntityProperty proof,main,trim;
 static String armorCase(boolean enchantment,boolean trim){
   return enchantment?(trim?"AB_ENCHANTED_AND_TRIMMED":"AB_ENCHANTED_ONLY"):(trim?"AB_TRIMMED_ONLY":"AB_PLAIN");
 }
 static String armorCase(GeyserItemStack stack){
   var ench=stack.getComponent(DataComponentTypes.ENCHANTMENTS);
   return armorCase(ench!=null&&!ench.getEnchantments().isEmpty(),stack.getComponent(DataComponentTypes.TRIM)!=null);
 }
 static boolean enabled(){return Boolean.getBoolean(FLAG)&&Boolean.getBoolean(WearNative138.INTEGRATED)&&Boolean.getBoolean(WearNative138.FLAG);}
 static boolean exact(ResourcePack p){
   if(p==null||!PACK.equals(p.uuid()))return false;var v=p.manifest().header().version();
   return v.major()==1&&v.minor()==0&&v.patch()==0&&MessageDigest.isEqual(HASH,p.codec().sha256());
 }
 static boolean offer(SessionLoadResourcePacksEvent e,ResourcePack pack){
   var prior=e.resourcePacks();
   if(!exact(pack)||prior.stream().anyMatch(a->PACK.equals(a.uuid())||OLD_R11.equals(a.uuid())||OLD_R12.equals(a.uuid()))||prior.stream().noneMatch(WearNative138::exactPack)
      ||prior.stream().noneMatch(WearNative138::exactIntegratedPack))return false;
   e.register(pack,PriorityOption.priority(75));return true;
 }
 @Subscribe
 public void define(GeyserDefineEntityPropertiesEvent e){
   if(!enabled())return;
   var p=Identifier.of("minecraft","player");
   proof=e.registerIntegerProperty(p,Identifier.of("dogbackpacks","fused_tier142"),0,6,0);
   main=e.registerIntegerProperty(p,Identifier.of("dogbackpacks","fused_main_rgb142"),-1,MAX,-1);
   trim=e.registerIntegerProperty(p,Identifier.of("dogbackpacks","fused_trim_rgb142"),-1,MAX,-1);
 }
 @Subscribe(postOrder=PostOrder.LATE)
 public void packs(SessionLoadResourcePacksEvent e){
   if(!enabled()||!(e.connection() instanceof GeyserSession s)||!WearNative138.scope(s))return;
   try{
     var p=dataFolder().resolve(FILE);
     if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>65536)return;
     if(offer(e,ResourcePack.create(PackCodec.path(p)))){
       offered.add(s);logger().info("Native fused r13 stage=PACK_OFFERED");
     }else logger().info("Native fused r13 stage=BASE_OR_PACK_NOT_MATCHED");
   }catch(Exception|LinkageError goodFallback){logger().info("Native fused r13 stage=PACK_ERROR");}
 }
 static final class ExactPackCompletion{
   final Field sent,done,plan;
   ExactPackCompletion()throws Exception{
     sent=PaperFused141.field(UpstreamPacketHandler.class,"sentResourcePackStack");
     done=PaperFused141.field(UpstreamPacketHandler.class,"finishedResourcePackSending");
     plan=PaperFused141.field(UpstreamPacketHandler.class,"resourcePackLoadEvent");
   }
   boolean checked(GeyserSession s)throws Exception {
     var p=s.getUpstream().getSession().getPacketHandler();
     if(p==null||p.getClass()!=UpstreamPacketHandler.class||!sent.getBoolean(p)||!done.getBoolean(p)||
        !(plan.get(p) instanceof SessionLoadResourcePacksEventImpl e)||e.connection()!=s)return false;
     var f=e.getPacks().get(PACK);var r10=e.getPacks().get(WearNative138.PACK140);
     // Production UpstreamPacketHandler sets "done" for COMPLETED before Floodgate auth; the exact sent stack includes both overlays.
     return f!=null&&r10!=null&&exact(f.resourcePack())&&WearNative138.exactIntegratedPack(r10.resourcePack());
   }
 }
 static final class CurrentCarrier{
   final Method claim,owner,display,world,epoch;
   CurrentCarrier()throws Exception{
     var cl=WearNative138.class.getClassLoader();
     var mark=Class.forName("org.geysermc.geyser.session.WearIdentity114",false,cl);
     claim=PaperFused141.method(mark,"claim",UUID.class,UUID.class);
     var c=claim.getReturnType();
     owner=PaperFused141.method(c,"owner");display=PaperFused141.method(c,"carrier");
     world=PaperFused141.method(c,"world");epoch=PaperFused141.method(c,"epoch");
   }
   boolean check(GeyserSession s,PaperFused141.Witness w)throws Exception{
     var a=s.getEntityCache().getEntityByJavaId(w.javaEntityId());
     if(a==null||a.getSession()!=s||!a.isValid()||!CARRIER.equals(a.getClass().getName())||
        !w.carrier().equals(a.uuid())||a.getVehicle()!=s.getPlayerEntity()||!a.getFlag(EntityFlag.RIDING))return false;
     var c=claim.invoke(null,w.owner(),w.carrier());
     return c!=null&&matchCarrier(w,owner.invoke(c),display.invoke(c),world.invoke(c),epoch.invoke(c));
   }
 }
 static boolean matchCarrier(PaperFused141.Witness w,Object owner,Object id,Object world,Object epoch){
   return w!=null&&w.epoch()>0&&w.owner()!=null&&w.owner().equals(owner)&&w.carrier()!=null&&w.carrier().equals(id)
        &&w.world()!=null&&w.world().equals(world)&&Long.valueOf(w.epoch()).equals(epoch);
 }
 static boolean asset(int tier){return tier>=1&&tier<=6;}
 static String mapping(int tier){
   return switch(tier){
     case 1->"minecraft:leather_chestplate";case 2->"minecraft:copper_chestplate";case 3->"minecraft:iron_chestplate";
     case 4->"minecraft:golden_chestplate";case 5->"minecraft:diamond_chestplate";case 6->"minecraft:netherite_chestplate";default->"";
   };
 }
 static int javaTier(int id){
   if(id==Items.LEATHER_CHESTPLATE.javaId())return 1;
   if(id==Items.COPPER_CHESTPLATE.javaId())return 2;
   if(id==Items.IRON_CHESTPLATE.javaId())return 3;
   if(id==Items.GOLDEN_CHESTPLATE.javaId())return 4;
   if(id==Items.DIAMOND_CHESTPLATE.javaId())return 5;
   if(id==Items.NETHERITE_CHESTPLATE.javaId())return 6;
   return 0;
 }
 static Render render(PaperFused141.Witness w,UUID owner,String token,int equipped,boolean current,long now){
   if(w==null||owner==null||token==null||!current||!owner.equals(w.owner())||w.world()==null||w.carrier()==null||
      w.epoch()<=0||w.javaEntityId()<=0||w.bag()==null||w.revision()<0||now-w.time()<0||now-w.time()>TTL||
      !asset(equipped)||w.tier()!=equipped||!token.equals(w.itemToken())||!PaperFused141.acceptedColor(w.main())||!PaperFused141.acceptedColor(w.trim()))
     return Render.OFF;
   return new Render(equipped,w.main(),w.trim());
 }
 @Subscribe
 public void join(SessionJoinEvent e){
   if(!enabled()||!(e.connection() instanceof GeyserSession s)||!offered.remove(s))return;
   try{
     if(!WearNative138.scope(s)||s.getTickEventLoop()==null||s.javaUuid()==null)return;
     var w=new Watch(s);
     w.timer=s.getTickEventLoop().scheduleWithFixedDelay(w,0,125,TimeUnit.MILLISECONDS);
   }catch(Exception|LinkageError goodFallback){logger().info("Native fused r13 stage=SESSION_ERROR");}
 }
 final class Watch implements Runnable{
   final GeyserSession s;final ExactPackCompletion completion;final CurrentCarrier carrier;
   final Set<String> notices=ConcurrentHashMap.newKeySet();
   final AtomicBoolean pending=new AtomicBoolean();
   ScheduledFuture<?> timer;
   volatile PaperFused141.Witness paper;
   volatile boolean observerOff;
   PaperFused141.Observer observer; // only used on Paper's primary thread
   NbtMap previousTag;String previousToken; // only used on this client's event loop
   Object lastSelf;long generation=-1;
   Render last=Render.OFF;boolean configured,loaded;
   Watch(GeyserSession s)throws Exception{this.s=s;completion=new ExactPackCompletion();carrier=new CurrentCarrier();}
   void once(String stage){if(notices.add(stage))logger().info("Native fused r13 stage="+stage);}
   String token(GeyserItemStack stack,int tier){
     if(stack==null||stack.isEmpty()||stack.getAmount()!=1||!asset(tier))return null;
     var slot=stack.getComponent(DataComponentTypes.EQUIPPABLE);
     if(slot==null||slot.slot()!=EquipmentSlot.CHESTPLATE)return null;
     var def=org.geysermc.geyser.translator.item.ItemTranslator.getBedrockItemDefinition(s,stack);
     if(def==null||!mapping(tier).equals(def.getIdentifier()))return null;
     var tag=stack.getComponent(DataComponentTypes.CUSTOM_DATA);
     if(tag==null||!(tag.get(PaperFused141.MARK) instanceof NbtMap fused))return null;
     if(previousTag!=tag){
       previousTag=tag;previousToken=PaperFused141.digest(fused.get("bag") instanceof byte[] bytes?bytes:null);
     }
     return previousToken;
   }
   void request(){
     if(observerOff||!pending.compareAndSet(false,true))return;
     try{
       var plugin=Bukkit.getPluginManager().getPlugin("Geyser-Spigot");
       if(plugin==null||!plugin.isEnabled()){pending.set(false);return;}
       Bukkit.getScheduler().runTask(plugin,()->{
         try{
           var owner=s.javaUuid();
           if(s.isClosed()||!enabled()||owner==null){paper=null;return;}
           if(observer==null)observer=new PaperFused141.Observer(owner);
           paper=observer.read();
         }catch(Exception|LinkageError failed){
           paper=null;observerOff=true;once("AUTHORITATIVE_READER_OFF");
         }finally{pending.set(false);}
       });
     }catch(RuntimeException|LinkageError denied){paper=null;pending.set(false);observerOff=true;once("PAPER_ACCESS_OFF");}
   }
   WearNative138.FusedTicket ticket(PaperFused141.Witness w,GeyserItemStack stack,long scope){
     if(w==null||stack==null)return null;
     return new WearNative138.FusedTicket(w.owner(),w.carrier(),w.world(),w.epoch(),w.bag(),w.revision(),
        w.tier(),stack.getJavaId(),stack.getComponent(DataComponentTypes.CUSTOM_DATA),scope,w.time());
   }
   public void run(){
     if(s.isClosed()){if(timer!=null)timer.cancel(false);return;}
     try{
       if(!WearNative138.integratedReady(s))return;
       var self=s.getPlayerEntity();var p=proof;var m=main;var t=trim;
       if(self==null||!self.isValid()||!Objects.equals(s.javaUuid(),self.uuid())||self.getPropertyManager()==null||
          self.bedrockDefinition()==null||p==null||m==null||t==null)return;
       var defs=self.bedrockDefinition().registeredProperties().getProperties();
       if(defs.size()>32||!defs.contains(p)||!defs.contains(m)||!defs.contains(t)){once("SCHEMA_NOT_READY");return;}
       long scope=WearNative138.integratedGeneration(s);
       if(!loaded||generation!=scope){if(!completion.checked(s)){WearNative138.fusedAppearance(s,null);once("PACK_NOT_COMPLETED");return;}loaded=true;}
       Render next=Render.OFF; GeyserItemStack observed=null; PaperFused141.Witness accepted=null;
       if(enabled()&&s.isSpawned()&&s.getPlayerInventory()!=null){
         observed=s.getPlayerInventory().getItem(6);
         int equipped=observed==null||observed.isEmpty()?0:javaTier(observed.getJavaId());
         String item=token(observed,equipped);
         if(item!=null){
           request();
           var snapshot=paper;
           if(snapshot!=null&&item.equals(snapshot.itemToken())){
             next=render(snapshot,s.javaUuid(),item,equipped,carrier.check(s,snapshot),System.nanoTime());
             if(next.tier()>0)accepted=snapshot;
           }
         }else paper=null;
       }else paper=null;

       var nativeTicket=ticket(accepted,observed,scope);
       if(configured&&scope==generation&&self==lastSelf&&next.equals(last)){
         WearNative138.fusedAppearance(s,nativeTicket);
         if(next.tier()>0&&observed!=null&&Boolean.getBoolean(TRACE))once(armorCase(observed)+"_"+PaperFused141.tierName(next.tier()));
         return;
       }
       WearNative138.fusedAppearance(s,null);
       final Render value=next;
       self.updatePropertiesBatched(u->{u.update(p,value.tier());u.update(m,value.main());u.update(t,value.trim());},true);
       WearNative138.fusedAppearance(s,nativeTicket);
       configured=true;generation=scope;lastSelf=self;last=next;
       if(next.tier()>0){
         once("AUTHORITATIVE_FUSED_RENDER_SENT_"+PaperFused141.tierName(next.tier()));
         if(observed!=null&&Boolean.getBoolean(TRACE))once(armorCase(observed)+"_"+PaperFused141.tierName(next.tier()));
       }
     }catch(Exception|LinkageError fail){
       // No original projection was ever hidden. Clear the additive properties if possible.
       WearNative138.fusedAppearance(s,null);paper=null;configured=false;once("VISUAL_FALLBACK");
       try{
         var self=s.getPlayerEntity();var p=proof;var m=main;var t=trim;
         if(self!=null&&self.isValid()&&self.getPropertyManager()!=null&&p!=null&&m!=null&&t!=null)
           self.updatePropertiesBatched(u->{u.update(p,0);u.update(m,-1);u.update(t,-1);},true);
       }catch(RuntimeException|LinkageError ignored){}
     }
   }
 }
}
