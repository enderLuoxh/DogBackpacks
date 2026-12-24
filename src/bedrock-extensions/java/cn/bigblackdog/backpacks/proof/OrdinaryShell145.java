package cn.bigblackdog.backpacks.proof;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.geysermc.event.PostOrder;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.event.bedrock.SessionLoadResourcePacksEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.pack.*;
import org.geysermc.geyser.api.pack.option.*;
import org.geysermc.geyser.session.*;
public final class OrdinaryShell145 implements Extension{
 public static final String FLAG="dogbackpacks.wear145.shellProof";
 public static final UUID PACK=UUID.fromString("b1514e8f-f0d7-4660-8473-5c6859c26e61");
 static final byte[] SHA=HexFormat.of().parseHex("9b0f08508ff0071e4c426461f174bbe9191a5df952c3b0d12eee9f8bb6dc9c2c");
 static boolean exact(ResourcePack q){
   if(q==null||!PACK.equals(q.uuid()))return false;
   var v=q.manifest().header().version();
   return v.major()==1&&v.minor()==0&&v.patch()==0&&MessageDigest.isEqual(SHA,q.codec().sha256());
 }
 public static boolean mayOffer(){
   // An additive visual proof: make it impossible to combine with the legacy cosmetic hide switch.
   return Boolean.getBoolean(FLAG)&&Boolean.getBoolean(WearNative138.INTEGRATED)&&
          !Boolean.getBoolean(WearNative138.HIDE)&&!Boolean.getBoolean(WearNative138.FUSED_HIDE);
 }
 public static boolean offer(SessionLoadResourcePacksEvent e,ResourcePack q){
   if(!exact(q))return false;
   var current=e.resourcePacks();
   if(current.stream().noneMatch(WearNative138::exactPack)||current.stream().noneMatch(WearNative138::exactIntegratedPack)||
      current.stream().anyMatch(p->PACK.equals(p.uuid())))return false;
   e.registerOptions(WearNative138.PACK140,PriorityOption.priority(90));
   e.register(q,PriorityOption.HIGHEST);
   return true;
 }
 @Subscribe(postOrder=PostOrder.LAST)
 public void packs(SessionLoadResourcePacksEvent e){
   if(!Boolean.getBoolean(FLAG)||!(e.connection() instanceof GeyserSession s)||!WearNative138.scope(s))return;
   try{
     if(!mayOffer()){logger().info("Ordinary shell r15 stage=REQUIRES_VISIBLE_OLD_PROJECTION");return;}
     Path f=dataFolder().resolve("dbp-ordinary-shell-r15.mcpack");
     if(!Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)||Files.size(f)>65536||!offer(e,ResourcePack.create(PackCodec.path(f)))){
       logger().info("Ordinary shell r15 stage=PACK_NOT_MATCHED");return;
     }
     logger().info("Ordinary shell r15 stage="+(WearNative138.shellOnly()?"PACK_OFFERED_SINGLE_RECIPIENT":"PACK_OFFERED_OLD_PROJECTION_RETAINED"));
   }catch(Exception|LinkageError denied){logger().info("Ordinary shell r15 stage=PACK_ERROR");}
 }
}
