import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
public class SealB1352SetSlot {
    private static final String PATH="org/geysermc/geyser/translator/protocol/java/inventory/JavaContainerSetSlotTranslator.class";
    private static final String RECIPE="org/geysermc/geyser/inventory/recipe/GeyserShapedRecipe";
    private static final String SESSION="Lorg/geysermc/geyser/session/GeyserSession;";
    private static final String HOLDER="Lorg/geysermc/geyser/inventory/InventoryHolder;";
    private static final String STACK="Lorg/geysermc/mcprotocollib/protocol/data/game/item/ItemStack;";
    private static final String OLD="("+SESSION+")Ljava/util/List;";
    private static final String HOOK="org/geysermc/geyser/inventory/recipe/DogBackpackFusionPreview";
    private static final String NEW="(L"+RECIPE+";"+SESSION+")Ljava/util/List;";
    static byte[] read(Path file)throws Exception{
      try(var z=new ZipFile(file.toFile());var stream=z.getInputStream(z.getEntry(PATH))){return stream.readAllBytes();}
    }
    static String sha(byte[] b)throws Exception{
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
    }
    static ClassNode parse(byte[] a){
      var n=new ClassNode(); new ClassReader(a).accept(n,0); return n;
    }
    static AbstractInsnNode walk(AbstractInsnNode i, boolean next){
      do{i=next?i.getNext():i.getPrevious();}while(i!=null&&i.getOpcode()<0);
      return i;
    }
    static MethodInsnNode find(ClassNode node,boolean patched){
      var m=node.methods.stream().filter(x->x.name.equals("lambda$updateCraftingGrid$0")&&x.desc.equals("(I"+HOLDER+SESSION+STACK+")V")).findFirst().orElseThrow();
      var i=Arrays.stream(m.instructions.toArray()).filter(x->x instanceof MethodInsnNode mi
          && mi.getOpcode()==(patched?Opcodes.INVOKESTATIC:Opcodes.INVOKEVIRTUAL)
          && mi.owner.equals(patched?HOOK:RECIPE) && mi.name.equals(patched?"fromServerSlot":"asRecipeData")
          && mi.desc.equals(patched?NEW:OLD)).toList();
      if(i.size()!=1)throw new IllegalStateException("Expected one exact call, got "+i.size());
      var mcall=(MethodInsnNode)i.get(0);
      if(!(walk(mcall,false) instanceof VarInsnNode session) || session.getOpcode()!=Opcodes.ALOAD || session.var!=2
         || !(walk(session,false) instanceof VarInsnNode recipe) || recipe.getOpcode()!=Opcodes.ALOAD || recipe.var!=14
         || !(walk(mcall,true) instanceof MethodInsnNode first) || first.getOpcode()!=Opcodes.INVOKEINTERFACE
         || !first.owner.equals("java/util/List") || !first.name.equals("getFirst") || !first.desc.equals("()Ljava/lang/Object;")){
         throw new IllegalStateException("Unexpected preview call operand or consumer");
      }
      return mcall;
    }
    static byte[] canonical(ClassNode n){
      var w=new ClassWriter(0);n.accept(w);return w.toByteArray();
    }
    public static void main(String[] a)throws Exception{
      var p=Path.of(a[0]);
      try(var in=Files.newInputStream(p)){
        var h=MessageDigest.getInstance("SHA-256");
        var buf=new byte[1<<20];for(int n;(n=in.read(buf))>=0;)if(n!=0)h.update(buf,0,n);
        if(!HexFormat.of().formatHex(h.digest()).equals("8f680aa87cd4fb4e8f8369584e32709610b0351cda5d094d71ec9f05a0c77829"))
          throw new IllegalStateException("Exact official b1352 required");
      }
      var src=read(p);
      find(parse(read(Path.of(a[1]))),true); // verified Release149 callback and stack shape
      var n=parse(src);var m=find(n,false);
      m.setOpcode(Opcodes.INVOKESTATIC);m.owner=HOOK;m.name="fromServerSlot";m.desc=NEW;
      var out=canonical(n);
      var undo=parse(out);var x=find(undo,true);
      x.setOpcode(Opcodes.INVOKEVIRTUAL);x.owner=RECIPE;x.name="asRecipeData";x.desc=OLD;
      if(!Arrays.equals(canonical(parse(src)),canonical(undo)))throw new IllegalStateException("More than one invocation changed");
      var updated=n.methods.stream().filter(y->y.name.equals("updateCraftingGrid")&&y.desc.equals("(I"+STACK+HOLDER+")V")).toList();
      if(updated.size()!=1 || (updated.get(0).access&Opcodes.ACC_PUBLIC)==0)throw new IllegalStateException("Lost upstream public refresh entrypoint");
      Files.write(Path.of(a[2]),out,StandardOpenOption.CREATE_NEW);
      System.out.println("SETSLOT_OK old="+sha(src)+" patched="+sha(out)+" one_invocation_only=true upstream_public_refresh_preserved=true");
    }
}
