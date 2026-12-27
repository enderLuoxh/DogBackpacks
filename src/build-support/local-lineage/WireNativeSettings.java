import org.objectweb.asm.*;import org.objectweb.asm.tree.*;import static org.objectweb.asm.Opcodes.*;
import java.util.zip.*;import java.nio.file.*;
class WireNativeSettings{
 static final String P="cn/bigblackdog/backpacks/integration/", N=P+"GroundRadius62Native", EVENTS=P+"OriginalGroundEvents56";
 public static void main(String[] args)throws Exception{
   Path out=Path.of(args[1]);
   var c=new ClassNode();try(var z=new ZipFile(args[0]);var in=z.getInputStream(z.getEntry(N+".class"))){new ClassReader(in).accept(c,0);}
   int hooks=0,edits=0;
   for(var m:c.methods)if(m.name.equals("settings"))for(var i:m.instructions)if(i instanceof MethodInsnNode call){
    if(call.owner.equals(P+"GroundRadius62Settings")&&call.name.equals("edit"))edits++;
    if(call.owner.equals(EVENTS)&&call.name.equals("update")){
      if(call.getOpcode()!=INVOKEVIRTUAL||!call.desc.equals("(Lorg/bukkit/entity/Player;Lorg/bukkit/block/Block;L"+P+"OriginalGroundBody56$Paint;Ljava/util/UUID;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)V"))throw new AssertionError("changed native CAS signature");
      call.setOpcode(INVOKESTATIC);call.owner=P+"NativeGroundSettings";call.name="live";call.desc="(L"+EVENTS+";"+call.desc.substring(1);hooks++;
    }
   }
   if(hooks!=1||edits!=1)throw new AssertionError("native settings path changed");
   var w=new ClassWriter(0);c.accept(w);Files.createDirectories(out.getParent());Files.write(out,w.toByteArray(),StandardOpenOption.CREATE_NEW);
   System.out.println("actual GroundRadius62Native.settings edit and one update boundary matched");
 }
}
