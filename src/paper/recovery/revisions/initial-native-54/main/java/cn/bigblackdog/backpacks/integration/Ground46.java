package cn.bigblackdog.backpacks.integration;
import java.util.*;
import io.papermc.paper.event.player.PlayerPickBlockEvent;
import cn.bigblackdog.backpacks.integration.ArmorFusion;
import cn.bigblackdog.backpacks.integration.BackpackNbt;
import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import com.bekvon.bukkit.residence.Residence;
import com.bekvon.bukkit.residence.listeners.ResidenceBlockListener;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.ShulkerBox;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.*;
/** Explicit local-test option only: genuine native Shulker BE, no vault, using .35 bag handling for held storage. */
public final class Ground46 implements Listener,Expanded46.Host {
 private final Capacity46 bridge;
 private final Plugin plugin;
 private final Set<UUID> inPlacement=new HashSet<>();
 private final StockSafety44 safety=new StockSafety44();
 private GroundAdmission48 admission;
 private GroundShell48 shell48;
 void shell48(GroundShell48 display){shell48=display;}
 void admission(GroundAdmission48 policy){admission=Objects.requireNonNull(policy);}
 boolean admitted(org.bukkit.entity.Player p){return admission!=null&&admission.player(p);}
 GroundAdmission48 policy(){return admission;}
 private boolean normal(){return admission!=null&&admission.mode()==GroundAdmission48.Mode.STANDARD;}
 private boolean inNormalWorld(World w){return normal()&&w!=null&&admission.worlds().contains(w.getUID());}
 private boolean automates(Block b){return admission!=null&&b!=null&&movesObservable(b)&&admission.world(b.getWorld());}
 public Ground46(Plugin plugin,Capacity46 codec){this.plugin=Objects.requireNonNull(plugin);bridge=codec;}
 public void bind(){var pm=plugin.getServer().getPluginManager();pm.registerEvents(this,plugin);}
 static boolean supports(ItemStack root){
   return root!=null&&!root.isEmpty()&&!ArmorFusion.isFused(root)&&NmsMenuData.mightBeBackpack(root)&&NmsMenuData.read(root).slots().size()>=27;
 }
 Capacity46.Proxy payload(ItemStack root,UUID owner){
   if(!supports(root))throw new IllegalArgumentException("not expanded");
   return bridge.prepare(root,owner);
 }
 private boolean livingCraftPlayer(PlayerInteractEvent e){
   var p=e.getPlayer();return admitted(p)&&Bukkit.isPrimaryThread()&&p instanceof CraftPlayer&&p.isOnline()&&!p.isDead()&&
       (p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.CREATIVE)&&p.hasPermission("dogbackpacks.integration.use");
 }
 private static boolean movesObservable(Block b){return b!=null&&b.getWorld() instanceof CraftWorld cw&&!cw.getHandle().paperConfig().hopper.disableMoveEvent;}
 private Residence residence(){var res=plugin.getServer().getPluginManager().getPlugin("Residence");return res instanceof Residence x&&x.isEnabled()?x:null;}
 private static boolean hasSnapshotMarker(org.bukkit.block.BlockState snapshot){return snapshot instanceof ShulkerBox box&&Capacity46.marked(box.getPersistentDataContainer());}
 private boolean marked(Block b){return b!=null&&b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4)&&b.getType()==Material.SHULKER_BOX&&hasSnapshotMarker(b.getState(false));}
 public boolean opensNativeTarget(PlayerInteractEvent e){return !e.getPlayer().isSneaking()&&e.getAction()==Action.RIGHT_CLICK_BLOCK&&marked(e.getClickedBlock());}
 private boolean marked(org.bukkit.inventory.Inventory inv){return inv!=null&&inv.getHolder(false) instanceof ShulkerBox box&&hasSnapshotMarker(box);}
 private boolean sameClaim(Location a,Location b){
   if(a==null||b==null||a.getWorld()!=b.getWorld())return false;
   var res=residence();if(res==null)return false;
   try{
     var one=res.getResidenceManager().getByLoc(a);var two=res.getResidenceManager().getByLoc(b);
     if(one==null||two==null)return one==null&&two==null;
     if(one.getSubzoneByLoc(a)!=null)one=one.getSubzoneByLoc(a);
     if(two.getSubzoneByLoc(b)!=null)two=two.getSubzoneByLoc(b);
     return one.getUniqueId()!=null&&one.getUniqueId().equals(two.getUniqueId());
   }catch(RuntimeException|LinkageError denied){return false;}
 }
 static boolean stockPlacementAllowed(Event.Result block,Event.Result item){return block!=Event.Result.DENY&&item!=Event.Result.DENY;}
 /** Hook before .35 consumes the genuine RIGHT_CLICK_BLOCK. Returning false leaves .35 unchanged. */
 public boolean tryPlace(PlayerInteractEvent e,ItemStack snapshot,boolean allowedFromLegacy){
   if(!allowedFromLegacy||e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getHand()==null||!e.getPlayer().isSneaking()||
       e.getClickedBlock()==null||e.getInteractionPoint()==null||!e.getBlockFace().isCartesian()||
       !stockPlacementAllowed(e.useInteractedBlock(),e.useItemInHand())||
       !livingCraftPlayer(e)||!NmsMenuData.mightBeBackpack(snapshot)||ArmorFusion.isFused(snapshot))return false;
   try{if(!supports(snapshot))return false;}catch(RuntimeException unreadable){return false;}
   var p=(CraftPlayer)e.getPlayer();var actor=p.getHandle();var l=actor.level();var b=e.getClickedBlock();var face=e.getBlockFace();
   var hand=e.getHand()==EquipmentSlot.HAND?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND;
   if(!ItemStack.matches(actor.getItemInHand(hand),snapshot)||!inPlacement.add(p.getUniqueId()))return true;
   try{
     var at=e.getInteractionPoint();var hit=new BlockHitResult(new Vec3(at.getX(),at.getY(),at.getZ()),Direction.valueOf(face.name()),new BlockPos(b.getX(),b.getY(),b.getZ()),false);
     var proxy=payload(snapshot,p.getUniqueId());var temporary=proxy.item();var context=new BlockPlaceContext(l,actor,hand,temporary,hit);
     var pos=context.getClickedPos();
     e.setUseItemInHand(Event.Result.DENY);e.setUseInteractedBlock(Event.Result.DENY);
     // Empty adjacent target only in this interim; no replacing grass/fluids, no unrequested chunk loading.
     var chunk=l.getChunkIfLoaded(pos);if(chunk==null||!l.getWorldBorder().isWithinBounds(pos)||!l.mayInteract(actor,pos)||!chunk.getBlockState(pos).isAir()||!context.canPlace())return true;
     var target=b.getWorld().getBlockAt(pos.getX(),pos.getY(),pos.getZ());
     if(!automates(target)||!admission.build(p,target))return true;
     putOnce(actor,hand,snapshot,proxy,context,pos);
     return true;
   }catch(RuntimeException|LinkageError failed){return true;}
   finally{inPlacement.remove(p.getUniqueId());}
 }
 private void putOnce(net.minecraft.server.level.ServerPlayer actor,InteractionHand hand,ItemStack source,Capacity46.Proxy proxy,BlockPlaceContext context,BlockPos pos){
   var l=actor.level();
   if(!ItemStack.matches(actor.getItemInHand(hand),source))return;
   var temporary=context.getItemInHand();var before=temporary.copy();
   // Source is not left in the hand while vanilla performs placement. The vanilla ItemStack wrapper creates and
   // resolves its normal BlockPlaceEvent and captures rollback, including real Residence/other plugin vetoes.
   actor.setItemInHand(hand,temporary);
   try{temporary.useOn(context);}finally{
     var current=actor.getItemInHand(hand);
     var region=l.getChunkIfLoaded(pos);
     if(region==null)return; // no speculation/second item if a plugin violated synchronous locality
     var entity=region.getBlockEntity(pos,net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK);
     boolean placed=entity instanceof ShulkerBoxBlockEntity box&&bridge.placed(box,proxy);
     if(placed){
       // Creative normally retains the BlockItem; a managed bag is one real physical token in either mode.
       if(current==temporary||ItemStack.matches(current,before))actor.setItemInHand(hand,ItemStack.EMPTY);
       if(shell48!=null)try{shell48.placed(l.getWorld(),(ShulkerBoxBlockEntity)entity,actor.getYRot());}catch(RuntimeException|LinkageError cosmeticOff){/* stock placement already committed */}
     }else if(region.getBlockState(pos).isAir()&&(current==temporary||current.isEmpty()||ItemStack.matches(current,before))){
       actor.setItemInHand(hand,source.copy()); // disallowed/cancelled stock placement.
     }else if(current==temporary||ItemStack.matches(current,before)){
       actor.setItemInHand(hand,ItemStack.EMPTY); // external plugin changed the endpoint; never restore a second payload.
       plugin.getLogger().warning("A managed stock placement did not have its expected after-state; no replacement was issued.");
     }
   }
 }
 private boolean nested(org.bukkit.inventory.ItemStack b){
   if(b==null||b.isEmpty())return false;
   var n=CraftItemStack.asNMSCopy(b);return NmsMenuData.mightBeBackpack(n)||ArmorFusion.isFused(n);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void clicks(InventoryClickEvent e){
   var top=e.getView().getTopInventory();if(!marked(top)||e.getClickedInventory()==null)return;
   if(!activeView(top,e.getWhoClicked())){e.setCancelled(true);return;}
   if(e.getClickedInventory()==top){
     if(nested(e.getCursor()))e.setCancelled(true);
     if(e.getHotbarButton()>=0&&nested(e.getWhoClicked().getInventory().getItem(e.getHotbarButton())))e.setCancelled(true);
     if(e.getClick()==ClickType.SWAP_OFFHAND&&nested(e.getWhoClicked().getInventory().getItemInOffHand()))e.setCancelled(true);
   }else if(e.getAction()==InventoryAction.MOVE_TO_OTHER_INVENTORY&&nested(e.getCurrentItem()))e.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void drags(InventoryDragEvent e){
   var top=e.getView().getTopInventory();if(marked(top)&&(!activeView(top,e.getWhoClicked())||e.getNewItems().entrySet().stream().anyMatch(x->x.getKey()<top.getSize()&&nested(x.getValue()))))e.setCancelled(true);
 }
 private boolean activeView(Inventory top,org.bukkit.entity.HumanEntity viewer){
   if(!normal())return true;
   try{var at=top.getLocation();return at!=null&&(!inNormalWorld(at.getWorld())||viewer instanceof org.bukkit.entity.Player p&&admission.container(p,at.getBlock()));}
   catch(RuntimeException|LinkageError denied){return false;}
 }
 @EventHandler(priority=EventPriority.HIGHEST)
 public void hopperSearch(HopperInventorySearchEvent e){
   var b=e.getSearchBlock();
   if(marked(b)&&(!automates(b)||!automates(e.getBlock())||!sameClaim(e.getBlock().getLocation(),b.getLocation())))e.setInventory(null);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void hopperMove(InventoryMoveItemEvent e){
   var source=e.getSource();var dest=e.getDestination();var from=marked(source);var to=marked(dest);
   if((from||to)&&(!transfers(source.getLocation(),dest.getLocation())||to&&nested(e.getItem())))e.setCancelled(true);
 }
 private boolean transfers(Location a,Location b){
   return a!=null&&b!=null&&a.getWorld()==b.getWorld()&&admission!=null&&admission.world(a.getWorld())&&sameClaim(a,b);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void explosion(EntityExplodeEvent e){e.blockList().removeIf(this::marked);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void explosion(BlockExplodeEvent e){e.blockList().removeIf(this::marked);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void pistons(BlockPistonExtendEvent e){if(e.getBlocks().stream().anyMatch(this::marked))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void pistons(BlockPistonRetractEvent e){if(e.getBlocks().stream().anyMatch(this::marked))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void protectCreativePick(PlayerPickBlockEvent e){
   if(e.getPlayer().getGameMode()==GameMode.CREATIVE&&StockSafety44.protectPick(marked(e.getBlock()),e.getPlayer().getGameMode()))
     e.setCancelled(true);
 }
 private static StockSafety44.Key breakKey(Block b,UUID who){
   return new StockSafety44.Key(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ(),who);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void keepOrReserve(BlockBreakEvent e){
   var b=e.getBlock();if(!marked(b)||!(b.getState(false) instanceof ShulkerBox box))return;
   byte[] marker;
   try{
     if(inNormalWorld(b.getWorld())&&!admission.breakBlock(e.getPlayer(),b)){e.setCancelled(true);return;}
     marker=Capacity46.image(box.getPersistentDataContainer());
     if(b.getWorld() instanceof CraftWorld){
       var live=Expanded46.at(b);
       if(live==null||!available(live)||!Arrays.equals(Capacity46.raw(live),marker))throw new IllegalStateException();
       bridge.rejoin(live,live.getContents());
     }else if(!template(marker))throw new IllegalStateException();
   }catch(RuntimeException failed){e.setCancelled(true);return;}
   var who=e.getPlayer();
   boolean creative=who.getGameMode()==GameMode.CREATIVE;
   var decision=StockSafety44.breakPolicy(true,e.isDropItems(),Boolean.TRUE.equals(b.getWorld().getGameRuleValue(GameRules.BLOCK_DROPS)),
       true,creative,creative&&box.getInventory().isEmpty());
   if(decision==StockSafety44.BreakDecision.KEEP){
      e.setCancelled(true);
      return;
   }
   if(decision==StockSafety44.BreakDecision.RESERVE_EMPTY&&!safety.reserve(breakKey(b,who.getUniqueId()),Bukkit.getCurrentTick(),marker))
      e.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void emptyCreative(BlockDropItemEvent e){
   var b=e.getBlock();var who=e.getPlayer();
   if(who.getGameMode()!=GameMode.CREATIVE||!e.getItems().isEmpty()||!(e.getBlockState() instanceof ShulkerBox box)
      ||!box.getSnapshotInventory().isEmpty()||!hasSnapshotMarker(box)||!b.getType().isAir()
      ||!(b.getWorld() instanceof CraftWorld cw)||!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4))return;
   var marker=Capacity46.image(box.getPersistentDataContainer());
   var restored=emptyReturn(marker);
   if(restored==null||!safety.claim(breakKey(b,who.getUniqueId()),Bukkit.getCurrentTick(),marker,true,true,true,e.getItems().isEmpty()))return;
   // Paper permits queue additions and still honours the final native drop event decision.
   // Do not spawn directly, add a second ordinary drop, or create a next-tick payout.
   var queued=new net.minecraft.world.entity.item.ItemEntity(cw.getHandle(),b.getX()+0.5,b.getY()+0.5,b.getZ()+0.5,restored);
   queued.setDefaultPickUpDelay();
   e.getItems().add((org.bukkit.entity.Item)queued.getBukkitEntity());
 }
 ItemStack emptyReturn(byte[] marker){
   return bridge.fromDrop(marker,Collections.nCopies(27,ItemStack.EMPTY),new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX));
 }
 boolean template(byte[] marker){
   try{return !emptyReturn(marker).isEmpty();}catch(RuntimeException ex){return false;}
 }

 private final Map<ShulkerBoxBlockEntity,java.util.function.BooleanSupplier> busy=new IdentityHashMap<>();
 private final NamespacedKey frozen=new NamespacedKey("dogbackpacks","frozen46");
 private final Set<UUID> reserved=new HashSet<>();
 private boolean blocked(ShulkerBoxBlockEntity b){
   try{return busy.containsKey(b)||bridge.pending(b);}catch(RuntimeException unknown){return true;}
 }
 private boolean available(ShulkerBoxBlockEntity b){
   return !blocked(b)&&b.getViewers().isEmpty()&&Expanded46.at(b.getLocation().getBlock())==b;
 }
 @Override public java.util.function.BooleanSupplier access(ShulkerBoxBlockEntity b,UUID id,Expanded46.Operation op,org.bukkit.entity.Player actor,Block hopper){
   if(!available(b)||!bridge.id(b).equals(id))return null;
   var loc=b.getLocation();var block=loc.getBlock();
   if(hopper!=null){
     if(!automates(hopper)||!automates(block)||!sameClaim(hopper.getLocation(),loc))return null;
   }else if(!canAccess(actor,block,op))return null;
   var lease=new java.util.function.BooleanSupplier(){
     public boolean getAsBoolean(){
       if(busy.get(b)!=this||!Expanded46.loaded(loc)||Expanded46.at(block)!=b)return false;
       if(hopper!=null)return automates(hopper)&&automates(block)&&sameClaim(hopper.getLocation(),loc);
       return canAccess(actor,block,op);
     }
   };
   busy.put(b,lease);return lease;
 }
 private boolean canAccess(org.bukkit.entity.Player actor,Block b,Expanded46.Operation op){
   try{
     if(!admitted(actor)||actor.getWorld()!=b.getWorld()||actor.getLocation().distanceSquared(b.getLocation().add(.5,.5,.5))>64)return false;
     if(op==Expanded46.Operation.FILTER)return admission.collector(actor)&&admission.build(actor,b)&&admission.container(actor,b);
     return op==Expanded46.Operation.OVERFLOW&&admission.container(actor,b)&&(normal()||actor.getGameMode()==GameMode.SURVIVAL&&admission.build(actor,b));
   }catch(RuntimeException|LinkageError denied){return false;}
 }
 @Override public void release(ShulkerBoxBlockEntity b,java.util.function.BooleanSupplier l){busy.remove(b,l);}
 @Override public List<ShulkerBoxBlockEntity> loadedWithinFive(Location point){
   var out=new ArrayList<ShulkerBoxBlockEntity>();
   if(!(point.getWorld() instanceof CraftWorld w))return out;
   for(int x=(point.getBlockX()-5)>>4;x<=(point.getBlockX()+5)>>4;x++)
    for(int z=(point.getBlockZ()-5)>>4;z<=(point.getBlockZ()+5)>>4;z++){
     var c=w.getHandle().getChunkSource().getChunkNow(x,z);if(c==null)continue;
     for(var tile:c.getBlockEntities().values())if(tile instanceof ShulkerBoxBlockEntity b&&Capacity46.marked(b)
        &&b.getLocation().add(.5,.5,.5).distanceSquared(point)<=25){
         out.add(b);if(out.size()>64)return out;
     }
    }
   return out;
 }
 private boolean frozen(org.bukkit.entity.Item i){return reserved.contains(i.getUniqueId())||i.getPersistentDataContainer().has(frozen);}
 @Override public Expanded46.Reservation reserve(ShulkerBoxBlockEntity b,org.bukkit.entity.Item i,UUID id,org.bukkit.entity.Player actor){
   if(admission==null||!admission.collector(actor)||!available(b)||!bridge.id(b).equals(id)||frozen(i)||!i.isOnGround()||i.isInWater()||i.isInsideVehicle()
      ||!i.hasGravity()||!i.willAge()||!i.canPlayerPickup()||i.getPickupDelay()>0||i.isInvulnerable()
      ||i.getWorld()!=actor.getWorld()||!i.getWorld().equals(b.getLocation().getWorld())||i.getVelocity().lengthSquared()>.008)return null;
   return acquire(actor,b,i.getUniqueId(),i.getLocation(),java.util.concurrent.ThreadLocalRandom.current().nextLong(Long.MAX_VALUE));
 }
 @Override public Expanded46.Reservation resume(ShulkerBoxBlockEntity b,Collect46.Ticket t,Location origin,org.bukkit.entity.Player actor){
    if(admission==null||!admission.collector(actor)||busy.containsKey(b)||reserved.contains(t.source())||!b.getViewers().isEmpty()
       ||!bridge.pending(b)||!bridge.id(b).equals(t.bag())||!actor.getUniqueId().equals(t.owner()))return null;
    return acquire(actor,b,t.source(),origin,t.generation());
 }
 private Expanded46.Reservation acquire(org.bukkit.entity.Player actor,ShulkerBoxBlockEntity b,UUID source,Location loc,long epoch){
   var target=b.getLocation();
   var lease=new Expanded46.Reservation(){
     public long generation(){return epoch;}
     public boolean getAsBoolean(){
       return busy.get(b)==this&&reserved.contains(source)&&Expanded46.loaded(loc)&&Expanded46.loaded(target)
          &&Expanded46.at(target.getBlock())==b&&admission.collector(actor)
          &&admission.build(actor,target.getBlock())&&admission.container(actor,target.getBlock());
     }
     public void releaseLease(){if(busy.remove(b,this))reserved.remove(source);}
   };
   reserved.add(source);busy.put(b,lease);return lease;
 }
 private UUID checking;
 boolean allowPickupEvent(org.bukkit.entity.Item item,ShulkerBoxBlockEntity b){
   if(checking!=null)return false;
   checking=item.getUniqueId();
   try{return new InventoryPickupItemEvent(new org.bukkit.craftbukkit.inventory.CraftInventory(b),item).callEvent();}
   finally{checking=null;}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void expire(org.bukkit.event.entity.ItemDespawnEvent e){if(frozen(e.getEntity()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void merge(org.bukkit.event.entity.ItemMergeEvent e){if(frozen(e.getEntity())||frozen(e.getTarget()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void take(org.bukkit.event.entity.EntityPickupItemEvent e){if(frozen(e.getItem()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void funnel(InventoryPickupItemEvent e){if(frozen(e.getItem())&&!(e.getItem().getUniqueId().equals(checking)&&Expanded46.container(e.getInventory()) instanceof ShulkerBoxBlockEntity))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void open(InventoryOpenEvent e){
    if(!(Expanded46.container(e.getInventory()) instanceof ShulkerBoxBlockEntity b)||!Capacity46.marked(b))return;
    try{
      var at=b.getLocation();
      if(blocked(b)||inNormalWorld(at.getWorld())&&(!(e.getPlayer() instanceof org.bukkit.entity.Player p)||!admission.container(p,at.getBlock())))e.setCancelled(true);
    }catch(RuntimeException|LinkageError denied){e.setCancelled(true);}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void convert(BlockDropItemEvent e){
   if(!(e.getBlockState() instanceof ShulkerBox box)||!hasSnapshotMarker(box)||e.getItems().isEmpty())return;
   var marker=Capacity46.image(box.getPersistentDataContainer());
   var expected=Arrays.stream(box.getSnapshotInventory().getContents()).map(i->i==null?ItemStack.EMPTY:CraftItemStack.asNMSCopy(i)).toList();
   // Other plugins may add unrelated loot. Convert exactly one matching shulker, never touch other drops.
   org.bukkit.entity.Item entity=null;
   for(var candidate:e.getItems()){
     if(!CraftItemStack.asNMSCopy(candidate.getItemStack()).is(net.minecraft.world.item.Items.SHULKER_BOX))continue;
     if(entity!=null)return;
     entity=candidate;
   }
   if(entity==null)return;
   var captured=CraftItemStack.asNMSCopy(entity.getItemStack());
   if(!captured.is(net.minecraft.world.item.Items.SHULKER_BOX)||captured.getCount()!=1)return;
   var result=bridge.fromDrop(marker,expected,captured);
   entity.setItemStack(CraftItemStack.asBukkitCopy(result));
 }

}
