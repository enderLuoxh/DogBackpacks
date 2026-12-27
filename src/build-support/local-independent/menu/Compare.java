import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
class Compare {
 static ClassNode read(byte[] b){var n=new ClassNode();new ClassReader(b).accept(n,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);return n;}
 static Map<String,MethodNode> map(ClassNode n){var m=new TreeMap<String,MethodNode>();for(var e:n.methods)m.put(e.name+e.desc,e);return m;}
 static byte[] hash(MethodNode m){if(m==null)return null;var w=new ClassWriter(0);w.visit(69,1,"A",null,"java/lang/Object",null);m.accept(w);return w.toByteArray();}
 public static void main(String[] a)throws Exception{
  try(var z=new ZipFile(a[0]);var fs=Files.walk(Path.of(a[1]))){
   for(var f:fs.filter(p->p.toString().endsWith(".class")).toList()){
    var src=read(Files.readAllBytes(f));var old=read(SealPaper150Pair.exactClass(z,src.name));
    var x=map(src);var y=map(old);int cnt=0;var names=new TreeSet<String>();names.addAll(x.keySet());names.addAll(y.keySet());
    var changes=new ArrayList<String>();for(var k:names)if(!Arrays.equals(hash(x.get(k)),hash(y.get(k))))changes.add((x.containsKey(k)?y.containsKey(k)?"":"-":"+")+k.split("\\(")[0]);
    System.out.println(f.getFileName()+" "+changes);
   }
  }
 }
}
