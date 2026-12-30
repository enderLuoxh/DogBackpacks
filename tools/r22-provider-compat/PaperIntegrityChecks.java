package cn.bigblackdog.backpacks.integration;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
public final class PaperIntegrityChecks {
 static int count;
 static Path trust=Path.of("../dogbackpacks-trust"), key=trust.resolve("r22.pub"), manifest=trust.resolve("r22.release");
 static void ck(String label,boolean actual,boolean expected){if(actual!=expected)throw new AssertionError(label+" "+actual);count++;System.out.println("PASS "+label+" => "+actual);}
 static boolean pack(Path file,boolean bed,String v){
  try{return bed?GroundAssetContract26121.bedrockPack(file,"",v):GroundAssetContract26121.javaPack(file,"",v);}
  catch(Exception|LinkageError denied){return false;}
 }
 static void flip(Path p)throws Exception{try(var f=new RandomAccessFile(p.toFile(),"rw")){f.seek(42);int data=f.read();f.seek(42);f.write(data ^ 1);}}
 static void sign(String body)throws Exception{
  var kp=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
  var sig=Signature.getInstance("Ed25519");sig.initSign(kp.getPrivate());sig.update(body.getBytes(StandardCharsets.US_ASCII));
  Files.write(key,kp.getPublic().getEncoded());Files.writeString(manifest,body+"signature="+HexFormat.of().formatHex(sig.sign())+"\n");
 }
 static void mainTests(Path fixtures,Path liveJava)throws Exception{
  Files.createDirectories(trust);
  var publicBytes=Files.readAllBytes(fixtures.resolve("r22.pub"));
  var text=Files.readString(fixtures.resolve("r22.release"));
  var body=text.substring(0,text.indexOf("signature="));
  Files.write(key,publicBytes);Files.writeString(manifest,text);
  Path ce=Path.of("proven.cedata"), java=Path.of("proven.zip");
  Files.copy(fixtures.resolve("craftengine.cedata"),ce,StandardCopyOption.REPLACE_EXISTING);
  Files.copy(liveJava,java,StandardCopyOption.REPLACE_EXISTING);
  for(String label:List.of("26.11","26.12.2","26.12.3","different-label")){
   ck("signed CE "+label,pack(ce,true,label),true);ck("signed Java "+label,pack(java,false,label),true);
  }
  flip(ce);ck("modified CE rejected",pack(ce,true,"26.12.2"),false);flip(ce);
  flip(java);ck("modified Java rejected",pack(java,false,"26.12.2"),false);flip(java);
  ck("missing CE",pack(Path.of("missing.cedata"),true,"26.12.2"),false);
  Files.delete(manifest);ck("missing manifest",pack(ce,true,"26.12.2"),false);
  Files.writeString(manifest,text.replaceFirst("java=.","java=F"));ck("modified manifest",pack(ce,true,"26.12.2"),false);
  Files.writeString(manifest,text);Files.delete(key);ck("missing public key",pack(java,false,"26.12.2"),false);
  Files.write(key,new byte[44]);ck("invalid public key",pack(ce,true,"26.12.2"),false);
  Path incomplete=Path.of("incomplete.zip");
  try(var z=new ZipOutputStream(Files.newOutputStream(incomplete))){z.putNextEntry(new ZipEntry("pack.mcmeta"));z.write(123);}
  var digest=HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(incomplete)));
  sign(body.replaceAll("java=[A-F0-9]+","java="+digest).replaceAll("cedata=[A-F0-9]+","cedata="+digest));
  ck("signed incomplete Java",pack(incomplete,false,"26.12.2"),false);
  ck("signed incomplete CE",pack(incomplete,true,"26.12.2"),false);
  Files.write(key,publicBytes);Files.writeString(manifest,text);
  ck("restored CE",pack(ce,true,"26.12.2"),true);ck("restored Java",pack(java,false,"26.12.2"),true);
  System.out.println("PAPER_SIGNED_PACK_OK checks="+count);
 }
 public static void main(String[]a)throws Exception {mainTests(Path.of(a[0]),Path.of(a[1]));}
}