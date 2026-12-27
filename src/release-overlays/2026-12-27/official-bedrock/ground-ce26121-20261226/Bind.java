import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
class Bind {
 static final String P="cn/bigblackdog/backpacks/integration/",G=P+"GroundAssetContract26121",OWNER=P+"OriginalGroundEntry57",TARGET=OWNER+".class";
 static byte[] update(byte[] in){
  var c=new ClassNode();new ClassReader(in).accept(c,0);int versions=0,checks=0,reason=0;
  for(var m:c.methods)if(m.name.equals("defer")){
   for(var i:m.instructions.toArray()){
    if(i instanceof MethodInsnNode call){
     if(call.owner.equals("java/lang/String")&&call.name.equals("equals")&&call.desc.equals("(Ljava/lang/Object;)Z")){
      call.setOpcode(Opcodes.INVOKESTATIC);call.owner=G;call.name="version";call.desc="(Ljava/lang/String;Ljava/lang/Object;)Z";versions++;
     }else if(call.owner.equals(OWNER)&&call.name.equals("sha")&&call.desc.equals("(Ljava/nio/file/Path;Ljava/lang/String;)Z")){
      m.instructions.insertBefore(call,new VarInsnNode(Opcodes.ALOAD,5));
      call.owner=G;call.name=checks==0?"javaPack":"bedrockPack";
      call.desc="(Ljava/nio/file/Path;Ljava/lang/String;Lorg/bukkit/plugin/Plugin;)Z";checks++;
     }
    }else if(i instanceof LdcInsnNode ldc&&"Pinned CraftEngine 26.11 required".equals(ldc.cst)){
     ldc.cst="Supported CraftEngine 26.11 or 26.12.1 required";reason++;
    }
   }
  }
  if(versions!=1||checks!=2||reason!=1)throw new AssertionError("unexpected self-owned bytecode layout");
  var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);return w.toByteArray();
 }
 public static void main(String[] a)throws Exception{
  var src=new ZipFile(a[0]);try(var os=new JarOutputStream(Files.newOutputStream(Path.of(a[1])))){
   int count=0;for(var e:Collections.list(src.entries())){
    String name=e.getName();if(name.equals(G+".class"))throw new IOException("already patched");
    var fresh=new ZipEntry(name);fresh.setTime(e.getTime());os.putNextEntry(fresh);
    try(var data=src.getInputStream(e)){if(name.equals(TARGET)){os.write(update(data.readAllBytes()));count++;}else data.transferTo(os);}
    os.closeEntry();
   }
   if(count!=1)throw new IOException("missing exact target");
   var entry=new ZipEntry(G+".class");entry.setTimeLocal(java.time.LocalDateTime.of(2026,12,26,0,0));os.putNextEntry(entry);
   Files.copy(Path.of(a[2],G+".class"),os);os.closeEntry();
  }finally{src.close();}
 }
}
