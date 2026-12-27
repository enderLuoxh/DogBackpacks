import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
class Harness{
 static ClassNode load(String k)throws Exception{
  var n=new ClassNode();new ClassReader(Harness.class.getResourceAsStream("/"+k+".class")).accept(n,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);return n;
 }
 public static void main(String[] args)throws Exception{
  String root="cn/bigblackdog/backpacks/integration/",b=root+"Bench",pro=root+"FusionProtection",ev="org/bukkit/event/player/PlayerArmorStandManipulateEvent",player="org/bukkit/entity/Player",craft="org/bukkit/craftbukkit/entity/CraftPlayer",sp="net/minecraft/server/level/ServerPlayer";
  var n=load(b);var swap=n.methods.stream().filter(m->m.name.equals("swap")).findFirst().orElseThrow();
  n.methods.removeIf(m->m.name.equals("stand"));
  for(var m:load(pro).methods)if(Set.of("stand","fused","preventCopy").contains(m.name)){
   m.desc=m.desc.replace(ev,b);m.visibleAnnotations=null;
   for(var x:m.instructions.toArray()){
    if(x instanceof FieldInsnNode f&&f.owner.equals(pro))f.owner=b;
    if(x instanceof TypeInsnNode t&&t.desc.equals(craft))t.desc=b;
    if(x instanceof MethodInsnNode call&&Set.of(pro,ev,player,craft,sp).contains(call.owner)){
      call.owner=b;call.desc=call.desc.replace(ev,b).replace(player,b).replace(sp,b);
      if(call.itf){call.itf=false;call.setOpcode(INVOKEVIRTUAL);}
    }
   }n.methods.add(m);
  }
  var src=load("net/minecraft/world/entity/decoration/ArmorStand").methods.stream().filter(m->m.name.equals("swapItem")).findFirst().orElseThrow();
  var start=Arrays.stream(src.instructions.toArray()).filter(x->x instanceof MethodInsnNode c&&c.name.equals("hasInfiniteMaterials")).findFirst().orElseThrow().getPrevious();
  while(src.instructions.getFirst()!=start)src.instructions.remove(src.instructions.getFirst());
  for(var x:src.instructions.toArray())if(x instanceof MethodInsnNode c&&Set.of("hasInfiniteMaterials","setItemInHand","setItemSlot").contains(c.name))c.owner=b;
  swap.instructions=src.instructions;
  var w=new ClassWriter(ClassWriter.COMPUTE_FRAMES);n.accept(w);Files.write(Path.of(args[0],b+".class"),w.toByteArray());
 }
}
