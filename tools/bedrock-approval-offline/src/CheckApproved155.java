import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.MessageDigest;
import java.util.*;

/** Run trusted tooling before putting any target executable on a JVM classpath. */
public final class CheckApproved155 {
    static final String CE_EXTENSION="a71c63e0465365ab952e9f6710c4d105c69ba80eb67df3fcc16e8877662e4939";
    static final String CE_DATA="658ff5e82c4ed74758f72c3a063fa10fab2b790227ac7ee44c8e069c901c1451";
    static final String COMMON="027d585fcf679b20088f82b3df7d219722acb849681e9e9a41f147e3c100245b";
    static final List<String> ROLES=List.of("geyser","paper","fusion","ceExtension","ceData","common");
    static final Map<String,String> FIXED=Map.of("ceExtension",CE_EXTENSION,"ceData",CE_DATA,"common",COMMON);
    static final long MAX=96L*1024*1024;
    static final int MANIFEST_MAX=16384;
    static final String PREFIX="dogbackpacks.release149.";
    private CheckApproved155(){}

    public static void main(String[] args)throws Exception {
        if(args.length!=3||!args[0].equals("--plan"))
            throw new IllegalArgumentException("--plan trusted-operator-approval.tsv new-java.argfile");
        var manifest=Path.of(args[1]);var output=Path.of(args[2]);
        if(!output.isAbsolute()||output.getParent()==null||!Files.isDirectory(output.getParent(),LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Require exclusive output under an existing absolute private directory");
        var verified=read(manifest);
        writeArgfile(output,argsFor(verified));
        System.out.println("Verified six approved/fixed artifacts; dry-run emitted "+output.getFileName()+" without launching anything");
    }

    record Artifact(Path path,String hash){}
    static Map<String,Artifact> read(Path manifest)throws Exception {
        if(!manifest.isAbsolute()||!Files.isRegularFile(manifest,LinkOption.NOFOLLOW_LINKS)
            ||Files.size(manifest)>MANIFEST_MAX)throw new IOException("Require bounded local operator approval file");
        byte[] bytes;
        try(var in=Files.newInputStream(manifest,LinkOption.NOFOLLOW_LINKS)){bytes=in.readNBytes(MANIFEST_MAX+1);}
        if(bytes.length==0||bytes.length>MANIFEST_MAX)throw new IOException("Invalid manifest length");
        String body=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        var roles=new LinkedHashMap<String,Artifact>();
        for(String line:body.lines().toList()){
            var pair=line.split("\\t",-1);
            if(pair.length!=3||!ROLES.contains(pair[0])||roles.containsKey(pair[0])
                ||pair[1].length()>4096||pair[1].codePoints().anyMatch(Character::isISOControl)
                ||!pair[2].matches("[0-9A-Fa-f]{64}"))throw new IOException("Invalid or repeated artifact role");
            String role=pair[0], hash=pair[2].toLowerCase(Locale.ROOT);
            if(FIXED.containsKey(role)&&!FIXED.get(role).equals(hash))throw new IOException("Fixed release pin differs: "+role);
            Path requested=Path.of(pair[1]);
            if(!requested.isAbsolute()||!Files.isRegularFile(requested,LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Expected absolute physical artifact: "+role);
            Path canonical=requested.toRealPath();
            if(canonical.toString().codePoints().anyMatch(Character::isISOControl)||!verify(canonical,hash))
                throw new IOException("Install approval failed: "+role);
            for(var item:roles.values())if(Files.isSameFile(canonical,item.path))
                throw new IOException("Repeated underlying artifact");
            roles.put(role,new Artifact(canonical,hash));
        }
        if(!roles.keySet().equals(Set.copyOf(ROLES)))throw new IOException("Exactly six complete roles required");
        return Map.copyOf(roles);
    }

    static List<String> argsFor(Map<String,Artifact> roles) {
        var args=new ArrayList<String>();
        for(String role:ROLES){
            var artifact=Objects.requireNonNull(roles.get(role));
            if(!FIXED.containsKey(role))args.add("-D"+PREFIX+"approved."+role+"="+artifact.hash);
            String key=role.equals("common")?"dogbackpacks.pack146.path":PREFIX+role;
            args.add("-D"+key+"="+artifact.path);
        }
        return List.copyOf(args);
    }

    static void writeArgfile(Path path,List<String> args)throws IOException {
        String body=args.stream().map(CheckApproved155::quote).reduce("",(text,arg)->text+arg+"\n");
        var encoding=java.nio.charset.Charset.forName(System.getProperty("native.encoding"));
        var encoded=encoding.newEncoder().encode(java.nio.CharBuffer.wrap(body));
        if(Files.getFileStore(path.getParent()).supportsFileAttributeView(PosixFileAttributeView.class)){
            try(var out=Files.newByteChannel(path,Set.of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE),
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))){

                while(encoded.hasRemaining())out.write(encoded);
            }
        }else try(var out=Files.newByteChannel(path,Set.of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE))){
            while(encoded.hasRemaining())out.write(encoded);
        }
    }
    static String quote(String arg) {
        if(arg.codePoints().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Unsupported control in Java argument");
        // Entire -D option is one Java launcher argument, never passed through a shell eval.
        return "\""+arg.replace("\\","\\\\").replace("\"","\\\"")+"\"";
    }

    static boolean verify(Path file,String expected)throws Exception {
        if(!file.isAbsolute()||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)
            ||expected==null||!expected.matches("[A-Fa-f0-9]{64}"))return false;
        long size=Files.size(file),count=0;
        if(size<=0||size>MAX)return false;
        var digest=MessageDigest.getInstance("SHA-256");
        try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
            var buffer=new byte[16384];
            for(int n;(n=in.read(buffer))>=0;){
                count+=n;if(count>size)return false;digest.update(buffer,0,n);
            }
        }
        return count==size&&MessageDigest.isEqual(digest.digest(),HexFormat.of().parseHex(expected));
    }
}
