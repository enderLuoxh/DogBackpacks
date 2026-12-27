package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules.Tier;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class FunctionalWear {
 private static final UUID PLAYER=UUID.fromString("00000000-0000-0000-0000-000000000055");
 private static final NmsMenuData.Tint COLORS=new NmsMenuData.Tint(0x2574af, 0xbd831a);
 private static int checks;
 private static void check(boolean ok,String label) {if(!ok)throw new AssertionError(label); checks++;}
 private static class Slots implements WearSwap.Slots {
  final ItemStack[] contents = new ItemStack[41]; ItemStack cursor=ItemStack.EMPTY;
  Slots(){Arrays.fill(contents,ItemStack.EMPTY);}
  public int hand(){return 0;} public int physicalSize(){return contents.length;}
  public ItemStack get(int slot){return contents[slot];} public void put(int slot,ItemStack item){contents[slot]=item;}
  public ItemStack cursor(){return cursor;} public void putCursor(ItemStack item){cursor=item;}
  public boolean ready(){return true;}
 }
 private static boolean hasPayload(ItemStack s, UUID id, long revision) {
  var bag=NmsMenuData.read(s); return bag.instance().equals(id)&&bag.revision()==revision
    &&bag.slots().getFirst().is(Items.APPLE)&&bag.slots().getFirst().getCount()==3
    &&NmsMenuData.projectionHeader(s).tint().equals(COLORS);
 }
 public static void main(String[] args) {
  SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
  var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
  BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
  org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
  NmsMenuData.models(true);
  var codec=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup));
  var engine=new BackpackEngine(codec,BackpackEngine.Limits.CONSERVATIVE,s->false,()->true,(x,y)->false);
  var fusion=new ArmorFusion(codec);
  String[] bases={"leather","copper_ingot","iron_ingot","gold_ingot","diamond","netherite_ingot"};
  for(var tier:Tier.values()){
    int idx=tier.ordinal(); String name=tier.name().toLowerCase(Locale.ROOT);
    var id=new UUID(0xB0BA,idx+1);
    var bag=NmsMenuData.create(tier,PLAYER,id);
    var storage=new ArrayList<>(NmsMenuData.read(bag).slots());
    storage.set(0,new ItemStack(Items.APPLE,3));
    bag=NmsMenuData.recolor(NmsMenuData.reencode(bag,1,storage),COLORS);
    long rev=NmsMenuData.read(bag).revision();
    var eq=bag.get(DataComponents.EQUIPPABLE);
    check(eq!=null&&eq.slot()==EquipmentSlot.CHEST&&bag.getMaxStackSize()==1,name+" physical chest and stack");
    check(BuiltInRegistries.ITEM.getKey(bag.getItem()).getPath().equals(bases[idx]),name+" carrier");
    var raw=new ItemStack(bag.getItem(),2);
    check(raw.get(DataComponents.EQUIPPABLE)==null&&raw.getMaxStackSize()>1&&!NmsMenuData.mightBeBackpack(raw)&&!ArmorFusion.isFused(raw),name+" vanilla material unmodified");
    check(!ArmorFusion.isFused(bag)&&hasPayload(bag,id,rev),name+" ordinary payload");
    var carriedModel=bag.get(DataComponents.ITEM_MODEL);
    check(carriedModel!=null&&carriedModel.toString().equals("dogbackpacks:backpack/"+name),name+" held item model");
    var slots=new Slots();
    slots.putCursor(bag.copy());
    check(WearSwap.placeFromCursor(engine,PLAYER,slots,bag)==WearSwap.Status.OK,name+" put from cursor");
    check(slots.cursor().isEmpty()&&hasPayload(slots.get(WearSwap.CHEST),id,rev),name+" legitimate bag moved exactly once");
    var chest=slots.get(WearSwap.CHEST).copy();
    check(WearSwap.takeToCursor(engine,PLAYER,slots,chest)==WearSwap.Status.OK,name+" take to cursor");
    check(slots.get(WearSwap.CHEST).isEmpty()&&hasPayload(slots.cursor(),id,rev),name+" no duplicate after removal");
    check(Objects.equals(slots.cursor().get(DataComponents.ITEM_MODEL),carriedModel),name+" same hand binding after chest gesture");
    for(int turn=0;turn<8;turn++){
      var ground=GroundDye140.project(OriginalGroundProjection57.cosmetic(tier,turn),GroundDye140.pack(COLORS.main(),COLORS.trim()));
      var key=ground.get(DataComponents.ITEM_MODEL).toString();
      check(key.equals("dogbackpacks:ground_original/"+name)||key.equals("dogbackpacks:ground_original/"+name+"_diagonal"),name+" independent ground model turn "+turn);
      check(!NmsMenuData.mightBeBackpack(ground)&&ground.get(DataComponents.EQUIPPABLE)==null,name+" ground render not equipable storage turn "+turn);
    }
    var armor=new ItemStack(ArmorFusion.material(tier));
    var fused=fusion.combine(armor,bag);
    check(ArmorFusion.isFused(fused)&&fused.is(armor.getItem())&&fused.get(DataComponents.EQUIPPABLE).slot()==EquipmentSlot.CHEST,name+" real fusion fixture");
    check(hasPayload(fusion.bag(fused),id,rev),name+" real fused storage, tint and tier");
    check(!ArmorFusion.isFused(armor),name+" regular armor is not a backpack");
    slots.putCursor(ItemStack.EMPTY); slots.put(WearSwap.CHEST,fused);
    check(WearSwap.takeFusedToCursor(engine,PLAYER,slots,fused.copy(),fusion)==WearSwap.Status.OK,name+" fused take from armor slot");
    check(slots.get(WearSwap.CHEST).isEmpty()&&hasPayload(fusion.bag(slots.cursor()),id,rev),name+" fused cursor keeps one bag");
    System.out.println("PASS "+name+" real ordinary/fused Paper paths, storage+tint, plain carrier and 8 ground orientations");
  }
  System.out.println("checks="+checks+"; pure in-memory current Paper classes (no Geyser session or client clicks)");
 }
}
