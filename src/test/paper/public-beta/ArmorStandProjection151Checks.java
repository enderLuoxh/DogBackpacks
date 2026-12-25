package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftRegistry;

public final class ArmorStandProjection151Checks {
    static int checks;
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;}
    static void near(double a,double b,String label){check(Math.abs(a-b)<1e-5,label);}
    public static void main(String[] args) {
        check(Bukkit.getServer()==null,"never run inside live Bukkit");
        ArmorStandBackProjection151.start(null,null,null,null); ArmorStandBackProjection151.stop(null);
        check(Bukkit.getServer()==null,"optional observer stays inert without a server");
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        var registries=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)
                .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,registries));
        var approvedFixtureKey=new byte[32]; approvedFixtureKey[0]=1;
        var differentFixtureKey=new byte[32]; differentFixtureKey[0]=2;
        var fusion=new ArmorFusion(nbt,approvedFixtureKey);
        var differentFusion=new ArmorFusion(nbt,differentFixtureKey);
        NmsMenuData.models(true);
        try {
            var author=new UUID(0,151);
            var armor=new Item[]{Items.LEATHER_CHESTPLATE,Items.COPPER_CHESTPLATE,Items.IRON_CHESTPLATE,
                Items.GOLDEN_CHESTPLATE,Items.DIAMOND_CHESTPLATE,Items.NETHERITE_CHESTPLATE};
            for(MenuRules.Tier tier:MenuRules.Tier.values()){
                var id=new UUID(0,12+tier.ordinal());
                var item=NmsMenuData.recolor(NmsMenuData.create(tier,author,id),new NmsMenuData.Tint(0xa263cc,0x01ff9c));
                var snapshot=item.copy();
                var grid=ArmorStandBackProjection151.readChest(item,fusion);
                check(grid!=null&&grid.instance().equals(id)&&grid.profile().tier()==tier,"ordinary all tiers");
                check(grid.tint().main()==0xa263cc&&grid.tint().trim()==0x01ff9c,"both colors retained");
                check(ItemStack.matches(item,snapshot),"no chest modification");
                check(ArmorStandBackProjection151.readChest(new ItemStack(armor[tier.ordinal()]),fusion)==null,"stock armor remains untouched");
                var shell=fusion.combine(new ItemStack(armor[tier.ordinal()]),item);
                var preserve=shell.copy();
                check(ArmorStandBackProjection151.readChest(shell,fusion).equals(grid),"genuine fusion uses canonical inner bag");
                check(ArmorStandBackProjection151.readChest(shell,null)==null,"fusion is not inferred without canonical verifier");
                check(ArmorStandBackProjection151.readChest(shell,differentFusion)==null,"unverified fusion ignored");
                check(ItemStack.matches(shell,preserve),"fusion untouched");
                var inert=NmsMenuData.projection(tier,grid.tint());
                check(!inert.has(DataComponents.CUSTOM_DATA)&&!inert.has(DataComponents.CONTAINER)&&
                      !inert.has(DataComponents.EQUIPPABLE),"display did not export bag data/equipment");
                check(ArmorStandBackProjection151.readChest(inert,fusion)==null,"display is not a backpack item");
                var invalidTag=new CompoundTag();invalidTag.putString(NmsMenuData.ROOT_KEY,"bad");
                var invalid=new ItemStack(item.getItem());
                invalid.set(DataComponents.CUSTOM_DATA,CustomData.of(invalidTag));
                check(ArmorStandBackProjection151.readChest(invalid,fusion)==null,"malformed marker is not renderable");
                var count=item.copy();count.setCount(2);
                check(ArmorStandBackProjection151.readChest(count,fusion)==null,"non-specific stacked input not rendered");
            }
            check(ArmorStandBackProjection151.readChest(ItemStack.EMPTY,fusion)==null,"unequipped clears projection");
            for(boolean small:new boolean[]{false,true}){
                double factor=small?.5:1;
                for(float yaw:new float[]{-180,-135,-90,-45,0,45,90,135,179}) {
                    for(double twist:new double[]{-Math.PI/3,0,Math.PI/3}){
                        var feet=new Location(null,10,20,30,yaw,0);
                        var visual=ArmorStandBackProjection151.pose(feet,twist,small);
                        double rad=Math.toRadians(visual.getYaw());
                        near(visual.getX()-feet.getX(),-ModelProjection.BACK_OFFSET*factor*Math.sin(rad),"back facing x");
                        near(visual.getZ()-feet.getZ(),ModelProjection.BACK_OFFSET*factor*Math.cos(rad),"back facing z");
                        near(visual.getY()-feet.getY(),1.285*factor,"stand body height");
                        near(ArmorStandBackProjection151.size(small),ModelProjection.WORN_SCALE*factor,"stand scale");
                    }
                }
            }
        } finally {NmsMenuData.models(false);}
        System.out.println("DBP_ARMOR_STAND_NATIVE_"+checks+"_CHECKS_PASS");
    }
}
