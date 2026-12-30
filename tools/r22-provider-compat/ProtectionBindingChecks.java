package cn.bigblackdog.backpacks.integration;
import cn.dogserver.warzone.api.*;
import java.lang.reflect.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class ProtectionBindingChecks {
 static int count;
 static void check(String msg,boolean value){if(!value)throw new AssertionError(msg);count++;}
 static <T>T p(Class<T> type,InvocationHandler h){return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},h));}
 static WarzoneMode mode(String id, boolean owns,boolean active,boolean enabled) {
  return (WarzoneMode)Proxy.newProxyInstance(WarzoneMode.class.getClassLoader(),new Class<?>[]{WarzoneMode.class,Plugin.class},
   (obj,m,a)->switch(m.getName()){
      case "id"->id;
      case "ownsWorld"->owns;
      case "isActive"->active;
      case "isEnabled"->enabled;
      case "getName"->"DogArena";
      default->throw new UnsupportedOperationException(m.getName());
   });
 }
 static WarzonePlatform platform(boolean arena,boolean playerActive,boolean snapshot,boolean owner) {
  PlayerStateService st=p(PlayerStateService.class,(o,m,a)->switch(m.getName()){
    case "hasSnapshot"->snapshot;
    case "owner"->owner?Optional.of("arena"):Optional.empty();
    default->throw new UnsupportedOperationException(m.getName());
  });
  return p(WarzonePlatform.class,(o,m,a)->switch(m.getName()){
    case "isWarzoneWorld"->arena;
    case "activeMode"->playerActive?Optional.of(mode("arena",false,true,true)):Optional.empty();
    case "playerStates"->st;
    default->throw new UnsupportedOperationException(m.getName());
  });
 }
 public static void main(String[] args){
  World w=p(World.class,(o,m,a)->null);
  Player actor=p(Player.class,(o,m,a)->null);
  var good=mode("arena",false,false,true);
  var modes=List.of(good);
  var normal=platform(false,false,false,false);
  check("safe world",GroundAdmission48.safeWorld(w,normal,modes));
  check("missing platform",!GroundAdmission48.safeWorld(w,null,modes));
  check("missing modes",!GroundAdmission48.safeWorld(w,normal,List.of()));
  check("arena",!GroundAdmission48.safeWorld(w,platform(true,false,false,false),modes));
  check("owned mode world",!GroundAdmission48.safeWorld(w,normal,List.of(mode("arena",true,false,true))));
  check("duplicate modes",!GroundAdmission48.safeWorld(w,normal,List.of(good,good)));
  check("blank mode",!GroundAdmission48.safeWorld(w,normal,List.of(mode("",false,false,true))));
  check("normal player",OwnedClaimPickupDomain.outsideCompetitive(actor,w,normal,modes));
  check("absent arena",!OwnedClaimPickupDomain.outsideCompetitive(actor,w,normal,List.of(mode("other",false,false,true))));
  check("disabled arena",!OwnedClaimPickupDomain.outsideCompetitive(actor,w,normal,List.of(mode("arena",false,false,false))));
  check("active mode",!OwnedClaimPickupDomain.outsideCompetitive(actor,w,platform(false,true,false,false),modes));
  check("snapshot",!OwnedClaimPickupDomain.outsideCompetitive(actor,w,platform(false,false,true,false),modes));
  check("snapshot owner",!OwnedClaimPickupDomain.outsideCompetitive(actor,w,platform(false,false,false,true),modes));
  check("direct mode active",!OwnedClaimPickupDomain.outsideCompetitive(actor,w,normal,List.of(mode("arena",false,true,true))));
  check("direct mode owned",!OwnedClaimPickupDomain.outsideCompetitive(actor,w,normal,List.of(mode("arena",true,false,true))));
  check("duplicate active modes",!OwnedClaimPickupDomain.outsideCompetitive(actor,w,normal,List.of(good,good)));
  var broken=p(WarzoneMode.class,(o,m,a)->{throw new IllegalStateException("fault");});
  check("fault direct world",!GroundAdmission48.safeWorld(w,normal,List.of(broken)));
  check("fault arena",!OwnedClaimPickupDomain.outsideCompetitive(actor,w,normal,List.of(good,broken)));
  check("null owner",!Pair26122.ownedClass(ProtectionBindingChecks.class,null));
  Plugin enabled=p(Plugin.class,(o,m,a)->{
   if(m.getName().equals("isEnabled"))return true;
   if(m.getName().equals("getName"))return "DogWarzone";
   throw new AssertionError("unexpected provider API "+m.getName());
  });
  Plugin disabled=p(Plugin.class,(o,m,a)->false);
  check("wrong classloader denied",!Pair26122.ownedClass(ProtectionBindingChecks.class,enabled));
  check("disabled owned provider denied",!Pair26122.ownedClass(ProtectionBindingChecks.class,disabled));
  check("disabled API denied",!Pair26122.warzone(disabled));
  check("actual loaded API shape (without version accessor)",Pair26122.warzone(enabled));
  check("unowned residence API cannot authorize",!Pair26122.territory(enabled));
  System.out.println("PROTECTION_BINDINGS_OK checks="+count);
 }
}