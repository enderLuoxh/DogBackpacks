package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.equipment.trim.*;
import net.minecraft.world.item.component.DyedItemColor;
/** Ordinary valid fusion roundtrips only. No client rendering or grade-specific shielding assumptions. */
public final class MountedArmorInteropChecks {
 private static final java.io.PrintStream REPORT=System.out;static int n;static void chk(boolean b){if(!b)throw new AssertionError("interop "+n);n++;}
 public static void main(String[]argv){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var world=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(world).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
 var nbt=new BackpackNbt(net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE,world));var fusion=new ArmorFusion(nbt);var id=UUID.randomUUID();var icons=new MountedBackProjection.ChestHeaders(full->ArmorFusion.isFused(full)?fusion.bag(full):null);NmsMenuData.models(true);
 var ix=0;for(var tier:MenuRules.Tier.values()){
 var model=new ItemStack(List.of(Items.LEATHER_CHESTPLATE,Items.COPPER_CHESTPLATE,Items.IRON_CHESTPLATE,Items.GOLDEN_CHESTPLATE,Items.DIAMOND_CHESTPLATE,Items.NETHERITE_CHESTPLATE).get(ix++));
 var trim=new ArmorTrim(world.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.AMETHYST),world.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY));model.set(DataComponents.TRIM,trim);
 if(tier==MenuRules.Tier.LEATHER)model.set(DataComponents.DYED_COLOR,new DyedItemColor(0x55efbc));
 model.enchant(world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING),3);model.setDamageValue(10);
 var original=model.copy();var target=UUID.randomUUID();var bag=NmsMenuData.recolor(NmsMenuData.create(tier,id,target),new NmsMenuData.Tint(0x523b75,0xcf8710));var fused=fusion.combine(model,bag);var origFused=fused.copy();var header=icons.read(id,fused);
 chk(header!=null&&header.instance().equals(target));chk(header.profile().tier()==tier);chk(header.tint().equals(new NmsMenuData.Tint(0x523b75,0xcf8710)));chk(ItemStack.matches(model,original)&&ItemStack.matches(fused,origFused));chk(fused.getItem()==original.getItem());chk(trim.equals(fused.get(DataComponents.TRIM)));chk(Objects.equals(fused.get(DataComponents.DYED_COLOR),original.get(DataComponents.DYED_COLOR)));chk(Objects.equals(fused.get(DataComponents.ITEM_MODEL),original.get(DataComponents.ITEM_MODEL)));chk(Objects.equals(fused.get(DataComponents.EQUIPPABLE),original.get(DataComponents.EQUIPPABLE)));chk(Objects.equals(fused.get(DataComponents.ATTRIBUTE_MODIFIERS),original.get(DataComponents.ATTRIBUTE_MODIFIERS)));chk(Objects.equals(fused.get(DataComponents.ENCHANTMENTS),original.get(DataComponents.ENCHANTMENTS)));chk(fused.getDamageValue()==10);var render=NmsMenuData.projection(tier,header.tint());chk(!NmsMenuData.mightBeBackpack(render)&&!render.has(DataComponents.EQUIPPABLE)&&!render.has(DataComponents.CONTAINER));chk(render.get(DataComponents.ITEM_MODEL).toString().equals("dogbackpacks:backpack/"+tier.name().toLowerCase(Locale.ROOT)));
 }
 NmsMenuData.models(false);REPORT.println("MOUNTED_ARMOR_INTEROP_OK tests="+n);}
}
