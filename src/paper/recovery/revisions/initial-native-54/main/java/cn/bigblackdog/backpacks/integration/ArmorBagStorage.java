package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;

/**
 * A projection over a real inventory root only, never a storage slot of its own.
 * While worn, logical index 36 means exactly the player's physical chest slot (38).
 * Ordinary slots, cursor and armor are never copied into a side database.
 */
final class ArmorBagStorage implements BackpackEngine.Storage {
    static final int WORN=36,CHEST=38,OFFHAND=40;
    private final BackpackEngine.Storage raw;
    private final ArmorFusion codec;
    private final java.util.function.IntSupplier size;
    private final int address,source;
    private final boolean fused;
    private final ItemStack pinnedShell;
    private ItemStack writableRoot;
    ArmorBagStorage(BackpackEngine.Storage raw,ArmorFusion codec,java.util.function.IntSupplier size,int address,boolean fused){
        this(raw,codec,size,address,address==WORN?CHEST:address,fused);
    }
    ArmorBagStorage(BackpackEngine.Storage raw,ArmorFusion codec,java.util.function.IntSupplier size,int address,int physical,boolean fused){
        if(physical!=(address==WORN?CHEST:address)&&!(address==WORN&&physical==OFFHAND))throw new IllegalArgumentException("not a physical backpack");
        this.raw=Objects.requireNonNull(raw);this.codec=Objects.requireNonNull(codec);this.size=Objects.requireNonNull(size);
        if(address!=WORN&&(address<0||address>=36))throw new IllegalArgumentException("wrong physical root");
        if(fused&&address!=WORN&&address>8)throw new IllegalArgumentException("unselected fusion root");
        this.address=address;this.source=physical;this.fused=fused;
        ItemStack carrier=raw.get(source);
        if(fused){
            var parts=codec.split(carrier);pinnedShell=parts.armor().copy();writableRoot=parts.bag().copy();
        }else{pinnedShell=ItemStack.EMPTY;writableRoot=address==WORN?carrier.copy():ItemStack.EMPTY;}
    }
    boolean fused(){return fused;}
    boolean worn(){return address==WORN&&source==CHEST;}
    int physicalRoot(){return source;}
    boolean carriesExpected(){
        if(!fused)return address!=WORN||BackpackEngine.sameBag(raw.get(source),NmsMenuData.read(writableRoot).instance());
        var now=raw.get(source);
        if(!ArmorFusion.isFused(now))return false;
        try{var parts=codec.split(now);return ItemStack.matches(parts.armor(),pinnedShell)
                &&NmsMenuData.read(parts.bag()).instance().equals(NmsMenuData.read(writableRoot).instance());}
        catch(RuntimeException invalid){return false;}
    }
    public int heldSlot(){return address==WORN?WORN:raw.heldSlot();}
    public ItemStack get(int n){
        if(!fused||n!=address)return raw.get(n==address?source:n);
        var actual=raw.get(source);
        if(!ArmorFusion.isFused(actual))return ItemStack.EMPTY;
        var parts=codec.split(actual);
        return ItemStack.matches(parts.armor(),pinnedShell)?parts.bag():ItemStack.EMPTY;
    }
    public void set(int n,ItemStack v){
        if(!fused||n!=address){raw.set(n==address?source:n,v);return;}
        if(v==null||v.isEmpty())throw new IllegalArgumentException("never remove real armor through storage UI");
        var current=raw.get(source);
        var parts=codec.split(current);
        if(!ItemStack.matches(parts.armor(),pinnedShell)||!ItemStack.matches(parts.bag(),writableRoot))
            throw new IllegalStateException("armor changed");
        if(NmsMenuData.read(v).profile().tier()!=NmsMenuData.read(writableRoot).profile().tier())
            throw new IllegalArgumentException("separate before increasing capacity");
        var updated=codec.replaceBag(current,writableRoot,v);
        try{raw.set(source,updated);}
        finally{if(ItemStack.matches(raw.get(source),updated))writableRoot=v.copy();}
    }
    public ItemStack cursor(){return raw.cursor();}
    public void cursor(ItemStack v){raw.cursor(v);}
    private boolean nestedId(ItemStack s,UUID id){
        if(!ArmorFusion.isFused(s))return false;
        return NmsMenuData.read(codec.bag(s)).instance().equals(id);
    }
    public boolean extraContains(UUID id){
        // Engine validates all ordinary loose bags in 0..35. Never overlook a second
        // occurrence inside another genuine fused carrier, including cursor/offhand.
        boolean match=false;
        int n=size.getAsInt();if(n<41||n>43)throw new IllegalStateException("unrecognized player inventory layout");
        for(int k=0;k<n;k++){
            var item=raw.get(k);
            if(k==source&&(fused?carriesExpected():BackpackEngine.sameBag(item,id)))continue;
            if(nestedId(item,id)||BackpackEngine.sameBag(item,id)){match=true;break;}
        }
        return match||nestedId(raw.cursor(),id)||BackpackEngine.sameBag(raw.cursor(),id);
    }
}
