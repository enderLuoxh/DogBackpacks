package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.*;
import net.minecraft.world.item.*;
import java.util.*;
import static cn.bigblackdog.backpacks.integration.FirstUseReferences.*;
/** Stopped fixture actors only. First-use is tested without any whole-world manifest or pre-enrollment. */
final class FirstUseChecks extends Conservation {
    static List<ItemStack> peers(NativePlayerCutChecks.PlayerStorage st){
        var list=new ArrayList<ItemStack>();for(int i=0;i<36;i++)list.add(i==0?ItemStack.EMPTY:st.get(i));return list;
    }
    static void run(boolean reload)throws Exception{
        var regs=NativeBoundaryChecks.registries;
        for(int format=1;format<=2;format++)for(boolean fused:new boolean[]{false,true}){
            String key="auto-"+format+"-"+fused;var pre=dir.resolve(key+"-before.nbt");var post=dir.resolve(key+"-after.nbt");
            if(!reload){
                var root=CrossPath.legacy(format,NmsMenuData.create(MenuRules.Tier.LEATHER,player,UUID.randomUUID()));
                var carrier=fused?fusion.combine(new ItemStack(Items.LEATHER_CHESTPLATE),root):root;
                NativeBoundaryChecks.expect(read(nbt,root).state()==State.UNSEEN,"preview must not enroll old bag");
                var p=new NativePlayerCutChecks.PlayerStorage();p.set(0,carrier);p.saveInv(pre,regs);
                NativeBoundaryChecks.expect(NativePlayerCutChecks.withdraw(p).ok()&&p.apples()==11,"first valid nonempty old bag was refused");
                p.saveInv(post,regs);
                // A separate holder carrying both physical shells; switching slots does not
                // re-enroll either copy or rewind the shared stock.
                var fresh=CrossPath.legacy(format,NmsMenuData.create(MenuRules.Tier.LEATHER,player,UUID.randomUUID()));
                var shell=fused?fusion.combine(new ItemStack(Items.LEATHER_CHESTPLATE),fresh):fresh;
                var both=new NativePlayerCutChecks.PlayerStorage();both.set(0,shell.copy());both.set(6,shell.copy());
                NativeBoundaryChecks.expect(NativePlayerCutChecks.withdraw(both).ok()&&both.apples()==11,"first simultaneous shell");
                both.selected=6;
                var view=new ArmorBagStorage(both,fusion,()->41,6,6,fused);ArmorRefHooks.enable(view,nbt);
                var opened2=engine.open(player,view);NativeBoundaryChecks.expect(opened2.ok(),"second same-boot shell must open");
                var session2=opened2.session();
                try{
                    var snapshot=engine.snapshot(session2,view);
                    NativeBoundaryChecks.expect(snapshot.bag().get(3).isEmpty()&&both.apples()==11,"same-boot balance");
                    NativeBoundaryChecks.expect(ItemStack.matches(both.get(6),shell),"opening must not edit physical shell");
                }finally{engine.close(session2);}
            }else{
                var old=NativePlayerCutChecks.PlayerStorage.loadInv(pre,regs);var paid=NativePlayerCutChecks.PlayerStorage.loadInv(post,regs);
                var prior=bag(old.get(0));var after=bag(paid.get(0));String origin="player:"+player+":0";
                var state=read(nbt,prior);NativeBoundaryChecks.expect(!state.usable()&&ItemStack.matches(state.bag(),prior),"never silently empty an ambiguous pre-save image");
                NativeBoundaryChecks.expect(!confirmDurable(nbt,origin,prior,after,bag(old.get(0)),peers(old)),"stale disk root authorized alias");
                NativeBoundaryChecks.expect(!confirmDurable(nbt,origin,prior,after,after,peers(old)),"unpaid player inventory authorized alias");
                NativeBoundaryChecks.expect(!confirmDurable(nbt,"player:unknown",prior,after,after,peers(paid)),"wrong physical participant");
                var altSlots=new ArrayList<>(NmsMenuData.read(prior).slots());altSlots.set(3,new ItemStack(Items.APPLE,12));
                var divergent=prior.copy();divergent.set(net.minecraft.core.component.DataComponents.CONTAINER,net.minecraft.world.item.component.ItemContainerContents.fromItems(altSlots));
                NativeBoundaryChecks.expect(!confirmDurable(nbt,origin,divergent,after,after,peers(paid)),"unseen before-image became an alias");
                paid.set(30,new ItemStack(Items.GRAVEL,8)); // Unrelated inventory churn must not lock a valid bag.
                NativeBoundaryChecks.expect(confirmDurable(nbt,origin,prior,after,after,peers(paid)),"durably paid participant was not confirmed");
                NativeBoundaryChecks.expect(read(nbt,divergent).state()==State.UNCONFIRMED_OR_FORK,"unknown fork accepted");
                var original=old.get(0);
                var inner=new ArmorBagStorage(old,fusion,()->41,0,0,fused);
                ArmorRefHooks.enable(inner,nbt);var ref=inner;
                var opened=engine.open(player,ref);NativeBoundaryChecks.expect(opened.ok(),"shared reference failed to open");
                var s=opened.session();var snap=engine.snapshot(s,ref);
                NativeBoundaryChecks.expect(snap.bag().get(3).isEmpty()&&snap.bag().get(26).is(Items.STONE),"cached eleven became a second inventory");
                NativeBoundaryChecks.expect(ItemStack.matches(original,old.get(0)),"opening changed old physical object");
                old.cursor(new ItemStack(Items.DIAMOND,2));
                var put=engine.cursor(s,ref,s.revision(),req(true,3),false,ItemStack.EMPTY,old.cursor());engine.close(s);
                NativeBoundaryChecks.expect(put.ok()&&old.cursor().isEmpty(),"confirmed old alias cannot make a legitimate write: "+put.detail());
                var finalBag=NmsMenuData.read(bag(old.get(0)));
                NativeBoundaryChecks.expect(finalBag.slots().get(3).is(Items.DIAMOND)&&finalBag.slots().get(3).getCount()==2&&paid.apples()==11,"shared logical balance did not conserve");
            }
        }
    }
}
