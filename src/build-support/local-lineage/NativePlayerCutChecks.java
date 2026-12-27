package cn.bigblackdog.backpacks.integration;
import java.nio.file.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraft.world.level.storage.*;
/** Isolated real player-inventory codec. No ServerPlayer, clear command or live player file. */
final class NativePlayerCutChecks extends Conservation {
    static final class PlayerStorage implements BackpackEngine.Storage {
        final Inventory inv=new Inventory(null,new EntityEquipment()); ItemStack cursor=ItemStack.EMPTY;
        int selected;
        public int heldSlot(){return selected;}
        public ItemStack get(int slot){return inv.getItem(slot).copy();}
        public void set(int slot,ItemStack item){inv.setItem(slot,item.copy());}
        public ItemStack cursor(){return cursor.copy();}
        public void cursor(ItemStack item){cursor=item.copy();}
        int apples(){int n=0;for(int i=0;i<36;i++){var x=inv.getItem(i);if(x.is(Items.APPLE))n+=x.getCount();}return n;}
        void saveInv(Path f,HolderLookup.Provider regs)throws Exception{
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,regs);
            inv.save(out.list("Inventory",ItemStackWithSlot.CODEC));NbtIo.write(out.buildResult(),f);
        }
        static PlayerStorage loadInv(Path f,HolderLookup.Provider regs)throws Exception{
            var p=new PlayerStorage();
            var in=TagValueInput.create(ProblemReporter.DISCARDING,regs,NbtIo.read(f));
            p.inv.load(in.listOrEmpty("Inventory",ItemStackWithSlot.CODEC));return p;
        }
    }
    static BackpackEngine.Result withdraw(PlayerStorage p){
        var view=new ArmorBagStorage(p,fusion,()->41,0,0,ArmorFusion.isFused(p.get(0)));
        var session=open(view);
        try{return engine.submit(session,view,session.revision(),req(true,3));}finally{engine.close(session);}
    }
    static void run(boolean restart)throws Exception{
        var regs=NativeBoundaryChecks.registries;
        if(!restart){
            var p=new PlayerStorage();p.set(0,NativeBoundaryChecks.deposit());p.saveInv(dir.resolve("old-player.nbt"),regs);
            var tx=withdraw(p);NativeBoundaryChecks.expect(tx.ok()&&p.apples()==11,"native player transfer");
            p.saveInv(dir.resolve("new-player.nbt"),regs);
        }else{
            var paid=PlayerStorage.loadInv(dir.resolve("new-player.nbt"),regs);
            NativeBoundaryChecks.expect(paid.apples()==11&&NativeBoundaryChecks.total(paid.get(0))==0,"native player save reopens; 11 conserved");
            // Force presentation of the old independently persisted physical state after SQL finished.
            var old=PlayerStorage.loadInv(dir.resolve("old-player.nbt"),regs);var before=old.get(0);var rejected=withdraw(old);
            NativeBoundaryChecks.expect(!rejected.ok()&&old.apples()==0&&NativeBoundaryChecks.total(old.get(0))==11
                &&ItemStack.matches(before,old.get(0)),"old save returned credit despite inconclusive persistence");
            System.out.println("KNOWN LIMIT: old native player inventory + finalized newer ticket retains all 11 but cannot safely settle or pay again; no automatic repair");
        }
    }
}
