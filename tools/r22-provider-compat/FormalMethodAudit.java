import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
public final class FormalMethodAudit {
 static final String PREFIX="cn/bigblackdog/backpacks/integration/";
 static byte[] bytes(JarFile z,String n)throws Exception{try(var i=z.getInputStream(z.getJarEntry(n))){return i.readAllBytes();}}
 static Map<String,String> methods(byte[] bytes){
  ClassNode c=new ClassNode();new ClassReader(bytes).accept(c,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  var out=new TreeMap<String,String>();
  for(var m:c.methods){
   var ix=new IdentityHashMap<LabelNode,Integer>();int n=0;
   for(var i:m.instructions){if(i instanceof LabelNode l)ix.put(l,n);else if(i.getOpcode()>=0)n++;}
   var s=new StringBuilder().append(m.access).append(':').append(m.exceptions);
   for(var i:m.instructions){
    if(i.getOpcode()<0)continue;
    s.append('|').append(i.getOpcode()).append(':');
    if(i instanceof VarInsnNode v)s.append(v.var);
    else if(i instanceof IntInsnNode v)s.append(v.operand);
    else if(i instanceof TypeInsnNode v)s.append(v.desc);
    else if(i instanceof FieldInsnNode v)s.append(v.owner).append('.').append(v.name).append(v.desc);
    else if(i instanceof MethodInsnNode v)s.append(v.owner).append('.').append(v.name).append(v.desc).append(v.itf);
    else if(i instanceof LdcInsnNode v)s.append(v.cst);
    else if(i instanceof InvokeDynamicInsnNode v)s.append(v.name).append(v.desc).append(v.bsm).append(Arrays.toString(v.bsmArgs));
    else if(i instanceof JumpInsnNode v)s.append(ix.get(v.label));
    else if(i instanceof LookupSwitchInsnNode v)s.append(v.keys).append(ix.get(v.dflt)).append(v.labels.stream().map(ix::get).toList());
    else if(i instanceof TableSwitchInsnNode v)s.append(v.min).append(':').append(v.max).append(ix.get(v.dflt)).append(v.labels.stream().map(ix::get).toList());
    else if(i instanceof IincInsnNode v)s.append(v.var).append(':').append(v.incr);
    else if(i instanceof MultiANewArrayInsnNode v)s.append(v.desc).append(v.dims);
   }
   if(m.tryCatchBlocks!=null)for(var t:m.tryCatchBlocks)s.append("catch:").append(t.type).append(ix.get(t.start)).append(':').append(ix.get(t.end)).append(':').append(ix.get(t.handler));
   out.put(m.name+m.desc,s.toString());
  }
  return out;
 }
 public static void main(String[] args)throws Exception{
  try(var old=new JarFile(args[0]);var candidate=new JarFile(args[1])){
   var expected=Set.of("GroundAdmission48","OwnedClaimPickupDomain","WearWarzoneScope","PrinterMaterialBridge","DogBackpacksIntegrationPlugin","EssentialsHat151","EssentialsHat151$Guard","OriginalGroundEntry57","GroundDye140","GroundShell48","GroundAssetContract26121","Pair26122");
   Set<String> n0=new TreeSet<>(),n1=new TreeSet<>();
   old.stream().filter(e->!e.isDirectory()).forEach(e->n0.add(e.getName()));candidate.stream().filter(e->!e.isDirectory()).forEach(e->n1.add(e.getName()));
   if(!n0.equals(n1))throw new AssertionError("archive names differ");
   int unchanged=0, preserved=0;
   for(String entry:n0){
    byte[] x=bytes(old,entry),y=bytes(candidate,entry);
    if(Arrays.equals(x,y)){unchanged++;continue;}
    if(!entry.startsWith(PREFIX)||!entry.endsWith(".class"))throw new AssertionError(entry);
    String cls=entry.substring(PREFIX.length(),entry.length()-6);
    if(!expected.contains(cls))throw new AssertionError("unexpected class "+cls);
    var a=methods(x);var b=methods(y);var keys=new TreeSet<>(a.keySet());keys.addAll(b.keySet());
    for(var key:keys){
     if(Objects.equals(a.get(key),b.get(key))){preserved++;continue;}
     System.out.println(cls+" method "+key);
     if(cls.equals("GroundAdmission48")&&!key.startsWith("build(Lorg/bukkit/plugin/Plugin;")&&!key.startsWith("pinned("))throw new AssertionError("unintended ground method");
     if(cls.equals("OwnedClaimPickupDomain")&&!key.startsWith("install("))throw new AssertionError("unintended pickup method");
    }
   }
   System.out.println("FORMAL_DELTA_OK unchanged_entries="+unchanged+" changed_entries="+(n0.size()-unchanged)+" unchanged_methods_in_changed_classes="+preserved);
  }
 }
}