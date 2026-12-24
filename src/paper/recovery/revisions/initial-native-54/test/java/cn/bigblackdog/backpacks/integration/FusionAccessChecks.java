package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.GameMode;
import org.bukkit.craftbukkit.CraftRegistry;

public final class FusionAccessChecks {
    static int n;
    static void ok(boolean b,String msg){n++;if(!b)throw new AssertionError(msg);}
    static void rejects(Runnable r,String label){try{r.run();}catch(RuntimeException refused){ok(true,label);return;}throw new AssertionError(label);}
    static final class Raw implements BackpackEngine.Storage{
        int held=1;ItemStack cursor=ItemStack.EMPTY;ItemStack[] all=new ItemStack[41];
        Raw(){Arrays.fill(all,ItemStack.EMPTY);}
        public int heldSlot(){return held;}
        public ItemStack get(int k){return all[k].copy();}
        public void set(int k,ItemStack v){all[k]=v.copy();}
        public ItemStack cursor(){return cursor.copy();} public void cursor(ItemStack s){cursor=s.copy();}
    }
    static MenuRules.Request req(MenuRules.Action a,int slot){return new MenuRules.Request(a,slot,false,MenuRules.Filter.ALL,"");}
    static void gate(GameMode mode){
        var g=new WornTapGate();var p=UUID.randomUUID();var w=UUID.randomUUID();
        ok(!g.edge(p,w,mode,1,true,true)&&!g.edge(p,w,mode,2,true,true),"no gesture for held press");
        ok(!g.edge(p,w,mode,4,false,true)&&g.edge(p,w,mode,6,true,true),"down/up/down");
        ok(!g.edge(p,w,mode,8,true,true)&&!g.edge(p,w,mode,9,false,false)&&!g.edge(p,w,mode,10,true,true),"pitch/menu eligibility invalidates tap");
        ok(!g.edge(p,w,mode,11,false,true)&&!g.edge(p,w,mode,34,true,true),"timeout");
        ok(!g.edge(p,w,mode,35,false,true)&&!g.edge(p,UUID.randomUUID(),mode,36,true,true),"world change");
        g.clear(p);int k=Integer.MAX_VALUE-1;
        ok(!g.edge(p,w,mode,k,true,true)&&!g.edge(p,w,mode,k+1,false,true)&&g.edge(p,w,mode,k+3,true,true),"tick wrap");
        ok(!g.edge(p,w,mode,112,true,true)&&!g.edge(p,w,mode,113,false,true),"prepare");
        g.clear();ok(!g.edge(p,w,mode,114,true,true),"quit prevents stale cached execution");
    }
    public static void main(String[] args){
        var out=System.out;SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup));var f=new ArmorFusion(nbt);
        var e=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,s->false,()->true,(s,t)->false);
        var a=UUID.randomUUID();var b=UUID.randomUUID();
        for(boolean worn:List.of(true,false)){
            var r=new Raw();var id=UUID.randomUUID();var inner=NmsMenuData.create(MenuRules.Tier.LEATHER,a,id);
            var shell=new ItemStack(Items.LEATHER_CHESTPLATE);
            shell.set(DataComponents.DAMAGE,7);
            var carrier=f.combine(shell,inner);int address=worn?36:r.heldSlot(),source=worn?38:address;
            for(int k=0;k<36;k++)r.set(k,new ItemStack(Items.STONE));
            r.set(source,carrier);var view=new ArmorBagStorage(r,f,()->41,address,true);
            ok(view.carriesExpected()&&!view.extraContains(id)&&ItemStack.matches(view.get(address),inner),"only actual equipment or hand root");
            var menu=e.open(b,view);ok(menu.ok(),"non-creator can open genuine fused item");
            var s=menu.session();var snap=e.snapshot(s,view);ok(snap.player().size()==36&&snap.held()==address,"no invented inventory slot");
            var tx=e.submit(s,view,s.revision(),req(MenuRules.Action.DEPOSIT,0));
            ok(tx.ok()&&tx.moved()==1&&r.get(0).isEmpty()&&NmsMenuData.read(f.bag(r.get(source))).slots().get(0).is(Items.STONE),"in-place storage commit to real armor");
            ok(ItemStack.matches(f.armor(r.get(source)),shell),"outer armor untouched");
            var updated=r.get(source);
            for(int k=0;k<41;k++)if(k!=source)ok(!ArmorFusion.isFused(r.get(k))&&!BackpackEngine.sameBag(r.get(k),id),"actual root has no second physical item");
            for(int duplicate:new int[]{0,14,37,40}){
                var old=r.get(duplicate);r.set(duplicate,updated);
                ok(view.extraContains(id),"duplicate fused item in "+duplicate);
                r.set(duplicate,old);
            }
            r.cursor(updated);ok(view.extraContains(id),"real cursor duplicate");r.cursor(ItemStack.EMPTY);
            // A second ordinary loose inner in armor/offhand/cursor is as unsafe as a second fused carrier.
            r.set(40,f.bag(updated));ok(view.extraContains(id),"ordinary inner in offhand");r.set(40,ItemStack.EMPTY);
            var reTier=NmsMenuData.create(MenuRules.Tier.COPPER,a,id);
            rejects(()->view.set(address,reTier),"fusion capacity is invariant");ok(ItemStack.matches(r.get(source),updated),"failed tier change preserved armor");
            r.set(source,shell);
            ok(!view.carriesExpected()&&!e.submit(s,view,s.revision(),req(MenuRules.Action.SORT,-1)).ok(),"removed chest/hand immediately invalidates old session");
            rejects(()->view.set(address,inner),"cannot write into ordinary armor");ok(ItemStack.matches(r.get(source),shell),"ordinary armor unchanged");
            e.close(s);
            r.set(source,updated);
            var another=new ArmorBagStorage(r,f,()->41,address,true);var fresh=e.open(a,another);
            ok(fresh.ok()&&fresh.session().instance().equals(id),"new holder reopens after unequip and transfer");e.close(fresh.session());
            ok(!e.acceptable(updated)&&NmsMenuData.nestedContainer(updated),"no storage inside another bag via menu or passive handler");
            var damage=updated.copy();damage.set(DataComponents.DAMAGE,8);r.set(source,damage);
            ok(!another.carriesExpected(),"shell damage invalidates stale view");var reread=new ArmorBagStorage(r,f,()->41,address,true);
            ok(reread.carriesExpected()&&ItemStack.matches(reread.get(address),f.bag(updated)),"reopen damaged equipment keeps contents");
            ok(ItemStack.matches(f.armor(r.get(source)),damage.copyWithCount(1))==false,"fused outer can always split to native armor");
        }
        gate(GameMode.CREATIVE);gate(GameMode.SURVIVAL);
        out.println("FUSION_ACCESS_CHECKS_OK assertions="+n);
    }
}
