package cn.bigblackdog.backpacks.integration;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import sun.misc.Unsafe;

public final class EarlyDefaultChecks {
    private static final String OLD="dogbackpacks.rangeEarly124";
    static void put(Object at,String name,Object value)throws Exception{
        Field f=at.getClass().getDeclaredField(name);f.setAccessible(true);f.set(at,value);
    }
    public static void main(String[] argv)throws Exception{
        if(Bukkit.getServer()!=null)throw new AssertionError("offline fixture must not start a server");
        boolean always=Boolean.parseBoolean(argv[0]);
        var output=System.out;
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var registries=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)
            .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,registries));
        var eng=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->false,(a,b)->false);
        var marker=Unsafe.class.getDeclaredField("theUnsafe");marker.setAccessible(true);
        var u=(Unsafe)marker.get(null);
        // Construct only runtime-private test seams. No world, scheduler, plugin creation, disk state, or service.
        var events=(OriginalGroundEvents56)u.allocateInstance(OriginalGroundEvents56.class);
        var host=(Plugin)Proxy.newProxyInstance(EarlyDefaultChecks.class.getClassLoader(),new Class<?>[]{Plugin.class},
             (p,m,a)->{throw new AssertionError("unexpected plugin action "+m.getName());});
        put(events,"engine",eng);put(events,"host",host);
        Field active=GroundRadius62Native.class.getDeclaredField("earlyEnabled");active.setAccessible(true);
        Field batch=GroundRadius62Native.class.getDeclaredField("batch");batch.setAccessible(true);

        for(int i=0;i<3;i++){
            if(i==0)System.clearProperty(OLD);else System.setProperty(OLD,i==1?"true":"false");
            var made=new GroundRadius62Native(events);
            if(active.getBoolean(made)!=(always||i==1)||batch.get(made)!=null)
                throw new AssertionError("unexpected constructor default or batch at case "+i);
        }
        output.println("EARLY_PICKUP_CONSTRUCTOR_OK fixed="+always+" cases=3 batch=false");
    }
}
