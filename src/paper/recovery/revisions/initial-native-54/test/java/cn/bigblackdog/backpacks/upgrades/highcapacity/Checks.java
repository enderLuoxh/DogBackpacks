package cn.bigblackdog.backpacks.upgrades.highcapacity;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.*;

public final class Checks {
    private static int checks;
    private static void ok(boolean x,String label){if(!x)throw new AssertionError(label);checks++;}
    private static List<Stack> slots(int n){return new ArrayList<>(Collections.nCopies(n,Stack.EMPTY));}
    private static Stack iron(int n){return new Stack("minecraft:iron_ingot","",n,64);}
    private static Stack named(int n){return new Stack("minecraft:iron_ingot","distinct full components",n,64);}
    private static final Permit PASS=(image,dir,item)->true;
    private static int total(Image img,Stack similar){
        return java.util.stream.Stream.concat(img.bag().items().stream(),img.peer().items().stream())
                .filter(similar::similar).mapToInt(Stack::count).sum();
    }
    private static Image image(Tier tier,Site at,Site peer,List<Stack> bag,List<Stack> hopper){
        return new Image(0,new Bag(new Marker(UUID.randomUUID(),UUID.randomUUID(),at),tier,bag),new Peer(peer,hopper,-1,0));
    }

    public static void main(String[] args)throws Exception{
        Path db=Path.of(args[0]);
        UUID world=UUID.randomUUID();
        int[] sizes={27,36,45,54,63,81}, modules={1,1,2,3,5,7};
        List<UUID> ids=new ArrayList<>();
        try(var store=new SqlitePlacedDomain(db);var second=new SqlitePlacedDomain(db)){
            for(int i=0;i<Tier.values().length;i++){
                Tier tier=Tier.values()[i];
                ok(tier.capacity==sizes[i]&&tier.upgradeSlots==modules[i],"six observed sizes");
                Site pos=new Site(world,i*16+2,50,2), h=new Site(world,i*16+3,50,2);
                var bag=slots(tier.capacity);bag.set(tier.capacity-1,named(14));bag.set(1,iron(63));
                var peer=slots(5);peer.set(4,iron(4));
                Image old=image(tier,pos,h,bag,peer);
                UUID id=old.bag().marker().bag();ids.add(id);
                ok(store.admitDetached(old),"admit one authoritative row");
                ok(!second.admitDetached(old),"never duplicate a bag id");
                ok(!second.admitDetached(image(tier,pos,new Site(world,i*16+4,50,2),bag,peer)),"same marker refused");
                ok(!second.admitDetached(image(tier,new Site(world,i*16+4,50,2),h,bag,peer)),"same counterpart refused");
                ok(!second.admitDetached(image(tier,h,new Site(world,i*16+4,50,2),bag,peer)),"cross-role coordinates refused");
                ok(second.read(id).equals(old),"shared actual reopened SQL view");
                ok(store.read(id).bag().page(0).size()==Math.min(45,tier.capacity),"bounded first menu page");
                if(tier.capacity>45)ok(store.read(id).bag().page(1).size()==tier.capacity-45,"full tail page");

                ok(hop(store,id,0,Direction.INTO_BAG,4,21,100,false,true,PASS)==Result.NOT_READY,"wait native hopper");
                ok(hop(store,id,0,Direction.INTO_BAG,4,21,100,true,false,PASS)==Result.NOT_READY,"native protection cancellation");
                ok(hop(store,id,0,Direction.INTO_BAG,4,21,100,true,true,(x,d,v)->false)==Result.DENIED,"claim not proven");
                ok(store.read(id).equals(old),"cancellation/authority leaves both unchanged");
                var checksPermit=new AtomicInteger();
                ok(hop(store,id,0,Direction.INTO_BAG,4,21,100,true,true,(x,d,v)->checksPermit.getAndIncrement()==0)
                        ==Result.DENIED,"late gate reversed");
                ok(store.read(id).equals(old),"late denial unchanged");
                ok(hop(store,id,0,Direction.INTO_BAG,4,21,100,true,true,PASS)==Result.APPLIED,"canonical push");
                Image next=second.read(id);
                ok(next.revision()==1&&next.bag().items().get(1).count()==64&&next.peer().items().get(4).count()==3,"one item on two ledgers");
                ok(total(old,iron(1))==total(next,iron(1))&&total(old,named(1))==total(next,named(1)),"both identities conserved");
                ok(hop(store,id,1,Direction.INTO_BAG,4,21,107,true,true,PASS)==Result.NOT_READY,"no earlier than 8 ticks");
                ok(hop(store,id,0,Direction.INTO_BAG,4,21,108,true,true,PASS)==Result.CONFLICT,"stale revision refused");
                ok(hop(store,id,1,Direction.INTO_BAG,4,21,108,true,true,PASS)==Result.APPLIED,"available on eighth tick");
                Image after=store.read(id);
                int last=tier.capacity-1;
                ok(after.bag().items().get(last).equals(named(14)),"upper tail never truncated");
                ok(moveSlot(store,id,after.bag().marker().owner(),2,last,8,()->true)==Result.APPLIED,"menu uses same authoritative aggregate");
                ok(second.read(id).bag().items().get(8).equals(named(14))&&second.read(id).bag().items().get(last).empty(),"menu authoritative readback");
                ok(moveSlot(store,id,UUID.randomUUID(),3,8,last,()->true)==Result.DENIED,"different owner");

                var beforeCoin=store.read(id);var invented=new ArrayList<>(beforeCoin.bag().items());invented.set(9,iron(12));
                var wrong=new Image(4,new Bag(beforeCoin.bag().marker(),tier,invented),beforeCoin.peer());
                ok(store.commit(beforeCoin,wrong,()->true)==Result.DENIED&&store.read(id).equals(beforeCoin),"storage itself conserves identities");
            }
            var bag=slots(81);bag.set(80,named(13));
            var peer=slots(5);
            var source=image(Tier.NETHERITE,new Site(world,99,51,8),new Site(world,99,50,8),bag,peer);
            UUID bagId=source.bag().marker().bag();
            ok(store.admitDetached(source),"registered vertical extraction");
            ok(hop(store,bagId,0,Direction.OUT_OF_BAG,80,10,120,true,true,PASS)==Result.APPLIED,"extract slot 81");
            ok(store.read(bagId).bag().items().get(80).count()==12&&store.read(bagId).peer().items().get(0).equals(named(1)),"mutation only canonical");
            ok(hop(store,bagId,1,Direction.OUT_OF_BAG,80,11,0,true,true,PASS)==Result.APPLIED,"new native tick epoch after restart");
            var full=new ArrayList<>(Collections.nCopies(36,iron(64)));
            peer=slots(5);peer.set(3,iron(20));
            var noSpace=image(Tier.COPPER,new Site(world,105,70,7),new Site(world,106,70,7),full,peer);
            ok(store.admitDetached(noSpace),"full bank exists");
            ok(hop(store,noSpace.bag().marker().bag(),0,Direction.INTO_BAG,3,1,1,true,true,PASS)==Result.NO_SPACE,"full preserves hopper");
            ok(store.read(noSpace.bag().marker().bag()).equals(noSpace),"full leaves two slots unchanged");
            ok(!geometry(new Site(world,16,55,5),new Site(world,15,55,5),Direction.INTO_BAG),"physical cross-chunk adapter denied");
            ok(!geometry(new Site(world,8,55,5),new Site(UUID.randomUUID(),7,55,5),Direction.INTO_BAG),"different world denied");
            ok(!geometry(new Site(world,8,55,5),new Site(world,7,55,5),Direction.OUT_OF_BAG),"side extraction denied");
        }
        try(var restarted=new SqlitePlacedDomain(db)) {
            for(int i=0;i<ids.size();i++){
                var img=restarted.read(ids.get(i));
                ok(img.revision()==3&&img.bag().items().size()==sizes[i]&&img.bag().items().get(8).equals(named(14)),"restart restores single aggregate");
                ok(total(img,iron(1))==67&&total(img,named(1))==14,"restart retained item identities and totals");
            }
        }
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8).println("HIGH_CAPACITY_PLACED_CHECKS_OK "+checks);
    }
}
