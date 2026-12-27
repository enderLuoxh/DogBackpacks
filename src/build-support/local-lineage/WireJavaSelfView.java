import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.zip.ZipFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
/** Surgical local candidate: Java wearer stops receiving only its own mounted cosmetic. */
class WireJavaSelfView {
 public static void main(String[] args)throws Exception{
  var in=Path.of(args[0]);
  var hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(in)));
  if(!hash.equalsIgnoreCase("EFE7F741C3012E4A359F861505E045CF9D77042E5C72811F20DEB34D79BCC54F"))throw new AssertionError("unexpected input");
  String name="cn/bigblackdog/backpacks/integration/MountedBackProjection";
  var c=new ClassNode();
  try(var z=new ZipFile(in.toFile());var src=z.getInputStream(z.getEntry(name+".class"))){new ClassReader(src).accept(c,0);}
  int hooks=0;
  for(var method:c.methods)if(method.name.equals("update"))for(var i:method.instructions.toArray())if(i instanceof FieldInsnNode f&&f.getOpcode()==GETFIELD&&f.owner.equals(name)&&f.name.equals("showToWearer")){
   if(!(f.getNext() instanceof JumpInsnNode j)||j.getOpcode()!=IFEQ||!(j.getNext() instanceof VarInsnNode))throw new AssertionError("self branch shifted");
   // Before showToWearer, check the inherited per-view admission. Preserve the existing
   // observer collection, owner comparison, all Bedrock audiences and physical equipment.
   AbstractInsnNode begin=f.getPrevious();
   var h=new InsnList();h.add(new VarInsnNode(ALOAD,7));h.add(new FieldInsnNode(GETFIELD,name+"$View","javaWearer","Z"));h.add(new JumpInsnNode(IFNE,j.label));method.instructions.insertBefore(begin,h);hooks++;
  }
  if(hooks!=1)throw new AssertionError("expected one self branch, found "+hooks);
  var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);
  var out=Path.of(args[1]);Files.createDirectories(out.getParent());Files.write(out,w.toByteArray(),StandardOpenOption.CREATE_NEW);
 }
}
