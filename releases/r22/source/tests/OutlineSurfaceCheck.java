package cn.bigblackdog.backpacks.integration;
import static cn.bigblackdog.backpacks.integration.Events.proxy;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.*;
import org.bukkit.event.block.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.*;
import org.bukkit.scheduler.*;
import org.bukkit.util.*;
import java.util.*;
class OutlineSurfaceCheck {
 static void ok(boolean p,String why){if(!p)throw new AssertionError(why);}
 static void run(){
  Surface[] surface={null};Runnable[] timer={null};int[] removed={0};
  var task=proxy(BukkitTask.class,(s,m,a)->m.equals("getTaskId")?9:null);
  var sched=proxy(BukkitScheduler.class,(s,m,a)-> {if(m.equals("runTaskTimer"))timer[0]=(Runnable)a[1];return task;});
  var pm=proxy(PluginManager.class,(s,m,a)->{if(m.equals("registerEvents")&&a[0] instanceof Surface l)surface[0]=l;return null;});
  var server=proxy(Server.class,(s,m,a)->switch(m){case "getLogger"->java.util.logging.Logger.getGlobal();case "getPluginManager"->pm;case "getScheduler"->sched;case "isPrimaryThread"->true;case "getName","getBukkitVersion","getVersion"->"outline fixture";default->null;});
  Bukkit.setServer(server);
  var host=proxy(Plugin.class,(s,m,a)->m.equals("isEnabled")?true:null);
  var id=UUID.randomUUID();var blocks=new Block[2];
  var world=proxy(World.class,(s,m,a)->switch(m){case "getUID"->id;case "isChunkLoaded"->true;case "getBlockAt"->blocks[0];default->null;});
  for(int i=0;i<2;i++){
   final int y=-i;
   blocks[i]=proxy(Block.class,(s,m,a)->switch(m){case "getWorld"->world;case "getX","getZ"->0;case "getY"->y;
    case "getBreakSpeed"->1f/30;case "getLocation"->new Location(world,0,y,0);case "getRelative"->blocks[1];default->null;});
  }
  Block[] outline={blocks[0]};
  var p=proxy(Player.class,(s,m,a)->switch(m){
    case "getWorld"->world;case "getGameMode"->GameMode.SURVIVAL;case "getUniqueId"->Check.actor;
    case "isOnline"->true;case "isDead"->false;case "getEyeLocation"->new Location(world,.5,.5,-2,0,0);
    case "rayTraceBlocks"->new RayTraceResult(new org.bukkit.util.Vector(.5,.5,.7),outline[0],BlockFace.NORTH);
    case "breakBlock"->{ok(a[0]==blocks[0],"never breaks support from acceleration");removed[0]++;yield true;}
    default->null;
  });
  final var hits=new GroundHit12(host,viewer->true);
  var actor=proxy(ItemDisplay.class,(s,m,a)->switch(m){case "isValid"->true;case "getEntityId"->21;case "getUniqueId"->id;case "getLocation"->new Location(world,.5,.5,.5);default->null;});
  hits.add(actor,block->true);
  Surface l=surface[0]; ItemStack item=new ItemStack(Material.IRON_PICKAXE);
  var bag=new BlockDamageEvent(p,blocks[0],BlockFace.NORTH,item,false);
  var grass=new BlockDamageEvent(p,blocks[1],BlockFace.NORTH,item,false);
  ApiFixture.inputY=-1;
  outline[0]=blocks[1];l.damage(grass);
  ok(l.strokes.isEmpty()&&!grass.isCancelled(),"exposed grass begins no backpack stroke and is not cancelled");
  l.damage(bag);for(int i=0;i<40;i++)timer[0].run();
  ok(removed[0]==0&&l.strokes.get(Check.actor).confirmed==0,"even a prior bag event cannot claim a real grass first hit");
  l.abort(new BlockDamageAbortEvent(p,blocks[0],item));
  outline[0]=blocks[0];l.damage(bag);for(int i=0;i<29;i++)timer[0].run();
  ok(removed[0]==0&&l.strokes.get(Check.actor).confirmed==29,"never early");
  timer[0].run();
  ok(removed[0]==1&&l.strokes.isEmpty(),"exact Paper bag first + real support confirmations qualify one native bag break");
  l.damage(bag);for(int i=0;i<15;i++)timer[0].run();
  ApiFixture.inputY=0;timer[0].run();
  ok(removed[0]==1&&l.strokes.isEmpty(),"no mixing two native targets");
  ApiFixture.inputY=-1;l.damage(bag);for(int i=0;i<15;i++)timer[0].run();
  outline[0]=blocks[1];timer[0].run();
  ok(removed[0]==1&&l.strokes.isEmpty(),"ray moved to real exposed support; no alias finish");
  outline[0]=blocks[0];l.damage(bag);for(int i=0;i<15;i++)timer[0].run();
  l.abort(new BlockDamageAbortEvent(p,blocks[1],item));
  ok(removed[0]==1&&l.strokes.isEmpty(),"support release terminates its qualified lane");
  ApiFixture.inputY=-2;l.damage(bag);for(int i=0;i<40;i++)timer[0].run();
  ok(removed[0]==1&&l.strokes.get(Check.actor).confirmed==0,"distinct outside target impossible");
  System.out.println("PASS Paper event sequence: strict matching, no support interception, 30 held confirmations, no lane mixing, no retarget/abort commit");
 }
 public static void main(String[] args)throws Exception {
  net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
  var regs=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
  net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
  org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
  ApiFixture.init();run();
 }
}