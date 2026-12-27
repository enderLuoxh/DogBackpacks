package cn.bigblackdog.backpacks.client;

import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

public final class ClientVersion {
    private static final Set<String> PRINTER_GAMES=Set.of("26.1","26.1.1","26.1.2","26.2","26.3","26.4","26.4.1");
    private ClientVersion() {}
    public static String game(){
        return FabricLoader.getInstance().getModContainer("minecraft")
            .map(c->c.getMetadata().getVersion().getFriendlyString()).orElse("");
    }
    static boolean printerGame(String game,int javaVersion,boolean network,boolean loaderCompatible){
        return javaVersion>=25&&network&&loaderCompatible&&PRINTER_GAMES.contains(game);
    }
    public static boolean printerRuntime(){
        try {
            var f=FabricLoader.getInstance();
            var v=f.getModContainer("fabricloader").orElseThrow().getMetadata().getVersion();
            return printerGame(game(),Runtime.version().feature(),f.isModLoaded("fabric-networking-api-v1"),VersionPredicate.parse(">=0.20.1").test(v));
        }catch(RuntimeException|LinkageError|net.fabricmc.loader.api.VersionParsingException bad){
            return false;
        }
    }
}
