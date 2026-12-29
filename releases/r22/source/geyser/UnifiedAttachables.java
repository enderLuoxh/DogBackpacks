package cn.bigblackdog.backpacks.unified;
import java.io.*;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.geysermc.geyser.api.event.bedrock.SessionLoadResourcePacksEvent;
import org.geysermc.geyser.api.pack.*;
import org.geysermc.geyser.api.pack.option.ResourcePackOption;
final class UnifiedAttachables {
 static final String BASE_SHA="9e7a192188a93bd9c56d74f16173f090cab7123a713a7fbe339b78f46de4d79d";
 static final UUID BASE_ID=UUID.fromString("e908efe2-6f15-3c37-a034-02036e798163");
 static final String ROOT="attachables/ce/dogbackpacks/bedrock_wear/";
 static final Set<String> OWN=Set.of("leather","copper","iron","gold","diamond","netherite");
 private static ResourcePack cached;
 private static boolean isBase(ResourcePack p){return p.uuid().equals(BASE_ID)&&HexFormat.of().formatHex(p.codec().sha256()).equals(BASE_SHA);}
 static void unify(Unified self, SessionLoadResourcePacksEvent e)throws IOException {
  var base=e.resourcePacks().stream().filter(UnifiedAttachables::isBase).findFirst().orElse(null);
  if(base==null)return;
  var replacement=prepare(self,base);
  ResourcePackOption<?>[] options=e.options(base.uuid()).toArray(ResourcePackOption[]::new);
  if(!e.unregister(base.uuid()))throw new IllegalStateException("Cannot replace the Bedrock backpack definitions");
  try{e.register(replacement,options);}
  catch(RuntimeException ex){e.register(base,options);throw ex;}
 }
 private static synchronized ResourcePack prepare(Unified self,ResourcePack base)throws IOException {
  if(cached!=null)return cached;
  Path path=self.dataFolder().resolve("dogbackpacks-attached-base-1.0.1.mcpack");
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
     String bumped=manifest.replace("\"version\":[1,0,0]","\"version\":[1,0,1]");
     if(bumped.equals(manifest)||!manifest.contains(BASE_ID.toString()))throw new IOException("Unexpected Bedrock base manifest");
     out.write(bumped.getBytes(StandardCharsets.UTF_8));version++;
    }else if(own.containsKey(n)){out.write(own.get(n));files++;}
    else in.transferTo(out);
    out.closeEntry();
   }
  }
  if(version!=1||files!=6)throw new IOException("Missing base backpack definitions");
 }
}