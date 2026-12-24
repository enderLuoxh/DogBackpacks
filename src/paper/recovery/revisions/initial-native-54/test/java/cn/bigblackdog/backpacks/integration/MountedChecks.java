package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;

public final class MountedChecks {
    private static final Logger LOG=Logger.getLogger("MountedOffline");private static final java.io.PrintStream REPORT=System.out;private static int checks;private static Fixture active;private static BackpackNbt codec;
    static void check(String title,boolean ok){if(!ok)throw new AssertionError(title);checks++;}
    static void near(float a,float b){check("relative anchor: "+a+" vs "+b,Math.abs(a-b)<0.00003f);}
    public static void main(String[] arg){
       SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var lookup=VanillaRegistries.createWorldLookup();BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
       CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));codec=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup));installBukkitFacade();NmsMenuData.models(true);
       cache(); motion(true);motion(false); geometry();turns();stationaryRegressions();NmsMenuData.models(false);REPORT.println("MOUNTED_FUSION_PROJECTION_OK checks="+checks);
    }
    static void geometry(){for(int i=-360;i<=360;i+=5)for(boolean crouch:new boolean[]{false,true}){
       var seat=new org.joml.Vector3f(.02f,1.65f,-.04f);var t=MountedBackProjection.pose(i,crouch,seat);var wanted=ModelProjection.back(new Location(null,0,0,0),i,crouch);var x=new org.joml.Vector3f(t.getTranslation()).add(seat);
       near(x.x,(float)wanted.getX());near(x.y,(float)wanted.getY());near(x.z,(float)wanted.getZ());
       var a=new org.joml.Vector3f(0,0,1);t.getLeftRotation().transform(a);float rad=(float)Math.toRadians(-wanted.getYaw());near(a.x,(float)Math.sin(rad));near(a.z,(float)Math.cos(rad));}}
    static void cache(){int[] reads={0};var id=UUID.randomUUID();var bag=NmsMenuData.create(MenuRules.Tier.DIAMOND,id,UUID.randomUUID());var originalBag=bag.copy();
       var c=new MountedBackProjection.ChestHeaders(armor->{reads[0]++;if(armor.getDamageValue()==101)throw new IllegalArgumentException("test invalid carrier");return bag;});
       var armor=new ItemStack(Items.DIAMOND_CHESTPLATE);var tag=new net.minecraft.nbt.CompoundTag();tag.putString("fake_fixture_only","yes");armor.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));armor.setDamageValue(100);var original=armor.copy();check("valid fixture header",c.read(id,armor).profile().tier()==MenuRules.Tier.DIAMOND);
       for(int i=0;i<120;i++)check("unchanged cache",c.read(id,armor).instance().equals(NmsMenuData.read(bag).instance()));
       check("verify once, zero storage/armor mutation",reads[0]==1&&ItemStack.matches(armor,original)&&ItemStack.matches(bag,originalBag));armor.setDamageValue(101);
       check("negative cache and changed component invalidation",c.read(id,armor)==null&&c.read(id,armor)==null&&reads[0]==2);armor.setDamageValue(102);check("valid again",c.read(id,armor)!=null&&reads[0]==3);c.forget(id);check("forget releases head",c.read(id,armor)!=null&&reads[0]==4);check("empty/ordinary",c.read(id,ItemStack.EMPTY)==null&&c.read(id,new ItemStack(Items.DIAMOND_CHESTPLATE))==null);}
    static void motion(boolean self){var f=new Fixture(self);var owner=f.person();var watcher=f.person();var outsider=f.person();outsider.hidden.add(owner.id);
       var bag=NmsMenuData.create(MenuRules.Tier.DIAMOND,owner.id,UUID.randomUUID());owner.wear=NmsMenuData.recolor(bag,new NmsMenuData.Tint(0x4f0101,0x178238));f.pulse();var d=f.main.last();
       check("passenger fixture",owner.passengers.size()==1&&owner.passengers.get(0)==d.proxy&&d.owner==owner);
       var face=CraftItemStack.asNMSCopy(d.visualItem);check("inert colored bag only",!NmsMenuData.mightBeBackpack(face)&&!face.has(DataComponents.CONTAINER)&&face.get(DataComponents.CUSTOM_MODEL_DATA).colors().size()==2);
       check("self / observer visibility",owner.visible.contains(d.proxy)==self&&watcher.visible.contains(d.proxy)&&!outsider.visible.contains(d.proxy));
       int writes=d.transformWrites;for(int i=0;i<120;i++){owner.x+=.34;watcher.x+=.34;f.pulse();}check("120 movement pulses: no independent move or visual data",f.main.displays.size()==1&&d.teleports==0&&d.transformWrites==writes);
       owner.yaw=90;f.pulse();near(d.matrix.getTranslation().x,(float)ModelProjection.BACK_OFFSET);check("only yaw/pose changes transform",d.transformWrites==writes+1&&d.teleports==0);
       owner.crouch=true;f.pulse();near(d.matrix.getTranslation().y,1.025f-1.5f);check("crouch has no position teleport",d.transformWrites==writes+2&&d.teleports==0);
       watcher.hidden.add(owner.id);f.pulse();check("revoke viewer",!watcher.visible.contains(d.proxy));watcher.hidden.clear();f.pulse();
       owner.wear=ItemStack.EMPTY;f.pulse();check("remove on unequip and preserve original",!d.valid&&owner.passengers.isEmpty()&&bag.getCount()==1);
       owner.wear=bag;owner.blocked=true;f.pulse();int count=f.main.displays.size();check("failed attach: no orphan",!f.main.last().valid&&owner.passengers.isEmpty());owner.blocked=false;for(int i=0;i<10;i++)f.pulse();check("no spawn loop",f.main.displays.size()==count);
       for(int i=0;i<12;i++)f.pulse();var other=proxy(org.bukkit.entity.Entity.class,MountedChecks::fallback);owner.passengers.add(other);f.pulse();check("conflict detaches ours only",owner.passengers.size()==1&&owner.passengers.get(0)==other&&!f.main.last().valid);owner.passengers.remove(other);
       for(int i=0;i<22;i++)f.pulse();check("recovers",f.main.last().valid);owner.riding=true;f.pulse();check("vehicle untouched",!f.main.last().valid&&owner.passengers.isEmpty());owner.riding=false;f.pulse();owner.vanished=true;f.pulse();check("vanish removes",!f.main.last().valid);
       owner.vanished=false;f.pulse();owner.denied=true;f.pulse();check("permission revoked",!f.main.last().valid);owner.denied=false;f.pulse();
       owner.scopedOut=true;f.pulse();check("scope change removes existing cosmetic",!f.main.last().valid&&owner.passengers.isEmpty());owner.scopedOut=false;f.pulse();check("scope may reauthorize",f.main.last().valid);f.projection.close();check("stop removes owned display",f.cancelled&&f.main.displays.stream().noneMatch(v->v.valid)&&owner.passengers.isEmpty());}
    static void turns(){
      var f=new Fixture(true);var owner=f.person();var observer=f.person();
      owner.wear=NmsMenuData.create(MenuRules.Tier.DIAMOND,owner.id,UUID.randomUUID());f.pulse();var d=f.main.last();int base=d.transformWrites;
      owner.look=64;f.end();check("independent head turn keeps torso position",d.transformWrites==base);
      owner.look=179;f.end();check("sharp pivot is applied at this tick end without waiting for lifecycle pulse",d.transformWrites==base+1&&d.matrix.getTranslation().z>0.30f&&d.teleports==0);
      check("observer and wearer keep same mounted entity",owner.visible.contains(d.proxy)&&observer.visible.contains(d.proxy)&&owner.passengers.size()==1&&d.owner==owner);
      owner.yaw=179;owner.look=179;for(int i=0;i<4;i++)f.end();int w=d.transformWrites;
      for(int i=0;i<60;i++){owner.look=i%2==0?179.9f:-179.9f;owner.yaw=179.1f;f.end();}
      check("wrapped camera +/-180 and tiny torso noise do not flood metadata",d.transformWrites==w);
      owner.yaw=0;owner.look=0;owner.crouch=true;f.end();check("reverse + crouch on fast path",d.matrix.getTranslation().z<-.3f&&d.teleports==0);near(d.matrix.getTranslation().y,1.025f-1.5f);
      for(int i=0;i<80;i++){owner.look=MountedBackProjection.wrap(i*37f);owner.yaw=MountedBackProjection.wrap(owner.look-100f);int before=d.transformWrites;f.end();check("at most one transform / tick in sustained spin",d.transformWrites<=before+1&&d.teleports==0);}
      owner.look=179;owner.yaw=-158;owner.x+=.2;for(int i=0;i<12;i++)f.end();float rad=(float)Math.toRadians(-158);
      near(d.matrix.getTranslation().x,(float)(ModelProjection.BACK_OFFSET*Math.sin(rad)));check("no respawn or passenger loss across spin",owner.passengers.size()==1&&d.valid&&f.main.displays.size()==1);f.projection.close();
    }
    static void stationaryRegressions(){
        // z and x stay fixed through every stationary phase, including the lengthy no-packet hold.
        for(float finish:new float[]{90,-90,179.8f,-179.8f,180,-180})for(boolean gradual:new boolean[]{false,true})for(boolean partialTorso:new boolean[]{false,true}){
            var f=new Fixture(true);var p=f.person();var spectator=f.person();
            p.wear=NmsMenuData.create(MenuRules.Tier.DIAMOND,p.id,UUID.randomUUID());p.look=0;f.pulse();var d=f.main.last();
            int steps=gradual?20:1;
            for(int i=1;i<=steps;i++){
                p.look=finish*i/steps;
                p.yaw=partialTorso?Math.copySign(Math.max(0,Math.abs(p.look)-50f),finish):0;
                f.end();
            }
            for(int i=0;i<10;i++)f.end();
            assertBack(d,finish,false);
            int changed=d.transformWrites;
            for(int i=0;i<240;i++)f.end();
            assertBack(d,finish,false);check("turn then stop stays fixed, no extra sync/reposition",d.transformWrites==changed&&d.teleports==0&&p.x==0);
            for(int i=0;i<80;i++){p.look=MountedBackProjection.wrap(finish+(i%2==0?22.5f:-27.5f));f.end();}
            check("small independent head pans after settle do not turn backpack",d.transformWrites==changed);
            p.crouch=true;f.end();assertBack(d,finish,true);check("pose only reuses pinned rotation",d.transformWrites==changed+1&&d.teleports==0);
            p.yaw=42;p.x=.08;f.end();assertBack(d,42,true);check("first real step recovers measured torso immediately, no remount",d.transformWrites==changed+2&&d.teleports==0&&d.owner==p&&spectator.visible.contains(d.proxy)&&p.passengers.size()==1);
            int walking=d.transformWrites;for(int i=0;i<24;i++){p.x+=.125;f.end();}
            check("straight motion still zero extra transform",d.transformWrites==walking&&d.teleports==0);f.projection.close();
        }
        // Large turns are relative to the last settled heading, work again from the same block, and wrap correctly.
        var f=new Fixture(true);var p=f.person();
        p.wear=NmsMenuData.create(MenuRules.Tier.LEATHER,p.id,UUID.randomUUID());p.yaw=p.look=150;f.pulse();var d=f.main.last();
        for(float finish:new float[]{-122,118,1,-97,172.4f}){
            p.look=finish;for(int i=0;i<40;i++)f.end();assertBack(d,finish,false);
        }
        f.projection.close();
    }
    static void assertBack(FakeDisplay d,float yaw,boolean crouch){
        var desired=MountedBackProjection.pose(yaw,crouch,new org.joml.Vector3f(0,crouch?1.5f:1.8f,0));
        near(d.matrix.getTranslation().x,desired.getTranslation().x);near(d.matrix.getTranslation().z,desired.getTranslation().z);
        near(d.matrix.getTranslation().y,desired.getTranslation().y);
        var front=new org.joml.Vector3f(0,0,1);var idealFront=new org.joml.Vector3f(front);
        d.matrix.getLeftRotation().transform(front);desired.getLeftRotation().transform(idealFront);
        near(front.x,idealFront.x);near(front.z,idealFront.z);
    }
    private static final class Fixture {
        final LinkedHashMap<UUID,Person> players=new LinkedHashMap<>();
        final FakeWorld main=new FakeWorld(this);
        final BackpackEngine engine=new BackpackEngine(codec,BackpackEngine.Limits.CONSERVATIVE, x->false,()->true,(s,t)->false);
        final MountedBackProjection projection;
        Runnable task;
        Listener listener;
        boolean cancelled;
        long delay,period;
        int visibility,shows,hides;
        Fixture(boolean self){
            active=this;
            var plugin=proxy(Plugin.class,(p,m,a)->switch(m.getName()){
                case "getName" -> "WornProjectionOffline";
                case "getLogger" -> LOG;
                case "isEnabled" -> true;
                default -> fallback(p,m,a);
            });
            projection=new MountedBackProjection(plugin,engine,(MountedBackProjection.Header)p->{var owner=players.get(p.getUniqueId());return NmsMenuData.projectionHeader(owner.wear);},(p,display)->new org.joml.Vector3f(0,p.isSneaking()?1.5f:1.8f,0),self,p->!players.get(p.getUniqueId()).scopedOut);
            projection.start();
            check("actual event/scheduler registration (2 tick cadence)",listener==projection && task!=null && delay==2 && period==2);
        }
        Person person(){var p=new Person(this);players.put(p.id,p);return p;}
        void end(){projection.tickEnd(new com.destroystokyo.paper.event.server.ServerTickEndEvent(0,0,0));}
        void pulse(){if(cancelled)throw new IllegalStateException("cancelled fixture");task.run();end();}
    }
    private static final class Person {
        final UUID id=UUID.randomUUID();
        final Player proxy;
        final Set<UUID> hidden=new HashSet<>();
        final Set<ItemDisplay> visible=Collections.newSetFromMap(new IdentityHashMap<>());
        FakeWorld world;
        ItemStack wear=ItemStack.EMPTY;
        double x;
        float yaw,look=Float.NaN;
        boolean crouch,invisible,blocked,riding,denied,vanished,scopedOut;
        final List<org.bukkit.entity.Entity> passengers=new ArrayList<>();
        int chestChecks;
        Person(Fixture f){
            world=f.main;
            var inv=proxy(PlayerInventory.class,(p,m,a)->switch(m.getName()){
                case "getChestplate" -> {chestChecks++;yield wear.isEmpty()?null:CraftItemStack.asBukkitMirror(wear);}
                default -> fallback(p,m,a);
            });
            proxy=proxy(Player.class,(p,m,a)->switch(m.getName()){
                case "getUniqueId" -> id;
                case "getName" -> "OfflineViewer";
                case "getWorld" -> world.proxy;
                case "getLocation" -> {if(a==null||a.length==0)yield location();var loc=(Location)a[0];loc.setWorld(world.proxy);loc.setX(x);loc.setY(64);loc.setZ(0);loc.setYaw(yaw);loc.setPitch(0);yield loc;}
                case "getBodyYaw" -> yaw;
                case "getYaw" -> Float.isFinite(look)?look:yaw;
                case "getPassengers" -> List.copyOf(passengers);
                case "getPose" -> crouch?org.bukkit.entity.Pose.SNEAKING:org.bukkit.entity.Pose.STANDING;
                case "getHeight" -> crouch?1.5:1.8;
                case "addPassenger" -> {if(blocked)yield false;var e=(ItemDisplay)a[0];passengers.add(e);world.displays.stream().filter(z->z.proxy==e).findFirst().orElseThrow().owner=this;yield true;}
                case "isInsideVehicle" -> riding;
                case "hasMetadata" -> vanished;
                case "getInventory" -> inv;
                case "getGameMode" -> GameMode.SURVIVAL;
                case "hasPermission" -> !denied;
                case "isOnline" -> true;
                case "isInvisible" -> invisible;
                case "isSneaking" -> crouch;
                case "canSee" -> {f.visibility++;yield !hidden.contains(((Player)a[0]).getUniqueId());}
                case "showEntity" -> {f.shows++;visible.add((ItemDisplay)a[1]);yield null;}
                case "hideEntity" -> {f.hides++;visible.remove((ItemDisplay)a[1]);yield null;}
                default -> fallback(p,m,a);
            });
        }
        Location location(){return new Location(world.proxy,x,64,0,yaw,0);}
    }
    private static final class FakeWorld {
        final World proxy;
        final List<FakeDisplay> displays=new ArrayList<>();
        final UUID id=UUID.randomUUID();
        boolean loaded=true;
        int queries;
        FakeWorld(Fixture f){
            proxy=proxy(World.class,(p,m,a)->switch(m.getName()){
                case "getUID" -> id;
                case "getName" -> "OfflineProjectionWorld-"+id;
                case "isChunkLoaded" -> loaded;
                case "getNearbyPlayers" -> {
                    queries++;
                    Location at=(Location)a[0];
                    double radius=(Double)a[1];
                    if(radius!=48.0)throw new AssertionError("range changed");
                    yield f.players.values().stream().filter(q->q.world==this&&Math.abs(q.x-at.getX())<=radius).map(q->q.proxy).toList();
                }
                case "spawn" -> {
                    if(a[1]!=ItemDisplay.class)throw new AssertionError("not ItemDisplay");
                    var d=new FakeDisplay(this,(Location)a[0]);
                    @SuppressWarnings("unchecked") Consumer<ItemDisplay> configure=(Consumer<ItemDisplay>)a[2];
                    configure.accept(d.proxy);
                    displays.add(d);
                    yield d.proxy;
                }
                default -> fallback(p,m,a);
            });
        }
        FakeDisplay last(){return displays.getLast();}
    }
    private static final class FakeDisplay {
        final ItemDisplay proxy;
        Location location;
        boolean valid=true,visibleByDefault,persistent,gravity,invulnerable,silent;
        int duration,teleports,transformWrites;org.bukkit.util.Transformation matrix;Person owner;
        ItemDisplay.ItemDisplayTransform geyserTransform;
        org.bukkit.inventory.ItemStack visualItem;
        FakeDisplay(FakeWorld world,Location at){
            location=at.clone();
            proxy=proxy(ItemDisplay.class,(p,m,a)->switch(m.getName()){
                case "isValid" -> valid;
                case "getWorld" -> world.proxy;
                case "getLocation" -> location.clone();
                case "getVehicle" -> owner==null?null:owner.proxy;
                case "setTransformation" -> {matrix=(org.bukkit.util.Transformation)a[0];transformWrites++;yield null;}
                case "remove" -> {valid=false;if(owner!=null){owner.passengers.remove(p);owner=null;}yield null;}
                case "teleport" -> {teleports++;location=((Location)a[0]).clone();yield true;}
                case "setVisibleByDefault" -> {visibleByDefault=(Boolean)a[0];yield null;}
                case "setPersistent" -> {persistent=(Boolean)a[0];yield null;}
                case "setGravity" -> {gravity=(Boolean)a[0];yield null;}
                case "setInvulnerable" -> {invulnerable=(Boolean)a[0];yield null;}
                case "setSilent" -> {silent=(Boolean)a[0];yield null;}
                case "setTeleportDuration" -> {duration=(Integer)a[0];yield null;}
                case "setItemDisplayTransform" -> {geyserTransform=(ItemDisplay.ItemDisplayTransform)a[0];yield null;}
                case "setItemStack" -> {visualItem=(org.bukkit.inventory.ItemStack)a[0];yield null;}
                default -> fallback(p,m,a);
            });
        }
    }
    private static void installBukkitFacade(){
        var manager=proxy(PluginManager.class,(p,m,a)->switch(m.getName()){
            case "registerEvents" -> {active.listener=(Listener)a[0];yield null;}
            default -> fallback(p,m,a);
        });
        var scheduler=proxy(BukkitScheduler.class,(p,m,a)->switch(m.getName()){
            case "runTaskTimer" -> {
                var f=active;
                f.task=(Runnable)a[1];f.delay=(Long)a[2];f.period=(Long)a[3];
                yield proxy(BukkitTask.class,(pp,mm,aa)->switch(mm.getName()){
                    case "cancel" -> {f.cancelled=true;yield null;}
                    default -> fallback(pp,mm,aa);
                });
            }
            default -> fallback(p,m,a);
        });
        Bukkit.setServer(proxy(Server.class,(p,m,a)->switch(m.getName()){
            case "getName","getVersion","getBukkitVersion","getMinecraftVersion" -> "Paper offline projection fixture";
            case "getLogger" -> LOG;
            case "getScheduler" -> scheduler;
            case "getPluginManager" -> manager;
            case "getItemFactory" -> org.bukkit.craftbukkit.inventory.CraftItemFactory.instance();
            case "isPrimaryThread" -> true;
            case "getOnlinePlayers" -> List.copyOf(active.players.values().stream().map(q->q.proxy).toList());
            case "getPlayer" -> {var q=active.players.get(a[0]);yield q==null?null:q.proxy;}
            default -> fallback(p,m,a);
        }));
    }
    private static <T>T proxy(Class<T> type,InvocationHandler h){return type.cast(
            Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},h));}
    private static Object fallback(Object p,Method m,Object[] a){
        return switch(m.getName()){
            case "equals" -> p==a[0];
            case "hashCode" -> System.identityHashCode(p);
            case "toString" -> "Offline:"+p.getClass().getInterfaces()[0].getSimpleName();
            default -> {
                Class<?> k=m.getReturnType();
                if(k==boolean.class)yield false;
                if(k==int.class)yield 0;
                if(k==long.class)yield 0L;
                if(k==short.class)yield (short)0;
                if(k==byte.class)yield (byte)0;
                if(k==float.class)yield 0f;
                if(k==double.class)yield 0d;
                if(k==char.class)yield '\u0000';
                yield null;
            }
        };
    }
}
