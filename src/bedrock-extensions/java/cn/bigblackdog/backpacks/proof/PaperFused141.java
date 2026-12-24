package cn.bigblackdog.backpacks.proof;

import java.io.*;
import java.lang.reflect.*;
import java.security.MessageDigest;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;

/** Pure observer, invoked on Paper primary thread for one opted-in viewer.
 * Never calls an equipment mutator, unseals anything itself, or alters plugin data. */
final class PaperFused141 {
 static final String MARK="dogbackpacks:armor_fusion_v1", PREFIX="cn.bigblackdog.backpacks.integration.";
 static final Map<String,String> PINS=Map.of(
    "DogBackpacksIntegrationPlugin","4DA8B01FE407219080596E45AD61857EECD11F54FFF7A909C566557BBC2F506D",
    "MountedBackProjection","055ABE315F2CDD9A90EB7954AC48FA441FFBA197A82845EC7AE2516FF436AF61",
    "MountedBackProjection$ChestHeaders","CA4B5447B18C971437160BB2B8F96678FB8BCF0A36317DA14822E17397376062",
    "MountedBackProjection$View","CDDF5F1D4CE50B44508FED1B78C3BEB16712909955071F1AAD2363EB476818C0",
    "PaperWearIdentity114$Ticket","2BFC8440821108970B6871C733A32B9A24EB5D153DA7393B41E8747E9F8F26D7",
    "ArmorFusion","7BD9E20DB5A973152A7E7DAE41F41665B9A560685CBE4B7C22025C08C07D99D4");
 static final int MAX=1_048_576;
 record Witness(UUID owner,UUID world,UUID carrier,int javaEntityId,long epoch,UUID bag,long revision,int tier,int main,int trim,String itemToken,long time){}
 static String digest(byte[] payload){
   if(payload==null||payload.length==0||payload.length>MAX)return null;
   try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));}
   catch(java.security.NoSuchAlgorithmException unavailable){return null;}
 }
 static void pin(ClassLoader loader)throws Exception{
   for(var e:PINS.entrySet()){
     String res=(PREFIX+e.getKey()).replace('.','/')+".class";
     try(var in=loader.getResourceAsStream(res)){
       if(in==null||!e.getValue().equalsIgnoreCase(digest(in.readNBytes(MAX+1))))throw new IOException("BASELINE_CLASSES_NOT_MATCHED");
     }
   }
 }
 static Method method(Class<?> c,String name,Class<?>... types)throws Exception{
   var m=c.getDeclaredMethod(name,types);if(!m.trySetAccessible())throw new IllegalAccessException(name);return m;
 }
 static Field field(Class<?> c,String name)throws Exception{
   var f=c.getDeclaredField(name);if(!f.trySetAccessible())throw new IllegalAccessException(name);return f;
 }
 static int paperTier(net.minecraft.world.item.Item item){
   if(item==Items.LEATHER_CHESTPLATE)return 1;
   if(item==Items.COPPER_CHESTPLATE)return 2;
   if(item==Items.IRON_CHESTPLATE)return 3;
   if(item==Items.GOLDEN_CHESTPLATE)return 4;
   if(item==Items.DIAMOND_CHESTPLATE)return 5;
   if(item==Items.NETHERITE_CHESTPLATE)return 6;
   return 0;
 }
 static String tierName(int tier){
   return switch(tier){case 1->"LEATHER";case 2->"COPPER";case 3->"IRON";case 4->"GOLD";case 5->"DIAMOND";case 6->"NETHERITE";default->"";};
 }
 static boolean acceptedColor(int v){return v>=-1&&v<=0xffffff;}
 static final class Observer {
   final UUID owner;
   final Plugin dog;
   final Object projector,headers;
   final Field views,display,wearer,ticket;
   final Method read,same,instance,revision,profile,tint,tier,main,trim,tOwner,tDisplay,tEpoch;
   Object patch;
   String digest;
   Observer(UUID id)throws Exception{
     if(!Bukkit.isPrimaryThread())throw new IllegalStateException("not Paper main thread");
     owner=Objects.requireNonNull(id);
     dog=Bukkit.getPluginManager().getPlugin("DogBackpacks");
     if(dog==null||!dog.isEnabled()||!dog.getClass().getName().equals(PREFIX+"DogBackpacksIntegrationPlugin"))throw new IllegalStateException("plugin");
     var cl=dog.getClass().getClassLoader();pin(cl);
     projector=Objects.requireNonNull(field(dog.getClass(),"projection").get(dog));
     var projectorClass=Class.forName(PREFIX+"MountedBackProjection",false,cl);
     if(projector.getClass()!=projectorClass)throw new IllegalStateException("projection");
     headers=Objects.requireNonNull(field(projectorClass,"headers").get(projector));
     var h=Class.forName(PREFIX+"MountedBackProjection$ChestHeaders",false,cl);
     if(headers.getClass()!=h)throw new IllegalStateException("authoritative reader");
     read=method(h,"read",Player.class);
     var header=read.getReturnType();instance=method(header,"instance");revision=method(header,"revision");profile=method(header,"profile");tint=method(header,"tint");
     tier=method(profile.getReturnType(),"tier");main=method(tint.getReturnType(),"main");trim=method(tint.getReturnType(),"trim");
     views=field(projectorClass,"views");
     var v=Class.forName(PREFIX+"MountedBackProjection$View",false,cl);
     display=field(v,"display");wearer=field(v,"wearer");ticket=field(v,"uuidTicket");same=method(v,"same",header);
     tOwner=method(ticket.getType(),"owner");tDisplay=method(ticket.getType(),"display");tEpoch=method(ticket.getType(),"epoch");
   }
   void clear(){patch=null;digest=null;}
   Witness read()throws Exception{
     if(!Bukkit.isPrimaryThread()||!dog.isEnabled()){clear();return null;}
     var p=Bukkit.getPlayer(owner);
     if(!(p instanceof CraftPlayer cp)||!p.isOnline()||p.isDead()){clear();return null;}
     var chest=cp.getHandle().getItemBySlot(EquipmentSlot.CHEST);
     int armor=paperTier(chest.getItem());
     if(chest.isEmpty()||chest.getCount()!=1||armor==0){clear();return null;}
     var meta=chest.get(DataComponents.CUSTOM_DATA);
     if(meta==null||!meta.contains(MARK)){clear();return null;}
     var view=((Map<?,?>)views.get(projector)).get(owner);
     if(view==null||wearer.get(view)!=p||!(display.get(view) instanceof ItemDisplay d)||!d.isValid()||d.getVehicle()!=p||!d.getWorld().equals(p.getWorld())){
       clear();return null;
     }
     var mark=ticket.get(view);
     if(mark==null||!owner.equals(tOwner.invoke(mark))||!d.getUniqueId().equals(tDisplay.invoke(mark))||!(tEpoch.invoke(mark) instanceof Long epoch)||epoch<=0){clear();return null;}
     // The exact R4 implementation calls its own existing ArmorFusion.bag verification for marked armor.
     var head=read.invoke(headers,p);
     if(head==null||!Boolean.TRUE.equals(same.invoke(view,head))||
        !(tier.invoke(profile.invoke(head)) instanceof Enum<?> t)||!t.name().equals(tierName(armor))){
       clear();return null;
     }
     var tintView=tint.invoke(head);int body=(int)main.invoke(tintView),edge=(int)trim.invoke(tintView);
     var bag=(UUID)instance.invoke(head);long rev=(long)revision.invoke(head);
     if(!acceptedColor(body)||!acceptedColor(edge)||bag==null||rev<0){clear();return null;}
     var next=chest.getComponentsPatch();
     if(patch==null||!patch.equals(next)){
       // Match the two actual snapshots without logging, persisting or decoding the private serialized payload.
       var bytes=meta.getUnsafe().getCompound(MARK).flatMap(comp->comp.getByteArray("bag")).orElse(null);
       digest=digest(bytes);patch=next;
     }
     if(digest==null)return null;
     return new Witness(owner,p.getWorld().getUID(),d.getUniqueId(),d.getEntityId(),epoch,bag,rev,armor,body,edge,digest,System.nanoTime());
   }
 }
}
