package cn.bigblackdog.backpacks.unified;
import io.netty.channel.*;
import io.netty.util.AttributeKey;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.PlayerActionType;
import org.cloudburstmc.protocol.bedrock.netty.BedrockPacketWrapper;
import org.cloudburstmc.protocol.bedrock.packet.*;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.session.GeyserSession;

final class MiningInput {
 static final String KEY="dogbackpacks-held-mining";
 static final AttributeKey<Input> STATE=AttributeKey.valueOf(KEY);
 // Only a freshness check, never credit mining based on wall-clock time or the client tick number.
 static final long FRESH=250_000_000L;
 static final class Input {
  long generation, sequence, received;
  Vector3i position;
  boolean seenContinuation, predictionPending, reconciled;
  synchronized void receive(PlayerActionType action,Vector3i pos,long time){
   if(action==PlayerActionType.START_BREAK){
    generation++;position=pos;sequence=0;received=time;seenContinuation=false;predictionPending=false;reconciled=false;
   }else if(action==PlayerActionType.BLOCK_PREDICT_DESTROY){
    // CE may restore the registered block and keep mining it. Prediction alone earns nothing.
    if(position!=null&&position.equals(pos))predictionPending=true;
    else clear();
   }else if(action==PlayerActionType.ABORT_BREAK||action==PlayerActionType.STOP_BREAK){
    clear();
   }else if(action==PlayerActionType.CONTINUE_BREAK||action==PlayerActionType.BLOCK_CONTINUE_DESTROY){
    if(position!=null&&position.equals(pos)&&time-received<=FRESH){
     sequence++;received=time;seenContinuation=true;predictionPending=false;
    }else{
     clear();
    }
   }
  }
  private void clear(){
   generation++;position=null;sequence=0;seenContinuation=false;predictionPending=false;reconciled=false;
  }
  synchronized long recoveryEpoch(){
   return position==null?generation:-1;
  }
  synchronized void nativeAcceptedContinue(Vector3i packetTarget,Vector3i nativeTarget,long epoch,long receipt,long now){
   if(epoch!=generation||position!=null||packetTarget==null||!packetTarget.equals(nativeTarget)||now<receipt||now-receipt>FRESH)return;
   // The official stack accepted a genuine Continue as a new Start. Start alone is not hold time.
   generation++;position=packetTarget;sequence=0;received=receipt;seenContinuation=false;
   predictionPending=false;reconciled=true;
  }
  // Ordinary Bedrock movement inputs carry no PERFORM_BLOCK_ACTIONS while the player holds.
  // Geyser's own block-break handler ticks the retained target on exactly that branch.
  synchronized void authTick(Vector3i nativeTarget,long time){
   if(position!=null&&position.equals(nativeTarget)&&time>=received&&time-received<=FRESH){
    sequence++;received=time;seenContinuation=true;predictionPending=false;
   }
  }
  synchronized int verify(Vector3i target,long[] stamp,long at,boolean finish){
   if(position==null||!position.equals(target)||at-received>FRESH||!seenContinuation)
      return stamp[0]==0&&!finish?0:-1;
   if(stamp[0]!=0&&stamp[0]!=generation)return -1;
   if(predictionPending)return finish?-1:0;
   if(finish)return stamp[0]==generation&&stamp[1]>0?1:-1;
   if(stamp[0]!=0&&stamp[1]==sequence)return 0;
   stamp[0]=generation;stamp[1]=sequence;return 1;
  }
 }
 static void start(GeyserConnection c){
  if(!(c instanceof GeyserSession s))return;
  var peer=s.getUpstream().getSession().getPeer();
  var channel=peer.getChannel();
  Runnable register=()->{
   var pipe=channel.pipeline();var context=pipe.context(peer);
   if(context==null||pipe.get(KEY)!=null)return;
   var input=new Input();
   channel.attr(STATE).set(input);
   pipe.addBefore(context.name(),KEY,new ChannelInboundHandlerAdapter(){
    @Override public void channelRead(ChannelHandlerContext ctx,Object message)throws Exception{
     Vector3i reconcile=null;
     long epoch=-1,receipt=0;
     try{
      if(message instanceof BedrockPacketWrapper wrapper){
       var packet=wrapper.getPacket();long now=System.nanoTime();
       if(packet instanceof PlayerAuthInputPacket p){
        if(p.getInputData().contains(org.cloudburstmc.protocol.bedrock.data.PlayerAuthInputData.PERFORM_BLOCK_ACTIONS)){
         for(var a:p.getPlayerActions()){
          var action=a.getAction();
          var pos=a.getBlockPosition();
          input.receive(action,pos,now);
          if(action==PlayerActionType.BLOCK_CONTINUE_DESTROY){
           reconcile=pos;epoch=input.recoveryEpoch();receipt=now;
          }else if(action==PlayerActionType.START_BREAK||action==PlayerActionType.ABORT_BREAK||
                   action==PlayerActionType.STOP_BREAK||action==PlayerActionType.BLOCK_PREDICT_DESTROY){
           reconcile=null;epoch=-1;
          }
         }
        }else{
         var handler=s.getBlockBreakHandler();
         if(handler!=null)input.authTick(handler.getCurrentBlockPos(),now);
        }
       }else if(packet instanceof PlayerActionPacket a){
        // Legacy start/stop is accepted, but fresh authoritative auth-input continuations prove a held stroke.
        if(a.getAction()==PlayerActionType.START_BREAK||a.getAction()==PlayerActionType.ABORT_BREAK||
          a.getAction()==PlayerActionType.STOP_BREAK)
          input.receive(a.getAction(),a.getBlockPosition(),now);
       }
      }
     }catch(RuntimeException|LinkageError ignored){reconcile=null;epoch=-1;}
     finally{ctx.fireChannelRead(message);}
     if(reconcile!=null&&epoch>=0){
      Vector3i requested=reconcile;
      long pendingEpoch=epoch,receivedAt=receipt;
      recoverAfterNative(s,input,requested,pendingEpoch,receivedAt);
     }
    }
   });
  };
  if(channel.eventLoop().inEventLoop())register.run();else channel.eventLoop().execute(register);
 }
 private static void recoverAfterNative(GeyserSession s,Input input,Vector3i requested,long epoch,long receipt){
  Runnable accepted=()->{
   if(s.isClosed()||!s.isSpawned()||s.isHandsBusy()||
      s.getGameMode()!=org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode.SURVIVAL)return;
   var handler=s.getBlockBreakHandler();
   if(handler!=null)input.nativeAcceptedContinue(requested,handler.getCurrentBlockPos(),epoch,receipt,System.nanoTime());
  };
  try{
   // b1358 translates synchronously on its tick event loop, or enqueues there via PacketTranslatorRegistry.
   // In both cases this check follows the vanilla translated action. No packet is changed or resent.
   if(s.getTickEventLoop().inEventLoop())accepted.run();
   else s.executeInEventLoop(accepted);
  }catch(RuntimeException|LinkageError ignored){}
 }
 static boolean probe(GeyserConnection c,Vector3i target,long[] stamp,boolean finish){
  if(!(c instanceof GeyserSession session)||stamp.length!=3)return false;
  var input=session.getUpstream().getSession().getPeer().getChannel().attr(STATE).get();
  // Do not infer a hold from Geyser's retained target alone; fresh client input must have continued this stroke.
  var actual=session.getBlockBreakHandler().getCurrentBlockPos();
  stamp[2]=input==null?-1:!target.equals(actual)?(stamp[0]==0&&!finish?0:-1)
     :input.verify(target,stamp,System.nanoTime(),finish);
  return true;
 }
}