package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftRegistry;
import static cn.bigblackdog.backpacks.integration.CarriedModules.*;

public final class CarriedChecks {
    private static int checks;
    private static final UUID OWNER=UUID.randomUUID();
    private static void ok(boolean pass,String label){if(!pass)throw new AssertionError(label);checks++;}
    private static class Storage implements BackpackEngine.Storage {
        final List<ItemStack> slots=new ArrayList<>(Collections.nCopies(36,ItemStack.EMPTY));
        int writes, failAt=-1;
        public int heldSlot(){return 8;}
        public ItemStack get(int i){return slots.get(i).copy();}
        public void set(int i,ItemStack x){if(++writes==failAt)throw new IllegalStateException("fixture I/O");slots.set(i,x.copy());}
    }
    private static boolean equal(Storage s,List<ItemStack> b){for(int i=0;i<36;i++)if(!ItemStack.matches(s.get(i),b.get(i)))return false;return true;}
    private static BackpackEngine make(BackpackNbt nbt){return new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(item,tier)->false);}
    public static void main(String[] args){
        if(Bukkit.getServer()!=null)throw new IllegalStateException("offline only");
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        RegistryOps<Tag> ops=RegistryOps.create(NbtOps.INSTANCE,lookup);
        var nbt=new BackpackNbt(ops);var magnet=token(Kind.MAGNET);var pickup=token(Kind.PICKUP);
        ok(canonical(magnet)==Kind.MAGNET&&canonical(pickup)==Kind.PICKUP,"distinct tokens");
        ok(canonical(new ItemStack(Items.AMETHYST_SHARD))==null,"normal shard is not a module");
        for(var tier:MenuRules.Tier.values()){
            var s=new Storage();var e=make(nbt);int slot=tier.modules-1;
            var data=new ArrayList<>(Collections.nCopies(tier.slots,ItemStack.EMPTY));
            data.set(tier.slots-1,new ItemStack(Items.COBBLESTONE,7));
            s.slots.set(8,NmsMenuData.reencode(NmsMenuData.create(tier,OWNER,UUID.randomUUID()),1,data));
            s.slots.set(4,magnet.copy()); var session=e.open(OWNER,s).session();
            var late=new AtomicInteger();
            var denied=e.submitModule(session,s,1,Change.install(slot,4,magnet),()->late.getAndIncrement()==0);
            ok(!denied.transaction().ok()&&s.writes==0&&ItemStack.matches(s.get(4),magnet),"late scope revocation preserves token");
            ok(e.submitModule(session,s,1,Change.install(slot,4,magnet),()->true).transaction().ok()&&s.get(4).isEmpty(),"install consumes one token");
            ok(!active(s.get(8),OWNER,Kind.MAGNET),"disabled by default");
            ok(e.submitModule(session,s,2,Change.toggle(Kind.MAGNET),()->true).transaction().ok(),"enable magnet");
            ok(active(s.get(8),OWNER,Kind.MAGNET)&&!active(s.get(8),OWNER,Kind.PICKUP),"separate switches");
            ItemStack disk=ItemStack.CODEC.parse(ops,ItemStack.CODEC.encodeStart(ops,s.get(8)).getOrThrow()).getOrThrow();
            ok(ItemStack.matches(disk,s.get(8))&&NmsMenuData.read(disk).slots().get(tier.slots-1).getCount()==7,"real NBT preserves high slots");
            if(tier.modules>1){
                s.slots.set(5,pickup.copy());
                ok(e.submitModule(session,s,3,Change.install(0,5,pickup),()->true).transaction().ok(),"install ordinary pickup");
                ok(e.submitModule(session,s,4,Change.toggle(Kind.PICKUP),()->true).transaction().ok(),"enable ordinary pickup");
                ok(e.submitModule(session,s,5,Change.toggle(Kind.MAGNET),()->true).transaction().ok()
                    &&!active(s.get(8),OWNER,Kind.MAGNET)&&active(s.get(8),OWNER,Kind.PICKUP),"magnet off leaves pickup on");
            }
            for(int i=0;i<36;i++)if(i!=8)s.slots.set(i,new ItemStack(Items.STONE,64));
            var full=new ArrayList<>(s.slots);
            ok(!e.submitModule(session,s,session.revision(),Change.remove(slot),()->true).transaction().ok()&&equal(s,full),
                "full player inventory does not remove module");
            s.slots.set(0,ItemStack.EMPTY);
            ok(e.submitModule(session,s,session.revision(),Change.remove(slot),()->true).transaction().ok()
                &&ItemStack.matches(s.get(0),magnet)&&!e.modules(session,s).containsKey(slot)
                &&NmsMenuData.read(s.get(8)).slots().get(tier.slots-1).getCount()==7,"uninstall exact item, preserve bag");
            e.close(session);
        }
        var s=new Storage();var e=make(nbt);s.slots.set(8,NmsMenuData.create(MenuRules.Tier.LEATHER,OWNER,UUID.randomUUID()));
        s.slots.set(4,magnet.copy()); var before=new ArrayList<>(s.slots); var session=e.open(OWNER,s).session();
        s.failAt=2;
        ok(e.submitModule(session,s,0,Change.install(0,4,magnet),()->true).transaction().refusal()==BackpackEngine.Refusal.WRITE_FAILED
                &&equal(s,before)&&session.revision()==0,"injected transient write failure rolls back");
        s.slots.set(4,new ItemStack(Items.STONE,1));
        ok(!e.submitModule(session,s,0,Change.install(0,4,magnet),()->true).transaction().ok()&&s.get(4).is(Items.STONE),"source slot change left untouched");
        UUID world=UUID.randomUUID();var at=new CarriedProtectionDomain.Domain(world,"claim",1,true,true,false);
        ok(CarriedProtectionDomain.same(at,at,true)&&!CarriedProtectionDomain.same(at,at,false),"mode proof independent");
        ok(!CarriedProtectionDomain.same(at,null,true)&&!CarriedProtectionDomain.same(at,new CarriedProtectionDomain.Domain(world,"other",1,true,true,true),true),"unknown or different claim denied");
        ok(!CarriedProtectionDomain.same(at,new CarriedProtectionDomain.Domain(world,"claim",2,true,true,true),true),"new region generation denied");
        ok(!CarriedProtectionDomain.same(at,new CarriedProtectionDomain.Domain(world,"claim",1,false,true,true),true),"warzone denied");
        var marker = new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),
                true, java.nio.charset.StandardCharsets.UTF_8);
        marker.println("CARRIED_RUNTIME_CHECKS_OK "+checks);
        marker.flush();
    }
}
