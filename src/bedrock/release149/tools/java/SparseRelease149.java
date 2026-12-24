import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Authorized sparse base transport. Every touched old entry is the original byte range from the approved 9C79... full archive. */
public class SparseRelease149 extends RebaseMarker {
 static final Set<String> EXISTING=Set.of(
  "org/geysermc/geyser/entity/type/ItemEntity.class",
  "org/geysermc/geyser/entity/type/Entity.class",
  "org/geysermc/geyser/inventory/recipe/RecipeUtil.class",
  "org/geysermc/geyser/network/bedrock/UpstreamPacketHandler.class",
  "org/geysermc/geyser/session/GeyserSession.class",
  "org/geysermc/geyser/translator/protocol/java/entity/JavaSetPassengersTranslator.class",
  "org/geysermc/geyser/translator/protocol/java/inventory/JavaContainerSetSlotTranslator.class");
 static final Set<String> ADDED=Set.of(
  "org/geysermc/geyser/entity/type/DogDropBody141$Tier.class",
  "org/geysermc/geyser/entity/type/DogDropBody141.class",
  "org/geysermc/geyser/inventory/recipe/DogBackpackFusionPreview.class",
  "org/geysermc/geyser/session/BedrockRelease149$Receipt.class",
  "org/geysermc/geyser/session/BedrockRelease149.class",
  "org/geysermc/geyser/session/GroundPack140.class",
  "org/geysermc/geyser/session/MergedBedrockPack146$Witness.class",
  "org/geysermc/geyser/session/MergedBedrockPack146.class",
  "org/geysermc/geyser/session/MobileWear148.class",
  "org/geysermc/geyser/session/WearBody118$Quiet.class",
  "org/geysermc/geyser/session/WearBody118.class",
  "org/geysermc/geyser/session/WearIdentity114$Identity.class",
  "org/geysermc/geyser/session/WearIdentity114.class",
  "org/geysermc/geyser/session/WearIngress115$Active.class",
  "org/geysermc/geyser/session/WearIngress115.class",
  "org/geysermc/geyser/session/WearNative138$Carrier.class",
  "org/geysermc/geyser/session/WearNative138$FastTicket.class",
  "org/geysermc/geyser/session/WearNative138$Fields.class",
  "org/geysermc/geyser/session/WearNative138$FusedTicket.class",
  "org/geysermc/geyser/session/WearNative138$View.class",
  "org/geysermc/geyser/session/WearNative138.class",
  "org/geysermc/geyser/session/WearNativeSeat134$Layout.class",
  "org/geysermc/geyser/session/WearNativeSeat134$Witness.class",
  "org/geysermc/geyser/session/WearNativeSeat134.class");

 static final Map<String,String> VERIFIED_OFFICIAL_PREIMAGES=Map.of(
   "org/geysermc/geyser/entity/type/Entity.class","E5AD383A64E221F31A7B72FBE96433A99EA68C78604B916AD38D53B74B0EBBBE",
   "org/geysermc/geyser/entity/type/ItemEntity.class","9D8FC487CA06DCDEA02C14F6E822B3BFDBAC76D52727EC5E543BD9A32D80D84F",
   "org/geysermc/geyser/inventory/recipe/RecipeUtil.class","60FB3E1DF72B7E1E20EA7D22804A36B560FFC00A732F079431663B1117B8498B",
   "org/geysermc/geyser/network/bedrock/UpstreamPacketHandler.class","0214A660CD1B3E51B29E39C15DF39441C78C26F94188CD89A4E8B5102DAA5B7B",
   "org/geysermc/geyser/session/GeyserSession.class","9FC92A8CBEEE409634D3AF1770C6E7FAFDF6BC953A8EDE7ADAE3753491B72BBE",
   "org/geysermc/geyser/translator/protocol/java/entity/JavaSetPassengersTranslator.class","D728FD93A0FD0EC34777DB2775EEE9A8151F054FABE1329815FB1AD8F67FCA90",
   "org/geysermc/geyser/translator/protocol/java/inventory/JavaContainerSetSlotTranslator.class","D6742DF4C85BD5832D684C15A500A8EBC90D1B962872D3D8F3AB16089CFE624C");

 static final String SLOT_PATCH="A6CAE4AAED1AE9376CEB5F65674915B22B910430EFE4C148B4E07B54B3237147";
 public static void main(String... a)throws Exception{
   check(a.length==6,"sparse.zip sparseSha b1352.jar release149b1344.jar patchedSlot.class output.jar");
   RebaseRelease149.pin(a[0],a[1]);RebaseRelease149.pin(a[2],RebaseRelease149.B1352);
   RebaseRelease149.pin(a[3],RebaseRelease149.RELEASE);RebaseRelease149.pin(a[4],SLOT_PATCH);
   var proof=new TreeMap<String,String>();Map<String,byte[]> update=new TreeMap<>();
   try(var src=new ZipFile(a[0]);var newer=new ZipFile(a[2]);var donor=new ZipFile(a[3])){
     var got=names(src);Set<String> wanted=new TreeSet<>();
     for(String entry:got)if(entry.endsWith(".class")){
        String normalized=entry;int off=entry.indexOf("org/geysermc/geyser/");if(off>=0)normalized=entry.substring(off);
        check(EXISTING.contains(normalized),"unexpected sparse class "+entry);
        check(wanted.add(normalized),"duplicate sparse preimage "+entry);
        proof.put(normalized,entry);
     }
     check(wanted.equals(EXISTING),"missing official original hook preimages "+wanted);
     for(String n:EXISTING){
       var old=read(src,proof.get(n));var stock=read(newer,n);var oldPatched=read(donor,n);
       check(old!=null&&stock!=null&&oldPatched!=null&&!Arrays.equals(old,oldPatched),"unchecked old/from release preimage "+n);
       check(HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(old)).equalsIgnoreCase(VERIFIED_OFFICIAL_PREIMAGES.get(n)),"official preimage mismatch "+n);
       if(n.equals(RebaseRelease149.GSESSION)){
          update.put(n,RebaseRelease149.session(old,stock,oldPatched));
          System.out.println("METHOD_ONLY exact preimage "+n);
       }else if(n.equals(RebaseRelease149.SLOT)){
          update.put(n,RebaseRelease149.slot(old,stock,oldPatched,Path.of(a[4])));
          System.out.println("METHOD_ONLY retained upstream cooking refresh "+n);
       }else{
          check(Arrays.equals(old,stock),"new upstream changed an additional hook "+n);
          update.put(n,oldPatched);System.out.println("BYTE_EXACT preimage "+n);
       }
     }
     for(String n:ADDED){
        check(!got.contains(n)&&newer.getEntry(n)==null&&donor.getEntry(n)!=null,"unexpected upstream class name collision "+n);
        update.put(n,read(donor,n));
     }
     check(update.size()==31,"explicit changes count");
     seal(newer,update,Path.of(a[5]));
   }
 }
 static void seal(ZipFile newer,Map<String,byte[]> update,Path f)throws Exception{
   check(!Files.exists(f),"refuse overwrite");
   var upstream=names(newer);
   try(var out=new ZipOutputStream(Files.newOutputStream(f,StandardOpenOption.CREATE_NEW))){
     for(var en=newer.entries();en.hasMoreElements();){
       var old=en.nextElement();String n=old.getName();var dest=new ZipEntry(n);dest.setTime(0L);out.putNextEntry(dest);
       var b=update.get(n);if(b==null){try(var in=newer.getInputStream(old)){in.transferTo(out);}}else out.write(b);
       out.closeEntry();
     }
     for(var e:update.entrySet())if(!upstream.contains(e.getKey())){
       var n=new ZipEntry(e.getKey());n.setTime(0L);out.putNextEntry(n);out.write(e.getValue());out.closeEntry();
     }
   }
   try(var out=new ZipFile(f.toFile())){
     Set<String> files=names(out);
     check(files.size()==upstream.size()+ADDED.size()&&files.containsAll(upstream),"removed or unexpected archive entry");
     for(var n:files)check(Arrays.equals(read(out,n),update.containsKey(n)?update.get(n):read(newer,n)),"unapproved output "+n);
   }
   System.out.println("B1352_RELEASE149_SEALED total="+(upstream.size()+ADDED.size())+" upstream_entries_unchanged="+(upstream.size()-EXISTING.size())+
      " modified_existing="+EXISTING.size()+" added="+ADDED.size());
 }
}
class RebaseMarker {
 static void check(boolean b,String msg){RebaseRelease149.check(b,msg);}
 static Set<String> names(ZipFile f){return RebaseRelease149.names(f);}
 static byte[] read(ZipFile f,String n)throws Exception{return RebaseRelease149.read(f,n);}
}
