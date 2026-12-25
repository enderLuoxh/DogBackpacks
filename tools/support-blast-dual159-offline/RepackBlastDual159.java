import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;

final class RepackBlastDual159 {
    static final String HOST="cn/bigblackdog/backpacks/integration/SupportBlast157";
    static final String EXPECTED="8a6d07453780dce8578d5e510733db55e83f6ce86effd5c9a5e1bf19a76686ff";
    static String sha(byte[] b)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
    public static void main(String[] args)throws Exception {
        if(args.length!=3)throw new IllegalArgumentException("exact-8A6D-input.jar compiled-classes output.jar");
        Path input=Path.of(args[0]), classes=Path.of(args[1]), output=Path.of(args[2]);
        if(!sha(Files.readAllBytes(input)).equals(EXPECTED))throw new IllegalArgumentException("not the pinned input");
        Set<String> targets=Set.of(HOST+".class",HOST+"$Key.class",HOST+"$View.class");
        try(var zip=new JarFile(args[0]);var out=new JarOutputStream(Files.newOutputStream(output,StandardOpenOption.CREATE_NEW))){
            var seen=new HashSet<String>();
            for(var e:zip.stream().toList()){
                var name=e.getName();var row=new JarEntry(name);row.setTime(0);out.putNextEntry(row);
                if(targets.contains(name)){out.write(Files.readAllBytes(classes.resolve(name)));seen.add(name);}
                else if(!e.isDirectory())try(var data=zip.getInputStream(e)){data.transferTo(out);}
                out.closeEntry();
            }
            if(!seen.equals(targets))throw new IllegalStateException("missing exact prior helper class");
        }
        System.out.println("BLAST_DUAL159_OFFLINE_SHA256="+sha(Files.readAllBytes(output)));
    }
}
