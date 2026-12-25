import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.security.*;
public class ProductionPaper159 {
 static final String DIR="cn/bigblackdog/backpacks/integration/";
 static final String DUAL=DIR+"SupportBlast157.class";
 static final Set<String> LOCAL=Set.of(DIR+"GroundAdmission48.class",DIR+"OwnedClaimPickupDomain.class");
 static String sha(byte[] b)throws Exception{return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
 static String sha(Path p)throws Exception{return sha(Files.readAllBytes(p));}
 static byte[] bytes(JarFile f,String n)throws Exception{try(var i=f.getInputStream(f.getJarEntry(n))){return i.readAllBytes();}}
 static void yes(boolean pass,String what){if(!pass)throw new IllegalStateException(what);}
 static Set<String> names(JarFile z){var set=new HashSet<String>();for(var e:z.stream().toList())yes(set.add(e.getName()),"duplicate entry");return set;}
 static Set<String> diff(JarFile l,JarFile r)throws Exception{
  var list=names(l);yes(list.equals(names(r)),"archive closure");var changed=new TreeSet<String>();
  for(var name:list)if(!Arrays.equals(bytes(l,name),bytes(r,name)))changed.add(name);
  return changed;
 }
 public static void main(String[] a)throws Exception{
  Path beed=Path.of(a[0]),local=Path.of(a[1]),war=Path.of(a[2]),out=Path.of(a[3]);
  yes(sha(beed).equals("BEED06809261893A55AB11023A5FBB283D7CDEE32D823F5DC7758FA089692632"),"BEED input");
  yes(sha(local).equals("138D7FF7992EE7F1AD5E0BBC34B248F8B23ECD56A3D00775235D7F7F349ABC0F"),"accepted local input");
  yes(sha(war).equals("4F9E8D1AADEE7834570AEA0B6CD1405D4BCCF8CC854F0CAA2ACE780F3D0C746C"),"formal provider JAR");
  try(var b=new JarFile(beed.toFile());var l=new JarFile(local.toFile());var w=new JarFile(war.toFile())){
   var expected=new HashSet<>(LOCAL);expected.add(DUAL);yes(diff(b,l).equals(expected),"local delta");
   String provider=sha(bytes(w,"cn/dogserver/warzone/platform/WarzonePlatformImpl.class")).toLowerCase(Locale.ROOT);
   yes(provider.equals("39246a3fdbd728481f65261bfcaea14c9ce5806877df85df879085762b83a019"),"formal provider class");
   for(String tag:LOCAL)yes(new String(bytes(b,tag),java.nio.charset.StandardCharsets.ISO_8859_1).contains(provider),"production paper authority");
   yes(sha(bytes(l,DUAL)).equals("E31DC24CCF8B37435255496A070D9C6C576529DF7E5A05751311DCC43AA5DC48"),"accepted dual class");
   try(var f=new JarOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
    for(var e:b.stream().toList()){var q=new JarEntry(e.getName());q.setTime(0);f.putNextEntry(q);
      if(!e.isDirectory())f.write(bytes(e.getName().equals(DUAL)?l:b,e.getName()));f.closeEntry();}
   }
   try(var c=new JarFile(out.toFile())){
    yes(diff(c,b).equals(Set.of(DUAL)),"only helper vs BEED");
    yes(diff(c,l).equals(LOCAL),"only formal authority vs local accepted");
   }
  }
  System.out.println("PRODUCTION_PAPER159_SHA256="+sha(out));
 }
}
