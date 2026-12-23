package work.jzrxh.dogbackpacks.printer;

import java.nio.charset.StandardCharsets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.Item;
import java.util.ArrayList;
import java.util.regex.Pattern;
import java.util.List;

/** Only sends a material query. Never mutates client inventory or sends a block placement. */
public final class PrinterCompanion implements ClientModInitializer {
    private static final long TRY_INTERVAL_NS=650_000_000L, OBSERVE_NS=2_000_000_000L;
    private static final long EMPTY_NS=250_000_000L, REJECT_NS=1_500_000_000L, ITEM_BACKOFF_NS=2_500_000_000L;
    private static final int MAX_CANDIDATES=16;
    private static final Pattern PATH=Pattern.compile("[a-z0-9_]{1,80}");
    private static boolean v3, awaiting;
    private static int lastInventoryCheck;
    private static int playerId=Integer.MIN_VALUE;
    private static java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientLevel> level;
    private static long deniedUntil;
    private static int negativeCursor;
    private static final String[] rejectedKeys=new String[MAX_CANDIDATES];
    private static final long[] rejectedUntil=new long[MAX_CANDIDATES];
    private static ItemStack pending=ItemStack.EMPTY;
    private static long requestedAt, nextSend, sequence;
    private static String lastKey;

    public record MaterialRequest(long sequence,String item) implements CustomPacketPayload {
        public static final Type<MaterialRequest> TYPE=new Type<>(Identifier.parse("dogbackpacks:material_v2"));
        public static final StreamCodec<RegistryFriendlyByteBuf,MaterialRequest> CODEC=StreamCodec.of(
            (buf,packet)->{ buf.writeLong(packet.sequence); buf.writeBytes(packet.item.getBytes(StandardCharsets.US_ASCII)); },
            buf->{
                int size=buf.readableBytes();
                if(size<19||size>98)throw new IllegalArgumentException("Invalid material request length");
                long seq=buf.readLong(); byte[] data=new byte[size-8];buf.readBytes(data);
                return new MaterialRequest(seq,new String(data,StandardCharsets.US_ASCII));
            });
        @Override public Type<MaterialRequest> type(){return TYPE;}
    }
    public record MaterialRequestV3(long sequence,String item) implements CustomPacketPayload {
        public static final Type<MaterialRequestV3> TYPE=new Type<>(Identifier.parse("dogbackpacks:material_v3"));
        public static final StreamCodec<RegistryFriendlyByteBuf,MaterialRequestV3> CODEC=StreamCodec.of(
            (buf,packet)->MaterialRequest.CODEC.encode(buf,new MaterialRequest(packet.sequence,packet.item)),
            buf->{var req=MaterialRequest.CODEC.decode(buf);return new MaterialRequestV3(req.sequence(),req.item());});
        @Override public Type<MaterialRequestV3> type(){return TYPE;}
    }

    public record MaterialOutcome(long sequence,int outcome) implements CustomPacketPayload {
        public static final Type<MaterialOutcome> TYPE=new Type<>(Identifier.parse("dogbackpacks:material_result_v3"));
        public static final StreamCodec<RegistryFriendlyByteBuf,MaterialOutcome> CODEC=StreamCodec.of(
            (buf,packet)->{buf.writeLong(packet.sequence);buf.writeByte(packet.outcome);},
            buf->{if(buf.readableBytes()!=9)throw new IllegalArgumentException("Invalid material outcome length");
                return new MaterialOutcome(buf.readLong(),buf.readUnsignedByte());});
        @Override public Type<MaterialOutcome> type(){return TYPE;}
    }

    @Override public void onInitializeClient(){
        PayloadTypeRegistry.serverboundPlay().register(MaterialRequest.TYPE,MaterialRequest.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(MaterialRequestV3.TYPE,MaterialRequestV3.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(MaterialOutcome.TYPE,MaterialOutcome.CODEC);
        ClientPlayConnectionEvents.JOIN.register((handler,sender,mc)->reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->reset());
        ClientPlayNetworking.registerGlobalReceiver(MaterialOutcome.TYPE,(packet,context)->{
            var mc=context.client();
            if(mc.getConnection()!=context.player().connection||!v3||!awaiting||packet.sequence!=sequence)return;
            long now=System.nanoTime();
            switch(packet.outcome){
                case 0->{ awaiting=false; pending=ItemStack.EMPTY; deniedUntil=now+REJECT_NS; }
                case 1->{ awaiting=false; pending=ItemStack.EMPTY; reject(lastKey,now); }
                case 2->{} // Wait for an actual stock slot update. No client mutation.
                default->{}
            }
        });
    }

    private static void reset(){
        playerId=Integer.MIN_VALUE;level=null;
        sequence=0;
        clearPlayer();
    }
    private static void clearPlayer(){
        pending=ItemStack.EMPTY;
        nextSend=deniedUntil=0;
        lastKey=null;
        negativeCursor=0;
        java.util.Arrays.fill(rejectedKeys,null);
        awaiting=false;
        lastInventoryCheck=Integer.MIN_VALUE;
    }

    private static boolean rejected(String key,long now){
        for(int i=0;i<MAX_CANDIDATES;i++)if(key.equals(rejectedKeys[i])&&now-rejectedUntil[i]<0)return true;
        return false;
    }
    private static void reject(String key,long now){
        for(int i=0;i<MAX_CANDIDATES;i++)if(key.equals(rejectedKeys[i])){rejectedUntil[i]=now+ITEM_BACKOFF_NS;return;}
        int pos=negativeCursor++ & (MAX_CANDIDATES-1);
        rejectedKeys[pos]=key;
        rejectedUntil[pos]=now+ITEM_BACKOFF_NS;
    }

    /** Call before obtaining candidate stacks; no candidate allocation on inactive servers or hot repeated hooks. */
    public static boolean ready(LocalPlayer player){
        var mc=Minecraft.getInstance();
        if(player==null||!mc.isSameThread()||mc.player!=player||ClientScreenGate.open(mc)
                ||mc.gameMode==null||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL||mc.getConnection()==null)return false;
        v3=ClientPlayNetworking.canSend(MaterialRequestV3.TYPE);
        if(!v3&&!ClientPlayNetworking.canSend(MaterialRequest.TYPE))return false;
        if(playerId!=player.getId()||level==null||level.get()!=mc.level){
            playerId=player.getId();level=new java.lang.ref.WeakReference<>(mc.level);clearPlayer();
        }
        long now=System.nanoTime();
        if(now-nextSend<0&&nextSend!=0||now-deniedUntil<0&&deniedUntil!=0)return false;
        if(!pending.isEmpty()){
            if(now-requestedAt>=OBSERVE_NS){awaiting=false;pending=ItemStack.EMPTY;}
            else {
                if(lastInventoryCheck==player.tickCount)return false;
                lastInventoryCheck=player.tickCount;
                if(player.getInventory().findSlotMatchingItem(pending)<0)return false;
                awaiting=false;pending=ItemStack.EMPTY;
            }
        }
        nextSend=now+EMPTY_NS; // Includes unsupported/empty items and a full hotbar.
        if(sequence==Long.MAX_VALUE)return false;
        for(int i=0;i<9;i++)if(player.getInventory().getItem(i).isEmpty())return true;
        return false;
    }

    public static void requestItems(LocalPlayer player,Item[] required){
        if(required==null||!ready(player))return;
        var stacks=new ArrayList<ItemStack>(Math.min(MAX_CANDIDATES,required.length));
        for(int i=0;i<required.length&&i<MAX_CANDIDATES;i++){
            if(required[i] instanceof BlockItem bi&&!(bi.getBlock() instanceof EntityBlock))stacks.add(bi.getDefaultInstance());
        }
        sendReady(stacks);
    }

    /** Caller must have passed ready() for this pass. */
    public static void sendReady(List<ItemStack> candidates){
        if(candidates==null)return;
        long now=System.nanoTime();
        String fallbackKey=null, choiceKey=null;
        ItemStack fallback=null, choice=null, retry=null;
        boolean rotate=lastKey==null;
        for(int i=0,n=Math.min(candidates.size(),MAX_CANDIDATES);i<n;i++){
            var item=candidates.get(i);
            if(item==null||item.isEmpty()||item.getMaxStackSize()<2||!(item.getItem() instanceof BlockItem bi)
                    ||bi.getBlock() instanceof EntityBlock
                    ||!ItemStack.isSameItemSameComponents(item,new ItemStack(item.getItem())))continue;
            var id=BuiltInRegistries.ITEM.getKey(item.getItem());
            if(!"minecraft".equals(id.getNamespace())||!PATH.matcher(id.getPath()).matches())continue;
            var key=id.toString();
            if(key.equals(lastKey)){rotate=true;if(!rejected(key,now))retry=item;continue;}
            if(rejected(key,now))continue;
            if(fallback==null){fallback=item;fallbackKey=key;}
            if(rotate){choice=item;choiceKey=key;break;}
        }
        if(choice==null){choice=fallback;choiceKey=fallbackKey;}
        if(choice==null){choice=retry;choiceKey=lastKey;}
        if(choice==null)return;
        long sent=++sequence;
        lastKey=choiceKey;
        pending=choice.copyWithCount(1);
        requestedAt=now;nextSend=now+TRY_INTERVAL_NS;awaiting=true;
        if(v3)ClientPlayNetworking.send(new MaterialRequestV3(sent,choiceKey));
        else ClientPlayNetworking.send(new MaterialRequest(sent,choiceKey));
    }
}

