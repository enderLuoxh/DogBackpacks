import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.security.*;
public final class ProductionGeyser159 {
    static final String PREVIEW="org/geysermc/geyser/inventory/recipe/DogBackpackFusionPreview.class";
    static final String INVENTORY="org/geysermc/geyser/translator/inventory/PlayerInventoryTranslator.class";
    static final String SWAP="org/geysermc/geyser/translator/inventory/DogBackpacksCreativeSwap153.class";
    static final Set<String> SCOPE=Set.of(PREVIEW,INVENTORY,SWAP);
    static String sha(Path p)throws Exception{return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));}
    static byte[] bytes(JarFile z,String n)throws Exception{try(var in=z.getInputStream(z.getJarEntry(n))){return in.readAllBytes();}}
    static void require(boolean yes,String why){if(!yes)throw new IllegalArgumentException(why);}
    static Set<String> index(JarFile file){
        Set<String> n=new TreeSet<>();
        for(var e:file.stream().toList()){
            require(n.add(e.getName()),"duplicate entry");
            require(!e.getName().matches("(?i)META-INF/[^/]+\\.(SF|RSA|DSA|EC)"),"signed source needs native signing");
        }
        return n;
    }
    static void write(JarOutputStream out,String name,byte[] bytes)throws Exception{
        var e=new JarEntry(name);e.setTime(0);out.putNextEntry(e);out.write(bytes);out.closeEntry();
    }
    public static void main(String[] a)throws Exception {
        require(a.length==3,"strict-base.jar reviewed-donor.jar new-output.jar");
        Path strict=Path.of(a[0]),local=Path.of(a[1]),target=Path.of(a[2]);
        require(Set.of("6534F1380B8ACFF4821A5A24D388C6DA2894E9D8898537290BE6408B6B83B109",
                       "6790C298F7A2F9332F070CBBADB253518AE17800ED3DEB63D1F3790295B43C8C").contains(sha(strict)),"strict production base");
        require(sha(local).equals("2C48BF6F99CF0991289C84DE1B23E4A879E7D1DC1328E514327A603C6281E4A9"),"verified local source");
        try(var old=new JarFile(strict.toFile());var reviewed=new JarFile(local.toFile())){
            var oldNames=index(old);var localNames=index(reviewed);
            require(localNames.containsAll(SCOPE)&&oldNames.containsAll(Set.of(INVENTORY,PREVIEW))&&!oldNames.contains(SWAP),"scope mismatch");
            for(String game:SCOPE){
                var bytes=bytes(reviewed,game);
                var constants=new String(bytes,java.nio.charset.StandardCharsets.ISO_8859_1);
                require(!constants.contains("ApprovedBedrock155")&&!constants.contains("bedrock-compat155.tsv"),"unexpected approval coupling");
            }
            try(var out=new JarOutputStream(Files.newOutputStream(target,StandardOpenOption.CREATE_NEW))){
                for(var e:old.stream().toList())write(out,e.getName(),bytes(SCOPE.contains(e.getName())?reviewed:old,e.getName()));
                write(out,SWAP,bytes(reviewed,SWAP));
            }
            try(var result=new JarFile(target.toFile())){
                var expected=new TreeSet<>(oldNames);expected.add(SWAP);require(index(result).equals(expected),"extra changes");
                for(String n:expected)require(Arrays.equals(bytes(result,n),bytes(SCOPE.contains(n)?reviewed:old,n)),"entry mismatch "+n);
            }
        }
        System.out.println("PRODUCTION_GEYSER159_FINAL_SHA256="+sha(target));
    }
}
