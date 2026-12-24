package org.geysermc.geyser.session;

import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.geysermc.api.util.BedrockPlatform;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.pack.*;

public final class MobileWear148 {
    static final String FUSED_ASSET="dogbackpacks.release149.fusedAsset";
    static boolean match(GeyserSession s){return Boolean.getBoolean(WearNative138.FLAG)&&BedrockRelease149.mobile(s);}
    public static boolean ordinaryScope(GeyserSession s){return Boolean.getBoolean(WearNative138.FLAG)&&BedrockRelease149.offer(s);}
    public static boolean r8AssetOffer(boolean enabled,String obsolete,GeyserConnection c){
        return enabled&&c instanceof GeyserSession s&&BedrockRelease149.offer(s);
    }
    static boolean source(String flag,String leaf,UUID id)throws Exception{
        var path=Path.of(System.getProperty(flag,""));
        if(!path.isAbsolute()||!leaf.equals(path.getFileName().toString())||
           !Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)>262144) return false;
        var pack=ResourcePack.create(PackCodec.path(path));var v=pack.manifest().header().version();
        return id.equals(pack.uuid())&&v.major()==1&&v.minor()==0&&v.patch()==0&&
               MessageDigest.isEqual(MergedBedrockPack146.INPUTS.get(id),pack.codec().sha256());
    }
    static boolean supplemental(){
        // These two physically baked resources are verified from explicit local paths,
        // but are never fabricated as old mobile completion or used to arm their writers.
        try{return source("dogbackpacks.ground140.pack","dbp-ground140-overlay.mcpack",MergedBedrockPack146.GROUND)&&
            source(FUSED_ASSET,"dbp-native-fused-r13.mcpack",MergedBedrockPack146.FUSED);}
        catch(Exception|LinkageError denied){return false;}
    }
    private MobileWear148(){}
}
