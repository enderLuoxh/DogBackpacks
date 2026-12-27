package cn.bigblackdog.backpacks.integration;
import static cn.bigblackdog.backpacks.integration.LegacySnapshotAdmission.*;
import cn.bigblackdog.backpacks.menu.*;
import net.minecraft.world.item.*;
import java.util.*;
final class LegacyBoundaryChecks extends Conservation {
    static final Set<String> required=Set.of("players","chunk-and-ent","warzone-restorable");
    static final UUID epoch=new UUID(4,8);
    static List<Slice> inputs(ItemStack primary, ItemStack other){
        return List.of(new Slice(epoch,"players",true,List.of(new Located("slot",primary))),
                       new Slice(epoch,"chunk-and-ent",true,other==null?List.of():List.of(new Located("anchor",other))),
                       new Slice(epoch,"warzone-restorable",true,List.of()));
    }
    static void run(boolean reload)throws Exception{
        for(int format=1;format<=2;format++)for(boolean fused:List.of(false,true)){
            String key="old-"+format+"-"+fused;
            if(!reload){
                var root=CrossPath.legacy(format,NmsMenuData.create(MenuRules.Tier.LEATHER,player,UUID.randomUUID()));
                var id=NmsMenuData.read(root).instance();var carrier=fused?fusion.combine(new ItemStack(Items.LEATHER_CHESTPLATE),root):root;
                var original=root.copy();var list=inputs(carrier,root);
                try { inspect(epoch,required,list.subList(0,2),fusion);throw new AssertionError("accepted incomplete snapshot"); }
                catch(IllegalArgumentException expected){}
                // Explicit disagreement must not create a row and cannot overwrite the declared balance.
                var fork=NmsMenuData.reencode(root,8,NmsMenuData.read(root).slots());
                var conflicting=inspect(epoch,required,inputs(carrier,fork),fusion);
                NativeBoundaryChecks.expect(conflicting.disputed().contains(id)&&install(conflicting,id,dir,nbt)==Admission.CONFLICT,"divergent source was not isolated");
                var proof=inspect(epoch,required,list,fusion);
                NativeBoundaryChecks.expect(proof.compatible().size()==1&&proof.disputed().isEmpty(),"identical physical copies coalesce");
                NativeBoundaryChecks.expect(install(proof,id,dir,nbt)==Admission.ENROLLED&&install(proof,id,dir,nbt)==Admission.EXISTING,"idempotent legacy admission");
                NativeBoundaryChecks.expect(ItemStack.matches(root,original),"migration modified physical carrier");
                save(key,carrier);
            }else{
                var carrier=load(key);var old=bag(carrier);
                var raw=new Slots();raw.a[0]=carrier.copy();var st=openStorage(raw);var session=open(st);
                NativeBoundaryChecks.expect(engine.submit(session,st,session.revision(),req(true,3)).ok(),"normal nonempty legacy cannot withdraw");engine.close(session);
                NativeBoundaryChecks.expect(raw.count()==11,"legacy payout");CrossPath.verifyOther(bag(raw.a[0]),old);
                var proof=inspect(epoch,required,inputs(carrier,null),fusion);
                NativeBoundaryChecks.expect(install(proof,NmsMenuData.read(old).instance(),dir,nbt)==Admission.CONFLICT,"cannot rewind an active row to migration");
                NativeBoundaryChecks.expect(NativeBoundaryChecks.take(carrier,false)==0,"second identical historical copy paid again");
            }
        }
    }
}
