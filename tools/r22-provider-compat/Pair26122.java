package cn.bigblackdog.backpacks.integration;
import java.lang.reflect.Modifier;
import org.bukkit.plugin.Plugin;
import org.bukkit.entity.Player;
import org.bukkit.block.Block;
import java.util.Collection;
import java.util.Optional;
import java.nio.file.Path;
import cn.bigblackdog.backpacks.release.Release;

// Reject changed/missing callable contracts. Actual permissions and service checks remain at their call sites.
final class Pair26122 {
    private static Class<?> type(String name) throws ReflectiveOperationException {
        return Class.forName(name,false,Pair26122.class.getClassLoader());
    }
    private static boolean method(Class<?> owner, String name, boolean isStatic, Class<?> result, Class<?>... params) throws ReflectiveOperationException {
        var m=owner.getMethod(name,params);
        return Modifier.isStatic(m.getModifiers())==isStatic && m.getReturnType()==result;
    }
    static boolean inventory(Plugin plugin) {
        try {
            if (!plugin.isEnabled()) return false;
            for(String name:new String[]{"ReadOnlyShareHandlingEvent","WorldChangeShareHandlingEvent","GameModeChangeShareHandlingEvent"}) {
                Class<?> e=type("org.mvplugins.multiverse.inventories.event."+name);
                if(!org.bukkit.event.Event.class.isAssignableFrom(e)||!method(e,"getPlayer",false,Player.class))return false;
            }
            return true;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError absent){return false;}
    }
    static boolean ownedClass(Class<?> type,Plugin owner) {
        try {
            return owner!=null && owner.isEnabled() && org.bukkit.plugin.java.JavaPlugin.getProvidingPlugin(type)==owner;
        }catch(RuntimeException|LinkageError absent){return false;}
    }
    static boolean territory(Plugin plugin) {
        try {
            if(!plugin.isEnabled())return false;
            var r=type("com.bekvon.bukkit.residence.listeners.ResidenceBlockListener");
            var f=type("com.bekvon.bukkit.residence.containers.Flags");
            var p=type("com.bekvon.bukkit.residence.protection.FlagPermissions");
            return ownedClass(r,plugin) && ownedClass(f,plugin) && ownedClass(p,plugin)
                && method(r,"canPlaceBlock",true,boolean.class,Player.class,Block.class,boolean.class)
                &&method(r,"canBreakBlock",true,boolean.class,Player.class,Block.class,boolean.class)
                &&method(p,"shouldDenyAndNotify",true,boolean.class,Player.class,Block.class,f,f,boolean.class);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError absent){return false;}
    }
    static boolean warzone(Plugin plugin) {
        try {
            if(!plugin.isEnabled())return false;
            String api="cn.dogserver.warzone.api.";
            var w=type(api+"WarzonePlatform");var m=type(api+"WarzoneMode");var states=type(api+"PlayerStateService");
            return method(w,"isWarzoneWorld",false,boolean.class,org.bukkit.World.class)
                &&method(w,"activeMode",false,Optional.class,Player.class)
                &&method(w,"modes",false,Collection.class)
                &&method(w,"playerStates",false,states)
                &&method(m,"id",false,String.class)
                &&method(m,"ownsWorld",false,boolean.class,org.bukkit.World.class)
                &&method(m,"isActive",false,boolean.class,Player.class)
                &&method(states,"hasSnapshot",false,boolean.class,Player.class)
                &&method(states,"owner",false,Optional.class,Player.class);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError absent){return false;}
    }
    static boolean engine(Plugin plugin) {
        try {
            if(!plugin.isEnabled())return false;
            var key=type("net.momirealms.craftengine.core.util.Key");
            var def=type("net.momirealms.craftengine.core.block.BlockDefinition");
            return method(key,"of",true,key,String.class)
                &&method(type("net.momirealms.craftengine.bukkit.api.CraftEngineBlocks"),"byId",true,def,key)
                &&method(def,"defaultState",false,type("net.momirealms.craftengine.core.block.ImmutableBlockState"));
        }catch(ReflectiveOperationException|RuntimeException|LinkageError absent){return false;}
    }
    static boolean signedPack(Path file,boolean bedrock) throws Exception {
        var release=Release.read();
        return Release.matches(file,bedrock?release.cedata():release.javaPack());
    }
    static boolean essentials(Plugin plugin) {
        // Guard.attach independently verifies the owning PluginCommand and executor.
        return plugin.isEnabled() && "Essentials".equals(plugin.getName());
    }
}
