import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

public final class PatchLayout142 {
 static final String ROOT="cn/bigblackdog/backpacks/integration/", ARMOR=ROOT+"ArmorFusion", JOURNAL=ROOT+"OriginalGroundEvents56", NEW=ROOT+"ReleaseDataLayout";
 static final String PATH="Ljava/nio/file/Path;", METHOD="("+PATH+")"+PATH;
 static byte[] patch(String name,byte[] org){
  var reader=new ClassReader(org);var writer=new ClassWriter(reader,0);int[] count={0};
  reader.accept(new ClassVisitor(Opcodes.ASM9,writer){
   @Override public MethodVisitor visitMethod(int flag,String m,String desc,String sig,String[] except){
    var downstream=super.visitMethod(flag,m,desc,sig,except);
    if(name.equals(ARMOR)&&m.equals("persistent")&&desc.equals("(L"+ROOT+"BackpackNbt;"+PATH+")L"+ARMOR+";")){
     // Replace only the key loader. The old generator cannot run if a key disappears.
     downstream.visitCode();
     downstream.visitTypeInsn(Opcodes.NEW,ARMOR);
     downstream.visitInsn(Opcodes.DUP);
     downstream.visitVarInsn(Opcodes.ALOAD,0);
     downstream.visitVarInsn(Opcodes.ALOAD,1);
     downstream.visitMethodInsn(Opcodes.INVOKESTATIC,NEW,"readRuntimeKey","("+PATH+")[B",false);
     downstream.visitMethodInsn(Opcodes.INVOKESPECIAL,ARMOR,"<init>","(L"+ROOT+"BackpackNbt;[B)V",false);
     downstream.visitInsn(Opcodes.ARETURN);
     downstream.visitMaxs(4,2);
     downstream.visitEnd();
     count[0]++;
     return null;
    }
    if(name.equals(JOURNAL)&&m.equals("<init>")){
     return new MethodVisitor(Opcodes.ASM9,downstream) {
      @Override public void visitLdcInsn(Object v){
       if("support-drop63".equals(v)){super.visitMethodInsn(Opcodes.INVOKESTATIC,NEW,"runtime",METHOD,false);count[0]++;}
       super.visitLdcInsn(v);
      }
     };
    }
    return downstream;
   }
  },0);
  if(count[0]!=1)throw new AssertionError("unexpected anchor "+name+" "+count[0]);
  return writer.toByteArray();
 }
 static String sha(byte[] in)throws Exception{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(in));}
 public static void main(String[] a)throws Exception{
  Path input=Path.of(a[0]),output=Path.of(a[1]),build=Path.of(a[2]);
  if(!sha(Files.readAllBytes(input)).equals("a725d24f04c68967196da9b42c5f9dd3787a5a9724bddd49b07c3fec5ad081f1"))throw new IllegalArgumentException("input pin: exact A725 only");
  try(var src=new ZipFile(input.toFile());var dst=new ZipOutputStream(Files.newOutputStream(output,StandardOpenOption.CREATE_NEW))){
   int count=0;
   for(var e:Collections.list(src.entries())){
    String n=e.getName();byte[] b;
    try(var s=src.getInputStream(e)){b=s.readAllBytes();}
    if(n.equals(ARMOR+".class")||n.equals(JOURNAL+".class")){
      String initial=sha(b);b=patch(n.substring(0,n.length()-6),b);count++;
      System.out.println(n+" prior_sha="+initial+" canonical_sha="+sha(b));
    }
    var ent=new ZipEntry(n);ent.setTime(e.getTime());dst.putNextEntry(ent);dst.write(b);dst.closeEntry();
   }
   if(count!=2)throw new AssertionError("wrong class count");
   for(var n:List.of(NEW+".class",NEW+"$Change.class")){
     var e=new ZipEntry(n);e.setTime(0);dst.putNextEntry(e);Files.copy(build.resolve(n),dst);dst.closeEntry();
   }
  }
  System.out.println("DogBackpacks r142 sha="+sha(Files.readAllBytes(output)));
 }
}
