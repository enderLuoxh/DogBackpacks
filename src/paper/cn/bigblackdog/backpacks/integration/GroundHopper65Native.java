package cn.bigblackdog.backpacks.integration;
import java.util.*;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import io.papermc.paper.event.inventory.PrepareHopperTransferEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.inventory.CraftInventory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import static cn.bigblackdog.backpacks.integration.GroundHopper65Core.*;

/** Uses a real vanilla hopper search as a signal. It never installs a virtual container in the native search result. */
final class GroundHopper65Native implements Listener {
 private static final String FROZEN="hopper_quarantine65_";
 private final OriginalGroundEvents56 host;
 private final LinkedHashMap<Route,Signal> queue=new LinkedHashMap<>();
 private boolean scheduled;
 private int budgetTick,count;
 private static final int MAX_QUEUE=48, MAX_PER_TICK=12;
 private record Hopper(CraftWorld world,Block block,LevelChunk chunk,HopperBlockEntity tile,Direction facing,boolean enabled){}
 private record Bag(Block block,LevelChunk chunk,OriginalGroundBody56.Site site,OriginalGroundBody56.Body body,byte[] bytes){}
 private record Signal(Route route,HopperInventorySearchEvent event,HopperBlockEntity tile,UUID placement,List<ItemStack> snapshot,int tick){}
 GroundHopper65Native(OriginalGroundEvents56 events){host=Objects.requireNonNull(events);}
 private boolean armed(){return host.access.mode()==GroundAdmission48.Mode.STANDARD;}
 private static BlockPos pos(Block b){return new BlockPos(b.getX(),b.getY(),b.getZ());}
 private static Endpoint endpoint(Block b){return new Endpoint(b.getWorld().getUID(),pos(b));}
 static NamespacedKey frozenKey(BlockPos p){return new NamespacedKey("dogbackpacks",FROZEN+Long.toUnsignedString(p.asLong(),36));}
 static boolean quarantined(LevelChunk c,BlockPos p){return c!=null&&c.persistentDataContainer.has(frozenKey(p));}
 private static LevelChunk chunk(Block b){
   return b!=null&&b.getWorld() instanceof CraftWorld w&&Bukkit.isPrimaryThread()?w.getHandle().getChunkIfLoaded(b.getX()>>4,b.getZ()>>4):null;
 }
 private static boolean frozen(Block b){return b!=null&&quarantined(chunk(b),pos(b));}
 private boolean frozen(Location l){return l!=null&&l.getWorld().isChunkLoaded(l.getBlockX()>>4,l.getBlockZ()>>4)&&frozen(l.getBlock());}
 private Hopper real(Block b){
   if(b==null||!(b.getWorld() instanceof CraftWorld w)||!host.access.world(w)||w.getHandle().paperConfig().hopper.disableMoveEvent)return null;
   var c=chunk(b);var p=pos(b);if(c==null||quarantined(c,p))return null;
   var state=c.getBlockState(p);if(!(state.getBlock() instanceof HopperBlock))return null;
   var tile=c.getBlockEntity(p);if(!(tile instanceof HopperBlockEntity h)||h.isRemoved()||h.getLevel()!=w.getHandle()||!h.getBlockPos().equals(p))return null;
   return new Hopper(w,b,c,h,state.getValue(HopperBlock.FACING),state.getValue(HopperBlock.ENABLED));
 }
 private Bag bag(Block b){
   if(b==null||!(b.getWorld() instanceof CraftWorld w)||!host.access.world(w))return null;
   var p=pos(b);var c=chunk(b);if(c==null||quarantined(c,p)||
      host.automationTarget(b)==null||!host.radiusSupportAvailable(b)||GroundRadius62Native.persistedFence(c,p))return null;
   var key=new OriginalGroundBody56.Site(w.getUID(),p);
   byte[] raw=c.persistentDataContainer.get(key.key(),PersistentDataType.BYTE_ARRAY);
   return raw==null?null:new Bag(b,c,key,host.bodies.readAnchored(raw,key,host.base.paint()),raw);
 }
 /** Residence and other protection plugins decide transfer permission in InventoryMoveItemEvent.
     Its source and destination both expose the real block locations. No synthetic player. */
 private static boolean at(Location location,Block block){
   return location!=null&&location.getWorld()==block.getWorld()&&location.getBlockX()==block.getX()
       &&location.getBlockY()==block.getY()&&location.getBlockZ()==block.getZ();
 }
 static boolean permitsMove(InventoryMoveItemEvent event,Block source,Block destination,ItemStack planned){
   return at(event.getSource().getLocation(),source)&&at(event.getDestination().getLocation(),destination)
      &&event.callEvent()&&ItemStack.matches(planned,CraftItemStack.asNMSCopy(event.getItem()));
 }
 private boolean verified(Hopper h,Bag b,boolean held){
   if(!armed()||h==null||b==null||h.chunk!=b.chunk||!h.enabled||!h.tile.getViewers().isEmpty()||
      host.held.contains(b.site)!=held)return false;
   var root=NmsMenuData.read(b.body.root());
   return !host.menu.busyBag(root.instance())&&(host.radius==null||!host.radius.menu.configuring(b.body.placement()));
 }
  @EventHandler(priority=EventPriority.MONITOR) public void search(HopperInventorySearchEvent e){
   if(!armed()||e.getInventory()!=null||e.getBlock()==null||e.getSearchBlock()==null||e.getBlock().getType()!=Material.HOPPER)return;
   var c0=chunk(e.getSearchBlock());if(c0==null||!c0.persistentDataContainer.has(new OriginalGroundBody56.Site(e.getSearchBlock().getWorld().getUID(),pos(e.getSearchBlock())).key()))return;
   try{
     int tick=Bukkit.getCurrentTick();if(budgetTick!=tick){budgetTick=tick;count=0;}
     if(count>=MAX_PER_TICK||queue.size()>=MAX_QUEUE)return;
     var h=real(e.getBlock());if(h==null||!h.enabled||h.tile.cooldownTime>0||HopperBlockEntity.skipHopperEvents)return;
     var hp=endpoint(e.getBlock());var bp=endpoint(e.getSearchBlock());
     Flow flow=e.getContainerType()==HopperInventorySearchEvent.ContainerType.DESTINATION?Flow.IN:
              e.getContainerType()==HopperInventorySearchEvent.ContainerType.SOURCE?Flow.OUT:null;
     var route=route(hp,bp,flow,h.facing);if(route==null)return;
     var body=bag(e.getSearchBlock());if(body==null||HopperBlockEntity.skipHopperEvents)return;
     if(!verified(h,body,false)||!(h.world.getHandle().spigotConfig.hopperTransfer>h.world.getHandle().spigotConfig.hopperCheck+1))return;
     if(offerRoute(queue,route,new Signal(route,e,h.tile,body.body.placement(),copy(h.tile.getContents()),tick)))count++;
     if(!scheduled){scheduled=true;Bukkit.getScheduler().runTask(host.host,this::drain);}
   }catch(RuntimeException|LinkageError unverified){}
 }
 /** Distinct source/destination signals may share a hopper. Each execution rechecks native cooldown,
     exact hopper tile/items, bag lease/fences and native event state before any transfer. */
 static <T> boolean offerRoute(Map<Route,T> signals,Route route,T signal){
   return signals.putIfAbsent(route,signal)==null;
 }
 private void drain(){
   scheduled=false;var proposed=List.copyOf(queue.values());queue.clear();
   for(var s:proposed)try{execute(s);}catch(RuntimeException|LinkageError unknown){}
 }
 /** Preserve true logical indices through 81 slots instead of the vanilla event's 64-bit alias. */
 static final class WidePrepare extends PrepareHopperTransferEvent {
   private final BitSet denied=new BitSet();
   WidePrepare(org.bukkit.inventory.Inventory a,org.bukkit.inventory.Inventory b,boolean push){super(a,b,push);}
   private void validate(int index){if(index<0||index>=getSource().getSize())throw new IllegalArgumentException("Outside source inventory: "+index);}
   @Override public boolean isSlotAllowed(int index){validate(index);return !denied.get(index);}
   @Override public void setSlotAllowed(int index,boolean allow){validate(index);denied.set(index,!allow);}
 }
 private static final class Preview extends SimpleContainer {
   final Location location;
   Preview(List<ItemStack> slots,Location at){super(slots.stream().map(ItemStack::copy).toArray(ItemStack[]::new));location=at.clone();}
   @Override public Location getLocation(){return location.clone();}
 }
 private void execute(Signal s){
   if(!armed()||Bukkit.getCurrentTick()-s.tick!=1||s.event.getInventory()!=null)return; // Any late real supplier wins.
   var h=real(s.event.getBlock());var b=bag(s.event.getSearchBlock());
   if(h==null||b==null||h.tile!=s.tile||!s.placement.equals(b.body.placement())||!same(s.snapshot,h.tile.getContents())||!verified(h,b,false)||
      !s.route.equals(route(endpoint(h.block),endpoint(b.block),s.route.flow(),h.facing)))return;
   var v=h.world.getHandle().spigotConfig;int check=v.hopperCheck,transfer=v.hopperTransfer,amount=v.hopperAmount;
   if(!failedVanillaWindow(Bukkit.getCurrentTick()-s.tick,s.event.getInventory()==null,same(s.snapshot,h.tile.getContents()),h.tile.cooldownTime,check,transfer))return; // No double vanilla success.
   if(!host.held.add(b.site))return;
   boolean quarantined=false;
   try{
      var shadow=new Preview(NmsMenuData.read(b.body.root()).slots(),b.block.getLocation()); var bagInv=new CraftInventory(shadow); var hopInv=new CraftInventory(h.tile);
      boolean in=s.route.flow()==Flow.IN;
      var pre=new WidePrepare(in?hopInv:bagInv,in?bagInv:hopInv,in);
      pre.callEvent(); if(!same(shadow.getContents(),NmsMenuData.read(b.body.root()).slots())||!same(s.snapshot,h.tile.getContents()))return;
      var m=plan(s.route,b.body.root(),s.snapshot,amount,h.tile.getMaxStackSize(),pre::isSlotAllowed,host.engine::acceptable);
      if(m.isEmpty())return;
      var p=m.get();
      // This event is a preflight request, never a confirmation of a move.
      var permission=new InventoryMoveItemEvent(in?hopInv:bagInv,CraftItemStack.asBukkitCopy(p.move()),in?bagInv:hopInv,in);
      if(!permitsMove(permission,in?h.block:b.block,in?b.block:h.block,p.move())||
         !same(shadow.getContents(),NmsMenuData.read(b.body.root()).slots())||!same(s.snapshot,h.tile.getContents()))return;
      byte[] after=host.bodies.bytes(new OriginalGroundBody56.Body(b.site,b.body.paint(),b.body.placement(),p.afterRoot()));
      var result=GroundHopper65Core.commit(new Port(){
        public boolean jointLease(){
          var live=real(h.block);var bag=bag(b.block);
          return live!=null&&live.tile==h.tile&&live.chunk==h.chunk&&bag!=null&&bag.chunk==b.chunk&&
             bag.body.placement().equals(b.body.placement())&&h.tile.cooldownTime<=Math.max(0,check)&&
             verified(live,bag,true)&&s.route.equals(route(endpoint(live.block),endpoint(bag.block),s.route.flow(),live.facing));
        }
        public byte[] root(){return b.chunk.persistentDataContainer.get(b.site.key(),PersistentDataType.BYTE_ARRAY);}
        public List<ItemStack> hopper(){return h.tile.getContents();}
        public void applyHopper(List<ItemStack> slots){for(int i=0;i<5;i++)h.tile.getContents().set(i,slots.get(i).copy());}
        public void applyRoot(byte[] data){b.chunk.persistentDataContainer.set(b.site.key(),PersistentDataType.BYTE_ARRAY,data);}
        public void markSharedChunk(){b.chunk.markUnsaved();}
      },p,b.bytes,after);
      if(result==Commit.MOVED){h.tile.setCooldown(transfer);h.tile.setChanged();}
      if(result==Commit.QUARANTINE){
        quarantined=true;
        h.chunk.persistentDataContainer.set(frozenKey(pos(h.block)),PersistentDataType.BYTE,(byte)1);
        b.chunk.persistentDataContainer.set(frozenKey(b.site.position()),PersistentDataType.BYTE,(byte)1);b.chunk.markUnsaved();
        host.host.getLogger().warning("Ground hopper joint state failed verification; both native endpoints fenced for inspection.");
      }
   }finally{if(!quarantined)host.held.remove(b.site);}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fenceBreak(BlockBreakEvent e){if(frozen(e.getBlock()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fenceMove(InventoryMoveItemEvent e){if(frozen(e.getSource().getLocation())||frozen(e.getDestination().getLocation()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fenceDrop(InventoryPickupItemEvent e){if(frozen(e.getInventory().getLocation()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fenceOpen(InventoryOpenEvent e){if(frozen(e.getInventory().getLocation()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void explosion(EntityExplodeEvent e){e.blockList().removeIf(GroundHopper65Native::frozen);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void explosion(BlockExplodeEvent e){e.blockList().removeIf(GroundHopper65Native::frozen);}


}
