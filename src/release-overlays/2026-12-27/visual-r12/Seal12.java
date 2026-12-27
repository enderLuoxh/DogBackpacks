import org.objectweb.asm.*;import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;import java.nio.file.*;import java.util.zip.*;
class Seal12{
 public static void main(String[] args)throws Exception{
  String p="cn/bigblackdog/backpacks/integration/",owner=p+"OriginalGroundProjection57",core=p+"OriginalGroundEvents56";
  var c=new ClassNode();
  try(var z=new ZipFile(args[0])){new ClassReader(z.getInputStream(z.getEntry(owner+".class"))).accept(c,0);}
  int found=0;
  for(var m:c.methods)if(m.name.equals("changed"))for(var n:m.instructions.toArray())if(n instanceof MethodInsnNode i&&i.owner.equals(p+"BedrockGroundTintR9")&&i.name.equals("publish")){
    var more=new InsnList();more.add(new VarInsnNode(ALOAD,0));more.add(new FieldInsnNode(GETFIELD,owner,"core","L"+core+";"));more.add(new VarInsnNode(ALOAD,4));m.instructions.insertBefore(i,more);
    i.desc=i.desc.replace("J)V","JL"+core+";L"+core+"$PaintInfo;)V");found++;
  }
  if(found!=1)throw new AssertionError();
  var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);
  Files.write(Path.of(args[1],owner+".class"),w.toByteArray());
 }
}
