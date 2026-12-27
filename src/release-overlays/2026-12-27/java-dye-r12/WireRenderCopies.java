import java.nio.file.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
class WireRenderCopies implements Opcodes {
  public static void main(String[] args) throws Exception {
    ClassNode cl=new ClassNode();
    new ClassReader(Files.readAllBytes(Path.of(args[0]))).accept(cl,0);
    final String owner="cn/bigblackdog/backpacks/menu/NmsMenuData";
    final String stack="Lnet/minecraft/world/item/ItemStack;";
    final String tint="L"+owner+"$Tint;";
    final String d="(Lcn/bigblackdog/backpacks/menu/MenuRules$Tier;"+tint+")"+stack;
    final String hook="("+stack+tint+")V";
    int n=0;
    for(MethodNode m: cl.methods) {
      if(!(m.name.equals("previewModel")||m.name.equals("projection"))||!m.desc.equals(d)) continue;
      int count=0;
      for(AbstractInsnNode a:m.instructions.toArray()) {
        if(a instanceof MethodInsnNode p && p.getOpcode()==INVOKESTATIC && p.owner.equals(owner) && p.name.equals("applyTint") && p.desc.equals(hook)) {
          if(!(a.getPrevious() instanceof VarInsnNode p1)||p1.getOpcode()!=ALOAD||p1.var!=1||
             !(a.getPrevious().getPrevious() instanceof VarInsnNode p2)||p2.getOpcode()!=ALOAD||p2.var!=2)
            throw new IllegalStateException("Unexpected locals: "+m.name);
          InsnList seq=new InsnList();
          seq.add(new VarInsnNode(ALOAD,2));
          seq.add(new VarInsnNode(ALOAD,1));
          seq.add(new MethodInsnNode(INVOKESTATIC,"cn/bigblackdog/backpacks/menu/JavaRenderTint","mark",hook,false));
          m.instructions.insert(a,seq); count++; n++;
        }
      }
      if(count!=1)throw new IllegalStateException("Unexpected hooks: "+m.name+"="+count);
    }
    if(n!=2)throw new IllegalStateException("Unexpected total hooks:"+n);
    ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS);
    cl.accept(cw);
    Files.write(Path.of(args[1]),cw.toByteArray());
  }
}
