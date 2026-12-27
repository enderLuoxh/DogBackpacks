package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.*;
import net.minecraft.world.item.*;
import java.util.*;
final class PendingRecoveryChecks extends Conservation {
    static void run(boolean restart)throws Exception{
        String origin="player:"+player+":0";var regs=NativeBoundaryChecks.registries;
        for(String cut:List.of("reserved","paid","mixed","old-dispatched")){
            var file=dir.resolve("cut-"+cut+".nbt");
            if(!restart){
                var p=new NativePlayerCutChecks.PlayerStorage();p.set(0,NativeBoundaryChecks.deposit());var before=p.get(0);
                var old=NmsMenuData.read(before);var slots=new ArrayList<>(old.slots());slots.set(3,ItemStack.EMPTY);
                var next=NmsMenuData.reencode(before,old.revision()+1,slots);
                var priorPeers=FirstUseChecks.peers(p);
                var post=new ArrayList<>(priorPeers);post.set(1,new ItemStack(Items.APPLE,11));
                FirstUseReferences.bindForMutation(nbt,before);var journal=MenuJournal.begin(nbt,before,next);
                var receipt=NativeCuts.prepare(journal,nbt,before,next,origin,priorPeers,post);
                if(!cut.equals("reserved"))NativeCuts.dispatch(receipt);
                if(cut.equals("paid")||cut.equals("mixed"))p.set(0,next);
                if(cut.equals("paid"))p.set(1,new ItemStack(Items.APPLE,11));
                // Simulates the process stopping with the durable ticket in that phase.
                p.saveInv(file,regs);save("cut-prior-"+cut,before);
            }else{
                var p=NativePlayerCutChecks.PlayerStorage.loadInv(file,regs);var current=p.get(0);
                NativeBoundaryChecks.expect(NativeCuts.recover(nbt,"other",current,FirstUseChecks.peers(p))==NativeCuts.Recovery.UNRELATED,"must never act on another participant");
                var result=NativeCuts.recover(nbt,origin,current,FirstUseChecks.peers(p));
                switch(cut){
                    case "reserved" -> {
                        NativeBoundaryChecks.expect(result==NativeCuts.Recovery.UNDISPATCHED_ABORTED&&p.apples()==0,"provably undelivered ticket not canceled");
                        NativeBoundaryChecks.expect(NativePlayerCutChecks.withdraw(p).ok()&&p.apples()==11,"recovered ordinary bag could not pay once");
                    }
                    case "paid" -> {
                        NativeBoundaryChecks.expect(result==NativeCuts.Recovery.DURABLY_APPLIED&&p.apples()==11,"persisted pair must not be replayed");
                        var ali=FirstUseReferences.read(nbt,load("cut-prior-"+cut));NativeBoundaryChecks.expect(ali.usable()&&NativeBoundaryChecks.total(ali.bag())==0,"old alias became a second inventory");
                    }
                    default -> {
                        NativeBoundaryChecks.expect(result==NativeCuts.Recovery.AMBIGUOUS&&p.apples()==0,"mixed/possibly escaped state fabricated payment");
                        NativeBoundaryChecks.expect(NativeCuts.recover(nbt,origin,current,FirstUseChecks.peers(p))==NativeCuts.Recovery.AMBIGUOUS,"ambiguous originals not retained");
                    }
                }
            }
        }
    }
}
