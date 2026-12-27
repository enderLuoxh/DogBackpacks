import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

import static org.objectweb.asm.Opcodes.*;

/** Overlay only our Paper classes. Exact-pin and reject all unknown injection shapes. */
public final class SealGroundR9 {
 static final String P="cn/bigblackdog/backpacks/integration/";
 static final String BASE="82B44E5C59BA88C558ED3E6461485257BE4D79C41BC5EFA5F1FFC2ADF0857315";
 static final String PR=P+"OriginalGroundProjection57";
 static final String PAINT=P+"OriginalGroundBody56$Paint";
 static final String PAINTINFO=P+"OriginalGroundEvents56$PaintInfo";
 static final String DY=P+"GroundDye140.class";
 static final String LINK=P+"BedrockGroundTintR9";
 static String digest(Path p)throws Exception{
  return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));
 }
 static byte[] transform(byte[] old){
  ClassNode c=new ClassNode();
  new ClassReader(old).accept(c,0);
  if(!PR.equals(c.name))throw new AssertionError("wrong class");
  var method=c.methods.stream().filter(m->m.name.equals("changed")&&m.desc.equals("(L"+P+"OriginalGroundBody56$Site;)V")).findFirst().orElseThrow();
  int hits=0;
  for(var n:method.instructions.toArray()){
   if(n instanceof MethodInsnNode call&&call.getOpcode()==INVOKEVIRTUAL&&call.owner.equals(P+"ProjectionBuckets126")&&call.name.equals("put")){
    if(!(call.getPrevious() instanceof MethodInsnNode init)||!init.owner.equals(PR+"$Rendered")||
       !init.name.equals("<init>")||!init.desc.equals("(Ljava/util/UUID;Lorg/bukkit/entity/ItemDisplay;)V")||
       !(init.getPrevious() instanceof VarInsnNode actor)||actor.var!=8||actor.getOpcode()!=ALOAD)
     throw new AssertionError("Projection insertion anchor mismatch");
    InsnList a=new InsnList();
    a.add(new VarInsnNode(ALOAD,0));
    a.add(new FieldInsnNode(GETFIELD,PR,"host","Lorg/bukkit/plugin/Plugin;"));
    a.add(new VarInsnNode(ALOAD,8));
    a.add(new VarInsnNode(ALOAD,4));
    a.add(new MethodInsnNode(INVOKEVIRTUAL,PAINTINFO,"paint","()L"+PAINT+";",false));
    a.add(new VarInsnNode(ALOAD,4));
    a.add(new FieldInsnNode(GETFIELD,PAINTINFO,"groundDye140","J"));
    a.add(new MethodInsnNode(INVOKESTATIC,LINK,"publish","(Lorg/bukkit/plugin/Plugin;Lorg/bukkit/entity/ItemDisplay;L"+PAINT+";J)V",false));
    method.instructions.insert(call,a);
    hits++;
   }
  }
  if(hits!=1)throw new AssertionError("publication must occur only once");
  ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_MAXS);
  c.accept(w);return w.toByteArray();
 }
 static void put(ZipOutputStream z, String name, byte[] data)throws Exception{
  var e=new ZipEntry(name);
  e.setTime(java.time.Instant.parse("2026-12-26T00:00:00Z").toEpochMilli());
  z.putNextEntry(e);z.write(data);z.closeEntry();
 }
 public static void main(String[] arguments)throws Exception{
  var old=Path.of(arguments[0]);var out=Path.of(arguments[1]);var classes=Path.of(arguments[2]);
  if(!BASE.equals(digest(old)))throw new AssertionError("wrong Paper plugin");
  int changes=0;
  try(var in=new ZipFile(old.toFile());var z=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
   for(var e:Collections.list(in.entries())){
    byte[] b;
    try(var f=in.getInputStream(e)){b=f.readAllBytes();}
    String n=e.getName();
    if(n.startsWith(LINK))throw new AssertionError("already inserted");
    if(n.equals(PR+".class")){b=transform(b);changes++;}
    if(n.equals(DY)){b=Files.readAllBytes(classes.resolve(n));changes++;}
    put(z,n,b);
   }
   if(changes!=2)throw new AssertionError("self-owned inputs missing");
   var dir=classes.resolve(P);
   try(var fs=Files.list(dir)){
    for(var c:fs.filter(x->x.getFileName().toString().startsWith("BedrockGroundTintR9")).sorted().toList()){
     put(z,P+c.getFileName(),Files.readAllBytes(c));
     changes++;
    }
   }
  }
  if(changes!=6)throw new AssertionError("expected two replaced plus four added content entries");
  try(var in=new ZipFile(old.toFile());var edit=new ZipFile(out.toFile())){
   for(var f:Collections.list(in.entries())){
    String n=f.getName();
    if(n.equals(PR+".class")||n.equals(DY))continue;
    try(var a=in.getInputStream(f);var b=edit.getInputStream(edit.getEntry(n))){
     if(!Arrays.equals(a.readAllBytes(),b.readAllBytes()))throw new AssertionError(n);
    }
   }
  }
  System.out.println("Only two own class entries and four supporting GroundTint classes changed. New Paper SHA: "+digest(out));
 }
}
