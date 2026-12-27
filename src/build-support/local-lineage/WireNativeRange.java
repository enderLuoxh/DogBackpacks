import org.objectweb.asm.*;import org.objectweb.asm.tree.*;import static org.objectweb.asm.Opcodes.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
class WireNativeRange{
 static final String P=WireNativeHopper.P,N=P+"GroundRadius62Native",C=P+"GroundRadius62Core",H=P+"NativeRangeBoundary",SITE=N+"$Site",KEY="Lorg/bukkit/NamespacedKey;",STACK="Lnet/minecraft/world/item/ItemStack;",CHUNK="Lnet/minecraft/world/level/chunk/LevelChunk;",CODEC="L"+P+"BackpackNbt;";
 static void load(InsnList a,int slot){a.add(new VarInsnNode(ALOAD,slot));}
 public static void main(String[] args)throws Exception{
  try(var z=new ZipFile(args[0])){
   var n=WireNativeReferences.load(z,N);var m=n.methods.stream().filter(i->i.name.equals("credit")).findFirst().orElseThrow();if(!m.tryCatchBlocks.isEmpty())throw new AssertionError("exception layout");
   int plans=0,debits=0;var writes=new ArrayList<MethodInsnNode>();
   for(var method:n.methods)for(var node:method.instructions.toArray())if(node instanceof MethodInsnNode i){
    if(i.getOpcode()==INVOKESTATIC&&i.owner.equals(C)&&i.name.equals("plan")&&!method.name.equals("credit")){i.owner=H;plans++;}
    if(method.name.equals("debit")&&i.owner.equals(P+"GroundRadius62Proof")&&i.name.equals("rootDigest")){i.owner=H;i.name="debitDigest";debits++;}
    if(method==m&&i.name.equals("set")&&i.owner.endsWith("/DirtyCraftPersistentDataContainer"))writes.add(i);
   }
   if(plans!=2||debits!=1||writes.size()!=2)throw new AssertionError("unexpected range signatures "+plans+"/"+debits+"/"+writes.size());
   var first=writes.get(0);AbstractInsnNode start=first;while(start!=null&&!(start instanceof FrameNode))start=start.getPrevious();
   if(start==null)throw new AssertionError("missing prepared-write branch");
   AbstractInsnNode begin=start.getNext();while(begin.getOpcode()<0)begin=begin.getNext();
   if(!(begin instanceof VarInsnNode v)||v.getOpcode()!=ALOAD||v.var!=12)throw new AssertionError("unexpected first physical write");
   for(var t=begin;t!=null;){var next=t.getNext();m.instructions.remove(t);t=next;}
   if(m.localVariables!=null)m.localVariables.clear();
   var a=m.instructions;load(a,0);a.add(new FieldInsnNode(GETFIELD,N,"codec",CODEC));load(a,7);load(a,9);a.add(new MethodInsnNode(INVOKEVIRTUAL,C+"$Plan","after","()"+STACK,false));
   load(a,3);a.add(new FieldInsnNode(GETFIELD,SITE,"chunk",CHUNK));load(a,3);a.add(new FieldInsnNode(GETFIELD,SITE,"identity","L"+P+"OriginalGroundBody56$Site;"));a.add(new MethodInsnNode(INVOKEVIRTUAL,P+"OriginalGroundBody56$Site","key","()"+KEY,false));
   load(a,1);a.add(new MethodInsnNode(INVOKESTATIC,N,"pendingKey","(L"+C+"$Ticket;)"+KEY,false));load(a,3);a.add(new FieldInsnNode(GETFIELD,SITE,"bytes","[B"));load(a,10);load(a,11);a.add(new MethodInsnNode(INVOKESTATIC,H,"live","("+CODEC+STACK+STACK+CHUNK+KEY+KEY+"[B[B[B)Z",false));a.add(new InsnNode(IRETURN));
   WireNativeReferences.save(Path.of(args[1]),n);System.out.println("Pinned native range claim/pre-debit checks and two-field chunk commit routed through shared authority");
  }
 }
}
