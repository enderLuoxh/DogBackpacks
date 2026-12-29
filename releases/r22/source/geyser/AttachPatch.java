import java.nio.file.*;import org.objectweb.asm.*;import org.objectweb.asm.tree.*;import java.util.jar.*;
class AttachPatch implements Opcodes{
 public static void main(String[] args)throws Exception{
  String key="cn/bigblackdog/backpacks/unified/Unified";
  String ev="org/geysermc/geyser/api/event/bedrock/SessionLoadResourcePacksEvent";
  try(var jar=new JarFile(args[0])){var c=new ClassNode();try(var in=jar.getInputStream(jar.getJarEntry(key+".class"))){new ClassReader(in).accept(c,0);}
   int n=0; for(var m:c.methods) if(m.name.equals("offer")&&m.desc.equals("(L"+ev+";)V")){
    for(var i:m.instructions.toArray())if(i instanceof MethodInsnNode call&&key.equals(call.owner)&&call.name.equals("recordPackOffer")){
     var l=new InsnList();l.add(new VarInsnNode(ALOAD,0));l.add(new VarInsnNode(ALOAD,1));l.add(new MethodInsnNode(INVOKESTATIC,"cn/bigblackdog/backpacks/unified/UnifiedAttachables","unify","(L"+key+";L"+ev+";)V",false));m.instructions.insertBefore(i,l);n++;
    }
   }
   if(n!=1)throw new AssertionError(n);var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);Files.write(Path.of("classes/"+key+".class"),w.toByteArray());
  }
 }
}