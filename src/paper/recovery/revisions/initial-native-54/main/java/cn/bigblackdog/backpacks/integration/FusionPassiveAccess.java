package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.world.item.ItemStack;

/** Passive pickup may use real worn armor (preferred) or an ordinary carried backpack.
 * Magnet uses worn armor or the held backpack only. No scans of nearby players/inventories. */
final class FusionPassiveAccess {
    private FusionPassiveAccess(){}
    static boolean enabled(BackpackEngine engine, UUID user,ItemStack bag,CarriedModules.Kind kind){
        if(user==null||!NmsMenuData.mightBeBackpack(bag))return false;
        var h=NmsMenuData.read(bag);
        return engine.permitsPassive(h.instance())&&CarriedModules.isOn(CarriedModules.read(bag,h.profile().tier().modules),kind);
    }
    static BackpackEngine.Storage pickup(BackpackEngine engine,UUID user,BackpackEngine.Storage real,ArmorFusion fusion,IntSupplier size){
        var chest=real.get(ArmorBagStorage.CHEST);
        boolean joined=ArmorFusion.isFused(chest);
        if(joined||NmsMenuData.mightBeBackpack(chest)){
            var bag=joined?fusion.bag(chest):chest;
            if(enabled(engine,user,bag,CarriedModules.Kind.PICKUP)){
                var s=new ArmorBagStorage(real,fusion,size,ArmorBagStorage.WORN,joined);
                return !s.extraContains(NmsMenuData.read(bag).instance())?s:null;
            }
        }
        // Preserve the existing lowest-storage-slot selection policy for all loose bags.
        // Reject duplicates of the chosen bag hidden in another fused chestplate, too.
        var old=NativePickupAdapter.carried(engine,user,real);
        if(old==null){ // An actual offhand slot, not an additional inventory.
            var seen=new java.util.HashSet<UUID>();for(int i=0;i<36;i++){var x=real.get(i);if(NmsMenuData.mightBeBackpack(x)&&!seen.add(NmsMenuData.read(x).instance()))return null;}
            var off=real.get(40);if(!enabled(engine,user,off,CarriedModules.Kind.PICKUP))return null;
            var target=new ArmorBagStorage(real,fusion,size,ArmorBagStorage.WORN,40,false);return target.extraContains(NmsMenuData.read(off).instance())?null:target;
        }
        int slot=old.heldSlot();var id=NmsMenuData.read(old.get(slot)).instance();
        var filtered=new ArmorBagStorage(real,fusion,size,slot,false);
        if(filtered.extraContains(id))return null;
        return new BackpackEngine.Storage(){
            public int heldSlot(){return slot;}
            public boolean extraContains(UUID target){return filtered.extraContains(target);}
            public ItemStack get(int n){return real.get(n);}
            public void set(int n,ItemStack v){real.set(n,v);}
            public ItemStack cursor(){return real.cursor();}
        };
    }
    record MagnetProof(UUID player,UUID bag,int physical,ItemStack held,BackpackEngine.Storage raw,BackpackEngine engine){
        boolean still(UUID id){
            return player.equals(id)&&engine.permitsPassive(bag)&&(physical==ArmorBagStorage.CHEST||raw.heldSlot()==physical)
                    &&ItemStack.matches(held,raw.get(physical));
        }
    }
    static MagnetProof magnet(BackpackEngine engine,UUID player,BackpackEngine.Storage real,ArmorFusion fusion,IntSupplier size){
        if(player==null)return null;
        for(int addr:new int[]{ArmorBagStorage.WORN,real.heldSlot()}){
            boolean worn=addr==ArmorBagStorage.WORN;int physical=worn?ArmorBagStorage.CHEST:addr;
            var shell=real.get(physical);var fused=ArmorFusion.isFused(shell);
            if(worn&&!fused)continue;
            var bag=fused?fusion.bag(shell):shell;
            if(!enabled(engine,player,bag,CarriedModules.Kind.MAGNET))continue;
            var id=NmsMenuData.read(bag).instance();var s=new ArmorBagStorage(real,fusion,size,addr,fused);
            if(s.extraContains(id))return null;
            return new MagnetProof(player,id,physical,shell.copy(),real,engine);
        }
        return null;
    }
}
