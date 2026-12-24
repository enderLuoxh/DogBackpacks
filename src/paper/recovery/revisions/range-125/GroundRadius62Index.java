package cn.bigblackdog.backpacks.integration;
import java.util.*;
import net.minecraft.core.BlockPos;
import static cn.bigblackdog.backpacks.integration.GroundRadius62Core.HORIZONTAL_RADIUS;

/** Loaded anchor/candidate index, no entity enumeration. Listeners may supply only native, uncancelled events.
 * This index proposes targets, not permissions or transfers. Merge always invalidates both UUID observations. */
final class GroundRadius62Index {
 static final int ANCHORS_PER_CHUNK=24, TOTAL_PENDING=128, PER_PULSE=16, MAX_AGE=1200, MAX_CANDIDATES=64;
 record Anchor(UUID world,BlockPos pos,UUID placement,UUID owner){
  Anchor { Objects.requireNonNull(world);pos=Objects.requireNonNull(pos).immutable();Objects.requireNonNull(placement);Objects.requireNonNull(owner); }
 }
 record Chunk(UUID world,int x,int z){}
 record Seen(UUID world,UUID entity,UUID actor,GroundRadius62Core.SourceKind kind,int tick){}
 private final Map<Chunk,LinkedHashMap<BlockPos,Anchor>> anchors=new HashMap<>();
 private final LinkedHashSet<Anchor> coverage=new LinkedHashSet<>();
 final GroundRadius71Pages<Anchor> pages=new GroundRadius71Pages<>();
 private final LinkedHashMap<UUID,Seen> candidates=new LinkedHashMap<>();
 private final Set<UUID> invalidatedThisTick=new HashSet<>();
 private int lifecycleTick;
 private static Chunk chunk(UUID w,BlockPos p){return new Chunk(w,p.getX()>>4,p.getZ()>>4);}
 boolean known(Anchor a){
   var row=anchors.get(chunk(a.world,a.pos));return row!=null&&a.equals(row.get(a.pos));
 }
 boolean track(Anchor a){
  var row=anchors.computeIfAbsent(chunk(a.world,a.pos),c->new LinkedHashMap<>());
  if(!row.containsKey(a.pos)&&row.size()>=ANCHORS_PER_CHUNK)return false;
  var previous=row.put(a.pos,a);if(previous!=null&&!a.equals(previous)){coverage.remove(previous);pages.forget(previous);}coverage.add(a);return true;
 }
 void forget(Anchor a){var c=chunk(a.world,a.pos);var r=anchors.get(c);if(r!=null){r.remove(a.pos,a);coverage.remove(a);pages.forget(a);if(r.isEmpty())anchors.remove(c);}}
 void unload(UUID world,int x,int z){var gone=anchors.remove(new Chunk(world,x,z));if(gone!=null){coverage.removeAll(gone.values());gone.values().forEach(pages::forget);}}
 Anchor nextCoverage(){if(coverage.isEmpty())return null;var a=coverage.removeFirst();coverage.add(a);return a;}
 void tick(int tick){if(tick!=lifecycleTick){invalidatedThisTick.clear();lifecycleTick=tick;}}
 void invalidate(UUID entity,int tick){tick(tick);candidates.remove(entity);if(invalidatedThisTick.size()<TOTAL_PENDING*2)invalidatedThisTick.add(entity);}
 static double distance(BlockPos p,double x,double y,double z){double dx=x-p.getX()-.5,dy=y-p.getY()-.5,dz=z-p.getZ()-.5;return dx*dx+dy*dy+dz*dz;}
 List<Anchor> nearby(UUID world,double x,double y,double z) {
  if(world==null||!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z)||Math.abs(x)>30_000_100||Math.abs(z)>30_000_100||Math.abs(y)>4096)return List.of();
  int lowX=((int)Math.floor(x-HORIZONTAL_RADIUS))>>4, highX=((int)Math.floor(x+HORIZONTAL_RADIUS))>>4,lowZ=((int)Math.floor(z-HORIZONTAL_RADIUS))>>4, highZ=((int)Math.floor(z+HORIZONTAL_RADIUS))>>4;
  var found=new ArrayList<Anchor>();
  for(int cx=lowX;cx<=highX;cx++)for(int cz=lowZ;cz<=highZ;cz++){
    var row=anchors.get(new Chunk(world,cx,cz));if(row==null)continue;
    for(Anchor a:row.values())if(GroundRadius62Core.within(a.pos.getX(),a.pos.getY(),a.pos.getZ(),x,y,z)){if(found.size()==MAX_CANDIDATES)return List.of();found.add(a);}
  }
  found.sort(Comparator.comparingDouble((Anchor a)->distance(a.pos,x,y,z)).thenComparingLong(a->a.pos.asLong()).thenComparing(a->a.placement));
  return List.copyOf(found);
 }
 boolean observe(Seen s,double x,double y,double z){
  if(s==null||s.entity==null||s.kind==null||(s.kind==GroundRadius62Core.SourceKind.PUBLIC_ELIGIBLE?s.actor!=null:s.actor==null))return false;
  tick(s.tick);if(invalidatedThisTick.contains(s.entity)||nearby(s.world,x,y,z).isEmpty())return false;
  var previous=candidates.get(s.entity);
  if(previous==null){if(candidates.size()>=TOTAL_PENDING)return false;candidates.put(s.entity,s);return true;}
  if(!s.world.equals(previous.world)||previous.kind!=GroundRadius62Core.SourceKind.PUBLIC_ELIGIBLE&&
   s.kind!=GroundRadius62Core.SourceKind.PUBLIC_ELIGIBLE&&(!previous.actor.equals(s.actor)||previous.kind!=s.kind)){
    invalidate(s.entity,s.tick);return false;
  }
  // More exact player evidence supersedes a generic spawn event; never downgrade owned provenance.
  if(previous.kind==GroundRadius62Core.SourceKind.PUBLIC_ELIGIBLE&&s.kind!=previous.kind)candidates.put(s.entity,s);
  return true;
 }
 // Advance ONE already queued item; never invent an observation or displace the FIFO recovery path.
 // Borrow from the next page, not an additional polling budget. At most one per five ticks.
 private boolean landingBorrowed, hadLanding;
 private int lastLanding;
 Seen takeLanding(Seen expected,int now){
  if(landingBorrowed||hadLanding&&Integer.toUnsignedLong(now-lastLanding)<5)return null;
  if(Integer.toUnsignedLong(now-expected.tick)>MAX_AGE||!candidates.remove(expected.entity,expected))return null;
  landingBorrowed=true;hadLanding=true;lastLanding=now;return expected;
 }
 List<Seen> poll(int now){
  int limit=PER_PULSE-(landingBorrowed?1:0);landingBorrowed=false;
  tick(now);var batch=new ArrayList<Seen>();int checked=0;
  while(!candidates.isEmpty()&&checked++<limit){var s=candidates.pollFirstEntry().getValue();
    if(Integer.toUnsignedLong(now-s.tick)<=MAX_AGE)batch.add(s);
  }
  return List.copyOf(batch);
 }
 void retry(Seen s,int now){tick(now);if(Integer.toUnsignedLong(now-s.tick)<=MAX_AGE&&!invalidatedThisTick.contains(s.entity)&&candidates.size()<TOTAL_PENDING)candidates.putIfAbsent(s.entity,s);}
}
