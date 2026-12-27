import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
class Merge extends Compare {
 static String root=SealPaper150Pair.INTEGRATION;
 static void check(boolean ok,String s){if(!ok)throw new AssertionError(s);}
 public static void main(String[] a)throws Exception{
  Path base=Path.of(a[0]),bridge=Path.of(a[1]),out=Path.of("Paper-r12.jar"),other=Path.of("Geyser-r12.jar");
  String old=SealPaper150Pair.digest(base);
  check(old.equals("3545C2546C64BFF2B33FD2906026594EF917E4ECF94B9308EE0E0FA8B433E1ED")&&SealPaper150Pair.digest(bridge).equals("2F05400F687AF663B3AE2EB916FBDEEC41B86F4F2E88FD48D11157390407EAE9"),"r11");
  var patches=new TreeMap<String,byte[]>();
  try(var z=new ZipFile(base.toFile());var fs=Files.walk(Path.of("after"))){
   for(var file:fs.filter(p->p.toString().endsWith(".class")).toList()){
    var after=read(Files.readAllBytes(file));var path=after.name+".class";
    if(Set.of("WearSwap","CarriedWear","CraftDyes","CreativeBagMoves","FusionEquip","PrinterMaterialBridge").contains(after.name.substring(root.length()))){
     check(after.name.startsWith(root),path);patches.put(path,Files.readAllBytes(file));
    }
   }
   check(patches.size()==6,"class count");
   try(var o=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
    for(var e:z.stream().toList()){var x=new ZipEntry(e.getName());x.setTime(e.getTime());o.putNextEntry(x);
     if(patches.containsKey(e.getName()))o.write(patches.get(e.getName()));else try(var in=z.getInputStream(e)){in.transferTo(o);}o.closeEntry();}
   }
  }
  check(SealPaper150Pair.checkPaper(base).equals(SealPaper150Pair.checkPaper(out)),"witness");
  SealPaper150Pair.rewrite(bridge,other,SealPaper150Pair.BRIDGE_GUARD,Map.of(old,SealPaper150Pair.digest(out)));
 }
 static byte[] write(ClassNode n){var w=new ClassWriter(ClassWriter.COMPUTE_FRAMES);n.accept(w);return w.toByteArray();}
}
