
import java.nio.file.*;import java.security.*;import java.util.*;import java.util.zip.*;import org.objectweb.asm.*;
public final class PatchNativeSeat134 {
 static final String SESSION="org/geysermc/geyser/session/GeyserSession", UP="org/geysermc/geyser/network/bedrock/UpstreamPacketHandler";
 static final String OLD="org/geysermc/geyser/session/WearBody118", NEW="org/geysermc/geyser/session/WearNativeSeat134";
 static final String P="Lorg/cloudburstmc/protocol/bedrock/packet/BedrockPacket;";
 static final String S="L"+SESSION+";";
 static final String R="Lorg/cloudburstmc/protocol/bedrock/packet/ResourcePackClientResponsePacket;";
 static final String E="Lorg/geysermc/geyser/event/type/SessionLoadResourcePacksEventImpl;";
 static final String SEND_DESC="("+P+")V";
 static final String OUT_DESC="("+S+P+")Z";
 static final String COMPLETE_DESC="("+S+"ZZ"+R+E+")V";
 static final String HASH="9480cb4b08d29f529d1baf5286224b642c5bee84b15c015e6a1e53be329659ca";
 static void ck(boolean a,String m){if(!a)throw new AssertionError(m);}
 static byte[] read(ZipFile f,String n)throws Exception{try(var r=f.getInputStream(Objects.requireNonNull(f.getEntry(n),n))){return r.readAllBytes();}}
 static String sha(Path p)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));}
 static byte[] replace(byte[] source,String c){
   var cr=new ClassReader(source);var cw=new ClassWriter(cr,0);
   boolean egress=c.equals(SESSION);var count=new int[1];
   cr.accept(new ClassVisitor(Opcodes.ASM9,cw){
     @Override public MethodVisitor visitMethod(int a,String n,String d,String s,String[] e){
       var m=super.visitMethod(a,n,d,s,e);
       boolean method=egress?n.equals("sendUpstreamPacket")&&d.equals(SEND_DESC):n.equals("handle")&&d.startsWith("("+R+")");
       if(!method)return m;
       return new MethodVisitor(Opcodes.ASM9,m){
         @Override public void visitMethodInsn(int op,String owner,String name,String dt,boolean iface){
           if(op==Opcodes.INVOKESTATIC&&owner.equals(OLD)&&name.equals(egress?"suppressSecondary":"nativeCompletion")
              &&dt.equals(egress?OUT_DESC:COMPLETE_DESC)&&!iface){
             count[0]++;super.visitMethodInsn(op,NEW,egress?"observe":"completion",dt,false);
           } else super.visitMethodInsn(op,owner,name,dt,iface);
         }
       };
     }
   },0);
   ck(count[0]==1,"one exact original seam "+c);
   return cw.toByteArray();
 }
 public static void main(String[] a)throws Exception{
   Path baseline=Path.of(a[0]),classes=Path.of(a[1]),built=Path.of(a[2]);ck(sha(baseline).equals(HASH),"exact Geyser baseline");
   var changes=new LinkedHashMap<String,byte[]>();var added=Set.of(NEW+".class",NEW+"$Layout.class",NEW+"$Witness.class");
   for(String x:added)changes.put(x,Files.readAllBytes(classes.resolve(x)));
   try(var z=new ZipFile(baseline.toFile());var out=new ZipOutputStream(Files.newOutputStream(built,StandardOpenOption.CREATE_NEW))){
     for(String n:added)ck(z.getEntry(n)==null,"distinct added helper only");
     for(String n:List.of(UP,SESSION))changes.put(n+".class",replace(read(z,n+".class"),n));
     var seen=new HashSet<String>();
     for(var e:Collections.list(z.entries())){
       ck(seen.add(e.getName()),"duplicate baseline entry");
       var ne=new ZipEntry(e.getName());ne.setTime(e.getTime());out.putNextEntry(ne);
       if(changes.containsKey(e.getName()))out.write(changes.get(e.getName()));
       else try(var in=z.getInputStream(e)){in.transferTo(out);}
       out.closeEntry();
     }
     for(String x:new TreeSet<>(added)){
       var e=new ZipEntry(x);e.setTime(1766448000000L);out.putNextEntry(e);out.write(changes.get(x));out.closeEntry();
     }
   }
   try(var a0=new ZipFile(baseline.toFile());var n=new ZipFile(built.toFile())){
     ck(a0.size()+3==n.size(),"three helper compiled files only");
     for(var e:Collections.list(a0.entries())){
       var key=e.getName();var after=read(n,key);var old=read(a0,key);
       if(changes.containsKey(key))ck(!Arrays.equals(old,after)&&Arrays.equals(changes.get(key),after),"only exact replaced entries");
       else ck(Arrays.equals(old,after),"unchanged "+key);
     }
   }
   System.out.printf("GEYSER_SEAT_BRIDGE_SEALED replacements=2 new=3 sha256=%s%n",sha(built));
 }
}
