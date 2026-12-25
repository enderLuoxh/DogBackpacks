package org.geysermc.geyser.session;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.bukkit.Bukkit;
import org.geysermc.geyser.GeyserImpl;

/** Independent operator approvals and scoped ABI witnesses. Does not change resource or session policy. */
final class ApprovedBedrock155 {
    static final String APPROVAL="dogbackpacks.release149.approved.";
    static final String WITNESS="META-INF/dogbackpacks/bedrock-compat155.tsv";
    static final String PAPER_MAIN="cn.bigblackdog.backpacks.integration.DogBackpacksIntegrationPlugin";
    static final String FUSION_MAIN="cn.bigblackdog.backpacks.proof.NativeFused141";
    static final List<String> ROLES=List.of("geyser","paper","fusion");
    static final long JAR_MAX=96L*1024*1024, CLASS_MAX=1024L*1024;
    private static Context approved;
    private ApprovedBedrock155(){}

    static boolean exactRole(String role,String previousHash) throws Exception {
        // No new policy for CE or data roles. Preserve the old exactAt() calls and their existing paths.
        if(!role.equals("paper")&&!role.equals("fusion"))
            return BedrockRelease149.exactAt(System.getProperty(BedrockRelease149.PREFIX+role,""),previousHash);
        var ctx=context();
        if(ctx==null)return false;
        Path active;
        if(role.equals("paper")){
            var p=Bukkit.getPluginManager().getPlugin("DogBackpacks");
            if(p==null||!p.isEnabled()||!p.getClass().getName().equals(PAPER_MAIN))return false;
            active=source(p.getClass());
        }else{
            var x=GeyserImpl.getInstance().extensionManager().extension("dbpnativefused");
            if(x==null||!x.isEnabled()||!x.getClass().getName().equals(FUSION_MAIN))return false;
            active=source(x.getClass());
        }
        return gate(role,ctx.inputs,active,ctx.members);
    }

    private static synchronized Context context() throws Exception {
        if(approved!=null)return approved;
        var args=ManagementFactory.getRuntimeMXBean().getInputArguments();
        var candidate=inspect(args,coreSource());
        if(candidate==null||!matchesFixedPaths(candidate.inputs))return null;
        approved=candidate;
        return approved;
    }

    static Path coreSource()throws Exception {
        var guard=source(BedrockRelease149.class);
        if(!Files.isSameFile(guard,source(ApprovedBedrock155.class)) || !Files.isSameFile(guard,source(GeyserImpl.class)))
            throw new IOException("Geyser core and approval guard differ");
        return guard;
    }

    static boolean matchesFixedPaths(Inputs p)throws IOException {
        return sameProperty(BedrockRelease149.PREFIX+"ceExtension",p.ceExtension)
            &&sameProperty(BedrockRelease149.PREFIX+"ceData",p.ceData)
            &&sameProperty(MergedBedrockPack146.PATH,p.common);
    }

    private static boolean sameProperty(String key,Path expected)throws IOException {
        var live=Path.of(System.getProperty(key,""));
        return legal(live)&&legal(expected)&&Files.isSameFile(live,expected);
    }

    static Context inspect(List<String> args,Path own)throws Exception {
        var boot=Inputs.read(args);
        if(!legal(own)||!legal(boot.geyserPath)||!Files.isSameFile(own,boot.geyserPath)||!sameHash(boot.geyser, digest(own))) return null;
        var members=members(own);
        return checkMembers(own,members.get("geyser"))?new Context(boot,members):null;
    }

    static boolean gate(String role,Inputs inputs,Path active,Map<String,Map<String,String>> compatibility)throws Exception {
        if(!role.equals("paper")&&!role.equals("fusion"))return false;
        Path declared=role.equals("paper")?inputs.paper:inputs.fusion;
        String expected=role.equals("paper")?inputs.paperHash:inputs.fusionHash;
        if(!legal(declared)||!legal(active)||!Files.isSameFile(declared,active)||!sameHash(expected,digest(active)))
            return false;
        return checkMembers(active,compatibility.get(role));
    }

    record Context(Inputs inputs,Map<String,Map<String,String>> members){}
    record Inputs(String geyser,Path geyserPath,Path paper,String paperHash,Path fusion,String fusionHash,
                  Path ceExtension,Path ceData,Path common){
        static Inputs read(List<String> args){
            return new Inputs(approval(args,"geyser"),path(args,BedrockRelease149.PREFIX+"geyser"),
                path(args,BedrockRelease149.PREFIX+"paper"),approval(args,"paper"),
                path(args,BedrockRelease149.PREFIX+"fusion"),approval(args,"fusion"),
                path(args,BedrockRelease149.PREFIX+"ceExtension"),path(args,BedrockRelease149.PREFIX+"ceData"),
                path(args,MergedBedrockPack146.PATH));
        }
        private static Path path(List<String> args,String role){
            var result=Path.of(one(args,role));
            if(!result.isAbsolute())throw new IllegalArgumentException("Require absolute startup path for "+role);
            return result;
        }
        private static String approval(List<String> args,String role){
            var value=one(args,APPROVAL+role);
            if(!value.matches("[0-9A-Fa-f]{64}"))throw new IllegalArgumentException("Invalid approval for "+role);
            return value;
        }
        private static String one(List<String> args,String property){
            var prefix="-D"+property;String result=null;
            for(String value:args){
                if(value.equals(prefix))throw new IllegalArgumentException("Missing value for "+property);
                if(!value.startsWith(prefix+"="))continue;
                if(result!=null)throw new IllegalArgumentException("Repeated startup value for "+property);
                result=value.substring(prefix.length()+1);
            }
            if(result==null||result.isEmpty())throw new IllegalArgumentException("Missing startup value for "+property);
            return result;
        }
    }

    static Path source(Class<?> type)throws Exception {
        var domain=type.getProtectionDomain();
        if(domain==null||domain.getCodeSource()==null)throw new IOException("Unresolved loaded program");
        var location=domain.getCodeSource().getLocation();
        if(location==null||!location.getProtocol().equals("file"))throw new IOException("Expected local program");
        var path=Path.of(location.toURI());
        if(!legal(path))throw new IOException("Unusable loaded program");
        return path;
    }

    private static boolean legal(Path file)throws IOException {
        return file!=null&&file.isAbsolute()&&Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)
              &&Files.size(file)>0&&Files.size(file)<=JAR_MAX;
    }
    private static boolean sameHash(String expected,byte[] got){
        return expected!=null&&expected.matches("[0-9A-Fa-f]{64}")
              &&got!=null&&MessageDigest.isEqual(HexFormat.of().parseHex(expected),got);
    }
    private static byte[] digest(Path input)throws Exception {
        var size=Files.size(input);var sha=MessageDigest.getInstance("SHA-256");long read=0;
        try(var in=Files.newInputStream(input,LinkOption.NOFOLLOW_LINKS)){
            var block=new byte[16384];
            for(int n;(n=in.read(block))>=0;){
                read+=n;if(read>size||read>JAR_MAX)return null;sha.update(block,0,n);
            }
        }
        return read==size?sha.digest():null;
    }
    private static boolean checkMembers(Path file,Map<String,String> expected)throws Exception {
        if(expected==null||expected.isEmpty())return false;
        try(var zip=new ZipFile(file.toFile())){
            if(!unique(zip))return false;
            for(var row:expected.entrySet()){
                var e=zip.getEntry(row.getKey());
                if(e==null||e.isDirectory()||e.getSize()<1||e.getSize()>CLASS_MAX)return false;
                try(var in=zip.getInputStream(e)){
                    var data=in.readNBytes((int)CLASS_MAX+1);
                    if(data.length!=e.getSize()||!sameHash(row.getValue(),MessageDigest.getInstance("SHA-256").digest(data)))
                        return false;
                }
            }
        }
        return true;
    }
    private static boolean unique(ZipFile jar) {
        var names=new HashSet<String>();
        for(var e:jar.stream().toList())if(!names.add(e.getName()))return false;
        return true;
    }
    private static Map<String,Map<String,String>> members(Path jar)throws Exception {
        var result=new TreeMap<String,Map<String,String>>();
        try(var zip=new ZipFile(jar.toFile())){
            if(!unique(zip))throw new IOException("Duplicate jar entries");
            var index=zip.getEntry(WITNESS);if(index==null||index.isDirectory()||index.getSize()<1||index.getSize()>32768)
                throw new IOException("Compatibility record absent");
            try(var in=zip.getInputStream(index)){
                byte[] content=in.readNBytes(32769);
                if(content.length!=index.getSize())throw new IOException("Truncated compatibility record");
                for(String line:new String(content,java.nio.charset.StandardCharsets.US_ASCII).stripTrailing().split("\\n")){
                    var columns=line.split("\\t",-1);
                    if(columns.length!=3||!ROLES.contains(columns[0])
                      ||!columns[1].matches("[A-Za-z0-9._$/-]+")||columns[1].startsWith("/")||columns[1].contains("..")
                      ||!columns[2].matches("[0-9a-f]{64}")
                      ||result.computeIfAbsent(columns[0],x->new TreeMap<>()).put(columns[1],columns[2])!=null)
                        throw new IOException("Invalid compatibility record");
                }
            }
        }
        if(!result.keySet().equals(Set.copyOf(ROLES)))throw new IOException("Incomplete compatibility record");
        result.replaceAll((key,value)->Map.copyOf(value));return Map.copyOf(result);
    }
}
