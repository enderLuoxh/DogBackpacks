package cn.bigblackdog.backpacks.integration;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.*;
import cn.dogserver.warzone.api.*;
import java.lang.reflect.*;
import java.util.*;
public final class Guard176 {
 static <T>T proxy(Class<T> c,InvocationHandler h){return c.cast(Proxy.newProxyInstance(c.getClassLoader(),new Class[]{c},h));}
 static void ck(boolean a){if(!a)throw new AssertionError();}
 public static void main(String[] ignored)throws Exception {
  WarzoneMode safe=proxy(WarzoneMode.class,(p,m,a)->switch(m.getName()){case "id"->"safe";case "ownsWorld","isActive"->false;default->throw new AssertionError(m);});
  WarzoneMode owns=proxy(WarzoneMode.class,(p,m,a)->switch(m.getName()){case "id"->"owns";case "ownsWorld","isActive"->true;default->throw new AssertionError(m);});
  World w=proxy(World.class,(p,m,a)->{throw new AssertionError(m);});
  Player user=proxy(Player.class,(p,m,a)->{throw new AssertionError(m);});
  PlayerStateService states=proxy(PlayerStateService.class,(p,m,a)->switch(m.getName()){case "hasSnapshot"->false;case "owner"->Optional.empty();default->throw new AssertionError(m);});
  boolean[] protectedWorld={false},active={false},enabled={true};
  WarzonePlatform platform=proxy(WarzonePlatform.class,(p,m,a)->switch(m.getName()){
   case "isWarzoneWorld"->protectedWorld[0];case "modes"->List.of(safe);case "activeMode"->active[0]?Optional.of(safe):Optional.empty();
   case "playerStates"->states;default->throw new AssertionError(m);});
  Plugin war=proxy(Plugin.class,(p,m,a)->{if(m.getName().equals("isEnabled"))return enabled[0];throw new AssertionError(m);});
  PluginManager pm=proxy(PluginManager.class,(p,m,a)->{if(m.getName().equals("getPlugin")&&a[0].equals("DogWarzone"))return war;throw new AssertionError(m);});
  var actual=new RegisteredServiceProvider<>(WarzonePlatform.class,platform,ServicePriority.Normal,war);
  Plugin foreign=proxy(Plugin.class,(p,m,a)->{throw new AssertionError(m);});
  var wrong=new RegisteredServiceProvider<>(WarzonePlatform.class,platform,ServicePriority.Normal,foreign);
  var pool=new java.util.concurrent.atomic.AtomicReference<List<RegisteredServiceProvider<WarzonePlatform>>>(List.of(actual));
  ServicesManager sm=proxy(ServicesManager.class,(p,m,a)->{if(m.getName().equals("getRegistrations")&&a[0]==WarzonePlatform.class)return pool.get();throw new AssertionError(m);});
  Server server=proxy(Server.class,(p,m,a)->switch(m.getName()){case "getServicesManager"->sm;case "getPluginManager"->pm;default->throw new AssertionError(m);});
  Plugin host=proxy(Plugin.class,(p,m,a)->{if(m.getName().equals("getServer"))return server;throw new AssertionError(m);});
  var c=GroundAdmission48.class.getDeclaredConstructors()[0];c.setAccessible(true);
  var ground=c.newInstance(host,null,war,GroundAdmission48.Choice.disabled());
  var c2=OwnedClaimPickupDomain.class.getDeclaredConstructors()[0];c2.setAccessible(true);
  var pickup=c2.newInstance(host,null,war);
  var g=GroundAdmission48.class.getDeclaredMethod("platform");g.setAccessible(true);
  var h=OwnedClaimPickupDomain.class.getDeclaredMethod("platform");h.setAccessible(true);
  ck(g.invoke(ground)==platform&&h.invoke(pickup)==platform);
  pool.set(List.of(wrong));ck(g.invoke(ground)==null&&h.invoke(pickup)==null);
  pool.set(List.of(actual,wrong));ck(g.invoke(ground)==null&&h.invoke(pickup)==null);
  pool.set(List.of(actual));enabled[0]=false;ck(g.invoke(ground)==null&&h.invoke(pickup)==null);
  ck(GroundAdmission48.safeWorld(w,platform,List.of(safe)));
  ck(!GroundAdmission48.safeWorld(w,platform,List.of(owns)));
  ck(!GroundAdmission48.safeWorld(w,platform,List.of(safe,safe)));
  ck(!GroundAdmission48.safeWorld(w,platform,List.of()));
  protectedWorld[0]=true;ck(!GroundAdmission48.safeWorld(w,platform,List.of(safe)));
  ck(!OwnedClaimPickupDomain.outsideCompetitive(user,w,platform,List.of(safe)));
  protectedWorld[0]=false;ck(OwnedClaimPickupDomain.outsideCompetitive(user,w,platform,List.of(safe)));
  active[0]=true;ck(!OwnedClaimPickupDomain.outsideCompetitive(user,w,platform,List.of(safe)));
  System.out.println("GUARD176_EXACT_RUNTIME_POLICY_12");
 }
}
