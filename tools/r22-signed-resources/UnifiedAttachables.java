package cn.bigblackdog.backpacks.unified;
import java.io.*;
import cn.bigblackdog.backpacks.release.Release;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.geysermc.geyser.api.event.bedrock.SessionLoadResourcePacksEvent;
import org.geysermc.geyser.api.pack.*;
import org.geysermc.geyser.api.pack.option.ResourcePackOption;
final class UnifiedAttachables {
 static final UUID BASE_ID=UUID.fromString("e908efe2-6f15-3c37-a034-02036e798163");
 static final String ROOT="attachables/ce/dogbackpacks/bedrock_wear/";
 static final Set<String> OWN=Set.of("leather","copper","iron","gold","diamond","netherite");
 private static ResourcePack cached;
 private static String cachedBase;
 static void unify(Unified self, SessionLoadResourcePacksEvent e)throws IOException {
  String expected=Release.read().client();
  var base=e.resourcePacks().stream()
      .filter(p->BASE_ID.equals(p.uuid()) && expected.equals(HexFormat.of().withUpperCase().formatHex(p.codec().sha256())))
      .findFirst().orElseThrow(()->new IOException("Missing verified CraftEngine base"));
  var replacement=prepare(self,base,expected);
  ResourcePackOption<?>[] options=e.options(base.uuid()).toArray(ResourcePackOption[]::new);
  if(!e.unregister(base.uuid()))throw new IllegalStateException("Cannot replace the Bedrock backpack definitions");
  try{e.register(replacement,options);}
  catch(RuntimeException ex){e.register(base,options);throw ex;}
 }
 private static synchronized ResourcePack prepare(Unified self,ResourcePack base,String expected)throws IOException {
  if(cached!=null){
   if(!expected.equals(cachedBase))throw new IOException("Release changed; restart required");
   return cached;
  }
  Path path=self.dataFolder().resolve("dogbackpacks-attached-base-1.0.3.mcpack");
  Files.createDirectories(path.getParent());
  Path tmp=Files.createTempFile(path.getParent(),"dogbackpacks-pack-",".part");
  try {
   try(var src=Channels.newInputStream(base.codec().serialize());
       var override=UnifiedAttachables.class.getResourceAsStream("/DogBackpacks.mcpack");
       var out=Files.newOutputStream(tmp)){
    rewrite(src,override,out);
   }
   try{Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
   catch(AtomicMoveNotSupportedException x){Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);}
   cachedBase=expected;
   cached=ResourcePack.create(PackCodec.path(path));
   return cached;
  }finally{Files.deleteIfExists(tmp);}
 }
 static void rewrite(InputStream source,InputStream overrides,OutputStream target)throws IOException {
  Map<String,byte[]> own=new HashMap<>();
  try(var zip=new ZipInputStream(overrides)){
   for(ZipEntry x;(x=zip.getNextEntry())!=null;){
    String n=x.getName();
    if(OWN.stream().anyMatch(t->n.equals(ROOT+t+".attachable.json")))own.put(n,zip.readAllBytes());
   }
  }
  if(own.size()!=6)throw new IOException("Expected six backpack model definitions");
  int version=0, files=0;
  try(var in=new ZipInputStream(source);var out=new ZipOutputStream(target)){
   for(ZipEntry x;(x=in.getNextEntry())!=null;){
    String n=x.getName();out.putNextEntry(new ZipEntry(n));
    if("manifest.json".equals(n)){
     String manifest=new String(in.readAllBytes(),StandardCharsets.UTF_8);

     String version101="\"version\":[1,0,1]";
     if(!manifest.contains(BASE_ID.toString())||manifest.indexOf(version101)<0||
         manifest.indexOf(version101)==manifest.lastIndexOf(version101)||
         manifest.indexOf(version101,manifest.indexOf(version101)+1)!=manifest.lastIndexOf(version101))
      throw new IOException("Expected 1.0.1 for both Bedrock header and module");
     String bumped=manifest.replace(version101,"\"version\":[1,0,3]");
     out.write(bumped.getBytes(StandardCharsets.UTF_8));version++;
    }else if(own.containsKey(n)){out.write(own.get(n));files++;}
    else in.transferTo(out);
    out.closeEntry();
   }
  }
  if(version!=1||files!=6)throw new IOException("Missing base backpack definitions");
 }
}
