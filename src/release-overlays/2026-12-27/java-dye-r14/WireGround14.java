import java.nio.file.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
class WireGround14 implements Opcodes {
 public static void main(String[] a)throws Exception {
  ClassNode c=new ClassNode();new ClassReader(Files.readAllBytes(Path.of(a[0]))).accept(c,0);
  int n=0;
  for(MethodNode m:c.methods)if(m.name.equals("project")&&m.desc.equals("(Lnet/minecraft/world/item/ItemStack;J)Lnet/minecraft/world/item/ItemStack;")) {
   for(AbstractInsnNode node:m.instructions.toArray()) if(node instanceof MethodInsnNode call && call.getOpcode()==INVOKESTATIC && call.owner.equals("java/lang/Boolean") && call.name.equals("getBoolean")) {
    var prev=node.getPrevious();var next=node.getNext();
    if(!(prev instanceof LdcInsnNode key)||!key.cst.equals("dogbackpacks.ground140.enableJavaPack")||next.getOpcode()!=IFEQ)
      throw new IllegalStateException("Unexpected policy guard");
    // Only remove the historical opt-in on the disposable render route.
    m.instructions.remove(prev);m.instructions.remove(node);m.instructions.remove(next);
    n++;
   }
  }
  if(n!=1)throw new IllegalStateException("Unexpected gate count "+n);
  ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);Files.write(Path.of(a[1]),w.toByteArray());
 }
}
