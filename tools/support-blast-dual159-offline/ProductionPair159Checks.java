import java.lang.reflect.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
public class ProductionPair159Checks {
    static final String BRIDGE="org.geysermc.geyser.session.BedrockRelease149";
    static final String FUSION="cn.bigblackdog.backpacks.proof.PaperFused141";
    static int n;
    static void check(boolean ok){if(!ok)throw new AssertionError("check "+n);n++;}
    static Class<?> loadGuard(Path p,String name)throws Exception{
        byte[] clazz;
        try(var f=new JarFile(p.toFile());var in=f.getInputStream(f.getJarEntry(name.replace('.','/')+".class"))){
            clazz=in.readAllBytes();
        }
        class Loader extends ClassLoader { Class<?> define(){return defineClass(name,clazz,0,clazz.length);} }
        return new Loader().define();
    }
    static Map<String,String> pins(Class<?> c)throws Exception {
        var f=c.getDeclaredField("EXACT");f.setAccessible(true);
        var m=new TreeMap<String,String>();
        for(var row:(String[][])f.get(null))m.put(row[0],row[1]);
        return m;
    }
    static boolean exact(Class<?> c,Path p,String hash)throws Exception{
        var m=c.getDeclaredMethod("exactAt",String.class,String.class);m.setAccessible(true);
        return (boolean)m.invoke(null,p.toAbsolutePath().toString(),hash);
    }
    static boolean witness(Class<?> c,Path p)throws Exception{
        var m=c.getDeclaredMethod("pin",ClassLoader.class);m.setAccessible(true);
        try(var cl=new URLClassLoader(new URL[]{p.toUri().toURL()},null)){
            try{m.invoke(null,cl);return true;}
            catch(InvocationTargetException fail){if(fail.getCause() instanceof java.io.IOException)return false;throw fail;}
        }
    }
    public static void main(String[] a)throws Exception {
        var paper0=Path.of(a[0]);var paper1=Path.of(a[1]);
        var geyser0=loadGuard(Path.of(a[2]),BRIDGE);var geyser1=loadGuard(Path.of(a[3]),BRIDGE);
        var f0=Path.of(a[4]);var f1=Path.of(a[5]);
        var p0=pins(geyser0);var p1=pins(geyser1);
        check(p0.keySet().equals(p1.keySet()));
        check(exact(geyser0,paper0,p0.get("paper"))&&!exact(geyser0,paper1,p0.get("paper")));
        check(exact(geyser1,paper1,p1.get("paper"))&&!exact(geyser1,paper0,p1.get("paper")));
        check(exact(geyser0,f0,p0.get("fusion"))&&!exact(geyser0,f1,p0.get("fusion")));
        check(exact(geyser1,f1,p1.get("fusion"))&&!exact(geyser1,f0,p1.get("fusion")));
        for(String s:p0.keySet())if(!s.equals("paper")&&!s.equals("fusion"))check(p0.get(s).equals(p1.get(s)));
        check(exact(geyser1,Path.of(a[6]),p1.get("ceExtension")));
        check(exact(geyser1,Path.of(a[7]),p1.get("ceData")));
        check(exact(geyser1,Path.of(a[8]),"027D585FCF679B20088F82B3DF7D219722ACB849681E9E9A41F147E3C100245B"));
        var old=loadGuard(f0,FUSION);var fresh=loadGuard(f1,FUSION);
        check(witness(old,paper0)&&!witness(old,paper1));
        check(witness(fresh,paper1)&&!witness(fresh,paper0));
        System.out.println("PRODUCTION_V159_EXACT_PAIR_GUARDS="+n);
    }
}
