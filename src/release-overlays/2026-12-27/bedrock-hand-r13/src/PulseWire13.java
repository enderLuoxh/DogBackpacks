import java.nio.file.*;
import org.objectweb.asm.*;
public final class PulseWire13 {
 public static void main(String[] a)throws Exception {
  var r=new ClassReader(Files.readAllBytes(Path.of(a[0])));
  var w=new ClassWriter(r,0);
  int[] count={0};
  r.accept(new ClassVisitor(Opcodes.ASM9,w){
   @Override public MethodVisitor visitMethod(int access,String name,String desc,String signature,String[] exceptions){
    var m=super.visitMethod(access,name,desc,signature,exceptions);
    if(name.equals("pulse")&&desc.equals("()V"))return new MethodVisitor(Opcodes.ASM9,m){
     public void visitVarInsn(int opcode,int slot){
      super.visitVarInsn(opcode,slot);
      if(opcode==Opcodes.ASTORE&&slot==1) {
       super.visitVarInsn(Opcodes.ALOAD,1);
       super.visitMethodInsn(Opcodes.INVOKESTATIC,"cn/bigblackdog/backpacks/integration/BedrockHandColor13","pulse","(Ljava/util/Collection;)V",false);
       count[0]++;
      }
     }
    };
    if(name.equals("close")&&desc.equals("()V"))return new MethodVisitor(Opcodes.ASM9,m){
     public void visitCode(){
      super.visitCode();
      super.visitMethodInsn(Opcodes.INVOKESTATIC,"cn/bigblackdog/backpacks/integration/BedrockHandColor13","clear","()V",false);
      count[0]++;
     }
    };
    return m;
   }
  },0);
  if(count[0]!=2)throw new IllegalStateException("expected named pulse+close hooks, got "+count[0]);
  Files.write(Path.of(a[1]),w.toByteArray());
 }
}
