import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Updates the exact coupled release witnesses. Never edits or starts an input. */
public final class SealPaper150Pair {
    static final String OLD_PAPER="551C944E68471263CC1F96385E280BB84215882BF347270D51914CEE45C87310";
    static final String OLD_FUSED="632C5F5E61D80E3945650A28421E91BC5BCACFF3442D8B7E9278BFFB73163FBA";
    static final String OLD_GEYSER="A947A6D503D51FA4744BEB2F746E5CB0211D8676107769FB24C8ABEB5DBD1319";
    static final String FUSION_GUARD="cn/bigblackdog/backpacks/proof/PaperFused141";
    static final String BRIDGE_GUARD="org/geysermc/geyser/session/BedrockRelease149";
    static final String INTEGRATION="cn/bigblackdog/backpacks/integration/";
    static final Map<String,String> WITNESSES=Map.of(
        "DogBackpacksIntegrationPlugin","4DA8B01FE407219080596E45AD61857EECD11F54FFF7A909C566557BBC2F506D",
        "MountedBackProjection","055ABE315F2CDD9A90EB7954AC48FA441FFBA197A82845EC7AE2516FF436AF61",
        "MountedBackProjection$ChestHeaders","CA4B5447B18C971437160BB2B8F96678FB8BCF0A36317DA14822E17397376062",
        "MountedBackProjection$View","CDDF5F1D4CE50B44508FED1B78C3BEB16712909955071F1AAD2363EB476818C0",
        "PaperWearIdentity114$Ticket","2BFC8440821108970B6871C733A32B9A24EB5D153DA7393B41E8747E9F8F26D7",
        "ArmorFusion","15268E0C05455B0FF913339A21B7DFB2CAE7BA1267E79937C1BAA59A6162CA3B");
    static final String PLUGIN="DogBackpacksIntegrationPlugin";

    static String digest(Path input)throws Exception{
        var md=MessageDigest.getInstance("SHA-256");
        try(var in=Files.newInputStream(input)){
            var buf=new byte[16384];
            for(int n;(n=in.read(buf))>=0;)if(n>0)md.update(buf,0,n);
        }
        return HexFormat.of().withUpperCase().formatHex(md.digest());
    }

    static byte[] exactClass(ZipFile zip,String member)throws IOException{
        var e=zip.getEntry(member+".class");
        if(e==null||e.getSize()<4||e.getSize()>1024*1024)throw new IOException("Missing/unbounded class: "+member);
        try(var in=zip.getInputStream(e)){return in.readAllBytes();}
    }

    static String checkPaper(Path file)throws Exception{
        String pluginDigest=null;
        try (var zip=new ZipFile(file.toFile())){
            if(zip.getEntry(INTEGRATION+"HandWear150.class")==null)
                throw new IllegalArgumentException("Must be the verified Paper 150 build, not a baseline");
            for(var pin:WITNESSES.entrySet()){
                byte[] content=exactClass(zip,INTEGRATION+pin.getKey());
                var hash=HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
                if(pin.getKey().equals(PLUGIN)) pluginDigest=hash;
                else if(!pin.getValue().equals(hash))
                    throw new IllegalArgumentException("Unexpected changed Paper witness: "+pin.getKey());
            }
        }
        if(pluginDigest==null||pluginDigest.equals(WITNESSES.get(PLUGIN)))
            throw new IllegalArgumentException("Expected changed Paper 150 startup class");
        return pluginDigest;
    }

    static ClassNode read(byte[] body){
        var n=new ClassNode();new ClassReader(body).accept(n,0);return n;
    }
    static byte[] write(ClassNode n){
        var w=new ClassWriter(0); n.accept(w);return w.toByteArray();
    }
    static void replace(ClassNode n,String owner,Map<String,String> replacements){
        if(!n.name.equals(owner)||replacements.isEmpty())throw new IllegalArgumentException("wrong guard class");
        var counts=new HashMap<String,Integer>();
        for(var m:n.methods)for(var i:m.instructions.toArray())
            if(i instanceof LdcInsnNode l&&l.cst instanceof String old&&replacements.containsKey(old)){
                String fresh=replacements.get(old);
                if(old.equals(fresh)||!fresh.matches("[0-9A-F]{64}")||!m.name.equals("<clinit>"))
                    throw new IllegalStateException("Unexpected pin site");
                l.cst=fresh;counts.merge(old,1,Integer::sum);
            }
        for(String old:replacements.keySet())
            if(counts.getOrDefault(old,0)!=1)throw new IllegalStateException("Expected one exact pin constant");
    }
    static byte[] change(byte[] body,String owner,Map<String,String> replacements){
        var parsed=read(body);
        byte[] before=write(parsed);
        replace(parsed,owner,replacements);
        byte[] patched=write(parsed);
        var restored=read(patched);
        var undo=new HashMap<String,String>();
        replacements.forEach((old,newHash)->undo.put(newHash,old));
        replace(restored,owner,undo);
        if(!Arrays.equals(before,write(restored)))throw new IllegalStateException("More than the requested pins changed");
        return patched;
    }

    static void rewrite(Path input,Path output,String guard,Map<String,String> replacements)throws Exception{
        try(var zip=new ZipFile(input.toFile())){
            var names=new HashSet<String>();
            var entries=zip.stream().toList();
            for(var e:entries) {
                if(!names.add(e.getName()))throw new IOException("Repeated entry "+e.getName());
                if(e.getName().matches("(?i)META-INF/[^/]+\\.(SF|RSA|DSA|EC)"))
                    throw new IOException("Signed source JAR requires a release signing procedure");
            }
            byte[] patched=change(exactClass(zip,guard),guard,replacements);
            try(var out=new ZipOutputStream(Files.newOutputStream(output,StandardOpenOption.CREATE_NEW))){
                for(var e:entries){
                    var next=new ZipEntry(e.getName());next.setTime(0);out.putNextEntry(next);
                    if(e.getName().equals(guard+".class"))out.write(patched);
                    else try(var in=zip.getInputStream(e)){in.transferTo(out);}
                    out.closeEntry();
                }
            }
        }
    }

    public static void main(String[] args)throws Exception{
        if(args.length!=5)throw new IllegalArgumentException("verified-paper150.jar expected-sha256 original-fusion-632C.jar original-geyser-A947.jar new-output-directory");
        Path paper=Path.of(args[0]), fused=Path.of(args[2]), geyser=Path.of(args[3]), output=Path.of(args[4]);
        String expected=args[1].toUpperCase(Locale.ROOT);
        if(expected.equals(OLD_PAPER)||!expected.matches("[0-9A-F]{64}")||!expected.equals(digest(paper)))
            throw new IllegalArgumentException("Exact verified candidate Paper digest required");
        if(!OLD_FUSED.equals(digest(fused))||!OLD_GEYSER.equals(digest(geyser)))
            throw new IllegalArgumentException("Exact deployed 632C fusion and A947 Geyser inputs required");
        String pluginDigest=checkPaper(paper);
        Files.createDirectory(output);
        Path newFusion=output.resolve("DogBackpacks-Native-Fused-150-offline.jar");
        Path newGeyser=output.resolve("Geyser-2.12.2-b1352-DogBackpacks150-offline.jar");
        rewrite(fused,newFusion,FUSION_GUARD,Map.of(WITNESSES.get(PLUGIN),pluginDigest));
        String newFusionDigest=digest(newFusion);
        rewrite(geyser,newGeyser,BRIDGE_GUARD,Map.of(OLD_PAPER,expected,OLD_FUSED,newFusionDigest));
        System.out.println("Paper SHA256: "+expected);
        System.out.println("Fusion SHA256: "+newFusionDigest);
        System.out.println("Geyser SHA256: "+digest(newGeyser));
    }
}
