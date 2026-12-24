import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
public final class SealFast145C {
 static String hash(Path p)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));}
 static byte[] get(ZipFile f,String k)throws Exception{try(var s=f.getInputStream(f.getEntry(k))){return s.readAllBytes();}}
 static void check(boolean b,String what){if(!b)throw new AssertionError(what);}
 static void put(ZipOutputStream out,String k,long ms,byte[] b)throws Exception{var z=new ZipEntry(k);z.setTime(ms);out.putNextEntry(z);out.write(b);out.closeEntry();}
 public static void main(String[] a)throws Exception{
  boolean core=a[0].equals("core");Path input=Path.of(a[1]),compiled=Path.of(a[2]),output=Path.of(a[3]);
  String h=core?"c88bf2d7648b7b890fc04b98197cde530151d69b49d6f7d6acfadf4f8e7d2d69":"f5b7d090a47b57019aad99cbe41120de10ca5cae3e1f22245143d7476e9d0350";
  check(h.equals(hash(input)),"exact base");
  String p=core?"org/geysermc/geyser/session/WearNative138":"cn/bigblackdog/backpacks/proof/NativeOrdinary140";
  var replace=core?Set.of(p+".class",p+"$View.class",p+"$Fields.class",p+"$Carrier.class"):Set.of(p+"$Watch.class");
  String extra=p+"$FastTicket.class";
  try(var in=new ZipFile(input.toFile());var out=new ZipOutputStream(Files.newOutputStream(output,StandardOpenOption.CREATE_NEW))){
   for(var k:Collections.list(in.entries()))put(out,k.getName(),k.getTime(),replace.contains(k.getName())?Files.readAllBytes(compiled.resolve(k.getName())):get(in,k.getName()));
   if(core){check(in.getEntry(extra)==null,"no duplicate");put(out,extra,1798070400000L,Files.readAllBytes(compiled.resolve(extra)));}
  }
  int delta=0;
  try(var in=new ZipFile(input.toFile());var out=new ZipFile(output.toFile())){
   check(out.size()==in.size()+(core?1:0),"bounded entry delta");
   for(var k:Collections.list(in.entries()))if(!Arrays.equals(get(in,k.getName()),get(out,k.getName()))){check(replace.contains(k.getName()),"unexpected "+k.getName());delta++;}
  }
  check(delta>0&&delta<=replace.size(),"exact narrow deltas");
  System.out.println("R15C_SEAL_OK "+a[0]+" modified="+delta+" added="+(core?1:0)+" sha="+hash(output));
 }
}
