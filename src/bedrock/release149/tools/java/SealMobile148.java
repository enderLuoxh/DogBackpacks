import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

final class SealMobile148 {
 static final String W="org/geysermc/geyser/session/WearNative138";
 static final String M="org/geysermc/geyser/session/MobileWear148";
 static final String S="(Lorg/geysermc/geyser/session/GeyserSession;)Z";
 static final String G="(ZLjava/lang/String;Lorg/geysermc/geyser/api/connection/GeyserConnection;)Z";
 public static void main(String... a)throws Exception{
   try(var in=new ZipFile(a[1])){
     var mode=a[0];
     Map<String,byte[]> updates=new HashMap<>();
     if(mode.equals("core")){
       var root="org/geysermc/geyser/session/";
       var c=Path.of(a[2],root);
       for(var name:List.of("MergedBedrockPack146.class","WearNative138.class","MobileWear148.class"))
         updates.put(root+name,Files.readAllBytes(c.resolve(name)));
     }else{
       var shortName=switch(mode){case "r8"->"NativeModel138";case "r10"->"NativeOrdinary140";case "r15"->"OrdinaryShell145";default->throw new IllegalArgumentException(mode);};
       var owner="cn/bigblackdog/backpacks/proof/"+shortName;
       byte[] input=in.getInputStream(in.getEntry(owner+".class")).readAllBytes();
       var reader=new ClassReader(input);var writer=new ClassWriter(reader,0);int[] count={0};
       reader.accept(new ClassVisitor(Opcodes.ASM9,writer){
         public MethodVisitor visitMethod(int access,String n,String d,String sig,String[] exceptions){
           var mv=super.visitMethod(access,n,d,sig,exceptions);
           if(mode.equals("r8")?!n.equals("prepare"):!(n.equals("packs")||n.equals("join")))return mv;
           return new MethodVisitor(Opcodes.ASM9,mv){
             public void visitMethodInsn(int op,String o,String nm,String desc,boolean itf){
               if(mode.equals("r8")&&op==Opcodes.INVOKESTATIC&&owner.equals(o)&&nm.equals("selected")&&G.equals(desc)){
                 count[0]++;super.visitMethodInsn(op,M,"r8AssetOffer",G,false);return;
               }
               if(!mode.equals("r8")&&op==Opcodes.INVOKESTATIC&&W.equals(o)&&nm.equals("scope")&&S.equals(desc)){
                 count[0]++;super.visitMethodInsn(op,M,"ordinaryScope",S,false);return;
               }
               super.visitMethodInsn(op,o,nm,desc,itf);
             }
           };
         }
       },0);
       if(count[0]!=(mode.equals("r10")?2:1))throw new IllegalStateException("method anchor count "+count[0]);
       updates.put(owner+".class",writer.toByteArray());
     }
     try(var out=new ZipOutputStream(Files.newOutputStream(Path.of(a[3])))){
       for(var en=in.entries();en.hasMoreElements();){
         var e=en.nextElement();var replacement=updates.remove(e.getName());out.putNextEntry(fixed(e.getName()));
         if(replacement!=null)out.write(replacement);else try(var src=in.getInputStream(e)){src.transferTo(out);}
         out.closeEntry();
       }
       for(var ent:new TreeMap<>(updates).entrySet()){out.putNextEntry(fixed(ent.getKey()));out.write(ent.getValue());out.closeEntry();}
     }
     int replaced=0, added=0;
     try(var out=new ZipFile(a[3])){
       for(var en=in.entries();en.hasMoreElements();){
         var e=en.nextElement();var next=out.getEntry(e.getName());if(next==null)throw new IllegalStateException("removed "+e.getName());
         try(var x=in.getInputStream(e);var y=out.getInputStream(next)){
            if(!Arrays.equals(x.readAllBytes(),y.readAllBytes())){
               replaced++;System.out.println("changed "+e.getName());
               if(!e.getName().matches("(org/geysermc/geyser/session/(MergedBedrockPack146|WearNative138)|cn/bigblackdog/backpacks/proof/(NativeModel138|NativeOrdinary140|OrdinaryShell145))\\.class"))throw new IllegalStateException("out of scope");
            }
         }
       }
       for(var en=out.entries();en.hasMoreElements();){
         var e=en.nextElement();if(in.getEntry(e.getName())==null){added++;if(!e.getName().equals(M+".class"))throw new IllegalStateException("Unexpected new entry "+e.getName());System.out.println("added "+e.getName());}
       }
     }
     if(mode.equals("core")?(replaced!=2||added!=1):(replaced!=1||added!=0))throw new IllegalStateException("scope");
   }
 }
 static ZipEntry fixed(String n){var e=new ZipEntry(n);e.setTime(0L);return e;}
}
