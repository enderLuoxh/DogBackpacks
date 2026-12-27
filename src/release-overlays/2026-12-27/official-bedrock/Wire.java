import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
public class Wire {
 static final String P="cn/bigblackdog/backpacks/integration/";
 static final String B=P+"OfficialBedrockProjection";
 static final String TARGET=P+"MountedBackProjection.class";
 static InsnList seq(AbstractInsnNode... input){var l=new InsnList();for(var x:input)l.add(x);return l;}
 static MethodInsnNode invoke(String name,String descriptor){return new MethodInsnNode(Opcodes.INVOKESTATIC,B,name,descriptor,false);}
 static byte[] wire(byte[] bin){
  var cls=new ClassNode();new ClassReader(bin).accept(cls,0);
  int updates=0,clears=0,terminals=0,resolve=0;
  for(var m:cls.methods){
   if(m.name.equals("resolveClientKind")&&m.desc.equals("()V")){
    // Preserve no reflective Geyser lookup. The constructor's predicate is replaced at start.
    var clear=seq(new VarInsnNode(Opcodes.ALOAD,0),invoke("javaViewer","()Ljava/util/function/Predicate;"),new FieldInsnNode(Opcodes.PUTFIELD,P+"MountedBackProjection","javaWearer","Ljava/util/function/Predicate;"),new InsnNode(Opcodes.RETURN));
    m.instructions=clear;m.tryCatchBlocks.clear();m.localVariables=null;
    m.visibleLocalVariableAnnotations=null;m.invisibleLocalVariableAnnotations=null;m.maxStack=2;m.maxLocals=1;resolve++;
   }else if(m.name.equals("update")){
    for(var i:m.instructions.toArray())if(i instanceof MethodInsnNode call&&call.owner.equals("java/util/Set")&&call.name.equals("iterator")&&i.getPrevious() instanceof VarInsnNode v&&v.var==10&&v.getOpcode()==Opcodes.ALOAD){
     m.instructions.insertBefore(v,seq(new VarInsnNode(Opcodes.ALOAD,1),new VarInsnNode(Opcodes.ALOAD,6),new VarInsnNode(Opcodes.ALOAD,10),invoke("reconcile","(Lorg/bukkit/entity/Player;Lcn/bigblackdog/backpacks/menu/NmsMenuData$BagHeader;Ljava/util/Set;)V")));
     updates++;
    }
   }else if(m.name.equals("remove")&&m.desc.equals("(Ljava/util/UUID;)V")){
    m.instructions.insert(seq(new VarInsnNode(Opcodes.ALOAD,1),invoke("clear","(Ljava/util/UUID;)V")));clears++;
   }else if(m.name.equals("close")&&m.desc.equals("()V")){
    m.instructions.insert(seq(invoke("clearAll","()V")));terminals++;
   }
  }
  if(updates!=1||clears!=1||terminals!=1||resolve!=1)throw new IllegalStateException("unexpected self-owned layout "+updates+"/"+clears+"/"+terminals+"/"+resolve);
  cls.methods.removeIf(m->m.name.startsWith("lambda$resolveClientKind$"));
  var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);cls.accept(w);return w.toByteArray();
 }
 public static void main(String[] args)throws Exception{
  Path in=Path.of(args[0]),out=Path.of(args[1]),extra=Path.of(args[2]);
  int hooked=0,n=0;
  try(var jar=new ZipFile(in.toFile());var os=new JarOutputStream(Files.newOutputStream(out))){
   for(var e:Collections.list(jar.entries())){
    var entry=new ZipEntry(e.getName());entry.setTime(e.getTime());
    if(e.getName().startsWith("META-INF/")&&(e.getName().endsWith(".SF")||e.getName().endsWith(".RSA")||e.getName().endsWith(".DSA")))throw new IOException("unexpected signed input");
    os.putNextEntry(entry);
    try(var bin=jar.getInputStream(e)){if(TARGET.equals(e.getName())){os.write(wire(bin.readAllBytes()));hooked++;}else bin.transferTo(os);}
    os.closeEntry();
   }
   try(var all=Files.walk(extra)){
    for(var f:all.filter(x->Files.isRegularFile(x)).toList()){
     String name=extra.relativize(f).toString().replace((char)92,'/');
     if(!name.startsWith(B)||!name.endsWith(".class")||jar.getEntry(name)!=null)throw new IOException("unexpected add "+name);
     var entry=new ZipEntry(name);entry.setTimeLocal(java.time.LocalDateTime.of(2026,12,26,0,0));os.putNextEntry(entry);Files.copy(f,os);os.closeEntry();n++;
    }
   }
   if(hooked!=1||n!=3)throw new IOException("unexpected patch count "+hooked+"/"+n);
  }
 }
}
