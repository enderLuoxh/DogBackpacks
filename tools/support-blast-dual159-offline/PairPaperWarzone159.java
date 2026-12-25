import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
public final class PairPaperWarzone159 {
 // Offline only: authorize the exact rebuilt Warzone provider in the two known compatibility classes.
 static String sha(byte[] a)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(a));}
 static String file(Path p)throws Exception{return sha(Files.readAllBytes(p));}
 static final String OLD="39246a3fdbd728481f65261bfcaea14c9ce5806877df85df879085762b83a019";
 static final String NEW="66375d5f6f9c8cd3f635556cee141236266f0ff14f4a1b4e2569a7c3de6ac866";
 static final String PROVIDER="cn/dogserver/warzone/platform/WarzonePlatformImpl.class";
 static final Set<String> targets=Set.of("cn/bigblackdog/backpacks/integration/GroundAdmission48.class",
   "cn/bigblackdog/backpacks/integration/OwnedClaimPickupDomain.class");
 static final Set<String> paper=Set.of(
   "beed06809261893a55ab11023a5fbb283d7cdee32d823f5dc7758fa089692632");
 static byte[] entry(ZipFile z,String key)throws Exception{var e=z.getEntry(key);if(e==null)throw new Exception("Missing "+key);try(var in=z.getInputStream(e)){return in.readAllBytes();}}
 public static void main(String[] a)throws Exception{
  if(a.length!=4)throw new Exception("paper exact-old-warzone exact-new-warzone new-output");
  Path in=Path.of(a[0]),old=Path.of(a[1]),next=Path.of(a[2]),out=Path.of(a[3]);
  if(!paper.contains(file(in)) || !file(old).equals("4f9e8d1aadee7834570aea0b6cd1405d4bccf8cc854f0caa2ace780f3d0c746c") ||
     !file(next).equals("3adfd257229e4534807bd62386f873412339a3f3dbc4044d42dbedee8d488469")) throw new Exception("Unreviewed input refused");
  try(var o=new ZipFile(old.toFile());var n=new ZipFile(next.toFile())){
    if(!sha(entry(o,PROVIDER)).equals(OLD)||!sha(entry(n,PROVIDER)).equals(NEW))throw new Exception("Real provider mismatch");
  }
  try(var z=new ZipFile(in.toFile()); var f=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
   var seen=new HashSet<String>();
   for(var e:Collections.list(z.entries())){
     String key=e.getName();if(!seen.add(key))throw new Exception("duplicate "+key);
     var data=entry(z,key);
     if(targets.contains(key)){
       var s=new String(data,StandardCharsets.ISO_8859_1);
       if(s.indexOf(OLD)<0||s.indexOf(OLD)!=s.lastIndexOf(OLD)||s.contains(NEW))throw new Exception("Ambiguous expected pin "+key);
       data=s.replace(OLD,NEW).getBytes(StandardCharsets.ISO_8859_1);
     }
     var ne=new ZipEntry(key);if(e.getTimeLocal()!=null)ne.setTimeLocal(e.getTimeLocal());f.putNextEntry(ne);f.write(data);f.closeEntry();
   }
   if(!seen.containsAll(targets))throw new Exception("missing target");
  }
  try(var x=new ZipFile(in.toFile());var y=new ZipFile(out.toFile())){
    if(x.size()!=y.size())throw new Exception("archive shape changed");
    var diff=new HashSet<String>();
    for(var e:Collections.list(x.entries()))if(!Arrays.equals(entry(x,e.getName()),entry(y,e.getName())))diff.add(e.getName());
    if(!diff.equals(targets))throw new Exception("unexpected changed entries "+diff);
    if(!file(out).equals("8a6d07453780dce8578d5e510733db55e83f6ce86effd5c9a5e1bf19a76686ff"))throw new Exception("non-reproducible output");
    var go=y.getEntry("cn/bigblackdog/backpacks/integration/DogBackpacksIntegrationPlugin.class");
    if(go==null)throw new Exception("missing entry point");
    System.out.println("Unchanged entries="+(x.size()-diff.size())+", approved provider pins="+diff.size()+", SHA256="+file(out));
  }
 }
}