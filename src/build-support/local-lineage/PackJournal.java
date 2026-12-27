import java.util.*;
import java.nio.file.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
class PackJournal {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static final String ROOT=SealPaper150Pair.INTEGRATION;
 static MethodNode select(ClassNode n,String name,int count){
   var l=n.methods.stream().filter(m->m.name.equals(name)&&Type.getArgumentTypes(m.desc).length==count).toList();
   check(l.size()==1);return l.getFirst();
 }
 static byte[] swap(ZipFile z,String cl,String src,String method,int args)throws Exception{
   var live=Compare.read(SealPaper150Pair.exactClass(z,ROOT+cl));
   var next=Compare.read(Files.readAllBytes(Path.of("classes",ROOT+src+".class")));
   var target=select(live,method,args);var donor=select(next,method,args);
   check(target.desc.equals(donor.desc));
   if(cl.equals("BackpackEngine")){
      var pre=Compare.read(Files.readAllBytes(Path.of("../r11/after",ROOT+cl+".class")));
      check(Arrays.equals(Compare.hash(target),Compare.hash(select(pre,method,args))));
   }
   live.methods.set(live.methods.indexOf(target),donor);
   var w=new ClassWriter(ClassWriter.COMPUTE_FRAMES);live.accept(w);return w.toByteArray();
 }
 public static void main(String[] a)throws Exception{
  Path p=Path.of(a[0]),g=Path.of(a[1]),out=Path.of("Paper-r13-offline.jar"),bridge=Path.of("Geyser-r13-offline.jar");
  String old=SealPaper150Pair.digest(p);
  check(old.equals("2CFD24DFFB848AF0A699DACD48ADA2CB90A31728D47F0773171F30616572C5E0")&&SealPaper150Pair.digest(g).equals("40E75E9DE958D7371C5D2D35B9D58B86BE746E85EFCCCF57DAE4E34E4925E58E"));
  try(var z=new ZipFile(p.toFile())){
   var changes=Map.of(ROOT+"BackpackEngine.class",swap(z,"BackpackEngine","BackpackEngine","commit",9),
      ROOT+"BackpackService.class",swap(z,"BackpackService","Fix","invalidReason",1));
   try(var o=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
    for(var e:z.stream().toList()){
     var x=new ZipEntry(e.getName());x.setTime(e.getTime());o.putNextEntry(x);
     if(changes.containsKey(e.getName()))o.write(changes.get(e.getName()));else try(var in=z.getInputStream(e)){in.transferTo(o);}o.closeEntry();
    }
    var extra=ROOT+"MenuJournal.class";check(z.getEntry(extra)==null);
    var e=new ZipEntry(extra);e.setTime(0);o.putNextEntry(e);o.write(Files.readAllBytes(Path.of("classes",extra)));o.closeEntry();
   }
  }
  check(SealPaper150Pair.checkPaper(p).equals(SealPaper150Pair.checkPaper(out)));
  SealPaper150Pair.rewrite(g,bridge,SealPaper150Pair.BRIDGE_GUARD,Map.of(old,SealPaper150Pair.digest(out)));
 }
}
