import org.objectweb.asm.*;import org.objectweb.asm.tree.*;import static org.objectweb.asm.Opcodes.*;import java.nio.file.*;import java.util.zip.*;
class WireNativeDyeCraft {
 public static void main(String[] args)throws Exception{
  String p="cn/bigblackdog/backpacks/integration/", c=p+"BackpackRecipes", stack="Lnet/minecraft/world/item/ItemStack;";
  var n=new ClassNode();
  try(var z=new ZipFile(args[0]);var in=z.getInputStream(z.getEntry(c+".class"))){new ClassReader(in).accept(n,0);}
  int hooks=0,previews=0;
  for(var m:n.methods)for(var i:m.instructions.toArray())if(i instanceof MethodInsnNode call&&call.getOpcode()==INVOKESTATIC){
   if(m.name.equals("preview")&&call.owner.equals(p+"CraftDyes")&&call.name.equals("forViewer"))previews++;
   if(m.name.equals("take")&&call.owner.equals("net/minecraft/world/item/ItemStack")&&call.name.equals("matches")&&call.desc.equals("("+stack+stack+")Z")){
      var extra=new InsnList();extra.add(new VarInsnNode(ALOAD,1));extra.add(new VarInsnNode(ALOAD,2));extra.add(new VarInsnNode(ALOAD,0));extra.add(new FieldInsnNode(GETFIELD,c,"engine","L"+p+"BackpackEngine;"));m.instructions.insertBefore(call,extra);
      call.owner=p+"NativeDyeCraft";call.name="checkedTake";call.desc="("+stack+stack+"Lorg/bukkit/event/inventory/CraftItemEvent;Ljava/util/List;L"+p+"BackpackEngine;)Z";hooks++;
   }
  }
  if(hooks!=1||previews!=1)throw new AssertionError("unexpected BackpackRecipes dye call sites");
  var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);n.accept(w);
  Path out=Path.of(args[1]);Files.createDirectories(out.getParent());Files.write(out,w.toByteArray(),StandardOpenOption.CREATE_NEW);
 }
}
