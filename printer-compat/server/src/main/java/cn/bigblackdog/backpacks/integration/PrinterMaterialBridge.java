package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import cn.dogserver.warzone.api.WarzonePlatform;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

/** Explicit private material request only. This code does not implement any placement or printer packet.
 * Wire v2: positive monotonic int64 (big endian), then bounded ASCII vanilla item key. */
final class PrinterMaterialBridge implements PluginMessageListener,Listener,AutoCloseable {
    static final String CHANNEL="dogbackpacks:material_v2";
    static final String CHANNEL_V3="dogbackpacks:material_v3", OUTCOME="dogbackpacks:material_result_v3";
    static final int DENIED=0, UNAVAILABLE=1, APPLIED=2;
    static final String PERMISSION="dogbackpacks.integration.print-materials";
    static final int MAX_REQUEST=98, MIN_TICKS=10, MAX_PLAYERS=1024, MAX_MOVE=32;
    private static final Pattern KEY=Pattern.compile("minecraft:[a-z0-9_]{1,80}");
    enum Result { APPLIED, UNCHANGED, QUARANTINED }
    private final Plugin plugin;
    private final BackpackEngine engine;
    private final ArmorFusion fusion;
    private final Set<String> allowedWorlds;
    private static PrinterMaterialBridge active;
    private final Map<UUID,RequestWindow> requests=new HashMap<>();
    private record RequestWindow(long sequence,int tick) {}

    static void boot(JavaPlugin plugin,BackpackEngine engine,ArmorFusion fusion){
        if(!plugin.isEnabled()||engine==null||fusion==null
                ||!plugin.getConfig().getBoolean("printer-compat.enabled",false))return;
        Set<String> worlds=new HashSet<>(plugin.getConfig().getStringList("printer-compat.allowed-worlds"));
        if(worlds.isEmpty()||worlds.stream().anyMatch(String::isBlank)){
            plugin.getLogger().warning("Printer bridge disabled: configure explicit allowed worlds.");
            return;
        }
        stop(plugin);
        var bridge=new PrinterMaterialBridge(plugin,engine,fusion,worlds);
        try{
            bridge.start();
            active=bridge;
            plugin.getLogger().info("DogBackpacks printer bridge v2/v3 enabled for explicitly authorized players.");
        }catch(RuntimeException|LinkageError failure){
            bridge.close();
            plugin.getLogger().warning("Printer bridge disabled: cannot register private material channel.");
        }
    }

    static void stop(JavaPlugin plugin){
        if(active!=null&&active.plugin==plugin){
            var bridge=active;
            active=null;
            bridge.close();
        }
    }
    private boolean enabled;

    PrinterMaterialBridge(Plugin plugin,BackpackEngine engine,ArmorFusion fusion,Set<String> allowedWorlds){
        this.plugin=Objects.requireNonNull(plugin);this.engine=Objects.requireNonNull(engine);
        this.fusion=Objects.requireNonNull(fusion);this.allowedWorlds=Set.copyOf(allowedWorlds);
    }
    void start(){
        if(allowedWorlds.isEmpty()||enabled)return;
        var server=plugin.getServer();
        server.getPluginManager().registerEvents(this,plugin);
        server.getMessenger().registerOutgoingPluginChannel(plugin,OUTCOME);
        server.getMessenger().registerIncomingPluginChannel(plugin,CHANNEL,this);
        server.getMessenger().registerIncomingPluginChannel(plugin,CHANNEL_V3,this);
        enabled=true;
    }
    @Override public void close(){
        enabled=false;
        plugin.getServer().getMessenger().unregisterIncomingPluginChannel(plugin,CHANNEL,this);
        plugin.getServer().getMessenger().unregisterIncomingPluginChannel(plugin,CHANNEL_V3,this);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin,OUTCOME);
        HandlerList.unregisterAll(this);requests.clear();
    }
    private boolean eligible(Player player){
        return enabled&&plugin.isEnabled()&&plugin.getServer().isPrimaryThread()&&player.isOnline()&&!player.isDead()
          &&player.getGameMode()==GameMode.SURVIVAL&&player.hasPermission(PERMISSION)
          &&allowedWorlds.contains(player.getWorld().getName())&&authenticated(plugin,player)&&allowedRealm(plugin,player);
    }
    private static boolean authenticated(Plugin plugin,Player player){
        // A plugin message is not a login proof, especially on offline-mode networks.
        var server=plugin.getServer();
        var auth=server.getPluginManager().getPlugin("AuthMe");
        if(auth==null)return server.getOnlineMode();
        if(!auth.isEnabled())return false;
        var api=fr.xephi.authme.api.v3.AuthMeApi.getInstance();
        return api!=null&&api.isAuthenticated(player);
    }
    record Request(long sequence,String key) {}

    static Request parse(byte[] request){
        if(request==null||request.length<19||request.length>MAX_REQUEST)return null;
        long sequence=ByteBuffer.wrap(request).getLong();
        if(sequence<=0)return null;
        for(int i=8;i<request.length;i++)if(request[i]<33||request[i]>126)return null;
        var key=new String(request,8,request.length-8,StandardCharsets.US_ASCII);
        return KEY.matcher(key).matches()?new Request(sequence,key):null;
    }

    static boolean accepts(long previous,int previousTick,long sequence,int tick){
        return sequence>previous&&Integer.toUnsignedLong(tick-previousTick)>=MIN_TICKS;
    }

    @EventHandler public void quit(PlayerQuitEvent ev){requests.remove(ev.getPlayer().getUniqueId());}
    static byte[] encodeOutcome(long sequence,int outcome){
        if(sequence<=0||outcome<DENIED||outcome>APPLIED)throw new IllegalArgumentException("Invalid material outcome");
        return ByteBuffer.allocate(9).putLong(sequence).put((byte)outcome).array();
    }
    private void respond(boolean v3,Player player,long sequence,int outcome){
        if(v3&&player.getListeningPluginChannels().contains(OUTCOME))
            player.sendPluginMessage(plugin,OUTCOME,encodeOutcome(sequence,outcome));
    }
    private static boolean mayTransfer(WearSwap.Slots slots,ItemStack prototype){
        boolean empty=false;
        for(int i=0;i<9;i++)if(slots.get(i).isEmpty()){empty=true;break;}
        if(!empty)return false;
        // Native printer matches material by item without considering components.
        for(int i=0;i<36;i++)if(slots.get(i).is(prototype.getItem()))return false;
        return true;
    }
    @Override public void onPluginMessageReceived(String channel,Player player,byte[] message){
        boolean v3=CHANNEL_V3.equals(channel);
        try {
            if((!v3&&!CHANNEL.equals(channel))||!enabled||!plugin.getServer().isPrimaryThread()
                    ||message==null||message.length<19||message.length>MAX_REQUEST
                    ||player==null||!player.isOnline())return;
            if(!v3&&!player.hasPermission(PERMISSION))return;
            UUID id=player.getUniqueId();
            var request=parse(message);
            if(request==null)return;
            int tick=plugin.getServer().getCurrentTick();
            var last=requests.get(id);
            if(last!=null&&request.sequence()<=last.sequence()
                    ||last==null&&requests.size()>=MAX_PLAYERS)return;
            // Shared cap for both versions. Rejected early sequences are not replayed later.
            boolean admitted=last==null||accepts(last.sequence(),last.tick(),request.sequence(),tick);
            requests.put(id,new RequestWindow(request.sequence(),admitted?tick:last.tick()));
            if(!admitted)return; // Do not amplify sub-limit messages with outcomes.
            if(!eligible(player)){respond(v3,player,request.sequence(),DENIED);return;}
            var requested=BuiltInRegistries.ITEM.getValue(Identifier.parse(request.key()));
            if(requested==null){respond(v3,player,request.sequence(),UNAVAILABLE);return;}
            var prototype=new ItemStack(requested);
            var res=take(engine,fusion,id,WearSwap.live(player),prototype,()->eligible(player));
            if(res==Result.APPLIED||res==Result.QUARANTINED)player.updateInventory();
            if(res==Result.QUARANTINED)plugin.getLogger().severe("Printer material move uncertain; backpack recovery needed.");
            respond(v3,player,request.sequence(),res==Result.APPLIED?APPLIED:res==Result.QUARANTINED?DENIED:UNAVAILABLE);
        }catch(RuntimeException|LinkageError ignored){/* Unsupported contexts have no material path. */ }
    }

    private static boolean allowedRealm(Plugin plugin,Player p){
        var server=plugin.getServer();
        var owner=server.getPluginManager().getPlugin("DogWarzone");
        if(owner==null||!owner.isEnabled()||!"2.2.9".equals(owner.getDescription().getVersion()))return false;
        var registrations=server.getServicesManager().getRegistrations(WarzonePlatform.class);
        if(registrations.size()!=1)return false;
        var entry=registrations.iterator().next();
        return entry.getPlugin()==owner&&notCompetitive(entry.getProvider(),p,p.getWorld());
    }
    static boolean notCompetitive(WarzonePlatform platform,Player p,World world){
        if(platform==null||world==null||p==null)return false;
        try{
            if(platform.isWarzoneWorld(world)||platform.activeMode(p).isPresent())return false;
            var saved=platform.playerStates();
            if(saved==null||saved.hasSnapshot(p)||saved.owner(p).isPresent())return false;
            var modes=platform.modes();
            var names=new HashSet<String>();
            if(modes==null||modes.isEmpty())return false;
            for(var mode:modes){
                var id=mode.id();
                if(id==null||id.isBlank()||!names.add(id)||mode.ownsWorld(world)||mode.isActive(p))return false;
            }
            return true;
        }catch(RuntimeException|LinkageError unsafe){return false;}
    }
    static String material(ItemStack it){
        if(it==null||it.isEmpty()||it.getMaxStackSize()<2
            ||!(it.getItem() instanceof BlockItem bi)||bi.getBlock() instanceof EntityBlock
            ||!ItemStack.isSameItemSameComponents(it,new ItemStack(it.getItem())))return null;
        var block=BuiltInRegistries.BLOCK.getKey(bi.getBlock());
        return "minecraft".equals(block.getNamespace())?block.toString():null;
    }
    private static boolean unchanged(WearSwap.Slots slots,List<ItemStack> image){
        for(int i=0;i<WearSwap.SIZE;i++)if(!ItemStack.matches(image.get(i),slots.get(i)))return false;
        return true;
    }
    /** Restore only a value this exact transaction may have written. */
    private static boolean restore(WearSwap.Slots slots,int at,ItemStack old,ItemStack written){
        try{
            var now=slots.get(at);
            if(ItemStack.matches(now,old))return true;
            if(!ItemStack.matches(now,written))return false;
            slots.put(at,old.copy());
            return ItemStack.matches(slots.get(at),old);
        }catch(RuntimeException|LinkageError denied){return false;}
    }


    private record Source(ItemStack root,ItemStack inner,NmsMenuData.Bag bag,boolean fused) {}
    private record Pick(int slot,Source source,List<ItemStack> next,int count) {}
    /** Result identifies no bag or contents to the client; the real slot is the only positive acknowledgement. */
    static Result take(BackpackEngine engine,ArmorFusion fusion,UUID owner,WearSwap.Slots slots,ItemStack prototype,BooleanSupplier guard){
        try{
            if(material(prototype)==null||!slots.ready()||!mayTransfer(slots,prototype)||!guard.getAsBoolean()||!engine.canDress(owner))
                return Result.UNCHANGED;
            var before=new ArrayList<ItemStack>(WearSwap.SIZE);
            var ids=new HashSet<UUID>();
            var sources=new Source[WearSwap.SIZE];
            int dest=-1;
            for(int i=0;i<WearSwap.SIZE;i++){
                var it=slots.get(i).copy();before.add(it);
                // The verified stock printer matches by item (not components).
                if(i<36&&!it.isEmpty()&&it.is(prototype.getItem()))return Result.UNCHANGED;
                if(i<9&&dest<0&&it.isEmpty())dest=i;
                boolean fused=ArmorFusion.isFused(it);
                var inner=fused?fusion.bag(it):it;
                if(!NmsMenuData.mightBeBackpack(inner)){
                    if(fused)return Result.UNCHANGED;
                    continue;
                }
                var bag=NmsMenuData.read(inner);
                if(!ids.add(bag.instance()))return Result.UNCHANGED;
                sources[i]=new Source(it,inner,bag,fused);
            }
            if(dest<0)return Result.UNCHANGED;
            Pick pick=null;
            for(int i=0;i<WearSwap.SIZE;i++){
                if(i>=36&&i!=WearSwap.CHEST)continue;
                var source=sources[i];
                if(source==null||source.fused()&&i!=WearSwap.CHEST)continue;
                var bag=source.bag();
                if(!owner.equals(bag.owner())||!engine.permitsPassive(bag.instance()))continue;
                if(i==WearSwap.CHEST&&!source.fused()&&(!source.root().has(DataComponents.EQUIPPABLE)
                        ||!Objects.equals(source.root().get(DataComponents.EQUIPPABLE),
                            NmsMenuData.dress(source.root().copy(),bag.profile().tier()).get(DataComponents.EQUIPPABLE))))
                    return Result.UNCHANGED;
                var next=new ArrayList<>(bag.slots());
                int left=Math.min(MAX_MOVE,prototype.getMaxStackSize()),requested=left;
                for(int j=0;j<next.size()&&left>0;j++){
                    if(bag.profile().locked().contains(j)||bag.profile().remembered().containsKey(j))continue;
                    var content=next.get(j);
                    if(content.isEmpty()||!ItemStack.isSameItemSameComponents(content,prototype))continue;
                    int n=Math.min(left,content.getCount());
                    next.set(j,content.copyWithCount(content.getCount()-n));left-=n;
                }
                if(left==requested)continue;
                pick=new Pick(i,source,next,requested-left);
                break; // Source is one owned canonical root. A later request can use a different bag.
            }
            if(pick==null)return Result.UNCHANGED;
            var selected=pick.source();
            engine.checkCraftRoot(selected.inner(),owner);
            var output=prototype.copyWithCount(pick.count());
            var updatedInner=NmsMenuData.reencode(selected.inner(),Math.incrementExact(selected.bag().revision()),pick.next());
            engine.checkCraftRoot(updatedInner,owner);
            var remainder=selected.fused()?fusion.replaceBag(selected.root(),selected.inner(),updatedInner):updatedInner;
            if(selected.fused()&&(!ItemStack.matches(fusion.bag(remainder),updatedInner)
                    ||!ItemStack.matches(fusion.armor(selected.root()),fusion.armor(remainder))))
                return Result.UNCHANGED;
            if(!Objects.equals(selected.root().get(DataComponents.EQUIPPABLE),remainder.get(DataComponents.EQUIPPABLE))
                ||!guard.getAsBoolean()||!slots.ready()||!engine.canDress(owner)
                ||!engine.permitsPassive(selected.bag().instance())||!unchanged(slots,before))return Result.UNCHANGED;
            final int source=pick.slot();
            boolean destinationAttempt=false;
            try{
                slots.put(source,remainder.copy());
                if(!ItemStack.matches(slots.get(source),remainder)||!slots.get(dest).isEmpty())
                    throw new IllegalStateException("source or empty destination changed");
                destinationAttempt=true;
                slots.put(dest,output.copy());
                var after=new ArrayList<>(before);after.set(source,remainder);after.set(dest,output);
                if(!unchanged(slots,after))throw new IllegalStateException("readback");
                return Result.APPLIED;
            }catch(RuntimeException|LinkageError unknown){
                try{
                    boolean noDestination=destinationAttempt?restore(slots,dest,ItemStack.EMPTY,output):slots.get(dest).isEmpty();
                    if(noDestination&&restore(slots,source,selected.root(),remainder)&&unchanged(slots,before))return Result.UNCHANGED;
                }catch(RuntimeException|LinkageError recoveryFailure){/* quarantine below */}
                engine.freezeWear(selected.bag().instance());
                return Result.QUARANTINED;
            }
        }catch(RuntimeException|LinkageError unknown){return Result.UNCHANGED;}
    }
}

