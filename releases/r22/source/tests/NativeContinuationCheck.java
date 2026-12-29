package cn.bigblackdog.backpacks.unified;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.PlayerActionType;
import org.geysermc.geyser.level.block.type.BlockState;
import org.geysermc.geyser.level.physics.Direction;
import org.geysermc.geyser.session.cache.BlockBreakHandler;

final class NativeContinuationCheck {
 static final Vector3i A=Vector3i.from(2,64,3),B=Vector3i.from(2,63,3);
 static final long T=50_000_000L;
 static void assertThat(boolean good,String msg){if(!good)throw new AssertionError(msg);}
 static final class NativeEdge extends BlockBreakHandler {
  int starts;
  NativeEdge(){super(null);}
  Vector3i explicitContinue(Vector3i p,long tick){
    handleContinueDestroy(p,null,null,false,true,tick); // exact b1358 fallback when no native active state exists
    return getCurrentBlockPos();
  }
  @Override protected void handleStartBreak(Vector3i p,BlockState block,Direction f,long tick){starts++;this.currentBlockPos=p;}
 }
 public static void main(String[] args){
  var in=new MiningInput.Input();long t=0;
  for(int stroke=0;stroke<6;stroke++){
   var marks=new long[3]; var p=stroke%2==0?A:B;
   if(stroke%2==0)in.receive(PlayerActionType.START_BREAK,p,t);
   else{
    in.receive(PlayerActionType.BLOCK_CONTINUE_DESTROY,p,t);
    assertThat(in.position==null,"preexisting observer disarms on raw Continue without Start");
    long n=in.recoveryEpoch();
    var vanilla=new NativeEdge();
    var accepted=vanilla.explicitContinue(p,t);
    assertThat(vanilla.starts==1&&p.equals(accepted),"exact b1358 coerces real Continue into new accepted Start");
    in.nativeAcceptedContinue(p,accepted,n,t,t+T/8);
    assertThat(in.verify(p,marks,t+T/8,false)==0&&in.verify(p,marks,t+T/8,true)<1,
       "new Start alone never earns time, even though native accepted");
   }
   for(int i=1;i<=30;i++){
    in.authTick(p,t+i*T);
    assertThat(in.verify(p,marks,t+i*T,false)==1,"eligible held tick "+i);
    assertThat(in.verify(p,marks,t+i*T,false)==0,"no duplicate");
   }
   assertThat(in.verify(p,marks,t+30*T,true)==1,"full 30 actual confirmations");
   in.receive(PlayerActionType.ABORT_BREAK,p,t+31*T);
   assertThat(in.verify(p,marks,t+31*T,true)==-1,"abort wins");
   t+=40*T;
  }
  for(int kind=0;kind<5;kind++){
   var s=new MiningInput.Input(); long[] stamp=new long[3];
   s.receive(PlayerActionType.BLOCK_CONTINUE_DESTROY,A,0);
   long epoch=s.recoveryEpoch();
   var nativePos=switch(kind){case 1->B;case 2->null;default->A;};
   if(kind==3)s.receive(PlayerActionType.ABORT_BREAK,A,T);
   if(kind==4)s.receive(PlayerActionType.START_BREAK,B,T);
   s.nativeAcceptedContinue(A,nativePos,epoch,0,kind==0?7*T:T);
   assertThat(s.position==null||s.position.equals(B),"must not accept stale/wrong/no native target or late callback");
   s.authTick(A,2*T); assertThat(s.verify(A,stamp,2*T,false)==0,"no credit outside confirmed native target");
  }
  var released=new MiningInput.Input();
  var nativeEdge=new NativeEdge();
  released.receive(PlayerActionType.BLOCK_CONTINUE_DESTROY,A,0);
  released.nativeAcceptedContinue(A,nativeEdge.explicitContinue(A,0),released.recoveryEpoch(),0,0);
  released.receive(PlayerActionType.STOP_BREAK,A,2*T);
  released.authTick(A,3*T);
  assertThat(released.verify(A,new long[3],3*T,true)<1,"recovered start then release cannot break");
  System.out.println("PASS native b1358 implicit Start reproduced; 6 alternating explicit/recovered starts, 30 real ticks each, no early or duplicate credit");
  System.out.println("PASS wrong/missing native target, stale callback, real abort, replacement start or release cannot recover");
 }
}