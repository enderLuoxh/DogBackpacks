package cn.bigblackdog.backpacks.integration;

import cn.dogserver.warzone.api.WarzoneMode;
import cn.dogserver.warzone.api.WarzonePlatform;
import com.bekvon.bukkit.residence.Residence;
import com.bekvon.bukkit.residence.containers.Flags;
import com.bekvon.bukkit.residence.event.ResidenceAreaAddEvent;
import com.bekvon.bukkit.residence.event.ResidenceAreaDeleteEvent;
import com.bekvon.bukkit.residence.event.ResidenceDeleteEvent;
import com.bekvon.bukkit.residence.event.ResidenceFlagChangeEvent;
import com.bekvon.bukkit.residence.event.ResidenceOwnerChangeEvent;
import com.bekvon.bukkit.residence.event.ResidenceRenameEvent;
import com.bekvon.bukkit.residence.event.ResidenceRentEvent;
import com.bekvon.bukkit.residence.event.ResidenceSizeChangeEvent;
import com.bekvon.bukkit.residence.event.ResidenceSubzoneCreationEvent;
import com.bekvon.bukkit.residence.protection.FlagPermissions;
import com.bekvon.bukkit.residence.protection.ResidenceManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;

/** Optional first pilot. It only authorizes routing a completed native pickup;
 * it must never authorize moving an entity, magnet, wilderness, guests or placement. */
final class OwnedClaimPickupDomain implements CarriedProtectionDomain, Listener, AutoCloseable {
    private final Plugin plugin;
    private final Residence residence;
    private final Plugin warzonePlugin;
    private ResidenceManager seenResidenceManager;
    private WarzonePlatform seenWarzonePlatform;
    private List<WarzoneMode> seenModes = List.of();
    private long generation;
    private volatile boolean unavailable;

    private OwnedClaimPickupDomain(Plugin plugin, Residence residence, Plugin warzonePlugin) {
        this.plugin=plugin;this.residence=residence;this.warzonePlugin=warzonePlugin;
    }

    static OwnedClaimPickupDomain install(Plugin plugin) {
        var server=plugin.getServer();
        var services=server.getServicesManager();
        var pm=server.getPluginManager();
        if(!server.isPrimaryThread() || !services.getRegistrations(CarriedProtectionDomain.class).isEmpty())
            return null;
        if(!(pm.getPlugin("Residence") instanceof Residence res) || !res.isEnabled()
                || !"6.0.4.2".equals(res.getDescription().getVersion()))return null;
        var w=pm.getPlugin("DogWarzone");
        if(w==null||!w.isEnabled()||!"2.2.9".equals(w.getDescription().getVersion()))return null;
        var bridge=new OwnedClaimPickupDomain(plugin,res,w);
        if(bridge.platform()==null || res.getResidenceManager()==null)return null;
        try {
            pm.registerEvents(bridge,plugin);
            services.register(CarriedProtectionDomain.class,bridge,plugin,ServicePriority.Normal);
            return bridge;
        } catch (RuntimeException | LinkageError failure) {
            bridge.close();throw failure;
        }
    }

    private WarzonePlatform platform() {
        var all=plugin.getServer().getServicesManager().getRegistrations(WarzonePlatform.class);
        if(all.size()!=1||!warzonePlugin.isEnabled())return null;
        var entry=all.iterator().next();
        return entry.getPlugin()==warzonePlugin?entry.getProvider():null;
    }

    /** Do not rely on WarzonePlatformImpl aggregate methods alone: they swallow
     * exceptions from a mode. Iterate the real registered modes and treat errors as unknown. */
    static boolean outsideCompetitive(Player actor,World world,WarzonePlatform platform,
                                      Collection<WarzoneMode> modes){
        if(actor==null||world==null||platform==null||modes==null||modes.isEmpty())return false;
        try{
            if(platform.isWarzoneWorld(world)||platform.activeMode(actor).isPresent())return false;
            var saved=platform.playerStates();
            if(saved==null||saved.hasSnapshot(actor)||saved.owner(actor).isPresent())return false;
            var ids=new HashSet<String>();
            for(var mode:modes){
                String id=mode.id();
                if(id==null||id.isBlank()||!ids.add(id)||mode.ownsWorld(world)||mode.isActive(actor))return false;
            }
            return true;
        }catch(RuntimeException|LinkageError unknown){return false;}
    }

    @Override public Domain at(Player actor,Location point){
        try{
            if(unavailable||!Bukkit.isPrimaryThread()||!residence.isEnabled()||actor==null||point==null
                    ||!actor.isOnline()||actor.isDead()||(actor.getGameMode()!=GameMode.SURVIVAL&&actor.getGameMode()!=GameMode.CREATIVE)||actor.hasMetadata("NPC"))
                return null;
            var world=point.getWorld();
            if(world==null||actor.getWorld()!=world||!world.isChunkLoaded(point.getBlockX()>>4,point.getBlockZ()>>4))
                return null;
            var manager=residence.getResidenceManager();
            var platform=platform();
            if(manager==null||platform==null||!Flags.itempickup.isGlobalyEnabled())return null;
            var modes=new ArrayList<>(platform.modes());
            if(!outsideCompetitive(actor,world,platform,modes))return null;
            if(seenResidenceManager!=manager||seenWarzonePlatform!=platform||!sameModeObjects(seenModes,modes)){
                advance();
                seenResidenceManager=manager;seenWarzonePlatform=platform;seenModes=List.copyOf(modes);
            }
            if(unavailable)return null;
            var claim=manager.getByLoc(point);
            if(claim==null||claim.getUniqueId()==null||claim.isServerLand()||claim.isRented()||claim.isSubzoneRented()
                    ||!actor.getUniqueId().equals(claim.getOwnerUUID())||!claim.containsLoc(point))return null;
            // getByLoc returns the nested claim for this position. Refuse ambiguity rather than
            // treating a parent/default or an unregistered subzone as a permission.
            if(claim.getSubzoneByLoc(point)!=null)return null;
            var area=claim.getAreaByLoc(point);
            if(area==null||area.getWorld()!=world||!area.containsLoc(point)
                    ||!claim.getPermissions().playerHas(actor,Flags.itempickup,FlagPermissions.FlagCombo.OnlyTrue))
                return null;
            var low=area.getLowLoc();var high=area.getHighLoc();
            if(low==null||high==null)return null;
            var key=claim.getUniqueId()+":"+actor.getUniqueId()+":"+claim.getCreateTime()+":"
                +low.getBlockX()+","+low.getBlockY()+","+low.getBlockZ()+":"
                +high.getBlockX()+","+high.getBlockY()+","+high.getBlockZ();
            return new Domain(world.getUID(),key,generation,true,false,true);
        }catch(RuntimeException|LinkageError missing){return null;}
    }

    private static boolean sameModeObjects(List<WarzoneMode> a,List<WarzoneMode> b){
        if(a.size()!=b.size())return false;
        for(int i=0;i<a.size();i++)if(a.get(i)!=b.get(i))return false;
        return true;
    }
    private void advance(){
        if(!Bukkit.isPrimaryThread()||generation==Long.MAX_VALUE){unavailable=true;return;}
        generation++;
    }
    @EventHandler(priority=EventPriority.MONITOR) public void flag(ResidenceFlagChangeEvent e){advance();}
    @EventHandler(priority=EventPriority.MONITOR) public void owner(ResidenceOwnerChangeEvent e){advance();}
    @EventHandler(priority=EventPriority.MONITOR) public void add(ResidenceAreaAddEvent e){advance();}
    @EventHandler(priority=EventPriority.MONITOR) public void remove(ResidenceAreaDeleteEvent e){advance();}
    @EventHandler(priority=EventPriority.MONITOR) public void erase(ResidenceDeleteEvent e){advance();}
    @EventHandler(priority=EventPriority.MONITOR) public void rename(ResidenceRenameEvent e){advance();}
    @EventHandler(priority=EventPriority.MONITOR) public void resize(ResidenceSizeChangeEvent e){advance();}
    @EventHandler(priority=EventPriority.MONITOR) public void rent(ResidenceRentEvent e){advance();}
    @EventHandler(priority=EventPriority.MONITOR) public void sub(ResidenceSubzoneCreationEvent e){advance();}
    @Override public void close(){
        unavailable=true;
        HandlerList.unregisterAll(this);
        plugin.getServer().getServicesManager().unregister(CarriedProtectionDomain.class,this);
    }
}

