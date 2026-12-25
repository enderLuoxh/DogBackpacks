import java.io.IOException;
import java.lang.reflect.*;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.*;

/** Actual bytecode pins in the paired runtime; no Bukkit, Geyser listener, or Minecraft server. */
public final class CreativeSwap153PairChecks {
    static int n;
    static void ck(boolean ok,String detail){if(!ok)throw new AssertionError(detail);n++;}
    static Field declared(Class<?> c,String name)throws Exception{var f=c.getDeclaredField(name);f.setAccessible(true);return f;}
    static Method method(Class<?> c,String name,Class<?>... args)throws Exception{var m=c.getDeclaredMethod(name,args);m.setAccessible(true);return m;}
    static void pinProperty(String property,Path p){System.setProperty(property,p.toAbsolutePath().normalize().toString());}
    static boolean gate(Class<?> bridge)throws Exception{
        // Only reset the offline fixture process's cached result between separate artifact cases.
        declared(bridge,"checked").setBoolean(null,false);
        declared(bridge,"good").setBoolean(null,false);
        return (boolean)method(bridge,"passPins").invoke(null);
    }
    static boolean fusion(Class<?> fused,Path paper)throws Exception{
        var pin=method(fused,"pin",ClassLoader.class);
        try(var source=new URLClassLoader(new java.net.URL[]{paper.toUri().toURL()},null)){
            try{pin.invoke(null,source);return true;}
            catch(InvocationTargetException e){if(e.getCause() instanceof IOException)return false;throw e;}
        }
    }
    public static void main(String[] argv)throws Exception{
        if(argv.length!=7)throw new IllegalArgumentException("paper fusion ceExtension ceData common oldPaper oldFusion");
        var paper=Path.of(argv[0]);var fusedJar=Path.of(argv[1]);var oldPaper=Path.of(argv[5]);var oldFusion=Path.of(argv[6]);
        var loader=CreativeSwap153PairChecks.class.getClassLoader();
        var bridge=Class.forName("org.geysermc.geyser.session.BedrockRelease149",true,loader);
        var fused=Class.forName("cn.bigblackdog.backpacks.proof.PaperFused141",true,loader);
        ck(Path.of(fused.getProtectionDomain().getCodeSource().getLocation().toURI()).equals(fusedJar.toAbsolutePath()),"actual supplied F7BA extension is loaded");
        var pins=(String[][])declared(bridge,"EXACT").get(null);
        var expected=Map.of("paper","F04A0C556B17B7BE84889870590EDD700D1B8DE1432EE4BB665F226BCE8438DD",
                "fusion","F7BA139C1A0977D27070A377CD498DA08D1CE3221D68F5C425256A88759CFDE9",
                "ceExtension","A71C63E0465365AB952E9F6710C4D105C69BA80EB67DF3FCC16E8877662E4939",
                "ceData","658FF5E82C4ED74758F72C3A063FA10FAB2B790227AC7EE44C8E069C901C1451");
        ck(pins.length==expected.size(),"all exact byte witnesses present");
        for(var row:pins)ck(Objects.equals(row[1],expected.get(row[0])),"unchanged pin "+row[0]);
        var merged=Class.forName("org.geysermc.geyser.session.MergedBedrockPack146",true,loader);
        String common=(String)declared(merged,"PATH").get(null);
        String flag="dogbackpacks.release149.enabled",prefix="dogbackpacks.release149.";
        pinProperty(prefix+"paper",paper);pinProperty(prefix+"fusion",fusedJar);
        pinProperty(prefix+"ceExtension",Path.of(argv[2]));pinProperty(prefix+"ceData",Path.of(argv[3]));pinProperty(common,Path.of(argv[4]));
        System.clearProperty(flag);ck(!gate(bridge),"default remains off");
        System.setProperty(flag,"true");ck(gate(bridge),"actual coupled physical artifacts accepted");
        pinProperty(prefix+"paper",oldPaper);ck(!gate(bridge),"mismatched old Paper denied");pinProperty(prefix+"paper",paper);
        pinProperty(prefix+"fusion",oldFusion);ck(!gate(bridge),"mismatched old Fusion denied");pinProperty(prefix+"fusion",fusedJar);
        pinProperty(common,oldFusion);ck(!gate(bridge),"incorrect Common denied");pinProperty(common,Path.of(argv[4]));
        ck(gate(bridge),"restore exact pair");
        ck(fusion(fused,paper),"actual F7BA Paper witness accepts F04A archive");
        ck(!fusion(fused,oldPaper),"actual F7BA Paper witness denies old startup bytes");
        System.out.println("CREATIVE_SWAP153_EXACT_PAIR_PINS_PASS assertions="+n+" offline_manifest_gate_only=true");
    }
}
