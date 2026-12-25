import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Rewrites three witnessed invocations only; never installs the result. */
final class PatchWarzoneTravel implements Opcodes {
    private static final String SOURCE_SHA="4f9e8d1aadee7834570aea0b6cd1405d4bccf8cc854f0caa2ace780f3d0c746c";
    private static final String PLATFORM="cn/dogserver/warzone/platform/WarzonePlatformImpl";
    private static final String RAID="cn/dogserver/warzone/extract/RaidManager";
    private static final String HELPER="cn/dogserver/warzone/compat/BackpackTravel";
    private static final String PLAYER="org/bukkit/entity/Player";
    private static final String LOCATION="Lorg/bukkit/Location;";
    private static final String CAUSE="Lorg/bukkit/event/player/PlayerTeleportEvent$TeleportCause;";
    private static final String ASYNC="("+LOCATION+")Ljava/util/concurrent/CompletableFuture;";
    private static final String SYNC="("+LOCATION+CAUSE+")Z";
    private static final Map<String,Map<String,String>> SITES=Map.of(
        PLATFORM,Map.of("teleportToLobby(L"+PLAYER+";)V",ASYNC,"returnHome(L"+PLAYER+";)V",ASYNC),
        RAID,Map.of("teleport(L"+PLAYER+";"+LOCATION+")V",SYNC));

    public static void main(String[] args) throws Exception {
        if(args.length==3&&args[0].equals("--verify")){
            verify(Path.of(args[1]),Path.of(args[2]));return;
        }
        if(args.length!=3)throw new IllegalArgumentException("exact-DogWarzone.jar compiled-class-directory output.jar");
        Path base=Path.of(args[0]), classes=Path.of(args[1]), output=Path.of(args[2]);
        if(!SOURCE_SHA.equals(sha(base)))throw new IllegalArgumentException("Wrong DogWarzone baseline");
        var helperDir=classes.resolve(HELPER.substring(0,HELPER.lastIndexOf('/')));
        var extras=new TreeMap<String,byte[]>();
        try(var files=Files.list(helperDir)){
            for(var f:files.filter(p->p.getFileName().toString().matches("BackpackTravel(?:\\$.*)?\\.class")).toList())
                extras.put(classes.relativize(f).toString().replace(java.io.File.separatorChar,'/'),Files.readAllBytes(f));
        }
        if(!extras.containsKey(HELPER+".class")||extras.size()<6)throw new IllegalStateException("Missing compiled helper");
        try(var input=new JarFile(base.toFile());var out=new JarOutputStream(Files.newOutputStream(output,StandardOpenOption.CREATE_NEW))){
            for(var old:input.stream().toList()){
                String key=old.getName();String upper=key.toUpperCase(Locale.ROOT);
                if(upper.matches("META-INF/.*\\.(SF|RSA|DSA|EC)"))throw new IllegalStateException("Unexpected signature");
                if(extras.containsKey(key))throw new IllegalStateException("Backpack travel namespace already in use");
                byte[] bytes;
                try(var data=input.getInputStream(old)){bytes=data.readAllBytes();}
                if(key.endsWith(".class")&&SITES.containsKey(key.substring(0,key.length()-6)))
                    bytes=transplant(bytes,key.substring(0,key.length()-6));
                entry(out,key,bytes);
            }
            for(var x:extras.entrySet())entry(out,x.getKey(),x.getValue());
        }
        verify(base,output);
    }

    private static void entry(JarOutputStream out,String name,byte[] bytes)throws Exception {
        var e=new JarEntry(name);e.setTime(0);out.putNextEntry(e);out.write(bytes);out.closeEntry();
    }

    private static byte[] transplant(byte[] bytes,String owner) {
        var node=new ClassNode();new ClassReader(bytes).accept(node,0);
        if(!node.name.equals(owner))throw new IllegalStateException("Unexpected class "+node.name);
        Map<String,String> routes=SITES.get(owner);
        int changed=0;
        for(var m:node.methods){
            var expected=routes.get(m.name+m.desc);
            if(expected==null)continue;
            String name=expected.equals(ASYNC)?"teleportAsync":"teleport";
            var matches=Arrays.stream(m.instructions.toArray()).filter(i->i instanceof MethodInsnNode call
                &&call.getOpcode()==INVOKEINTERFACE&&call.itf&&call.owner.equals(PLAYER)
                &&call.name.equals(name)&&call.desc.equals(expected)).toList();
            if(matches.size()!=1)throw new IllegalStateException("Unexpected call count in "+m.name);
            var old=(MethodInsnNode)matches.getFirst();
            m.instructions.set(old,new MethodInsnNode(INVOKESTATIC,HELPER,name,"(L"+PLAYER+";"+old.desc.substring(1),false));
            changed++;
        }
        if(changed!=routes.size())throw new IllegalStateException("Missing witnessed methods");
        var out=new ClassWriter(0);node.accept(out);return out.toByteArray();
    }

    private static String sha(Path path)throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }

    private static void verify(Path base,Path output)throws Exception {
        if(!SOURCE_SHA.equals(sha(base)))throw new IllegalArgumentException("Wrong DogWarzone baseline");
        int preserved=0,changed=0,added=0;
        try(var before=new JarFile(base.toFile());var after=new JarFile(output.toFile())){
            for(var e:before.stream().toList()){
                var fresh=after.getJarEntry(e.getName());
                if(fresh==null)throw new IllegalStateException("Missing entry "+e.getName());
                byte[] old,newer;
                try(var i=before.getInputStream(e);var j=after.getInputStream(fresh)){old=i.readAllBytes();newer=j.readAllBytes();}
                String key=e.getName();
                if(key.endsWith(".class")&&SITES.containsKey(key.substring(0,key.length()-6))){
                    var patched=transplant(old,key.substring(0,key.length()-6));
                    if(!Arrays.equals(patched,newer))throw new IllegalStateException("Unexpected transformed bytes "+key);
                    changed++;
                }else{
                    if(!Arrays.equals(old,newer))throw new IllegalStateException("Unrelated entry modified "+key);
                    preserved++;
                }
            }
            for(var e:after.stream().toList())if(before.getJarEntry(e.getName())==null){
                if(!e.getName().matches(HELPER+"(?:\\$.*)?\\.class"))throw new IllegalStateException("Unexpected new file "+e.getName());
                added++;
            }
        }
        if(changed!=2||added<6)throw new IllegalStateException("Patch size differs");
        System.out.println("WARZONE_TRAVEL_PATCH changes="+changed+" exactSites=3 unchanged="+preserved+" helpers="+added+" sha256="+sha(output));
    }
}
