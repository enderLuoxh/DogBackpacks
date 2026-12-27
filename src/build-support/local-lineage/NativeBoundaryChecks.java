package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.persistence.*;
import org.bukkit.persistence.PersistentDataType;
import static cn.bigblackdog.backpacks.integration.GroundHopper65Core.*;
import static cn.bigblackdog.backpacks.integration.OriginalGroundBody56.*;
/** Synthetic ownership, real region payload codec, native hopper slots and Paper PDC;
 * not a live ServerLevel save or a player session. */
final class NativeBoundaryChecks extends Conservation {
    static final BlockPos HP=new BlockPos(2,64,2);
    static final Site site=new Site(player,HP.above());
    static final UUID place=new UUID(1,7);
    static int checks; static net.minecraft.core.HolderLookup.Provider registries;
    static void expect(boolean b,String why){checks++;check(b,why);}
    static final class Physical implements Port {
        final HopperBlockEntity tile=new HopperBlockEntity(HP,Blocks.HOPPER.defaultBlockState());
        final CraftPersistentDataContainer pdc=new CraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());
        final OriginalGroundBody56 bodies=new OriginalGroundBody56(nbt);
        final Paint paint;
        int checks,writeCount,failAfter; boolean dirty;
        Physical(ItemStack root){
            var tier=NmsMenuData.read(root).profile().tier();
            paint=new Paint(tier,0,1,2,"dogbackpacks:placed_"+tier.name().toLowerCase(Locale.ROOT));
            pdc.set(site.key(),PersistentDataType.BYTE_ARRAY,bytes(root));
        }
        byte[] bytes(ItemStack root){return bodies.bytes(new Body(site,paint,place,root));}
        ItemStack item(){return bodies.read(root(),site,paint).root();}
        public byte[] root(){return pdc.get(site.key(),PersistentDataType.BYTE_ARRAY);}
        public List<ItemStack> hopper(){return tile.getContents();}
        public boolean jointLease(){checks++;return true;}
        public void applyHopper(List<ItemStack> s){writeCount++;for(int i=0;i<5;i++)tile.getContents().set(i,s.get(i).copy());}
        public void applyRoot(byte[] r){if(failAfter-->0)throw new IllegalStateException("injected");writeCount++;pdc.set(site.key(),PersistentDataType.BYTE_ARRAY,r);}
        public void markSharedChunk(){dirty=true;}
        Commit transfer(){
            var route=GroundHopper65Core.route(new Endpoint(player,HP),new Endpoint(player,HP.above()),Flow.OUT,Direction.DOWN);
            var plan=GroundHopper65Core.plan(route,item(),hopper(),1,64,i->true,x->true).orElseThrow();
            return NativeHopperBoundary.commit(nbt,this,plan,root(),bytes(plan.afterRoot()),route);
        }
    }
    static int total(ItemStack x){return NmsMenuData.read(x).slots().stream().filter(i->i.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum();}
    static ItemStack deposit() {
        var raw=new Slots();raw.a[0]=NmsMenuData.create(MenuRules.Tier.GOLD,player,UUID.randomUUID());
        var st=openStorage(raw);var s=open(st);raw.hand=new ItemStack(Items.APPLE,11);
        expect(engine.cursor(s,st,s.revision(),req(true,3),false,ItemStack.EMPTY,raw.hand.copy()).ok(),"deposit");
        engine.close(s);return raw.a[0].copy();
    }
    static int take(ItemStack x, boolean ok){
        var raw=new Slots();raw.a[0]=x.copy();var st=openStorage(raw);var s=open(st);
        var result=engine.submit(s,st,s.revision(),req(true,3));engine.close(s);
        expect(result.ok()==ok,"menu take: "+result.refusal()+" "+result.detail());return raw.count();
    }
        static void saveChunkParts(Physical g)throws Exception {
        var doc=new CompoundTag();doc.put("tile",g.tile.saveWithFullMetadata(registries));doc.put("pdc",g.pdc.toTagCompound());
        NbtIo.write(doc,dir.resolve("chunk-parts.nbt"));
    }
    static void verifyChunkParts()throws Exception {
        var doc=NbtIo.read(dir.resolve("chunk-parts.nbt"));
        var tile=(HopperBlockEntity)net.minecraft.world.level.block.entity.BlockEntity.loadStatic(HP,Blocks.HOPPER.defaultBlockState(),doc.getCompoundOrEmpty("tile"),registries);
        expect(tile!=null && tile.getContents().get(0).is(Items.APPLE)&&tile.getContents().get(0).getCount()==1,"restarted actual tile NBT");
        var pdc=new CraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());pdc.putAll(doc.getCompoundOrEmpty("pdc"));
        var fresh=new Physical(load("afterhopper"));var saved=fresh.bodies.read(pdc.get(site.key(),PersistentDataType.BYTE_ARRAY),site,fresh.paint).root();
        expect(ItemStack.matches(saved,fresh.item())&&total(saved)==10,"restarted Paper PDC body");
    }
    static void prepare()throws Exception {
        var x=deposit();save("stale",x);expect(take(x,true)==11,"pay once");
        save("legit",deposit());save("rollback",deposit());
    }
    static void resume()throws Exception {
        var stale=new Physical(load("stale"));expect(stale.transfer()==Commit.STALE,"reject prior generation");
        expect(stale.writeCount==0&&stale.hopper().get(0).isEmpty()&&total(stale.item())==11,"unchanged stale physical");
        var normal=new Physical(load("legit"));expect(normal.transfer()==Commit.MOVED&&normal.dirty,"real hopper transfer");
        expect(normal.hopper().get(0).getCount()==1&&total(normal.item())==10,"post-read");
        save("afterhopper",normal.item());saveChunkParts(normal);
        var rollback=new Physical(load("rollback"));rollback.failAfter=1;
        expect(rollback.transfer()==Commit.RESTORED,"native rollback");
        expect(total(rollback.item())==11&&rollback.hopper().get(0).isEmpty()&&take(rollback.item(),true)==11,"ticket released after restored");
    }
    static void reopen()throws Exception{
        verifyChunkParts();expect(take(load("afterhopper"),true)==10,"menu reopens latest 10");
        expect(take(load("legit"),false)==0,"old hopper source cannot repay");
        var truth=new Physical(load("afterhopper"));expect(truth.transfer()==Commit.STALE&&truth.writeCount==0,"no duplicate peer debit");
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var regs=VanillaRegistries.createWorldLookup();registries=regs;
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        dir=Path.of(args[1]);System.setProperty("dogbackpacks.offline.journal",dir.toString());
        nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,regs));fusion=new ArmorFusion(nbt,new byte[32]);
        engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
        Class.forName("cn.bigblackdog.backpacks.integration.GroundHopper65Native",false,NativeBoundaryChecks.class.getClassLoader());
        switch(args[0]){case "prepare"->{prepare();LegacyBoundaryChecks.run(false);NativePlayerCutChecks.run(false);FirstUseChecks.run(false);PendingRecoveryChecks.run(false);RangeBoundaryChecks.run(false);PrinterNativeChecks.run(false); }case "resume"->resume();case "reopen"->{reopen();LegacyBoundaryChecks.run(true);NativePlayerCutChecks.run(true);FirstUseChecks.run(true);PendingRecoveryChecks.run(true);RangeBoundaryChecks.run(true);PrinterNativeChecks.run(true); }default->throw new AssertionError();}
        System.out.println("PASS "+args[0]+" checks="+checks);
    }
}
