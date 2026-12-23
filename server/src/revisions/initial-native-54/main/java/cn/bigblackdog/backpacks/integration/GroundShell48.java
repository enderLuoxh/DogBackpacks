
package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import io.papermc.paper.ServerBuildInfo;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.world.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/** Local-only visual. Never owns slots or takes over menu, permission, drop or hopper events. */
final class GroundShell48 implements Listener,AutoCloseable {
 static final NamespacedKey FACING=new NamespacedKey("dogbackpacks","shell_heading48");
 static final String SHULKER_CLASS="73756fbfd1c8e94b2a5ec3ed0e2ac85fa80a6220cd68c288a06d4da6075edf37";
 static final String MENU_CLASS="4de7baab2fb53bce726f38fb09f51d807ad18164b7ab055eca56d27a78d0f5df";
 static final String GEYSER_JAR="9c795161ce48179b15a46190ea3d68b0ab4e3b08ca1afe3b11d43c180889f112";
 static final String EXT_JAR="79b97a15ed7cea72d1c1e9973f3deba637698a1cae983d12a1aeae71798da417";
 static final List<String> DIRECTIONS=List.of("n","ne","e","se","s","sw","w","nw");
 private static final int LIMIT=2048, SLICE=64;
 private final JavaPlugin plugin;
 private final Capacity46 codec;
 private final Set<UUID> worlds;
 private final UUID javaPack;
 private final Object geyserApi;
 private final java.lang.reflect.Method connection;
 private final Set<UUID> javaReady=new HashSet<>();
 private final Set<ChunkKey> pending=new LinkedHashSet<>();
 private final LinkedHashMap<Site,Entry> projected=new LinkedHashMap<>();
 private BukkitTask task;
 private boolean closed;
 private record Site(UUID world,BlockPos pos){}
 private record ChunkKey(UUID world,int x,int z){}
 private record Style(MenuRules.Tier tier,int yaw){}
 private record Entry(ShulkerBoxBlockEntity box,ItemDisplay display){}
 private GroundShell48(JavaPlugin p,Capacity46 codec,Set<UUID> worlds,UUID javaPack,Object api,java.lang.reflect.Method conn){
  this.plugin=p;this.codec=codec;this.worlds=Set.copyOf(worlds);this.javaPack=javaPack;this.geyserApi=api;this.connection=conn;
 }
 static String hash(InputStream in,String algorithm)throws IOException,NoSuchAlgorithmException{
  var d=MessageDigest.getInstance(algorithm);var a=new byte[16384];for(int n;(n=in.read(a))!=-1;)d.update(a,0,n);
  return HexFormat.of().formatHex(d.digest());
 }
 private static String file(Path p,String a)throws IOException,NoSuchAlgorithmException{
  if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>150_000_000)throw new IOException("Required prebuilt file missing");
  try(var in=Files.newInputStream(p)){return hash(in,a);}
 }
 private static boolean match(Path p,String s)throws IOException,NoSuchAlgorithmException{
  return s!=null&&s.matches("[0-9a-f]{64}")&&s.equals(file(p,"SHA-256"));
 }
 private static Path singleJar(Path p,String glob)throws IOException{
  try(var s=Files.newDirectoryStream(p,glob)){
   var it=s.iterator();if(!it.hasNext())throw new IOException("Pinned provider not installed");
   var f=it.next();if(it.hasNext())throw new IOException("Ambiguous provider");return f;
  }
 }
 static boolean classMatches(Class<?> c,String h)throws IOException,NoSuchAlgorithmException{
  try(var in=c.getResourceAsStream(c.getSimpleName()+".class")){return in!=null&&h.equals(hash(in,"SHA-256"));}
 }
 static UUID javaOffer(String sha1){
  if(!sha1.matches("[0-9a-f]{40}"))throw new IllegalArgumentException("Expected self-hosted pack SHA-1");
  return UUID.nameUUIDFromBytes(sha1.getBytes(StandardCharsets.UTF_8));
 }
 static GroundShell48 start(JavaPlugin p,Capacity46 codec,Set<UUID> worlds)throws Exception{
  if(!Bukkit.isPrimaryThread()||worlds.isEmpty()||worlds.stream().anyMatch(id->Bukkit.getWorld(id)==null))throw new IllegalStateException("Only verified loaded worlds");
  var paper=ServerBuildInfo.buildInfo();
  if(!paper.brandId().equals(ServerBuildInfo.BRAND_PAPER_ID)||!"26.3".equals(paper.minecraftVersionId())||paper.buildNumber().orElse(-1)!=273
    ||!classMatches(ShulkerBoxBlockEntity.class,SHULKER_CLASS)||!classMatches(ShulkerBoxMenu.class,MENU_CLASS))
   throw new IllegalStateException("Native cosmetic bindings require exact Paper 26.3 build 273");
  var pm=p.getServer().getPluginManager();var ce=pm.getPlugin("CraftEngine");var ge=pm.getPlugin("Geyser-Spigot");
  if(ce==null||!ce.isEnabled()||!"26.11".equals(ce.getPluginMeta().getVersion())||ge==null||!ge.isEnabled())
   throw new IllegalStateException("Pinned CraftEngine/Geyser providers not loaded");
  var gePath=ge.getDataFolder().toPath();var ext=gePath.resolve("extensions");
  if(!match(singleJar(gePath.getParent(),"*Geyser-Spigot.jar"),GEYSER_JAR)
    ||!match(singleJar(ext,"*craft-engine-geyser-extension-26.11.jar"),EXT_JAR))
   throw new IllegalStateException("Local Geyser and CE extension pins differ");
  var gy=YamlConfiguration.loadConfiguration(gePath.resolve("config.yml").toFile());
  if(!gy.getBoolean("gameplay.enable-custom-content",false)||!gy.getBoolean("gameplay.force-resource-packs",false))
   throw new IllegalStateException("Required Geyser custom pack negotiation is disabled");
  var cy=YamlConfiguration.loadConfiguration(ce.getDataFolder().toPath().resolve("config.yml").toFile());
  if(!"self".equals(cy.getString("resource-pack.packs.dogbackpacks-local.type"))
    ||!cy.getStringList("resource-pack.presets.default").contains("dogbackpacks-local"))
   throw new IllegalStateException("Expected CraftEngine self-hosted Java pack absent");
  var pins=new Properties();try(var res=p.getResource("shell48-pair.properties")){
   if(res==null)throw new IOException("Prebuilt pack manifest missing");pins.load(res);
  }
  var javaPack=ce.getDataFolder().toPath().resolve("cache/hosted/dogbackpacks-local/resource_pack.zip");
  if(!match(javaPack,pins.getProperty("java.sha256"))||!match(ext.resolve("craftengine/data/craftengine.cedata"),pins.getProperty("bedrock.cedata.sha256")))
   throw new IllegalStateException("Prebuilt Java/Bedrock pair is missing or changed");
  var gc=Class.forName("org.geysermc.geyser.api.GeyserApi",false,ge.getClass().getClassLoader());
  var api=gc.getMethod("api").invoke(null);
  if(api==null)throw new IllegalStateException("Geyser is not ready");
  var getter=gc.getMethod("extensionManager");var manager=getter.invoke(api);
  var extensionMethod=getter.getReturnType().getMethod("extension",String.class);var ceExtension=extensionMethod.invoke(manager,"craftengine");
  if(ceExtension==null||!Boolean.TRUE.equals(extensionMethod.getReturnType().getMethod("isEnabled").invoke(ceExtension)))
   throw new IllegalStateException("The matching CE display translator is not active");
  var self=new GroundShell48(p,codec,worlds,javaOffer(file(javaPack,"SHA-1")),api,gc.getMethod("connectionByUuid",UUID.class));
  try{
   pm.registerEvents(self,p);
   for(var id:worlds)for(var chunk:Objects.requireNonNull(Bukkit.getWorld(id)).getLoadedChunks())self.enqueue(chunk);
   self.task=Bukkit.getScheduler().runTaskTimer(p,self::maintain,1,10);
   return self;
  }catch(RuntimeException|LinkageError failed){self.close();throw failed;}
 }
 static int yaw(float minecraft){
  if(!Float.isFinite(minecraft))return 0;
  // Player yaw 0 looks south. Front of the placed backpack faces the placer, i.e. north.
  double n=(minecraft%360.0+360.0)%360.0;
  return (int)Math.floor((n+22.5)/45)%8;
 }
 static int legacy(Direction direction){
  return switch(direction){case EAST->2;case SOUTH->4;case WEST->6;default->0;};
 }
 static ItemStack model(MenuRules.Tier t,int y){
  var it=new ItemStack(switch(t){case LEATHER->Items.LEATHER;case COPPER->Items.COPPER_INGOT;case IRON->Items.IRON_INGOT;
                                  case GOLD->Items.GOLD_INGOT;case DIAMOND->Items.DIAMOND;case NETHERITE->Items.NETHERITE_INGOT;});
  it.set(DataComponents.ITEM_MODEL,Identifier.fromNamespaceAndPath("dogbackpacks","ground_shell/"+t.name().toLowerCase(Locale.ROOT)+"_"+DIRECTIONS.get(y)));
  return it;
 }
 static boolean canHoldLid(ShulkerBoxBlockEntity b){
  return b!=null&&!b.isRemoved()&&!b.opened&&b.getBlockState().is(Blocks.SHULKER_BOX)
    &&b.getAnimationStatus()==ShulkerBoxBlockEntity.AnimationStatus.CLOSED&&b.getProgress(1)==0f&&b.getViewers().isEmpty();
 }
 static boolean holdLid(ShulkerBoxBlockEntity b){
  if(!canHoldLid(b)||!Capacity46.marked(b))return false;
  // On b273 start/stopOpen still update real openCount and Craft viewers, but not animation/sounds.
  // Do not call CraftShulkerBox.open(): it broadcasts a lid-opening event.
  b.opened=true;return true;
 }
 private Style style(ShulkerBoxBlockEntity b){
  var meta=Capacity46.decode(Capacity46.raw(b));
  UUID.fromString(meta.getStringOr("placement",""));
  var shell=codec.codec.decodeItem(meta.get("shell"));
  var h=NmsMenuData.projectionHeader(shell);
  if(h==null||ArmorFusion.isFused(shell)||shell.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext())return null;
  var y=b.persistentDataContainer.get(FACING,PersistentDataType.BYTE);
  if(y!=null&&(y<0||y>7))return null;
  return new Style(h.profile().tier(),y!=null?y:legacy(b.getBlockState().getValue(ShulkerBoxBlock.FACING)));
 }
 void placed(World w,ShulkerBoxBlockEntity b,float look){
  if(closed||!worlds.contains(w.getUID())||find(w,b.getBlockPos())!=b||!Capacity46.marked(b))return;
  b.persistentDataContainer.set(FACING,PersistentDataType.BYTE,(byte)yaw(look));b.setChanged();
  attach(w,b);
 }
 private ShulkerBoxBlockEntity find(World w,BlockPos p){
  if(!(w instanceof CraftWorld cw)||!worlds.contains(w.getUID()))return null;
  var ch=cw.getHandle().getChunkIfLoaded(p);
  return ch!=null&&ch.getBlockState(p).is(Blocks.SHULKER_BOX)&&
    ch.getBlockEntity(p,LevelChunk.EntityCreationType.CHECK) instanceof ShulkerBoxBlockEntity b&&!b.isRemoved()?b:null;
 }
 private boolean viewer(Player p){
  if(!worlds.contains(p.getWorld().getUID()))return false;
  if(javaReady.contains(p.getUniqueId()))return true;
  try{return connection.invoke(geyserApi,p.getUniqueId())!=null;}catch(ReflectiveOperationException|RuntimeException absent){return false;}
 }
 private void audience(Player p){
  if(closed||!p.isOnline()||!viewer(p))return;
  for(var e:projected.entrySet())if(e.getKey().world.equals(p.getWorld().getUID())&&e.getValue().display().isValid())p.showEntity(plugin,e.getValue().display());
 }
 static void configure(ItemDisplay d,org.bukkit.inventory.ItemStack appearance){
  d.setVisibleByDefault(false);d.setPersistent(false);d.setGravity(false);d.setInvulnerable(true);d.setSilent(true);
  d.setBillboard(Display.Billboard.FIXED);d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);d.setItemStack(appearance);
  d.setDisplayWidth(1.1f);d.setDisplayHeight(1.1f);d.setViewRange(1.0f);d.setTeleportDuration(0);
  d.setShadowRadius(0);d.setShadowStrength(0);
 }
 private void attach(World w,ShulkerBoxBlockEntity b){
  if(closed||projected.size()>=LIMIT||!worlds.contains(w.getUID()))return;
  var pos=b.getBlockPos().immutable();
  var site=new Site(w.getUID(),pos);
  if(projected.containsKey(site)||find(w,pos)!=b||!Capacity46.marked(b)||!canHoldLid(b))return;
  ItemDisplay d=null;boolean lid=false;
  try{
   var s=style(b);if(s==null)return;
   var appearance=CraftItemStack.asBukkitCopy(model(s.tier,s.yaw));
   d=w.spawn(new Location(w,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,0,0),ItemDisplay.class,e->configure(e,appearance));
   if(!d.isValid()||find(w,pos)!=b||!(lid=holdLid(b))){d.remove();return;}
   projected.put(site,new Entry(b,d));for(var who:w.getPlayers())if(viewer(who))who.showEntity(plugin,d);
  }catch(RuntimeException|LinkageError unavailable){
   projected.remove(site);if(d!=null)d.remove();if(lid)b.opened=false;
  }
 }
 private void remove(Site p,Entry e){
  projected.remove(p,e);e.box().opened=false;e.display().remove();
 }
 private void enqueue(Chunk c){
  if(!closed&&worlds.contains(c.getWorld().getUID()))pending.add(new ChunkKey(c.getWorld().getUID(),c.getX(),c.getZ()));
 }
 private void maintain(){
  if(closed)return;
  var checks=projected.entrySet().stream().limit(SLICE).map(Map.Entry::getKey).toList();
  for(var p:checks){
   var e=projected.remove(p);if(e==null)continue;
   var w=Bukkit.getWorld(p.world);
   if(!e.display().isValid()||!e.box().opened||find(w,p.pos)!=e.box()||!Capacity46.marked(e.box())
    ||e.box().getAnimationStatus()!=ShulkerBoxBlockEntity.AnimationStatus.CLOSED)remove(p,e);
   else projected.put(p,e);
  }
  for(int n=0;n<8&&!pending.isEmpty();n++){
   var it=pending.iterator();var k=it.next();it.remove();
   var w=Bukkit.getWorld(k.world);if(!(w instanceof CraftWorld cw))continue;
   var ch=cw.getHandle().getChunkSource().getChunkNow(k.x,k.z);if(ch==null)continue;
   for(var tile:List.copyOf(ch.getBlockEntities().values()))
    if(tile instanceof ShulkerBoxBlockEntity b&&Capacity46.marked(b))attach(w,b);
  }
 }
 @EventHandler(priority=EventPriority.MONITOR)
 public void onChunk(ChunkLoadEvent e){enqueue(e.getChunk());}
 @EventHandler(priority=EventPriority.MONITOR)
 public void onChunkLeave(ChunkUnloadEvent e){
  var c=e.getChunk();var id=c.getWorld().getUID();if(!worlds.contains(id))return;
  pending.remove(new ChunkKey(id,c.getX(),c.getZ()));
  for(var p:List.copyOf(projected.keySet()))if(id.equals(p.world)&&(p.pos.getX()>>4)==c.getX()&&(p.pos.getZ()>>4)==c.getZ())remove(p,projected.get(p));
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
 public void onWorldLeave(WorldUnloadEvent e){
  var id=e.getWorld().getUID();if(!worlds.contains(id))return;
  for(var site:List.copyOf(projected.keySet()))if(site.world.equals(id))remove(site,projected.get(site));
  pending.removeIf(k->k.world.equals(id));
 }
 @EventHandler(priority=EventPriority.MONITOR)
 public void onDrop(BlockDropItemEvent e){
  var b=e.getBlock();if(!worlds.contains(b.getWorld().getUID()))return;
  var pos=new BlockPos(b.getX(),b.getY(),b.getZ());var site=new Site(b.getWorld().getUID(),pos);var old=projected.get(site);
  if(old!=null&&find(b.getWorld(),pos)!=old.box())remove(site,old);
 }
 @EventHandler(priority=EventPriority.MONITOR)
 public void onPack(PlayerResourcePackStatusEvent e){
  if(!javaPack.equals(e.getID()))return;
  var p=e.getPlayer();switch(e.getStatus()){
   case SUCCESSFULLY_LOADED->{javaReady.add(p.getUniqueId());audience(p);}
   case DECLINED,FAILED_DOWNLOAD,FAILED_RELOAD,DISCARDED,INVALID_URL->{
    javaReady.remove(p.getUniqueId());for(var v:projected.values())p.hideEntity(plugin,v.display());
   }
   default->{}
  }
 }
 @EventHandler(priority=EventPriority.MONITOR)
 public void onJoin(PlayerJoinEvent e){Bukkit.getScheduler().runTask(plugin,()->audience(e.getPlayer()));}
 @EventHandler(priority=EventPriority.MONITOR)
 public void onWorld(PlayerChangedWorldEvent e){audience(e.getPlayer());}
 @EventHandler(priority=EventPriority.MONITOR)
 public void onQuit(PlayerQuitEvent e){javaReady.remove(e.getPlayer().getUniqueId());}
 private void clear(){
  for(var pos:List.copyOf(projected.keySet()))remove(pos,projected.get(pos));
  pending.clear();
 }
 @Override public void close(){closed=true;if(task!=null)task.cancel();clear();javaReady.clear();HandlerList.unregisterAll(this);}
}

