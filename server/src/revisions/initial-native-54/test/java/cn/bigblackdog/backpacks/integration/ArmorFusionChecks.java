package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import java.util.*;
import java.nio.file.Files;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.*;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.item.equipment.trim.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.network.chat.Component;
import org.bukkit.craftbukkit.CraftRegistry;

public final class ArmorFusionChecks{
    static int checks;
    static void ok(boolean yes,String label){if(!yes)throw new AssertionError(label);checks++;}
    static void refused(Runnable run,String what){boolean thrown=false;try{run.run();}catch(RuntimeException rejected){thrown=true;}ok(thrown,what);}
    static List<ItemStack> blanks(int n){return new ArrayList<>(Collections.nCopies(n,ItemStack.EMPTY));}
    static final class Port implements FusionSplit.Port{
        List<ItemStack> item=blanks(37);boolean active=true;int extra,fail=-1,calls;
        public boolean ready(){return active;}public int extras(UUID id){return extra;}
        public ItemStack get(int n){return item.get(n);}
        public void set(int n,ItemStack value){item.set(n,value.copy());if(++calls==fail)throw new IllegalStateException("write failed");}
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var lookup=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup));var e=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,i->false,()->true,(i,t)->false);
        byte[] seed=new byte[32];new java.security.SecureRandom().nextBytes(seed);var api=new ArmorFusion(nbt,seed);var user=UUID.randomUUID();
        for(var tier:MenuRules.Tier.values()){
            int ord=tier.ordinal();var chest=new ItemStack(ArmorFusion.material(tier));
            chest.setDamageValue(1+ord);chest.set(DataComponents.CUSTOM_NAME,Component.literal("札記 "+tier));
            chest.enchant(lookup.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING),3);
            chest.enchant(lookup.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE),1);
            chest.set(DataComponents.TRIM,new ArmorTrim(lookup.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.QUARTZ),
                    lookup.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY)));
            if(tier==MenuRules.Tier.LEATHER)chest.set(DataComponents.DYED_COLOR,new DyedItemColor(0x3399aa));
            if(ord%3==1){var data=new CompoundTag();data.putString("another_plugin","not ours");chest.set(DataComponents.CUSTOM_DATA,CustomData.of(data));}
            if(ord%3==2)chest.set(DataComponents.CUSTOM_DATA,CustomData.EMPTY);
            var empty=NmsMenuData.create(tier,user,UUID.randomUUID());var contents=blanks(tier.slots);contents.set(tier.slots-1,new ItemStack(Items.APPLE,13));
            var bag=NmsMenuData.recolor(NmsMenuData.reencode(empty,1,contents),new NmsMenuData.Tint(0x7788aa,0x1200ff));
            var carrier=api.combine(chest,bag);ok(ArmorFusion.isFused(carrier),"carrier");ok(carrier.is(chest.getItem()),"true shell");
            var parts=api.split(nbt.decodeItem(nbt.itemTag(carrier)));
            ok(ItemStack.matches(parts.armor(),chest),"all armor components and optional CUSTOM_DATA preserved "+tier);
            ok(ItemStack.matches(parts.bag(),bag),"full bag preserved "+tier);
            var damaged=carrier.copy();damaged.setDamageValue(7+ord);var expected=chest.copy();expected.setDamageValue(7+ord);
            var next=NmsMenuData.recolor(bag,new NmsMenuData.Tint(0x765432,0x443311));var replaced=api.replaceBag(damaged,bag,next);
            ok(ItemStack.matches(api.armor(replaced),expected)&&ItemStack.matches(api.bag(replaced),next),"real durability survives content mutation");
            refused(()->api.replaceBag(replaced,bag,bag),"stale");
            refused(()->api.combine(carrier,bag),"nested carrier");
            var mismatch=new ItemStack(ArmorFusion.material(MenuRules.Tier.values()[(ord+1)%6]));refused(()->api.combine(mismatch,bag),"mismatched");
            var wrongType=new ArmorFusion(nbt,new byte[32]);refused(()->wrongType.bag(carrier),"foreign data cannot grant inventory");
            var bad=carrier.copy();var outer=bad.get(DataComponents.CUSTOM_DATA).copyTag();var tag=outer.getCompound(ArmorFusion.MARKER).orElseThrow();tag.putByteArray("bag",new byte[]{1});
            outer.put(ArmorFusion.MARKER,tag);bad.set(DataComponents.CUSTOM_DATA,CustomData.of(outer));refused(()->api.bag(bad),"bad payload refused without mutation");
            var grid=blanks(9);grid.set(ord,chest);grid.set(8,bag);
            ok(ItemStack.matches(FusionRecipes.prepare(api,e,user,grid),carrier),"exact shapeless workbench");
            ok(FusionRecipes.prepare(api,e,user,grid.subList(0,4)).isEmpty(),"2x2 is not workbench");
            var extra=new ArrayList<>(grid);extra.set(7,new ItemStack(Items.IRON_NUGGET));ok(FusionRecipes.prepare(api,e,user,extra).isEmpty(),"extra costs not consumed");
            for(int source:new int[]{0,36}){
                var p=new Port();p.item.set(source,carrier.copy());var r=FusionSplit.run(e,api,user,p,source,carrier);
                ok(r==FusionSplit.Result.OK,"one transaction");ok(p.item.stream().filter(i->ItemStack.matches(i,chest)).count()==1
                    &&p.item.stream().filter(i->ItemStack.matches(i,bag)).count()==1&&p.item.stream().noneMatch(ArmorFusion::isFused),"two exact real physical results");
                ok(FusionSplit.run(e,api,user,p,source,carrier)==FusionSplit.Result.DENIED,"cannot replay");
                p=new Port();for(int i=0;i<36;i++)p.item.set(i,new ItemStack(Items.STONE,64));p.item.set(source,carrier);
                ok(FusionSplit.run(e,api,user,p,source,carrier)==FusionSplit.Result.FULL&&ItemStack.matches(p.item.get(source),carrier)&&p.calls==0,"full no partial transfer");
                p=new Port();p.item.set(source,carrier);p.extra=1;ok(FusionSplit.run(e,api,user,p,source,carrier)==FusionSplit.Result.DENIED&&p.calls==0,"ambiguous external root not materialized");
                for(int fail=1;fail<=(source==36?3:2);fail++){p=new Port();p.item.set(source,carrier);p.fail=fail;
                    var status=FusionSplit.run(e,api,user,p,source,carrier);ok(status==FusionSplit.Result.DENIED&&ItemStack.matches(p.item.get(source),carrier)
                        &&p.item.stream().filter(i->!i.isEmpty()).count()==1,"partial write recovered, fail at "+fail);}
            }
            if(ord==0){
                var dir=java.nio.file.Files.createTempDirectory(java.nio.file.Path.of(".").toAbsolutePath(),"fusion-restart-fixture-");
                try{var first=ArmorFusion.persistent(nbt,dir);var second=ArmorFusion.persistent(nbt,dir);
                    ok(ItemStack.matches(second.bag(first.combine(chest,bag)),bag),"real same key survives plugin restart");
                }finally{Files.deleteIfExists(dir.resolve("armor-fusion.key"));Files.deleteIfExists(dir);}
            }
        }
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8).println("ARMOR_FUSION_CHECKS_OK "+checks);
    }
}
