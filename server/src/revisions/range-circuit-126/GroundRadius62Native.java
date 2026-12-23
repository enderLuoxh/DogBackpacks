package cn.bigblackdog.backpacks.integration;
import java.util.*;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import com.bekvon.bukkit.residence.Residence;
import com.bekvon.bukkit.residence.protection.ResidenceManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Item;
import org.bukkit.entity.Marker;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import static cn.bigblackdog.backpacks.integration.GroundRadius62Core.*;

/** Native trigger/host candidate. This class requires caller integration and physical failure replay before arming. */
final class GroundRadius62Native implements Listener,GroundRadius62Driver.Host {
 static final String ENABLE="ground-radius62.enabled", PERMISSION="dogbackpacks.integration.range", ACCEPT_NEW="ground-radius62.accept-new";
 private static final NamespacedKey ORIGIN_KEY=key(GroundRadius62Proof.ORIGIN),RECEIPT_KEY=key(GroundRadius62Proof.RECEIPT),RELEASE_KEY=key(GroundRadius62Proof.RELEASED),RECEIPT_INTENT=key("dogbackpacks:radius62_receipt_intent");
 private static NamespacedKey key(String s){return Objects.requireNonNull(NamespacedKey.fromString(s));}
 private final OriginalGroundEvents56 events;
 final GroundRadius62Menu menu;
 private final Batch83Pipeline batch;
 private final TestBatchScope95 batchTestScope;
 private final BatchFairIngress87 batchIngress;
 private final NativeChunkRead46 batchRead=new NativeChunkRead46();
 private boolean batchReading;
 private int batchRecoveryEpoch,nextBatchRecovery;
 private int nextCoverage,nextRetry;
 private final BackpackNbt codec;
 private final GroundRadius62Index index=new GroundRadius62Index();
 private final GroundRadius62Driver driver;
 private final Map<UUID,Active> active=new HashMap<>();
 private static final int MAX_ACTIVE=12;
 private record Active(Ticket t,String sample,boolean fresh,int ticks){}
 private record Site(CraftWorld world,Block block,OriginalGroundBody56.Site identity,LevelChunk chunk,OriginalGroundBody56.Body body,byte[] bytes){}
 GroundRadius62Native(OriginalGroundEvents56 events){
   this.events=Objects.requireNonNull(events);codec=events.engine.wornCodec();driver=new GroundRadius62Driver(events.host,codec,this);menu=new GroundRadius62Menu(this,events);batchTestScope=TestBatchScope95.parse(System.getProperty(TestBatchScope95.KEY)).orElse(null);batch=startBatchAdapter();batchIngress=batch==null?null:new BatchFairIngress87(events.host,batch,batchHost());
 }

 private boolean batchEnabled(){
   return batch!=null&&Bukkit.isPrimaryThread()&&events.host.isEnabled()&&events.access.mode()==GroundAdmission48.Mode.STANDARD;
 }
 private boolean batchNewAllowed(){
   return batchEnabled()&&accepting()&&events.host.getConfig().getBoolean("ground-radius62.experimental-batch83",false);
 }
 private boolean batchPermission(Player p,Block b){
   return batchEnabled()&&p!=null&&p.hasPermission(PERMISSION)&&events.access.player(p)&&events.access.container(p,b);
 }
 private String batchClaim(Player p,Block bag,Location at){
   try{
      if(!batchPermission(p,bag)||at.getWorld()!=bag.getWorld())return null;
      return dropClaim(claimReader(at.getWorld()),p.getUniqueId(),at);
   }catch(RuntimeException|LinkageError denied){return null;}
 }
 private void probeBatchRecovery(){
   var a=index.nextCoverage();if(a==null)return;
   var x=site(Bukkit.getWorld(a.world()),a.pos());
   if(x!=null&&a.equals(anchor(x)))recoverBatchPointer(x);
 } private Batch83Pipeline startBatchAdapter(){
   if(!Boolean.getBoolean("dogbackpacks.experimentalBatch83")||batchTestScope==null)return null;
   return new Batch83Pipeline(events.host,new Batch83Pipeline.Scope(){
     public boolean legacyAdmissionClosed(UUID world){
       var w=Bukkit.getWorld(world);
       return batchEnabled()&&batchTestScope.world().equals(world)&&w!=null&&events.access.world(w);
     }
     public boolean exactAnchorProtectionAndLease(SharedSourceLease75.Closure close,Target target){
       return batchAnchor(close,target)!=null;
     }
     public boolean currentSourceClaimAndProtection(BatchTarget78.Prepared p,Batch74PaperWitness.Member m){
       try{
         var target=p.target();var x=batchAnchor(p.closure(),target);
         if(x==null||!p.members().contains(m)||!m.owner().equals(target.owner())||
            !withinSource(target,new Location(x.world,m.x(),m.y(),m.z())))return false;
         return target.claim().equals(batchClaim(Bukkit.getPlayer(target.owner()),x.block,
           new Location(x.world,m.x(),m.y(),m.z())));
       }catch(RuntimeException|LinkageError rejected){return false;}
     }
     public Optional<NativeOwnerTerminal78> terminal(BatchTarget78.Prepared p,SharedSourceLease75.State state,Set<UUID> paid){
       return terminalObserver(p.target(),state,p.closure(),p.members(),paid);
     }
   },codec,events.bodies,events.base.paint(),events.engine::acceptable);
 }
 private Site batchAnchor(SharedSourceLease75.Closure close,Target target){
   try{
     if(!batchEnabled()||close==null||!batchTestScope.allows(target)||!close.world().equals(target.world())||!close.placement().equals(target.placement())||
        close.targetX()!=target.x()>>4||close.targetZ()!=target.z()>>4)return null;
     var pos=new BlockPos(target.x(),target.y(),target.z());
     var x=site(Bukkit.getWorld(target.world()),pos);if(x==null||!x.body.placement().equals(target.placement())||
       events.held.contains(x.identity)||menu.configuring(target.placement())||!batchPermission(Bukkit.getPlayer(target.owner()),x.block))return null;
     var tags=x.chunk.persistentDataContainer;var batchKey=BatchFence83.key(pos);
     if(tags.has(BatchFence83.legacy(pos))||tags.has(batchKey)&&!close.op().toString().equals(tags.get(batchKey,PersistentDataType.STRING)))return null;
     var bag=NmsMenuData.read(x.body.root());
     if(!bag.instance().equals(target.bag())||!bag.owner().equals(target.owner())||events.menu.busyBag(bag.instance()))return null;
     // Individual target CAS/closed readers verify the exact phase, digest and current revision.
     return x;
   }catch(RuntimeException|LinkageError denied){return null;}
 }
 private BatchFairIngress87.Host batchHost(){
   return new BatchFairIngress87.Host(){
     public Optional<BatchFairIngress87.Candidate> inspect(GroundRadius62Index.Seen seen){
       return selectBatchCandidate(seen);
     }
     public boolean stillExact(BatchFairIngress87.Candidate c){
       var d=c.origin();
       var observed=new GroundRadius62Index.Seen(d.world(),d.entity(),d.kind()==SourceKind.PUBLIC_ELIGIBLE?null:d.actor(),d.kind(),Bukkit.getCurrentTick());
       return selectBatchCandidate(observed).filter(c::equals).isPresent();
     }
     public boolean exactGroupFits(BatchTarget78.Prepared proposal,NativeChunkRead46.Snap snapshot){
       var x=batchAnchor(proposal.closure(),proposal.target());
       if(x==null||snapshot==null||snapshot.disk()==null||!x.world.getUID().equals(snapshot.world())||
          snapshot.cx()!=x.identity.cx()||snapshot.cz()!=x.identity.cz())return false;
       var data=snapshot.disk().getCompoundOrEmpty("ChunkBukkitValues");
       return Arrays.equals(x.bytes,data.getByteArray(x.identity.key().toString()).orElse(null))&&
         BatchTarget78.entireGroupFits(proposal,x.body,codec,events.engine::acceptable);
     }
   };
 }
 private Optional<BatchFairIngress87.Candidate> selectBatchCandidate(GroundRadius62Index.Seen seen){
   try{
     if(!batchEnabled()||seen==null||!(Bukkit.getEntity(seen.entity()) instanceof Item item)||!available(item)||
        item.getPersistentDataContainer().has(ORIGIN_KEY)||!seen.world().equals(item.getWorld().getUID()))return Optional.empty();
     var point=item.getLocation();for(var a:index.nearby(seen.world(),point.getX(),point.getY(),point.getZ())){if(!batchTestScope.allows(a))continue;
       if(menu.configuring(a.placement())||seen.actor()!=null&&!seen.actor().equals(a.owner())||
          seen.kind()==SourceKind.PUBLIC_ELIGIBLE&&(item.getOwner()!=null||item.getThrower()!=null)||
          seen.kind()==SourceKind.OWNER_THROW&&!a.owner().equals(item.getThrower())||
          item.getOwner()!=null&&!a.owner().equals(item.getOwner()))continue;
       var x=site(point.getWorld(),a.pos());
       if(x==null||!a.equals(anchor(x))||persistedFence(x.chunk,a.pos())||events.held.contains(x.identity))continue;
       var p=Bukkit.getPlayer(a.owner());var claim=sourceClaim(p,x.block,point);if(claim==null)continue;
       var root=x.body.root();var bag=NmsMenuData.read(root);if(events.menu.busyBag(bag.instance()))continue;
       var filter=GroundRadius62Settings.read(codec,root,events.engine::acceptable);
       var loot=CraftItemStack.asNMSCopy(item.getItemStack());
       var target=new Target(a.world(),a.owner(),bag.instance(),a.placement(),bag.revision(),a.pos().getX(),a.pos().getY(),a.pos().getZ(),claim);
       var origin=new Origin(a.world(),a.owner(),item.getOwner(),item.getUniqueId(),seen.kind(),true,point.getX(),point.getY(),point.getZ());
       if(GroundRadius62Core.plan(target,root,origin,loot,filter,codec,events.engine::acceptable).isEmpty())continue;
       return Optional.of(new BatchFairIngress87.Candidate(target,origin,loot.getCount(),GroundRadius62Proof.sample(codec,loot),
           codec.itemTag(loot.copyWithCount(1)),GroundRadius62Proof.rootDigest(codec,root)));
     }
   }catch(RuntimeException|LinkageError denied){}
   return Optional.empty();
 }

 private void recoverBatchPointer(Site x){
   if(!batchEnabled()||x==null||batchReading||Bukkit.getCurrentTick()-nextBatchRecovery<0)return;
   var key=BatchFence83.key(x.identity.position());
   String op=x.chunk.persistentDataContainer.get(key,PersistentDataType.STRING);
   if(op==null)return;
   try{
     UUID id=UUID.fromString(op);int stamp=++batchRecoveryEpoch;
     var world=x.world;
     batchReading=true;nextBatchRecovery=Bukkit.getCurrentTick()+100;
     batchRead.persisted(world,x.identity.cx(),x.identity.cz(),false).whenComplete((snapshot,error)->{
       try{Bukkit.getScheduler().runTask(events.host,()->{
         if(stamp!=batchRecoveryEpoch)return;
         try{
           if(error!=null||snapshot==null||!batchEnabled())return;
           var current=site(world,x.identity.position());
           if(current==null||!x.body.placement().equals(current.body.placement())||
               !op.equals(current.chunk.persistentDataContainer.get(key,PersistentDataType.STRING)))return;
           BatchTarget78.discoveryPointer(snapshot,id,current.identity.position(),current.body.placement(),codec).ifPresent(batch::watch);
         }catch(RuntimeException|LinkageError rejected){}finally{batchReading=false;nextBatchRecovery=Bukkit.getCurrentTick()+20;}
       });}catch(RuntimeException denied){}
     });
   }catch(RuntimeException|LinkageError rejected){batchReading=false;}
 }
 boolean armed(){return events.host.getConfig().getBoolean(ENABLE,false)&&events.access.mode()==GroundAdmission48.Mode.STANDARD;}
 boolean accepting(){return armed()&&!driver.admissionBlocked()&&events.host.getConfig().getBoolean(ACCEPT_NEW,false);}
 private boolean permitted(Player p,Block b){
   return armed()&&p!=null&&p.hasPermission(PERMISSION)&&events.access.player(p)&&events.access.container(p,b);
 }
 private static boolean near(Player p,Block b){return p!=null&&p.getWorld()==b.getWorld()&&p.getEyeLocation().distanceSquared(b.getLocation().add(.5,.5,.5))<=36;}
 // Never infer wilderness from an unavailable or not-fully-loaded Residence.
 private static ResidenceManager claimReader(World world){
   if(Bukkit.getPluginManager().getPlugin("Residence") instanceof Residence res&&res.isEnabled()&&res.isFullyLoaded()&&
      !res.isDisabledWorldListener(world))return res.getResidenceManager();
   return null;
 }
 // A token describes only the drop coordinates, not the bag or the player location.
 // Keep the earlier owned-area token stable so exact existing receipts can settle.
 static String dropClaim(ResidenceManager manager,UUID owner,Location at){
   try{
     if(manager==null||owner==null||at==null||!Double.isFinite(at.getX())||!Double.isFinite(at.getY())||!Double.isFinite(at.getZ()))return null;
     var w=at.getWorld();
     if(w==null||at.getBlockY()<w.getMinHeight()||at.getBlockY()>=w.getMaxHeight()||!w.isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4))return null;
     var c=manager.getByLoc(at); // Residence returns the deepest containing subzone.
     if(c==null)return "wilderness:"+w.getUID();
     if(c.getUniqueId()==null||c.isRented()||c.isSubzoneRented()||!owner.equals(c.getOwnerUUID())||
        !c.containsLoc(at)||c.getSubzoneByLoc(at)!=null)return null;
     // Do not treat a player-named child of a public/let region as unprotected.
     var ancestors=Collections.newSetFromMap(new IdentityHashMap<>());
     for(var q=c;q!=null;q=q.getParent())
       if(!ancestors.add(q)||ancestors.size()>64||q.isServerLand()||q.isRented()||q.isSubzoneRented())return null;
     var area=c.getAreaByLoc(at);
     if(area==null||area.getWorld()!=w||!area.containsLoc(at)||area.getLowLoc()==null||area.getHighLoc()==null)return null;
     var lo=area.getLowLoc();var hi=area.getHighLoc();
     return c.getUniqueId()+":"+owner+":"+c.getCreateTime()+":"+lo.getBlockX()+","+lo.getBlockY()+","+lo.getBlockZ()+":"+hi.getBlockX()+","+hi.getBlockY()+","+hi.getBlockZ();
   }catch(RuntimeException|LinkageError denied){return null;}
 }
 private String sourceClaim(Player p,Block bag,Location at){
   try{
     if(!permitted(p,bag)||at.getWorld()!=bag.getWorld())return null;
     return dropClaim(claimReader(at.getWorld()),p.getUniqueId(),at);
   }catch(RuntimeException|LinkageError denied){return null;}
 }
 private Site site(World w,BlockPos p){
   if(!Bukkit.isPrimaryThread()||!(w instanceof CraftWorld cw)||!events.access.world(w))return null;
   var c=cw.getHandle().getChunkIfLoaded(p.getX()>>4,p.getZ()>>4);if(c==null)return null;
   var b=w.getBlockAt(p.getX(),p.getY(),p.getZ());
   if(events.automationTarget(b)==null||!events.radiusSupportAvailable(b))return null;
   var k=new OriginalGroundBody56.Site(w.getUID(),p);
   var data=c.persistentDataContainer.get(k.key(),PersistentDataType.BYTE_ARRAY);if(data==null)return null;
   return new Site(cw,b,k,c,events.bodies.readAnchored(data,k,events.base.paint()),data);
 }
 /** Future controlled executor seam. No event invokes this method in the current plugin. */
 java.util.Optional<NativeOwnerTerminal78> terminalObserver(Target original,SharedSourceLease75.State state,
      SharedSourceLease75.Closure close,List<Batch74PaperWitness.Member> members,Set<UUID> paid){
   if(!batchEnabled()||original==null||close==null||!original.placement().equals(close.placement())||
      !original.world().equals(close.world())||original.x()>>4!=close.targetX()||original.z()>>4!=close.targetZ())return java.util.Optional.empty();
   var world=Bukkit.getWorld(original.world());
   return NativeOwnerTerminal78.open(world,state,close,members,paid,codec,(claim,m)->{
     if(!claim.equals(close)||!original.owner().equals(m.owner()))return false;
     var site=site(world,new BlockPos(original.x(),original.y(),original.z()));
     if(site==null||!site.body.placement().equals(original.placement()))return false;
     var liveBag=NmsMenuData.read(site.body.root());
     if(!liveBag.instance().equals(original.bag())||!liveBag.owner().equals(original.owner())||
        liveBag.revision()!=Math.incrementExact(original.revision())||events.menu.busyBag(liveBag.instance()))return false;
     var player=Bukkit.getPlayer(original.owner());
     return original.claim().equals(batchClaim(player,site.block,new Location(site.world,m.x(),m.y(),m.z())));
   });
 }
 private Site site(Ticket t){var a=t.target();return site(Bukkit.getWorld(a.world()),new BlockPos(a.x(),a.y(),a.z()));}
 private static NamespacedKey pendingKey(Ticket t){return key(GroundRadius62Proof.pendingKey(t.target()));}
 private static GroundRadius62Proof.Intent pending(Site s,Ticket t){
   var raw=s.chunk.persistentDataContainer.get(pendingKey(t),PersistentDataType.BYTE_ARRAY);
   return raw==null?null:GroundRadius62Proof.readIntent(raw);
 }
 static boolean persistedFence(Chunk chunk,BlockPos pos){return BatchFence83.persistedFence(chunk,pos);}
 static boolean persistedFence(LevelChunk chunk,BlockPos pos){return BatchFence83.persistedFence(chunk,pos);}
 private static GroundRadius62Index.Anchor anchor(Site s){var b=NmsMenuData.read(s.body.root());return new GroundRadius62Index.Anchor(s.world.getUID(),s.identity.position(),s.body.placement(),b.owner());}
 private void indexed(Site s){
   var a=anchor(s);if(GroundRadius62Settings.read(codec,s.body.root(),events.engine::acceptable).enabled())index.track(a);else index.forget(a);
 }
 /** Same method across editions. A bottom-slot click passes an exemplar copy only. */
 GroundRadius62Settings.Result settings(Player player,Block block,UUID placement,long revision,GroundRadius62Settings.Change what,ItemStack example) {
   if(!Bukkit.isPrimaryThread()||!accepting()||!near(player,block)||!permitted(player,block)||claimReader(block.getWorld())==null)throw new IllegalArgumentException("placed range unavailable");
   var s=site(block.getWorld(),new BlockPos(block.getX(),block.getY(),block.getZ()));if(s==null||!placement.equals(s.body.placement())||events.held.contains(s.identity)||
      persistedFence(block.getChunk(),s.identity.position())||!NmsMenuData.read(s.body.root()).owner().equals(player.getUniqueId()))throw new IllegalArgumentException("placement changed");
   var result=GroundRadius62Settings.edit(codec,s.body.root(),revision,what,example,events.engine::acceptable);
   if(result.changed()){
     events.update(player,block,s.body.paint(),placement,result.root(),s.body.root());
     var changed=site(block.getWorld(),s.identity.position());if(changed==null)throw new IllegalStateException("lost placement");
     indexed(changed);
   }
   return result;
 }
 boolean settingsAllowed(Player p,Block b,UUID placement){
   try {
    if(!accepting()||!near(p,b)||!permitted(p,b)||claimReader(b.getWorld())==null)return false;
    var s=site(b.getWorld(),new BlockPos(b.getX(),b.getY(),b.getZ()));
    return s!=null&&placement.equals(s.body.placement())&&!events.held.contains(s.identity)&&
      !persistedFence(b.getChunk(),s.identity.position())&&NmsMenuData.read(s.body.root()).owner().equals(p.getUniqueId());
   }catch(RuntimeException|LinkageError denied){return false;}
 }
 // Display-only diagnostics. settingsAllowed()/settings() remain the sole authorization decisions.
 String settingsDenial(Player p,Block b,UUID placement){
   try{
     if(!armed())return "服务器未开启范围拾取";
     if(!accepting())return "范围拾取暂不接受新设置";
     if(p==null||b==null||!near(p,b))return "请靠近背包再设置";
     if(!p.hasPermission(PERMISSION))return "你没有范围拾取权限";
     if(!events.access.player(p))return "当前世界或状态不能设置范围拾取";
     if(!events.access.container(p,b))return "你没有这里的容器权限";
     var pos=new BlockPos(b.getX(),b.getY(),b.getZ());
     if(!b.getWorld().isChunkLoaded(pos.getX()>>4,pos.getZ()>>4))return "背包区块还没加载";
     if(claimReader(b.getWorld())==null)return "领地保护暂不可用";
     if(persistedFence(b.getChunk(),pos))return "范围拾取在结算，稍后再试";
     if(events.automationTarget(b)==null)return "背包位置已变，请重新打开";
     if(b.getWorld() instanceof CraftWorld nativeWorld){
       var loaded=nativeWorld.getHandle().getChunkIfLoaded(pos.getX()>>4,pos.getZ()>>4);
       if(loaded==null)return "背包区块还没加载";
       if(GroundHopper65Native.quarantined(loaded,pos))return "漏斗正在结算，稍后再试";
     }
     if(!events.radiusSupportAvailable(b))return "背包还没稳固放置，或正在结算";
     var s=site(b.getWorld(),pos);
     if(s==null)return "背包状态未通过校验，请重新打开";
     if(!placement.equals(s.body.placement()))return "背包位置已变，请重新打开";
     if(events.held.contains(s.identity))return "背包正在处理物品，稍后再试";
     if(!NmsMenuData.read(s.body.root()).owner().equals(p.getUniqueId()))return "只有这个背包的所有者能设置范围拾取";
   }catch(RuntimeException|LinkageError denied){/* treat every unavailable detail as a denial */}
   return "状态已变化，请重新打开背包再试";
 }

 // Only the uncancelled player event may bind a missing thrower to an actor.
 // Never synthesize a player from a spatial scan. Keep no strong entity/world reference.
 private record DropWitness(UUID world,UUID actor,int tick,int count,String sample,java.lang.ref.WeakReference<Item> item){}
 private final Map<UUID,DropWitness> witnesses=new LinkedHashMap<>();
 private final Set<UUID> mergedOperations=new HashSet<>();
 // One admission route. Timed items require positive evidence, regular zero-delay items use the same transaction.
 private final boolean earlyEnabled=Boolean.getBoolean("dogbackpacks.rangeEarly124");
 private static final class Flight124{
   final DropWitness proof; final SourceKind kind; final int initial;
   int tick,delay,still;boolean spawned,sawAir;double x,y,z;UUID operation;
   Flight124(DropWitness w,SourceKind k,int d){proof=w;kind=k;initial=delay=d;tick=w.tick-1;}
 }
 private final Map<UUID,Flight124> flights=new LinkedHashMap<>();
 private boolean authentic(Flight124 f,Item i){
   if(i==null||f.proof.item.get()!=i||i.getOwner()!=null||!f.proof.world.equals(i.getWorld().getUID())||
      !i.canPlayerPickup()||i.getPickupDelay()<=0||i.getPickupDelay()>f.initial||batch!=null||!earlyEnabled)return false;
   if(!Objects.equals(i.getThrower(),f.kind==SourceKind.OWNER_THROW?f.proof.actor:null))return false;
   if(!i.getScoreboardTags().isEmpty()||i.getCustomName()!=null)return false;
   var keys=i.getPersistentDataContainer().getKeys();
   return keys.isEmpty()||f.operation!=null&&keys.size()==1&&keys.contains(ORIGIN_KEY);
 }
 private void launch(Item i,UUID actor,SourceKind kind){
   if(!earlyEnabled||batch!=null||!Bukkit.isPrimaryThread()||flights.size()>=64)return;
   try{
    var id=i.getUniqueId();if(flights.remove(id)!=null)return;
    int delay=kind==SourceKind.OWNER_THROW?40:10;
    if(i.getPickupDelay()!=delay||i.getOwner()!=null||!NativeDrop124.from(kind,kind==SourceKind.PUBLIC_ELIGIBLE))return;
    int count=0;for(var v:flights.values())if(Objects.equals(v.proof.actor,actor)&&++count>=(actor==null?16:8))return;
    var w=witnesses.get(id);
    if(kind!=SourceKind.OWNER_THROW){
     var loot=CraftItemStack.asNMSCopy(i.getItemStack());if(!safeItem(loot,events.engine::acceptable))return;
     w=new DropWitness(i.getWorld().getUID(),actor,Bukkit.getCurrentTick(),loot.getCount(),GroundRadius62Proof.sample(codec,loot),new java.lang.ref.WeakReference<>(i));
    }
    if(w==null||w.tick!=Bukkit.getCurrentTick()||!Objects.equals(w.actor,actor)||w.item.get()!=i)return;
    var f=new Flight124(w,kind,delay);f.spawned=kind==SourceKind.PUBLIC_ELIGIBLE;
    if(authentic(f,i))flights.put(id,f);
   }catch(RuntimeException|LinkageError unavailable){}
 }
 private void spawned(Item i,boolean observed){
   if(!earlyEnabled||batch!=null||!Bukkit.isPrimaryThread())return;
   try{
    var f=flights.get(i.getUniqueId());
    if(f==null){if(observed)launch(i,null,SourceKind.PUBLIC_ELIGIBLE);return;}
    if(f.spawned||!authentic(f,i)||i.getPickupDelay()!=f.initial||f.proof.tick!=Bukkit.getCurrentTick()||
       !NativeDrop124.from(f.kind,true))flights.remove(i.getUniqueId());
    else f.spawned=true;
   }catch(RuntimeException|LinkageError denied){flights.clear();}
 }
 private boolean track(Flight124 f,int now){
   var i=f.proof.item.get();
   if(!f.spawned||!authentic(f,i)||!i.isValid()||i.isDead()||now-f.tick!=1||Integer.toUnsignedLong(now-f.proof.tick)>=f.initial||
      !(i.getPickupDelay()==f.delay-1||now==f.proof.tick&&i.getPickupDelay()==f.initial))return false;
   var at=i.getLocation();double x=at.getX(),y=at.getY(),z=at.getZ();
   boolean grounded=i.isOnGround();if(!grounded)f.sawAir=true;
   f.still=grounded?(f.still>0&&Math.abs(f.x-x)<.0003&&Math.abs(f.y-y)<.0003&&Math.abs(f.z-z)<.0003?f.still+1:1):0;
   f.x=x;f.y=y;f.z=z;f.tick=now;f.delay=i.getPickupDelay();return true;
 }
 private void trackFlights(){
   if(flights.isEmpty())return;
   try{
    int now=Bukkit.getCurrentTick(); Flight124 edge=null;
    for(var it=flights.values().iterator();it.hasNext();){
     var f=it.next();
     if(!track(f,now)){it.remove();continue;}
     if(edge==null&&f.sawAir&&f.still==2&&f.operation==null)edge=f;
    }
    // Already visiting these exact entities for the existing two-sample proof.
    // Do not enumerate bags, bodies or entities to discover a landing.
    if(edge!=null&&active.isEmpty()&&accepting()){
     var i=edge.proof.item.get(); if(i==null)return;
     var s=new GroundRadius62Index.Seen(edge.proof.world,i.getUniqueId(),edge.proof.actor,edge.kind,edge.proof.tick);
     if(index.takeLanding(s,now)!=null){
      boolean admitted=false;
      try{
       boolean ready=Bukkit.getEntity(s.entity())==i&&early(i,s,null);
       if(driver.timing.enabled()){var at=i.getLocation();driver.timing.observe(s,at.getX(),at.getY(),at.getZ(),i.getPickupDelay(),ready,now);}
       if(ready)admitted=attempt(s,i);
      }finally{if(!admitted)index.retry(s,now);}
      if(admitted){witnesses.remove(s.entity());driver.pulse();}
     }
    }
   }
   catch(RuntimeException|LinkageError denied){flights.clear();}
 }
 private boolean currentFlight(Item i,Flight124 f){
   if(f==null||!f.spawned||f.still<2||!authentic(f,i)||!physical(i)||!accepting()||
      Integer.toUnsignedLong(Bukkit.getCurrentTick()-f.tick)>1||!(i.getPickupDelay()==f.delay||Bukkit.getCurrentTick()-f.tick==1&&i.getPickupDelay()==f.delay-1))return false;
   var at=i.getLocation();
   if(Math.abs(at.getX()-f.x)>=.0003||Math.abs(at.getY()-f.y)>=.0003||Math.abs(at.getZ()-f.z)>=.0003)return false;
   var s=CraftItemStack.asNMSCopy(i.getItemStack());
   return f.proof.count==s.getCount()&&f.proof.sample.equals(GroundRadius62Proof.sample(codec,s));
 }
 private boolean early(Item i,GroundRadius62Index.Seen s,Target t){
   if(!earlyEnabled||!s.entity().equals(i.getUniqueId()))return false;
   var f=flights.get(s.entity());
   return f!=null&&f.operation==null&&f.kind==s.kind()&&f.proof.tick==s.tick()&&f.proof.world.equals(s.world())&&
    Objects.equals(f.proof.actor,s.actor())&&(f.kind!=SourceKind.OWNER_THROW||f.proof==witnesses.get(s.entity()))&&
    (t==null||t.world().equals(s.world())&&(s.actor()==null||t.owner().equals(s.actor())))&&currentFlight(i,f);
 }
 private boolean bindEarly(Item i,GroundRadius62Index.Seen s,Ticket t){
   if(available(i))return true;
   if(!early(i,s,t.target())||s.kind()!=t.origin().kind())return false;
   flights.get(s.entity()).operation=t.operation();return true;
 }
 private boolean debitReady(Item i,Ticket t){
   if(available(i))return true;
   if(!earlyEnabled)return false;
   var a=active.get(t.operation());var f=flights.get(i.getUniqueId());
   return a!=null&&a.fresh&&a.t.equals(t)&&f!=null&&f.kind==t.origin().kind()&&t.operation().equals(f.operation)&&
     (f.proof.actor==null||f.proof.actor.equals(t.target().owner()))&&currentFlight(i,f);
 }

 private void rememberDrop(Item item,Player player){
   var id=item.getUniqueId();var actor=player.getUniqueId();var w=item.getWorld();
   if(player.getWorld()!=w||item.getOwner()!=null||item.getThrower()!=null&&!actor.equals(item.getThrower()))return;
   if(witnesses.size()>=GroundRadius62Index.TOTAL_PENDING&&!witnesses.containsKey(id))return;
   var s=CraftItemStack.asNMSCopy(item.getItemStack());
   if(!safeItem(s,events.engine::acceptable))return;
   String sample=GroundRadius62Proof.sample(codec,s);
   var prior=witnesses.get(id);
   if(prior!=null){
      if(prior.item.get()!=item||!prior.actor.equals(actor)||!prior.world.equals(w.getUID())||
         prior.count!=s.getCount()||!prior.sample.equals(sample))witnesses.remove(id);
      return; // duplicate notifications cannot renew or replace the witness
   }
   witnesses.put(id,new DropWitness(w.getUID(),actor,Bukkit.getCurrentTick(),s.getCount(),sample,new java.lang.ref.WeakReference<>(item)));
 }
 private boolean witnessed(GroundRadius62Index.Seen seen,Item item,UUID owner,ItemStack loot){
   var w=witnesses.get(seen.entity());
   return w!=null&&w.tick==seen.tick()&&Integer.toUnsignedLong(Bukkit.getCurrentTick()-w.tick)<=GroundRadius62Index.MAX_AGE&&
     seen.kind()==SourceKind.OWNER_THROW&&owner.equals(seen.actor())&&owner.equals(w.actor)&&
     w.world.equals(seen.world())&&w.world.equals(item.getWorld().getUID())&&seen.entity().equals(item.getUniqueId())&&
     w.item.get()==item&&item.getOwner()==null&&item.getThrower()==null&&w.count==loot.getCount()&&
     w.sample.equals(GroundRadius62Proof.sample(codec,loot));
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void playerDrop(PlayerDropItemEvent e){
   var item=e.getItemDrop();var player=e.getPlayer();
   if(!observe(item,player.getUniqueId(),SourceKind.OWNER_THROW)||batch!=null)return;
   try{rememberDrop(item,player);launch(item,player.getUniqueId(),SourceKind.OWNER_THROW);}catch(RuntimeException|LinkageError denied){witnesses.remove(item.getUniqueId());}
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void mined(BlockDropItemEvent e){if(e.getItems().size()<=24)for(var e1:e.getItems())if(observe(e1,e.getPlayer().getUniqueId(),SourceKind.OWNER_MINED))launch(e1,e.getPlayer().getUniqueId(),SourceKind.OWNER_MINED);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void spawn(ItemSpawnEvent e){var item=e.getEntity();boolean observed=item.getOwner()==null&&item.getThrower()==null&&observe(item,null,SourceKind.PUBLIC_ELIGIBLE);spawned(item,observed);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void merge(ItemMergeEvent e){
   int now=Bukkit.getCurrentTick();index.invalidate(e.getEntity().getUniqueId(),now);index.invalidate(e.getTarget().getUniqueId(),now);
   UUID left=e.getEntity().getUniqueId(),right=e.getTarget().getUniqueId();
   witnesses.remove(left);witnesses.remove(right);flights.remove(left);flights.remove(right);
   if(batch==null)for(var a:active.values()){
     var o=a.t.origin();
     if(a.fresh&&o.world().equals(e.getEntity().getWorld().getUID())&&
        (o.entity().equals(left)||o.entity().equals(right)))mergedOperations.add(a.t.operation());
   }
 }
 // Wait for vanilla to finish its merge. Never edit a stack or infer payment from absence.
 private void reconsiderMerged(){
   for(var id:List.copyOf(mergedOperations)){
     var a=active.get(id);
     if(a==null||!a.fresh){mergedOperations.remove(id);continue;}
     try{
       var t=a.t;var x=site(t);
       if(x==null||!x.body.placement().equals(t.target().placement())||!events.held.contains(x.identity))continue;
       if(cancelFresh(x,t,a.sample))mergedOperations.remove(id);
     }catch(RuntimeException|LinkageError unavailable){/* retain the existing fence */}
   }
 }
 private boolean observe(Item item,UUID player,SourceKind kind){
   if(!accepting()||!events.access.world(item.getWorld()))return false;
   var l=item.getLocation();return index.observe(new GroundRadius62Index.Seen(item.getWorld().getUID(),item.getUniqueId(),player,kind,Bukkit.getCurrentTick()),l.getX(),l.getY(),l.getZ());
 }
 @EventHandler public void unload(ChunkUnloadEvent e){var c=e.getChunk();forgetChunk(c.getWorld().getUID(),c.getX(),c.getZ());for(var a:List.copyOf(active.values())){var t=a.t().target();if(c.getWorld().getUID().equals(t.world())&&(t.x()>>4)==c.getX()&&(t.z()>>4)==c.getZ()){mergedOperations.remove(a.t().operation());active.remove(a.t().operation());events.held.remove(new OriginalGroundBody56.Site(t.world(),new BlockPos(t.x(),t.y(),t.z())));}}}
 @EventHandler public void load(ChunkLoadEvent e){if(armed()||batchEnabled())discover(e.getChunk());}
 @EventHandler public void loadedEntities(EntitiesLoadEvent e){
   // Recovery of released receipt after overlap unlock only; no scans of unstamped worlds.
   if(!armed()||!events.access.world(e.getWorld()))return;
   for(var n:e.getEntities())if(n instanceof Marker m&&m.getPersistentDataContainer().has(RELEASE_KEY)&&m.getPersistentDataContainer().has(RECEIPT_INTENT)){
     try{var data=m.getPersistentDataContainer().get(RECEIPT_INTENT,PersistentDataType.BYTE_ARRAY);var i=GroundRadius62Proof.readIntent(data);
       if(m.getUniqueId().equals(i.ticket().operation()))recover(i,true);
     }catch(RuntimeException|LinkageError denied){}
     if(active.size()>=MAX_ACTIVE)break;
   }
 }
 // Bounded, loaded-only recheck of body keys. Never store a cached owner or permission.
 private record Probe(UUID world,BlockPos pos){}
 private record RetrySite(int due,int attempt){}
 private final LinkedHashMap<Probe,RetrySite> rediscovery=new LinkedHashMap<>();
 private void defer(UUID world,BlockPos pos){
   if(batch==null&&rediscovery.size()<256)
     rediscovery.putIfAbsent(new Probe(world,pos.immutable()),new RetrySite(Bukkit.getCurrentTick()+5,0));
 }
 private void forgetChunk(UUID world,int x,int z){
   rediscovery.keySet().removeIf(k->world.equals(k.world)&&k.pos.getX()>>4==x&&k.pos.getZ()>>4==z);
   index.unload(world,x,z);
 }
 private boolean loadedBody(World w,BlockPos p){
   if(!(w instanceof CraftWorld cw)||!w.isChunkLoaded(p.getX()>>4,p.getZ()>>4))return false;
   var c=cw.getHandle().getChunkIfLoaded(p.getX()>>4,p.getZ()>>4);
   return c!=null&&c.persistentDataContainer.has(new OriginalGroundBody56.Site(w.getUID(),p).key());
 }
 private void attachLoaded(Site s){
   indexed(s);recoverBatchPointer(s);
   byte[] raw=s.chunk.persistentDataContainer.get(key(GroundRadius62Proof.PENDING+Long.toUnsignedString(s.identity.position().asLong(),36)),PersistentDataType.BYTE_ARRAY);
   if(raw!=null&&armed())recover(GroundRadius62Proof.readIntent(raw),false);
 }
 private void retryDiscovery(int now){
   int budget=2;
   for(var entry:List.copyOf(rediscovery.entrySet())){
     var key=entry.getKey();var state=entry.getValue();
     if(now-state.due<0)continue;
     if(budget--==0)break;
     rediscovery.remove(key);
     try{
       var w=Bukkit.getWorld(key.world);
       if(w==null||!w.isChunkLoaded(key.pos.getX()>>4,key.pos.getZ()>>4))continue;
       if(events.access.world(w)){
         var s=site(w,key.pos);
         if(s!=null){attachLoaded(s);continue;}
       }
     }catch(RuntimeException|LinkageError unavailable){/* bounded retry below */}
     if(state.attempt<11)rediscovery.putIfAbsent(key,new RetrySite(now+(10<<Math.min(3,state.attempt)),state.attempt+1));
   }
 }
 void discover(Chunk c){
   if(!events.access.world(c.getWorld()))return;
   int visited=0;
   for(var k:c.getPersistentDataContainer().getKeys()){
     String n=k.toString();
     try{
       String prefix="dogbackpacks:native_ground_body56_";
       if(!n.startsWith(prefix))continue;
       if(++visited>GroundRadius62Index.ANCHORS_PER_CHUNK)break;
       var p=BlockPos.of(Long.parseUnsignedLong(n.substring(prefix.length()),36));if((p.getX()>>4)!=c.getX()||(p.getZ()>>4)!=c.getZ())continue;
       try{
         var s=site(c.getWorld(),p);if(s==null){defer(c.getWorld().getUID(),p);continue;}
         attachLoaded(s);rediscovery.remove(new Probe(c.getWorld().getUID(),p));
       }catch(RuntimeException|LinkageError unavailable){defer(c.getWorld().getUID(),p);}
     }catch(RuntimeException|LinkageError denied){}
   }
 }
 private void recover(GroundRadius62Proof.Intent i,boolean maybeClosing){
   var t=i.ticket();var x=site(t);if(x==null||!x.body.placement().equals(t.target().placement())||active.size()>=MAX_ACTIVE||active.containsKey(t.operation()))return;
   // Reattach the durable fence even when owner/claim is unavailable; the driver calls live before every advancing step.
   var pending=pending(x,t);boolean closing=pending!=null?pending.stage()==Stage.CLOSING:maybeClosing;
   if(pending==null&&!closing||pending!=null&&(!pending.ticket().equals(t)||!pending.sample().equals(i.sample())))return;
   if(events.menu.busyBag(t.target().bag())||!events.held.add(x.identity))return;
   active.put(t.operation(),new Active(t,i.sample(),false,Bukkit.getCurrentTick()));
   driver.submit(t,i.sample(),closing); // Retain the exact loaded watch if the bounded driver queue is temporarily full.
 }
 private void backfill(){
   var a=index.nextCoverage();if(a==null)return;
   var x=site(Bukkit.getWorld(a.world()),a.pos());
   if(x==null){
     if(confirmedAbsent(a))index.forget(a);
     return; // no transfer on an unavailable site, allow the next coverage turn
   }
   if(!a.equals(anchor(x))){index.forget(a);return;}
   recoverBatchPointer(x);
   var p=Bukkit.getPlayer(a.owner());if(p==null||!permitted(p,x.block)||events.held.contains(x.identity))return;
   var filter=GroundRadius62Settings.read(codec,x.body.root(),events.engine::acceptable);
   if(!filter.enabled()){index.forget(a);return;}
   var claims=claimReader(x.world);if(claims==null)return;
   var materials=new HashSet<net.minecraft.world.item.Item>();for(var sample:filter.samples())materials.add(sample.getItem());
   var out=new ArrayList<net.minecraft.world.entity.item.ItemEntity>();var pt=x.identity.position();
   double cx=pt.getX()+.5,cy=pt.getY()+.5,cz=pt.getZ()+.5;
   var area=new net.minecraft.world.phys.AABB(cx-HORIZONTAL_RADIUS,cy-VERTICAL_LIMIT,cz-HORIZONTAL_RADIUS,cx+HORIZONTAL_RADIUS,Math.nextUp(cy+VERTICAL_LIMIT),cz+HORIZONTAL_RADIUS);
   var page=index.pages.next(a);
   // The Paper AABB remains scoped to the already loaded spatial index. The native predicate does not inspect item NBT,
   // call Bukkit hooks or do claim lookups. The returned batch is always capped before exact checks.
   x.world.getHandle().getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(net.minecraft.world.entity.item.ItemEntity.class),area,
      n->page.matches(n.getId())&&(materials.isEmpty()||materials.contains(n.getItem().getItem()))&&
         within(pt.getX(),pt.getY(),pt.getZ(),n.getX(),n.getY(),n.getZ()),out,GroundRadius71Pages.PAGE_SIZE);
   index.pages.finish(a,page,out.size());
   for(var n:out){
      if(!(n.getBukkitEntity() instanceof Item item)||!available(item))continue;
      UUID thrower=item.getThrower(),owner=item.getOwner();
      if(owner!=null&&!a.owner().equals(owner)||thrower==null&&owner!=null||thrower!=null&&!a.owner().equals(thrower))continue;
      if(!filter.allows(n.getItem())||!safeItem(n.getItem(),events.engine::acceptable)||dropClaim(claims,a.owner(),item.getLocation())==null)continue;
      observe(item,thrower,thrower==null?SourceKind.PUBLIC_ELIGIBLE:SourceKind.OWNER_THROW);
   }
 }
 // Presence is a reason to retry only. Never load a chunk or use a body key as permission.
 private static boolean confirmedAbsent(GroundRadius62Index.Anchor a){
   var world=Bukkit.getWorld(a.world());
   if(world==null)return true;
   if(!(world instanceof CraftWorld cw))return false;
   var p=a.pos();var c=cw.getHandle().getChunkIfLoaded(p.getX()>>4,p.getZ()>>4);
   return c!=null&&!c.persistentDataContainer.has(new OriginalGroundBody56.Site(a.world(),p).key());
 }
 /** Index only the exact authoritative live placement, never a synthetic event or tick-delayed guess. */
 void refresh(Block b){
   if(!armed()||b==null)return;
   try{
     var pos=new BlockPos(b.getX(),b.getY(),b.getZ());
     var at=site(b.getWorld(),pos);
     if(at!=null)indexed(at);
     else if(loadedBody(b.getWorld(),pos))defer(b.getWorld().getUID(),pos);
   }catch(RuntimeException|LinkageError unavailable){}
 }
 private void retryActive(int now){
   for(var a:List.copyOf(active.values())){
     var t=a.t();var x=site(t);if(x==null)continue;
     if(a.fresh()&&Integer.toUnsignedLong(now-a.ticks())>=240&&Bukkit.getEntity(t.operation())==null&&cancelFresh(x,t,a.sample()))continue;
     if(live(t)){var persisted=pending(x,t);driver.submit(t,a.sample(),persisted==null||persisted.stage()==Stage.CLOSING);}
   }
 }
 private int lastWatchReport;
 private boolean watchSeen,admissionWasOpen;
 private void watchSettlements(int now){
   boolean admission=accepting(), transition=!watchSeen||admission!=admissionWasOpen;
   admissionWasOpen=admission;
   if(!transition&&Integer.toUnsignedLong(now-lastWatchReport)<1200)return;
   lastWatchReport=now;watchSeen=true;
   // Only tracked rows in loaded chunks. Never use these numbers to clear a fence or claim offline finality.
   int pending=0,slow=0,ownerAbsent=0,unavailable=0,prepared=0,credited=0,closing=0;
   for(var w:active.values()){
      var t=w.t();pending++;
      if(Integer.toUnsignedLong(now-w.ticks())>=600)slow++;
      if(Bukkit.getPlayer(t.target().owner())==null)ownerAbsent++;
      try{
         var at=site(t);var p=at==null?null:pending(at,t);
         if(p==null||!t.equals(p.ticket())||!w.sample().equals(p.sample()))unavailable++;
         else if(p.stage()==Stage.PREPARED)prepared++;else if(p.stage()==Stage.CREDITED)credited++;else if(p.stage()==Stage.CLOSING)closing++;else unavailable++;
      }catch(RuntimeException|LinkageError unknown){unavailable++;}
   }
   if(!transition&&slow==0&&(admission||pending==0))return;
   var msg="Backpack range settlement monitor (loaded watches only): admission="+(admission?"open":"drain")+
      ", tracked="+pending+", stale="+slow+", owner-unavailable="+ownerAbsent+", proof-unavailable="+unavailable+
      ", PREPARED="+prepared+", CREDITED="+credited+", CLOSING="+closing+
      ". Zero tracked is not proof of a complete drain; no ownership or fence was changed.";
   if(slow>0||unavailable>0)events.host.getLogger().warning(msg);else events.host.getLogger().info(msg);
 }
 void pulse(){
   if(!armed()&&batch==null)return;
   int now=Bukkit.getCurrentTick();
   watchSettlements(now);
   if(armed()){
      if(batch==null){
        if(driver.timing.enabled())driver.timing.emit(now,events.host.getLogger());
        witnesses.values().removeIf(w->w.item.get()==null||Integer.toUnsignedLong(now-w.tick)>GroundRadius62Index.MAX_AGE);
        retryDiscovery(now);
        reconsiderMerged();
      }
      driver.pulse();
      if(now-nextRetry>=0){nextRetry=now+80;retryActive(now);}
   }
   if(batch!=null){
     if(batchReading&&now-nextBatchRecovery>=0){++batchRecoveryEpoch;batchReading=false;}
     if(!batchEnabled()){batch.stopAdmitting();return;}
     boolean admit=batchNewAllowed();
     if(admit)batch.startAdmitting();else batch.stopAdmitting();
     batch.pulse(now);
     if(now-nextCoverage>=0){nextCoverage=now+20;if(admit)backfill();else probeBatchRecovery();}
     if(admit){
       var page=index.poll(now);batchIngress.page(page,now);
       for(var seen:page)index.retry(seen,now);
     }
     return;
   }
   if(!accepting())return;
   if(now-nextCoverage>=0){nextCoverage=now+20;backfill();}
   drain(now);
 }
 @Override public void nextReady(){
   if(batch==null&&accepting())drain(Bukkit.getCurrentTick());
 }
 @EventHandler(priority=EventPriority.MONITOR)
 public void endRangeTick(com.destroystokyo.paper.event.server.ServerTickEndEvent event){
   trackFlights();driver.endTick();
 }
 private boolean wakePending;
 private void drain(int now){
   boolean admitted=false;
   int wait=5;
   for(var s:index.poll(now)){
      try{
       if(!(Bukkit.getEntity(s.entity()) instanceof Item item)||!item.isValid()||!s.world().equals(item.getWorld().getUID())){
         witnesses.remove(s.entity());continue;
       }
       if(item.getOwner()!=null||item.getThrower()!=null&&!item.getThrower().equals(s.actor()))witnesses.remove(s.entity());
       boolean ready=available(item)||early(item,s,null);
       if(driver.timing.enabled()){var loc=item.getLocation();driver.timing.observe(s,loc.getX(),loc.getY(),loc.getZ(),item.getPickupDelay(),ready,now);}
       if(!ready){
         int delay=item.getPickupDelay();if(delay>0&&delay<wait)wait=delay;
         index.retry(s,now);continue;
       }
       if(attempt(s,item)){admitted=true;witnesses.remove(s.entity());}else index.retry(s,now);
      }catch(RuntimeException|LinkageError denied){}
   }
   if(admitted)driver.pulse();
   else if(wait<5&&!wakePending&&active.isEmpty()){
     // One bounded early check for a known pickup-delay expiry before the next poll.
     // Re-run all checks. Never write or decrement the vanilla delay.
     wakePending=true;
     Bukkit.getScheduler().runTaskLater(events.host,()->{
       try{if(active.isEmpty())nextReady();}finally{wakePending=false;}
     },wait);
   }
 }
 private static boolean available(Item i){return i.getPickupDelay()<=0&&physical(i);}
 private static boolean physical(Item i){
   return BatchFence83.unpinned(i)&&i.isValid()&&!i.isDead()&&i.canPlayerPickup()&&i.isOnGround()&&i.hasGravity()&&!i.isInWater()&&
     !i.isInsideVehicle()&&!i.isInvulnerable()&&i.willAge()&&settledMotion(i);
 }
 private static boolean settledMotion(Item i){
   var v=i.getVelocity();
   if(v.lengthSquared()<=.008)return true;
   // ItemEntity.tick applies gravity before the 4-tick floor movement gate.
   // On solid ground the third skipped move can report exactly -3 * 0.04
   // with no displacement. Only accept this narrow downward stationary case.
   return Math.abs(v.getY()+.12)<=1e-9&&v.getX()*v.getX()+v.getZ()*v.getZ()<=1e-12;
 }
 private boolean attempt(GroundRadius62Index.Seen seen,Item item){
   if(active.size()>=MAX_ACTIVE)return false;
   if(earlyEnabled)for(var busy:active.values())if(busy.t.origin().entity().equals(seen.entity()))return false;
   var point=item.getLocation();for(var a:index.nearby(point.getWorld().getUID(),point.getX(),point.getY(),point.getZ())){
    if(menu.configuring(a.placement())||seen.actor()!=null&&!seen.actor().equals(a.owner()))continue;
    if(seen.kind()==SourceKind.PUBLIC_ELIGIBLE&&(item.getOwner()!=null||item.getThrower()!=null))continue;
    boolean needsWitness=seen.kind()==SourceKind.OWNER_THROW&&item.getThrower()==null;
    if(seen.kind()==SourceKind.OWNER_THROW&&!needsWitness&&!a.owner().equals(item.getThrower()))continue;
    if(item.getOwner()!=null&&!a.owner().equals(item.getOwner()))continue;
    var x=site(point.getWorld(),a.pos());if(x==null||!a.equals(anchor(x))||persistedFence(x.block.getChunk(),a.pos())||events.held.contains(x.identity))continue;
    var p=Bukkit.getPlayer(a.owner());var claim=sourceClaim(p,x.block,point);if(claim==null)continue;
    var root=x.body.root();var bag=NmsMenuData.read(root);if(events.menu.busyBag(bag.instance()))continue;
    var filter=GroundRadius62Settings.read(codec,root,events.engine::acceptable);
    var loot=CraftItemStack.asNMSCopy(item.getItemStack());
    var k=new Target(a.world(),a.owner(),bag.instance(),a.placement(),bag.revision(),a.pos().getX(),a.pos().getY(),a.pos().getZ(),claim);
    if(!available(item)&&!early(item,seen,k))continue;
    if(needsWitness&&!witnessed(seen,item,a.owner(),loot))continue;
    // Keep OWNER_THROW in the index. Only the exact actor's bag can reach this point.
    // The existing unowned-item proof binds this actor and requires both Thrower
    // and Owner absent on disk and live. No ownership flags are written to the item.
    var proofKind=needsWitness?SourceKind.PUBLIC_ELIGIBLE:seen.kind();
    var o=new Origin(a.world(),a.owner(),item.getOwner(),item.getUniqueId(),proofKind,true,point.getX(),point.getY(),point.getZ());
    var plan=GroundRadius62Core.plan(k,root,o,loot,filter,codec,events.engine::acceptable);if(plan.isEmpty())continue;
    var pp=plan.get();var t=new Ticket(UUID.randomUUID(),k,o,pp.amount(),pp.beforeDigest(),pp.afterDigest());
    String sample=GroundRadius62Proof.sample(codec,loot);
    // Reject oversized root/intent before mutating either endpoint; never reserve if target cannot store the entire stack.
    events.bodies.bytes(new OriginalGroundBody56.Body(x.identity,x.body.paint(),a.placement(),pp.after()));
    var prepared=GroundRadius62Proof.intent(t,sample,Stage.PREPARED,codec.itemTag(loot.copyWithCount(1)));
    if(!events.held.add(x.identity))continue;
    boolean installed=false;
    try{
      if(!bindEarly(item,seen,t)||!atOrigin(item,x.world,o)||!withinSource(k,item.getLocation())||!claim.equals(sourceClaim(p,x.block,item.getLocation()))||!Arrays.equals(x.bytes,x.chunk.persistentDataContainer.get(x.identity.key(),PersistentDataType.BYTE_ARRAY)))return false;
      if(needsWitness&&!witnessed(seen,item,a.owner(),CraftItemStack.asNMSCopy(item.getItemStack())))return false;
      item.getPersistentDataContainer().set(ORIGIN_KEY,PersistentDataType.STRING,GroundRadius62Proof.originProvenance(o,sample));
      var pd=x.chunk.persistentDataContainer;pd.set(pendingKey(t),PersistentDataType.BYTE_ARRAY,prepared);x.chunk.markUnsaved();installed=true;
      active.put(t.operation(),new Active(t,sample,true,Bukkit.getCurrentTick()));if(driver.submit(t,sample))return true; cancelFresh(x,t,sample);return false;
    }finally{if(!installed)events.held.remove(x.identity);}
   }
   return false;
 }

 private Location origin(CraftWorld w,Origin o){return new Location(w,o.x(),o.y(),o.z());}
 private static boolean atOrigin(org.bukkit.entity.Entity e,CraftWorld w,Origin o){
   return e!=null&&e.isValid()&&e.getWorld()==w&&e.getLocation().distanceSquared(new Location(w,o.x(),o.y(),o.z()))<0.000001;
 }
 private static boolean withinSource(Target t,Location loc){return within(t.x(),t.y(),t.z(),loc.getX(),loc.getY(),loc.getZ());}
 private boolean liveItem(Item item,Site x,Ticket t,String sample){
   var o=t.origin();
   if(!atOrigin(item,x.world,o)||!withinSource(t.target(),item.getLocation())||!t.target().claim().equals(sourceClaim(Bukkit.getPlayer(t.target().owner()),x.block,item.getLocation()))||!debitReady(item,t)||!o.entity().equals(item.getUniqueId())||!Objects.equals(o.reserved(),item.getOwner()))return false;
   if(o.kind()==SourceKind.OWNER_THROW&&!o.actor().equals(item.getThrower()))return false;
   if(o.kind()==SourceKind.PUBLIC_ELIGIBLE&&(item.getThrower()!=null||item.getOwner()!=null))return false;
   var s=CraftItemStack.asNMSCopy(item.getItemStack());
   return GroundRadius62Core.safeItem(s,events.engine::acceptable)&&s.getCount()==t.amount()&&
     sample.equals(GroundRadius62Proof.sample(codec,s))&&GroundRadius62Proof.originProvenance(o,sample).equals(item.getPersistentDataContainer().get(ORIGIN_KEY,PersistentDataType.STRING));
 }
 private Marker marker(Site x,Ticket t,String sample){
   var entity=Bukkit.getEntity(t.operation());
   if(!(entity instanceof Marker m)||!atOrigin(m,x.world,t.origin())||
      !GroundRadius62Proof.receipt(t,sample).equals(m.getPersistentDataContainer().get(RECEIPT_KEY,PersistentDataType.STRING)))return null;
   return m;
 }
 @Override public boolean live(Ticket t){
   try{
    var current=active.get(t.operation());if(!armed()||current==null||!current.t.equals(t))return false;
    var x=site(t);if(x==null||!events.held.contains(x.identity)||!x.body.placement().equals(t.target().placement()))return false;
    var b=NmsMenuData.read(x.body.root());
    if(!b.instance().equals(t.target().bag())||!b.owner().equals(t.target().owner())||events.menu.busyBag(b.instance()))return false;
    var p=Bukkit.getPlayer(b.owner());return t.target().claim().equals(sourceClaim(p,x.block,origin(x.world,t.origin())));
   }catch(RuntimeException|LinkageError denied){return false;}
 }
 @Override public OriginalGroundBody56.Paint paint(Ticket t){var x=site(t);return x==null?null:x.body.paint();}
 private boolean cancelFresh(Site x,Ticket t,String sample){
   var a=active.get(t.operation());var p=pending(x,t);
   if(a==null||!a.fresh||p==null||p.stage()!=Stage.PREPARED||!t.equals(p.ticket())||!sample.equals(p.sample())||
      Bukkit.getEntity(t.operation())!=null||!t.before().equals(GroundRadius62Proof.rootDigest(codec,x.body.root())))return false;
   x.chunk.persistentDataContainer.remove(pendingKey(t));x.chunk.markUnsaved();active.remove(t.operation());releaseView(x);return true;
 }
 @Override public boolean debit(Ticket t,String sample){
   var x=site(t);if(x==null||!live(t))return false;
   var p=pending(x,t);
   if(p==null||p.stage()!=Stage.PREPARED||!p.ticket().equals(t)||!p.sample().equals(sample)||p.exemplar()==null||
      Bukkit.getEntity(t.operation())!=null||!t.before().equals(GroundRadius62Proof.rootDigest(codec,x.body.root())))return false;
   if(!(Bukkit.getEntity(t.origin().entity()) instanceof Item item)||!liveItem(item,x,t,sample)){cancelFresh(x,t,sample);return false;}
   // Receipt and source occupy the same native entity chunk. Both are evaluated in one owner tick.
   var l=origin(x.world,t.origin());
   var raw=new net.minecraft.world.entity.Marker(EntityTypes.MARKER,x.world.getHandle());
   raw.setUUID(t.operation());raw.setPos(l.getX(),l.getY(),l.getZ());
   var pd=raw.getBukkitEntity().getPersistentDataContainer();
   pd.set(RECEIPT_KEY,PersistentDataType.STRING,GroundRadius62Proof.receipt(t,sample));
   pd.set(RECEIPT_INTENT,PersistentDataType.BYTE_ARRAY,GroundRadius62Proof.intent(t,sample,Stage.PREPARED,p.exemplar()));
   if(!x.world.getHandle().addFreshEntity(raw)||marker(x,t,sample)==null)return false;
   if(!live(t)||!liveItem(item,x,t,sample)){raw.discard();return false;}
   active.put(t.operation(),new Active(t,sample,false,Bukkit.getCurrentTick()));
   item.remove();return !item.isValid()&&marker(x,t,sample)!=null;
 }
 @Override public boolean credit(Ticket t,String sample){
   var x=site(t);if(x==null||!live(t)||Bukkit.getEntity(t.origin().entity())!=null)return false;
   var m=marker(x,t,sample);if(m==null||m.getPersistentDataContainer().has(RELEASE_KEY))return false;
   var p=pending(x,t);if(p==null||!p.ticket().equals(t)||p.stage()!=Stage.PREPARED||!p.sample().equals(sample)||p.exemplar()==null)return false;
   var exact=codec.decodeItem(p.exemplar());if(exact.getCount()!=1||!sample.equals(GroundRadius62Proof.sample(codec,exact)))return false;
   var current=x.body.root();var filter=GroundRadius62Settings.read(codec,current,events.engine::acceptable);
   var plan=GroundRadius62Core.plan(t.target(),current,t.origin(),exact.copyWithCount(t.amount()),filter,codec,events.engine::acceptable).orElseThrow();
   if(!plan.beforeDigest().equals(t.before())||!plan.afterDigest().equals(t.after()))return false;
   var newer=events.bodies.bytes(new OriginalGroundBody56.Body(x.identity,x.body.paint(),x.body.placement(),plan.after()));
   var next=GroundRadius62Proof.intent(t,sample,Stage.CREDITED,p.exemplar());
   var pd=x.chunk.persistentDataContainer;if(!Arrays.equals(x.bytes,pd.get(x.identity.key(),PersistentDataType.BYTE_ARRAY)))return false;
   // Prepare both native values first, then update the same chunk PDC synchronously. No vanilla item writes here.
   pd.set(x.identity.key(),PersistentDataType.BYTE_ARRAY,newer);pd.set(pendingKey(t),PersistentDataType.BYTE_ARRAY,next);
   x.chunk.markUnsaved();return Arrays.equals(newer,pd.get(x.identity.key(),PersistentDataType.BYTE_ARRAY))&&Arrays.equals(next,pd.get(pendingKey(t),PersistentDataType.BYTE_ARRAY));
 }
 @Override public boolean release(Ticket t,String sample){
   var x=site(t);if(x==null||!live(t)||Bukkit.getEntity(t.origin().entity())!=null)return false;
   var m=marker(x,t,sample);var p=pending(x,t);
   if(m==null||p==null||p.stage()!=Stage.CREDITED||!p.ticket().equals(t)||!t.after().equals(GroundRadius62Proof.rootDigest(codec,x.body.root())))return false;
   m.getPersistentDataContainer().set(RELEASE_KEY,PersistentDataType.STRING,GroundRadius62Proof.receipt(t,sample));return true;
 }
 @Override public boolean finish(Ticket t,String sample){
   var x=site(t);if(x==null||!live(t)||Bukkit.getEntity(t.origin().entity())!=null)return false;
   var m=marker(x,t,sample);var p=pending(x,t);
   if(m==null||p==null||p.stage()!=Stage.CREDITED||!p.ticket().equals(t)||
      !GroundRadius62Proof.receipt(t,sample).equals(m.getPersistentDataContainer().get(RELEASE_KEY,PersistentDataType.STRING))||
      !t.after().equals(GroundRadius62Proof.rootDigest(codec,x.body.root())))return false;
   byte[] closing=GroundRadius62Proof.intent(t,sample,Stage.CLOSING,p.exemplar());
   x.chunk.persistentDataContainer.set(pendingKey(t),PersistentDataType.BYTE_ARRAY,closing);x.chunk.markUnsaved();return true;
 }
 @Override public boolean removeReleased(Ticket t,String sample){
   var x=site(t);if(x==null||!live(t)||Bukkit.getEntity(t.origin().entity())!=null)return false; var saved=pending(x,t);
   if(saved!=null&&(saved.stage()!=Stage.CLOSING||!saved.ticket().equals(t)||!sample.equals(saved.sample())))return false;
   var m=marker(x,t,sample);if((m==null?(saved==null||Bukkit.getEntity(t.operation())!=null):
      !GroundRadius62Proof.receipt(t,sample).equals(m.getPersistentDataContainer().get(RELEASE_KEY,PersistentDataType.STRING)))||
      !t.after().equals(GroundRadius62Proof.rootDigest(codec,x.body.root())))return false;
   if(m!=null)m.remove();x.chunk.persistentDataContainer.remove(pendingKey(t));x.chunk.markUnsaved();active.remove(t.operation());releaseView(x);return true;
 }
 private void releaseView(Site x){events.held.remove(x.identity);if(events.projection!=null)events.projection.changed(x.identity);}
}




