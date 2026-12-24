package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import cn.bigblackdog.backpacks.upgrades.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.inventory.CraftItemStack;

public final class FusionPassiveChecks{
    static int checks;
    static void yes(boolean a,String label){if(!a)throw new AssertionError(label);checks++;}
    static final class Raw implements BackpackEngine.Storage{
        int held=1; ItemStack[] items=new ItemStack[41]; ItemStack mouse=ItemStack.EMPTY;
        Raw(){Arrays.fill(items,ItemStack.EMPTY);}
        public int heldSlot(){return held;}public ItemStack get(int n){return items[n].copy();}
        public void set(int n,ItemStack s){items[n]=s.copy();}public ItemStack cursor(){return mouse.copy();}
        public void cursor(ItemStack i){mouse=i.copy();}
    }
    static ItemStack module(ItemStack input,CarriedModules.Kind kind,int idx,boolean on){
        var arr=new ArrayList<>(Collections.nCopies(36,ItemStack.EMPTY));
        arr.set(0,input);var chip=CarriedModules.token(kind);arr.set(1,chip);
        var install=CarriedModules.plan(arr,0,NmsMenuData.read(input).revision(),CarriedModules.Change.install(idx,1,chip));var root=install.root();
        arr.set(0,root);arr.set(1,ItemStack.EMPTY);
        return on?CarriedModules.plan(arr,0,NmsMenuData.read(root).revision(),CarriedModules.Change.toggle(kind)).root():root;
    }
    static List<org.bukkit.inventory.ItemStack> visible(Raw r){
        var out=new ArrayList<org.bukkit.inventory.ItemStack>();for(int n=0;n<36;n++){
            var s=r.get(n);out.add(s.isEmpty()?null:CraftItemStack.asBukkitCopy(s));
        }return out;
    }
    public static void main(String[] ignored) throws Exception{
        var stdout=System.out;SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup));
        var fusion=new ArmorFusion(nbt);var engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,s->false,()->true,(s,t)->false);
        var actor=UUID.randomUUID();var id=UUID.randomUUID();
        var base=NmsMenuData.create(MenuRules.Tier.DIAMOND,UUID.randomUUID(),id);var shell=new ItemStack(Items.DIAMOND_CHESTPLATE);
        var r=new Raw();
        r.set(38,fusion.combine(shell,base));
        yes(FusionPassiveAccess.pickup(engine,actor,r,fusion,()->41)==null&&FusionPassiveAccess.magnet(engine,actor,r,fusion,()->41)==null,"wearing alone grants no passive module");
        var off=module(base,CarriedModules.Kind.PICKUP,0,false);r.set(38,fusion.combine(shell,off));yes(FusionPassiveAccess.pickup(engine,actor,r,fusion,()->41)==null,"installed but off");
        var loot=module(base,CarriedModules.Kind.PICKUP,0,true);var both=module(loot,CarriedModules.Kind.MAGNET,1,true);r.set(38,fusion.combine(shell,both));
        var loose=module(NmsMenuData.create(MenuRules.Tier.LEATHER,UUID.randomUUID(),UUID.randomUUID()),CarriedModules.Kind.PICKUP,0,true);
        r.set(21,loose);var store=FusionPassiveAccess.pickup(engine,actor,r,fusion,()->41);yes(store!=null&&store.heldSlot()==36,"worn takes precedence");
        var proof=FusionPassiveAccess.magnet(engine,actor,r,fusion,()->41);yes(proof!=null&&proof.still(actor)&&!proof.still(UUID.randomUUID()),"magnet requires current real carrier and holder");
        var adapter=new NativePickupAdapter(engine,p->null,p->true);
        var receipt=adapter.capture(actor,store);yes(receipt!=null&&receipt.heldSlot()==36&&receipt.bag().equals(id),"engine captured worn root");
        var valid=PaperNativePickup.class.getDeclaredMethod("valid",PaperNativePickup.View.class);valid.setAccessible(true);
        yes((boolean)valid.invoke(null,receipt),"Paper observer accepts real chest address");
        var bad=new PaperNativePickup.View(id,0,37,engine,List.of());yes(!(boolean)valid.invoke(null,bad),"no higher imaginary slot");
        var op=PaperNativePickup.class.getDeclaredField("OPS");op.setAccessible(true);
        @SuppressWarnings("unchecked") var ops=(UpgradeRules.Stacks<org.bukkit.inventory.ItemStack>)op.get(null);
        var before=visible(r);var picked=new ItemStack(Items.STONE,9);r.set(35,picked);
        var plan=UpgradeRules.nativePickup(ops,before,visible(r),receipt.contents(),36,CraftItemStack.asBukkitCopy(picked),9).orElseThrow();
        yes(plan.moved()==9&&plan.nextStorage().size()==36,"exact native pickup already landed in slot 35");
        yes(UpgradeRules.nativePickup(ops,before,visible(r),receipt.contents(),37,CraftItemStack.asBukkitCopy(picked),9).isEmpty(),"planner rejects invalid 37");
        var oldCarrier=r.get(38);r.set(38,shell);
        var other=FusionPassiveAccess.pickup(engine,actor,r,fusion,()->41);yes(other!=null&&other.heldSlot()==21,"fallback selects an enabled ordinary carried bag");
        yes(!proof.still(actor)&&adapter.apply(actor,other,receipt,plan)==PaperNativePickup.Result.UNCHANGED&&!r.get(35).isEmpty(),"do not redirect payout after unequip");
        r.set(38,oldCarrier);r.set(40,both);
        yes(FusionPassiveAccess.pickup(engine,actor,r,fusion,()->41)==null&&FusionPassiveAccess.magnet(engine,actor,r,fusion,()->41)==null,"same bag in offhand denies both");
        r.set(40,ItemStack.EMPTY);r.set(27,both);yes(FusionPassiveAccess.pickup(engine,actor,r,fusion,()->41)==null&&FusionPassiveAccess.magnet(engine,actor,r,fusion,()->41)==null,"same loose bag in inventory denied");
        r.set(27,ItemStack.EMPTY);r.cursor(oldCarrier);yes(FusionPassiveAccess.pickup(engine,actor,r,fusion,()->41)==null,"cursor duplicate denies");
        r.cursor(ItemStack.EMPTY);
        var again=FusionPassiveAccess.pickup(engine,actor,r,fusion,()->41);yes(adapter.apply(actor,again,receipt,plan)==PaperNativePickup.Result.APPLIED,"commit directly to worn inner root");
        var after=fusion.split(r.get(38));yes(ItemStack.matches(after.armor(),shell)&&r.get(35).isEmpty()&&NmsMenuData.read(after.bag()).slots().getFirst().getCount()==9,"armor remains and loot conserved once");
        yes(adapter.apply(actor,FusionPassiveAccess.pickup(engine,actor,r,fusion,()->41),receipt,plan)==PaperNativePickup.Result.UNCHANGED,"stale receipt cannot be replayed");
        r.set(38,shell);r.set(1,oldCarrier);
        yes(FusionPassiveAccess.magnet(engine,actor,r,fusion,()->41)!=null,"held fusion can power active magnet");
        r.held=0;yes(FusionPassiveAccess.magnet(engine,actor,r,fusion,()->41)==null,"unequipped pack in storage does not power magnet");
        // An empty armor slot accepts a genuine standalone bag; authoritative passive commits target only the physical slot.
        var rr=new Raw();rr.set(38,loot);var solo=FusionPassiveAccess.pickup(engine,actor,rr,fusion,()->41);var sg=adapter.capture(actor,solo);yes(solo instanceof ArmorBagStorage a&&a.worn()&&!a.fused()&&sg!=null&&sg.heldSlot()==36,"actual standalone chest is recognized");
        var b0=visible(rr);rr.set(20,new ItemStack(Items.STONE,4));var pp=UpgradeRules.nativePickup(ops,b0,visible(rr),sg.contents(),36,CraftItemStack.asBukkitCopy(rr.get(20)),4).orElseThrow();rr.set(38,ItemStack.EMPTY);rr.set(40,loot);var otherHand=FusionPassiveAccess.pickup(engine,actor,rr,fusion,()->41);yes(otherHand instanceof ArmorBagStorage h&&h.physicalRoot()==40&&adapter.apply(actor,otherHand,sg,pp)==PaperNativePickup.Result.UNCHANGED,"moving from chest to offhand invalidates prior authority");
        var so=adapter.capture(actor,otherHand);yes(adapter.apply(actor,otherHand,so,pp)==PaperNativePickup.Result.APPLIED&&rr.get(20).isEmpty()&&NmsMenuData.read(rr.get(40)).slots().get(0).getCount()==4,"real offhand receives exactly four");
        rr.set(38,loot);rr.set(40,ItemStack.EMPTY);solo=FusionPassiveAccess.pickup(engine,actor,rr,fusion,()->41);sg=adapter.capture(actor,solo);b0=visible(rr);rr.set(9,new ItemStack(Items.STONE,5));pp=UpgradeRules.nativePickup(ops,b0,visible(rr),sg.contents(),36,CraftItemStack.asBukkitCopy(rr.get(9)),5).orElseThrow();yes(adapter.apply(actor,solo,sg,pp)==PaperNativePickup.Result.APPLIED&&rr.get(9).isEmpty()&&NmsMenuData.read(rr.get(38)).slots().get(0).getCount()==5,"real loose worn bag receives pickup without a phantom stack");
        stdout.println("FUSION_PASSIVE_CHECKS_OK assertions="+checks);
    }
}
