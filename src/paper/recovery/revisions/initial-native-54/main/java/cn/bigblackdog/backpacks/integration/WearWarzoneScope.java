package cn.bigblackdog.backpacks.integration;

import cn.dogserver.warzone.api.WarzoneMode;
import cn.dogserver.warzone.api.WarzonePlatform;
import java.util.*;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Read-only arena-state proof, never writes a Warzone snapshot or grants an ability. */
final class WearWarzoneScope {
    private WearWarzoneScope(){}
    private record Proof(UUID world,Object service,Object snapshots,List<?> modes) {
        @Override public boolean equals(Object other){
            if(!(other instanceof Proof p)||p.service!=service||p.snapshots!=snapshots
                    ||!p.world.equals(world)||p.modes.size()!=modes.size())return false;
            for(Object mode:modes)if(p.modes.stream().noneMatch(it->it==mode))return false;
            return true;
        }
        @Override public int hashCode(){return 31*world.hashCode()+System.identityHashCode(service);}
    }

    static Object prove(Plugin plugin,Player viewer,boolean includeDurableSnapshot){
        var server=plugin.getServer();
        var warzone=server.getPluginManager().getPlugin("DogWarzone");
        if(warzone==null||!warzone.isEnabled()||!"2.2.9".equals(warzone.getDescription().getVersion()))return null;
        var registrations=server.getServicesManager().getRegistrations(WarzonePlatform.class);
        if(registrations.size()!=1)return null;
        var only=registrations.iterator().next();
        if(only.getPlugin()!=warzone||only.getProvider()==null)return null;
        var authority=only.getProvider();
        World world=viewer.getWorld();
        var modes=List.copyOf(authority.modes());
        var snapshots=authority.playerStates();
        if(!outside(viewer,world,authority,modes,snapshots,includeDurableSnapshot))return null;
        return new Proof(world.getUID(),authority,snapshots,modes);
    }

    static boolean outside(Player viewer,World world,WarzonePlatform platform,List<WarzoneMode> modes,
                           cn.dogserver.warzone.api.PlayerStateService saved,boolean includeDurableSnapshot){
        if(viewer==null||world==null||platform==null||saved==null||modes.isEmpty())return false;
        if(platform.isWarzoneWorld(world)||platform.activeMode(viewer).isPresent())return false;
        // Pinned 2.2.9 hasSnapshot checks the authoritative file; owner would query the same
        // file again and can parse YAML. Do not touch durable state on a normal visual pulse.
        if(includeDurableSnapshot&&saved.hasSnapshot(viewer))return false;
        var ids=new HashSet<String>();
        for(var mode:modes){
            String id=mode.id();
            // Aggregate platform queries can conceal an exception from one mode.
            if(id==null||id.isBlank()||!ids.add(id)||mode.ownsWorld(world)||mode.isActive(viewer))return false;
        }
        return true;
    }
}
