import org.objectweb.asm.*;import org.objectweb.asm.tree.*;
import java.nio.file.*;import static org.objectweb.asm.Opcodes.*;
class Seal11{
 public static void main(String[] a)throws Exception{
 var c=new ClassNode();new ClassReader(Files.readAllBytes(Path.of(a[0]))).accept(c,0);
 String p="cn/bigblackdog/backpacks/integration/";
 if(!c.name.equals(p+"FusionProtection"))throw new AssertionError();
 int count=0;if(!c.methods.removeIf(m->m.name.equals("preventCopy")))throw new AssertionError();
 for(var m:c.methods)if(m.name.equals("stand"))for(var n:m.instructions.toArray())if(n instanceof MethodInsnNode i&&i.owner.equals(c.name)&&i.name.equals("preventCopy")){
 m.instructions.insertBefore(i,new VarInsnNode(ALOAD,0));m.instructions.insertBefore(i,new FieldInsnNode(GETFIELD,c.name,"fusion","L"+p+"ArmorFusion;"));
 i.owner=p+"StandR11";i.name="transfer";i.desc=i.desc.replace(")Z","L"+p+"ArmorFusion;)Z");count++;}
 if(count!=1)throw new AssertionError();var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);Files.write(Path.of(a[1]),w.toByteArray());
 }
}
