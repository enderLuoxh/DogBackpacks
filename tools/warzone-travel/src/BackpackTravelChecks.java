package cn.dogserver.warzone.compat;

import cn.bigblackdog.backpacks.integration.BackpackEngine;
import cn.bigblackdog.backpacks.integration.BackpackNbt;
import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import io.papermc.paper.plugin.configuration.PluginMeta;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.logging.Logger;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.*;
import org.bukkit.scheduler.BukkitScheduler;

public final class BackpackTravelChecks {
    static int checks;
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);checks++;}
    static <T>T fake(Class<T> contract,BiFunction<String,Object[],Object> action){
        return contract.cast(Proxy.newProxyInstance(contract.getClassLoader(),new Class<?>[]{contract},(self,m,args)->{
            if(m.getName().equals("hashCode"))return System.identityHashCode(self);
            if(m.getName().equals("equals"))return self==args[0];
            if(m.getName().equals("toString"))return contract.getSimpleName()+"OfflineFixture";
            var r=action.apply(m.getName(),args);
            if(r!=null)return r;
            if(m.getReturnType()==boolean.class)return false;
            if(m.getReturnType()==int.class)return 0;
            if(m.getReturnType()==float.class)return 0f;
            if(m.getReturnType()==double.class)return 0d;
            if(m.getReturnType()==long.class)return 0L;
            return null;
        }));
    }
    static final class Subject {
        final UUID id=UUID.randomUUID();
        final World location;
        final Player player;
        final List<Entity> riders=new ArrayList<>();
        int removes,asyncCalls,syncCalls,inventoryCalls;
        CompletableFuture<Boolean> nativeFuture=new CompletableFuture<>();
        RuntimeException nativeError;
        TeleportCause cause;
        Subject(World loc) {
            location=loc;
            player=fake(Player.class,(m,a)->switch(m){
                case "getUniqueId"->id;
                case "getWorld"->location;
                case "getPassengers"->List.copyOf(riders);
                case "teleportAsync"->{asyncCalls++;if(nativeError!=null)throw nativeError;yield nativeFuture;}
                case "teleport"->{syncCalls++;cause=(TeleportCause)a[1];if(nativeError!=null)throw nativeError;yield riders.isEmpty();}
                case "getInventory","eject","removePassenger","setPassenger","leaveVehicle"->{inventoryCalls++;throw new AssertionError(m);}
                default->null;
            });
        }
        ItemDisplay cosmetic(boolean riding){
            var box=new ItemDisplay[1];
            box[0]=fake(ItemDisplay.class,(m,a)->switch(m){
                case "isValid"->true;
                case "getVehicle"->riding?player:null;
                case "getPassengers"->List.of();
                case "remove"->{removes++;riders.remove(box[0]);yield null;}
                default->null;
            });
            if(riding)riders.add(box[0]);
            return box[0];
        }
    }
    static final class Core {
        final World a=fake(World.class,(m,x)->null), b=fake(World.class,(m,x)->null);
        final Location cross=new Location(b,10,64,20),same=new Location(a,10,64,20);
        final Plugin owner=plugin("DogBackpacks","1.0"), warzone=plugin("DogWarzone","2.2.9");
        final Listener tracked;
        final Map<UUID,Object> views;
        final java.lang.reflect.Constructor<?> viewCtor;
        BackpackTravel.Travel listener;
        int pluginQueries, registrations;
        boolean backpackPresent=true;
        final List<Runnable> scheduled=new ArrayList<>();
        static Plugin plugin(String name,String v) {
            var meta=fake(PluginMeta.class,(m,x)->m.equals("getVersion")?v:null);
            return fake(Plugin.class,(m,x)->switch(m){case "getName"->name;case "isEnabled"->true;case "getPluginMeta"->meta;default->null;});
        }
        @SuppressWarnings("unchecked") Core() throws Exception {
            var manager=fake(PluginManager.class,(m,x)->switch(m){
                case "getPlugin"->{pluginQueries++;yield "DogBackpacks".equals(x[0])?(backpackPresent?owner:null):warzone;}
                case "registerEvents"->{listener=(BackpackTravel.Travel)x[0];registrations++;yield null;}
                default->null;
            });
            var real=Thread.currentThread();
            Bukkit.setServer(fake(Server.class,(m,x)->switch(m){
                case "getPluginManager"->manager;case "getLogger"->Logger.getLogger("DogWarzoneOffline");
                case "getScheduler"->fake(BukkitScheduler.class,(key,args)->{if(key.equals("runTaskLater"))scheduled.add((Runnable)args[1]);return null;});
                case "getName","getVersion","getBukkitVersion","getMinecraftVersion"->"Offline";
                case "isPrimaryThread"->Thread.currentThread()==real;
                default->null;
            }));
            var type=Class.forName(BackpackTravel.MOUNTED);
            var v=Class.forName(BackpackTravel.MOUNTED+"$View");
            check(BackpackTravel.sha(type).equals(BackpackTravel.MOUNTED_SHA),"exact MountedBackProjection SHA");
            check(BackpackTravel.sha(v).equals(BackpackTravel.VIEW_SHA),"exact tracked View SHA");
            var engine=new BackpackEngine(new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,RegistryAccess.EMPTY)),
                BackpackEngine.Limits.CONSERVATIVE, i->false,()->true,(i,t)->false);
            var constructor=type.getDeclaredConstructor(Plugin.class,BackpackEngine.class,Function.class,boolean.class);
            constructor.setAccessible(true);
            tracked=(Listener)constructor.newInstance(owner,engine,(Function<Object,Object>)(i->i),true);
            var members=type.getDeclaredField("views");members.setAccessible(true);
            views=(Map<UUID,Object>)members.get(tracked);
            viewCtor=v.getDeclaredConstructor(Player.class,ItemDisplay.class,NmsMenuData.BagHeader.class,boolean.class);
            viewCtor.setAccessible(true);
            // Real Bukkit listener registrar with same owner registration repeated for different events.
            EntityMountEvent.getHandlerList().register(new RegisteredListener(tracked,(l,e)->{},EventPriority.NORMAL,owner,false));
            EntityMountEvent.getHandlerList().register(new RegisteredListener(tracked,(l,e)->{},EventPriority.HIGH,owner,false));
            check(BackpackTravel.find(owner)!=null,"same exact projection listener deduplicated by identity");
        }
        void view(Subject who,ItemDisplay display)throws Exception{
            var profile=new MenuRules.Profile(MenuRules.Tier.LEATHER,MenuRules.Color.UNDYED,Set.of(),Map.of());
            var header=new NmsMenuData.BagHeader(UUID.randomUUID(),who.id,0,profile,NmsMenuData.Tint.NONE);
            views.put(who.id,viewCtor.newInstance(who.player,display,header,true));
        }
        boolean mount(Subject who,Entity rider){
            var event=new EntityMountEvent(rider,who.player);listener.mount(event);
            return event.isCancelled();
        }
    }

    static void loaderScope(Core c)throws Exception {
        // Real HandlerList + genuine MountedBackProjection family, but the fixture gives
        // the owning Plugin and its listener a distinct child loader as Bukkit does.
        var resource=Class.forName(BackpackTravel.MOUNTED).getProtectionDomain().getCodeSource().getLocation();
        try(var child=new java.net.URLClassLoader(new java.net.URL[]{resource},BackpackTravelChecks.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name,boolean resolve)throws ClassNotFoundException {
                if(!name.equals(BackpackTravel.MOUNTED)&&!name.startsWith(BackpackTravel.MOUNTED+"$"))
                    return super.loadClass(name,resolve);
                synchronized(getClassLoadingLock(name)){
                    var loaded=findLoadedClass(name);
                    if(loaded==null)loaded=findClass(name);
                    if(resolve)resolveClass(loaded);
                    return loaded;
                }
            }
        }) {
            var owner=(Plugin)Proxy.newProxyInstance(child,new Class<?>[]{Plugin.class},(self,m,args)->switch(m.getName()){
                case "hashCode"->System.identityHashCode(self);
                case "equals"->self==args[0];
                case "getName"->"DogBackpacks";
                default->null;
            });
            var handler=EntityMountEvent.getHandlerList();
            var mismatched=new RegisteredListener(c.tracked,(l,e)->{},EventPriority.LOW,owner,false);
            handler.register(mismatched);
            check(BackpackTravel.find(owner)==null,"even exact-named and exact-byte listener rejected if not from owner's loader");
            handler.unregister(mismatched);
            var type=Class.forName(BackpackTravel.MOUNTED,true,child);
            var constructor=type.getDeclaredConstructor(Plugin.class,BackpackEngine.class,Function.class,boolean.class);
            constructor.setAccessible(true);
            var engine=new BackpackEngine(new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,RegistryAccess.EMPTY)),
                BackpackEngine.Limits.CONSERVATIVE,i->false,()->true,(i,t)->false);
            var genuine=(Listener)constructor.newInstance(owner,engine,(Function<Object,Object>)(i->i),true);
            handler.register(new RegisteredListener(genuine,(l,e)->{},EventPriority.LOW,owner,false));
            check(child==owner.getClass().getClassLoader()&&child==genuine.getClass().getClassLoader()
                    &&BackpackTravel.find(owner)!=null,"same child plugin loader and exact byte signatures bind");
            var second=(Listener)constructor.newInstance(owner,engine,(Function<Object,Object>)(i->i),true);
            handler.register(new RegisteredListener(second,(l,e)->{},EventPriority.LOW,owner,false));
            check(BackpackTravel.find(owner)==null,"distinct exact listeners are ambiguous; no fallback removal");
            handler.unregister(owner);
        }
    }

    static void raidEntry(Core c)throws Exception {
        // Bypass the real RaidManager constructor only in the offline fixture. Every
        // instruction of the exact transformed teleport entry executes unmodified.
        var field=sun.misc.Unsafe.class.getDeclaredField("theUnsafe");field.setAccessible(true);
        var unsafe=(sun.misc.Unsafe)field.get(null);
        var type=Class.forName("cn.dogserver.warzone.extract.RaidManager");
        var raid=unsafe.allocateInstance(type);
        var internal=type.getDeclaredField("internalTeleport");internal.setAccessible(true);
        var tickets=new HashSet<UUID>();internal.set(raid,tickets);
        var move=type.getDeclaredMethod("teleport",Player.class,Location.class);move.setAccessible(true);
        var actor=new Subject(c.a);var display=actor.cosmetic(true);c.view(actor,display);
        move.invoke(raid,actor.player,c.cross);
        check(actor.syncCalls==1&&actor.removes==1&&actor.cause==TeleportCause.PLUGIN
            &&actor.riders.isEmpty()&&actor.inventoryCalls==0,"real patched RaidManager entry preflights before native teleport");
        check(tickets.contains(actor.id)&&c.scheduled.size()==1,"RaidManager movement ticket and scheduled cleanup preserved");
        c.scheduled.removeFirst().run();
        check(tickets.isEmpty(),"actual synchronous raid cleanup closure retained");
    }

    public static void main(String[] args)throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var c=new Core();
        loaderScope(c);
        var s=new Subject(c.a);
        var first=s.cosmetic(true);c.view(s,first);
        check(BackpackTravel.teleportAsync(s.player,c.same)==s.nativeFuture,"native same-world async future identity");
        check(s.asyncCalls==1&&s.removes==0&&c.pluginQueries==0&&c.registrations==0,"same world skips all plugin/class/visual lookups");
        check(BackpackTravel.teleportAsync(s.player,c.cross)==s.nativeFuture,"returns the original Paper future");
        check(s.removes==1&&s.riders.isEmpty()&&!c.views.containsKey(s.id)&&c.registrations==1,
            "real exact projection removes tracked View before async native call");
        var candidate=s.cosmetic(false);c.view(s,candidate);
        check(c.mount(s,candidate),"fresh exact render cannot remount while Paper is loading target");
        var imitation=s.cosmetic(false);
        check(!c.mount(s,imitation),"unknown ItemDisplay is not blocked");
        var ordinary=fake(Entity.class,(m,x)->null);
        check(!c.mount(s,ordinary),"actual separate rider unchanged");
        s.nativeFuture.complete(true);
        check(!c.mount(s,candidate),"successful completion releases render suspension");

        var mixed=new Subject(c.a);
        var mixedCosmetic=mixed.cosmetic(true);c.view(mixed,mixedCosmetic);
        mixed.riders.add(ordinary);mixed.nativeFuture=CompletableFuture.completedFuture(false);
        check(!BackpackTravel.teleportAsync(mixed.player,c.cross).join()&&mixed.riders.size()==2&&mixed.removes==0,
            "mixed real rider keeps native refusal; no rider removed");
        check(!c.mount(mixed,mixedCosmetic),"immediate false completion releases suspension");
        var unknown=new Subject(c.a);
        var unknownDisplay=unknown.cosmetic(true);
        unknown.nativeFuture=CompletableFuture.completedFuture(false);
        check(!BackpackTravel.teleportAsync(unknown.player,c.cross).join()
                &&unknown.riders.contains(unknownDisplay)&&unknown.removes==0,"no view does not authorize removing display");

        var concurrent=new Subject(c.a);var aF=concurrent.nativeFuture;var bF=new CompletableFuture<Boolean>();
        BackpackTravel.teleportAsync(concurrent.player,c.cross);
        concurrent.nativeFuture=bF;
        BackpackTravel.teleportAsync(concurrent.player,c.cross);
        var next=concurrent.cosmetic(false);c.view(concurrent,next);
        check(c.mount(concurrent,next),"both futures share scope");
        Thread.ofVirtual().start(()->aF.completeExceptionally(new IllegalStateException("fixture"))).join();
        check(aF.isCompletedExceptionally() && c.mount(concurrent,next),"one exceptional completion must not release another");
        bF.cancel(false);
        check(bF.isCancelled()&&!c.mount(concurrent,next),"last cancelled future releases scope");
        var rejected=new Subject(c.a);
        var ex=new IllegalStateException("fixture throw");rejected.nativeError=ex;
        try{BackpackTravel.teleportAsync(rejected.player,c.cross);throw new AssertionError("temporary API exception swallowed");}
        catch(IllegalStateException t){check(t==ex,"native exception identity retained");}
        var released=rejected.cosmetic(false);c.view(rejected,released);
        check(!c.mount(rejected,released),"synchronous exception from async dispatcher releases scope");

        var raid=new Subject(c.a);var ride=raid.cosmetic(true);c.view(raid,ride);
        check(BackpackTravel.teleport(raid.player,c.cross,TeleportCause.PLUGIN)&&raid.removes==1&&raid.cause==TeleportCause.PLUGIN,
            "raid sync move retains native cause/result and own display released");
        var afterRaid=raid.cosmetic(false);c.view(raid,afterRaid);
        check(!c.mount(raid,afterRaid),"sync finally releases scope");
        var offline=new Subject(c.a);var offlineDisplay=offline.cosmetic(true);c.view(offline,offlineDisplay);
        c.backpackPresent=false;
        check(BackpackTravel.teleportAsync(offline.player,c.cross)==offline.nativeFuture&&offline.removes==0
              &&offline.riders.contains(offlineDisplay),"absent registered provider retains native operation");
        c.backpackPresent=true;
        var wrongThread=new Subject(c.a);var wrongDisplay=wrongThread.cosmetic(true);c.view(wrongThread,wrongDisplay);
        Thread.ofVirtual().start(()->BackpackTravel.teleportAsync(wrongThread.player,c.cross)).join();
        check(wrongThread.asyncCalls==1&&wrongThread.removes==0&&wrongThread.riders.contains(wrongDisplay),
              "off-main native path delegates without Bukkit entity side effects");
        raidEntry(c);
        var late=new Subject(c.a);BackpackTravel.teleportAsync(late.player,c.cross);
        var lateDisplay=late.cosmetic(false);c.view(late,lateDisplay);
        check(c.mount(late,lateDisplay),"shutdown fixture starts with live scope");
        c.listener.disable(new PluginDisableEvent(c.warzone));
        check(!c.mount(late,lateDisplay),"plugin disable clears outstanding bookkeeping");
        late.nativeFuture.complete(false);
        check(List.of(s,mixed,unknown,concurrent,rejected,raid,late).stream().allMatch(p->p.inventoryCalls==0),"no call to inventory or ejection");
        Class.forName("cn.dogserver.warzone.platform.WarzonePlatformImpl",false,BackpackTravelChecks.class.getClassLoader());
        Class.forName("cn.dogserver.warzone.extract.RaidManager",false,BackpackTravelChecks.class.getClassLoader());
        check(true,"both transformed real DogWarzone classes link without init under JVM verification");
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8).println("WARZONE_BACKPACK_TRAVEL_OFFLINE checks="+checks);
    }
}
