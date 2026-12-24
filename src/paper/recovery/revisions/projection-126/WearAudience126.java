package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.function.Function;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.craftbukkit.entity.CraftEntity;
import net.minecraft.world.phys.AABB;

/** One reconciliation only. Same Paper broad phase, exact original 48-block AABB and visibility. */
final class WearAudience126 {
 static final double RADIUS=48, CELL=8, HALF=CELL/2;
 private record Cell(World world,int x,int y,int z) {
   static Cell at(Location p){return new Cell(p.getWorld(),bin(p.getX()),bin(p.getY()),bin(p.getZ()));}
   private static int bin(double x){return (int)Math.floor(x/CELL);}
   private static double center(int x){return x*CELL+HALF;}
   Location center(){return new Location(world,center(x),center(y),center(z));}
 }
 private final Set<Cell> first=new HashSet<>(), shared=new HashSet<>();
 private final Map<Cell,Collection<Player>> broad=new HashMap<>();
 void hint(Location p){if(p.getWorld()!=null){var key=Cell.at(p);if(!first.add(key))shared.add(key);}}
 void collect(Player wearer,Location at,Set<UUID> output){
   collect(wearer,at,output,viewer->viewer instanceof CraftEntity ce?ce.getHandle().getBoundingBox():null);
 }
 // Same audience logic runs in the detached fixture with true NMS AABBs.
 void collect(Player wearer,Location at,Set<UUID> output,Function<Player,AABB> bounds){
   var here=Cell.at(at);
   if(!shared.contains(here)){
     for(var viewer:here.world.getNearbyPlayers(at,RADIUS))
       if(viewer!=wearer&&viewer.canSee(wearer))output.add(viewer.getUniqueId());
     return;
   }
   var peers=broad.computeIfAbsent(here,k->k.world.getNearbyPlayers(k.center(),RADIUS+HALF));
   // Sample each live bounding box; do not trust a cached visibility decision or expose cross-world viewers.
   var exact=new AABB(at.getX()-RADIUS,at.getY()-RADIUS,at.getZ()-RADIUS,at.getX()+RADIUS,at.getY()+RADIUS,at.getZ()+RADIUS);
   for(var viewer:peers){
     if(viewer==wearer||viewer.getWorld()!=here.world||!viewer.isOnline())continue;
     var box=bounds.apply(viewer);
     if(box!=null&&box.intersects(exact)&&viewer.canSee(wearer))output.add(viewer.getUniqueId());
   }
 }
}
