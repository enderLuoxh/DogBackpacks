package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import org.bukkit.craftbukkit.CraftRegistry;
import java.util.*;
import java.nio.file.*;

/** Isolated counterexamples only. No server player files, world files or server key. */
class CrossPath extends Conservation {
    static ItemStack legacy(int format,ItemStack seed){
        var meta=NmsMenuData.read(seed);
        var result=new ItemStack(Items.LEATHER);
        result.set(DataComponents.MAX_STACK_SIZE,1);
        var tag=new CompoundTag();tag.putInt("format",format);
        tag.putString("owner",meta.owner().toString());tag.putString("instance",meta.instance().toString());
        tag.putInt("slots",27);tag.putLong("revision",7L);
        if(format==2){
            tag.putString("tier","SMALL");tag.putString("color","UNDYED");
            tag.putIntArray("locked",new int[0]);tag.put("memory",new CompoundTag());
        }
        var data=new CompoundTag();data.put(NmsMenuData.ROOT_KEY,tag);data.putString("foreign","keep");
        result.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        var slots=new ArrayList<>(Collections.nCopies(27,ItemStack.EMPTY));
        slots.set(3,new ItemStack(Items.APPLE,11));slots.set(26,new ItemStack(Items.STONE,4));
        result.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(slots));
        return result;
    }
    static void verifyOther(ItemStack item,ItemStack old){
        var b=NmsMenuData.read(item);
        check(b.instance().equals(NmsMenuData.read(old).instance())&&b.owner().equals(player),"identity");
        check(b.slots().get(26).is(Items.STONE)&&b.slots().get(26).getCount()==4,"last slot");
        check(item.get(DataComponents.CUSTOM_DATA).copyTag().getStringOr("foreign","").equals("keep"),"foreign tag");
    }
    static void historical(int format,boolean restart)throws Exception{
        String k="legacy"+format;
        var raw=new Slots();
        if(!restart){
            // Generated history: the fixture owns the only source, with 11 apples and 4 stone.
            var seed=NmsMenuData.create(MenuRules.Tier.LEATHER,player,UUID.randomUUID());
            var old=legacy(format,seed);var original=old.copy();
            deny(old,MenuJournal.UNVERIFIED,true);
            check(ItemStack.matches(original,old),"no change on unknown origin");
            System.out.println("BLOCK r13 unregistered normal nonempty format "+format+" is read-only");
            // Positive control only. This is fixture setup, not evidence of a real migration authority.
            check(MenuJournal.begin(nbt,seed,old).finish(true),"seed controlled history");
            save(k+"-old",old);raw.a[0]=old.copy();var st=openStorage(raw);var s=open(st);
            var res=engine.submit(s,st,s.revision(),req(true,3));
            check(res.ok()&&raw.count()==11,"trusted take "+res.refusal()+" "+res.detail());
            engine.close(s);verifyOther(raw.a[0],old);deny(old,MenuJournal.CONFLICT,true);
            Files.write(dir.resolve(k+"-paid"),nbt.encodeInventory(Arrays.asList(raw.a).subList(0,36),1048576),StandardOpenOption.CREATE_NEW);
            int now=raw.a[0].get(DataComponents.CUSTOM_DATA).copyTag().getCompound(NmsMenuData.ROOT_KEY).orElseThrow().getIntOr("format",-1);
            System.out.println("CONTROL trusted fixture format "+format+" -> "+now+" paid 11; old copy 0; unrelated component and slot 26 intact");
        } else {
            var old=load(k+"-old");deny(old,MenuJournal.CONFLICT,true);
            var items=nbt.decodeInventory(Files.readAllBytes(dir.resolve(k+"-paid")),1048576);
            int src=-1;for(int i=0;i<36;i++){raw.a[i]=items.get(i);if(raw.a[i].is(Items.APPLE))src=i;}
            check(src>0&&raw.count()==11,"payout after restart");
            var st=openStorage(raw);var s=open(st);var res=engine.submit(s,st,s.revision(),req(false,src));
            check(res.ok()&&raw.count()==0,"redeposit "+res.refusal());engine.close(s);
            verifyOther(raw.a[0],old);
            check(NmsMenuData.read(raw.a[0]).slots().stream().filter(v->v.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum()==11,"balance");
            System.out.println("CONTROL restart format "+format+" stale payout 0; redeposit 11; last slot and foreign data intact");
        }
    }
    static final class Port implements GroundHopper65Core.Port {
        List<ItemStack> slots=new ArrayList<>(Collections.nCopies(5,ItemStack.EMPTY));
        byte[] bytes;boolean dirty;
        public boolean jointLease(){return true;}
        public byte[] root(){return bytes.clone();}
        public List<ItemStack> hopper(){return slots;}
        public void applyRoot(byte[] v){bytes=v.clone();}
        public void applyHopper(List<ItemStack> v){slots=v.stream().map(ItemStack::copy).toList();}
        public void markSharedChunk(){dirty=true;}
    }
    static void cross(boolean stale,boolean restart)throws Exception{
        String k=stale?"preMenu":"preHopper";
        if(!restart){
            var raw=new Slots();raw.a[0]=NmsMenuData.create(MenuRules.Tier.GOLD,player,UUID.randomUUID());
            var st=openStorage(raw);var s=open(st);raw.hand=new ItemStack(Items.APPLE,11);
            check(engine.cursor(s,st,s.revision(),req(true,3),false,ItemStack.EMPTY,raw.hand.copy()).ok(),"fill");
            engine.close(s);save(k,raw.a[0]);
            if(stale){
                st=openStorage(raw);s=open(st);
                check(engine.submit(s,st,s.revision(),req(true,3)).ok()&&raw.count()==11,"menu debit");
                engine.close(s);Files.write(dir.resolve("menu-paid"),nbt.encodeInventory(Arrays.asList(raw.a).subList(0,36),1048576),StandardOpenOption.CREATE_NEW);
            }
            return;
        }
        var root=load(k);var port=new Port();port.bytes=MenuJournal.encode(nbt,root);
        var h=new GroundHopper65Core.Endpoint(player,new BlockPos(2,64,2));
        var b=new GroundHopper65Core.Endpoint(player,new BlockPos(2,65,2));
        var route=GroundHopper65Core.route(h,b,GroundHopper65Core.Flow.OUT,Direction.DOWN);
        var plan=GroundHopper65Core.plan(route,root,port.slots,1,64,x->true,x->true).orElseThrow();
        var after=MenuJournal.encode(nbt,plan.afterRoot());
        var commit=GroundHopper65Core.commit(port,plan,port.root(),after);
        check(commit==GroundHopper65Core.Commit.MOVED&&port.dirty&&port.slots.get(0).getCount()==1,"hopper committed one");
        var current=nbt.decodeInventory(port.root(),1048576).get(0);
        check(NmsMenuData.read(current).slots().get(3).getCount()==10,"hopper readback");
        if(stale){
            var paid=nbt.decodeInventory(Files.readAllBytes(dir.resolve("menu-paid")),1048576);
            int count=paid.stream().filter(x->x.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum();
            check(count==11,"menu payout");
            System.out.println("FAIL cross-path: after JVM restart menu paid "+count+" plus stale hopper paid 1 = 12 of 11; stale branch still holds 10");
        }else{
            var raw=new Slots();raw.a[0]=current;var st=openStorage(raw);var s=open(st);
            var result=engine.submit(s,st,s.revision(),req(true,3));engine.close(s);
            check(!result.ok()&&MenuJournal.CONFLICT.equals(result.detail())&&raw.writes==0,"unexpected handoff");
            System.out.println("FAIL compatibility: sole legitimate hopper 11 -> 10 plus 1; menu denied latest 10 because journal lagged; no extra writes");
        }
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var regs=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        dir=Path.of(args[1]);System.setProperty("dogbackpacks.offline.journal",dir.toString());
        nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,regs));fusion=new ArmorFusion(nbt,new byte[32]);
        engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
        boolean restart=args[0].equals("restart");
        cross(true,restart);cross(false,restart);
        for(int f=1;f<=2;f++)historical(f,restart);
    }
}
