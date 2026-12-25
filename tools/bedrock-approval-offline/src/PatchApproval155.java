import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Exact-input migration writer. A different build requires a fresh, reviewed witness set. */
final class PatchApproval155 implements Opcodes {
    private static final String OLD_GEYSER="882e66ff09fc9bc5287c56c09ff6311b0dbc5330616ff1dc7ae4e06823813e1c";
    private static final String OLD_PAPER="f04a0c556b17b7be84889870590edd700d1b8de1432ee4bb665f226bce8438dd";
    private static final String OLD_FUSION="f7ba139c1a0977d27070a377cd498da08d1ce3221d68f5c425256a88759cfde9";
    private static final String SESSION="org/geysermc/geyser/session/";
    private static final String PAPER="cn/bigblackdog/backpacks/integration/";
    private static final String MENU="cn/bigblackdog/backpacks/menu/";
    private static final String FUSED="cn/bigblackdog/backpacks/proof/";
    private static final String GUARD=SESSION+"BedrockRelease149";
    private static final String HELPER=SESSION+"ApprovedBedrock155";
    private static final String WITNESS="META-INF/dogbackpacks/bedrock-compat155.tsv";
    private static final String SIG="(Ljava/lang/String;Ljava/lang/String;)Z";
    private static final Map<String,List<String>> SETS=Map.of(
        "geyser",List.of(SESSION+"GeyserSession",SESSION+"WearNative138",SESSION+"MobileWear148",SESSION+"MergedBedrockPack146",
            SESSION+"MergedBedrockPack146$Witness",SESSION+"WearIdentity114",SESSION+"WearIdentity114$Identity",
            "org/geysermc/geyser/network/bedrock/UpstreamPacketHandler",
            "org/geysermc/geyser/translator/protocol/bedrock/BedrockItemStackRequestTranslator",
            "org/geysermc/geyser/translator/inventory/DogBackpacksCreativeSwap153"),
        "paper",List.of(PAPER+"DogBackpacksIntegrationPlugin",PAPER+"MountedBackProjection",PAPER+"MountedBackProjection$ChestHeaders",
            PAPER+"MountedBackProjection$ChestHeaders$Entry",PAPER+"MountedBackProjection$View",PAPER+"PaperWearIdentity114",
            PAPER+"PaperWearIdentity114$Ticket",PAPER+"ArmorFusion",PAPER+"ArmorFusion$Parts",MENU+"NmsMenuData",
            MENU+"NmsMenuData$BagHeader",MENU+"NmsMenuData$Tint",MENU+"MenuRules$Profile",MENU+"MenuRules$Tier"),
        "fusion",List.of(FUSED+"NativeFused141",FUSED+"NativeFused141$Watch",FUSED+"NativeFused141$Render",
            FUSED+"NativeFused141$ExactPackCompletion",FUSED+"NativeFused141$CurrentCarrier",FUSED+"PaperFused141",
            FUSED+"PaperFused141$Observer",FUSED+"PaperFused141$Witness","extension.yml"));

    public static void main(String[] args)throws Exception {
        if(args.length!=5)throw new IllegalArgumentException("exact-882E Geyser, F04A Paper, F7BA Fusion, compiled adapter folder, new output file");
        var geyser=Path.of(args[0]);var paper=Path.of(args[1]);var fusion=Path.of(args[2]);
        var compiled=Path.of(args[3]);var out=Path.of(args[4]);
        require(geyser,OLD_GEYSER);require(paper,OLD_PAPER);require(fusion,OLD_FUSION);
        var members=new TreeMap<String,Path>(Map.of("geyser",geyser,"paper",paper,"fusion",fusion));
        var index=new StringBuilder();
        for(var group:members.entrySet()){
            String role=group.getKey();
            try(var zip=new ZipFile(group.getValue().toFile())){
                unique(zip);
                for(String entry:SETS.get(role)){
                    if(!entry.endsWith(".yml"))entry += ".class";
                    index.append(role).append('\t').append(entry).append('\t').append(sha(read(zip,entry))).append('\n');
                }
            }
        }
        byte[] witness=index.toString().getBytes(StandardCharsets.US_ASCII);
        var add=new TreeMap<String,byte[]>();
        try(var paths=Files.list(compiled.resolve(SESSION))){
            for(var p:paths.filter(f->f.getFileName().toString().matches("ApprovedBedrock155(?:\\$.*)?\\.class")).toList())
                add.put(SESSION+p.getFileName(),Files.readAllBytes(p));
        }
        if(add.size()!=3||!add.containsKey(HELPER+".class"))throw new IOException("Expected three verified adapter classes");
        add.put(WITNESS,witness);
        byte[] bridged;
        try(var zip=new ZipFile(geyser.toFile()); var dest=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
            unique(zip);
            if(zip.stream().anyMatch(e->add.containsKey(e.getName())||e.getName().matches("(?i)META-INF/[^/]+\\.(SF|RSA|DSA|EC)")))
                throw new IOException("Conflicting additions or signed input");
            bridged=replace(read(zip,GUARD+".class"));
            for(var e:zip.stream().toList()){
                var entry=new ZipEntry(e.getName());entry.setTime(0);dest.putNextEntry(entry);
                if(e.getName().equals(GUARD+".class"))dest.write(bridged);
                else try(var in=zip.getInputStream(e)){in.transferTo(dest);}
                dest.closeEntry();
            }
            for(var row:add.entrySet()){
                var entry=new ZipEntry(row.getKey());entry.setTime(0);dest.putNextEntry(entry);dest.write(row.getValue());dest.closeEntry();
            }
        }
        int unaffected=0;
        try(var before=new ZipFile(geyser.toFile());var after=new ZipFile(out.toFile())){
            unique(after);
            if(after.size()!=before.size()+add.size())throw new IOException("Unexpected new jar size");
            for(var e:before.stream().toList()){
                var next=after.getEntry(e.getName());if(next==null)throw new IOException("Missing member "+e.getName());
                try(var a=before.getInputStream(e);var b=after.getInputStream(next)){
                    if(e.getName().equals(GUARD+".class")){
                        if(!Arrays.equals(bridged,b.readAllBytes()))throw new IOException("Wrong patch");
                    }else{
                        if(!equalStreams(a,b))throw new IOException("Unrelated member modified "+e.getName());
                        unaffected++;
                    }
                }
            }
            for(var row:add.entrySet())if(!Arrays.equals(row.getValue(),read(after,row.getKey())))throw new IOException("Incorrect addition");
        }
        System.out.println("BEDROCK_APPROVAL_PATCH unchanged="+unaffected+" changed=1 added="+add.size()
            +" witnesses="+SETS.values().stream().mapToInt(List::size).sum()+" sha256="+sha(out));
    }

    private static void unique(ZipFile jar)throws IOException{
        var keys=new HashSet<String>();
        for(var e:jar.stream().toList())if(!keys.add(e.getName()))throw new IOException("Duplicate member "+e.getName());
    }
    private static boolean equalStreams(InputStream first,InputStream second)throws IOException{
        var a=new byte[16384];var b=new byte[16384];
        for(;;){
            int x=first.readNBytes(a,0,a.length);
            int y=second.readNBytes(b,0,b.length);
            if(x!=y||!Arrays.equals(a,0,x,b,0,y))return false;
            if(x==0)return true;
        }
    }
    private static byte[] read(ZipFile zip,String name)throws IOException{
        var entry=zip.getEntry(name);
        if(entry==null||entry.isDirectory()||entry.getSize()<1||entry.getSize()>1048576)
            throw new IOException("Expected bounded witness "+name);
        try(var in=zip.getInputStream(entry)){
            var bytes=in.readNBytes(1048577);
            if(bytes.length!=entry.getSize())throw new IOException("Wrong witness size "+name);
            return bytes;
        }
    }
    private static void require(Path path,String expected)throws Exception{
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||!expected.equals(sha(path)))
            throw new IOException("Unexpected migration input "+path.getFileName());
    }
    static String sha(Path path)throws Exception{
        var md=MessageDigest.getInstance("SHA-256");
        try(var in=Files.newInputStream(path)){
            var b=new byte[16384];
            for(int n;(n=in.read(b))>=0;)md.update(b,0,n);
        }
        return HexFormat.of().formatHex(md.digest());
    }
    private static String sha(byte[] bytes)throws Exception{
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
    private static byte[] withoutExact(byte[] body) {
        var node=new ClassNode();new ClassReader(body).accept(node,0);
        node.methods.removeIf(m->m.name.equals("exact")&&m.desc.equals(SIG));
        var output=new ClassWriter(0);node.accept(output);return output.toByteArray();
    }
    static byte[] replace(byte[] body) {
        var node=new ClassNode();new ClassReader(body).accept(node,0);
        if(!node.name.equals(GUARD))throw new IllegalArgumentException("Wrong class");
        var hits=node.methods.stream().filter(m->m.name.equals("exact")&&m.desc.equals(SIG)).toList();
        if(hits.size()!=1)throw new IllegalStateException("Expected the exact single role gate");
        var m=hits.getFirst();
        var ops=Arrays.stream(m.instructions.toArray()).filter(i->i.getOpcode()>=0).toList();
        if(ops.size()!=7||!(ops.get(5) instanceof MethodInsnNode call)||!call.owner.equals(GUARD)||!call.name.equals("exactAt")
            ||!call.desc.equals(SIG))throw new IllegalStateException("Unexpected original role gate");
        m.instructions.clear();m.tryCatchBlocks.clear();m.localVariables=null;
        m.instructions.add(new VarInsnNode(ALOAD,0));m.instructions.add(new VarInsnNode(ALOAD,1));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC,HELPER,"exactRole",SIG,false));
        m.instructions.add(new InsnNode(IRETURN));
        m.maxStack=2;m.maxLocals=2;
        var result=new ClassWriter(0);node.accept(result);var changed=result.toByteArray();
        if(!Arrays.equals(withoutExact(body),withoutExact(changed)))throw new IllegalStateException("Unrelated method or metadata changed");
        return changed;
    }
}
