import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

final class SealRelease149 {
 static final String ROOT="org/geysermc/geyser/session/";
 static final String SEAT=ROOT+"WearNativeSeat134";
 static final String POLICY=ROOT+"BedrockRelease149";
 static final String SIG="(Lorg/geysermc/geyser/session/GeyserSession;)Z";
 static final String PROOF="cn/bigblackdog/backpacks/proof/";
 static byte[] classBytes(ZipFile file,String name)throws Exception{
     try(var r=file.getInputStream(file.getEntry(name))){return r.readAllBytes();}
 }
 static byte[] seat(byte[] input){
     var cr=new ClassReader(input);var out=new ClassWriter(cr,ClassWriter.COMPUTE_MAXS);int[] count={0};
     cr.accept(new ClassVisitor(Opcodes.ASM9,out){
       public MethodVisitor visitMethod(int access,String n,String d,String signature,String[] exceptions){
         var m=super.visitMethod(access,n,d,signature,exceptions);
         if(!n.equals("verifyAuth")||!d.equals(SIG))return m;
         count[0]++;return new MethodVisitor(Opcodes.ASM9){
           public void visitEnd(){
              m.visitCode();var deny=new Label();
              for(String flag:List.of("dogbackpacks.wear134.nativeSeat","dogbackpacks.wear114.identity")) {
                m.visitLdcInsn(flag);m.visitMethodInsn(Opcodes.INVOKESTATIC,"java/lang/Boolean","getBoolean","(Ljava/lang/String;)Z",false);
                m.visitJumpInsn(Opcodes.IFEQ,deny);
              }
              m.visitVarInsn(Opcodes.ALOAD,0);m.visitMethodInsn(Opcodes.INVOKESTATIC,POLICY,"usable",SIG,false);
              m.visitJumpInsn(Opcodes.IFEQ,deny);
              m.visitFieldInsn(Opcodes.GETSTATIC,SEAT,"READY","Ljava/util/Set;");
              m.visitVarInsn(Opcodes.ALOAD,0);m.visitMethodInsn(Opcodes.INVOKEINTERFACE,"java/util/Set","contains","(Ljava/lang/Object;)Z",true);
              m.visitInsn(Opcodes.IRETURN);
              m.visitLabel(deny);m.visitFrame(Opcodes.F_SAME,0,null,0,null);
              m.visitInsn(Opcodes.ICONST_0);m.visitInsn(Opcodes.IRETURN);m.visitMaxs(2,1);m.visitEnd();
           }
         };
       }
     },0);
     if(count[0]!=1)throw new IllegalStateException("Expected exact native seat gate");return out.toByteArray();
 }
 static byte[] quiet(byte[] input, boolean ownR8){
     var cr=new ClassReader(input);var out=new ClassWriter(cr,ClassWriter.COMPUTE_MAXS);int[] stopped={0};
     cr.accept(new ClassVisitor(Opcodes.ASM9,out){
       public MethodVisitor visitMethod(int access,String name,String desc,String sig,String[] ex){
         var m=super.visitMethod(access,name,desc,sig,ex);
         boolean block=ownR8&&name.equals("admitted")&&desc.equals("(Lorg/geysermc/geyser/api/event/bedrock/SessionJoinEvent;)V");
         return new MethodVisitor(Opcodes.ASM9,m){
           @Override public void visitCode(){
             if(block){stopped[0]++;super.visitCode();super.visitInsn(Opcodes.RETURN);super.visitMaxs(0,2);super.visitEnd();}
             else super.visitCode();
           }
           @Override public void visitMethodInsn(int op,String owner,String n,String d,boolean itf){
              if(n.equals("info")&&d.equals("(Ljava/lang/String;)V")&&owner.endsWith("ExtensionLogger")){
                 stopped[0]++;
                 super.visitInsn(Opcodes.POP2);
              }else super.visitMethodInsn(op,owner,n,d,itf);
           }
         };
       }
     },0);
     if(stopped[0]==0)throw new IllegalStateException("Expected diagnostic site");return out.toByteArray();
 }
 // Remove the old single-viewer R8 watchdog without suppressing its asset subscription.
 static byte[] noR8Watch(byte[] input){
     var cr=new ClassReader(input);var out=new ClassWriter(cr,ClassWriter.COMPUTE_MAXS);int[] stopped={0};
     cr.accept(new ClassVisitor(Opcodes.ASM9,out){
       public MethodVisitor visitMethod(int access,String name,String desc,String sig,String[] ex){
         var m=super.visitMethod(access,name,desc,sig,ex);
         if(!name.equals("admitted")||!desc.equals("(Lorg/geysermc/geyser/api/event/bedrock/SessionJoinEvent;)V"))return m;
         stopped[0]++;
         return new MethodVisitor(Opcodes.ASM9){
           @Override public AnnotationVisitor visitAnnotation(String t,boolean v){return m.visitAnnotation(t,v);}
           @Override public void visitEnd(){m.visitCode();m.visitInsn(Opcodes.RETURN);m.visitMaxs(0,2);m.visitEnd();}
         };
       }
     },0);
     if(stopped[0]!=1)throw new IllegalStateException("Expected exact R8 watchdog");return out.toByteArray();
 }
 static void main0(String... a)throws Exception{
     var mode=a[0];var replacements=new LinkedHashMap<String,byte[]>();
     try(var in=new ZipFile(a[1])){
       if(mode.equals("core")){
         for(var c:List.of("MergedBedrockPack146","WearNative138","MobileWear148","GroundPack140","BedrockRelease149","BedrockRelease149$Receipt")){
            var name=ROOT+c+".class";replacements.put(name,Files.readAllBytes(Path.of(a[2],name)));
         }
         replacements.put(SEAT+".class",seat(classBytes(in,SEAT+".class")));
       }else if(mode.equals("r8")){
          var n=PROOF+"NativeModel138.class";replacements.put(n,quiet(noR8Watch(classBytes(in,n)),false));
       }else if(mode.equals("r10")){
          for(String c:List.of("NativeOrdinary140","NativeOrdinary140$Watch")){var n=PROOF+c+".class";replacements.put(n,quiet(classBytes(in,n),false));}
       }else if(mode.equals("r15")){
          var n=PROOF+"OrdinaryShell145.class";replacements.put(n,quiet(classBytes(in,n),false));
       }else throw new IllegalArgumentException(mode);
       var permitted=Set.copyOf(replacements.keySet());
       try(var out=new ZipOutputStream(Files.newOutputStream(Path.of(a[3])))){
          for(var en=in.entries();en.hasMoreElements();){
            var old=en.nextElement();String n=old.getName();var v=replacements.remove(n);
            out.putNextEntry(entry(n));if(v==null){try(var src=in.getInputStream(old)){src.transferTo(out);}}else out.write(v);out.closeEntry();
          }
          for(var e:replacements.entrySet()){out.putNextEntry(entry(e.getKey()));out.write(e.getValue());out.closeEntry();}
       }
       Set<String> found=new HashSet<>();
       try(var out=new ZipFile(a[3])){
         for(var en=in.entries();en.hasMoreElements();){var e=en.nextElement();var n=e.getName();if(out.getEntry(n)==null)throw new IllegalStateException("Removed: "+n);
           if(!Arrays.equals(classBytes(in,n),classBytes(out,n)))found.add(n);}
         for(var en=out.entries();en.hasMoreElements();){var e=en.nextElement();if(in.getEntry(e.getName())==null)found.add(e.getName());}
       }
       if(!found.equals(permitted))throw new IllegalStateException(mode+" scope mismatch "+found);
       System.out.println(mode+" verified differences "+new TreeSet<>(found));
     }
 }
 static ZipEntry entry(String n){var e=new ZipEntry(n);e.setTime(0L);return e;}
 public static void main(String... a)throws Exception{main0(a);}
}
