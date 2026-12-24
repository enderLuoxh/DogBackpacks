package cn.bigblackdog.backpacks.proof;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntSupplier;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.event.PostOrder;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.pack.*;
import org.geysermc.geyser.api.pack.option.PriorityOption;
import org.geysermc.geyser.api.event.bedrock.*;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.session.*;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EquipmentSlot;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;

/** No item or inventory mutation. Exact ordinary chest renderer only. */
public final class NativeOrdinary140 implements Extension {
 static final String FILE="dbp-native-ordinary-r10.mcpack";
 static final String TIER="native_worn140", MAIN="main_rgb140", TRIM="trim_rgb140";
 static final int MAX=0xffffff;
 static final UUID R9=UUID.fromString("21ea7d3a-f683-436d-9d69-9788bdcd5ec0");
 static final Tier[] TIERS={
   new Tier(1,"LEATHER",27,()->Items.LEATHER.javaId(),"a82dd59c-0381-31ca-b1c2-1d88f008b461"),
   new Tier(2,"COPPER",36,()->Items.COPPER_INGOT.javaId(),"e3c22e68-2d44-31e6-b2c4-823e92860f18"),
   new Tier(3,"IRON",45,()->Items.IRON_INGOT.javaId(),"38abbf6e-afd7-3e1a-9c73-bb42425b6ca5"),
   new Tier(4,"GOLD",54,()->Items.GOLD_INGOT.javaId(),"5330cc08-edc5-39c4-95fe-70ef1c33d1d3"),
   new Tier(5,"DIAMOND",63,()->Items.DIAMOND.javaId(),"2acf8fc5-aec2-3ee7-9680-59faac9e0cd1"),
   new Tier(6,"NETHERITE",81,()->Items.NETHERITE_INGOT.javaId(),"95e48c2a-a444-321e-9448-74580cbab740")
 };
 record Tier(int index,String name,int slots,IntSupplier javaId,String id){
   String model(){return "dogbackpacks:backpack/"+name.toLowerCase(Locale.ROOT);}
   String mapping(){return "ce:external/"+id;}
 }
 record Appearance(int index,int main,int trim,UUID bag) {
   static final Appearance NONE=new Appearance(0,-1,-1,null);
   boolean active(){return index>0;}
 }
 final Set<GeyserConnection> offered=Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));
 volatile GeyserIntEntityProperty tier,main,trim;
 static boolean enabled(){
   return Boolean.getBoolean(WearNative138.FLAG)&&Boolean.getBoolean(WearNative138.INTEGRATED);
 }
 static int channel(NbtMap bag,String key){
   if(!bag.containsKey(key))return -1;
   if(!(bag.get(key) instanceof Integer c)||c< -1||c>MAX)throw new IllegalArgumentException("invalid RGB");
   return c;
 }
 static Appearance data(Tier kind,NbtMap tag){
   if(tag==null||tag.containsKey("dogbackpacks:armor_fusion_v1")||!(tag.get("dogbackpacks_basic") instanceof NbtMap b))return Appearance.NONE;
   if(!kind.name().equals(b.get("tier"))||!Integer.valueOf(3).equals(b.get("format"))||
      !(b.get("slots") instanceof Integer capacity)||capacity<kind.slots()||capacity>81||capacity%9!=0||
      !(b.get("revision") instanceof Long r)||r<0||!(b.get("instance") instanceof String key))return Appearance.NONE;
   try{
     UUID bag=UUID.fromString(key);
     if(!bag.toString().equalsIgnoreCase(key)||bag.equals(new UUID(0L,0L)))return Appearance.NONE;
     int c1=channel(b,"dye_main"),c2=channel(b,"dye_trim");
     if(!"UNDYED".equals(b.get("color"))&&c1<0&&c2<0)return Appearance.NONE; // old ambiguous palette, use old route
     return new Appearance(kind.index(),c1,c2,bag);
   }catch(IllegalArgumentException invalid){return Appearance.NONE;}
 }
 static Appearance state(GeyserSession s,GeyserItemStack stack){
   if(stack==null||stack.isEmpty()||stack.getAmount()!=1)return Appearance.NONE;
   var key=stack.getComponent(DataComponentTypes.ITEM_MODEL);
   var eq=stack.getComponent(DataComponentTypes.EQUIPPABLE);
   if(key==null||eq==null||eq.slot()!=EquipmentSlot.CHESTPLATE)return Appearance.NONE;
   for(Tier kind:TIERS)if(stack.getJavaId()==kind.javaId().getAsInt()&&kind.model().equals(key.asString())){
     var d=data(kind,stack.getComponent(DataComponentTypes.CUSTOM_DATA));
     if(!d.active())return d;
     var def=org.geysermc.geyser.translator.item.ItemTranslator.getBedrockItemDefinition(s,stack);
     return def!=null&&kind.mapping().equals(def.getIdentifier())?d:Appearance.NONE;
   }
   return Appearance.NONE;
 }
 static boolean offer(SessionLoadResourcePacksEvent e,ResourcePack pack){
   if(!WearNative138.exactIntegratedPack(pack))return false;
   var all=e.resourcePacks();
   if(all.stream().anyMatch(v->WearNative138.PACK140.equals(v.uuid())||R9.equals(v.uuid()))||
      all.stream().noneMatch(WearNative138::exactPack))return false;
   e.registerOptions(WearNative138.PACK,PriorityOption.HIGH);
   e.register(pack,PriorityOption.HIGHEST);
   return true;
 }
 @Subscribe
 public void define(GeyserDefineEntityPropertiesEvent e){
   if(!enabled())return;
   var entity=Identifier.of("minecraft","player");
   tier=e.registerIntegerProperty(entity,Identifier.of("dogbackpacks",TIER),0,6,0);
   main=e.registerIntegerProperty(entity,Identifier.of("dogbackpacks",MAIN),-1,MAX,-1);
   trim=e.registerIntegerProperty(entity,Identifier.of("dogbackpacks",TRIM),-1,MAX,-1);
 }
 @Subscribe(postOrder=PostOrder.LAST)
 public void packs(SessionLoadResourcePacksEvent e){
   if(!enabled()||!(e.connection() instanceof GeyserSession s)||!WearNative138.scope(s))return;
   try{
     Path file=dataFolder().resolve(FILE);
     if(Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)&&Files.size(file)<=262144&&
        offer(e,ResourcePack.create(PackCodec.path(file)))){
       offered.add(s);logger().info("Native ordinary r10 stage=PACK_OFFERED");
     } else logger().info("Native ordinary r10 stage=PACK_NOT_MATCHED");
   }catch(Exception|LinkageError fail){logger().info("Native ordinary r10 stage=PACK_ERROR");}
 }
 @Subscribe
 public void join(SessionJoinEvent e){
   if(!enabled()||!(e.connection() instanceof GeyserSession s)||!offered.remove(s))return;
   try {
     if(s.getTickEventLoop()==null||!WearNative138.scope(s))return;
     final Watch watch=new Watch(s);
     watch.timer=s.getTickEventLoop().scheduleWithFixedDelay(watch,0,100,TimeUnit.MILLISECONDS);
   }catch(RuntimeException|LinkageError fail){logger().info("Native ordinary r10 stage=SESSION_ERROR");}
 }
 final class Watch implements Runnable{
   final GeyserSession s;
   final Set<String> notices=new HashSet<>();
   ScheduledFuture<?> timer;
   Appearance shown=Appearance.NONE;
   boolean configured;long generation=-1; Object lastSelf;
   Watch(GeyserSession s){this.s=s;}
   void once(String state){if(notices.add(state))logger().info("Native ordinary r10 stage="+state);}
   public void run(){
     if(s.isClosed()){if(timer!=null)timer.cancel(false);return;}
     try{
       if(!WearNative138.integratedReady(s))return;
       var self=s.getPlayerEntity();var t=tier;var b=main;var r=trim;
       if(self==null||!self.isValid()||!Objects.equals(s.javaUuid(),self.uuid())||self.getPropertyManager()==null||self.bedrockDefinition()==null||t==null||b==null||r==null){
         WearNative138.integratedAppearance(s,0);return;
       }
       var defs=self.bedrockDefinition().registeredProperties().getProperties();
       if(defs.size()>32||!defs.contains(t)||!defs.contains(b)||!defs.contains(r)){
         WearNative138.integratedAppearance(s,0);once("SCHEMA_NOT_READY");return;
       }
       long epoch=WearNative138.integratedGeneration(s);
       if(epoch<0)return;
       var stack=enabled()&&s.isSpawned()&&s.getPlayerInventory()!=null?s.getPlayerInventory().getItem(6):null;
       Appearance d=state(s,stack);
       boolean fast=WearNative138.fastReady(s);
       if(!configured||generation!=epoch||lastSelf!=self||!shown.equals(d)||(fast&&d.active()&&!WearNative138.fastCurrent(s))){
         // Loss, tier switch, recolor and new bag identity revoke old suppression FIRST.
         WearNative138.integratedAppearance(s,0);
         if(fast){
           if(!WearNative138.fastChannels(s,t,b,r,stack,d.index(),d.main(),d.trim())){
             configured=false;once("FAST_CHANNELS_NOT_READY");return;
           }
           if(d.active())once("FAST_ORDERED_CHANNELS_SENT");
         }else self.updatePropertiesBatched(x->{x.update(t,d.index());x.update(b,d.main());x.update(r,d.trim());},true);
         configured=true;shown=d;generation=epoch;lastSelf=self;
         if(d.active())once("THREE_CHANNELS_SENT");
       }
       if(shown.active())WearNative138.integratedAppearance(s,shown.index());
     } catch(RuntimeException|LinkageError fail){
       WearNative138.integratedAppearance(s,0);configured=false;once("RENDERER_RESET");
     }
   }
 }
}
