
package cn.bigblackdog.backpacks.integration;

import cn.dogserver.warzone.api.WarzonePlatform;
import cn.dogserver.warzone.api.WarzoneMode;
import com.bekvon.bukkit.residence.Residence;
import com.bekvon.bukkit.residence.containers.Flags;
import com.bekvon.bukkit.residence.protection.FlagPermissions;
import com.bekvon.bukkit.residence.listeners.ResidenceBlockListener;
import io.papermc.paper.ServerBuildInfo;
import java.util.*;
import java.util.function.Predicate;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class GroundAdmission48 {
 enum Mode { OFF, PILOT, STANDARD }
 record Choice(Mode mode,Set<UUID> worlds,UUID actor){
  Choice{worlds=Set.copyOf(worlds);}
  static Choice disabled(){return new Choice(Mode.OFF,Set.of(),null);}
  boolean includes(UUID w){return w!=null&&worlds.contains(w);}
  boolean admits(UUID w,UUID p){return p!=null&&includes(w)&&(mode==Mode.STANDARD||mode==Mode.PILOT&&p.equals(actor));}
  boolean collectEnabled(boolean pilot,boolean standard){
    return mode==Mode.PILOT?pilot:mode==Mode.STANDARD&&standard;
  }
  boolean collector(UUID w,UUID p,boolean pilot,boolean standard){return admits(w,p)&&collectEnabled(pilot,standard);}
  boolean acceptsIntent(String recorded){return mode!=Mode.OFF&&mode.name().equals(recorded);}
 }
 static Choice select(boolean pilot,boolean normal,String pilotWorld,String pilotActor,List<String> worlds,Predicate<UUID> loaded,Predicate<UUID> home){
  if(!pilot&&!normal)return Choice.disabled();
  if(pilot&&normal)throw new IllegalArgumentException("Pilot and normal switches are mutually exclusive");
  if(pilot){
   var w=exact(pilotWorld);var p=exact(pilotActor);
   if(!loaded.test(w)||!home.test(w))throw new IllegalArgumentException("Pilot needs its exact loaded home_world");
   return new Choice(Mode.PILOT,Set.of(w),p);
  }
  if(worlds==null||worlds.isEmpty()||worlds.size()>32)throw new IllegalArgumentException("Explicit normal world UUID list required");
  var allowed=new HashSet<UUID>();
  for(String row:worlds){var id=exact(row);if(!allowed.add(id)||!loaded.test(id))throw new IllegalArgumentException("Unknown, unavailable or repeated normal world");}
  return new Choice(Mode.STANDARD,allowed,null);
 }
 private static UUID exact(String id){
  if(id==null)throw new IllegalArgumentException("Missing exact UUID");
  var value=UUID.fromString(id);
  if(!value.toString().equalsIgnoreCase(id)||value.equals(new UUID(0,0)))throw new IllegalArgumentException("Missing or malformed UUID");
  return value;
 }
 private final Plugin plugin;
 private final Residence residence;
 private final Plugin war;
 private final Choice choice;
 private GroundAdmission48(Plugin p,Residence r,Plugin w,Choice c){plugin=p;residence=r;war=w;choice=c;}
 static GroundAdmission48 build(Plugin p,Choice c){
  var manager=p.getServer().getPluginManager();
  if(!(manager.getPlugin("Residence") instanceof Residence r)||!r.isEnabled()||!"6.0.4.2".equals(r.getPluginMeta().getVersion())||r.getResidenceManager()==null)
   throw new IllegalStateException("Pinned Residence unavailable");
  var ds=manager.getPlugin("DogWarzone");
  var policy=new GroundAdmission48(p,r,ds,c);
  if(c.mode()==Mode.STANDARD){
   var paper=ServerBuildInfo.buildInfo();
   if(!paper.brandId().equals(ServerBuildInfo.BRAND_PAPER_ID)||!paper.minecraftVersionId().equals("26.3")||paper.buildNumber().orElse(-1)!=273)
    throw new IllegalStateException("Unverified native placement environment");
   if(!pinned(ResidenceBlockListener.class,"e9c23b1ef58a5d6338147f1f7f1a2910a2546d7cc5ed4c8beed0d94d1adf618b")
      ||!pinned(FlagPermissions.class,"94b56e170c142c597fb651af69d16ef9568fa8c19193d6b44068164f08d01fe5"))
    throw new IllegalStateException("Residence permission bindings differ");
   if(ds==null||!ds.isEnabled()||!"2.2.9".equals(ds.getPluginMeta().getVersion()))
    throw new IllegalStateException("Pinned arena boundary unavailable");
   var z=policy.platform();if(z==null||!pinned(z.getClass(),"39246a3fdbd728481f65261bfcaea14c9ce5806877df85df879085762b83a019"))
    throw new IllegalStateException("Arena protection contract unavailable");
   for(var id:c.worlds())if(!policy.world(p.getServer().getWorld(id)))throw new IllegalStateException("Normal world is not protected or has unobserved hopper events");
  }
  return policy;
 }
 private static boolean pinned(Class<?> c,String sha){try{return GroundShell48.classMatches(c,sha);}catch(Exception|LinkageError denied){return false;}}
 private WarzonePlatform platform(){
  if(war==null||!war.isEnabled()||plugin.getServer().getPluginManager().getPlugin("DogWarzone")!=war)return null;
  var all=plugin.getServer().getServicesManager().getRegistrations(WarzonePlatform.class);
  if(all.size()!=1)return null;
  var e=all.iterator().next();return e.getPlugin()==war?e.getProvider():null;
 }
 static boolean safeWorld(World w,WarzonePlatform scope,Collection<WarzoneMode> modes){
  if(w==null||scope==null||modes==null||modes.isEmpty())return false;
  try{
   if(scope.isWarzoneWorld(w))return false;
   var ids=new HashSet<String>();for(var m:modes){
    String id=m.id();if(id==null||id.isBlank()||!ids.add(id)||m.ownsWorld(w))return false;
   }
   return true;
  }catch(RuntimeException|LinkageError denied){return false;}
 }
 Mode mode(){return choice.mode();}
 Set<UUID> worlds(){return choice.worlds();}
 boolean world(World w){
  try{
   if(!Bukkit.isPrimaryThread()||w==null||!choice.includes(w.getUID())||Bukkit.getWorld(w.getUID())!=w||
     !residence.isEnabled()||plugin.getServer().getPluginManager().getPlugin("Residence")!=residence||residence.getResidenceManager()==null)
    return false;
   if(mode()==Mode.PILOT)return "home_world".equals(w.getName());
   if(!(w instanceof CraftWorld cw)||cw.getHandle().paperConfig().hopper.disableMoveEvent||residence.isDisabledWorldListener(w))return false;
   if(!Flags.container.isGlobalyEnabled()||!Flags.place.isGlobalyEnabled()||!Flags.destroy.isGlobalyEnabled())return false;
   var zone=platform();return zone!=null&&safeWorld(w,zone,List.copyOf(zone.modes()));
  }catch(RuntimeException|LinkageError denied){return false;}
 }
 boolean player(Player p){
  try{
   if(p==null||!p.isOnline()||p.isDead()||p.hasMetadata("NPC")||
     p.getGameMode()!=GameMode.SURVIVAL&&p.getGameMode()!=GameMode.CREATIVE||!p.hasPermission("dogbackpacks.integration.use")||
     !choice.admits(p.getWorld().getUID(),p.getUniqueId())||!world(p.getWorld()))return false;
   if(mode()==Mode.PILOT)return true;
   var zone=platform();return zone!=null&&OwnedClaimPickupDomain.outsideCompetitive(p,p.getWorld(),zone,List.copyOf(zone.modes()));
  }catch(RuntimeException|LinkageError denied){return false;}
 }
 Choice choice(){return choice;}
 boolean collection(){
    var c=plugin.getConfig();
    return choice.collectEnabled(c.getBoolean("expanded46.collect",false),c.getBoolean("expanded46.normal.collect",false))
      &&c.getBoolean("expanded46.enabled",false)==(mode()==Mode.PILOT)
      &&c.getBoolean("expanded46.normal.enabled",false)==(mode()==Mode.STANDARD)
      &&c.getBoolean("carried-protection.owned-residence-pickup",false);
 }
 boolean collector(Player p){return p!=null&&p.getGameMode()==GameMode.SURVIVAL&&collection()&&choice.collector(p.getWorld().getUID(),p.getUniqueId(),plugin.getConfig().getBoolean("expanded46.collect",false),plugin.getConfig().getBoolean("expanded46.normal.collect",false))&&player(p);}
 boolean build(Player p,Block b){
  try{return at(p,b)&&ResidenceBlockListener.canPlaceBlock(p,b,false);}catch(RuntimeException|LinkageError denied){return false;}
 }
 boolean container(Player p,Block b){
  try{return at(p,b)&&!FlagPermissions.shouldDenyAndNotify(p,b,Flags.container,Flags.use,false);}catch(RuntimeException|LinkageError denied){return false;}
 }
 boolean breakBlock(Player p,Block b){
  try{return at(p,b)&&ResidenceBlockListener.canBreakBlock(p,b,false);}catch(RuntimeException|LinkageError denied){return false;}
 }
 private boolean at(Player p,Block b){
  return b!=null&&player(p)&&p.getWorld()==b.getWorld()&&!residence.isDisabledWorldListener(b)
     &&b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4);
 }
}

