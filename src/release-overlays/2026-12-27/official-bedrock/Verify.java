import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
class Verify {
 static String pkg="cn/bigblackdog/backpacks/integration/";
 static final Set<String> allowed=Set.of(
  pkg+"OfficialBedrockProjection.class",pkg+"OfficialBedrockProjection$1.class",pkg+"OfficialBedrockProjection$Audience.class");
 static String patch=pkg+"MountedBackProjection.class";
 static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
 static Set<String> entries(ZipFile z){var set=new HashSet<String>();z.stream().forEach(e->check(set.add(e.getName()),"duplicate ZIP path"));return set;}
 static byte[] get(ZipFile z,String p)throws Exception{try(var in=z.getInputStream(z.getEntry(p))){return in.readAllBytes();}}
 static ClassNode parse(byte[] body){var c=new ClassNode();new ClassReader(body).accept(c,0);return c;}
 static int calls(ClassNode cls,String method,String owner,String target){int n=0;for(var m:cls.methods)if(m.name.equals(method))for(var i:m.instructions.toArray())if(i instanceof MethodInsnNode r&&r.owner.equals(owner)&&r.name.equals(target))n++;return n;}
 static int verifyResources(ZipFile z)throws Exception{
  try(var stream=new ZipInputStream(new ByteArrayInputStream(get(z,"DogBackpacks.mcpack")))){
   var names=new HashSet<String>();
   for(ZipEntry e;(e=stream.getNextEntry())!=null;){
    check(names.add(e.getName()),"duplicate pack entry");
    check(!e.getName().startsWith("entity/")&&!e.getName().startsWith("animations/")&&!e.getName().startsWith("render_controllers/dbporiginal/"),"overrides shared CE resources");
    stream.readAllBytes();
   }
   check(names.contains("manifest.json"),"no manifest");
   check(names.stream().filter(n->n.startsWith("attachables/ce/external/")).count()==6,"unexpected CE attachable count");
   check(names.stream().filter(n->n.endsWith("_chestplate.player.json")).count()==6,"missing fused tiers");
   check(names.contains("models/entity/dbp/native138.geo.json"),"model geometry missing");
   return names.size()-1;
  }
 }
 public static void main(String[] args)throws Exception{
  try(var base=new ZipFile(args[0]);var candidate=new ZipFile(args[1]);var ext=new ZipFile(args[2])){
   var before=entries(base);var after=entries(candidate);
   var plus=new HashSet<>(after);plus.removeAll(before);check(plus.equals(allowed),"unexpected extra classes");
   var minus=new HashSet<>(before);minus.removeAll(after);check(minus.isEmpty(),"expected existing files kept");
   int same=0;
   for(var name:before)if(!name.equals(patch)){check(Arrays.equals(get(base,name),get(candidate,name)),name);same++;}
   var cls=parse(get(candidate,patch));var own=pkg+"OfficialBedrockProjection";
   check(calls(parse(get(candidate,pkg+"DogBackpacksIntegrationPlugin.class")),"onEnable",pkg+"MountedBackProjection","start")==1,"onEnable has no real start");
   check(calls(cls,"start",pkg+"MountedBackProjection","resolveClientKind")==1,"start lost kind resolver");
   check(calls(cls,"update",own,"reconcile")==1,"live viewer bridge");
   check(calls(cls,"remove",own,"clear")==1&&calls(cls,"close",own,"clearAll")==1,"cleanup ownership");
   check(calls(cls,"resolveClientKind",own,"javaViewer")==1,"public client lookup");
   check(cls.methods.stream().noneMatch(m->m.name.startsWith("lambda$resolveClientKind")),"old reflective lambdas retained");
   check(entries(ext).stream().filter(n->n.equals("extension.yml")).count()==1,"extension entry count");
   String meta=new String(get(ext,"extension.yml"),java.nio.charset.StandardCharsets.UTF_8);
   check(meta.lines().filter(l->l.startsWith("main:")).count()==1&&meta.contains("main: cn.bigblackdog.backpacks.unified.Unified"),"wrong entry point");
   check(entries(ext).stream().noneMatch(n->n.endsWith(".jar")||n.startsWith("org/")),"shaded dependency");
   System.out.println("Paper: "+same+" unchanged ZIP entries; only owned projection changed, 3 owned classes added.");
   System.out.println("Resource pack: "+verifyResources(ext)+" files, 6 verified owned CE attachables, 0 generic CE render overrides.");
  }
  Class.forName("cn.bigblackdog.backpacks.integration.MountedBackProjection");
  Class.forName("cn.bigblackdog.backpacks.integration.OfficialBedrockProjection");
  Class.forName("cn.bigblackdog.backpacks.unified.Unified");
  System.out.println("JVM class verification passed");
 }
}
