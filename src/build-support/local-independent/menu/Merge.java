import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
class Merge extends Compare {
 static String root=SealPaper150Pair.INTEGRATION;
 static void check(boolean ok,String s){if(!ok)throw new AssertionError(s);}
 static MethodNode method(ClassNode n,String name){return n.methods.stream().filter(m->m.name.equals(name)).findFirst().orElseThrow();}
 static void preserveBudget(ClassNode n,ClassNode post){
  var v=method(n,"validateStateWithWrites");var dest=method(post,"validateState");
  var call=Arrays.stream(v.instructions.toArray()).filter(x->x instanceof MethodInsnNode c&&c.name.equals("duplicatesInSlot")).findFirst().orElseThrow();
  var start=call;for(int i=0;i<7;i++)start=start.getPrevious();
  check(start.getOpcode()==ILOAD&&((VarInsnNode)start).var==7,"loop");
  var end=((JumpInsnNode)call.getNext()).label;
  for(var x=start;x!=end;){var y=x.getNext();v.instructions.remove(x);x=y;}
  for(var x:v.instructions.toArray()){
   if(x instanceof VarInsnNode l&&l.var>4)l.var--;
   if(x instanceof IincInsnNode l&&l.var>4)l.var--;
  }
  v.name=dest.name;v.desc=dest.desc;v.signature=dest.signature;
  n.methods.removeIf(m->Set.of("duplicatesInSlot","duplicatesInStorage","verifiedWithWrites","snapshot").contains(m.name));
  n.methods.add(method(post,"snapshot"));
 }
 public static void main(String[] a)throws Exception{
  Path base=Path.of(a[0]),bridge=Path.of(a[1]),out=Path.of("Paper-r11.jar"),other=Path.of("Geyser-r11.jar");
  String old=SealPaper150Pair.digest(base);
  check(old.equals("B0506DDEEE29FC60B4BD976B431EBD6C70C89DCBAC2AC486DCB13806272B4BB0")&&SealPaper150Pair.digest(bridge).equals("E49BD13A2B8C8103B2AF83DD5E1438F144E461051E747C7831C53773E8AF12BC"),"r10b");
  var patches=new TreeMap<String,byte[]>();
  try(var z=new ZipFile(base.toFile());var fs=Files.walk(Path.of("after"))){
   for(var file:fs.filter(p->p.toString().endsWith(".class")).toList()){
    var after=read(Files.readAllBytes(file));var path=after.name+".class";var before=read(Files.readAllBytes(Path.of("before",path)));
    var cur=read(SealPaper150Pair.exactClass(z,after.name));var x=map(before);var y=map(after);var live=map(cur);
    if(after.name.equals(root+"FusionPassiveAccess$1")){patches.put(path,write(after));continue;}
    var changes=new ArrayList<String>();
    for(var k:x.keySet()){
     var src=x.get(k);var dest=y.get(k);if(Arrays.equals(hash(src),hash(dest)))continue;
     check(live.containsKey(k),k);
     if(!Arrays.equals(hash(live.get(k)),hash(src)))check(Set.of("open","verified","validateState","magnet","chooseWear","run").contains(src.name),k);
     changes.add(src.name);cur.methods.remove(live.get(k));
     if(dest!=null&&!src.name.equals("validateState"))cur.methods.add(dest);
    }
    for(var k:y.keySet())check(x.containsKey(k),k);
    if(after.name.equals(root+"BackpackEngine"))preserveBudget(cur,after);
    if(after.name.equals(root+"BackpackService")){
      cur.methods.remove(method(cur,"invalidReason"));cur.methods.add(method(read(Files.readAllBytes(Path.of(root+"Fix.class"))),"invalidReason"));
    }
    if(!changes.isEmpty()){System.out.println(file.getFileName()+" "+changes);patches.put(path,write(cur));}
   }
   var gs=read(SealPaper150Pair.exactClass(z,root+"GroundStorage56"));gs.methods.remove(method(gs,"extraContains"));patches.put(gs.name+".class",write(gs));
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
