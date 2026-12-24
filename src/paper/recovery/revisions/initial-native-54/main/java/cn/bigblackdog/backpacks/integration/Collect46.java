package cn.bigblackdog.backpacks.integration;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import static cn.bigblackdog.backpacks.integration.Capacity46.*;

/** Only a filter sample, counts and operation metadata. No second material bank or side journal. */
public final class Collect46 {
    final Capacity46 cap;
    Collect46(Capacity46 cap){this.cap=cap;}
    public record Source(UUID id,UUID world,UUID thrower,UUID reserved,double x,double y,double z,ItemStack item){
        public Source{item=item.copy();}
        public ItemStack item(){return item.copy();}
    }
    public record Ticket(UUID op,UUID world,UUID source,UUID owner,UUID bag,long generation,BlockPos pos,
                         int cx,int cz,int original,int remainder,String seal){}
    public enum Next { DEBIT, CREDITED_WAIT_FOR_DISK, RECEIPT_WAIT_FOR_DISK, RELEASE, SETTLED, HOLD }
    public record Disk(UUID world,int cx,int cz,CompoundTag entities,ShulkerBoxBlockEntity persisted){}
    public void filter(ShulkerBoxBlockEntity box,UUID actor,ItemStack sample,BooleanSupplier lease){
        var s=cap.read(box);
        require(actor.equals(s.bag().owner())&&!s.meta().contains("intent")&&lease.getAsBoolean());
        var shell=s.shell().copy();var tag=shell.get(DataComponents.CUSTOM_DATA).copyTag();
        if(sample.isEmpty())tag.remove(FILTER);
        else{
            require(cap.engine.acceptable(sample)&&!CarriedModules.tokenMarker(sample));
            tag.put(FILTER,cap.codec.itemTag(sample.copyWithCount(1)));
        }
        shell.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        var next=new State(shell,s.bag(),s.all(),s.meta(),s.image());
        var data=cap.plan(next,s.all(),s.meta());
        require(lease.getAsBoolean());cap.commit(box,s,s.all(),data);
    }
    ItemStack sample(State s){
        var data=s.shell().get(DataComponents.CUSTOM_DATA).copyTag();
        if(!data.contains(FILTER))return ItemStack.EMPTY;
        var it=cap.codec.decodeItem(data.get(FILTER));require(it.getCount()==1&&cap.engine.acceptable(it)&&!CarriedModules.tokenMarker(it));return it;
    }
    static boolean within(BlockPos p,Source drop){
        double dx=drop.x-p.getX()-.5,dy=drop.y-p.getY()-.5,dz=drop.z-p.getZ()-.5;
        return dx*dx+dy*dy+dz*dz<=25.0;
    }
    record Plan(List<ItemStack> slots,int remaining){}
    Plan plan(State s,ItemStack loot){
        var all=new ArrayList<>(copy(s.all()));int left=loot.getCount();
        // Merge first, then remembered space, then ordinary empty slots. Never change locked slots.
        for(int pass=0;pass<3&&left>0;pass++)for(int i=0;i<all.size()&&left>0;i++){
            var at=all.get(i);
            if(!cap.allowed(s,i,loot))continue;
            if(pass==0?(at.isEmpty()||!ItemStack.isSameItemSameComponents(at,loot)):
                    (!at.isEmpty()||s.bag().profile().remembered().containsKey(i)!=(pass==1)))continue;
            int add=Math.min(left,loot.getMaxStackSize()-at.getCount());
            if(add>0){all.set(i,loot.copyWithCount(at.getCount()+add));left-=add;}
        }
        return new Plan(all,left);
    }
    static String digest(CompoundTag t){
        var canonical=new StringTagVisitor();t.accept(canonical);
        try{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(canonical.build().getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    String inventory(State s,List<ItemStack> items){
        var t=new CompoundTag();t.put("root",cap.codec.itemTag(cap.materialize(s,items)));return digest(t);
    }
    Ticket begin(ShulkerBoxBlockEntity box,UUID world,long generation,Source drop,String claim,BooleanSupplier lease){
        return begin(box,world,generation,drop,claim,"PILOT",lease);
    }
    Ticket begin(ShulkerBoxBlockEntity box,UUID world,long generation,Source drop,String claim,String mode,BooleanSupplier lease){
        require("STANDARD".equals(mode)||"PILOT".equals(mode));
        var s=cap.read(box);var owner=s.bag().owner();var pos=box.getBlockPos();
        require(!s.meta().contains("intent")&&generation>=0&&world.equals(drop.world)&&drop.id!=null
            &&owner.equals(drop.thrower)&&(drop.reserved==null||owner.equals(drop.reserved))
            &&within(pos,drop)&&lease.getAsBoolean()&&cap.engine.acceptable(drop.item));
        var example=sample(s);require(!example.isEmpty()&&ItemStack.isSameItemSameComponents(example,drop.item));
        var result=plan(s,drop.item);require(result.remaining<drop.item.getCount());
        var intent=new CompoundTag();intent.putString("op",UUID.randomUUID().toString());
        require(claim!=null&&!claim.isBlank()&&claim.length()<=192);
        intent.putInt("format",52);intent.putString("mode",mode);intent.putString("claim",claim);
        intent.putString("actor",owner.toString());intent.putString("bag",s.bag().instance().toString());
        intent.putString("placement",s.meta().getString("placement").orElseThrow());
        intent.putDouble("x",drop.x);intent.putDouble("y",drop.y);intent.putDouble("z",drop.z);
        intent.putString("world",world.toString());intent.putString("source",drop.id.toString());
        intent.putLong("generation",generation);intent.putLong("pos",pos.asLong());
        intent.putInt("cx",((int)Math.floor(drop.x))>>4);intent.putInt("cz",((int)Math.floor(drop.z))>>4);
        intent.putInt("count",drop.item.getCount());intent.putInt("left",result.remaining);
        intent.putString("before",inventory(s,s.all()));intent.putString("after",inventory(s,result.slots));
        var m=s.meta().copy();m.put("intent",intent);m.putInt("stage",0);
        var data=cap.plan(s,s.all(),m);
        m.putInt("stage",1);cap.plan(s,result.slots,m);
        m.putInt("stage",2);m.putString("receipt",intent.getString("op").orElseThrow());cap.plan(s,result.slots,m);
        require(lease.getAsBoolean());cap.commit(box,s,s.all(),data);return ticket(box);
    }
    public Ticket ticket(ShulkerBoxBlockEntity box){
        var s=cap.read(box);var i=s.meta().getCompound("intent").orElseThrow();
        var p=BlockPos.of(i.getLong("pos").orElseThrow());require(p.equals(box.getBlockPos()));
        return new Ticket(UUID.fromString(i.getStringOr("op","")),UUID.fromString(i.getStringOr("world","")),
            UUID.fromString(i.getStringOr("source","")),s.bag().owner(),s.bag().instance(),i.getLong("generation").orElseThrow(),
            p,i.getInt("cx").orElseThrow(),i.getInt("cz").orElseThrow(),i.getInt("count").orElseThrow(),i.getInt("left").orElseThrow(),digest(i));
    }
    String recordedMode(ShulkerBoxBlockEntity box,Ticket t){
        context(box,t);
        var i=cap.read(box).meta().getCompound("intent").orElseThrow();
        return i.contains("mode")?i.getString("mode").orElseThrow():"PILOT";
    }
    record Context(String claim,double x,double y,double z,int stage){}
    Context context(ShulkerBoxBlockEntity box,Ticket t){
        require(ticket(box).equals(t));
        var s=cap.read(box);var i=s.meta().getCompound("intent").orElseThrow();
        require(i.getIntOr("format",0)==52&&t.owner.toString().equals(i.getStringOr("actor",""))
            &&t.bag.toString().equals(i.getStringOr("bag",""))
            &&s.meta().getString("placement").orElseThrow().equals(i.getStringOr("placement","")));
        var c=new Context(i.getString("claim").orElseThrow(),i.getDouble("x").orElseThrow(),i.getDouble("y").orElseThrow(),
            i.getDouble("z").orElseThrow(),s.meta().getIntOr("stage",-1));
        require(!c.claim.isBlank()&&c.claim.length()<=192&&c.stage>=0&&c.stage<=2
            &&((int)Math.floor(c.x)>>4)==t.cx&&((int)Math.floor(c.z)>>4)==t.cz
            &&within(t.pos,new Source(t.source,t.world,t.owner,null,c.x,c.y,c.z,sample(s))));
        return c;
    }
    static boolean permitted(Context c,Ticket t,CarriedProtectionDomain.Domain d){
        return d!=null&&d.pickup()&&d.survivalOutsideWarzone()&&d.world().equals(t.world)&&d.claim().equals(c.claim);
    }
    static UUID uuid(CompoundTag e){
        int[] a=e.getIntArray("UUID").orElseThrow();require(a.length==4);
        return new UUID(((long)a[0]<<32)|Integer.toUnsignedLong(a[1]),((long)a[2]<<32)|Integer.toUnsignedLong(a[3]));
    }
    static boolean owns(CompoundTag entity,UUID owner){
        var codec=net.minecraft.core.UUIDUtil.CODEC;
        return entity.contains("Thrower")&&codec.parse(NbtOps.INSTANCE,entity.get("Thrower")).result().filter(owner::equals).isPresent()
            &&(!entity.contains("Owner")||codec.parse(NbtOps.INSTANCE,entity.get("Owner")).result().filter(owner::equals).isPresent());
    }
    // Only a positively verified unchanged source may cancel an unpaid operation.
    boolean cancelUnpaid(ShulkerBoxBlockEntity box,Ticket t,Disk proof,BooleanSupplier live){
        try{
            if(!live.getAsBoolean()||context(box,t).stage()!=0||payment(t,proof,sample(cap.read(box)))!=0
                ||advance(box,t,proof,live)!=Next.DEBIT)return false;
        }catch(RuntimeException unknown){return false;}
        var s=cap.read(box);var meta=s.meta().copy();meta.remove("intent");meta.remove("stage");
        var encoded=cap.plan(s,s.all(),meta);require(live.getAsBoolean());cap.commit(box,s,s.all(),encoded);return true;
    }
    // No inference from missing entities. Even full consumption needs a persisted marker.
    int payment(Ticket t,Disk proof,ItemStack example){
        var data=proof.entities;require(Arrays.equals(data.getIntArray("Position").orElseThrow(),new int[]{t.cx,t.cz}));
        var list=data.getList("Entities").orElseThrow();require(list.size()<=4096);
        int n=0,marks=0,amount=0;boolean released=false,frozen=false;
        for(Tag value:list){
            var entity=(CompoundTag)value;var id=uuid(entity);if(!id.equals(t.op)&&!id.equals(t.source))continue;
            var values=entity.getCompoundOrEmpty("BukkitValues");
            if(id.equals(t.source)){
                require(++n==1&&"minecraft:item".equals(entity.getStringOr("id","")));
                frozen=values.contains("dogbackpacks:frozen46");
                if(!frozen&&t.remainder>0){
                    var current=cap.codec.decodeItem(entity.get("Item"));
                    if(current.getCount()!=t.original||!ItemStack.isSameItemSameComponents(current,example))continue;
                }
            }
            if(id.equals(t.source))require(owns(entity,t.owner));
            var coords=entity.getList("Pos").orElseThrow();require(coords.size()==3);
            var point=new Source(id,t.world,t.owner,null,coords.getDouble(0).orElseThrow(),coords.getDouble(1).orElseThrow(),coords.getDouble(2).orElseThrow(),example);
            require(within(t.pos,point)&&((int)Math.floor(point.x)>>4)==t.cx&&((int)Math.floor(point.z)>>4)==t.cz);
            if(id.equals(t.op)){
                if(values.contains("dogbackpacks:released52")){
                    require(t.seal.equals(values.getStringOr("dogbackpacks:released52","")));released=true;
                }
                require(++marks==1&&"minecraft:marker".equals(entity.getStringOr("id",""))
                    &&t.seal.equals(entity.getCompoundOrEmpty("BukkitValues").getStringOr("dogbackpacks:collector_receipt","")));
            }else{
                if(frozen)require(t.op.toString().equals(values.getStringOr("dogbackpacks:frozen46","")));
                var item=cap.codec.decodeItem(entity.get("Item"));
                require(!item.isEmpty()&&ItemStack.isSameItemSameComponents(item,example));amount=item.getCount();
            }
        }
        if(marks==1&&released&&!frozen&&(t.remainder>0||n==0))return 2;
        if(marks==0&&n==1&&!frozen&&amount==t.original)return 0;
        if(marks==1&&!released&&(t.remainder==0?n==0:frozen&&n==1&&amount==t.remainder))return 1;
        return -1;
    }
    public Disk evidence(Ticket t,NativeChunkRead46.Snap target,NativeChunkRead46.Snap source,net.minecraft.core.HolderLookup.Provider look){
        var chunk=target.disk();
        require(t.world.equals(target.world())&&t.world.equals(source.world())&&source.cx()==t.cx&&source.cz()==t.cz
            &&target.cx()==(t.pos.getX()>>4)&&target.cz()==(t.pos.getZ()>>4)
            &&chunk.getInt("xPos").orElseThrow()==target.cx()&&chunk.getInt("zPos").orElseThrow()==target.cz());
        ShulkerBoxBlockEntity saved=null;
        for(Tag tag:chunk.getList("block_entities").orElseThrow()){
            var tile=(CompoundTag)tag;
            if(tile.getInt("x").orElseThrow()!=t.pos.getX()||tile.getInt("y").orElseThrow()!=t.pos.getY()
                ||tile.getInt("z").orElseThrow()!=t.pos.getZ())continue;
            require(saved==null&&"minecraft:shulker_box".equals(tile.getStringOr("id","")));
            saved=(ShulkerBoxBlockEntity)net.minecraft.world.level.block.entity.BlockEntity.loadStatic(t.pos,
                net.minecraft.world.level.block.Blocks.SHULKER_BOX.defaultBlockState(),tile,look);
        }
        require(saved!=null);
        return new Disk(t.world,t.cx,t.cz,source.disk(),saved);
    }
    /** Call only with detached evidence returned from the actual region queue after flush. */
    public Next advance(ShulkerBoxBlockEntity box,Ticket t,Disk proof,BooleanSupplier lease){
        try{
            require(lease.getAsBoolean()&&proof.persisted!=box&&proof.world.equals(t.world)&&proof.cx==t.cx&&proof.cz==t.cz
                &&t.equals(ticket(box))&&t.equals(ticket(proof.persisted)));
            context(box,t);
            var s=cap.read(box);var saved=cap.read(proof.persisted);
            require(s.meta().equals(saved.meta())&&same(saved.all(),s.all()));
            var intent=s.meta().getCompound("intent").orElseThrow();var stage=s.meta().getIntOr("stage",-1);
            require((stage==0||stage==1||stage==2)&&inventory(s,s.all()).equals(intent.getStringOr(stage==0?"before":"after","")));
            var item=sample(s);int pay=payment(t,proof,item);
            if(pay==0&&stage==0&&lease.getAsBoolean())return Next.DEBIT;
            if(stage==2){
                require(t.op.toString().equals(s.meta().getStringOr("receipt",""))&&(pay==1||pay==2));
                if(pay==1)return Next.RELEASE;
                var finalMeta=s.meta().copy();finalMeta.remove("intent");finalMeta.remove("stage");
                var bytes=cap.plan(s,s.all(),finalMeta);require(lease.getAsBoolean());cap.commit(box,s,s.all(),bytes);
                return Next.SETTLED;
            }
            require(pay==1);
            var meta=s.meta().copy();List<ItemStack> after=s.all();
            if(stage==0){
                var next=plan(s,item.copyWithCount(t.original));after=next.slots;
                require(next.remaining==t.remainder&&inventory(s,after).equals(intent.getStringOr("after","")));meta.putInt("stage",1);
            }else{
                meta.putInt("stage",2);meta.putString("receipt",t.op.toString());
            }
            var encoded=cap.plan(s,after,meta);require(lease.getAsBoolean());cap.commit(box,s,after,encoded);
            return stage==0?Next.CREDITED_WAIT_FOR_DISK:Next.RECEIPT_WAIT_FOR_DISK;
        }catch(RuntimeException|LinkageError unavailable){return Next.HOLD;}
    }
}
