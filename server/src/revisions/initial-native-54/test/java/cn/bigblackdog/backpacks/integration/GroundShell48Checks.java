
package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.lang.reflect.Field;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.item.*;
import cn.bigblackdog.backpacks.menu.*;
import org.bukkit.persistence.PersistentDataType;

public final class GroundShell48Checks {
 static int n;
 static void must(boolean b,String m){if(!b)throw new AssertionError(m);n++;}
 static Field field(Class<?> c,String name)throws Exception{var f=c.getDeclaredField(name);f.setAccessible(true);return f;}
 static ArmorStand stand()throws Exception{
  // Detached method fixture; avoid a second server/level. The b273 method only asks isSpectator.
  var unsafe=(sun.misc.Unsafe)field(sun.misc.Unsafe.class,"theUnsafe").get(null);
  return (ArmorStand)unsafe.allocateInstance(ArmorStand.class);
 }
 record DetachedUser(LivingEntity stand) implements ContainerUser{
  public LivingEntity getLivingEntity(){return stand;}
  public boolean hasContainerOpen(ContainerOpenersCounter c,BlockPos p){return false;}
  public double getContainerInteractionRange(){return 4.5;}
 }

 @SuppressWarnings("unchecked")
 static void lifecycle(ShulkerBoxBlockEntity box)throws Exception{
  var calls=new java.util.HashMap<String,Integer>();
  var world=org.bukkit.World.class.cast(java.lang.reflect.Proxy.newProxyInstance(GroundShell48Checks.class.getClassLoader(),new Class[]{org.bukkit.World.class},
      (p,m,a)->switch(m.getName()){case "getUID"->Expanded46Checks.WORLD;default->throw new UnsupportedOperationException(m.getName());}));
  var world2=org.bukkit.World.class.cast(java.lang.reflect.Proxy.newProxyInstance(GroundShell48Checks.class.getClassLoader(),new Class[]{org.bukkit.World.class},
      (p,m,a)->switch(m.getName()){case "getUID"->Expanded46Checks.ID;default->throw new UnsupportedOperationException(m.getName());}));
  var chunk2=org.bukkit.Chunk.class.cast(java.lang.reflect.Proxy.newProxyInstance(GroundShell48Checks.class.getClassLoader(),new Class[]{org.bukkit.Chunk.class},
      (p,m,a)->switch(m.getName()){case "getWorld"->world2;case "getX","getZ"->0;default->throw new UnsupportedOperationException(m.getName());}));
  var chunk=org.bukkit.Chunk.class.cast(java.lang.reflect.Proxy.newProxyInstance(GroundShell48Checks.class.getClassLoader(),new Class[]{org.bukkit.Chunk.class},
      (p,m,a)->switch(m.getName()){case "getWorld"->world;case "getX","getZ"->0;default->throw new UnsupportedOperationException(m.getName());}));
  var item=org.bukkit.entity.ItemDisplay.class.cast(java.lang.reflect.Proxy.newProxyInstance(GroundShell48Checks.class.getClassLoader(),new Class[]{org.bukkit.entity.ItemDisplay.class},
      (p,m,a)->{
        var k=m.getName();calls.merge(k,1,Integer::sum);
        if(k.equals("isValid"))return true;
        if(k.equals("equals"))return p==a[0];
        if(k.equals("hashCode"))return System.identityHashCode(p);
        return null;
      }));
  var user=org.bukkit.entity.Player.class.cast(java.lang.reflect.Proxy.newProxyInstance(GroundShell48Checks.class.getClassLoader(),new Class[]{org.bukkit.entity.Player.class},
      (p,m,a)->switch(m.getName()){
        case "getWorld"->world;
        case "getUniqueId"->Expanded46Checks.OWNER;
        case "isOnline"->true;
        case "showEntity","hideEntity"->{calls.merge(m.getName(),1,Integer::sum);yield null;}
        default->throw new UnsupportedOperationException(m.getName());}));
  var ctor=GroundShell48.class.getDeclaredConstructors()[0];ctor.setAccessible(true);
  var pack=UUID.randomUUID();
  var shell=(GroundShell48)ctor.newInstance(null,Expanded46Checks.cap,Set.of(Expanded46Checks.WORLD,Expanded46Checks.ID),pack,null,null);
  var pending=(Set<?>)field(GroundShell48.class,"pending").get(shell);
  var projected=(Map<Object,Object>)field(GroundShell48.class,"projected").get(shell);
  shell.onChunk(new org.bukkit.event.world.ChunkLoadEvent(chunk,false));
  shell.onChunk(new org.bukkit.event.world.ChunkLoadEvent(chunk,false));
  must(pending.size()==1,"duplicate chunk-load notification keeps 1 queued chunk");
  shell.onChunk(new org.bukkit.event.world.ChunkLoadEvent(chunk2,false));
  must(pending.size()==2,"same chunk coordinates in separate worlds are independent");
  var type=Arrays.stream(GroundShell48.class.getDeclaredClasses()).filter(c->c.getSimpleName().equals("Entry")).findFirst().orElseThrow();
  var entry=type.getDeclaredConstructors()[0];entry.setAccessible(true);
  must(GroundShell48.holdLid(box),"tracked test owns only its detached native lid flag");
  var site=Arrays.stream(GroundShell48.class.getDeclaredClasses()).filter(c->c.getSimpleName().equals("Site")).findFirst().orElseThrow().getDeclaredConstructors()[0];site.setAccessible(true);
  projected.put(site.newInstance(Expanded46Checks.WORLD,box.getBlockPos()),entry.newInstance(box,item));
  var another=Expanded46Checks.box(MenuRules.Tier.LEATHER,2);must(GroundShell48.holdLid(another),"independent world same coordinate");
  projected.put(site.newInstance(Expanded46Checks.ID,another.getBlockPos()),entry.newInstance(another,item));
  var statuses=org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.class;
  var success=org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED;
  shell.onPack(new org.bukkit.event.player.PlayerResourcePackStatusEvent(user,UUID.randomUUID(),success));
  must(!calls.containsKey("showEntity"),"wrong Java pack cannot expose an unrenderable display");
  shell.onPack(new org.bukkit.event.player.PlayerResourcePackStatusEvent(user,pack,success));
  shell.onPack(new org.bukkit.event.player.PlayerResourcePackStatusEvent(user,pack,success));
  must(calls.get("showEntity")==2&&projected.size()==2,"observer retry reuses one projection, no duplicate");
  var lost=org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.DISCARDED;
  shell.onPack(new org.bukkit.event.player.PlayerResourcePackStatusEvent(user,pack,lost));
  must(calls.get("hideEntity")==2&&box.opened,"only viewer visibility changes on pack loss");
  shell.onChunkLeave(new org.bukkit.event.world.ChunkUnloadEvent(chunk));
  shell.onChunkLeave(new org.bukkit.event.world.ChunkUnloadEvent(chunk));
  must(calls.get("remove")==1&&!box.opened&&pending.size()==1&&projected.size()==1&&another.opened,"unload removes exactly that world endpoint once");
  shell.onChunkLeave(new org.bukkit.event.world.ChunkUnloadEvent(chunk2));
  must(calls.get("remove")==2&&!another.opened&&pending.isEmpty()&&projected.isEmpty(),"other static projection has its own cleanup");
  GroundShell48.configure(item,org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(GroundShell48.model(MenuRules.Tier.LEATHER,0)));
  must(calls.get("setPersistent")==1&&calls.get("setItemStack")==1&&calls.get("setVisibleByDefault")==1,"one non-persistent managed display, not a container");
 }

 public static void main(String... args)throws Exception{
  var out=System.out;Expanded46Checks.boot();
  must(GroundShell48.classMatches(ShulkerBoxBlockEntity.class,GroundShell48.SHULKER_CLASS),"exact b273 behavior pin");
  must(GroundShell48.classMatches(ShulkerBoxMenu.class,GroundShell48.MENU_CLASS),"exact b273 menu pin");
  must(!GroundShell48.classMatches(ShulkerBoxMenu.class,GroundShell48.SHULKER_CLASS),"mismatched class fails closed");
  must(GroundShell48.javaOffer("4f7dc4d9ca5eeb6619ceace5250cf6a0d9e2c10c").equals(UUID.nameUUIDFromBytes("4f7dc4d9ca5eeb6619ceace5250cf6a0d9e2c10c".getBytes(java.nio.charset.StandardCharsets.UTF_8))),"CE mode");
  for(int i=0;i<8;i++){
   must(GroundShell48.yaw(45*i)==i,"nearest heading");
   must(GroundShell48.yaw(45*i+22.49f)==i,"inside nominal sector");
   must(GroundShell48.yaw(45*i+22.51f)==(i+1)%8,"next sector");
   must(GroundShell48.yaw(45*i-360)==i,"wrap negative");
  }
  must(GroundShell48.yaw(Float.NaN)==0,"invalid heading does not leak a model");
  var exactIds=new HashSet<>();
  var a=new DetachedUser(stand());var b=new DetachedUser(stand());
  var count=field(ShulkerBoxBlockEntity.class,"openCount");
  var ordinary=new ShulkerBoxBlockEntity(BlockPos.ZERO,Blocks.SHULKER_BOX.defaultBlockState());
  must(!GroundShell48.holdLid(ordinary)&&!ordinary.opened,"ordinary unmarked purple unchanged");
  must(ordinary.triggerEvent(1,1)&&ordinary.getAnimationStatus()==ShulkerBoxBlockEntity.AnimationStatus.OPENING,"original purple lid can animate");
  must(!GroundShell48.canHoldLid(ordinary),"do not take over moving lid");
  for(var floor:List.of(Blocks.DIRT,Blocks.GRASS_BLOCK,Blocks.OAK_PLANKS,Blocks.STONE,Blocks.TERRACOTTA)){
   must(Block.shouldRenderFace(floor.defaultBlockState(),Blocks.SHULKER_BOX.defaultBlockState(),Direction.UP),"floor top not culled");
  }
  must(Blocks.SHULKER_BOX.defaultBlockState().getLightEmission()==0,"no floor lighting change");
  for(var tier:MenuRules.Tier.values()){
   var box=Expanded46Checks.box(tier,2);byte[] marker=Capacity46.raw(box);
   var contents=Capacity46.copy(box.getContents());
   for(int i=0;i<8;i++){
    var src=GroundShell48.model(tier,i);
    must(exactIds.add(src.get(DataComponents.ITEM_MODEL).toString()),"eight unique item IDs by tier");
    must(!NmsMenuData.mightBeBackpack(src)&&!src.has(DataComponents.BLOCK_ENTITY_DATA)
         &&!src.has(DataComponents.CUSTOM_DATA)&&!src.has(DataComponents.CONTAINER),"item projection inert");
   }
   box.persistentDataContainer.set(GroundShell48.FACING,PersistentDataType.BYTE,(byte)7);
   must(GroundShell48.holdLid(box)&&box.opened,"only a closed marked bag flag is held");
   must(!GroundShell48.holdLid(box),"no duplicate flag ownership");
   box.startOpen(a);box.startOpen(b);
   must(count.getInt(box)==2&&box.getAnimationStatus()==ShulkerBoxBlockEntity.AnimationStatus.CLOSED&&box.getProgress(1)==0f,
        "paired native open counts persist without a block event or lid stroke");
   for(var dir:Direction.values()){
    var bb=box.getBoundingBox(box.getBlockState().setValue(ShulkerBoxBlock.FACING,dir));
    must(bb.getXsize()==1&&bb.getYsize()==1&&bb.getZsize()==1,"native geometry fits exact square cover");
    must(box.getSlotsForFace(dir).length==27,"native hopper faces still available");
   }
   must(box.canPlaceItemThroughFace(1,new ItemStack(Items.STONE),Direction.UP),"native shulker hopper intake");
   box.stopOpen(a);must(count.getInt(box)==1,"only one observer left");
   box.stopOpen(b);must(count.getInt(box)==0&&box.getProgress(1)==0f,"balanced native stop counts");
   var reloaded=Expanded46Checks.reload(box.saveWithFullMetadata(Expanded46Checks.look));
   must(!reloaded.opened&&reloaded.getProgress(1)==0f,"no transient lid flag serialized");
   must(Objects.equals(reloaded.persistentDataContainer.get(GroundShell48.FACING,PersistentDataType.BYTE),(byte)7),"one direction persists");
   must(Arrays.equals(marker,Capacity46.raw(reloaded))&&Capacity46.same(contents,reloaded.getContents()),"native head and tail unchanged");
   must(Expanded46Checks.cap.rejoin(reloaded,reloaded.getContents()).getCount()==1,"one exact original drop root independent of direction");
   box.opened=false;must(GroundShell48.canHoldLid(box),"scope release restores normal state");
  }
  must(exactIds.size()==48,"all prebuilt entries matched");
  lifecycle(Expanded46Checks.box(MenuRules.Tier.LEATHER,2));
  out.println("GROUND_SHELL48_NATIVE_OK checks="+n+" detached real b273; no Java/Bedrock client launched");
 }
}

