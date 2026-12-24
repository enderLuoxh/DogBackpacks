import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

public final class SealMergedPack146 {
 static final String CORE="88024ecb9db62e48d215b887d2362bd5bc77392fe0d8b2e93f1b7dbc2905a4b4";
 static final String FUSE="7a5ae7d87dfee5b33f2f00bb4ffa954255fbb9b8e45bfcd7d1d00bcc0a387d82";
 static final String N="org/geysermc/geyser/", H=N+"session/MergedBedrockPack146";
 static final String UP=N+"network/bedrock/UpstreamPacketHandler";
 static final String EVENT=N+"event/type/SessionLoadResourcePacksEventImpl";
 static final String F="cn/bigblackdog/backpacks/proof/NativeFused141$ExactPackCompletion";
 static final String E="L"+EVENT+";", S="L"+N+"session/GeyserSession;";
 static final String RP="Lorg/cloudburstmc/protocol/bedrock/packet/ResourcePackClientResponsePacket;";
 static final String COMPLETE="("+S+"ZZ"+RP+E+")V";
 static void ck(boolean b,String m){if(!b)throw new AssertionError(m);}
 static String sha(Path p)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));}
 static byte[] entry(ZipFile f,String k)throws Exception{try(var i=f.getInputStream(Objects.requireNonNull(f.getEntry(k),k))){return i.readAllBytes();}}
 static void put(ZipOutputStream z,String k,long time,byte[] b)throws Exception{
   var e=new ZipEntry(k);e.setTime(time);z.putNextEntry(e);z.write(b);z.closeEntry();
 }
 static byte[] patch(byte[] a, boolean core){
   var cr=new ClassReader(a); ck(cr.getClassName().equals(core?UP:F),"exact owner");
   var cw=new ClassWriter(cr,ClassWriter.COMPUTE_MAXS);int[] hits=new int[5];
   cr.accept(new ClassVisitor(Opcodes.ASM9,cw){
     public MethodVisitor visitMethod(int access,String name,String desc,String sign,String[] ex){
       var mv=super.visitMethod(access,name,desc,sign,ex);
       boolean info=core&&name.equals("sendResourcePacksInfo")&&desc.equals("()V");
       boolean response=core&&name.equals("handle")&&desc.startsWith("("+RP+")");
       boolean fusion=!core&&name.equals("checked")&&desc.equals("("+S+")Z");
       if(!info&&!response&&!fusion)return mv;
       return new MethodVisitor(Opcodes.ASM9,mv){
         public void visitMethodInsn(int op,String owner,String m,String d,boolean isInterface){
           if(info&&op==Opcodes.INVOKEVIRTUAL&&owner.equals(EVENT)&&m.equals("isIntegratedPackActive")&&d.equals("()Z")){
             if(hits[0]++==0){ // after real dispatch, inside the existing !closed branch
               super.visitInsn(Opcodes.DUP);
               super.visitMethodInsn(Opcodes.INVOKESTATIC,H,"offer","("+E+")V",false);
             }
             super.visitMethodInsn(Opcodes.INVOKESTATIC,H,"integratedActive","("+E+")Z",false);
           }else if(response&&op==Opcodes.INVOKESTATIC&&m.equals("completion")&&d.equals(COMPLETE)&&
                 owner.equals(N+"session/WearNativeSeat134")){
             hits[1]++;super.visitMethodInsn(Opcodes.INVOKESTATIC,H,"seatCompletion",d,false);
           }else if(response&&op==Opcodes.INVOKESTATIC&&m.equals("completion")&&d.equals(COMPLETE)&&
                 owner.equals(N+"session/GroundPack140")){
             hits[2]++;super.visitMethodInsn(Opcodes.INVOKESTATIC,H,"groundCompletion",d,false);
           }else if(fusion&&op==Opcodes.INVOKEVIRTUAL&&owner.equals(EVENT)&&m.equals("getPacks")&&d.equals("()Ljava/util/Map;")){
             hits[3]++;
             super.visitMethodInsn(Opcodes.INVOKESTATIC,H,"proofPacks","("+E+")Ljava/util/Map;",false);
           }else super.visitMethodInsn(op,owner,m,d,isInterface);
         }
       };
     }
   },0);
   ck(core?(hits[0]==2&&hits[1]==1&&hits[2]==1&&hits[3]==0):hits[3]==2,"exact expected seams "+Arrays.toString(hits));
   return cw.toByteArray();
 }
 public static void main(String... a)throws Exception {
   boolean core=a[0].equals("core");
   Path in=Path.of(a[1]),compiled=Path.of(a[2]),out=Path.of(a[3]);
   ck((core?CORE:FUSE).equals(sha(in)),"baseline mismatch");
   var patchEntry=(core?UP:F)+".class";
   Set<String> inject=core?Set.of(H+".class",H+"$Witness.class"):Set.of();
   try(var f=new ZipFile(in.toFile());var z=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
     for(String n:inject)ck(f.getEntry(n)==null,"unexpected class collision");
     for(var e:Collections.list(f.entries())) {
       String k=e.getName();var b=entry(f,k);
       put(z,k,e.getTime(),k.equals(patchEntry)?patch(b,core):b);
     }
     for(String k:new TreeSet<>(inject))put(z,k,1798070400000L,Files.readAllBytes(compiled.resolve(k)));
   }
   int changed=0;
   try(var f=new ZipFile(in.toFile());var z=new ZipFile(out.toFile())){
     ck(z.size()==f.size()+inject.size(),"entry count");
     for(var e:Collections.list(f.entries())){
       String k=e.getName();if(!Arrays.equals(entry(f,k),entry(z,k))){ck(k.equals(patchEntry),"unexpected changed "+k);changed++;}
     }
   }
   ck(changed==1,"must patch exactly one archive member");
   System.out.println("MERGED146_SEAL_OK "+a[0]+" replaced=1 added="+inject.size()+" SHA="+sha(out));
 }
}
