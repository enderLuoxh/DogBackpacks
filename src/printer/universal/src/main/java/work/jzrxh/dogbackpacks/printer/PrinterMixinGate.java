package work.jzrxh.dogbackpacks.printer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Never loads third-party classes to choose a route. Only one proven printer adapter is supplied to Mixin. */
public final class PrinterMixinGate implements IMixinConfigPlugin {
    private static final String PACKAGE = "work.jzrxh.dogbackpacks.printer.mixin.";
    private static final String PRINTER = "me/aleksilassila/litematica/printer/";
    private static final String LEGACY_PROBE = PRINTER + "guides/Guide.class";
    private static final String[] TARGETS = {
        LEGACY_PROBE, PRINTER + "handler/handlers/Print.class",
        PRINTER + "handler/handlers/PrintHandler.class",
        PRINTER + "handler/handlers/print/PrintPlacementExecutor.class"
    };
    private static final Set<String> KNOWN_IDS = Set.of("litematica_printer","litematica-printer");
    interface Installed {
        String id();
        String version();
        boolean owns(String resource);
        String digest(String resource);
    }
    record Route(String game,String id,String version,String mixin,String target,String targetHash,String helper,String helperHash) {
        String dottedTarget(){return target.substring(0,target.length()-6).replace('/','.');}
    }
    private static volatile Route selected;
    static boolean enabled(){return selected!=null;}

    static List<Route> routes(InputStream stream) throws IOException {
        if(stream==null)throw new IOException("Missing printer route manifest");
        var result=new ArrayList<Route>();
        try(var in=new BufferedReader(new InputStreamReader(stream,StandardCharsets.US_ASCII))){
            String s;
            while((s=in.readLine())!=null){
                var f=s.split("\t",-1);
                if(f.length!=8||!KNOWN_IDS.contains(f[1])||!f[5].matches("[A-F0-9]{64}")
                       ||!f[6].equals("-")&&!f[7].matches("[A-F0-9]{64}"))throw new IOException("Invalid printer route manifest");
                result.add(new Route(f[0],f[1],f[2],f[3],f[4],f[5],f[6],f[7]));
            }
        }
        return List.copyOf(result);
    }

    static Route choose(String game,List<Installed> modules,List<Route> routes){
        var providers=new ArrayList<Installed>();
        for(var mod:modules){
            boolean provider=KNOWN_IDS.contains(mod.id());
            if(!provider)for(String target:TARGETS)if(mod.owns(target)){provider=true;break;}
            if(provider)providers.add(mod);
        }
        if(providers.size()!=1)return null;
        var only=providers.getFirst();
        Route chosen=null;
        for(var row:routes){
            if(!row.game.equals(game)||!row.id.equals(only.id())||!row.version.equals(only.version()))continue;
            if(!row.targetHash.equals(only.digest(row.target)))continue;
            if(!row.helper.equals("-")&&!row.helperHash.equals(only.digest(row.helper)))continue;
            if(chosen!=null&&(!chosen.mixin.equals(row.mixin)||!chosen.target.equals(row.target)))return null;
            chosen=row;
        }
        if(chosen!=null&&!chosen.helper.equals("-"))
            for(var mod:modules)if(mod!=only&&mod.owns(chosen.helper))return null;
        return chosen;
    }

    private record Actual(ModContainer container) implements Installed {
        public String id(){return container.getMetadata().getId();}
        public String version(){return container.getMetadata().getVersion().getFriendlyString();}
        public boolean owns(String resource){return container.findPath(resource).isPresent();}
        public String digest(String resource){
            try{
                var path=container.findPath(resource);
                if(path.isEmpty()||Files.size(path.get())>1_000_000)return null;
                return hash(Files.readAllBytes(path.get()));
            }catch(IOException|RuntimeException unavailable){return null;}
        }
    }
    static String hash(byte[] data){
        try{return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(data));}
        catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    @Override public void onLoad(String mixinPackage){
        selected=null;
        try{
            var loader=FabricLoader.getInstance();
            if(!"CLIENT".equals(loader.getEnvironmentType().name()))return;
            var game=loader.getModContainer("minecraft").map(c->c.getMetadata().getVersion().getFriendlyString()).orElse("");
            var modules=new ArrayList<Installed>();
            for(var mod:loader.getAllMods())modules.add(new Actual(mod));
            selected=choose(game,modules,routes(PrinterMixinGate.class.getResourceAsStream("/dogbackpacks_printer_routes.tsv")));
        }catch(IOException|RuntimeException|LinkageError unavailable){
            System.getLogger("DogBackpacks").log(System.Logger.Level.WARNING,"Printer compatibility inactive; route verification unavailable");
        }
        System.getLogger("DogBackpacks").log(System.Logger.Level.INFO,
            selected==null?"Printer compatibility inactive (no exact, unique supported printer)":"Printer compatibility route "+selected.mixin+" for "+selected.game);
    }
    @Override public List<String> getMixins(){var r=selected;return r==null?List.of():List.of(r.mixin);}
    @Override public boolean shouldApplyMixin(String targetClassName,String mixinClassName){
        var r=selected;return r!=null&&(PACKAGE+r.mixin).equals(mixinClassName)&&r.dottedTarget().equals(targetClassName);
    }
    @Override public String getRefMapperConfig(){return null;}
    @Override public void acceptTargets(Set<String> mine,Set<String> others){}
    @Override public void preApply(String target,ClassNode node,String mixin,IMixinInfo info){}
    @Override public void postApply(String target,ClassNode node,String mixin,IMixinInfo info){}
}
