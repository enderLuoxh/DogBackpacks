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

/** Drives the actual registered Bukkit projection pulse; only the server/world/entity surfaces are doubles. */
public final class WornProjectionChecks {
    private static final int PULSES=120;
    private static final Logger LOG=Logger.getLogger("WornProjectionOffline");
    private static final java.io.PrintStream RESULT_OUT=System.out;
    private static int checks;
    private static Fixture active;
    private static BackpackNbt codec;

    public static void main(String[] argv) throws Exception {
        boolean baseline="baseline".equals(System.getProperty("dogbackpacks.worn.probe")) || Arrays.asList(argv).contains("--baseline-counts");
        if(Bukkit.getServer()!=null)throw new IllegalStateException("fresh JVM only");
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        var lookup=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(
            net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        codec=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup));
        installBukkitFacade();
        NmsMenuData.models(true);
        counts(false,false,baseline);
        counts(true,false,baseline);
        counts(true,true,baseline);
        if(!baseline){exercise(); headerParity();}
        NmsMenuData.models(false);
        RESULT_OUT.println("WORN_PROJECTION_CHECKS_OK mode="+(baseline?"baseline":"candidate")+" assertions="+checks);
    }

    private static void check(String name,boolean ok){checks++;if(!ok)throw new AssertionError(name);}
    private static void counts(boolean crowd,boolean moving,boolean baseline) throws Exception {
        var f=new Fixture();
        var owner=f.person();
        if(crowd){f.person().x=10;f.person().x=12;}
        UUID id=UUID.randomUUID();
        owner.wear=NmsMenuData.create(MenuRules.Tier.NETHERITE,owner.id,id);
        var fill=new ArrayList<ItemStack>();
        for(int i=0;i<81;i++)fill.add(new ItemStack(Items.STONE,1));
        var real=ItemContainerContents.fromItems(fill);
        var counted=new CountingSlots(real.items);
        var ctor=ItemContainerContents.class.getDeclaredConstructor(List.class);
        ctor.setAccessible(true);
        var observed=ctor.newInstance(counted);
        check("test list is real container backing",observed.items==counted && observed.items.size()==81);
        owner.wear.set(DataComponents.CONTAINER,observed);
        var copy=CraftItemStack.asBukkitMirror(owner.wear);
        check("worn mirror ordinary metadata",copy.hasItemMeta());
        check("ordinary worn snapshot decodes without fixture errors",NmsMenuData.read(CraftItemStack.asNMSCopy(copy)).slots().size()==81);
        counted.gets=0;
        for(int i=0;i<PULSES;i++){
            if(moving)owner.x=0.055*i;
            f.pulse();
        }
        int q=baseline||crowd ? PULSES : 0;
        check("native lookup count actual="+f.main.queries+" expected="+q
                +" spawned="+f.main.displays.size()+" reads="+counted.gets,f.main.queries==q);
        check("owner chest checked once per pulse",owner.chestChecks==PULSES);
        check("stationary wearer spawns once",f.main.displays.size()==1);
        check("same motion cadence at existing per-pulse rate",f.main.displays.getFirst().teleports==(moving?PULSES-1:0));
        check("correct observer round frequency",f.visibility==(crowd?2*PULSES:0));
        check("only initial audience visible additions",f.shows==(crowd?3:1) && f.hides==0);
        check("baseline expands full storage, optimizer does not access individual slots",
                counted.gets==(baseline?81*PULSES:0));
        RESULT_OUT.printf("WORN_OPS %s %s pulses=%d chest=%d slot_gets=%d nearby=%d canSee=%d show=%d hide=%d teleport=%d%n",
                baseline?"baseline":"candidate",moving?"movingTwoWatchers":crowd?"twoWatchers":"solo",PULSES,owner.chestChecks,counted.gets,
                f.main.queries,f.visibility,f.shows,f.hides,f.main.displays.getFirst().teleports);
        f.projection.close();
        check("close cancels scheduled task and removes display",f.cancelled && !f.main.displays.getFirst().valid);
    }

    private static void exercise() throws ReflectiveOperationException {
        var f=new Fixture();
        var owner=f.person();
        var observer=f.person(); observer.x=20;
        var outlier=f.person(); outlier.x=80;
        UUID id=UUID.randomUUID();
        owner.wear=NmsMenuData.create(MenuRules.Tier.GOLD,owner.id,id);
        f.pulse();
        FakeDisplay d=f.main.displays.getFirst();
        check("inert display options unchanged",!d.visibleByDefault&&!d.persistent&&!d.gravity&&d.invulnerable&&d.silent
                && d.duration==2 && d.geyserTransform==ItemDisplay.ItemDisplayTransform.NONE);
        var visual=CraftItemStack.asNMSCopy(d.visualItem);
        check("visual is model only, not authority",!NmsMenuData.mightBeBackpack(visual)&&!visual.has(DataComponents.CONTAINER));
        check("owner and near watcher only",owner.visible.contains(d.proxy) && observer.visible.contains(d.proxy) && !outlier.visible.contains(d.proxy));
        int noTeleport=d.teleports;
        f.pulse();
        check("stationary wearer shows no repeats",d.teleports==noTeleport && f.shows==2);
        owner.x=1; f.pulse();
        owner.yaw=42; f.pulse();
        owner.crouch=true; f.pulse();
        check("position, yaw and crouch keep per-pulse tracking",d.teleports==noTeleport+3
                && d.location.equals(BackProjection.anchor(owner.location(),42,true)));
        observer.hidden.add(owner.id); f.pulse();
        check("canSee revocation is same pulse",!observer.visible.contains(d.proxy)&&f.hides==1);
        observer.hidden.clear(); f.pulse();
        check("visibility recovery on next pulse",observer.visible.contains(d.proxy));
        observer.x=85; f.pulse();
        check("range removal on same pulse",!observer.visible.contains(d.proxy)&&f.hides==2);
        observer.x=25; f.pulse();
        check("range admission unchanged",observer.visible.contains(d.proxy));
        var contents=new ArrayList<ItemStack>(Collections.nCopies(54,ItemStack.EMPTY));
        contents.set(53,new ItemStack(Items.DIAMOND,17));
        owner.wear.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(contents));
        var tag=owner.wear.get(DataComponents.CUSTOM_DATA).copyTag();
        tag.getCompound(NmsMenuData.ROOT_KEY).orElseThrow().putLong("revision",7);
        owner.wear.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        f.pulse();
        check("same canonical instance/tier with new contents/revision retains the display",f.main.displays.size()==1 && d.valid);
        UUID swapped=UUID.randomUUID();
        owner.wear=NmsMenuData.create(MenuRules.Tier.GOLD,owner.id,swapped);
        f.pulse();
        check("same-capacity replacement recognized by UUID, never reuses old entity",!d.valid&&f.main.displays.size()==2&&f.main.last().valid);
        var previousTier=f.main.last();
        owner.wear=NmsMenuData.promote(owner.wear,MenuRules.Tier.DIAMOND);
        f.pulse();
        check("same UUID tier change also rebuilds display",!previousTier.valid && f.main.displays.size()==3);
        var stale=f.main.last();
        owner.wear.set(DataComponents.CUSTOM_DATA,CustomData.of(tagWithOwner(owner.wear,observer.id)));
        f.pulse();
        check("display follows the current wearer, not the historical creator",stale.valid&&f.main.displays.size()==3);
        owner.wear=NmsMenuData.create(MenuRules.Tier.GOLD,owner.id,swapped);
        f.pulse();
        var burden=f.main.last();
        f.engine.freezeWear(swapped);
        f.pulse();
        check("engine quarantine clears despite identical worn stack",!burden.valid);
        owner.wear=NmsMenuData.create(MenuRules.Tier.DIAMOND,owner.id,UUID.randomUUID());
        f.pulse();
        var dressed=f.main.last();
        owner.wear.set(DataComponents.CONTAINER,oversize(64));
        f.pulse();
        check("oversized container header on same stack clears projection",!dressed.valid);
        owner.wear=NmsMenuData.create(MenuRules.Tier.LEATHER,owner.id,UUID.randomUUID());
        f.pulse(); var inv=f.main.last();
        owner.invisible=true; f.pulse();
        check("invisibility immediately releases current visual",!inv.valid);
        owner.invisible=false; f.pulse();
        var unloaded=f.main.last();f.main.loaded=false;f.pulse();
        check("unloaded anchor chunk releases visual without spawning",!unloaded.valid);
        f.main.loaded=true;f.pulse();
        var worldOld=f.main.last();
        var other=new FakeWorld(f);owner.world=other;
        f.projection.world(new PlayerChangedWorldEvent(owner.proxy,f.main.proxy));
        check("world event clears previous display synchronously",!worldOld.valid);
        f.pulse();check("new world receives only a fresh display",other.displays.size()==1&&other.last().valid);
        var died=other.last();
        f.projection.death(new PlayerDeathEvent(owner.proxy,proxy(DamageSource.class,WornProjectionChecks::fallback),
                new ArrayList<>(),0,Component.empty(),false));
        check("death event removes display synchronously",!died.valid);
        f.pulse();
        var quit=other.last();
        f.players.remove(owner.id);
        f.projection.quit(PlayerQuitEvent.class.getConstructor(Player.class,String.class).newInstance(owner.proxy,""));
        check("quit event removes display synchronously",!quit.valid);
        f.projection.close();
        check("projection task cancelled",f.cancelled);
    }

    private static ItemContainerContents oversize(int n) {
        var items=new ArrayList<ItemStack>(Collections.nCopies(n,ItemStack.EMPTY));
        items.set(n-1,new ItemStack(Items.DIAMOND));
        return ItemContainerContents.fromItems(items);
    }
    private static net.minecraft.nbt.CompoundTag tagWithOwner(ItemStack item,UUID occupant){
        var tag=item.get(DataComponents.CUSTOM_DATA).copyTag();
        tag.getCompound(NmsMenuData.ROOT_KEY).orElseThrow().putString("owner",occupant.toString());
        return tag;
    }
    private static void headerParity(){
        UUID actor=UUID.randomUUID();
        for(var tier:MenuRules.Tier.values()){
            var stack=NmsMenuData.create(tier,actor,UUID.randomUUID());
            stack.set(DataComponents.CONTAINER,oversize(tier.slots));
            var view=NmsMenuData.projectionHeader(stack);
            var full=NmsMenuData.read(stack);
            check("identity+profile parity for "+tier,view.instance().equals(full.instance())&&view.owner().equals(full.owner())
                    && view.revision()==full.revision()&&view.profile().equals(full.profile()));
            stack.set(DataComponents.CONTAINER,oversize(tier.slots+1));
            check("capacity invalid on both readers "+tier,refused(()->NmsMenuData.projectionHeader(stack))
                    && refused(()->NmsMenuData.read(stack)));
        }
        var root=NmsMenuData.create(MenuRules.Tier.LEATHER,actor,UUID.randomUUID());
        var bad=root.get(DataComponents.CUSTOM_DATA).copyTag();
        bad.getCompound(NmsMenuData.ROOT_KEY).orElseThrow().putIntArray("locked",new int[]{99});
        root.set(DataComponents.CUSTOM_DATA,CustomData.of(bad));
        check("identity path shares full locked/memory validation",refused(()->NmsMenuData.projectionHeader(root))
                && refused(()->NmsMenuData.read(root)));
        check("unmarked chest item never accepted",NmsMenuData.projectionHeader(new ItemStack(Items.LEATHER_CHESTPLATE))==null);
    }
    private static boolean refused(Runnable call){
        try{call.run();return false;}catch(IllegalArgumentException|NoSuchElementException refused){return true;}
    }
    private static final class CountingSlots extends AbstractList<Optional<ItemStackTemplate>> {
        final List<Optional<ItemStackTemplate>> list;
        int gets;
        CountingSlots(List<Optional<ItemStackTemplate>> list){this.list=list;}
        @Override public Optional<ItemStackTemplate> get(int n){gets++;return list.get(n);}
        @Override public int size(){return list.size();}
    }
    private static final class Fixture {
        final LinkedHashMap<UUID,Person> players=new LinkedHashMap<>();
        final FakeWorld main=new FakeWorld(this);
        final BackpackEngine engine=new BackpackEngine(codec,BackpackEngine.Limits.CONSERVATIVE, x->false,()->true,(s,t)->false);
        final BackProjection projection;
        Runnable task;
        Listener listener;
        boolean cancelled;
        long delay,period;
        int visibility,shows,hides;
        Fixture(){
            active=this;
            var plugin=proxy(Plugin.class,(p,m,a)->switch(m.getName()){
                case "getName" -> "WornProjectionOffline";
                case "getLogger" -> LOG;
                case "isEnabled" -> true;
                default -> fallback(p,m,a);
            });
            projection=new BackProjection(plugin,engine);
            projection.start();
            check("actual event/scheduler registration (2 tick cadence)",listener==projection && task!=null && delay==2 && period==2);
        }
        Person person(){var p=new Person(this);players.put(p.id,p);return p;}
        void pulse(){if(cancelled)throw new IllegalStateException("cancelled fixture");task.run();}
    }
    private static final class Person {
        final UUID id=UUID.randomUUID();
        final Player proxy;
        final Set<UUID> hidden=new HashSet<>();
        final Set<ItemDisplay> visible=Collections.newSetFromMap(new IdentityHashMap<>());
        FakeWorld world;
        ItemStack wear=ItemStack.EMPTY;
        double x;
        float yaw;
        boolean crouch,invisible;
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
                case "getLocation" -> location();
                case "getBodyYaw" -> yaw;
                case "getInventory" -> inv;
                case "getGameMode" -> GameMode.SURVIVAL;
                case "hasPermission","isOnline" -> true;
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
        int duration,teleports;
        ItemDisplay.ItemDisplayTransform geyserTransform;
        org.bukkit.inventory.ItemStack visualItem;
        FakeDisplay(FakeWorld world,Location at){
            location=at.clone();
            proxy=proxy(ItemDisplay.class,(p,m,a)->switch(m.getName()){
                case "isValid" -> valid;
                case "getWorld" -> world.proxy;
                case "getLocation" -> location.clone();
                case "remove" -> {valid=false;yield null;}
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
