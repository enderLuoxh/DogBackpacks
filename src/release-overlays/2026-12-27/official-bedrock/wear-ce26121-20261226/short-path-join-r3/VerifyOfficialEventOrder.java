package cn.bigblackdog.backpacks.unified;
import java.lang.reflect.Proxy;
import java.util.*;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.bedrock.*;
public final class VerifyOfficialEventOrder {
 static GeyserConnection conn(){
  return (GeyserConnection)Proxy.newProxyInstance(GeyserConnection.class.getClassLoader(),new Class<?>[]{GeyserConnection.class},
   (obj, method, args)->{throw new AssertionError("Not expected to call "+method.getName());});
 }
 static class Old {
  Set<GeyserConnection> offered=Collections.newSetFromMap(new IdentityHashMap<>());
  Set<GeyserConnection> ready=Collections.newSetFromMap(new IdentityHashMap<>());
  void initialized(SessionInitializeEvent e){if(offered.contains(e.connection()))ready.add(e.connection());}
 }
 static void require(boolean x,String result){if(!x)throw new AssertionError(result);System.out.println("PASS "+result);}
 public static void main(String[] ignored){
  var c=conn();var companion=conn();var unknown=conn();var r=new Unified();
  var old=new Old();
  old.initialized(new SessionInitializeEvent(c));
  old.offered.add(c); // Official pack event follows initialization.
  require(!old.ready.contains(c),"bad b1352 callback ordering reproduces permanent fallback");
  require(!r.readyForNative(c),"fresh session not ready");
  r.recordPackOffer(c);
  require(!r.readyForNative(c),"exact pack offer alone not ready");
  r.joined(new SessionJoinEvent(unknown));
  require(!r.readyForNative(unknown),"joined without exact pack retains fallback");
  r.joined(new SessionJoinEvent(c));
  require(r.readyForNative(c),"offer then official join enables native projection");
  require(!r.readyForNative(companion),"separate observer cannot inherit wearer mode");
  r.recordPackOffer(companion);r.joined(new SessionJoinEvent(companion));
  require(r.readyForNative(c)&&r.readyForNative(companion),"independent ready wearer and observer");
  r.disconnected(new SessionDisconnectEvent(c,"offline fixture"));
  require(!r.readyForNative(c)&&r.readyForNative(companion),"disconnect removes only own ready state");
  r.joined(new SessionJoinEvent(c));
  require(!r.readyForNative(c),"disconnect invalidates own previous pack offer");
 }
}
