import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public class PreviewPatch {
 static final String R="org/geysermc/geyser/inventory/recipe/",U=R+"RecipeUtil",S=R+"GeyserShapedRecipe",H=R+"DogBackpackFusionPreview";
 static final String T="org/geysermc/geyser/translator/protocol/java/inventory/JavaContainerSetSlotTranslator";
 static final String P="org/geysermc/geyser/session/GeyserSession",I="org/cloudburstmc/protocol/bedrock/data/inventory/ItemData",N="org/cloudburstmc/nbt/NbtMap";
 static final String D="org/geysermc/mcprotocollib/protocol/data/game/recipe/display/slot/SlotDisplay";
 static final String PAIR="org/geysermc/geyser/platform/spigot/shaded/it/unimi/dsi/fastutil/Pair";
 static final String COMBO="(L"+P+";L"+D+";Ljava/util/List;)L"+PAIR+";";
 static final String TRAN="(L"+P+";L"+D+";)L"+PAIR+";";
 static void ck(boolean ok,String what){if(!ok)throw new IllegalStateException(what);}
 static byte[] edit(byte[] bytes,String c,boolean testContext)throws Exception{
   var node=new ClassNode();var old=new ClassReader(bytes);old.accept(node,0);
   int altered=0,test=0;
   for(var m:node.methods)for(var j:m.instructions.toArray()){
    if(!(j instanceof MethodInsnNode call))continue;
    if(c.equals(T)&&call.owner.equals(S)&&call.name.equals("asRecipeData")&&call.desc.equals("(L"+P+";)Ljava/util/List;")){
       m.instructions.set(call,new MethodInsnNode(Opcodes.INVOKESTATIC,H,"fromServerSlot","(L"+S+";L"+P+";)Ljava/util/List;",false));altered++;
    }
    if(c.equals(U)&&m.name.equals("combinations")&&m.desc.equals(COMBO)){
      if(testContext&&call.owner.equals(U)&&call.name.equals("translateToInput")){
          m.instructions.set(call,new MethodInsnNode(Opcodes.INVOKESTATIC,R+"OfflineFusionPreviewChecks","translatedInput",call.desc,false));test++;
      }
      if(testContext&&call.owner.equals(U)&&call.name.equals("translateToOutput")&&call.desc.equals(TRAN)){
          m.instructions.set(call,new MethodInsnNode(Opcodes.INVOKESTATIC,R+"OfflineFusionPreviewChecks","translatedOutput",TRAN,false));test++;
      }
      if(call.owner.equals(I+"$Builder")&&call.name.equals("tag")&&call.desc.equals("(L"+N+";)L"+I+"$Builder;")){
       var target=call.getPrevious();ck(target.getOpcode()==Opcodes.ACONST_NULL,"existing exact tag-null");
       var seq=new InsnList();seq.add(new VarInsnNode(Opcodes.ALOAD,1));seq.add(new VarInsnNode(Opcodes.ALOAD,4));
       seq.add(new MethodInsnNode(Opcodes.INVOKESTATIC,H,"displayOnly","(L"+D+";L"+I+";)L"+N+";",false));
       m.instructions.insertBefore(target,seq);m.instructions.remove(target);altered++;
      }
    }
   }
   ck(altered==1&&test==(testContext?2:0),"exact patch seam "+c+" "+altered+" "+test);
   var w=new ClassWriter(old,ClassWriter.COMPUTE_MAXS);node.accept(w);return w.toByteArray();
 }
 public static void main(String[] a)throws Exception{
  byte[] helper=Files.readAllBytes(Path.of("classes",H+".class"));var allowed=Set.of(U+".class",T+".class");
  try(var in=new ZipFile(a[0]);var zip=new ZipOutputStream(Files.newOutputStream(Path.of(a[1]),StandardOpenOption.CREATE_NEW))){
   int done=0;for(var ent:Collections.list(in.entries())){
    var name=ent.getName();var ne=new ZipEntry(name);ne.setTime(ent.getTime());zip.putNextEntry(ne);
    try(var stream=in.getInputStream(ent)){
      if(allowed.contains(name)){var sub=name.substring(0,name.length()-6);var bytes=stream.readAllBytes();zip.write(edit(bytes,sub,false));done++;
       if(sub.equals(U)){var k=Path.of("test-injected",name);Files.createDirectories(k.getParent());Files.write(k,edit(bytes,sub,true));}
      }else {ck(!name.equals(H+".class"),"new helper");stream.transferTo(zip);}
    }zip.closeEntry();
   }
   ck(done==2,"both mounted archived classes");var e=new ZipEntry(H+".class");e.setTime(315532800000L);zip.putNextEntry(e);zip.write(helper);zip.closeEntry();
  }
  try(var x=new ZipFile(a[0]);var y=new ZipFile(a[1])){
    ck(y.size()==x.size()+1&&y.getEntry(H+".class")!=null,"one addition");
    int count=0;for(var e:Collections.list(x.entries())){var f=y.getEntry(e.getName());ck(f!=null,"missing entry");
    try(var bx=x.getInputStream(e);var by=y.getInputStream(f)){
      boolean different=!Arrays.equals(bx.readAllBytes(),by.readAllBytes());ck(different==allowed.contains(e.getName()),"delta "+e.getName());if(different)count++;
    }}
    ck(count==2,"two replacements");
  }
 }
}