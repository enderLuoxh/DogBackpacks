package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftRegistry;

/** Native NMS menu mutations on detached inventory, no world or Bukkit server. */
public final class PaperEquipment153 {
    static int n;
    static final UUID FIXTURE=new UUID(0,153);
    static final int HEAD=5,CHEST=6,HOTBAR=36,OFF=45;
    static final java.io.PrintStream report=System.out;
    static void ck(boolean passed,String label){if(!passed)throw new AssertionError(label); n++;}
    static final class Detached extends Player {
        Inventory localInventory;
        FlagsOnlyLevel dummyContext;
        Detached(){super(null,new GameProfile(FIXTURE,"Fixture153"));throw new AssertionError("No world permitted");}
        @Override public GameType gameMode(){return GameType.SURVIVAL;}
        @Override public net.minecraft.world.level.Level level(){return dummyContext;}
        @Override public Inventory getInventory(){return localInventory;}
        @Override public Holder<EntityType<?>> typeHolder(){return EntityTypes.PLAYER.builtInRegistryHolder();}
        @Override public void onEquipItem(EquipmentSlot slot,ItemStack before,ItemStack after){} // not testing sound/advancement
    }
    static final class FlagsOnlyLevel extends net.minecraft.server.level.ServerLevel {
        FlagsOnlyLevel(){
            super(null,null,null,null,null,null,false,0L,null,false,null,null,null,null,null,null);
            throw new AssertionError("Do not construct a world");
        }
        @Override public net.minecraft.world.flag.FeatureFlagSet enabledFeatures(){
            return net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS;
        }
    }
    static final class RegistryOnlyServer extends net.minecraft.server.dedicated.DedicatedServer {
        RegistryAccess.Frozen data;
        RegistryOnlyServer(){
            super(null,null,null,null,null,null,null,null,null,null,null,null);
            throw new AssertionError("Do not boot a fixture server");
        }
        @Override public RegistryAccess.Frozen registryAccess(){return data;}
    }
    @SuppressWarnings({"unchecked","removal"})
    static <T>T blank(Class<T> type)throws Exception{
        var f=sun.misc.Unsafe.class.getDeclaredField("theUnsafe");f.setAccessible(true);
        return (T)((sun.misc.Unsafe)f.get(null)).allocateInstance(type);
    }
    record Fixture(Detached who,InventoryMenu menu){}
    static Fixture create() throws Exception {
        var p=blank(Detached.class);
        p.dummyContext=blank(FlagsOnlyLevel.class);
        var eq=new EntityEquipment();
        var field=LivingEntity.class.getDeclaredField("equipment");field.setAccessible(true);field.set(p,eq);
        p.localInventory=new Inventory(p,eq);
        return new Fixture(p,new InventoryMenu(p.localInventory,true,p));
    }
    static void count(InventoryMenu m,Map<UUID,Integer> expected,int cursor){
        var actual=new HashMap<UUID,Integer>();
        for(int i=0;i<m.slots.size();i++){
            var item=m.getSlot(i).getItem();
            if(!NmsMenuData.mightBeBackpack(item))continue;
            var id=NmsMenuData.projectionHeader(item).instance();
            ck(item.getCount()==1 && actual.put(id,i)==null,"one authoritative instance per backpack");
        }
        ck(actual.equals(expected),"physical menu slots match observed movement");
        var carried=m.getCarried();
        ck(carried.getCount()==cursor,"fixture cursor after native input");
    }
    static ItemStack bag(MenuRules.Tier tier,UUID id){
        return NmsMenuData.recolor(NmsMenuData.create(tier,FIXTURE,id),new NmsMenuData.Tint(0x218ac7,0xeabe12));
    }
    public static void main(String[] args)throws Exception{
        ck(Bukkit.getServer()==null,"detached JVM only");
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var lookup=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup)
                .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        var access=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        CraftRegistry.setMinecraftRegistry(access);
        NmsMenuData.models(true);
        try{
            for(int tier=0;tier<MenuRules.Tier.values().length;tier++){
                var t=MenuRules.Tier.values()[tier];var id=new UUID(0,500+tier);var other=new UUID(0,900+tier);
                var x=create();var m=x.menu();var p=x.who();var candidate=bag(t,id);
                ck(m.getSlot(CHEST).mayPlace(candidate),"native chest accepts chest-bound ordinary pack");
                ck(!m.getSlot(HEAD).mayPlace(candidate)&&!m.getSlot(7).mayPlace(candidate)&&!m.getSlot(8).mayPlace(candidate),"native other armor rejects normal equipment placement");
                p.localInventory.setItem(0,candidate.copy());
                p.localInventory.setItem(39,new ItemStack(Items.IRON_HELMET));
                p.localInventory.setItem(40,new ItemStack(Items.SHIELD));
                count(m,Map.of(id,HOTBAR),0);
                ck(!m.quickMoveStack(p,HOTBAR).isEmpty(),"actual quick move executes");
                count(m,Map.of(id,CHEST),0);
                ck(m.getSlot(HEAD).getItem().is(Items.IRON_HELMET)&&m.getSlot(OFF).getItem().is(Items.SHIELD),"unrelated equipment untouched");
                ck(!m.quickMoveStack(p,CHEST).isEmpty(),"actual quick removal executes");
                count(m,Map.of(id,9),0);
                m.clicked(9,0,ContainerInput.PICKUP,p);count(m,Map.of(),1);
                ck(NmsMenuData.projectionHeader(m.getCarried()).instance().equals(id),"cursor carries same backpack");
                m.clicked(CHEST,0,ContainerInput.PICKUP,p);count(m,Map.of(id,CHEST),0);
                p.localInventory.setItem(0,bag(t,other));
                m.clicked(CHEST,0,ContainerInput.SWAP,p);count(m,Map.of(id,HOTBAR,other,CHEST),0);
                // Ordinary offhand swaps are legitimate; two populated locations retain independent IDs.
                m.clicked(HOTBAR,40,ContainerInput.SWAP,p);count(m,Map.of(id,OFF,other,CHEST),0);
                ck(m.getSlot(HOTBAR).getItem().is(Items.SHIELD),"offhand swap preserved ordinary shield");
                m.clicked(HOTBAR,40,ContainerInput.SWAP,p);count(m,Map.of(id,HOTBAR,other,CHEST),0);
                // Compare recovery of an already-loaded old slot. No written save is involved.
                var legacy=create();
                legacy.who().localInventory.setItem(39,candidate.copy());
                count(legacy.menu(),Map.of(id,HEAD),0);
                ck(!legacy.menu().quickMoveStack(legacy.who(),HEAD).isEmpty(),"legacy head item may be moved out normally");
                count(legacy.menu(),Map.of(id,9),0);
                var full=create();
                for(int physical=0;physical<36;physical++)full.who().localInventory.setItem(physical,new ItemStack(Items.COBBLESTONE,64));
                full.who().localInventory.setItem(39,candidate.copy());
                ck(full.menu().quickMoveStack(full.who(),HEAD).isEmpty(),"no removal with no destination");
                count(full.menu(),Map.of(id,HEAD),0);
            }
            if(args.length>0 && args[0].equals("emitFixture")){
                var enchantments=new net.minecraft.core.MappedRegistry<>(
                        net.minecraft.core.registries.Registries.ENCHANTMENT,com.mojang.serialization.Lifecycle.stable());
                lookup.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).listElements()
                        .forEach(t->enchantments.register(t.key(),t.value(),net.minecraft.core.RegistrationInfo.BUILT_IN));
                var exactRegistries=new ArrayList<net.minecraft.core.Registry<?>>();
                access.registries().forEach(r->exactRegistries.add(r.value()));
                exactRegistries.add(enchantments.freeze());
                var sanitizationData=new RegistryAccess.ImmutableRegistryAccess(exactRegistries).freeze();
                var registryOnly=blank(RegistryOnlyServer.class);registryOnly.data=sanitizationData;
                var singleton=net.minecraft.server.MinecraftServer.class.getDeclaredField("SERVER");singleton.setAccessible(true);
                ck(singleton.get(null)==null&&Bukkit.getServer()==null,"no prior server singleton exists in test JVM");
                singleton.set(null,registryOnly);
                var b=Unpooled.buffer();
                try {
                    var wire=new RegistryFriendlyByteBuf(b,sanitizationData);
                    for(int tier=0;tier<MenuRules.Tier.values().length;tier++){
                        var kind=MenuRules.Tier.values()[tier];
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(wire,bag(kind,new UUID(0,500+tier)));
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(wire,bag(kind,new UUID(0,900+tier)));
                    }
                    var bytes=new byte[b.readableBytes()];b.getBytes(b.readerIndex(),bytes);
                    ck(bytes.length>0&&bytes.length<16384,"synthetic wire fixture bounded");
                    java.nio.file.Files.write(java.nio.file.Path.of("paper-generated-bags.bin"),bytes);
                } finally {b.release();singleton.set(null,null);}
            }
        }catch(Throwable failure){failure.printStackTrace(report);throw failure;}finally{NmsMenuData.models(false);}
        report.println("PAPER_B273_EQUIPMENT_ACTIONS_PASS assertions="+n+" no_world_no_player_data=true");
    }
}
