package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;

/** Extension only. The existing placement host owns player hand, native head, menus, break and drop. */
public final class Capacity46 {
    public static final NamespacedKey KEY=new NamespacedKey("dogbackpacks","stock_overflow46");
    static final String FILTER="dogbackpacks_exact46";
    final BackpackNbt codec;
    final BackpackEngine engine;
    Capacity46(BackpackNbt codec,BackpackEngine engine){this.codec=codec;this.engine=engine;}
    static void require(boolean b){if(!b)throw new IllegalStateException("unavailable or stale expanded shulker");}
    static boolean same(List<ItemStack> a,List<ItemStack> b){
        if(a.size()!=b.size())return false;
        for(int i=0;i<a.size();i++)if(!ItemStack.matches(a.get(i),b.get(i)))return false;
        return true;
    }
    static List<ItemStack> copy(List<ItemStack> a){return a.stream().map(ItemStack::copy).toList();}
    static final NamespacedKey OLD=new NamespacedKey("dogbackpacks","stock_leather43");
    static boolean marked(org.bukkit.persistence.PersistentDataContainer p){return p.has(KEY)||p.has(OLD);}
    public static boolean marked(ShulkerBoxBlockEntity box){return marked(box.persistentDataContainer);}
    static byte[] image(org.bukkit.persistence.PersistentDataContainer p){
        if(!p.has(OLD))return p.get(KEY,PersistentDataType.BYTE_ARRAY);
        require(!p.has(KEY));
        var bytes=p.get(OLD,PersistentDataType.BYTE_ARRAY);require(bytes!=null&&bytes.length>0&&bytes.length<=32768);
        try(var in=new DataInputStream(new ByteArrayInputStream(bytes))){
            var old=NbtIo.read(in,NbtAccounter.create(256<<10));
            require(in.read()==-1&&old.getIntOr("schema",0)==43);
            var tag=new CompoundTag();tag.putInt("v",46);tag.put("shell",old.getCompound("empty").orElseThrow());
            tag.putString("placement",UUID.fromString(old.getStringOr("placement","")).toString());
            tag.put("tail",new ListTag());return encode(tag);
        }catch(IOException failed){throw new IllegalStateException(failed);}
    }
    static byte[] raw(ShulkerBoxBlockEntity box){
        require(!box.isRemoved()&&box.getContainerSize()==27);
        return image(box.persistentDataContainer);
    }
    static byte[] encode(CompoundTag t){
        try(var b=new ByteArrayOutputStream()){
            NbtIo.write(t,new DataOutputStream(b));require(b.size()<=98304);return b.toByteArray();
        }catch(IOException e){throw new IllegalStateException(e);}
    }
    static CompoundTag decode(byte[] bytes){
        require(bytes!=null&&bytes.length>0&&bytes.length<=98304);
        try(var in=new DataInputStream(new ByteArrayInputStream(bytes))){
            var t=NbtIo.read(in,NbtAccounter.create(2L<<20));require(in.read()==-1&&t.getIntOr("v",0)==46);
            return t;
        }catch(IOException e){throw new IllegalStateException(e);}
    }
    record State(ItemStack shell,NmsMenuData.Bag bag,List<ItemStack> all,CompoundTag meta,byte[] image){}
    private State state(ItemStack shell,List<ItemStack> all,CompoundTag meta,byte[] image){
        var bag=NmsMenuData.read(shell);
        require(!ArmorFusion.isFused(shell)&&shell.getCount()==1&&bag.slots().stream().allMatch(ItemStack::isEmpty)
            &&bag.revision()<Long.MAX_VALUE&&bag.slots().size()==all.size()&&Set.of(27,36,45,54,63,81).contains(all.size()));
        return new State(shell,bag,all,meta,image);
    }
    State read(ShulkerBoxBlockEntity box){
        var bytes=raw(box);var meta=decode(bytes);var shell=codec.decodeItem(meta.get("shell"));
        var all=new ArrayList<>(copy(box.getContents()));require(all.size()==27);
        for(Tag t:meta.getList("tail").orElseThrow()){
            var c=(CompoundTag)t;
            all.add(c.isEmpty()?ItemStack.EMPTY:codec.decodeItem(c));
        }
        return state(shell,all,meta,bytes);
    }
    ItemStack materialize(State s,List<ItemStack> all){
        var out=s.shell.copy();
        var data=out.get(DataComponents.CUSTOM_DATA).copyTag();
        var header=data.getCompound(NmsMenuData.ROOT_KEY).orElseThrow();
        header.putLong("revision",Math.incrementExact(s.bag.revision()));data.put(NmsMenuData.ROOT_KEY,header);
        out.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        out.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(copy(all)));
        codec.measureItem(out,65536);
        require(same(NmsMenuData.read(out).slots(),all));
        return out;
    }
    byte[] plan(State s,List<ItemStack> all,CompoundTag meta){
        require(all.size()==s.all.size());
        materialize(s,all);
        var tail=new ListTag();
        for(int i=27;i<all.size();i++){
            var item=all.get(i);
            if(!item.isEmpty()){
                require(item.getCount()<=item.getMaxStackSize()&&!NmsMenuData.nestedContainer(item));
                codec.measureItem(item,8192);
            }
            tail.add(item.isEmpty()?new CompoundTag():codec.itemTag(item));
        }
        var out=meta.copy();out.putInt("v",46);out.put("shell",codec.itemTag(s.shell));out.put("tail",tail);
        out.putLong("seq",Math.incrementExact(meta.getLongOr("seq",0)));return encode(out);
    }
    void commit(ShulkerBoxBlockEntity box,State before,List<ItemStack> after,byte[] encoded){
        require(Arrays.equals(raw(box),before.image)&&same(box.getContents(),before.all.subList(0,27)));
        byte[] old=box.persistentDataContainer.get(OLD,PersistentDataType.BYTE_ARRAY);
        // All fallible codec and quota checks ran before any in-world writes. One main-thread BE snapshot.
        try{
            for(int i=0;i<27;i++)if(!ItemStack.matches(before.all.get(i),after.get(i)))box.getContents().set(i,after.get(i).copy());
            if(old!=null)box.persistentDataContainer.remove(OLD);
            box.persistentDataContainer.set(KEY,PersistentDataType.BYTE_ARRAY,encoded);
            if(box.hasLevel())box.setChanged();
            require(Arrays.equals(raw(box),encoded)&&same(box.getContents(),after.subList(0,27)));
        }catch(RuntimeException|LinkageError failed){
            for(int i=0;i<27;i++)box.getContents().set(i,before.all.get(i).copy());
            if(old!=null){box.persistentDataContainer.remove(KEY);box.persistentDataContainer.set(OLD,PersistentDataType.BYTE_ARRAY,old);}
            else if(before.image==null)box.persistentDataContainer.remove(KEY);
            else box.persistentDataContainer.set(KEY,PersistentDataType.BYTE_ARRAY,before.image);
            if(box.hasLevel())box.setChanged();throw failed;
        }
    }
    /** Single-use placement payload, passed directly to the host inside its hand transaction. */
    public record Proxy(ItemStack item,byte[] marker){
        public Proxy{item=item.copy();marker=marker.clone();}
        public ItemStack item(){return item.copy();}
        public byte[] marker(){return marker.clone();}
    }
    public Proxy prepare(ItemStack root,UUID actor){
        var box=new ShulkerBoxBlockEntity(net.minecraft.core.BlockPos.ZERO,net.minecraft.world.level.block.Blocks.SHULKER_BOX.defaultBlockState());
        var head=new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX);
        var bag=NmsMenuData.read(root);
        head.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(copy(bag.slots().subList(0,27))));
        var name=root.get(DataComponents.CUSTOM_NAME);if(name!=null)head.set(DataComponents.CUSTOM_NAME,name);
        box.applyComponentsFromItemStack(head);attach(box,root,actor);
        var bytes=raw(box);var values=new CompoundTag();values.putByteArray(KEY.toString(),bytes);
        var tag=new CompoundTag();tag.put("PublicBukkitValues",values);
        head.set(DataComponents.BLOCK_ENTITY_DATA,TypedEntityData.of(box.getType(),tag));
        return new Proxy(head,bytes);
    }
    public boolean placed(ShulkerBoxBlockEntity box,Proxy expected){
        var head=net.minecraft.core.NonNullList.withSize(27,ItemStack.EMPTY);
        expected.item().get(DataComponents.CONTAINER).copyInto(head);
        return Arrays.equals(raw(box),expected.marker())&&same(head,box.getContents());
    }
    /** The host must replace its sole vanilla shulker drop in place, never spawn an additional item. */
    public ItemStack fromDrop(byte[] snapshot,List<ItemStack> observed,ItemStack drop){
        require(drop.is(net.minecraft.world.item.Items.SHULKER_BOX)&&drop.getCount()==1&&observed.size()==27);
        var contents=drop.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY);require(contents.size()<=27);
        var copy=new ShulkerBoxBlockEntity(net.minecraft.core.BlockPos.ZERO,net.minecraft.world.level.block.Blocks.SHULKER_BOX.defaultBlockState());
        copy.applyComponentsFromItemStack(drop);
        copy.persistentDataContainer.set(KEY,PersistentDataType.BYTE_ARRAY,snapshot.clone());
        return rejoin(copy,observed);
    }
    /** Invoke inside the placement transaction, after stock component application and before consuming the root. */
    public void attach(ShulkerBoxBlockEntity box,ItemStack root,UUID player){
        require(!marked(box)&&!ArmorFusion.isFused(root));
        var bag=NmsMenuData.read(root);require(player!=null&&bag.slots().size()>=27); // authenticated live holder; immutable origin/owner remains in shell
        engine.checkCraftRoot(root,player);
        var shell=root.copy();shell.set(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
        var frame=new CompoundTag();frame.putString("placement",UUID.randomUUID().toString());
        var state=state(shell,copy(bag.slots()),frame,null);
        commit(box,state,state.all,plan(state,state.all,state.meta));
    }
    public UUID id(ShulkerBoxBlockEntity box){return read(box).bag.instance();}
    public boolean pending(ShulkerBoxBlockEntity box){return read(box).meta.contains("intent");}
    /** Under the exclusive break lease, compare native loot head before replacing the host's single drop. */
    public ItemStack rejoin(ShulkerBoxBlockEntity box,List<ItemStack> observedHead){
        var s=read(box);require(!s.meta.contains("intent")&&same(observedHead,s.all.subList(0,27)));
        return materialize(s,s.all);
    }
    boolean allowed(State s,int i,ItemStack item){
        if(s.bag.profile().locked().contains(i))return false;
        if(item.isEmpty())return true;
        var memory=s.bag.profile().remembered().get(i);
        return (memory==null||memory.equals(BuiltInRegistries.ITEM.getKey(item.getItem()).toString()))
            &&engine.acceptable(item)&&!CarriedModules.tokenMarker(item)&&!NmsMenuData.nestedContainer(item);
    }
    /** Transient Paper page. No cache survives the lease. Only the tail lives in the PDC. */
    public final class Tail extends SimpleContainer implements WorldlyContainer {
        final ShulkerBoxBlockEntity box;
        final BooleanSupplier lease;
        State state;
        final int[] indices;
        Tail(ShulkerBoxBlockEntity box,State s,BooleanSupplier lease){
            super(s.all.size()-27);this.box=box;this.lease=lease;state=s;
            indices=java.util.stream.IntStream.range(0,getContainerSize()).toArray();
            for(int i:indices)getItems().set(i,s.all.get(i+27).copy());
        }
        boolean current(){return lease.getAsBoolean()&&Arrays.equals(raw(box),state.image)
            &&same(box.getContents(),state.all.subList(0,27));}
        @Override public boolean stillValid(net.minecraft.world.entity.player.Player p){return current()&&box.stillValid(p);}
        @Override public org.bukkit.Location getLocation(){return box.getLocation();}
        @Override public int[] getSlotsForFace(Direction d){return current()?indices.clone():new int[0];}
        @Override public boolean canPlaceItemThroughFace(int i,ItemStack item,Direction d){return canPlaceItem(i,item)&&box.canPlaceItemThroughFace(0,item,d);}
        @Override public boolean canTakeItemThroughFace(int i,ItemStack item,Direction d){return canTakeItem(this,i,item);}
        @Override public boolean canTakeItem(Container from,int i,ItemStack item){return current()&&!state.bag.profile().locked().contains(i+27);}
        @Override public boolean canPlaceItem(int i,ItemStack item){
            if(!current()||!allowed(state,i+27,item))return false;
            try{var after=new ArrayList<>(state.all);after.set(i+27,item.copyWithCount(item.getMaxStackSize()));plan(state,after,state.meta);return true;}
            catch(RuntimeException invalid){return false;}
        }
        @Override public void setChanged(){
            if(state==null)return;
            require(current());
            var after=new ArrayList<>(state.all);
            for(int i:indices){
                var next=getItem(i);
                if(!ItemStack.matches(state.all.get(27+i),next)){require(allowed(state,27+i,next));after.set(27+i,next.copy());}
            }
            if(!same(after,state.all)){
                byte[] encoded=plan(state,after,state.meta);require(current());
                commit(box,state,after,encoded);state=read(box);
            }
        }
        @Override public ItemStack removeItemNoUpdate(int i){
            var old=super.removeItemNoUpdate(i);if(!old.isEmpty())setChanged();return old;
        }
    }
    public Tail tail(ShulkerBoxBlockEntity box,BooleanSupplier lease){
        var s=read(box);require(!s.meta.contains("intent")&&lease.getAsBoolean());return new Tail(box,s,lease);
    }
}
