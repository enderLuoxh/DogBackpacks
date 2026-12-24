package cn.bigblackdog.backpacks.integration;
import java.util.*;
import static cn.bigblackdog.backpacks.integration.GroundRadius62Core.SourceKind;

/** Optional, fail-closed evidence of the current native event call site. No entity writes. */
final class NativeDrop124 {
 static boolean from(SourceKind kind,boolean spawn){
  try{return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(s->accept(kind,spawn,s.limit(80).iterator()));}
  catch(RuntimeException|LinkageError noProof){return false;}
 }
 static boolean accept(SourceKind kind,boolean spawn,Iterator<StackWalker.StackFrame> frames){
  boolean spawnSite=!spawn,throwSite=false,player=false;
  while(frames.hasNext()){
   var f=frames.next();var c=f.getClassName();var m=f.getMethodName();
   if(c.equals("org.bukkit.craftbukkit.event.CraftEventFactory")){
    if(m.equals("callItemSpawnEvent")){if(spawnSite)return false;spawnSite=true;}
    if(m.equals("handleBlockDropItemEvent"))return spawnSite&&kind==SourceKind.OWNER_MINED;
   }
   if(c.equals("net.minecraft.world.level.block.Block")&&m.equals("popResource"))
    return spawn&&spawnSite&&kind==SourceKind.PUBLIC_ELIGIBLE;
   if(c.equals("net.minecraft.world.entity.LivingEntity")&&m.equals("drop")){
    if(!spawnSite||kind!=SourceKind.OWNER_THROW)return false;
    throwSite=true;
   }
   if(c.equals("net.minecraft.server.level.ServerPlayer")&&m.equals("drop")&&f.getDescriptor().equals("(Z)Z"))player=true;
   if(c.equals("net.minecraft.server.network.ServerGamePacketListenerImpl")&&m.equals("handlePlayerAction"))
    return spawnSite&&throwSite&&player&&kind==SourceKind.OWNER_THROW;
  }
  return false;
 }
}
