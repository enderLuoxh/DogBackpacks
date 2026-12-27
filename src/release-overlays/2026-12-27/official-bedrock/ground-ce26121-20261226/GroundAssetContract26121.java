package cn.bigblackdog.backpacks.integration;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.bukkit.plugin.Plugin;
import com.google.gson.*;

final class GroundAssetContract26121 {
 private static final String MODERN="26.12.1";
 private static final String ANCHOR="ce/world/dogbackpacks/placed_original_anchor/state_0";
 private static final String CRACK="ce/world/dogbackpacks/placed_cracks66_0/state_0";
 private static final String VISUAL="minecraft:heavy_weighted_pressure_plate[power=6]";
 private static final String CRACK_VISUAL="minecraft:glow_lichen[down=false,east=false,north=false,south=false,up=false,waterlogged=false,west=false]";
 private static final Map<String,String> TIERS=Map.of("leather","leather","copper","copper_ingot","iron","iron_ingot","gold","gold_ingot","diamond","diamond","netherite","netherite_ingot");
 private static final long LIMIT=40L*1024*1024;
 private static final String ROOT="assets/dogbackpacks/";
 private GroundAssetContract26121(){}
 static boolean version(String legacy,Object actual){return legacy.equals(actual)||MODERN.equals(actual);}
 static boolean javaPack(Path p,String legacy,Plugin ce)throws IOException,NoSuchAlgorithmException{return javaPack(p,legacy,ce.getPluginMeta().getVersion());}
 static boolean bedrockPack(Path p,String legacy,Plugin ce)throws IOException,NoSuchAlgorithmException{return bedrockPack(p,legacy,ce.getPluginMeta().getVersion());}
 static boolean javaPack(Path p,String legacy,String v)throws IOException,NoSuchAlgorithmException {
  if(!MODERN.equals(v))return "26.11".equals(v)&&digest(p,legacy);
  if(!validFile(p))return false;
  try(var z=new ZipFile(p.toFile())){
   if(!asset(z,"pack.mcmeta")||!asset(z,"assets/minecraft/font/shift.json")||!asset(z,ROOT+"font/gui.json"))return false;
   if(!asset(z,ROOT+"models/block/ground_original_anchor.json")||!asset(z,ROOT+"models/block/ground_cracks66_blank.json"))return false;
   for(String tier:TIERS.keySet()) {
    if(!asset(z,ROOT+"textures/ground_original/"+tier+".png"))return false;
    for(String suffix:List.of("","_diagonal")){
     String name=tier+suffix;
     if(!asset(z,ROOT+"items/ground_original/"+name+".json"))return false;
     if(!asset(z,ROOT+"models/item/ground_original/"+name+".json"))return false;
     for(int vId=1;vId<=3;vId++)if(!asset(z,ROOT+"models/item/ground_original/"+name+"_dye_"+vId+".json"))return false;
    }
   }
   return true;
  }
 }
 static boolean bedrockPack(Path p,String legacy,String v)throws IOException,NoSuchAlgorithmException{
  if(!MODERN.equals(v))return "26.11".equals(v)&&digest(p,legacy);
  if(!validFile(p))return false;
  try(var z=new ZipFile(p.toFile())){
   var fonts=json(z,"craftengine/fonts.json");
   if(fonts.get("version").getAsInt()!=3||!fonts.getAsJsonObject("gui_images").has("dogbackpacks:gui"))return false;
   var blocks=json(z,"craftengine/blocks.json").getAsJsonArray("entries");
   if(!registered(blocks,ANCHOR,VISUAL,38639,38639)||!registered(blocks,CRACK,CRACK_VISUAL,38640,38647))return false;
   var itemdb=json(z,"craftengine/items.json");if(!itemdb.get("source_version").getAsString().startsWith("26.3"))return false;
   var items=itemdb.getAsJsonArray("entries");
   var displays=json(z,"craftengine/model_displays.json").getAsJsonObject("items");
   var seen=new HashSet<String>();
   for(var item:items){
    var obj=item.getAsJsonObject();String model=name(obj,"model");
    if(!model.startsWith("dogbackpacks:ground_original/"))continue;
    String body=model.substring("dogbackpacks:ground_original/".length());
    String tier=body.endsWith("_diagonal")?body.substring(0,body.length()-9):body;
    if(!TIERS.containsKey(tier)||!seen.add(body)||!name(obj,"item_type").equals("minecraft:"+TIERS.get(tier)))return false;
    String id=name(obj,"bedrock_identifier");
    if(id.isBlank()||!variants(obj,id,displays))return false;
   }
   if(seen.size()!=12)return false;
   var pack=z.getEntry("client.mcpack");var proof=z.getEntry("craftengine/client.sha256");
   if(pack==null||proof==null||pack.getSize()<=0||pack.getSize()>LIMIT||proof.getSize()!=64)return false;
   String expected;try(var in=z.getInputStream(proof)){expected=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.US_ASCII);}
   try(var in=z.getInputStream(pack)){return sum(in).equalsIgnoreCase(expected);}
  }catch(IllegalStateException|IllegalArgumentException|NullPointerException malformed){return false;}
 }
 private static boolean variants(JsonObject row,String root,JsonObject displays){
  var flags=new HashSet<Integer>();
  for(var v:row.getAsJsonArray("variants")){
   var variant=v.getAsJsonObject();
   if(variant.has("world_view"))continue;
   var id=name(variant,"bedrock_identifier");
   if(!id.startsWith(root+"_v")||!displays.has(id))return false;
   var frames=displays.getAsJsonArray(id);
   if(frames.size()!=10)return false;
   for(var frame:frames)if(frame.getAsInt()<=0)return false;
   var cond=variant.getAsJsonArray("conditions");
   if(cond.size()!=2)return false;
   int mask=0, known=0;
   for(var c:cond){
    var condition=c.getAsJsonObject();
    if(!name(condition,"property").equals("custom_model_data"))return false;
    int i=condition.has("index")?condition.get("index").getAsInt():0;
    if(i<0||i>1||(known&(1<<i))!=0)return false;
    known|=1<<i;
    if(condition.get("expected").getAsBoolean())mask|=1<<i;
   }
   var resources=variant.getAsJsonObject("resources");
   if(!resources.get("generated").getAsBoolean()||!flags.add(mask))return false;
   int ground=resources.getAsJsonObject("tint_sources").get("ground").getAsInt();
   if(ground!=(mask==1?0:mask==2?1:-2))return false;
  }
  return flags.equals(Set.of(0,1,2,3));
 }
 private static boolean registered(JsonArray a,String key,String visual,int first,int last){
  int count=0;var found=new HashSet<Integer>();
  for(var e:a){
   var row=e.getAsJsonObject();
   if(!name(row,"name").equals(key))continue;
   if(!name(row,"java_state").equals(visual)||++count!=1)return false;
   for(var obj:row.getAsJsonArray("server_states")){
    int id=obj.getAsJsonObject().get("id").getAsInt();
    if(id<first||id>last||!found.add(id))return false;
   }
  }
  return count==1&&found.size()==last-first+1;
 }
 private static String name(JsonObject x,String key){var v=x.get(key);return v==null||v.isJsonNull()?"":v.getAsString();}
 private static boolean asset(ZipFile z,String n){var e=z.getEntry(n);return e!=null&&!e.isDirectory()&&e.getSize()>0&&e.getSize()<LIMIT;}
 private static JsonObject json(ZipFile z,String name)throws IOException{
  if(!asset(z,name))throw new IOException("Missing expected generated registry "+name);
  try(var reader=new InputStreamReader(z.getInputStream(z.getEntry(name)),java.nio.charset.StandardCharsets.UTF_8)){return JsonParser.parseReader(reader).getAsJsonObject();}
 }
 private static boolean validFile(Path p)throws IOException{return Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)&&Files.size(p)<=LIMIT;}
 private static boolean digest(Path p,String expected)throws IOException,NoSuchAlgorithmException{
  if(!validFile(p))return false;
  try(var in=Files.newInputStream(p)){return sum(in).equalsIgnoreCase(expected);}
 }
 private static String sum(InputStream in)throws IOException,NoSuchAlgorithmException{
  try(var hasher=new DigestInputStream(in,MessageDigest.getInstance("SHA-256"))){
   if(hasher.transferTo(OutputStream.nullOutputStream())>LIMIT)throw new IOException("Resource limit");
   return HexFormat.of().formatHex(hasher.getMessageDigest().digest());
  }
 }
}
