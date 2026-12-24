package cn.bigblackdog.backpacks.integration;

import java.util.*;
import cn.bigblackdog.backpacks.menu.MenuRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import org.bukkit.*;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.*;
import org.bukkit.event.world.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Only exact marked original ground blocks get a static nonpersistent appearance. */
final class OriginalGroundProjection57 implements Listener,AutoCloseable {
 private final Plugin host;
 private final OriginalGroundEvents56 core;
 // Only the relevant chunk's displays are touched on unload.
 private final ProjectionBuckets126<OriginalGroundBody56.Site,Rendered> live=new ProjectionBuckets126<>();
 private final ProjectionQueue126<ProjectionBuckets126.Key,Chunk,NamespacedKey> loads=new ProjectionQueue126<>();
 private static final String PREFIX="native_ground_body56_";
 private BukkitTask inspectTask;
 private static ProjectionBuckets126.Key key(OriginalGroundBody56.Site s){return new ProjectionBuckets126.Key(s.world(),s.cx(),s.cz());}
 private static ProjectionBuckets126.Key key(Chunk c){return new ProjectionBuckets126.Key(c.getWorld().getUID(),c.getX(),c.getZ());}
 private record Rendered(UUID placement,ItemDisplay entity){}
 private boolean stopped;
 OriginalGroundProjection57(Plugin p,OriginalGroundEvents56 g){host=p;core=g;}
 static ItemStack cosmetic(MenuRules.Tier t,int heading){
   if(heading<0||heading>7)throw new IllegalArgumentException("invalid heading");
   var item=new ItemStack(switch(t){case LEATHER->Items.LEATHER;case COPPER->Items.COPPER_INGOT;case IRON->Items.IRON_INGOT;case GOLD->Items.GOLD_INGOT;case DIAMOND->Items.DIAMOND;case NETHERITE->Items.NETHERITE_INGOT;});
   item.set(DataComponents.ITEM_MODEL,Identifier.fromNamespaceAndPath("dogbackpacks","ground_original/"+t.name().toLowerCase(Locale.ROOT)+(heading>=4?"_diagonal":"")));
   return item;
 }
 static int transformTurn(int heading){if(heading<0||heading>7)throw new IllegalArgumentException("invalid heading");return -(heading%4)*90;}
 void changed(OriginalGroundBody56.Site which){
   if(stopped)return;
   var w=Bukkit.getWorld(which.world());if(w==null||!w.isChunkLoaded(which.cx(),which.cz())){remove(which);return;}
   var p=which.position();var rendered=core.appearance(w.getBlockAt(p.getX(),p.getY(),p.getZ()));
   if(rendered==null){remove(which);return;}
   var before=live.get(key(which),which);
   if(before!=null&&before.placement.equals(rendered.placement())&&before.entity.isValid()&&!before.entity.isDead())return;
   if(before!=null)remove(which);
   var item=CraftItemStack.asBukkitCopy(cosmetic(rendered.paint().tier(),rendered.paint().heading()));
   var rot=new Quaternionf().rotationY((float)Math.toRadians(transformTurn(rendered.paint().heading())));
   try{
    var entity=w.spawn(new Location(w,p.getX()+.5,p.getY()+.5,p.getZ()+.5),ItemDisplay.class,d->{
       d.setPersistent(false);d.setGravity(false);d.setInvulnerable(true);d.setSilent(true);
       d.setBillboard(Display.Billboard.FIXED);d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
       d.setTransformation(new Transformation(new Vector3f(),rot,new Vector3f(1f),new Quaternionf()));
       d.setItemStack(item);d.setDisplayWidth(1.25f);d.setDisplayHeight(1.25f);d.setViewRange(1.0f);
       d.setShadowRadius(0);d.setShadowStrength(0);
    });
        if(!entity.isDead()){
      if(stopped||!w.isChunkLoaded(which.cx(),which.cz()))entity.remove();
      else live.put(key(which),which,new Rendered(rendered.placement(),entity));
    }
   }catch(RuntimeException|LinkageError denied){host.getLogger().warning("Original ground bag appearance unavailable; data remains at its existing marked site.");}
 }
 private boolean inspect(Chunk c,NamespacedKey key){
   if(!"dogbackpacks".equals(key.getNamespace())||!key.getKey().startsWith(PREFIX))return false;
   try{
    var p=BlockPos.of(Long.parseUnsignedLong(key.getKey().substring(PREFIX.length()),36));
    var site=new OriginalGroundBody56.Site(c.getWorld().getUID(),p);
    if(site.cx()!=c.getX()||site.cz()!=c.getZ())return false;
    core.upgradeCrackStyle(c.getWorld().getBlockAt(p.getX(),p.getY(),p.getZ()));changed(site);
    return true;
   }catch(RuntimeException ignored){return true;/* corrupt or failed model is local */}
 }
 private void remove(OriginalGroundBody56.Site at){var entry=live.remove(key(at),at);if(entry!=null)entry.entity.remove();}
 private void schedule(){
   if(!stopped&&inspectTask==null&&!loads.isEmpty())inspectTask=Bukkit.getScheduler().runTask(host,this::inspectQueued);
 }
 private void inspectQueued(){
   try{
    loads.drain(c->!stopped&&c.isLoaded()&&core.access.world(c.getWorld()),
                c->c.getPersistentDataContainer().getKeys().iterator(),this::inspect);
   }finally{inspectTask=null;schedule();}
 }
 void loaded(Chunk c){
   if(stopped||!core.access.world(c.getWorld()))return;
   loads.add(key(c),c);schedule();
 }
 @EventHandler(priority=EventPriority.MONITOR) public void load(ChunkLoadEvent e){loaded(e.getChunk());}
 @EventHandler(priority=EventPriority.MONITOR) public void unload(ChunkUnloadEvent e){
   var k=key(e.getChunk());loads.remove(k);live.removeChunk(k,d->d.entity.remove());
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void unloadWorld(WorldUnloadEvent e){
   var w=e.getWorld().getUID();loads.removeIf(k->k.world().equals(w));live.removeWorld(w,d->d.entity.remove());
 }
 @Override public void close(){
   stopped=true;loads.clear();if(inspectTask!=null){inspectTask.cancel();inspectTask=null;}live.clear(d->d.entity.remove());
 }
}
