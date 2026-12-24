import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Fail-closed merger: never replaces an upstream-changed class wholesale. */
public final class RebaseRelease149 {
 static final String GSESSION="org/geysermc/geyser/session/GeyserSession.class";
 static final String SLOT="org/geysermc/geyser/translator/protocol/java/inventory/JavaContainerSetSlotTranslator.class";
 static final String PREVIEW="org/geysermc/geyser/inventory/recipe/DogBackpackFusionPreview";
 static final String SEAT="org/geysermc/geyser/session/WearNativeSeat134";
 static final String SEND="sendUpstreamPacket(Lorg/cloudburstmc/protocol/bedrock/packet/BedrockPacket;)V";
 static final String B1344="9C795161CE48179B15A46190EA3D68B0AB4E3B08CA1AFE3B11D43C180889F112";
 static final String B1352="8F680AA87CD4FB4E8F8369584E32709610B0351CDA5D094D71EC9F05A0C77829";
 static final String RELEASE="7D84A5B54A81D35AC881A76130778DA2B7396992CF88D50894131298B5B318FE";
 static void check(boolean ok,String why){if(!ok)throw new IllegalStateException(why);}
 static byte[] read(ZipFile z,String n)throws Exception{
   var e=z.getEntry(n);if(e==null)return null;
   try(var in=z.getInputStream(e)){return in.readAllBytes();}
 }
 static Set<String> names(ZipFile z){
   Set<String> out=new TreeSet<>();for(var en=z.entries();en.hasMoreElements();){var e=en.nextElement();check(out.add(e.getName()),"duplicate "+e.getName());}return out;
 }
 static void pin(String raw,String expect)throws Exception{
   var sh=MessageDigest.getInstance("SHA-256");try(var in=Files.newInputStream(Path.of(raw))){byte[] b=new byte[8192];for(int k;(k=in.read(b))>=0;)sh.update(b,0,k);}
   check(HexFormat.of().formatHex(sh.digest()).equalsIgnoreCase(expect),"wrong authenticated input checksum");
 }
 static ClassNode parse(byte[] b,int flags){var c=new ClassNode(Opcodes.ASM9);new ClassReader(b).accept(c,flags);return c;}
 static byte[] emit(ClassNode c){var w=new ClassWriter(0);c.accept(w);return w.toByteArray();}
 static String key(MethodNode m){return m.name+m.desc;}
 static Map<String,MethodNode> index(ClassNode c){
   Map<String,MethodNode> out=new TreeMap<>();for(var m:c.methods)check(out.put(key(m),m)==null,"multiple "+key(m));return out;
 }
 static byte[] fingerprint(String owner,MethodNode m){
   if(m==null)return null;
   var w=new ClassWriter(0);w.visit(Opcodes.V21,Opcodes.ACC_PUBLIC,owner,null,"java/lang/Object",null);
   var dst=w.visitMethod(m.access,m.name,m.desc,m.signature,m.exceptions.toArray(String[]::new));m.accept(dst);
   w.visitEnd();return w.toByteArray();
 }
 static Map<String,byte[]> marks(ClassNode c){
   Map<String,byte[]> m=new TreeMap<>();index(c).forEach((k,v)->m.put(k,fingerprint(c.name,v)));return m;
 }
 static Set<String> touches(ClassNode a,ClassNode b){
   var x=marks(a);var y=marks(b);Set<String> out=new TreeSet<>(x.keySet());out.addAll(y.keySet());out.removeIf(k->Arrays.equals(x.get(k),y.get(k)));return out;
 }
 static byte[] shell(ClassNode c){
   // Compare all class-level annotations, fields, metadata, and declared owners independent of methods.
   c.methods.clear();return emit(c);
 }
 static void frameProof(byte[] baseline,byte[] candidate,Set<String> permitted){
   var a=parse(baseline,ClassReader.SKIP_DEBUG);var b=parse(candidate,ClassReader.SKIP_DEBUG);
   check(touches(a,b).equals(permitted),"unapproved method differences "+touches(a,b));
   check(Arrays.equals(shell(a),shell(b)),"non-method attributes differ");
 }
 static int calls(MethodNode m,String owner,String name){
    int n=0;for(var i:m.instructions)if(i instanceof MethodInsnNode call&&call.owner.equals(owner)&&call.name.equals(name))n++;return n;
 }
 static byte[] session(byte[] orig,byte[] next,byte[] patched){
   var o=parse(orig,ClassReader.SKIP_DEBUG);var n=parse(next,ClassReader.SKIP_DEBUG);var p=parse(patched,ClassReader.SKIP_DEBUG);
   check(touches(o,p).equals(Set.of(SEND)),"old DBP patch modified other session methods: "+touches(o,p));
   check(Arrays.equals(fingerprint(o.name,index(o).get(SEND)),fingerprint(n.name,index(n).get(SEND))),"session preimage not identical");
   check(calls(index(p).get(SEND),SEAT,"observe")==1,"missing WearNativeSeat guard in previous accepted build");
   var fullN=parse(next,0);var fullP=parse(patched,0);
   for(int i=0;i<fullN.methods.size();i++)if(key(fullN.methods.get(i)).equals(SEND)){fullN.methods.set(i,index(fullP).get(SEND));break;}
   var result=emit(fullN);frameProof(next,result,Set.of(SEND));return result;
 }
 static byte[] slot(byte[] orig,byte[] next,byte[] patched,Path override)throws Exception{
   var o=parse(orig,ClassReader.SKIP_DEBUG);var n=parse(next,ClassReader.SKIP_DEBUG);var p=parse(patched,ClassReader.SKIP_DEBUG);
   var oldChanges=touches(o,p);
   check(oldChanges.size()==1&&oldChanges.iterator().next().startsWith("lambda$updateCraftingGrid$"),"old slot method preimage sentinel");
   var res=Files.readAllBytes(override);var out=parse(res,ClassReader.SKIP_DEBUG);
   var changed=touches(n,out);check(changed.size()==1&&changed.iterator().next().startsWith("lambda$updateCraftingGrid$"),"independent b1352 slot surgeon did not only change cooking result lambda");
   String method=changed.iterator().next();
   check(calls(index(n).get(method),PREVIEW,"fromServerSlot")==0&&calls(index(out).get(method),PREVIEW,"fromServerSlot")==1,"fromServerSlot hook precondition");
   frameProof(next,res,changed);return res;
 }
 static void main0(String... a)throws Exception{
   check(a.length==4||a.length==5,"old b1344.jar | new b1352.jar | release149.jar | audit or output.jar | optional verified b1352 SetSlot class");
   pin(a[0],B1344);pin(a[1],B1352);pin(a[2],RELEASE);
   Map<String,byte[]> update=new TreeMap<>();List<String> stop=new ArrayList<>();
   try(var u0=new ZipFile(a[0]);var u1=new ZipFile(a[1]);var release=new ZipFile(a[2])){
     var a0=names(u0);var a1=names(u1);var r=names(release);
     for(var n:a0)if(!r.contains(n))stop.add("Unapproved removal: "+n);
     for(var name:r){
       byte[] ready=read(release,name);byte[] original=read(u0,name);
       if(Arrays.equals(ready,original))continue;
       boolean overlap=a0.contains(name)&&!Arrays.equals(original,read(u1,name));
       System.out.println((!a0.contains(name)?"ADDED ":overlap?"UPSTREAM_OVERLAP ":"SAFE_CLASS_PREIMAGE_EQUAL ")+name);
       if(!a0.contains(name)){if(a1.contains(name))stop.add("new upstream name collision "+name);else update.put(name,ready);}
       else if(!overlap)update.put(name,ready);
       else if(name.equals(GSESSION)){
         try{update.put(name,session(original,read(u1,name),ready));}catch(RuntimeException x){stop.add(name+": "+x.getMessage());}
       }else if(name.equals(SLOT)&&a.length==5){
         try{update.put(name,slot(original,read(u1,name),ready,Path.of(a[4])));}catch(RuntimeException x){stop.add(name+": "+x.getMessage());}
       }else stop.add("unresolved changed upstream class "+name);
     }
     if(a[3].equals("audit")){System.out.println("AUDIT_RETURN staged="+update.size()+" unresolved="+stop);return;}
     check(stop.isEmpty(),"Refusing any candidate while hooks unresolved "+stop);
     Path out=Path.of(a[3]);check(!Files.exists(out),"create separate output, refuse overwrite");
     try(var z=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
        for(var en=u1.entries();en.hasMoreElements();){var old=en.nextElement();String n=old.getName();
           var e=new ZipEntry(n);e.setTime(0);z.putNextEntry(e);var next=update.get(n);
           if(next==null){try(var in=u1.getInputStream(old)){in.transferTo(z);}}else z.write(next);
           z.closeEntry();
        }
        for(var e:update.entrySet()) if(!a1.contains(e.getKey())){
           var n=new ZipEntry(e.getKey());n.setTime(0);z.putNextEntry(n);z.write(e.getValue());z.closeEntry();
        }
     }
     try(var z=new ZipFile(out.toFile())){
       var outN=names(z);
       check(outN.containsAll(a1),"lost upstream class or resource");
       for(var n:outN)check(Arrays.equals(read(z,n),update.containsKey(n)?update.get(n):read(u1,n)),"out of scope "+n);
     }
     System.out.println("Geyser b1352 sealed. Authenticated original upstream accepted classes="+a1.size()+" explicit targeted replacements/additions="+update.size());
   }
 }
 public static void main(String... a)throws Exception{main0(a);}
}
