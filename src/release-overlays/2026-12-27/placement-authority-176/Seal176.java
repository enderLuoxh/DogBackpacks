import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.security.*;
import org.objectweb.asm.*;
public class Seal176 {
 static final String P="cn/bigblackdog/backpacks/integration/";
 static final Set<String> N=Set.of(P+"GroundAdmission48.class",P+"OwnedClaimPickupDomain.class");
 static final String OLD="66375d5f6f9c8cd3f635556cee141236266f0ff14f4a1b4e2569a7c3de6ac866";
 static String sha(Path p)throws Exception{return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));}
 static byte[] transform(byte[] b){
  var r=new ClassReader(b);var w=new ClassWriter(r,0);int[] hits={0};
  r.accept(new ClassVisitor(Opcodes.ASM9,w){public MethodVisitor visitMethod(int access,String name,String desc,String signature,String[] exceptions){
   return new MethodVisitor(Opcodes.ASM9,super.visitMethod(access,name,desc,signature,exceptions)){
    boolean next;
    public void visitLdcInsn(Object v){next=OLD.equals(v);super.visitLdcInsn(next?"approved service identity, no archive fingerprint":v);}
    public void visitMethodInsn(int opcode,String owner,String called,String d,boolean itf){
     if(next){
      if(opcode!=Opcodes.INVOKESTATIC||!d.equals("(Ljava/lang/Class;Ljava/lang/String;)Z")
         ||!(owner.equals(P+"GroundAdmission48")&&called.equals("pinned")||owner.equals(P+"GroundShell48")&&called.equals("classMatches")))
        throw new IllegalStateException("unexpected provider site");
      super.visitInsn(Opcodes.POP2);super.visitInsn(Opcodes.ICONST_1);hits[0]++;next=false;return;
     }
     super.visitMethodInsn(opcode,owner,called,d,itf);
    }
   };
  }},0);
  if(hits[0]!=1)throw new IllegalStateException("expected exactly one pin site");
  return w.toByteArray();
 }
 public static void main(String[] a)throws Exception{
  Path base=Path.of(a[0]),out=Path.of(a[1]);
  if(!sha(base).equals("428531D9DFCC2159F49338FC8BD45DA62EC6EE4168F9E0A3D86FE4BA73345F7F"))throw new IllegalArgumentException("wrong base");
  try(var zip=new ZipFile(base.toFile());var dst=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
   for(var it=zip.entries();it.hasMoreElements();){var e=it.nextElement();var name=e.getName();
    if(name.matches("META-INF/[^/]+\\.(SF|RSA|DSA|EC)"))throw new IllegalStateException("signed archive");
    var z=new ZipEntry(name);z.setTime(0);dst.putNextEntry(z);
    try(var in=zip.getInputStream(e)){if(N.contains(name))dst.write(transform(in.readAllBytes()));else in.transferTo(dst);}dst.closeEntry();
   }
  }
  var changes=new TreeSet<String>();
  try(var x=new ZipFile(base.toFile());var y=new ZipFile(out.toFile())){
   if(x.size()!=y.size())throw new IllegalStateException("archive size");
   for(var it=x.entries();it.hasMoreElements();){var e=it.nextElement();var z=y.getEntry(e.getName());if(z==null)throw new IllegalStateException("missing entry");
    try(var u=x.getInputStream(e);var v=y.getInputStream(z)){if(!Arrays.equals(u.readAllBytes(),v.readAllBytes()))changes.add(e.getName());}
   }
  }
  if(!changes.equals(N))throw new IllegalStateException("unexpected entries");
  System.out.println("EXACT_ARCHIVE_DELTA "+changes+" SHA256="+sha(out));
 }
}
