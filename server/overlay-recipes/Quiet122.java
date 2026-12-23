import java.nio.file.*;import java.util.*;import java.util.zip.*;import org.objectweb.asm.*;import org.objectweb.asm.tree.*;
class Quiet122{
 static final String CL="cn/bigblackdog/backpacks/integration/BackpackService$SessionBackend.class";
 static byte[] raw(ZipFile z,String k)throws Exception{try(var in=z.getInputStream(z.getEntry(k))){return in.readAllBytes();}}
 static ClassNode tree(byte[] b){var n=new ClassNode();new ClassReader(b).accept(n,0);return n;}
 static byte[] bytes(ClassNode n){var w=new ClassWriter(0);n.accept(w);return w.toByteArray();}
 public static void main(String[] a)throws Exception{
  try(var b=new ZipFile(a[0])){
   for(String cl:List.of(CL,"cn/bigblackdog/backpacks/integration/BackpackEngine.class")){
    for(var m:tree(raw(b,cl)).methods)for(var i:m.instructions)if(i instanceof LdcInsnNode l&&l.cst instanceof String s&&(s.contains("已存入")||s.contains("已取出")||s.contains("个物品")))System.out.println(m.name+" literal "+s);
    else if(i instanceof InvokeDynamicInsnNode d)for(var x:d.bsmArgs)if(x instanceof String s&&(s.contains("已存入")||s.contains("已取出")||s.contains("个物品")))System.out.println(m.name+" recipe "+s);
   }
   var old=tree(raw(b,CL)); int n=0;
   for(var m:old.methods)if(m.name.equals("submit"))for(var i:m.instructions.toArray())if(i instanceof InvokeDynamicInsnNode d&&d.desc.equals("(I)Ljava/lang/String;")&&Arrays.equals(d.bsmArgs,new Object[]{"已移动 \u0001 个物品"})){
    if(!(i.getPrevious() instanceof MethodInsnNode mi)||!mi.name.equals("moved"))throw new AssertionError("unexpected predecessor");
    m.instructions.insertBefore(i,new InsnNode(Opcodes.POP));m.instructions.set(i,new LdcInsnNode(""));n++;
   }
   if(n!=1)throw new AssertionError(n);
   var after=bytes(old);
   try(var w=new ZipOutputStream(Files.newOutputStream(Path.of(a[1]),StandardOpenOption.CREATE_NEW))){
    for(var e:b.stream().toList()){var o=new ZipEntry(e.getName());o.setTime(e.getTime());w.putNextEntry(o);w.write(e.getName().equals(CL)?after:raw(b,e.getName()));w.closeEntry();}
   }
   try(var j=new ZipFile(a[1])){var names=b.stream().map(ZipEntry::getName).toList();
    if(!names.equals(j.stream().map(ZipEntry::getName).toList())||new HashSet<>(names).size()!=names.size())throw new AssertionError("entry list");
    for(String k:names)if(!k.equals(CL)&&!Arrays.equals(raw(b,k),raw(j,k)))throw new AssertionError(k);
    if(!Arrays.equals(after,raw(j,CL)))throw new AssertionError("write");
    System.out.println("PASS: "+names.size()+" entries, one positive moved message silenced; all other entries exact");
   }
  }
 }
}
