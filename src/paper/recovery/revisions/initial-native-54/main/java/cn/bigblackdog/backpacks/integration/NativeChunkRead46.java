package cn.bigblackdog.backpacks.integration;

import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Bukkit;import org.bukkit.World;import org.bukkit.craftbukkit.CraftWorld;
import net.minecraft.nbt.*;import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import ca.spottedleaf.concurrentutil.util.Priority;
import ca.spottedleaf.moonrise.patches.chunk_system.io.MoonriseRegionFileIO;
import static ca.spottedleaf.moonrise.patches.chunk_system.io.MoonriseRegionFileIO.RegionFileType.*;

/** Paper 26.3 build 273 only. Obtain positive persisted bytes from the correct owned region queue,
 * never from a future/pending NBT shortcut or a new Chunk; the shared lease covers both endpoints.
 * Request and readback must run at a bounded retry rate after this narrowly scoped trigger. */
public final class NativeChunkRead46 {
 public record Snap(UUID world,int cx,int cz,CompoundTag disk){}
 private final AtomicInteger jobs=new AtomicInteger();private static final int LIMIT=3;
 public static boolean request(World w,int cx,int cz,boolean entity){
  if(!Bukkit.isPrimaryThread()||!(w instanceof CraftWorld cw)||!w.isChunkLoaded(cx,cz))return false;
  try{var h=cw.getHandle().moonrise$getChunkTaskScheduler().chunkHolderManager.getChunkHolder(cx,cz);
   if(h==null||!(h.getCurrentChunk() instanceof LevelChunk c)||entity&&(!h.isEntityTickingReady()||h.getEntityChunk()==null))return false;
   if(!entity)c.markUnsaved();
   var s=h.save(false);return s!=null&&(entity?s.savedEntityChunk():s.savedChunk());
  }catch(RuntimeException|LinkageError changed){return false;}
 }
 public CompletionStage<Snap> persisted(World w,int x,int z,boolean entity){
  if(!Bukkit.isPrimaryThread()||!(w instanceof CraftWorld cw)||!w.isChunkLoaded(x,z))return CompletableFuture.failedFuture(new IllegalStateException("chunk unavailable"));
  if(jobs.incrementAndGet()>LIMIT){jobs.decrementAndGet();return CompletableFuture.failedFuture(new IllegalStateException("read budget"));}
  var f=new CompletableFuture<Snap>();UUID id=w.getUID();
  try{var controller=MoonriseRegionFileIO.getControllerFor(cw.getHandle(),entity?ENTITY_DATA:CHUNK_DATA);
   boolean queued=controller.createRegionIoTask(x,z,()->{try{
    var region=controller.getCache().moonrise$getRegionFileIfExists(x,z);if(region==null)throw new IllegalStateException("no named persisted region");
    region.flush();try(var raw=region.getChunkDataInputStream(new ChunkPos(x,z))){
     if(raw==null)throw new IllegalStateException("no persisted chunk");
     var t=NbtIo.read(raw,NbtAccounter.create(entity?4_194_304:16_777_216));if(t==null)throw new IllegalStateException("empty persisted data");f.complete(new Snap(id,x,z,t));}
   }catch(Exception|LinkageError e){f.completeExceptionally(e);}finally{jobs.decrementAndGet();}},Priority.LOW).queue();
   if(!queued){jobs.decrementAndGet();f.completeExceptionally(new IllegalStateException("not queued"));}
  }catch(RuntimeException|LinkageError e){jobs.decrementAndGet();f.completeExceptionally(e);}return f.minimalCompletionStage();
 }
}
