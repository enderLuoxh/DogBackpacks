package org.geysermc.geyser.entity.type;
import java.util.*;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.geyser.session.*;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.EntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
public final class DogDropBody141 {
 public static final String FLAG="dogbackpacks.drop141.bodyLocal";
 public static final int RGB24=0xffffff;
 static final String P="dogbackpacks:backpack/";
 record Tier(String name,int slots,String id){};
 static final Map<String,Tier> exact=Map.of(
   P+"leather",new Tier("LEATHER",27,"ce:external/a82dd59c-0381-31ca-b1c2-1d88f008b461"),
   P+"copper",new Tier("COPPER",36,"ce:external/e3c22e68-2d44-31e6-b2c4-823e92860f18"),
   P+"iron",new Tier("IRON",45,"ce:external/38abbf6e-afd7-3e1a-9c73-bb42425b6ca5"),
   P+"gold",new Tier("GOLD",54,"ce:external/5330cc08-edc5-39c4-95fe-70ef1c33d1d3"),
   P+"diamond",new Tier("DIAMOND",63,"ce:external/2acf8fc5-aec2-3ee7-9680-59faac9e0cd1"),
   P+"netherite",new Tier("NETHERITE",81,"ce:external/95e48c2a-a444-321e-9448-74580cbab740"));
 public static ItemData visual(ItemData item,EntityMetadata<?,?> metadata,GeyserSession session){
   if(!Boolean.getBoolean(FLAG)||!GroundPack140.ready(session))return item;
   if(metadata==null||!(metadata.getValue() instanceof ItemStack src))return item;
   return visualItem(item,src);
 }
 public static ItemData visualItem(ItemData item,ItemStack src){
   if(item==null||item.getCount()!=1||item.getDefinition()==null||src==null||src.getAmount()!=1||src.getDataComponentsPatch()==null)return item;
   var comps=src.getDataComponentsPatch();var model=comps.get(DataComponentTypes.ITEM_MODEL);
   if(model==null)return item;
   return tint(item,model.asString(),comps.get(DataComponentTypes.CUSTOM_DATA));
 }
 static ItemData tint(ItemData item,String model,NbtMap raw){
   var tier=exact.get(model);
   if(tier==null||item==null||item.getCount()!=1||item.getDefinition()==null||!tier.id.equals(item.getDefinition().getIdentifier()))return item;
   if(raw==null||raw.containsKey("dogbackpacks:armor_fusion_v1")||!(raw.get("dogbackpacks_basic") instanceof NbtMap bag))return item;
   if(!(Integer.valueOf(3).equals(bag.get("format"))&&bag.get("slots") instanceof Integer cap&&cap>=tier.slots&&cap<=81&&cap%9==0&&tier.name.equals(bag.get("tier"))&&bag.get("revision") instanceof Long rev&&rev>=0&&bag.get("instance") instanceof String id))return item;
   try{var uuid=UUID.fromString(id);if(!uuid.toString().equalsIgnoreCase(id)||uuid.equals(new UUID(0L,0L)))return item;}catch(IllegalArgumentException invalid){return item;}
   if(!(bag.get("dye_main") instanceof Integer rgb)||rgb<0||rgb>RGB24)return item;
   return patchTag(item,rgb);
 }
 static ItemData patchTag(ItemData item,int rgb){
   var old=item.getTag();
   if(old!=null&&Integer.valueOf(rgb).equals(old.get("customColor")))return item;
   var tag=old==null?NbtMap.builder():old.toBuilder();
   var colored=tag.putInt("customColor",rgb).build();
   // Session-local visual only. Do not expose or copy the Java bag identity or inventory NBT.
   return item.toBuilder().tag(colored).build();
 }
}
