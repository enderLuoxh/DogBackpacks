import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
class WireCreativeDyeEcho15 implements Opcodes {
 public static void main(String[] a)throws Exception {
  var c=new ClassNode();new ClassReader(Files.readAllBytes(Path.of(a[0]))).accept(c,0);
  int n=0;
  final String p="cn/bigblackdog/backpacks/integration/";
  final String s="Lnet/minecraft/world/item/ItemStack;";
  for(var m:c.methods)if(m.name.equals("route")&&m.desc.equals("(Ljava/util/UUID;L"+p+"CreativeBagMoves$Slots;I"+s+")L"+p+"CreativeBagMoves$Result;")){
   for(var t:m.instructions.toArray()) if(t instanceof MethodInsnNode call&&call.name.equals("same")&&call.owner.equals(p+"CreativeBagMoves")&&call.desc.equals("("+s+s+")Z")){
    // Only the middle call is ordered proposed→cursor. The others receive authority first.
    if(n==1){
      if(!(t.getPrevious() instanceof VarInsnNode b)||b.var!=8||
         !(t.getPrevious().getPrevious() instanceof VarInsnNode src)||src.var!=4)
        throw new IllegalStateException("unexpected cursor local order");
      m.instructions.insertBefore(t,new InsnNode(SWAP));
    }
    m.instructions.insertBefore(t,new VarInsnNode(ALOAD,1)); call.owner=p+"CreativeDyeEcho15";call.name="equal";call.desc="("+s+s+"Ljava/util/UUID;)Z";n++;
   }
  }
  if(n!=3)throw new IllegalStateException("hook count "+n);
  var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);Files.write(Path.of(a[1]),w.toByteArray());
 }
}
