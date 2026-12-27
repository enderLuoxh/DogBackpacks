package cn.bigblackdog.backpacks.integration;
import net.minecraft.world.item.ItemStack;

/** One bound session only. No GUI-time whole inventory scan and no physical write on open.
 * A second known shell projects the same logical inventory; failed transfers undo the
 * physical write to that shell's own original image, not to a newly minted second bag. */
final class ReferencedRoot implements BackpackEngine.Storage {
    private final BackpackEngine.Storage target;
    private final int slot;
    private ItemStack physical,logical,undoPhysical,undoLogical,attempt;
    ReferencedRoot(BackpackNbt codec,BackpackEngine.Storage target)throws Exception{
        this.target=target;slot=target.heldSlot();physical=target.get(slot).copy();
        var reading=FirstUseReferences.read(codec,physical);
        if(!reading.usable())throw new IllegalStateException(reading.state()==FirstUseReferences.State.PENDING?MenuJournal.PENDING:MenuJournal.CONFLICT);
        logical=reading.bag();
    }
    BackpackEngine.Storage underlying(){return target;}
    public int heldSlot(){return target.heldSlot();}
    public ItemStack get(int i){
        if(i!=slot)return target.get(i);
        var v=target.get(i);if(!ItemStack.matches(physical,v))throw new IllegalStateException(MenuJournal.CONFLICT);
        return logical.copy();
    }
    public void set(int i,ItemStack v){
        if(i!=slot){target.set(i,v);return;}
        var current=target.get(slot);
        boolean rolling=undoLogical!=null&&ItemStack.matches(v,undoLogical);
        if(!ItemStack.matches(physical,current)&&!(rolling&&attempt!=null&&ItemStack.matches(attempt,current)))
            throw new IllegalStateException(MenuJournal.CONFLICT);
        if(!rolling){undoPhysical=physical.copy();undoLogical=logical.copy();attempt=v.copy();}
        var write=rolling?undoPhysical:v;
        target.set(slot,write);
        if(!ItemStack.matches(target.get(slot),write))throw new IllegalStateException("physical reference did not change as requested");
        physical=write.copy();logical=v.copy();
        if(rolling){undoPhysical=null;undoLogical=null;attempt=null;}
    }
    public ItemStack cursor(){return target.cursor();}
    public void cursor(ItemStack x){target.cursor(x);}
}
