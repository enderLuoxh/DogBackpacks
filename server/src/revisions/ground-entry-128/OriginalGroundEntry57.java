package cn.bigblackdog.backpacks.integration;

import java.io.InputStream;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import cn.bigblackdog.backpacks.menu.MenuRules;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

final class OriginalGroundEntry57 {
 static final String CE="dogbackpacks:placed_original_anchor";
 static final String VIS="minecraft:heavy_weighted_pressure_plate[power=6]";
 static final int NATIVE=38639;
 static final String JAVA="9128415452895ef86237dd9c87bd351d1a858e35c3ab366ac5cc29afe13e4734";
 static final String BEDROCK="adb1a4162d3b51edc358f7890a6388437b8c32e60a17b335c5f468a2345961b2";
 record Pin(BlockState visual,OriginalGroundBody56.Paint paint){}
 static org.bukkit.scheduler.BukkitTask defer(JavaPlugin plugin,BackpackEngine e,BackpackService s,GroundAdmission48 a,
                                  java.util.function.Consumer<OriginalGroundProjection57> accept) throws Exception {
   if(a.mode()!=GroundAdmission48.Mode.STANDARD)throw new IllegalStateException("Pinned STANDARD world guard required");
   var ce=plugin.getServer().getPluginManager().getPlugin("CraftEngine");
   if(ce==null||!ce.isEnabled()||!"26.11".equals(ce.getPluginMeta().getVersion()))throw new IllegalStateException("Pinned CraftEngine 26.11 required");
   var c=plugin.getConfig();
   var j=Path.of(c.getString("ground-original57.java-pack",""));var b=Path.of(c.getString("ground-original57.bedrock-data",""));
   if(!sha(j,JAVA)||!sha(b,BEDROCK))throw new IllegalStateException("Exact original appearance pair must be staged");
   var visual=BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK,VIS,false).blockState();
   var pin=new Pin(visual,new OriginalGroundBody56.Paint(MenuRules.Tier.IRON,0,NATIVE,Block.getId(visual),CE));
   plugin.getLogger().info("Original ground .58 waiting for exact CraftEngine registration; no new stock placement while waiting");
   return new org.bukkit.scheduler.BukkitRunnable(){
      final CeStartupGate58<OriginalGroundEvents56.Target> gate=new CeStartupGate58<>(91);
      @Override public void run(){
         if(!plugin.isEnabled()||!s.originalRequested57||s.groundOriginal57!=null){cancel();return;}
         OriginalGroundEvents56.Target anchor=null;
         try{
          if(plugin.getServer().getPluginManager().getPlugin("CraftEngine")==ce&&ce.isEnabled()){
             var observed=OriginalGroundEvents56.actual(pin.paint);
             if(observed!=null&&observed.visible()==pin.visual)anchor=observed;
          }
         }catch(RuntimeException|LinkageError awaiting){/* bounded, diagnosed below */}
         switch(gate.tick(anchor)){
          case WAIT -> {return;}
          case STOP -> {
             cancel();plugin.getLogger().warning("Original ground .58 off (no purple fallback), tried "+
               gate.attempts()+" exact CraftEngine probes: "+diagnose(pin));return;
          }
          case READY -> {
             cancel();
             try{
                var registered=install(plugin,e,s,a,anchor);accept.accept(registered);
                plugin.getLogger().info("Original ground bag single carrier .66 anchored destroy-stage bridge active after "+gate.attempts()+
                   " probes; CE native "+pin.paint.nativeId()+", visual "+pin.paint.visualId()+
                   "; stock route remains for old bags only");
             }catch(RuntimeException|LinkageError refused){
                plugin.getLogger().warning("Original ground .58 registration failed (no purple fallback): "+refused.getMessage());
             }
          }
         }
      }
   }.runTaskTimer(plugin,1L,20L);
 }
 private static String diagnose(Pin pin){
   try{
     var n=net.momirealms.craftengine.bukkit.api.CraftEngineBlocks.byId(net.momirealms.craftengine.core.util.Key.of(CE));
     if(n==null)return CE+" definition absent";
     var st=n.defaultState();
     if(st==null||st.customBlockState()==null||st.visualBlockState()==null)return CE+" default state wrappers not yet registered";
     var nativeRaw=st.customBlockState();var visible=st.visualBlockState();
     return "expected native "+pin.paint.nativeId()+", visual "+pin.paint.visualId()+" "+VIS+
       "; found native "+nativeRaw.registryId()+", visual "+visible.registryId()+" "+visible.getAsString()+
       "; flags native block-entity/occlusion="+flags(nativeRaw.minecraftState())+
       "; visible block-entity/occlusion="+flags(visible.minecraftState());
   }catch(RuntimeException|LinkageError bad){return CE+" probe unavailable: "+bad.getClass().getSimpleName();}
 }
 private static String flags(Object s){return s instanceof BlockState a?a.hasBlockEntity()+"/"+a.canOcclude():"not a Paper block state";}
 private static OriginalGroundProjection57 install(JavaPlugin plugin,BackpackEngine e,BackpackService s,GroundAdmission48 a,
                                              OriginalGroundEvents56.Target anchor) {
   if(anchor==null||s.groundOriginal57!=null)throw new IllegalStateException("Original registration no longer complete or already bound");
   var core=new OriginalGroundEvents56(plugin,e,a,anchor,new OriginalGroundEvents56.Open(){
      public boolean busyActor(UUID id){return s.hasOpenMenu(id);}
      public boolean busyBag(UUID id){return e.groundBagInUse57(id);}
      public void open(org.bukkit.entity.Player p,BackpackEngine.Storage storage){s.openGround57(p,storage);}
   });
   core.crackBridge=GroundCracks66Bridge.bindOrNull(anchor);
   if(core.crackBridge==null&&plugin.getConfig().getBoolean(GroundCracks66Bridge.ENABLE,false))
      plugin.getLogger().warning("Exact crack runtime IDs/settings/physics do not match; legacy retrieval remains, new placement disabled.");
   var projection=new OriginalGroundProjection57(plugin,core);
   var pm=plugin.getServer().getPluginManager();
   try{
     pm.registerEvents(core,plugin);
     pm.registerEvents(projection,plugin);
     core.projection=projection;
     for(var id:a.worlds()){var w=Bukkit.getWorld(id);if(w!=null)for(var ch:w.getLoadedChunks())projection.loaded(ch);}
           if(plugin.getConfig().getBoolean(GroundRadius62Native.ENABLE,false)&&a.mode()==GroundAdmission48.Mode.STANDARD){
        var range=new GroundRadius62Native(core);
        try{
          pm.registerEvents(range,plugin);pm.registerEvents(range.menu,plugin);
          for(var id:a.worlds()){var w=Bukkit.getWorld(id);if(w!=null)for(var ch:w.getLoadedChunks())range.discover(ch);}
          Bukkit.getScheduler().runTaskTimer(plugin,range::pulse,5L,5L);
          core.radius=range;
          plugin.getLogger().info("Placed range collector recovery armed; accept-new="+range.accepting());
        }catch(RuntimeException|LinkageError failed){
          org.bukkit.event.HandlerList.unregisterAll(range);org.bukkit.event.HandlerList.unregisterAll(range.menu);
          plugin.getLogger().warning("Range collector not armed; no pickup permission or writes.");
        }
      }
           if(a.mode()==GroundAdmission48.Mode.STANDARD){
        var hopper=new GroundHopper65Native(core);
        try{
          pm.registerEvents(hopper,plugin);
          if(plugin.getConfig().getBoolean(GroundHopper65Native.ENABLE,false))
             plugin.getLogger().info("Placed backpack native hopper route enabled for proven same-chunk transfers only.");
        }catch(RuntimeException|LinkageError failed){
          org.bukkit.event.HandlerList.unregisterAll(hopper);
          plugin.getLogger().warning("Placed backpack hopper route unavailable; no transfers configured.");
        }
      }
     s.groundOriginal57=core;
     return projection;
   }catch(RuntimeException|LinkageError failure){
     org.bukkit.event.HandlerList.unregisterAll(core);
     org.bukkit.event.HandlerList.unregisterAll(projection);
     projection.close();
     throw failure;
   }

 }
 private static boolean sha(Path file,String expected)throws Exception{
   if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>40L*1024*1024)return false;
   var hasher=MessageDigest.getInstance("SHA-256");
   try(InputStream stream=Files.newInputStream(file)){var block=new byte[16384];for(int n;(n=stream.read(block))>=0;)if(n>0)hasher.update(block,0,n);}
   return HexFormat.of().formatHex(hasher.digest()).equals(expected);
 }
}









