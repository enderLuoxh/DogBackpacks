import java.lang.reflect.*;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;

/** Class-only fixture: does not fake an A947 JAR, a Geyser session or client receipt. */
public final class SealPaper150PairChecks {
    static int assertions;
    static void check(boolean result,String message){
        if(!result)throw new AssertionError(message); ++assertions;
    }
    static byte[] get(Path root,String key)throws Exception{return Files.readAllBytes(root.resolve(key+".class"));}
    static Class<?> define(String internal,byte[] body){
        class Loader extends ClassLoader {
            Class<?> loadExact() {return defineClass(internal.replace('/','.'),body,0,body.length);}
        }
        return new Loader().loadExact();
    }
    static Map<String,String> pins(Class<?> c,String field)throws Exception{
        var f=c.getDeclaredField(field);f.setAccessible(true);
        Object value=f.get(null);
        Map<String,String> result=new LinkedHashMap<>();
        if(value instanceof String[][] rows) for(var row:rows)result.put(row[0],row[1]);
        else if(value instanceof Map<?,?> map)map.forEach((k,v)->result.put(k.toString(),v.toString()));
        else throw new IllegalStateException("Unexpected pin declaration");
        return result;
    }
    static boolean accepts(Class<?> c, Path source)throws Exception{
        var verify=c.getDeclaredMethod("pin",ClassLoader.class);verify.setAccessible(true);
        try(var loader=new URLClassLoader(new java.net.URL[]{source.toUri().toURL()},null)){
            try{verify.invoke(null,loader);return true;}
            catch(InvocationTargetException ex){
                if(ex.getCause() instanceof java.io.IOException) return false;
                throw ex;
            }
        }
    }
    public static void main(String[] argv)throws Exception{
        Path in=Path.of(argv[0]),base=Path.of(argv[1]),candidate=Path.of(argv[2]);
        String startup=SealPaper150Pair.checkPaper(candidate);
        byte[] fusion=get(in,SealPaper150Pair.FUSION_GUARD),bridge=get(in,SealPaper150Pair.BRIDGE_GUARD);
        var oldFused=define(SealPaper150Pair.FUSION_GUARD,fusion);
        var freshFused=define(SealPaper150Pair.FUSION_GUARD,SealPaper150Pair.change(fusion,SealPaper150Pair.FUSION_GUARD,
                Map.of(SealPaper150Pair.WITNESSES.get(SealPaper150Pair.PLUGIN),startup)));
        check(accepts(oldFused,base)&&!accepts(oldFused,candidate),"old witness refuses changed startup bytes");
        check(accepts(freshFused,candidate)&&!accepts(freshFused,base),"new witness accepts only candidate startup bytes");
        var oldWitnesses=pins(oldFused,"PINS");var newWitnesses=pins(freshFused,"PINS");
        check(oldWitnesses.keySet().equals(newWitnesses.keySet()),"no fusion witness removed");
        for(var key:oldWitnesses.keySet()){
            if(!key.equals(SealPaper150Pair.PLUGIN))check(oldWitnesses.get(key).equals(newWitnesses.get(key)),"unchanged "+key);
        }
        String newPaper=SealPaper150Pair.digest(candidate),fixtureFusionDigest="A7".repeat(32);
        var oldBridge=define(SealPaper150Pair.BRIDGE_GUARD,bridge);
        var freshBridge=define(SealPaper150Pair.BRIDGE_GUARD,SealPaper150Pair.change(bridge,SealPaper150Pair.BRIDGE_GUARD,
                Map.of(SealPaper150Pair.OLD_PAPER,newPaper,SealPaper150Pair.OLD_FUSED,fixtureFusionDigest)));
        var old=pins(oldBridge,"EXACT");var now=pins(freshBridge,"EXACT");
        check(old.keySet().equals(now.keySet()),"no Geyser witness removed");
        check(now.get("paper").equals(newPaper)&&now.get("fusion").equals(fixtureFusionDigest),"only paired candidate digests changed");
        check(now.get("ceExtension").equals(old.get("ceExtension"))&&now.get("ceData").equals(old.get("ceData")),"CraftEngine hashes unchanged");
        var exact=freshBridge.getDeclaredMethod("exactAt",String.class,String.class);exact.setAccessible(true);
        check((boolean)exact.invoke(null,candidate.toAbsolutePath().toString(),now.get("paper")),"Geyser accepts matching candidate hash");
        check(!(boolean)exact.invoke(null,base.toAbsolutePath().toString(),now.get("paper")),"Geyser rejects old Paper with new pin");
        check(!(boolean)exact.invoke(null,candidate.resolveSibling("missing.jar").toAbsolutePath().toString(),now.get("paper")),"missing JAR stays refused");
        System.out.println("PAIR150_CLASS_FIXTURE_OK assertions="+assertions);
    }
}
