package org.geysermc.geyser.session;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

public final class PatchBody118 {
 static final String ENTITY="org/geysermc/geyser/entity/type/Entity";
 static final String SESSION="org/geysermc/geyser/session/GeyserSession";
 static final String P="Lorg/cloudburstmc/protocol/bedrock/packet/BedrockPacket;";
 static final String H="org/geysermc/geyser/session/WearBody118";
 static final String U="org/geysermc/geyser/network/bedrock/UpstreamPacketHandler";
 static final String C="net/momirealms/craftengine/bedrock/geyser/CraftEngineGeyserExtension";
 static final String S="Lorg/geysermc/geyser/session/GeyserSession;";
 static final String R="Lorg/cloudburstmc/protocol/bedrock/packet/ResourcePackClientResponsePacket;";
 static final String L="Lorg/geysermc/geyser/event/type/SessionLoadResourcePacksEventImpl;";
 static final String E="Lorg/geysermc/geyser/api/event/lifecycle/GeyserDefineEntityPropertiesEvent;";
 static void patch(Path jar,Path out,String cls,String expected)throws Exception{
  if(!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar))).equalsIgnoreCase(expected))throw new AssertionError("exact baseline");
  byte[] b;try(var z=new ZipFile(jar.toFile());var i=z.getInputStream(z.getEntry(cls+".class"))){b=i.readAllBytes();}
  var r=new ClassReader(b);var w=new ClassWriter(r,ClassWriter.COMPUTE_MAXS);int[] count={0};
  r.accept(new ClassVisitor(Opcodes.ASM9,w){
   public MethodVisitor visitMethod(int a,String n,String d,String s,String[] e){
    var m=super.visitMethod(a,n,d,s,e);
    if(!((cls.equals(U)&&n.equals("handle")&&d.startsWith("("+R+")"))||
                  (cls.equals(C)&&n.equals("onDefineEntityProperties")&&d.equals("("+E+")V"))||
         (cls.equals(ENTITY)&&(n.equals("spawnEntity")||n.equals("despawnEntity"))&&d.equals("()V"))||
         (cls.equals(SESSION)&&n.equals("sendUpstreamPacket")&&d.equals("("+P+")V"))))return m;
    return new MethodVisitor(Opcodes.ASM9,m){
     public void visitCode(){
      super.visitCode();
      if(cls.equals(SESSION)){
       count[0]++;var go=new Label();
       super.visitVarInsn(Opcodes.ALOAD,0);super.visitVarInsn(Opcodes.ALOAD,1);
       super.visitMethodInsn(Opcodes.INVOKESTATIC,H,"suppressSecondary","("+S+P+")Z",false);
       super.visitJumpInsn(Opcodes.IFEQ,go);super.visitInsn(Opcodes.RETURN);
       super.visitLabel(go);super.visitFrame(Opcodes.F_SAME,0,null,0,null);
      }
     }
     public void visitMethodInsn(int op,String owner,String name,String desc,boolean iface){
      if(cls.equals(ENTITY)&&op==Opcodes.INVOKEVIRTUAL&&owner.equals(SESSION)&&name.equals("sendUpstreamPacket")&&desc.equals("("+P+")V")){
       count[0]++;super.visitVarInsn(Opcodes.ALOAD,0);
       super.visitMethodInsn(Opcodes.INVOKESTATIC,H,n.equals("spawnEntity")?"spawn":"despawn","("+S+P+"L"+ENTITY+";)V",false);
       return;
      }
      super.visitMethodInsn(op,owner,name,desc,iface);
     }
     public void visitFieldInsn(int op,String owner,String name,String desc){
      super.visitFieldInsn(op,owner,name,desc);
      if(cls.equals(U)&&op==Opcodes.PUTFIELD&&owner.equals(U)&&name.equals("finishedResourcePackSending")&&desc.equals("Z")){
       count[0]++;
       super.visitVarInsn(Opcodes.ALOAD,0);super.visitFieldInsn(Opcodes.GETFIELD,U,"session",S);
       super.visitVarInsn(Opcodes.ALOAD,0);super.visitFieldInsn(Opcodes.GETFIELD,U,"sentResourcePackStack","Z");
       super.visitVarInsn(Opcodes.ALOAD,0);super.visitFieldInsn(Opcodes.GETFIELD,U,"finishedResourcePackSending","Z");
       super.visitVarInsn(Opcodes.ALOAD,1);
       super.visitVarInsn(Opcodes.ALOAD,0);super.visitFieldInsn(Opcodes.GETFIELD,U,"resourcePackLoadEvent",L);
       super.visitMethodInsn(Opcodes.INVOKESTATIC,H,"nativeCompletion","("+S+"ZZ"+R+L+")V",false);
      }
     }
     public void visitInsn(int op){
      if(cls.equals(C)&&op==Opcodes.RETURN){
       count[0]++;super.visitVarInsn(Opcodes.ALOAD,1);
       super.visitMethodInsn(Opcodes.INVOKESTATIC,H,"register","("+E+")V",false);
      }super.visitInsn(op);
     }
    };
   }
  },0);
  if(count[0]!=(cls.equals(ENTITY)?2:1))throw new AssertionError(cls+" expected exactly 1 target seam vs "+count[0]);
  var f=out.resolve(cls+".class");Files.createDirectories(f.getParent());Files.write(f,w.toByteArray());
 }
 public static void main(String[] a)throws Exception{
  patch(Path.of(a[0]),Path.of(a[2]),U,"7EBF7C35068C6404A29DACD3836540C86D8ED70C5AE3C3DB6E73060D4E6850C4");
  patch(Path.of(a[0]),Path.of(a[2]),ENTITY,"7EBF7C35068C6404A29DACD3836540C86D8ED70C5AE3C3DB6E73060D4E6850C4");
  patch(Path.of(a[0]),Path.of(a[2]),SESSION,"7EBF7C35068C6404A29DACD3836540C86D8ED70C5AE3C3DB6E73060D4E6850C4");
  patch(Path.of(a[1]),Path.of(a[2]),C,"48315947BB9147130C7B8494C3255580B93A81FAA62B2E21CDA32859CAA70AAF");
 }
}


