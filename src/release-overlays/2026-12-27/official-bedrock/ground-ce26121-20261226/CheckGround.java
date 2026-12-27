package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import cn.bigblackdog.backpacks.menu.MenuScreen.*;
import cn.bigblackdog.backpacks.menu.MenuRules.*;
import java.util.*;
import java.nio.file.*;
import java.security.MessageDigest;
import org.bukkit.Material;

public final class CheckGround {
 static void expect(boolean x,String name) {
    if(!x) throw new AssertionError(name); System.out.println("PASS "+name);
 }
 public static void main(String[] a) throws Exception {
  if(a.length==3&&a[0].equals("--generated")) { expect(GroundAssetContract26121.javaPack(Path.of(a[1]),"","26.12.1"),"official generated Java ground + GUI"); expect(GroundAssetContract26121.bedrockPack(Path.of(a[2]),"","26.12.1"),"official generated Bedrock ground + GUI"); return; }
  expect(Class.forName("cn.bigblackdog.backpacks.integration.OriginalGroundEntry57",false,CheckGround.class.getClassLoader()).getDeclaredMethods().length>0,"patched Paper entry links against exact CE 26.12.1 dependency set");
  Path oldJava=Path.of(a[0]), addedJava=Path.of(a[1]), actualBE=Path.of(a[2]);
  expect(GroundAssetContract26121.version("26.11","26.11"),"legacy admission preserved");
  expect(GroundAssetContract26121.version("26.11","26.12.1"),"target version admission");
  expect(!GroundAssetContract26121.version("26.11","26.12.2"),"unknown versions rejected");
  expect(!GroundAssetContract26121.javaPack(oldJava,"ignored","26.12.1"),"current Java ZIP cannot render placed backpack");
  expect(GroundAssetContract26121.javaPack(addedJava,"ignored","26.12.1"),"merged Java ZIP has 12 ground models, all dynamic dye definitions and existing GUI/anchors");
  expect(!GroundAssetContract26121.bedrockPack(actualBE,"ignored","26.12.1"),"current Bedrock data cannot render placed backpack");
  var sha=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(oldJava)));
  expect(GroundAssetContract26121.javaPack(oldJava,sha,"26.11"),"legacy branch still accepts exact original verified digest");
  expect(!GroundAssetContract26121.javaPack(addedJava,sha,"26.11"),"legacy branch rejects changed original");
  var items = new Items<String>() {
    public String empty() { return ""; } public boolean empty(String v) { return v.isEmpty(); }
    public int count(String v) { return v.isEmpty() ? 0 : 1; } public int max(String v) { return 64; }
    public boolean same(String u,String v) { return u.equals(v); } public String count(String v,int n) { return n>0?v:""; }
    public String key(String v) { return v; } public boolean storable(String v) { return true; }
    public boolean upgrade(String v,Tier t) { return false; } public Color dye(String v) { return null; }
  };
  var profile=Profile.defaults();
  var snapshot=new Snapshot<String>(1L,0,profile,Collections.nCopies(27,""),Collections.nCopies(MenuRules.PLAYER,""));
  var rules=new MenuRules<>(items);
  var state=new State(Tab.TOOLS,Mode.NORMAL,0,Filter.ALL);
  var art=PaperMenuUi.class.getDeclaredMethod("material",Control.class); art.setAccessible(true);
  for(Wear wear:List.of(Wear.SELECT,Wear.FUSED,Wear.FUSED_WORN,Wear.NONE)){
    var frame=MenuScreen.frame(state,snapshot,rules,Features.NONE,wear,true);
    Control item=frame.cells().get(16).control();
    expect(item==Control.RANGE_PICKUP && art.invoke(null,item)==Material.HOPPER,"slot 16 is actual range action + HOPPER ["+wear+"]");
    expect(MenuScreen.top(frame,16,true).extra()==Control.RANGE_PICKUP,"slot dispatch keeps same action ["+wear+"]");
  }
  var original=MenuScreen.frame(state,snapshot,rules,Features.NONE,Wear.FUSED,false);
  var guide=original.cells().get(16).control();
  expect(guide==Control.FUSED_GUIDE&&art.invoke(null,guide)==Material.IRON_CHESTPLATE,"reproduce original no-range slot: it was a separate fusion guide, not a mispainted hopper");
 }
}
