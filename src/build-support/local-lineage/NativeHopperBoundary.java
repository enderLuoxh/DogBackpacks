package cn.bigblackdog.backpacks.integration;

import java.util.Arrays;
import static cn.bigblackdog.backpacks.integration.GroundHopper65Core.*;

/**
 * Source-only compatibility implementation for the existing r13 storage experiment.
 * Uses the SAME ticket table as the native menu committer, never a second inventory
 * balance. Rejected plans do not advance the ticket or touch the chunk.
 * This does not certify atomic save of a player file and a LevelChunk.
 */
final class NativeHopperBoundary {
    private NativeHopperBoundary(){}
    static String origin(Route route){return "ground:"+route.hopper().world()+":"+route.hopper().position().asLong()+":"+route.bag().position().asLong();}
    static Commit live(Port p,Plan plan,byte[] before,byte[] after,Route route){
        return commit(BackpackNbt.forLiveServer(),p,plan,before,after,route);
    }
    static Commit commit(BackpackNbt codec,Port p,Plan plan,byte[] before,byte[] after,Route route){
        // Check cheap native conditions before touching the durable ticket.
        if (before==null || after==null || Arrays.equals(before,after) || !p.jointLease()
                || !Arrays.equals(before,p.root()) || !GroundHopper65Core.same(plan.beforeHopper(),p.hopper()))
            return Commit.STALE;
        final MenuJournal ticket;
        try {ticket=NativeTicketBridge.reserve(codec,plan.beforeRoot(),plan.afterRoot(),origin(route),plan.beforeHopper(),plan.afterHopper());}
        catch (IllegalStateException rejected) {return Commit.STALE;}
        // The original native committer rechecks the joint lease after the reservation,
        // verifies both writes and reports whether rollback can be proven.
        final Commit result;
        try { result=GroundHopper65Core.commit(p,plan,before,after); }
        catch (RuntimeException|LinkageError uncertain){return Commit.QUARANTINE;}
        if (result==Commit.QUARANTINE) return result; // ambiguous; leave ticket pending
        if (!NativeCuts.finish(ticket,result==Commit.MOVED)) return Commit.QUARANTINE;
        return result;
    }
}

/** Shared by the real menu and ground write hook, not an additional ledger. */
final class NativeTicketBridge {
    static MenuJournal reserve(BackpackNbt codec,net.minecraft.world.item.ItemStack prior,net.minecraft.world.item.ItemStack next,String origin,java.util.List<net.minecraft.world.item.ItemStack> pre,java.util.List<net.minecraft.world.item.ItemStack> peers){
        return InventoryCommit.reserveNative(prior,next,(o,n)->{
            try{FirstUseReferences.bindForMutation(codec,o);}
            catch(IllegalStateException ex){throw ex;}
            catch(Exception e){throw new IllegalStateException(MenuJournal.IO,e);}
            var j=MenuJournal.begin(codec,o,n);
            try{
                var t=NativeCuts.prepare(j,codec,o,n,origin,pre,peers);NativeCuts.dispatch(t);return j;
            } catch(Exception ex){NativeCuts.finish(j,false);throw new IllegalStateException(MenuJournal.IO,ex);}
        });
    }
    static MenuJournal begin(BackpackNbt codec, net.minecraft.world.item.ItemStack before, net.minecraft.world.item.ItemStack after,
            BackpackEngine.Session session,BackpackEngine.Storage storage,java.util.List<net.minecraft.world.item.ItemStack> prior,java.util.List<net.minecraft.world.item.ItemStack> post,net.minecraft.world.item.ItemStack oldCursor,net.minecraft.world.item.ItemStack newCursor){
        var hand=newCursor==null?storage.cursor():newCursor;
        java.util.List<net.minecraft.world.item.ItemStack> pre=null;String origin=null;var peers=new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        // A native player save contains the held bag + item slots, not an open menu cursor.
        // Ground roots belong to a different persistence domain.
        if(storage instanceof ReferencedRoot r)storage=r.underlying(); if (storage instanceof ArmorBagStorage bound && hand.isEmpty()){
            origin="player:"+session.viewerId()+":"+bound.physicalRoot();
            var initialHand=oldCursor==null?storage.cursor():oldCursor;
            if(initialHand.isEmpty()){pre=new java.util.ArrayList<>(prior.subList(0,36));if(session.heldSlot()<36)pre.set(session.heldSlot(),net.minecraft.world.item.ItemStack.EMPTY);}
            peers.addAll(post.subList(0,36));if(session.heldSlot()<36)peers.set(session.heldSlot(),net.minecraft.world.item.ItemStack.EMPTY);
        }
        return reserve(codec,before,after,origin,pre,peers);
    }
}
