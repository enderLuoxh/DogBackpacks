import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.stream.Collectors;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Offline structural proof against the exact shipped baseline, not a live Residence test. */
final class PaperDistribution150Checks {
    private static final String ROOT="cn/bigblackdog/backpacks/";
    private static final String INT=ROOT+"integration/";
    private static final String GROUND=INT+"OriginalGroundEvents56";
    private static final String ADMISSION=INT+"GroundAdmission48";
    private static int checks;

    public static void main(String[] args) throws Exception {
        try (var base=new JarFile(Path.of(args[0]).toFile()); var built=new JarFile(Path.of(args[1]).toFile())) {
            var prefixes=Set.of(INT+"LandingBackpackWiring",INT+"BackProjection",INT+"PlacedBackpackVisual",
                ROOT+"upgrades/highcapacity/SqlitePlacedDomain",ROOT+"upgrades/highcapacity/PlacedBank",
                ROOT+"upgrades/highcapacity/PaperHighCapacityHopper");
            var expected=base.stream().map(e->e.getName()).filter(name->prefixes.stream().anyMatch(
                p->name.equals(p+".class")||name.startsWith(p+"$")&&name.endsWith(".class"))).collect(Collectors.toSet());
            check(expected.size()==27,"exact retired family size");
            check(base.stream().map(e->e.getName()).filter(n->built.getJarEntry(n)==null)
                .allMatch(n->expected.contains(n)||n.equals(INT+"GroundHopper65Native$Stamp.class")
                    ||n.equals(INT+"GroundHopper65Native$PendingPlace.class")),
                "no unexpected entries removed");
            for (var path:expected) check(built.getJarEntry(path)==null,"absent "+path);
            for (var type:Set.of("ReleaseDataLayout","GroundAdmission48","GroundShell48","Expanded46",
                    "Recovery52","OriginalGroundProjection57","SupportDrop63","GroundRadius62Native",
                    "Batch83Pipeline","SharedSourceLease75","OriginalFlow56"))
                check(built.getJarEntry(INT+type+".class")!=null,"recovery/runtime "+type+" retained");
            for (var name:Set.of("build","at","container","breakBlock","world","player","platform","pinned","safeWorld")) {
                var signature=name.equals("build")?"(Lorg/bukkit/entity/Player;Lorg/bukkit/block/Block;)Z":null;
                check(java.util.Arrays.equals(methodClass(read(base,ADMISSION),name,signature),
                    methodClass(read(built,ADMISSION),name,signature)), "unchanged action binding: "+name);
            }
            var before=read(base,GROUND); var after=read(built,GROUND);
            check(calls(method(before,"use"),ADMISSION,"build")==2,"old early calls");
            check(calls(method(after,"use"),ADMISSION,"build")==1,"only duplicate preliminary destination removed");
            check(calls(method(after,"lambda$use$0"),ADMISSION,"build")==2,"both actual endpoint checks retained");
            var boundary=method(after,"lambda$use$1");
            check(calls(boundary,"org/bukkit/event/block/BlockPlaceEvent","callEvent")==1&&calls(boundary,
                "org/bukkit/event/block/BlockPlaceEvent","canBuild")==1,"native placement veto retained");
            check(calls(method(after,"use"),ADMISSION,"container")==1,"container action retained");
            check(calls(method(after,"mine"),ADMISSION,"breakBlock")==1
                &&calls(method(after,"lambda$mine$0"),ADMISSION,"breakBlock")==1,"mine admission and commit recheck retained");
            check(java.util.Arrays.equals(bytes(base,INT+"OriginalFlow56"),bytes(built,INT+"OriginalFlow56")),
                "transaction choreography byte-for-byte unchanged");
            check(java.util.Arrays.equals(bytes(base,INT+"SupportDrop63"),bytes(built,INT+"SupportDrop63")),
                "support drop recovery byte-for-byte unchanged");
            check(java.util.Arrays.equals(bytes(base,INT+"ReleaseDataLayout"),bytes(built,INT+"ReleaseDataLayout")),
                "legacy directory/archive migration byte-for-byte unchanged");
            assertBlocked(INT+"BackProjection");
            assertBlocked(INT.replace('/','.')+"BackProjection");
            TrimPaper150.requireReferenceClosure(Map.of("safe.yml", new byte[]{6}),Set.of(INT+"BackProjection"));
            check(true,"reference guard accepts unrelated resources");
        }
        System.out.println("PAPER150_DIST_SCOPE checks="+checks);
    }

    private static void assertBlocked(String fake) {
        try {
            TrimPaper150.requireReferenceClosure(Map.of("META-INF/services/test",fake.getBytes(StandardCharsets.UTF_8)),
                Set.of(INT+"BackProjection"));
            throw new AssertionError("retired reference accepted");
        } catch (IllegalStateException expected) { check(true,"retired reference rejected"); }
    }
    private static byte[] bytes(JarFile jar,String type) throws Exception {
        try (var in=jar.getInputStream(jar.getJarEntry(type+".class"))) {return in.readAllBytes();}
    }
    private static ClassNode read(JarFile jar,String type) throws Exception {
        var node=new ClassNode(); new ClassReader(bytes(jar,type)).accept(node,0); return node;
    }
    private static byte[] methodClass(ClassNode type,String name,String signature) {
        var methods=type.methods.stream().filter(m->m.name.equals(name) && (signature==null||m.desc.equals(signature))).toList();
        if (methods.size()!=1) throw new AssertionError(type.name+"."+name);
        var synthetic=new ClassWriter(0);
        synthetic.visit(Opcodes.V25,Opcodes.ACC_FINAL,"MethodFixture",null,"java/lang/Object",null);
        methods.getFirst().accept(synthetic);
        return synthetic.toByteArray();
    }
    private static MethodNode method(ClassNode type,String name) {
        var methods=type.methods.stream().filter(m->m.name.equals(name)).toList();
        if (methods.size()!=1) throw new AssertionError(type.name+"."+name);
        return methods.getFirst();
    }
    private static long calls(MethodNode m,String owner,String name) {
        return java.util.Arrays.stream(m.instructions.toArray()).filter(i->i instanceof MethodInsnNode c
            &&c.owner.equals(owner)&&c.name.equals(name)).count();
    }
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message); checks++;
    }
}
