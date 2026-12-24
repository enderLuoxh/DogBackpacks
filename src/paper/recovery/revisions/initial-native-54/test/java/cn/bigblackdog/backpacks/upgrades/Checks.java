package cn.bigblackdog.backpacks.upgrades;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.Random;
import static cn.bigblackdog.backpacks.upgrades.PlacementCoordinator.*;

public final class Checks {
    private record Stack(String tag, int count, int max) {}
    private static final UpgradeRules.Stacks<Stack> OPS = new UpgradeRules.Stacks<>() {
        public boolean empty(Stack x){return x==null;}
        public int count(Stack x){return x.count();}
        public int max(Stack x){return x.max();}
        public boolean similar(Stack a,Stack b){return a.tag().equals(b.tag());}
        public Stack withCount(Stack x,int n){return n==0?null:new Stack(x.tag(),n,x.max());}
        public Stack copy(Stack x){return x;}
    };
    private static int accepted;
    private static List<Stack> blank(int count) { return new ArrayList<>(Collections.nCopies(count,null)); }
    private static Stack stone(int n){return new Stack("stone",n,64);}
    private static void check(boolean ok,String name) {
        if (!ok) throw new AssertionError(name);
        accepted++;
    }
    private static int total(List<Stack> s, String key) {
        return s.stream().filter(x->x!=null && x.tag().equals(key)).mapToInt(Stack::count).sum();
    }
    public static void main(String[] args) {
        var before=blank(36); before.set(2,stone(7)); before.set(8,new Stack("bag",1,1));
        var after=new ArrayList<>(before); after.set(2,stone(12)); after.set(3,stone(4));
        var bag=blank(54); bag.set(0,stone(62)); bag.set(1,new Stack("stone:named",25,64));
        var plan=UpgradeRules.nativePickup(OPS,before,after,bag,8,stone(9),9).orElseThrow();
        check(plan.moved()==9,"count");
        check(plan.nextStorage().equals(before),"exact receipt only");
        check(plan.nextBag().get(0).count()==64 && plan.nextBag().get(2).count()==7,"fill existing then empty");
        check(plan.nextBag().get(1).equals(bag.get(1)),"retain components/nonmatching stack");
        check(total(plan.expectedStorage(),"stone")+total(plan.expectedBag(),"stone")
                ==total(plan.nextStorage(),"stone")+total(plan.nextBag(),"stone"),"conservation");
        check(after.get(2).count()==12 && bag.get(0).count()==62,"input snapshots unchanged");
        var unrelated=new ArrayList<>(after);unrelated.set(4,new Stack("gold",1,64));
        check(UpgradeRules.nativePickup(OPS,before,unrelated,bag,8,stone(9),9).isEmpty(),"deny unrelated storage changes");
        check(UpgradeRules.nativePickup(OPS,before,after,bag,8,stone(8),8).isEmpty(),"deny unverified amount");
        var full = new ArrayList<>(Collections.nCopies(27,stone(64)));
        check(UpgradeRules.nativePickup(OPS,before,after,full,8,stone(9),9).isEmpty(),"all-or-nothing full case");
        full.set(0,stone(61));
        var part=UpgradeRules.nativePickup(OPS,before,after,full,8,stone(9),9).orElseThrow();check(part.moved()==3&&total(part.nextStorage(),"stone")==total(after,"stone")-3&&total(part.nextBag(),"stone")==total(full,"stone")+3,"partial capacity only debits the amount actually stored");
        var heldChanged=new ArrayList<>(after); heldChanged.set(8,stone(1));
        check(UpgradeRules.nativePickup(OPS,before,heldChanged,bag,8,stone(9),9).isEmpty(),"deny root slot mutation");
        var bad=blank(27); bad.set(0,stone(65));
        check(UpgradeRules.nativePickup(OPS,before,after,bad,8,stone(9),9).isEmpty(),"reject illegal oversized inventory");
        Random random = new Random(14629);
        for(int j=0;j<120;j++){
            int n = random.nextInt(64)+1, a = random.nextInt(65), b = random.nextInt(65);
            var oldPlayer=blank(36); var newPlayer=blank(36);
            newPlayer.set(5,stone(n)); var content=blank(j%3==0?27:j%3==1?54:81);
            if(a>0)content.set(0,stone(a));
            if(b>0)content.set(8,stone(b));
            var tested=UpgradeRules.nativePickup(OPS,oldPlayer,newPlayer,content,1,stone(n),n).orElseThrow();
            check(total(tested.nextBag(),"stone")==a+b+n && total(tested.nextStorage(),"stone")==0,
                "normal pickup conserves items on three capacities");
        }
        class Backend implements PlacementCoordinator.Port<Stack> {
            UUID actor = UUID.randomUUID(), owner = actor;
            UUID id = UUID.randomUUID();
            List<Stack> data = new ArrayList<>(Collections.nCopies(27,stone(7)));
            long revision; boolean placed, loaded=true, permitted=true, main=true;
            Result forced;
            int calls;
            public boolean mainThread(){return main;}
            public boolean permits(UUID a,Position p,boolean place){return permitted;}
            public boolean isLoaded(Position p){return loaded;}
            public Bag<Stack> inspect(UUID a,int s,Position p,boolean place){
                return placed==place?null:new Bag<>(id,owner,revision,data);
            }
            public Result relocate(UUID a,int s,Position p,boolean place,Bag<Stack> expected,long next){
                calls++;
                if(forced!=null)return forced;
                if(next!=revision+1||!expected.id().equals(id)||!expected.slots().equals(data))return Result.UNCHANGED;
                placed=place; revision=next; return Result.APPLIED;
            }
        }
        Backend port=new Backend();
        var coordinator=new PlacementCoordinator<>(port);
        Position where = new Position(UUID.randomUUID(),4,12,42);
        port.loaded=false;
        check(coordinator.exchange(port.actor,3,where,true)==Result.DENIED && port.calls==0,"unloaded refused");
        port.loaded=true;port.permitted=false;
        check(coordinator.exchange(port.actor,3,where,true)==Result.DENIED && port.calls==0,"claim refusal no transfer");
        port.permitted=true;port.owner=UUID.randomUUID();
        check(coordinator.exchange(port.actor,3,where,true)==Result.DENIED && port.calls==0,"owner mismatch");
        port.owner=port.actor;port.main=false;
        check(coordinator.exchange(port.actor,3,where,true)==Result.DENIED && port.calls==0,"off main refusal");
        port.main=true;port.forced=Result.UNCHANGED;
        check(coordinator.exchange(port.actor,3,where,true)==Result.UNCHANGED && !port.placed && port.revision==0,"rolled back untouched");
        port.forced=Result.QUARANTINED;
        check(coordinator.exchange(port.actor,3,where,true)==Result.QUARANTINED && !port.placed,"uncertain result does not retry");
        port.forced=null;
        check(coordinator.exchange(port.actor,3,where,true)==Result.APPLIED && port.placed && port.revision==1,"place one authority");
        check(coordinator.exchange(port.actor,3,where,true)==Result.DENIED,"second place refused");
        check(coordinator.exchange(port.actor,3,where,false)==Result.APPLIED && !port.placed && port.revision==2
                && port.data.size()==27 && port.data.stream().allMatch(stone(7)::equals),"recover exact bag");
        port.data.add(stone(7));
        check(coordinator.exchange(port.actor,3,where,true)==Result.DENIED,"larger physical bag not truncated");
        journalChecks();
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8).println("SOL_UPGRADES_CHECKS_OK "+accepted);
    }
    private static void journalChecks() {
        class Ticket implements PlacementJournalProtocol.Ticket {
            PlacementJournalProtocol.Seen source=PlacementJournalProtocol.Seen.BEFORE;
            PlacementJournalProtocol.Seen target=PlacementJournalProtocol.Seen.BEFORE;
            PlacementJournalProtocol.Outcome done;
            boolean allow=true, failInstall, failTerminal, failRestore;
            int installs, restores, blocked;
            public PlacementJournalProtocol.Outcome alreadyFinished(){return done;}
            public boolean fencesHeld(){return allow;}
            public PlacementJournalProtocol.Observation durableRead(){return new PlacementJournalProtocol.Observation(source,target);}
            public boolean removeSourceAndVerify(){source=PlacementJournalProtocol.Seen.AFTER;return true;}
            public boolean installTargetAndVerify(){
                installs++;
                if(source!=PlacementJournalProtocol.Seen.AFTER)throw new AssertionError("publish before old authority fenced");
                if(failInstall)return false;
                target=PlacementJournalProtocol.Seen.AFTER;
                return true;
            }
            public boolean restoreSourceAndVerify(){
                restores++;
                if(target!=PlacementJournalProtocol.Seen.BEFORE)throw new AssertionError("restore with live target");
                if(failRestore)return false;
                source=PlacementJournalProtocol.Seen.BEFORE;
                return true;
            }
            public boolean finish(PlacementJournalProtocol.Outcome finalState){if(failTerminal)return false;done=finalState;return true;}
            public void blockForRecovery(){blocked++;}
        }
        var normal=new Ticket();
        check(PlacementJournalProtocol.transfer(()->normal)==PlacementJournalProtocol.Outcome.COMMITTED
                && normal.installs==1 && normal.restores==0,"durable placement order");
        check(PlacementJournalProtocol.recover(normal)==PlacementJournalProtocol.Outcome.COMMITTED
                && normal.installs==1,"restart after committed does not repeat");
        var fail=new Ticket();fail.failInstall=true;
        check(PlacementJournalProtocol.transfer(()->fail)==PlacementJournalProtocol.Outcome.RESTORED
                && fail.restores==1,"target refusals restore original only");
        var midCrash=new Ticket();midCrash.source=PlacementJournalProtocol.Seen.AFTER;
        check(PlacementJournalProtocol.recover(midCrash)==PlacementJournalProtocol.Outcome.RESTORED
                && midCrash.restores==1,"restart between removal and installation");
        var uncertain=new Ticket();uncertain.target=PlacementJournalProtocol.Seen.UNKNOWN;
        check(PlacementJournalProtocol.recover(uncertain)==PlacementJournalProtocol.Outcome.QUARANTINED
                && uncertain.restores==0 && uncertain.blocked==1,"unknown carrier quarantined");
        var noFence=new Ticket();noFence.allow=false;
        check(PlacementJournalProtocol.transfer(()->noFence)==PlacementJournalProtocol.Outcome.QUARANTINED
                && noFence.installs==0,"do not transfer without shared fence");
        var terminal=new Ticket();terminal.failTerminal=true;
        check(PlacementJournalProtocol.transfer(()->terminal)==PlacementJournalProtocol.Outcome.QUARANTINED
                && terminal.restores==0 && terminal.blocked==1,"if marker fails keep both access paths fenced");
        terminal.failTerminal=false;
        check(PlacementJournalProtocol.recover(terminal)==PlacementJournalProtocol.Outcome.COMMITTED
                && terminal.installs==1,"finish terminal marker after restart");
    }
}
