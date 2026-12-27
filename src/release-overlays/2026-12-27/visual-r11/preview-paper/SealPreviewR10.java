import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import static org.objectweb.asm.Opcodes.*;

public final class SealPreviewR10 {
 static final String P="cn/bigblackdog/backpacks/integration/";
 static final String TARGET=P+"BackpackRecipes";
 static final String D=P+"BedrockDyePreviewR10";
 static final String STACK="Lnet/minecraft/world/item/ItemStack;";
 static final String BASE="E50DAFB524E945E1409ED87E87C72EB12C57545B8B22863A8E09BD37C694B446";

 static byte[] transform(byte[] bytes){
  ClassNode c=new ClassNode();
  new ClassReader(bytes).accept(c,0);
  if(!TARGET.equals(c.name))throw new AssertionError("wrong owner");
  int match=0,decor=0,take=0,hook=0;
  for(var m:c.methods)for(var n:m.instructions.toArray()){
   if(!(n instanceof MethodInsnNode method)||method.getOpcode()!=INVOKESTATIC)continue;
   if(m.name.equals("preview")&&method.owner.equals(P+"CraftDyes")&&method.name.equals("forViewer"))hook++;
   if(m.name.equals("preview")&&hook==1&&method.owner.equals("net/minecraft/world/item/ItemStack")&&
          method.name.equals("matches")&&method.desc.equals("("+STACK+STACK+")Z")
          && method.getPrevious() instanceof VarInsnNode v&&v.getOpcode()==ALOAD&&v.var==6){
    method.owner=D;method.name="shownMatches";match++;
   }
   if(m.name.equals("preview")&&hook==1&&method.owner.equals("org/bukkit/craftbukkit/inventory/CraftItemStack")
       &&method.name.equals("asBukkitCopy")&&method.getPrevious() instanceof VarInsnNode v&&v.getOpcode()==ALOAD&&v.var==6){
    var patch=new InsnList();
    patch.add(new VarInsnNode(ALOAD,1));
    patch.add(new MethodInsnNode(INVOKESTATIC,D,"decorate","("+STACK+"Lorg/bukkit/event/inventory/PrepareItemCraftEvent;)"+STACK,false));
    m.instructions.insertBefore(method,patch);
    decor++;
   }
   if(m.name.equals("take")&&method.owner.equals(P+"NativeDyeCraft")&&method.name.equals("checkedTake")){
    method.owner=D;method.name="take";take++;
   }
  }
  if(match!=1||decor!=1||take!=1||hook!=1)throw new AssertionError("exact recipe hook coverage "+match+"/"+decor+"/"+take+"/"+hook);
  ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_MAXS);
  c.accept(w);return w.toByteArray();
 }
 static String digest(Path p)throws Exception {
  return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));
 }
 static void put(ZipOutputStream z,String n,byte[] b)throws Exception{
  ZipEntry e=new ZipEntry(n);e.setTime(java.time.Instant.parse("2026-12-26T00:00:00Z").toEpochMilli());
  z.putNextEntry(e);z.write(b);z.closeEntry();
 }
 public static void main(String[] a)throws Exception{
  var pin=Path.of(a[0]);var out=Path.of(a[1]);var cls=Path.of(a[2]);
  if(!digest(pin).equals(BASE))throw new AssertionError("unexpected r9 Paper input");
  int edits=0;
  try(var src=new ZipFile(pin.toFile());var dst=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
   for(var e:Collections.list(src.entries())){
    byte[] bytes;
    try(var in=src.getInputStream(e)){bytes=in.readAllBytes();}
    String name=e.getName();
    if(name.equals(TARGET+".class")){bytes=transform(bytes);edits++;}
    put(dst,name,bytes);
   }
   if(edits!=1||src.getEntry(D+".class")!=null)throw new AssertionError("wrong patch base");
   put(dst,D+".class",Files.readAllBytes(cls.resolve(D+".class")));
  }
  try(var src=new ZipFile(pin.toFile());var dst=new ZipFile(out.toFile())){
   for(var entry:Collections.list(src.entries())){
    String n=entry.getName();if(n.equals(TARGET+".class"))continue;
    try(var x=src.getInputStream(entry);var y=dst.getInputStream(dst.getEntry(n))){
     if(!Arrays.equals(x.readAllBytes(),y.readAllBytes()))throw new AssertionError(n);
    }
   }
  }
  System.out.println("Only own BackboneRecipes entry changed; one result decoration class added. SHA "+digest(out));
 }
}
