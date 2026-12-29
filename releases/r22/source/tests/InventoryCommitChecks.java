package cn.bigblackdog.backpacks.integration;

import java.io.*;
import java.nio.file.*;
import java.nio.channels.FileChannel;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import org.bukkit.craftbukkit.CraftRegistry;
import cn.bigblackdog.backpacks.menu.*;
import static cn.bigblackdog.backpacks.integration.InventoryCommit.*;
import static cn.bigblackdog.backpacks.integration.InventoryCommit.Result.*;

// Only a test host. One file contains the complete physical world of each independent case.
// No inventory journal, secondary balance, player save, world chunk, or server signing key.
final class InventoryCommitChecks {
    static final UUID PLAYER=new UUID(0,101), WORLD=new UUID(0,102), PLACEMENT=new UUID(0,103);
    static final Site HAND=new Site(Kind.HAND,PLAYER,0), CHEST=new Site(Kind.CHEST,PLAYER,38),
        GROUND=new Site(Kind.GROUND,PLACEMENT,36);
    static final int SHELL=37,HOPPER=38,ENTITY=43;
    static final int[] MENU=java.util.stream.IntStream.range(0,37).toArray();
    static final int[] PIPE={38,39,40,41,42};
    static BackpackNbt nbt;
    static ArmorFusion fusion;
    static InventoryCommit tx;
    static int checks;
    static void ok(boolean b,String where){ checks++; if(!b)throw new AssertionError(where); }
    static void expect(Result got,Result expected){ok(got==expected,got+" vs "+expected);}
    static MenuRules.Request request(boolean top,int at){
        return new MenuRules.Request(top?MenuRules.Action.TAKE:MenuRules.Action.DEPOSIT,at,false,MenuRules.Filter.ALL,"");
    }
    static ItemStack apple(int n){return new ItemStack(Items.APPLE,n);}
    static ItemStack unwrap(ItemStack x){return ArmorFusion.isFused(x)?fusion.bag(x):x;}
    static NmsMenuData.Bag read(Image x){return NmsMenuData.read(unwrap(x.carrier()));}
    static int total(List<ItemStack> items){
        return items.stream().filter(s->s.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum();
    }
    static ItemStack initial(int fmt,boolean fused){
        UUID id=new UUID(fmt,fused?2:1);
        var slots=new ArrayList<>(Collections.nCopies(27,ItemStack.EMPTY));
        slots.set(3,apple(11));slots.set(26,new ItemStack(Items.STONE,4));
        var bag=new ItemStack(Items.LEATHER);
        bag.set(DataComponents.MAX_STACK_SIZE,1);
        var tag=new CompoundTag();tag.putInt("format",fmt);tag.putString("instance",id.toString());
        tag.putString("owner",PLAYER.toString());tag.putInt("slots",27);tag.putLong("revision",7L);
        if(fmt>=2){
            tag.putString("tier",fmt==2?"SMALL":"LEATHER");tag.putString("color","UNDYED");
            tag.putIntArray("locked",new int[0]);tag.put("memory",new CompoundTag());
        }
        var ext=new CompoundTag();ext.put(NmsMenuData.ROOT_KEY,tag);ext.putString("foreign","retain");
        bag.set(DataComponents.CUSTOM_DATA,CustomData.of(ext));
        bag.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(slots));
        return fused?fusion.combine(new ItemStack(Items.LEATHER_CHESTPLATE),bag):bag;
    }
    enum Fault { NONE, BEFORE, AFTER, UNKNOWN }
    static final class World {
        final Path file;
        Fault fault=Fault.NONE;
        boolean unavailable;
        World(Path file){this.file=file;}
        void create(ItemStack carrier)throws IOException{
            ok(!Files.exists(file),"fresh fixture only");
            var peers=new ArrayList<>(Collections.nCopies(44,ItemStack.EMPTY));
            peers.set(ENTITY,apple(2));
            peers.set(22,new ItemStack(Items.MUSIC_DISC_CAT));
            peers.set(23,CarriedModules.token(CarriedModules.Kind.PICKUP));
            var route=BackpackRecipes.Route.COPPER;
            var bill=new LinkedHashMap<Item,Integer>();
            for(String row:route.rows)for(char c:row.toCharArray())
                if(c=='X'||c=='T')bill.merge(route.ingredient(c),1,Integer::sum);
            int pos=24;
            for(var part:bill.entrySet())peers.set(pos++,new ItemStack(part.getKey(),part.getValue()));
            save(new Image(HAND,carrier,peers));
        }
        // Atomic replace is the only commit point. A real host must supply its own equivalent.
        void save(Image x)throws IOException{
            Path staging=Files.createTempFile(file.getParent(),"write-",".tmp");
            try(var channel=FileChannel.open(staging,StandardOpenOption.WRITE);
                var out=new DataOutputStream(java.nio.channels.Channels.newOutputStream(channel))){
                out.writeInt(List.of(HAND,CHEST,GROUND).indexOf(x.site()));
                var all=new ArrayList<>(x.peers());all.add(x.carrier());
                while(all.size()<72)all.add(ItemStack.EMPTY);
                for(int i:new int[]{0,36}){
                    var bytes=nbt.encodeInventory(all.subList(i,i+36),1048576);
                    out.writeInt(bytes.length);out.write(bytes);
                }
                out.flush();channel.force(true);
            }
            Files.move(staging,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }
        synchronized Image load()throws IOException{
            if(unavailable)throw new IOException("unavailable");
            try(var in=new DataInputStream(Files.newInputStream(file))){
                var site=List.of(HAND,CHEST,GROUND).get(in.readInt());
                var all=new ArrayList<ItemStack>();
                for(int i=0;i<2;i++){
                    int n=in.readInt();if(n<=0||n>1048576)throw new IOException("invalid length");
                    all.addAll(nbt.decodeInventory(in.readNBytes(n),1048576));
                }
                return new Image(site,all.get(44),all.subList(0,44));
            }
        }
        Host bind(int... selection){
            var keys=selection.clone();
            return new Host(){
                Image select(Image x){
                    var src=x.peers();
                    return new Image(x.site(),x.carrier(),Arrays.stream(keys).mapToObj(src::get).toList());
                }
                public Image read()throws IOException{return select(load());}
                public boolean compareAndPublish(Image expected,Image next)throws IOException{
                    synchronized(World.this){
                        var x=load();
                        if(!select(x).matches(expected))return false;
                        if(next.site().equals(HAND)&&!x.peers().get(0).isEmpty())return false;
                        var peers=new ArrayList<>(x.peers());var delta=next.peers();
                        for(int i=0;i<keys.length;i++)peers.set(keys[i],delta.get(i));
                        var f=fault;fault=Fault.NONE;
                        if(f==Fault.BEFORE)throw new IOException("before commit point");
                        save(new Image(next.site(),next.carrier(),peers));
                        if(f==Fault.UNKNOWN)unavailable=true;
                        if(f==Fault.AFTER||f==Fault.UNKNOWN)throw new IOException("ack lost");
                        return true;
                    }
                }
            };
        }
        void balance(int version,int inside)throws IOException{
            var x=load();var b=read(x);
            ok(b.revision()==version,"revision "+b.revision()+" expected "+version);
            ok(total(b.slots())==inside,"inside "+total(b.slots())+" vs "+inside);
            ok(inside+total(x.peers())==13,"global count");
            ok(b.slots().get(26).is(Items.STONE)&&b.slots().get(26).getCount()==4,"last slot retained");
            ok(unwrap(x.carrier()).get(DataComponents.CUSTOM_DATA).copyTag().getStringOr("foreign","").equals("retain"),"foreign preserved");
        }
    }
    static GroundHopper65Core.Route route(boolean pull){
        var h=new GroundHopper65Core.Endpoint(WORLD,new BlockPos(2,64,2));
        var bag=new GroundHopper65Core.Endpoint(WORLD,new BlockPos(2,pull?65:63,2));
        return GroundHopper65Core.route(h,bag,pull?GroundHopper65Core.Flow.OUT:GroundHopper65Core.Flow.IN,Direction.DOWN);
    }
    static Result pipe(Host host,Image before,boolean pull){
        return tx.hopper(host,before,route(pull),1,64,i->true);
    }
    static Result radius(Host host,Image before){
        var b=read(before);
        var t=new GroundRadius62Core.Target(WORLD,PLAYER,b.instance(),PLACEMENT,b.revision(),2,65,2,"fixture");
        var origin=new GroundRadius62Core.Origin(WORLD,PLAYER,null,new UUID(0,55),
            GroundRadius62Core.SourceKind.OWNER_THROW,true,2.5,65.5,2.5);
        return tx.radius(host,before,t,origin,new GroundRadius62Core.Filter(true,List.of()));
    }
    static void exercise(Path path,int format,boolean fused,boolean restart)throws Exception{
        World world=new World(path);
        var menu=world.bind(MENU);var move=world.bind(SHELL);var hopper=world.bind(PIPE);var nearby=world.bind(ENTITY);
        var original=initial(format,fused);var id=NmsMenuData.read(unwrap(original)).instance();
        if(!restart){
            world.create(original);world.balance(7,11);
            var first=menu.read();
            var fork=unwrap(original);
            var altered=new ArrayList<>(NmsMenuData.read(fork).slots());
            altered.set(3,apple(12));fork.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(altered));
            if(fused)fork=fusion.combine(fusion.armor(original),fork);
            var divergent=new Image(HAND,fork,first.peers());
            ok(read(divergent).revision()==7&&read(divergent).instance().equals(id),"same version fork");
            expect(tx.menu(menu,divergent,PLAYER,7,request(true,3)),STALE);
            world.balance(7,11);
            var stalePeers=new ArrayList<>(first.peers());
            stalePeers.set(5,new ItemStack(Items.DIAMOND));
            expect(tx.menu(menu,new Image(HAND,original,stalePeers),PLAYER,7,request(true,3)),STALE);
            world.balance(7,11);
            world.fault=Fault.BEFORE;
            expect(tx.menu(menu,first,PLAYER,7,request(true,3)),UNCHANGED);world.balance(7,11);
            world.fault=Fault.AFTER;
            expect(tx.menu(menu,first,PLAYER,7,request(true,3)),COMMITTED);world.balance(8,0);
            expect(tx.menu(menu,first,PLAYER,7,request(true,3)),STALE);
            var posted=menu.read();int from=-1;
            for(int i=0;i<36;i++)if(posted.peers().get(i).is(Items.APPLE))from=i;
            ok(from>=0,"pickup source");expect(tx.pickup(menu,posted,PLAYER,from,3),COMMITTED);
            world.balance(9,11);
            expect(tx.move(move,move.read(),CHEST,fused),COMMITTED);world.balance(10,11);
            expect(tx.move(move,move.read(),GROUND,false),COMMITTED);world.balance(11,11);
            var before=hopper.read();
            world.fault=Fault.UNKNOWN;
            expect(pipe(hopper,before,true),INDETERMINATE);
            world.unavailable=false;world.balance(12,10);
            expect(pipe(hopper,before,true),STALE);
            expect(tx.menu(menu,first,PLAYER,7,request(true,3)),STALE);
            world.balance(12,10);
        }else{
            world.balance(12,10);
            var raw=menu.read();
            var old=new Image(HAND,original,raw.peers());
            expect(tx.menu(menu,old,PLAYER,7,request(true,3)),STALE);
            var stale=hopper.read();
            var shown=read(raw).slots().get(3);
            expect(tx.click(menu,raw,PLAYER,12,request(true,3),false,shown,ItemStack.EMPTY),COMMITTED);
            world.balance(13,0);
            expect(pipe(hopper,stale,true),STALE);
            var current=menu.read();
            expect(tx.click(menu,current,PLAYER,13,request(true,3),false,ItemStack.EMPTY,current.peers().get(36)),COMMITTED);
            world.balance(14,10);
            var entity=nearby.read();
            expect(radius(nearby,entity),COMMITTED);world.balance(15,12);
            expect(radius(nearby,entity),STALE);
            expect(pipe(hopper,hopper.read(),false),COMMITTED);world.balance(16,13);
            expect(tx.move(move,move.read(),HAND,fused),COMMITTED);world.balance(17,13);
            ok(ArmorFusion.isFused(world.load().carrier())==fused,"carrier restored");
            if(fused)ok(ItemStack.matches(fusion.armor(world.load().carrier()),fusion.armor(original)),"armor retained");
            ok(world.load().peers().get(SHELL).isEmpty(),"no extra armor");
            expect(pipe(hopper,stale,true),STALE);world.balance(17,13);
            var disc=PortableDiscSlot.Change.store(22,menu.read().peers().get(22));
            expect(tx.disc(menu,menu.read(),PLAYER,17,disc,()->false),REJECTED);
            world.balance(17,13);
            expect(tx.disc(menu,menu.read(),PLAYER,17,disc,()->true),COMMITTED);
            world.balance(18,13);
            ok(PortableDiscSlot.read(unwrap(world.load().carrier()),nbt).is(Items.MUSIC_DISC_CAT),"stored disc");
            ok(world.load().peers().get(22).isEmpty(),"paid disc");
            expect(tx.disc(menu,menu.read(),PLAYER,18,PortableDiscSlot.Change.take(),()->true),COMMITTED);
            world.balance(19,13);
            ok(world.load().peers().stream().filter(x->x.is(Items.MUSIC_DISC_CAT)).mapToInt(ItemStack::getCount).sum()==1,"disc once");
            var install=CarriedModules.Change.install(0,23,menu.read().peers().get(23));
            expect(tx.module(menu,menu.read(),PLAYER,19,install,()->true),COMMITTED);
            world.balance(20,13);
            ok(world.load().peers().get(23).isEmpty(),"paid token");
            expect(tx.module(menu,menu.read(),PLAYER,20,CarriedModules.Change.remove(0),()->true),COMMITTED);
            world.balance(21,13);
            ok(world.load().peers().stream().filter(CarriedModules::tokenMarker).mapToInt(ItemStack::getCount).sum()==1,"token once");
            expect(tx.upgrade(menu,menu.read(),PLAYER,21,CapacityRecipes.COPPER,()->true),fused?REJECTED:COMMITTED);
            world.balance(fused?21:22,13);
            ok(read(world.load()).profile().tier()==(fused?MenuRules.Tier.LEATHER:MenuRules.Tier.COPPER),"tier");
            ok(world.load().peers().get(24).isEmpty()!=fused,"charged only for real upgrade");
        }
        ok(read(world.load()).instance().equals(id),"same id");
        System.out.println("PASS format="+format+" fused="+fused+" restart="+restart+" revision="+read(world.load()).revision()+" total=13");
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var regs=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,regs));fusion=new ArmorFusion(nbt,new byte[32]);
        var engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
        tx=new InventoryCommit(engine,fusion,nbt);
        for(int f=1;f<=3;f++)for(boolean fused:new boolean[]{false,true})
            exercise(Path.of(args[1],f+"-"+fused+".bin"),f,fused,args[0].equals("restart"));
        System.out.println("PASS checks="+checks);
    }
}
