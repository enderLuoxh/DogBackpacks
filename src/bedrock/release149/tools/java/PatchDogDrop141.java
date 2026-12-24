import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.nio.file.*;
import java.util.zip.*;
import java.util.*;
import static org.objectweb.asm.Opcodes.*;
public final class PatchDogDrop141 {
 static final String CE="org/geysermc/geyser/entity/type/", ENTITY=CE+"ItemEntity", NEW=CE+"DogDropBody141", SESSION="Lorg/geysermc/geyser/session/GeyserSession;", STACK="Lorg/geysermc/mcprotocollib/protocol/data/game/item/ItemStack;", DATA="Lorg/cloudburstmc/protocol/bedrock/data/inventory/ItemData;", META="Lorg/geysermc/mcprotocollib/protocol/data/game/entity/metadata/EntityMetadata;";
 static byte[] code(byte[] old){
  var c=new ClassNode();new ClassReader(old).accept(c,0);int visits=0;
  for(var m:c.methods)if(m.name.equals("setItem")&&m.desc.equals("("+META+")V"))for(var n:m.instructions.toArray())if(n instanceof MethodInsnNode i&&i.getOpcode()==INVOKESTATIC&&i.name.equals("translateToBedrock")&&i.owner.equals("org/geysermc/geyser/translator/item/ItemTranslator")&&i.desc.equals("("+SESSION+STACK+")"+DATA)){
    var w=new InsnList();w.add(new VarInsnNode(ALOAD,1));w.add(new VarInsnNode(ALOAD,0));w.add(new FieldInsnNode(GETFIELD,ENTITY,"session",SESSION));w.add(new MethodInsnNode(INVOKESTATIC,NEW,"visual","("+DATA+META+SESSION+")"+DATA,false));m.instructions.insert(n,w);++visits;
  }
  if(visits!=1)throw new AssertionError("exact ItemEntity anchor "+visits);
  var out=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(out);return out.toByteArray();
 }
 public static void main(String[] argv)throws Exception{
  var p=Path.of(argv[0]);var sha=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));
  if(!sha.equals("a16140553e3470c80f8c1da2c4382a768a5a2ff8d40ce222d554b312fa158c92"))throw new IllegalStateException("only approved sealed A161 base");
  try(var in=new ZipFile(p.toFile());var out=new ZipOutputStream(Files.newOutputStream(Path.of(argv[1]),StandardOpenOption.CREATE_NEW))){
   if(in.getEntry(NEW+".class")!=null||in.getEntry(ENTITY+".class")==null)throw new AssertionError("Jar class counts");
   for(var e:Collections.list(in.entries())){
    var name=e.getName();var ne=new ZipEntry(name);ne.setTime(e.getTime());out.putNextEntry(ne);
    try(var data=in.getInputStream(e)){if(name.equals(ENTITY+".class"))out.write(code(data.readAllBytes()));else data.transferTo(out);}
    out.closeEntry();
   }
   for(var p0:List.of(NEW+".class",NEW+"$Tier.class")){
    var e=new ZipEntry(p0);e.setTime(0);out.putNextEntry(e);Files.copy(Path.of(argv[2],p0),out);out.closeEntry();
   }
  }
 }
}
