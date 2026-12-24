package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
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

/** Worn root is address 36 in the private transaction ledger, never in the 36-slot UI inventory. */
public final class IndependentRootChecks {
    private static int assertions;
    private static void ok(boolean condition,String label){assertions++; if(!condition)throw new AssertionError(label);}
    private static final class Store implements BackpackEngine.Storage {
        final ItemStack[] physical=new ItemStack[36]; ItemStack worn, cursor=ItemStack.EMPTY; boolean rejectRoot;
        Store(ItemStack worn){Arrays.fill(physical,ItemStack.EMPTY); this.worn=worn.copy();}
        public int heldSlot(){return 36;}
        public ItemStack get(int n){return (n==36?worn:physical[n]).copy();}
        public void set(int n,ItemStack i){
            if(n==36){if(rejectRoot){rejectRoot=false;throw new IllegalStateException("simulated PDC write failure");}worn=i.copy();}
            else physical[n]=i.copy();
        }
        public ItemStack cursor(){return cursor.copy();}
        public void cursor(ItemStack s){cursor=s.copy();}
    }
    private static MenuRules.Request req(MenuRules.Action a,int n){
        return new MenuRules.Request(a,n,false,MenuRules.Filter.ALL,"");
    }
    public static void main(String[] args){
        var report=System.out; // retain the pre-bootstrap stream for JAR-only CI marker
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var codec=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup));
        var engine=new BackpackEngine(codec,BackpackEngine.Limits.CONSERVATIVE,s->false,()->true,(s,t)->false);
        var owner=UUID.randomUUID();var id=UUID.randomUUID();
        var zero=NmsMenuData.create(MenuRules.Tier.LEATHER,owner,id);
        var s=new Store(zero);
        for(int n=0;n<36;n++)s.set(n,new ItemStack(Items.STONE,n+1));
        var opened=engine.open(owner,s);ok(opened.ok(),"open with 36 full real slots");
        var sess=opened.session();var snap=engine.snapshot(sess,s);
        ok(snap.held()==36&&snap.player().size()==36&&ItemStack.matches(snap.root(),zero),"no hidden player slot");
        for(int n=0;n<36;n++){
            ok(ItemStack.matches(snap.player().get(n),s.get(n)),"physical slot "+n);
            var r=engine.submit(sess,s,sess.revision(),req(MenuRules.Action.DEPOSIT,n));
            ok(r.ok()&&r.moved()==n+1&&s.get(n).isEmpty(),"every real storage slot is usable: "+n);
        }
        ok(NmsMenuData.read(s.worn).slots().stream().mapToInt(ItemStack::getCount).sum()==666,"all 666 items conserved");
        ok(engine.submit(sess,s,sess.revision(),req(MenuRules.Action.SORT,-1)).ok(),"ordinary sort while worn");
        var cell=NmsMenuData.read(s.worn).slots().get(0);
        ok(engine.cursor(sess,s,sess.revision(),req(MenuRules.Action.TAKE,0),true,cell,ItemStack.EMPTY).ok(),"right-click split");
        var old=s.cursor().getCount();
        var action=new PaperMenuController.ChestGesture(PaperMenuController.ChestGesture.Kind.DRAG_ONE,List.of(100,108,135,22),-1);
        var dr=engine.gesture(sess,s,action,engine.snapshot(sess,s),s.cursor());
        ok(dr.ok()&&s.get(0).getCount()==1&&s.get(8).getCount()==1&&s.get(35).getCount()==1
            &&s.cursor().getCount()==old-4&&NmsMenuData.read(s.worn).slots().get(22).getCount()==1,"drag across hotbar 0/8, last physical slot and independent bag");
        s.cursor(ItemStack.EMPTY); // simulate player returning the cursor stack outside this transaction
        s.set(8,new ItemStack(Items.COPPER_INGOT,9));var before=s.get(36);long rev=sess.revision();
        s.rejectRoot=true;
        var rollback=engine.menuUpgrade(sess,s,rev,CapacityRecipes.COPPER,engine.snapshot(sess,s).player(),()->true);
        ok(!rollback.ok()&&rollback.refusal()==BackpackEngine.Refusal.WRITE_FAILED&&s.get(8).getCount()==9
            && ItemStack.matches(before,s.get(36))&&sess.revision()==rev,"late PDC failure rolls back material and root");
        var paid=engine.menuUpgrade(sess,s,rev,CapacityRecipes.COPPER,engine.snapshot(sess,s).player(),()->true);
        ok(paid.ok()&&s.get(8).getCount()==1&&NmsMenuData.read(s.worn).profile().tier()==MenuRules.Tier.COPPER,
             "36-item rendered inventory accepted and exact cost debited, no root spill");
        var disc=new ItemStack(Items.MUSIC_DISC_CAT);s.set(35,disc);
        ok(engine.submitDisc(sess,s,sess.revision(),PortableDiscSlot.Change.store(35,disc),()->true).transaction().ok()
             &&s.get(35).isEmpty()&&engine.portableDisc(sess,s).disc().is(Items.MUSIC_DISC_CAT),"dedicated record visits independent root");
        var token=CarriedModules.token(CarriedModules.Kind.PICKUP);s.set(8,token);
        ok(engine.submitModule(sess,s,sess.revision(),CarriedModules.Change.install(0,8,token),()->true).transaction().ok()
             &&s.get(8).isEmpty()&&engine.modules(sess,s).containsKey(0),"install module from hotbar 8");
        var stolen=new Store(s.worn);ok(!engine.open(UUID.randomUUID(),stolen).ok(),"prior real worn root keeps exclusive lease");
        s.set(34,s.worn);ok(!engine.submit(sess,s,sess.revision(),req(MenuRules.Action.TAKE,0)).ok(),"held duplicate blocks changes");
        s.set(34,ItemStack.EMPTY);engine.close(sess);
        var reopened=engine.open(owner,s);ok(reopened.ok()&&reopened.session().instance().equals(id),"reopens preserved root");
        ok(Arrays.stream(s.physical).noneMatch(item->BackpackEngine.sameBag(item,id)),"no physical slot contains worn bag");
        report.println("WORN_ROOT_ENGINE_CHECKS_OK assertions="+assertions);
    }
}
