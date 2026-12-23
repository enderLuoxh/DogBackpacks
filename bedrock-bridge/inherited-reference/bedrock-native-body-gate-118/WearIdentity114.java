package org.geysermc.geyser.session;
import java.util.*;
import org.cloudburstmc.math.vector.Vector3f;

/** Narrow bootstrap surface: only JDK UUID/long across plugin classloaders. No credential, entity or session retention. */
public final class WearIdentity114 {
    private WearIdentity114(){}
    private static final int LIMIT=64;
    static final String FLAG="dogbackpacks.wear114.identity";
    record Identity(UUID owner,UUID carrier,UUID world,long epoch){}
    private static final Map<UUID,Identity> owners=new HashMap<>(),carriers=new HashMap<>();
    private static long serial;
    private static final Set<Identity> eligible=new HashSet<>();
    private static final Map<Identity,Vector3f> seats=new HashMap<>();
    public static synchronized long mark(UUID owner,UUID carrier,UUID world){
        if(!Boolean.getBoolean(FLAG)||owner==null||carrier==null||world==null||owner.equals(carrier)||
           owners.containsKey(owner)||carriers.containsKey(carrier)||carriers.size()>=LIMIT||serial==Long.MAX_VALUE)return 0;
        var m=new Identity(owner,carrier,world,++serial);
        owners.put(owner,m);carriers.put(carrier,m);
        return m.epoch;
    }
    public static synchronized void unmark(UUID owner,UUID carrier,long epoch){
        var m=carriers.get(carrier);
        if(m==null||m.epoch!=epoch||!m.owner.equals(owner))return;
        carriers.remove(carrier);owners.remove(owner,m);seats.remove(m);eligible.remove(m);
    }
    static synchronized Identity exact(UUID owner,UUID carrier,UUID world){
        if(!Boolean.getBoolean(FLAG))return null;
        var m=carriers.get(carrier);
        return m!=null&&m.owner.equals(owner)&&m.world.equals(world)&&owners.get(owner)==m?m:null;
    }
    public static synchronized void publish(UUID owner,UUID carrier,long epoch,float x,float y,float z){
        var m=claim(owner,carrier);
        if(m==null||m.epoch!=epoch||!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(z)||
           Math.abs(x)>4||Math.abs(y)>5||Math.abs(z)>4)return;
        seats.put(m,Vector3f.from(x,y,z));
    }
    static synchronized Identity claim(UUID owner,UUID carrier){
        if(!Boolean.getBoolean(FLAG)||owner==null||carrier==null)return null;
        var m=carriers.get(carrier);
        return m!=null&&m.owner.equals(owner)&&owners.get(owner)==m?m:null;
    }
    static synchronized Vector3f seat(Identity m){return seats.get(m);}
    public static synchronized boolean qualify(UUID owner,UUID carrier,long epoch){
        var m=claim(owner,carrier);
        return m!=null&&m.epoch==epoch&&(eligible.contains(m)||eligible.add(m));
    }
    static synchronized boolean scopedEligible(Identity i){return eligible.contains(i)&&i.equals(claim(i.owner,i.carrier));}
}



