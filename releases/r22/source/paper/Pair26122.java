package cn.bigblackdog.backpacks.integration;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
final class Pair26122 {
 static boolean supported(String existing, Object version) {
   return existing.equals(version)||"26.12.2".equals(version);
 }
 // Return true only to enter the existing structural checks, never instead of them.
 static boolean check(String existing,Object version,Path file,boolean bedrock)throws Exception{
   if(existing.equals(version))return true;
   if(!"26.12.2".equals(version)||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))return false;
   String expected=bedrock?"A728CB8DB0A42C4478B7760D943C1714DD763CF3B7C1CFE97CBF3CE563878558":"A0B00B5559B18A6DFEC82503698D617B998A8643EDB82165DA2844D849F72222";
   var digest=MessageDigest.getInstance("SHA-256");
   try(var in=Files.newInputStream(file)){
    byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;)digest.update(b,0,n);
   }
   return MessageDigest.isEqual(digest.digest(),HexFormat.of().parseHex(expected));
 }
}
