import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.nio.file.*;
import java.util.zip.*;
import java.util.*;
import static org.objectweb.asm.Opcodes.*;
class PatchGroundWire140{
 static final String GS="org/geysermc/geyser/session/",GP=GS+"GroundPack140", CE="net/momirealms/craftengine/bedrock/geyser/",DISPLAY=CE+"entity/display/", DR=DISPLAY+"GroundRender140", ENTITY=DISPLAY+"GeyserModelDisplayEntity", APP=DISPLAY+"GeyserModelDisplayManager$Appearance", EVT="org/geysermc/geyser/api/event/bedrock/SessionLoadResourcePacksEvent", BRIDGE=CE+"CraftEngineGeyserExtension";
 static final String HANDLER="org/geysermc/geyser/network/bedrock/UpstreamPacketHandler";
 static byte[] change(String n,byte[] raw){
   var c=new ClassNode();new ClassReader(raw).accept(c,0);int seen=0;
   for(var m:c.methods){
    if(n.equals(HANDLER)&&m.name.equals("handle"))for(var p:m.instructions.toArray())if(p instanceof MethodInsnNode i&&i.owner.equals(GS+"WearNativeSeat134")&&i.name.equals("completion")){
       // Replay the exact already pinned R4 acknowledgement tuple; do not change R10 or existing gate.
       var w=new InsnList();w.add(new VarInsnNode(ALOAD,0));w.add(new FieldInsnNode(GETFIELD,HANDLER,"session","L"+GS+"GeyserSession;"));w.add(new VarInsnNode(ALOAD,0));w.add(new FieldInsnNode(GETFIELD,HANDLER,"sentResourcePackStack","Z"));w.add(new VarInsnNode(ALOAD,0));w.add(new FieldInsnNode(GETFIELD,HANDLER,"finishedResourcePackSending","Z"));w.add(new VarInsnNode(ALOAD,1));w.add(new VarInsnNode(ALOAD,0));w.add(new FieldInsnNode(GETFIELD,HANDLER,"resourcePackLoadEvent","Lorg/geysermc/geyser/event/type/SessionLoadResourcePacksEventImpl;"));w.add(new MethodInsnNode(INVOKESTATIC,GP,"completion",i.desc,false));m.instructions.insert(p,w);seen++;
    }
    if(n.equals(BRIDGE)&&m.name.equals("onSessionLoadResourcePacks")&&m.desc.equals("(L"+EVT+";)V")){
      var w=new InsnList();w.add(new VarInsnNode(ALOAD,1));w.add(new MethodInsnNode(INVOKESTATIC,GP,"offer",m.desc,false));m.instructions.insert(w);seen++;
    }
    if(n.equals(ENTITY)&&m.name.equals("lambda$updateDisplay$1"))for(var p:m.instructions.toArray())if(p instanceof VarInsnNode i&&i.getOpcode()==ALOAD&&i.var==3){
      var w=new InsnList();w.add(new VarInsnNode(ALOAD,0));w.add(new FieldInsnNode(GETFIELD,ENTITY,"displayItem","Lorg/geysermc/geyser/inventory/GeyserItemStack;"));w.add(new VarInsnNode(ALOAD,0));w.add(new MethodInsnNode(INVOKEVIRTUAL,ENTITY,"getSession","()L"+GS+"GeyserSession;",false));w.add(new MethodInsnNode(INVOKESTATIC,DR,"use","(L"+APP+";Lorg/geysermc/geyser/inventory/GeyserItemStack;L"+GS+"GeyserSession;)L"+APP+";",false));m.instructions.insert(p,w);seen++;
    }
   }
   if(seen!=1)throw new AssertionError(n+" visited "+seen);
   var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);return w.toByteArray();
 }
 static String hash(String p)throws Exception{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(Path.of(p))));}
 public static void main(String[] a)throws Exception{
  boolean g=switch(a[0]){case "geyser"->true;case "ce"->false;default->throw new IllegalArgumentException();};
  if(!hash(a[1]).equals(g?"b3d21c0eb88c8df2e8dd36b52572f0a42c36cdf947e82fc04b3fb8937aca2322":"d5eb36a7c722b256c049654d0dacb0e784ea3899c093aa127467ae5ce05d4740"))throw new IllegalArgumentException("input pin");
  var names=g?Set.of(HANDLER):Set.of(ENTITY,BRIDGE);String helper=g?GP:DR;int changed=0;
  try(var z=new ZipFile(a[1]);var w=new ZipOutputStream(Files.newOutputStream(Path.of(a[2]),StandardOpenOption.CREATE_NEW))){
    for(var e:Collections.list(z.entries())){String key=e.getName();byte[] payload;try(var in=z.getInputStream(e)){payload=in.readAllBytes();}if(key.equals(helper+".class"))throw new AssertionError(key);
     if(key.endsWith(".class")&&names.contains(key.substring(0,key.length()-6))){payload=change(key.substring(0,key.length()-6),payload);changed++;}w.putNextEntry(new ZipEntry(key));w.write(payload);w.closeEntry();}
    if(changed!=names.size())throw new AssertionError("missing exact targets");
    w.putNextEntry(new ZipEntry(helper+".class"));w.write(Files.readAllBytes(Path.of(a[3],helper+".class")));w.closeEntry();
  }
 }
}
