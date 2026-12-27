package cn.bigblackdog.backpacks.integration;
import static cn.bigblackdog.backpacks.integration.TrimPaper150Checks.seam;
import java.util.*;
import org.bukkit.*;import org.bukkit.entity.*;import org.bukkit.block.*;
import org.bukkit.event.player.*;import org.bukkit.event.block.*;import org.bukkit.inventory.EquipmentSlot;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.util.RayTraceResult;
class HitChecks12 {
 static int checks;
 static void check(boolean pass){if(!pass)throw new AssertionError("hit "+checks);checks++;}
 static void run(){
 var actor=new TrimPaper150Checks.Actor(PreviewR11Checks.nbt,PreviewR11Checks.engine);
 var id=UUID.randomUUID();var uid=UUID.randomUUID();Block[] blocks=new Block[3];
 World world=seam(World.class,(m,a)->switch(m){
 case "getUID"->uid;case "isChunkLoaded"->true;
 case "getBlockAt"->blocks[0];default->null;});
 for(int i=0;i<3;i++){int n=i;blocks[i]=seam(Block.class,(m,a)->switch(m){case "getWorld"->world;case "getX"->0;case "getY"->n==1?63:64;case "getZ"->n==2?-1:0;case "getType"->Material.STONE;default->null;});}
 var display=seam(ItemDisplay.class,(m,a)->switch(m){case "getLocation"->new Location(world,.5,64.5,.5);case "getUniqueId"->id;case "isValid"->true;default->null;});
 var bedrock=new boolean[]{true};var current=new boolean[]{true};var wall=new boolean[]{false};int[] count={0};
 var hit=new GroundHit12(actor.plugin,p->bedrock[0]);hit.add(display,b->current[0]&&b==blocks[0]);
 for(var mode:List.of(GameMode.SURVIVAL,GameMode.CREATIVE)){
 var p=seam(Player.class,(m,a)->switch(m){
 case "getWorld"->world;case "getEyeLocation"->new Location(world,.5,64.5,-2,0,0);
 case "getGameMode"->mode;case "isOnline"->true;
 case "rayTraceBlocks"->wall[0]?new RayTraceResult(new org.bukkit.util.Vector(.5,64.5,-1),blocks[2],BlockFace.NORTH):null;
 case "breakBlock"->{check(a[0]==blocks[0]);count[0]++;yield false;}default->null;});
 for(int kind=0;kind<3;kind++){
 int before=count[0];
 Runnable fire=()->hit.click(new PlayerInteractEvent(p,Action.LEFT_CLICK_BLOCK,null,blocks[0],BlockFace.NORTH,EquipmentSlot.HAND));
 if(kind==0)fire.run();else if(kind==1)hit.click(new PlayerInteractEvent(p,Action.LEFT_CLICK_AIR,null,null,BlockFace.SELF,EquipmentSlot.HAND));
 else hit.attack(new PrePlayerAttackEntityEvent(p,display,true));
 check(actor.nextTick.size()==1);fire.run();check(actor.nextTick.size()==1);actor.nextTick.removeFirst().run();check(count[0]==before+1);
 bedrock[0]=false;fire.run();bedrock[0]=true;wall[0]=true;fire.run();wall[0]=false;
 hit.click(new PlayerInteractEvent(p,Action.LEFT_CLICK_BLOCK,null,blocks[1],BlockFace.UP,EquipmentSlot.HAND));
 check(actor.nextTick.isEmpty());fire.run();current[0]=false;actor.nextTick.removeFirst().run();current[0]=true;check(count[0]==before+1);
 }
 }
 System.out.println("PASS "+checks+" direct-hit assertions: left-block, left-air, attack -> Paper breakBlock on anchor only, support/Java/occluded/replaced excluded. Mock player, no real BlockBreakEvent.");
 }
 public static void main(String[] args){try{PreviewR11Checks.main(args);StandChecks.run();run();System.exit(0);}catch(Throwable e){e.printStackTrace();System.exit(1);}}
}
