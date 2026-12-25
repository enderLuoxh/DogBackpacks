package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.inventory.CraftInventoryPlayer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.mvplugins.multiverse.inventories.profile.data.ProfileDataSnapshot;
import org.mvplugins.multiverse.inventories.share.Sharables;

/** Only detached, synthetic equipment. Real b273 inventory setters + installed plugin endpoints. */
public final class EquipmentRestore152Checks {
    static final UUID SYNTHETIC=new UUID(0,152);
    static final int HEAD=39,CHEST=38,OFF=40,HAND=0;
    static int checks;
    static final java.io.PrintStream report=System.out;
    static void ck(boolean b,String m){if(!b)throw new AssertionError(m);checks++;}

    static final class DetachedInventory extends Inventory {
        DetachedInventory(){super(null,new EntityEquipment());}
        @Override public InventoryHolder getOwner(){return null;}
    }
    static CraftInventoryPlayer inventory(){return new CraftInventoryPlayer(new DetachedInventory());}
    static net.minecraft.world.entity.player.Inventory raw(CraftInventoryPlayer i){return i.getInventory();}
    static Player detached(CraftInventoryPlayer inventory){
        return (Player)Proxy.newProxyInstance(Player.class.getClassLoader(),new Class<?>[]{Player.class},(self,m,args)->{
            return switch(m.getName()){
                case "getInventory" -> inventory;
                case "getGameMode" -> GameMode.SURVIVAL;
                case "getActivePotionEffects" -> List.of();
                case "getHealth" -> 20d;
                case "getFoodLevel" -> 20;
                case "getUniqueId" -> SYNTHETIC;
                case "getName" -> "OfflineFixture";
                case "toString" -> "OfflineFixture";
                case "hashCode" -> System.identityHashCode(self);
                case "equals" -> self==args[0];
                default -> {
                    Class<?> t=m.getReturnType();
                    if(t==boolean.class)yield false;
                    if(t==int.class)yield 0;
                    if(t==float.class)yield 0f;
                    if(t==double.class)yield 0d;
                    if(t==long.class)yield 0L;
                    yield null;
                }
            };
        });
    }
    static Method method(Class<?> c,String n,Class<?>... a)throws Exception{
        var m=c.getDeclaredMethod(n,a);m.setAccessible(true);return m;
    }

    static void roundTripMv(CraftInventoryPlayer baseline,CraftInventoryPlayer target)throws Exception{
        var model=new ProfileDataSnapshot();
        var from=detached(baseline);var to=detached(target);
        Sharables.INVENTORY.getHandler().updateProfile(model,from);
        Sharables.ARMOR.getHandler().updateProfile(model,from);
        Sharables.OFF_HAND.getHandler().updateProfile(model,from);
        ck(model.get(Sharables.INVENTORY).length==36,"Multiverse stores 36 non-equipment slots");
        ck(model.get(Sharables.ARMOR).length==4,"Multiverse has separate armor array");
        ck(Sharables.INVENTORY.getHandler().updatePlayer(to,model),"Multiverse storage read");
        ck(Sharables.ARMOR.getHandler().updatePlayer(to,model),"Multiverse armor read");
        // Null native offhand has no persisted item; native fallback clears it instead of borrowing a chest stack.
        boolean off=Sharables.OFF_HAND.getHandler().updatePlayer(to,model);
        ck(off==(model.get(Sharables.OFF_HAND)!=null),"Multiverse native offhand source status");
    }

    static void roundTripWarzone(CraftInventoryPlayer baseline,CraftInventoryPlayer target)throws Exception{
        var c=Class.forName("cn.dogserver.warzone.extract.PlayerSnapshot");
        var snapshot=method(c,"capture",Player.class).invoke(null,detached(baseline));
        var tree=new YamlConfiguration();
        method(c,"write",YamlConfiguration.class,String.class).invoke(snapshot,tree,"fixture");
        // Captured/parsed through production plugin's own typed keys, but deliberately no durable file write.
        var restored=method(c,"read",YamlConfiguration.class,String.class).invoke(null,tree,"fixture");
        ck(restored!=null,"Warzone native snapshot read");
        method(c,"restore",Player.class).invoke(restored,detached(target));
    }

    static void roundTripSaturday(CraftInventoryPlayer baseline,CraftInventoryPlayer target)throws Exception{
        var type=Class.forName("cn.dogserver.saturday.SaturdayGames");
        var kit=Class.forName("cn.dogserver.saturday.SaturdayGames$Kit");
        var a=org.bukkit.inventory.ItemStack[].class;
        var c=kit.getDeclaredConstructor(a,a,a);c.setAccessible(true);
        var snapshot=c.newInstance(baseline.getContents(),baseline.getArmorContents(),baseline.getExtraContents());
        method(type,"applyKit",Player.class,kit).invoke(null,detached(target),snapshot);
    }

    static void roundTripRollback(CraftInventoryPlayer baseline,CraftInventoryPlayer target)throws Exception{
        var type=Class.forName("me.danjono.inventoryrollback.listeners.ClickGUI$2");
        var inv=detached(target);
        // On modern versions IRP queues lambda$run$0; the extra four-slot lambda is pre-1.9 only.
        method(type,"lambda$run$0",Player.class,org.bukkit.inventory.ItemStack[].class)
                .invoke(null,inv,baseline.getContents());
    }

    static void measure(CraftInventoryPlayer source,CraftInventoryPlayer target,Map<UUID,Integer> identities,String label){
        var expected=raw(source);var actual=raw(target);
        ck(expected.getContainerSize()==actual.getContainerSize()&&actual.getContainerSize()==43,label+" native size");
        var seen=new HashMap<UUID,Integer>();
        for(int raw=0;raw<actual.getContainerSize();raw++){
            var original=expected.getItem(raw);var restored=actual.getItem(raw);
            ck(ItemStack.matches(original,restored),label+" raw "+raw+" exact component/item preservation");
            if(NmsMenuData.mightBeBackpack(restored)){
                var id=NmsMenuData.projectionHeader(restored).instance();
                ck(seen.put(id,raw)==null,label+" no duplicated instance");
            }
        }
        ck(seen.equals(identities),label+" restore identifies the correct physical slots");
        ck(actual.equipment.get(net.minecraft.world.entity.EquipmentSlot.HEAD)==actual.getItem(HEAD),label+" armor HEAD");
        ck(actual.equipment.get(net.minecraft.world.entity.EquipmentSlot.CHEST)==actual.getItem(CHEST),label+" armor CHEST");
        ck(actual.equipment.get(net.minecraft.world.entity.EquipmentSlot.OFFHAND)==actual.getItem(OFF),label+" offhand equipment");
    }

    interface Restore {void apply(CraftInventoryPlayer source,CraftInventoryPlayer destination)throws Exception;}
    static void exercise(String phase,Restore path){
        if(!Set.of("multiverse","warzone","saturday","rollback","paper").contains(phase))throw new IllegalArgumentException(phase);
        for(var tier:MenuRules.Tier.values()){
            var primaryId=new UUID(0,1000+tier.ordinal());var sameLookId=new UUID(0,2000+tier.ordinal());
            var colors=new NmsMenuData.Tint(0x218ac7,0xeabe12);
            var bag=NmsMenuData.recolor(NmsMenuData.create(tier,SYNTHETIC,primaryId),colors);
            var sameLook=NmsMenuData.recolor(NmsMenuData.create(tier,SYNTHETIC,sameLookId),colors);
            for(int placement:new int[]{HAND,CHEST,OFF,HEAD,100,101}){
                if(placement>=100&&tier!=MenuRules.Tier.NETHERITE)continue;
                var original=inventory();var restoreTo=inventory();
                var in=raw(original);var out=raw(restoreTo);
                in.setItem(HEAD,new ItemStack(Items.IRON_HELMET));in.setItem(OFF,new ItemStack(Items.SHIELD));
                in.setItem(36,new ItemStack(Items.IRON_BOOTS));in.setItem(37,new ItemStack(Items.IRON_LEGGINGS));
                // 100 is a single chest bag and a genuinely separate same-appearance offhand bag.
                // 101 proves a normal null offhand source clears an occupied destination.
                int actual=placement>=100?CHEST:placement;
                in.setItem(actual,bag.copy());
                if(placement==100)in.setItem(OFF,sameLook.copy());
                if(placement==101)in.setItem(OFF,ItemStack.EMPTY);
                // A different stale previously worn piece must be replaced, not copied into another equipment slot.
                out.setItem(HEAD,new ItemStack(Items.DIAMOND_HELMET));out.setItem(CHEST,new ItemStack(Items.IRON_CHESTPLATE));
                out.setItem(OFF,new ItemStack(Items.TORCH));out.setItem(HAND,new ItemStack(Items.STICK));
                try {path.apply(original,restoreTo);}catch(Exception e){throw new IllegalStateException(phase+" "+tier+" "+placement,e);}
                var expected=placement==100?Map.of(primaryId,actual,sameLookId,OFF):Map.of(primaryId,actual);
                measure(original,restoreTo,expected,phase+" "+tier+" "+placement);
            }
        }
        report.println("DBP_EQUIP_RESTORE_"+phase.toUpperCase(Locale.ROOT)+"_PASS assertions="+checks+
            " no_world_no_player_files=true");
    }

    public static void main(String[] args){
        ck(args.length==1&&Bukkit.getServer()==null,"detached JVM only");
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var lookup=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup)
            .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        NmsMenuData.models(true);
        try {
            switch(args[0]){
                case "paper" -> exercise("paper",(src,dst)->dst.setContents(src.getContents()));
                case "multiverse" -> exercise("multiverse",EquipmentRestore152Checks::roundTripMv);
                case "warzone" -> exercise("warzone",EquipmentRestore152Checks::roundTripWarzone);
                case "saturday" -> exercise("saturday",EquipmentRestore152Checks::roundTripSaturday);
                case "rollback" -> exercise("rollback",EquipmentRestore152Checks::roundTripRollback);
                default -> throw new IllegalArgumentException("unknown fixture");
            }
        } finally {NmsMenuData.models(false);}
    }
}
