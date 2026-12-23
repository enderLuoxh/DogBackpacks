
package cn.bigblackdog.backpacks.integration;
import cn.dogserver.warzone.api.*;
import java.lang.reflect.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import cn.bigblackdog.backpacks.menu.*;

public final class GroundScope49Checks {
 static int n;
 static final UUID A=UUID.randomUUID(), B=UUID.randomUUID(), C=UUID.randomUUID(), ALICE=UUID.randomUUID(), BOB=UUID.randomUUID();
 static void ck(boolean b,String m){if(!b)throw new AssertionError(m);n++;}
 static void deny(Runnable f){try{f.run();}catch(IllegalArgumentException expected){n++;return;}throw new AssertionError("must reject invalid config");}
 interface Call{Object call(Method m,Object[] a);}
 static <T>T proxy(Class<T> c,Call f){return c.cast(Proxy.newProxyInstance(c.getClassLoader(),new Class<?>[]{c},(p,m,a)->f.call(m,a)));}
 static GroundAdmission48.Choice choose(boolean pilot,boolean normal,List<String> worlds){
  return GroundAdmission48.select(pilot,normal,A.toString(),ALICE.toString(),worlds,Set.of(A,B)::contains,A::equals);
 }
 static WarzoneMode mode(String id,boolean owns,boolean active){
  return proxy(WarzoneMode.class,(m,a)->switch(m.getName()){
   case "id"->id;case "ownsWorld"->owns;case "isActive"->active;default->throw new AssertionError(m);
  });
 }
 static WarzonePlatform platform(boolean arena,boolean profile,boolean active){
  var saved=proxy(PlayerStateService.class,(m,a)->switch(m.getName()){
   case "hasSnapshot"->profile;case "owner"->Optional.empty();default->throw new AssertionError(m);
  });
  var mode=mode("arena",false,true);
  return proxy(WarzonePlatform.class,(m,a)->switch(m.getName()){
   case "isWarzoneWorld"->arena;case "activeMode"->active?Optional.of(mode):Optional.empty();case "playerStates"->saved;
   default->throw new AssertionError(m);
  });
 }
 public static void main(String[]args)throws Exception{
  var out=System.out;
  try(var c=new java.io.InputStreamReader(Objects.requireNonNull(GroundAdmission48.class.getResourceAsStream("/config.yml")),java.nio.charset.StandardCharsets.UTF_8)){
   var y=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(c);
   ck(!y.getBoolean("expanded46.enabled")&&!y.getBoolean("expanded46.normal.enabled")&&!y.getBoolean("expanded46.collect")&&y.contains("expanded46.normal.collect")&&!y.getBoolean("expanded46.normal.collect")&&y.getStringList("expanded46.normal.world-uuids").isEmpty(),"jar defaults cannot enable any ground mode or collector");
  }
  var off=choose(false,false,List.of("wildcard"));
  ck(off.mode()==GroundAdmission48.Mode.OFF&&!off.admits(A,ALICE)&&!off.collector(A,ALICE,true,true),"default off, not inferred from world");
  var pilot=choose(true,false,List.of(B.toString()));
  ck(pilot.mode()==GroundAdmission48.Mode.PILOT&&pilot.admits(A,ALICE)&&!pilot.admits(B,ALICE)&&!pilot.admits(A,BOB),"existing exact pilot scope remains");
  ck(pilot.collector(A,ALICE,true,false)&&!pilot.collector(A,BOB,true,false),"collector never expanded to a different player by default");
  var normal=choose(false,true,List.of(A.toString(),B.toString()));
  ck(normal.mode()==GroundAdmission48.Mode.STANDARD&&normal.admits(A,ALICE)&&normal.admits(B,BOB),"any legitimate actor in two exact per-world scopes");
  ck(normal.admits(A,BOB)&&!normal.admits(C,ALICE)&&!normal.admits(A,null),"normal is not actor-bound; unknown world/actor fails closed");
  ck(!normal.collector(A,ALICE,true,false)&&!normal.collector(B,BOB,true,false),"anonymous and pilot harvesting not adopted by standard");
  ck(!pilot.collector(A,ALICE,false,true),"standard switch never enables pilot");
  ck(normal.collector(A,ALICE,false,true)&&normal.collector(B,BOB,false,true),"two authorized UUIDs");
  ck(!normal.collector(C,ALICE,false,true)&&!normal.collector(A,null,false,true),"no unknown world or anonymous source");
  ck(!normal.collector(B,BOB,false,false)&&!pilot.collector(A,ALICE,false,false),"both off");
  ck(!normal.acceptsIntent("PILOT")&&!pilot.acceptsIntent("STANDARD")&&!off.acceptsIntent("PILOT"),"no cross-mode takeover");
  ck(normal.acceptsIntent("STANDARD")&&pilot.acceptsIntent("PILOT")&&!normal.acceptsIntent(""),"receipt mode");
  deny(()->choose(true,true,List.of(A.toString())));
  deny(()->choose(false,true,List.of()));
  deny(()->choose(false,true,List.of("*")));
  deny(()->choose(false,true,List.of(A.toString(),A.toString())));
  deny(()->choose(false,true,List.of(A.toString(),C.toString())));
  deny(()->choose(false,true,List.of("0-0-0-0-0")));
  deny(()->GroundAdmission48.select(true,false,B.toString(),ALICE.toString(),List.of(),Set.of(A,B)::contains,A::equals));
  deny(()->GroundAdmission48.select(true,false,A.toString(),"",List.of(),Set.of(A,B)::contains,A::equals));
  var w=proxy(World.class,(m,a)->m.getName().equals("getUID")?A:null);
  var p=proxy(Player.class,(m,a)->m.getName().equals("getWorld")?w:null);
  var ordinary=platform(false,false,false);var modes=List.of(mode("arena",false,false));
  ck(GroundAdmission48.safeWorld(w,ordinary,modes),"approved normal world accepted by delegated provider");
  ck(!GroundAdmission48.safeWorld(w,null,modes)&&!GroundAdmission48.safeWorld(w,ordinary,List.of()),"missing/empty provider denied");
  ck(!GroundAdmission48.safeWorld(w,platform(true,false,false),modes),"known arena rejected");
  ck(!GroundAdmission48.safeWorld(w,ordinary,List.of(mode("owned",true,false))),"direct mode world rejection");
  ck(!GroundAdmission48.safeWorld(w,ordinary,List.of(mode("a",false,false),mode("a",false,false))),"ambiguous provider cannot allow");
  ck(!GroundAdmission48.safeWorld(w,ordinary,List.of(mode("",false,false))),"unproven mode never allows");
  var broken=proxy(WarzoneMode.class,(m,a)->{throw new IllegalStateException("provider fault");});
  ck(!GroundAdmission48.safeWorld(w,ordinary,List.of(broken)),"fault in mode cannot allow");
  ck(OwnedClaimPickupDomain.outsideCompetitive(p,w,ordinary,modes),"normal actor accepted");
  ck(!OwnedClaimPickupDomain.outsideCompetitive(p,w,platform(false,true,false),modes),"durable saved arena inventory denied");
  ck(!OwnedClaimPickupDomain.outsideCompetitive(p,w,platform(false,false,true),modes),"current competitive actor denied");
  ck(!OwnedClaimPickupDomain.outsideCompetitive(p,w,ordinary,List.of(mode("active",false,true))),"active mode rejected directly");
  for(var state: Event.Result.values())
   ck(Ground46.stockPlacementAllowed(state,Event.Result.DEFAULT)==(state!=Event.Result.DENY)
    &&Ground46.stockPlacementAllowed(Event.Result.DEFAULT,state)==(state!=Event.Result.DENY),"honor both native interaction vetoes");
  Expanded46Checks.boot();
  for(var t:MenuRules.Tier.values()){
   var root=NmsMenuData.create(t,ALICE,UUID.randomUUID());var original=NmsMenuData.read(root);
   var cap=Expanded46Checks.cap;var proto=cap.prepare(root,BOB);var stack=proto.item();
   var box=new net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity(Expanded46Checks.POS,net.minecraft.world.level.block.Blocks.SHULKER_BOX.defaultBlockState());
   ck(stack.get(DataComponents.BLOCK_ENTITY_DATA).loadInto(box,Expanded46Checks.look),"recognized exact bag shell for new physical holder");
   box.applyComponentsFromItemStack(stack);
   ck(cap.placed(box,proto),"one genuine native BE and marker");
   var drop=cap.fromDrop(Capacity46.raw(box),box.getContents(),new ItemStack(Items.SHULKER_BOX));
   var after=NmsMenuData.read(drop);
   ck(after.owner().equals(original.owner())&&after.instance().equals(original.instance())&&after.profile().tier()==t,
    "transfer does not change previous creator, identity or tier");
  }
  out.println("GROUND_SCOPE49_OK checks="+n+" offline policy and authentic six-tier transferred bag; no multi-player/live claims certified.");
 }
}

