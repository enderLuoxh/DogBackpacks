import java.nio.file.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
class WireCreativeTrace14 implements Opcodes {
 public static void main(String[] a)throws Exception{
  var c=new ClassNode();new ClassReader(Files.readAllBytes(Path.of(a[0]))).accept(c,0);
  int n=0;
  final String p="cn/bigblackdog/backpacks/integration/";
  final String e="Lorg/bukkit/event/inventory/InventoryCreativeEvent;";
  final String v="Lorg/bukkit/inventory/InventoryView;";
  final String player="Lorg/bukkit/entity/Player;";
  for(var m:c.methods)if(m.name.equals("handlePersonal")&&m.desc.equals("("+e+player+v+")Z")){
   var start=new InsnList();start.add(new VarInsnNode(ALOAD,1));start.add(new VarInsnNode(ALOAD,2));start.add(new VarInsnNode(ALOAD,3));
   start.add(new MethodInsnNode(INVOKESTATIC,p+"CreativeTrace14","onEvent","("+e+player+v+")V",false));
   m.instructions.insert(start);n++;
   for(var t:m.instructions.toArray()) if(t instanceof MethodInsnNode call&&call.name.equals("route")&&call.owner.equals(p+"CreativeBagMoves")){
    var at=call.getNext();if(!(at instanceof VarInsnNode l)||l.getOpcode()!=ASTORE)throw new IllegalStateException("local result");
    var end=new InsnList();
    end.add(new VarInsnNode(ALOAD,1));end.add(new VarInsnNode(ALOAD,3));end.add(new VarInsnNode(ALOAD,l.var));
    end.add(new MethodInsnNode(INVOKESTATIC,p+"CreativeTrace14","onResult","("+e+v+"L"+p+"CreativeBagMoves$Result;)V",false));
    m.instructions.insert(at,end);n++;
   }
  }
  if(n!=2)throw new IllegalStateException("hook count "+n);
  var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);Files.write(Path.of(a[1]),w.toByteArray());
 }
}
