import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.security.*;
import net.momirealms.craftengine.bedrock.geyser.pack.GeyserExtensionData;
import net.momirealms.craftengine.bedrock.geyser.libs.gson.*;

public class DyeArchive127 {
 static byte[] read(ZipFile z,String name)throws Exception{try(var in=z.getInputStream(Objects.requireNonNull(z.getEntry(name),name))){return in.readAllBytes();}}
 static String sha(byte[] b)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
 static void unpack(ZipFile z,Path d,Set<String> skip)throws Exception{
  for(var i:Collections.list(z.entries())){
   if(skip.contains(i.getName()))continue;
   var t=d.resolve(i.getName()).normalize();
   if(!t.startsWith(d)||i.getName().contains("\\"))throw new IOException("nonlocal entry");
   if(i.isDirectory()){Files.createDirectories(t);continue;}
   Files.createDirectories(t.getParent());try(var in=z.getInputStream(i)){Files.copy(in,t);}
  }
 }
 static JsonObject manifest(ZipFile nested)throws Exception{
  return JsonParser.parseString(new String(read(nested,"manifest.json"),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
 }
 public static void main(String[] a)throws Exception{
  Path old=Path.of(a[0]),draft=Path.of(a[1]),out=Path.of(a[2]).toAbsolutePath(), proof=Path.of(a[3]).toAbsolutePath();
  if(!sha(Files.readAllBytes(old)).equals("bd6a471b03513c3034c188ab8eb8a56e6dcc78f77bea810659a16c74cedcffa9"))throw new AssertionError("exact parent");
  Files.createDirectories(proof);var work=Files.createTempDirectory(proof,"writer-");
  Path client=Files.createDirectory(work.resolve("client")), data=Files.createDirectory(work.resolve("data"));
  try(var original=new ZipFile(old.toFile());var nested=new ZipFile(draft.toFile())){
   unpack(original,data,Set.of("client.mcpack"));unpack(nested,client,Set.of());
   var h=manifest(nested).getAsJsonObject("header");
   var writer=Class.forName("net.momirealms.craftengine.core.pack.bedrock.BedrockPackArchive").getDeclaredMethod("write",Path.class,Path.class,Path.class,boolean.class,String.class,String.class);
   writer.setAccessible(true);
   writer.invoke(null,client,data,out.resolve("craftengine.cedata"),false,h.get("name").getAsString(),h.get("description").getAsString());
   try(var result=new ZipFile(out.resolve("craftengine.cedata").toFile())){
    for(var e:Collections.list(original.entries()))
     if(!Set.of("craftengine/client.sha256","craftengine/client-content.sha256","client.mcpack").contains(e.getName())&&
        !Arrays.equals(read(original,e.getName()),read(result,e.getName())))throw new AssertionError("CEDATA side effect "+e.getName());
    var bytes=read(result,"client.mcpack");var mc=out.resolve("crafted-client.mcpack");Files.write(mc,bytes);
    try(var real=new ZipFile(mc.toFile())){
     for(var e:Collections.list(nested.entries()))
      if(!e.getName().equals("manifest.json")&&!e.isDirectory()&&!Arrays.equals(read(nested,e.getName()),read(real,e.getName())))
       throw new AssertionError("writer changed resources unexpectedly "+e.getName());
     var header=manifest(real).getAsJsonObject("header");
     Files.writeString(out.resolve("PACK.identity"),header.get("uuid").getAsString()+"\n"+header.getAsJsonArray("version")+"\n"+sha(bytes)+"\n"+sha(Files.readAllBytes(out.resolve("craftengine.cedata")))+"\n");
    }
   }
  }
  var loader=Class.forName("net.momirealms.craftengine.bedrock.geyser.pack.GeyserExtensionData");
  var api=Arrays.stream(loader.getDeclaredMethods()).filter(m->m.getName().equals("read")&&m.getParameterCount()==2).findFirst(); if(api.isEmpty())throw new AssertionError("actual installed CE data reader required");
  if(api.isPresent()){
   var m=api.orElseThrow();m.setAccessible(true);
   Path cache=Files.createDirectory(work.resolve("geyser")); var result=m.invoke(null,out.resolve("craftengine.cedata"),cache); if(result==null || Files.mismatch(cache.resolve("client.mcpack"),out.resolve("crafted-client.mcpack"))!=-1)throw new AssertionError("actual CE reader extracted wrong bytes");
  }
  System.out.println("DYED_ICON_ARCHIVE_WRITER_OK "+Files.readString(out.resolve("PACK.identity")).replace("\n"," "));
 }
}




