package org.geysermc.geyser.session;

import java.nio.file.*;
import java.security.*;
import java.util.*;
import org.geysermc.api.util.BedrockPlatform;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.network.AuthType;

/** Release-only attestation. No remembered person, names, XUID allowlist, or player-visible data writes. */
public final class BedrockRelease149 {
    public static final String FLAG="dogbackpacks.release149.enabled";
    static final String PREFIX="dogbackpacks.release149.";
    static final int PROTOCOL=2259;
    private static final String[][] EXACT={
        {"paper","551C944E68471263CC1F96385E280BB84215882BF347270D51914CEE45C87310"},
        {"ceExtension","A71C63E0465365AB952E9F6710C4D105C69BA80EB67DF3FCC16E8877662E4939"},
        {"ceData","658FF5E82C4ED74758F72C3A063FA10FAB2B790227AC7EE44C8E069C901C1451"},
        {"fusion","632C5F5E61D80E3945650A28421E91BC5BCACFF3442D8B7E9278BFFB73163FBA"}
    };
    record Receipt(long xuid, BedrockPlatform platform, int protocol){}
    private static final Map<GeyserSession,Receipt> RECEIPTS=Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean checked,good;
    static boolean passPins(){
        if(!Boolean.getBoolean(FLAG)||Boolean.getBoolean(WearNative138.HIDE)||Boolean.getBoolean(WearNative138.FUSED_HIDE))return false;
        if(!checked)seal();
        return good;
    }
    private static synchronized void seal(){
        if(checked)return;
        try{
            for(var spec:EXACT)if(!exact(spec[0],spec[1]))return;
            // Hard pins for the coupled physical Common used by real chooser/ACK.
            if(!exactAt(System.getProperty(MergedBedrockPack146.PATH,""),"027D585FCF679B20088F82B3DF7D219722ACB849681E9E9A41F147E3C100245B"))return;
            good=true;
        }catch(Exception|LinkageError no){/* preserve standard Geyser fallback */}
        finally{
            checked=true;
            try{GeyserImpl.getInstance().getLogger().info("DogBackpacks Bedrock release sealed profiles="+(good?"WIN32_2259,GOOGLE_2259":"OFF"));}catch(Exception|LinkageError ignored){}
        }
    }
    static boolean exact(String key,String hash)throws Exception{return exactAt(System.getProperty(PREFIX+key,""),hash);}
    static boolean exactAt(String raw,String hash)throws Exception{
        var f=Path.of(raw);
        if(!f.isAbsolute()||!Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS))return false;
        long size=Files.size(f);if(size<=0||size>24L*1024*1024)return false;
        var sh=MessageDigest.getInstance("SHA-256");long actual=0;
        try(var in=Files.newInputStream(f)){
            byte[] b=new byte[16384];for(int n;(n=in.read(b))>=0;){actual+=n;if(actual>size)return false;sh.update(b,0,n);}
        }
        return actual==size&&MessageDigest.isEqual(HexFormat.of().parseHex(hash),sh.digest());
    }
    static long identity(GeyserSession s){
        if(s==null||s.isClosed()||s.getAuthData()==null)return 0;
        String id=s.getAuthData().xuid();if(id==null||id.length()<12||id.length()>19||id.charAt(0)=='0')return 0;
        long result=0;
        for(int i=0;i<id.length();i++){
            int n=id.charAt(i)-'0';if(n<0||n>9||result>(Long.MAX_VALUE-n)/10L)return 0;
            result=result*10L+n;
        }
        return result;
    }
    public static boolean offer(GeyserSession s){
        if(!Boolean.getBoolean(FLAG)||s==null||s.isClosed()||s.protocolVersion()!=PROTOCOL)return false;
        var os=s.platform();
        return (os==BedrockPlatform.WIN32||os==BedrockPlatform.GOOGLE)&&identity(s)>0&&passPins();
    }
    public static boolean desktop(GeyserSession s){return offer(s)&&s.platform()==BedrockPlatform.WIN32;}
    public static boolean mobile(GeyserSession s){return offer(s)&&s.platform()==BedrockPlatform.GOOGLE;}
    static void revoke(GeyserSession s){RECEIPTS.remove(s);}
    // Called only from the real Common/Pocket completion boundary, after same native offer and exact digest.
    static void complete(GeyserSession s){if(offer(s))RECEIPTS.put(s,new Receipt(identity(s),s.platform(),s.protocolVersion()));}
    public static boolean acked(GeyserSession s){
        if(!offer(s))return false;
        var a=RECEIPTS.get(s);
        return a!=null&&a.xuid()==identity(s)&&a.platform()==s.platform()&&a.protocol()==s.protocolVersion();
    }
    public static boolean usable(GeyserSession s){
        if(!acked(s)||!s.isLoggedIn()||s.getTickEventLoop()==null||!s.getTickEventLoop().inEventLoop()||
           s.remoteServer()==null||s.remoteServer().authType()!=AuthType.FLOODGATE)return false;
        var id=s.javaUuid();return id!=null&&id.getMostSignificantBits()==0&&id.getLeastSignificantBits()==identity(s);
    }
    private BedrockRelease149(){}
}
