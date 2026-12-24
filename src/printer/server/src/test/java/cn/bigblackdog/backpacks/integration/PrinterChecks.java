package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftRegistry;

public final class PrinterChecks {
    private static final UUID OWNER=new UUID(0,1), OTHER=new UUID(0,2), ROOT=new UUID(1,1);
    private static final int CHEST=WearSwap.CHEST, INVENTORY=35;
    private static BackpackNbt nbt;
    private static ArmorFusion fusion;
    private static int assertions;

    public static void main(String[] args) throws Exception {
        check(Bukkit.getServer()==null,"offline, no Bukkit server");
        Class.forName("cn.bigblackdog.backpacks.integration.DogBackpacksIntegrationPlugin", false, PrinterChecks.class.getClassLoader())
             .getDeclaredMethods();
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup)
          .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup));
        fusion=new ArmorFusion(nbt);
        protocol();
        for(int form=0;form<3;form++) {
            for(int n:new int[]{1,31,32,33,43,64}) happy(form,n);
            rollback(form);
        }
        conflicts();
        System.out.println("PRINTER_CHECKS_OK "+assertions);
    }

    private static void protocol(){
        var parsed=PrinterMaterialBridge.parse(wire(1,"minecraft:stone"));
        check(parsed!=null&&parsed.key().equals("minecraft:stone")&&parsed.sequence()==1,"bounded item request");
        check(PrinterMaterialBridge.parse(wire(0,"minecraft:stone"))==null,"zero sequence");
        check(PrinterMaterialBridge.parse(wire(-1,"minecraft:stone"))==null,"negative sequence");
        for(String key:List.of("bad:stone","minecraft:stone{count:64}","minecraft:stone ","minecraft:é","minecraft:"+"a".repeat(81)))
            check(PrinterMaterialBridge.parse(wire(3,key))==null,"malformed key "+key);
        check(PrinterMaterialBridge.parse(new byte[4096])==null,"oversized");
        check(!PrinterMaterialBridge.accepts(2,40,2,100),"replay rejected even after cooldown");
        check(!PrinterMaterialBridge.accepts(2,40,1,100),"out of order");
        check(!PrinterMaterialBridge.accepts(2,40,3,49),"rate window");
        check(PrinterMaterialBridge.accepts(2,40,3,50),"fresh after cooldown");
        check(PrinterMaterialBridge.accepts(2,Integer.MAX_VALUE-4,3,Integer.MIN_VALUE+5),"tick rollover");
        for(int status=0;status<3;status++){
            var result=PrinterMaterialBridge.encodeOutcome(Long.MAX_VALUE,status);
            var reply=ByteBuffer.wrap(result);
            check(result.length==9&&reply.getLong()==Long.MAX_VALUE&&reply.get()==status,"big-endian v3 result "+status);
        }
        try{PrinterMaterialBridge.encodeOutcome(0,0);throw new AssertionError("zero outcome sequence accepted");}
        catch(IllegalArgumentException expected){check(true,"zero outcome sequence rejected");}
        try{PrinterMaterialBridge.encodeOutcome(1,3);throw new AssertionError("unknown outcome accepted");}
        catch(IllegalArgumentException expected){check(true,"unknown outcome rejected");}

    }

    private static void happy(int form,int quantity) {
        var engine=engine();
        var f=new Slots();
        var original=source(form,OWNER,ROOT,quantity);
        int slot=form==0?INVENTORY:CHEST;
        f.items[slot]=original;
        f.items[0]=new ItemStack(Items.APPLE);
        check(take(engine,f,OWNER,()->true)==PrinterMaterialBridge.Result.APPLIED,"apply "+form);
        var before=inner(form,original);
        var after=inner(form,f.items[slot]);
        check(f.writes==2&&f.items[0].is(Items.APPLE)&&f.items[1].getCount()==Math.min(32,quantity),"real empty hotbar only");
        var a=NmsMenuData.read(after);
        check(a.instance().equals(ROOT)&&a.owner().equals(OWNER)&&a.revision()==1&&a.profile().equals(NmsMenuData.read(before).profile()),"preserve bag identity and profile");
        check(a.slots().get(1).getCount()+f.items[1].getCount()==quantity,"stack conservation");
        check(ItemStack.matches(a.slots().get(0),NmsMenuData.read(before).slots().get(0))&&a.slots().get(2).getCount()==9,"named and unrelated contents untouched");
        check(Objects.equals(original.get(DataComponents.EQUIPPABLE),f.items[slot].get(DataComponents.EQUIPPABLE)),"equippable unchanged");
        if(form==2)check(ItemStack.matches(fusion.armor(original),fusion.armor(f.items[slot])),"full original armor round-trips");
        check(take(engine,f,OWNER,()->true)==PrinterMaterialBridge.Result.UNCHANGED&&f.writes==2,"ordinary stock prevents duplicate transfer");
    }

    private static void rollback(int form) {
        int slot=form==0?INVENTORY:CHEST;
        var original=source(form,OWNER,ROOT,43);
        for(int ordinal=1;ordinal<=2;ordinal++){
          for(boolean failAfter:new boolean[]{false,true}){
            var f=new Slots();f.items[slot]=original;f.fail=ordinal;f.failAfter=failAfter;
            var engine=engine();
            check(take(engine,f,OWNER,()->true)==PrinterMaterialBridge.Result.UNCHANGED,"rollback "+form+"/"+ordinal+"/"+failAfter);
            check(ItemStack.matches(f.items[slot],original)&&f.items[0].isEmpty(),"all materials restored exactly");
          }
        }
        var uncertain=new Slots();uncertain.items[slot]=original;uncertain.fail=2;
        uncertain.failAfter=true;uncertain.refuseRollback=true;
        var e=engine();
        check(take(e,uncertain,OWNER,()->true)==PrinterMaterialBridge.Result.QUARANTINED&&!e.permitsPassive(ROOT),"quarantine ambiguous count");
        check(uncertain.items[0].getCount()+NmsMenuData.read(inner(form,uncertain.items[slot])).slots().get(1).getCount()==43,"no blind duplication/restore");
    }

    private static void conflicts(){
        var f=new Slots(); f.items[INVENTORY]=source(0,OWNER,ROOT,43);
        for(int i=0;i<9;i++)f.items[i]=new ItemStack(Items.APPLE);
        check(take(engine(),f,OWNER,()->true)==PrinterMaterialBridge.Result.UNCHANGED&&f.writes==0,"full hotbar");
        check(f.reads==9,"full hotbar checked before scanning any bag slot");
        var guardCalls=new AtomicInteger();
        check(take(engine(),f,OWNER,()->{guardCalls.incrementAndGet();return true;})==PrinterMaterialBridge.Result.UNCHANGED
          &&guardCalls.get()==0,"full hotbar does not enter costly inner guard");

        f.items[0]=ItemStack.EMPTY;
        check(take(engine(),f,OTHER,()->true)==PrinterMaterialBridge.Result.UNCHANGED&&f.writes==0,"foreign bag");
        f.items[CHEST]=source(2,OWNER,ROOT,43);
        check(take(engine(),f,OWNER,()->true)==PrinterMaterialBridge.Result.UNCHANGED&&f.writes==0,"mixed identical inner UUID");
        f.items[CHEST]=ItemStack.EMPTY;
        f.ready=false;
        check(take(engine(),f,OWNER,()->true)==PrinterMaterialBridge.Result.UNCHANGED&&f.writes==0,"open inventory or cursor conflict");
        f.ready=true;
        var calls=new AtomicInteger();
        check(take(engine(),f,OWNER,()->calls.getAndIncrement()==0)==PrinterMaterialBridge.Result.UNCHANGED&&f.writes==0,"authority revoked immediately before write");
        var old=f.items[INVENTORY]; calls.set(0);
        check(take(engine(),f,OWNER,()->{
            if(calls.incrementAndGet()==2){ f.items[INVENTORY]=ItemStack.EMPTY; f.items[34]=old; }
            return true;
        })==PrinterMaterialBridge.Result.UNCHANGED&&f.writes==0,"source moved between plan and commit");
        check(take(engine(),f,OWNER,()->false)==PrinterMaterialBridge.Result.UNCHANGED&&f.writes==0,"no admission");
        f.items[10]=new ItemStack(Items.STONE);
        check(take(engine(),f,OWNER,()->true)==PrinterMaterialBridge.Result.UNCHANGED&&f.writes==0,"native non-hotbar stock prioritized");
        check(PrinterMaterialBridge.material(new ItemStack(Items.CHEST))==null,"block entity held back");
    }

    private static ItemStack source(int form,UUID owner,UUID instance,int amount){
        var tier=MenuRules.Tier.IRON;
        var bag=NmsMenuData.create(tier,owner,instance);
        var contents=new ArrayList<>(Collections.nCopies(tier.slots,ItemStack.EMPTY));
        var named=new ItemStack(Items.STONE,3);
        named.set(DataComponents.CUSTOM_NAME,Component.literal("named test stack"));
        contents.set(0,named);contents.set(1,new ItemStack(Items.STONE,amount));contents.set(2,new ItemStack(Items.DIRT,9));
        bag.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(contents));
        if(form==0)return bag;
        if(form==1)return NmsMenuData.dress(bag,tier);
        var armor=new ItemStack(Items.IRON_CHESTPLATE);
        armor.set(DataComponents.CUSTOM_NAME,Component.literal("custom armored test"));
        armor.set(DataComponents.LORE,new ItemLore(List.of(Component.literal("original lore"))));
        armor.set(DataComponents.DAMAGE,17);
        return fusion.combine(armor,bag);
    }

    private static ItemStack inner(int form,ItemStack root){return form==2?fusion.bag(root):root;}
    private static BackpackEngine engine(){
        return new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,s->false,()->true,(s,t)->false);
    }
    private static PrinterMaterialBridge.Result take(BackpackEngine e,Slots f,UUID owner,BooleanSupplier guard){
        return PrinterMaterialBridge.take(e,fusion,owner,f,new ItemStack(Items.STONE),guard);
    }
    private static byte[] wire(long seq,String key){
        byte[] bytes=key.getBytes(StandardCharsets.US_ASCII);
        return ByteBuffer.allocate(8+bytes.length).putLong(seq).put(bytes).array();
    }
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);assertions++;}

    private static final class Slots implements WearSwap.Slots {
        final ItemStack[] items=new ItemStack[WearSwap.SIZE];
        int reads,writes,fail=-1; boolean ready=true,failAfter,refuseRollback;
        Slots(){Arrays.fill(items,ItemStack.EMPTY);}
        public int hand(){return 8;}
        public ItemStack get(int i){reads++;return items[i];}
        public boolean ready(){return ready;}
        public void put(int i,ItemStack item){
            int ord=++writes;
            if(ord==fail){
                if(failAfter)items[i]=item.copy();
                throw new IllegalStateException("fixture write");
            }
            if(refuseRollback&&ord>fail)throw new IllegalStateException("fixture rollback");
            items[i]=item.copy();
        }
    }
}
