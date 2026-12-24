package cn.bigblackdog.backpacks.integration;

import java.util.*;
import java.util.function.BooleanSupplier;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.inventory.*;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

/** Public seam for the separate 27-slot placement host. No block placement or drop duplication. */
public final class Expanded46 implements Listener,AutoCloseable {
    public final Capacity46 capacity;
    public final Collect46 collect;
    public enum Operation { OVERFLOW, FILTER, INPUT, OUTPUT }
    /** Must lock the head, tail, placement, break and inventory for the entire operation.
     * Neither host nor collector may load a chunk to satisfy a request. */
    public interface Host {
        BooleanSupplier access(ShulkerBoxBlockEntity box,UUID bag,Operation op,Player actor,Block hopper);
        void release(ShulkerBoxBlockEntity box,BooleanSupplier lease);
        List<ShulkerBoxBlockEntity> loadedWithinFive(Location point);
        /** Reserve the source and target exclusively, enforce native pickup restrictions and recovery barrier. */
        Reservation resume(ShulkerBoxBlockEntity box,Collect46.Ticket t,Location origin,Player actor);
        Reservation reserve(ShulkerBoxBlockEntity box,Item entity,UUID bag,Player actor);
    }
    public interface Reservation extends BooleanSupplier {
        long generation();
        void releaseLease();
    }
    private record Session(Host host,ShulkerBoxBlockEntity box,BooleanSupplier lease,Player viewer){}
    private final Map<Capacity46.Tail,Session> open=new IdentityHashMap<>();
    private final Map<ShulkerBoxBlockEntity,Integer> rotation=new WeakHashMap<>();
    private final Map<UUID,Boolean> configuring=new HashMap<>();
    private record Observed(UUID actor,int tick){}
    private final LinkedHashMap<UUID,Observed> candidates=new LinkedHashMap<>();
    private final Plugin plugin;
    private Host host;
    private Recovery52 recovery;
    private BukkitTask pulse;
    private boolean pilotOnly;
    Expanded46(Plugin plugin,BackpackNbt nbt,BackpackEngine engine){
        this.plugin=plugin;capacity=new Capacity46(nbt,engine);collect=new Collect46(capacity);
    }
    private GroundAdmission48 policy;
    boolean collecting(){return policy!=null&&policy.collection();}
    GroundAdmission48.Choice scope(){return policy.choice();}
    void bind(Ground46 provider,boolean pilotOnly){
        if(!Bukkit.isPrimaryThread()||host!=null)throw new IllegalStateException();
        host=Objects.requireNonNull(provider);policy=Objects.requireNonNull(provider.policy());
        this.pilotOnly=pilotOnly;
        if(!collecting())return;
        recovery=new Recovery52(plugin,this,host);
        pulse=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,10L,10L);
    }
    static boolean loaded(Location l){
        return l!=null&&l.getWorld()!=null&&l.getWorld().isChunkLoaded(l.getBlockX()>>4,l.getBlockZ()>>4);
    }
    static ShulkerBoxBlockEntity at(Block b){
        if(b==null||!loaded(b.getLocation())||!(b.getWorld() instanceof CraftWorld cw))return null;
        var chunk=cw.getHandle().getChunkSource().getChunkNow(b.getX()>>4,b.getZ()>>4);
        if(chunk==null)return null;
        var tile=chunk.getBlockEntity(new BlockPos(b.getX(),b.getY(),b.getZ()));
        return tile instanceof ShulkerBoxBlockEntity s&&Capacity46.marked(s)?s:null;
    }
    public static Expanded46 entry(Plugin plugin,BackpackNbt codec,BackpackEngine engine){
        return new Expanded46(plugin,codec,engine);
    }
    public boolean command(Player p,String arg){
        if(!p.hasPermission("dogbackpacks.integration.use")||host==null||!collecting()||!policy.collector(p)){p.sendMessage("扩容方块尚未接入或没有权限。");return true;}
        if(arg.equalsIgnoreCase("cancel")){configuring.remove(p.getUniqueId());return true;}
        boolean clear=arg.equalsIgnoreCase("clear");
        if(!clear&&!arg.equalsIgnoreCase("set")){p.sendMessage("/backpack filter set|clear|cancel");return true;}
        configuring.put(p.getUniqueId(),clear);
        p.sendMessage(clear?"右击已放置的背包以关闭收集。":"手持样品右击已放置的背包。样品不会被消耗。");return true;
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void interact(PlayerInteractEvent e){
        if(e.getHand()!=EquipmentSlot.HAND||e.getAction()!=org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
           ||e.useInteractedBlock()==Event.Result.DENY)return;
        Player p=e.getPlayer();Boolean clear=configuring.get(p.getUniqueId());
        if(clear==null&&!p.isSneaking())return;
        var box=at(e.getClickedBlock());if(box==null)return;e.setCancelled(true);
        if(host==null||!p.hasPermission("dogbackpacks.integration.use")
           ||p.getGameMode()!=GameMode.SURVIVAL&&(pilotOnly||p.getGameMode()!=GameMode.CREATIVE)||clear!=null&&!policy.collector(p))return;
        BooleanSupplier lock=null;boolean keep=false;
        try{
            var s=capacity.read(box);
            if((pilotOnly||clear!=null)&&!s.bag().owner().equals(p.getUniqueId())||s.meta().contains("intent"))return;
            lock=host.access(box,s.bag().instance(),clear==null?Operation.OVERFLOW:Operation.FILTER,p,null);
            if(lock==null||!lock.getAsBoolean())return;
            if(clear!=null){
                configuring.remove(p.getUniqueId());
                var sample=CraftItemStack.asNMSCopy(p.getInventory().getItemInMainHand());
                if(!clear&&sample.isEmpty())return;
                collect.filter(box,p.getUniqueId(),clear?ItemStack.EMPTY:sample,lock);
                p.sendMessage(clear?"收集已关闭。":"已设置精确匹配。仅收集五格内本人允许拾取的物品。");
            }else{
                if(s.all().size()==27)return;
                var tail=capacity.tail(box,lock);
                track(tail,p);
                try{
                    var view=p.openInventory(new CraftInventory(tail));
                    keep=view!=null&&container(view.getTopInventory())==tail&&open.containsKey(tail);
                }finally{if(!keep&&open.remove(tail)==null)lock=null;}
            }
        }catch(RuntimeException|LinkageError failure){p.sendMessage("无法核验背包，操作已停止。");}
        finally{if(!keep&&lock!=null)host.release(box,lock);}
    }
    void track(Capacity46.Tail t,Player p){open.put(t,new Session(host,t.box,t.lease,p));}
    static Container container(org.bukkit.inventory.Inventory inv){return inv instanceof CraftInventory c?c.getInventory():null;}
    @EventHandler public void closed(InventoryCloseEvent e){
        var s=open.remove(container(e.getInventory()));if(s!=null)s.host.release(s.box,s.lease);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void click(InventoryClickEvent e){
        if(!(container(e.getView().getTopInventory()) instanceof Capacity46.Tail t))return;
        int i=e.getRawSlot();
        if(!open.containsKey(t)||!t.current()||e.getClick()==ClickType.DOUBLE_CLICK||e.getClick()==ClickType.MIDDLE
           ||i>=0&&i<t.getContainerSize()&&t.state.bag().profile().locked().contains(i+27))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void drag(InventoryDragEvent e){
        if(!(container(e.getView().getTopInventory()) instanceof Capacity46.Tail t))return;
        if(!open.containsKey(t)||!t.current()){e.setCancelled(true);return;}
        var drops=new HashMap<Integer,ItemStack>();
        e.getNewItems().forEach((i,v)->drops.put(i,CraftItemStack.asNMSCopy(v)));
        if(!allowDrag(t,drops))e.setCancelled(true);
    }
    boolean allowDrag(Capacity46.Tail t,Map<Integer,ItemStack> drops){
        if(!t.current())return false;
        var all=new ArrayList<>(t.state.all());
        for(var pair:drops.entrySet()){
            int i=pair.getKey();if(i<0||i>=t.getContainerSize())continue;
            var stack=pair.getValue();
            if(!t.canPlaceItem(i,stack))return false;
            all.set(i+27,stack);
        }
        try{capacity.plan(t.state,all,t.state.meta());return true;}catch(RuntimeException bad){return false;}
    }
    /** Alternate per box and direction, never expose a slot index >=54 to the Paper bit mask. */
    public Container segment(ShulkerBoxBlockEntity box,boolean input,BooleanSupplier lease){
        if(!lease.getAsBoolean()||capacity.pending(box))return null;
        if(capacity.read(box).all().size()==27)return box;
        int mask=input?1:2,previous=rotation.getOrDefault(box,0);
        rotation.put(box,previous^mask);
        return (previous&mask)==0?box:capacity.tail(box,lease);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void hopper(HopperInventorySearchEvent e){
        if(!(container(e.getInventory()) instanceof ShulkerBoxBlockEntity box)||!Capacity46.marked(box))return;
        e.setInventory(null);
        if(host==null||at(e.getSearchBlock())!=box)return;
        try{
            boolean in=e.getContainerType()==HopperInventorySearchEvent.ContainerType.DESTINATION;
            var access=host.access(box,capacity.id(box),in?Operation.INPUT:Operation.OUTPUT,null,e.getBlock());
            if(access==null)return;
            Bukkit.getScheduler().runTask(plugin,()->{if(host!=null)host.release(box,access);});
            Container selected=segment(box,in,access);
            if(selected!=null)e.setInventory(new CraftInventory(selected));
        }catch(RuntimeException|LinkageError invalid){e.setInventory(null);}
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void drop(PlayerDropItemEvent e){
        if(recovery!=null&&collecting()&&policy.collector(e.getPlayer())&&candidates.size()<128)candidates.put(e.getItemDrop().getUniqueId(),new Observed(e.getPlayer().getUniqueId(),Bukkit.getCurrentTick()));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void merged(org.bukkit.event.entity.ItemMergeEvent e){
        candidates.remove(e.getEntity().getUniqueId());candidates.remove(e.getTarget().getUniqueId());
    }
    @EventHandler public void quit(PlayerQuitEvent e){configuring.remove(e.getPlayer().getUniqueId());}
    private void tick(){
        recovery.tick();if(!recovery.available())return;
        int n=Math.min(16,candidates.size());
        for(int i=0;i<n;i++){
            var entry=candidates.pollFirstEntry();
            try{
                if(Bukkit.getCurrentTick()-entry.getValue().tick()>1200||!(Bukkit.getEntity(entry.getKey()) instanceof Item item)
                    ||!item.isValid()||!entry.getValue().actor().equals(item.getThrower())||!loaded(item.getLocation()))continue;
                if(!attempt(item))candidates.put(entry.getKey(),entry.getValue());
            }catch(RuntimeException|LinkageError unknown){/* No debit. Durable intents stay fenced. */}
        }
    }
    record Proof(CarriedProtectionDomain provider,CarriedProtectionDomain.Domain domain){}
    Proof proof(Player actor,Location anchor,Location origin){
        if(!collecting()||!policy.collector(actor)||!actor.isOnline()||actor.isDead()||actor.getGameMode()!=GameMode.SURVIVAL
            ||!actor.hasPermission("dogbackpacks.integration.use")||!actor.hasPermission(NativePickupAdapter.PERMISSION)
            ||!loaded(actor.getLocation())||!loaded(anchor)||!loaded(origin)||actor.getWorld()!=anchor.getWorld()
            ||actor.getWorld()!=origin.getWorld()||!plugin.getConfig().getStringList("carried-modules.allowed-worlds").contains(actor.getWorld().getName()))return null;
        var all=Bukkit.getServicesManager().getRegistrations(CarriedProtectionDomain.class);
        if(all.size()!=1||!all.iterator().next().getPlugin().isEnabled())return null;
        var provider=all.iterator().next().getProvider();
        if(!(provider instanceof OwnedClaimPickupDomain)||all.iterator().next().getPlugin()!=plugin)return null;
        var a=provider.at(actor,anchor.clone());var b=provider.at(actor,origin.clone());var c=provider.at(actor,actor.getLocation());
        return CarriedProtectionDomain.same(a,b,false)&&CarriedProtectionDomain.same(a,c,false)
            &&a.world().equals(anchor.getWorld().getUID())?new Proof(provider,a):null;
    }
    boolean attempt(Item item){
        if(!recovery.available()||item.getThrower()==null||!item.canPlayerPickup()||item.getPickupDelay()>0)return false;
        Player p=Bukkit.getPlayer(item.getThrower());
        if(p==null||item.getOwner()!=null&&!item.getOwner().equals(p.getUniqueId()))return false;
        var point=item.getLocation();
        var source=new Collect46.Source(item.getUniqueId(),item.getWorld().getUID(),item.getThrower(),item.getOwner(),
            point.getX(),point.getY(),point.getZ(),CraftItemStack.asNMSCopy(item.getItemStack()));
        var nearby=new ArrayList<>(host.loadedWithinFive(point.clone()));
        if(nearby.size()>64)return false;
        nearby.sort(Comparator.comparingLong(x->x.getBlockPos().asLong()));
        for(var box:nearby){
            if(!Collect46.within(box.getBlockPos(),source)||!Capacity46.marked(box))continue;
            var anchor=box.getLocation().add(.5,.5,.5);
            if(!loaded(anchor)||at(anchor.getBlock())!=box)continue;
            var state=capacity.read(box);
            if(!state.bag().owner().equals(p.getUniqueId())||state.meta().contains("intent")
                ||!ItemStack.isSameItemSameComponents(collect.sample(state),source.item()))continue;
            var proof=proof(p,anchor,point);if(proof==null)continue;
            var lock=host.reserve(box,item,state.bag().instance(),p);
            if(lock==null)continue;
            try{
                BooleanSupplier authorized=()->lock.getAsBoolean()&&proof.equals(proof(p,anchor,point))&&at(anchor.getBlock())==box;
                BooleanSupplier unchanged=()->authorized.getAsBoolean()&&item.isValid()&&item.canPlayerPickup()&&item.getPickupDelay()<=0&&point.equals(item.getLocation())
                    &&Objects.equals(item.getOwner(),source.reserved())&&Objects.equals(item.getThrower(),source.thrower())
                    &&ItemStack.matches(source.item(),CraftItemStack.asNMSCopy(item.getItemStack()));
                var t=collect.begin(box,source.world(),lock.generation(),source,proof.domain().claim(),scope().mode().name(),unchanged);
                recovery.submit(box,t,lock,authorized);return true;
            }finally{if(!capacity.pending(box))lock.releaseLease();}
        }
        return false;
    }
    private final NativeChunkRead46 io=new NativeChunkRead46();
    private static final NamespacedKey RECEIPT=new NamespacedKey("dogbackpacks","collector_receipt");
    private static final NamespacedKey FROZEN=new NamespacedKey("dogbackpacks","frozen46"),RELEASED=new NamespacedKey("dogbackpacks","released52");
    private static final org.bukkit.persistence.PersistentDataType<String,String> STRING=org.bukkit.persistence.PersistentDataType.STRING;
    private static boolean sourceReady(Item i){
        return i.isOnGround()&&!i.isInWater()&&!i.isInsideVehicle()&&i.hasGravity()&&i.willAge()&&!i.isInvulnerable()
            &&i.getVelocity().lengthSquared()<=.008&&!i.getPersistentDataContainer().has(FROZEN);
    }
    private static boolean valid(Item item,Collect46.Ticket t,ItemStack sample,int count){
        if(item==null||!item.isValid()||!item.canPlayerPickup()||item.getPickupDelay()>0||!item.getUniqueId().equals(t.source())||!t.world().equals(item.getWorld().getUID())
            ||!t.owner().equals(item.getThrower())||item.getOwner()!=null&&!item.getOwner().equals(t.owner()))return false;
        var p=item.getLocation();var stack=CraftItemStack.asNMSCopy(item.getItemStack());
        return loaded(p)&&(p.getBlockX()>>4)==t.cx()&&(p.getBlockZ()>>4)==t.cz()&&stack.getCount()==count
            &&ItemStack.isSameItemSameComponents(stack,sample)
            &&Collect46.within(t.pos(),new Collect46.Source(t.source(),t.world(),t.owner(),item.getOwner(),p.getX(),p.getY(),p.getZ(),stack));
    }
    private static boolean marker(org.bukkit.entity.Entity e,Collect46.Ticket t){
        return e instanceof org.bukkit.entity.Marker&&e.isValid()&&e.getWorld().getUID().equals(t.world())&&e.getUniqueId().equals(t.op())
            &&t.seal().equals(e.getPersistentDataContainer().get(RECEIPT,org.bukkit.persistence.PersistentDataType.STRING));
    }
    private boolean debit(CraftWorld world,Collect46.Ticket t,ItemStack sample,BooleanSupplier lease){
        if(!(Bukkit.getEntity(t.source()) instanceof Item item)||!valid(item,t,sample,t.original())
            ||!sourceReady(item)||Bukkit.getEntity(t.op())!=null||!lease.getAsBoolean())return false;
        var pos=item.getLocation();
        var receipt=new net.minecraft.world.entity.Marker(net.minecraft.world.entity.EntityTypes.MARKER,world.getHandle());
        receipt.setUUID(t.op());receipt.setPos(pos.getX(),pos.getY(),pos.getZ());
        receipt.getBukkitEntity().getPersistentDataContainer().set(RECEIPT,org.bukkit.persistence.PersistentDataType.STRING,t.seal());
        if(!world.getHandle().addFreshEntity(receipt)||!marker(Bukkit.getEntity(t.op()),t))return false;
        if(!lease.getAsBoolean()||!valid(item,t,sample,t.original())||!sourceReady(item)||!pos.equals(item.getLocation())){
            receipt.getBukkitEntity().remove();return false;
        }
        if(t.remainder()==0)item.remove();
        else{
            item.setItemStack(CraftItemStack.asBukkitCopy(sample.copyWithCount(t.remainder())));
            item.getPersistentDataContainer().set(FROZEN,STRING,t.op().toString());
            item.setVelocity(new org.bukkit.util.Vector());item.setGravity(false);item.setWillAge(false);item.setInvulnerable(true);
        }
        return t.remainder()==0?!item.isValid():valid(item,t,sample,t.remainder());
    }
    /** Main-thread recovery hook. The placement host must also fence source merging, player/hopper pickup,
     * movement, trigger unload and destruction before exposing either chunk. Never infer a debit from memory. */
    public void drive(ShulkerBoxBlockEntity box,Collect46.Ticket t,Reservation lock,BooleanSupplier authorized){
        if(!Bukkit.isPrimaryThread())throw new IllegalStateException();
        step(box,t,lock,authorized,0,false);
    }
    private void step(ShulkerBoxBlockEntity box,Collect46.Ticket t,Reservation lock,BooleanSupplier authorized,int tries,boolean closing){
        if(tries>=18||host==null||!plugin.isEnabled())return;
        int x=t.pos().getX()>>4,z=t.pos().getZ()>>4;
        if(!(Bukkit.getWorld(t.world()) instanceof CraftWorld w))return;
        BooleanSupplier live=()->host!=null&&lock.generation()==t.generation()&&lock.getAsBoolean()
            &&w.isChunkLoaded(x,z)&&w.isChunkLoaded(t.cx(),t.cz())&&at(w.getBlockAt(t.pos().getX(),t.pos().getY(),t.pos().getZ()))==box
            &&authorized.getAsBoolean();
        if(!live.getAsBoolean())return;
        NativeChunkRead46.request(w,x,z,false);NativeChunkRead46.request(w,t.cx(),t.cz(),true);
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(!live.getAsBoolean())return;
            var first=io.persisted(w,x,z,false);var second=io.persisted(w,t.cx(),t.cz(),true);
            first.thenCombine(second,List::of).whenComplete((pair,error)->{
                if(!plugin.isEnabled())return;
                Bukkit.getScheduler().runTask(plugin,()->{
                    if(!live.getAsBoolean())return;
                    boolean done=closing;
                    if(error==null)try{
                        var proof=collect.evidence(t,pair.get(0),pair.get(1),w.getHandle().registryAccess());
                        var sample=collect.sample(capacity.read(box));
                        var source=Bukkit.getEntity(t.source());var receipt=Bukkit.getEntity(t.op());
                        boolean marked=marker(receipt,t)&&receipt.getLocation().getBlockX()>>4==t.cx()
                            &&receipt.getLocation().getBlockZ()>>4==t.cz();
                        boolean released=marked&&t.seal().equals(receipt.getPersistentDataContainer().get(RELEASED,STRING));
                        boolean paid=marked&&!released&&(t.remainder()==0?source==null:
                            source instanceof Item item&&valid(item,t,sample,t.remainder())
                            &&t.op().toString().equals(item.getPersistentDataContainer().get(FROZEN,STRING)));
                        boolean thawed=released&&(source==null||t.remainder()>0&&source instanceof Item item&&!item.getPersistentDataContainer().has(FROZEN));
                        int payment=collect.payment(t,proof,sample);
                        if(closing){
                            var s=capacity.read(box);var saved=capacity.read(proof.persisted());
                            if(thawed&&payment==2&&!capacity.pending(box)&&s.meta().equals(saved.meta())&&Capacity46.same(s.all(),saved.all())
                                &&t.op().toString().equals(s.meta().getStringOr("receipt",""))&&live.getAsBoolean()){
                                receipt.remove();lock.releaseLease();return;
                            }
                        }else{
                            var c=collect.context(box,t);
                            var origin=new Location(w,c.x(),c.y(),c.z());
                            if(marked&&receipt.getLocation().distanceSquared(origin)>=.000001)return;
                            if(paid&&source!=null&&source.getLocation().distanceSquared(origin)>=.000001)return;
                            if(payment==0&&receipt==null&&source instanceof Item item&&sourceReady(item)&&valid(item,t,sample,t.original())
                                &&item.getLocation().distanceSquared(new Location(w,c.x(),c.y(),c.z()))<.000001
                                &&collect.advance(box,t,proof,live)==Collect46.Next.DEBIT){
                                if(!(host instanceof Ground46 g))return;
                                boolean allowed=g.allowPickupEvent(item,box);
                                if(!allowed){
                                    if(live.getAsBoolean()&&valid(item,t,sample,t.original())&&sourceReady(item)
                                       &&item.getLocation().distanceSquared(new Location(w,c.x(),c.y(),c.z()))<.000001
                                       &&Bukkit.getEntity(t.op())==null&&collect.cancelUnpaid(box,t,proof,live))lock.releaseLease();
                                    return;
                                }
                                if(!live.getAsBoolean()
                                   ||item.getLocation().distanceSquared(new Location(w,c.x(),c.y(),c.z()))>=.000001
                                   ||!debit(w,t,sample,live))return;
                            }else if(paid&&payment==1||thawed&&payment==2){
                                var result=collect.advance(box,t,proof,live);
                                if(result==Collect46.Next.RELEASE&&paid&&live.getAsBoolean()){
                                    if(source instanceof Item item){
                                        item.setInvulnerable(false);item.setGravity(true);item.setWillAge(true);
                                        item.getPersistentDataContainer().remove(FROZEN);
                                    }
                                    receipt.getPersistentDataContainer().set(RELEASED,STRING,t.seal());
                                }
                                done=result==Collect46.Next.SETTLED;
                            }
                        }
                    }catch(RuntimeException|LinkageError unknown){/* keep fenced */}
                    step(box,t,lock,authorized,tries+1,done);
                });
            });
        },8L);
    }
    @Override public void close(){
        if(pulse!=null)pulse.cancel();if(recovery!=null)recovery.close();
        for(var s:List.copyOf(open.values()))s.viewer.closeInventory();
        candidates.clear();configuring.clear();rotation.clear();host=null;HandlerList.unregisterAll(this);
    }
}
