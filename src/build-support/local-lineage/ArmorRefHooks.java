package cn.bigblackdog.backpacks.integration;
import net.minecraft.world.item.ItemStack;
interface ProjectionCarrier extends BackpackEngine.Storage {
    ReferencedRoot projection(); void projection(ReferencedRoot r);
    ItemStack physicalGet(int i); void physicalSet(int i,ItemStack v); int address();
}
final class ArmorRefHooks {
    static void enable(BackpackEngine.Storage storage){enable(storage,BackpackNbt.forLiveServer());}
    static void enable(BackpackEngine.Storage storage,BackpackNbt codec){
        if(!(storage instanceof ProjectionCarrier carrier) || carrier.projection()!=null)return;
        try {carrier.projection(new ReferencedRoot(codec,new BackpackEngine.Storage(){
            public int heldSlot(){return carrier.address();}
            public ItemStack get(int i){return carrier.physicalGet(i);}
            public void set(int i,ItemStack v){carrier.physicalSet(i,v);}
            public ItemStack cursor(){return carrier.cursor();}
            public void cursor(ItemStack x){carrier.cursor(x);}
        }));}catch(IllegalStateException denied){throw denied;}catch(Exception ex){throw new IllegalStateException(MenuJournal.IO,ex);}
    }
    static ItemStack get(ProjectionCarrier c,int i){
        var ref=c.projection(); return ref==null?c.physicalGet(i):ref.get(i);
    }
    static void set(ProjectionCarrier c,int i,ItemStack x){
        var ref=c.projection(); if(ref==null)c.physicalSet(i,x);else ref.set(i,x);
    }
}
