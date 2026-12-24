package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import java.util.*;
import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerItemBreakEvent;
import org.bukkit.inventory.*;

/** Directly uses the same Paper PlayerItemBreakEvent, CraftItemStack mirror and NMS damage primitives as the listener. */
public final class ArmorBreakChecks {
    static int checks;
    static void check(boolean v,String msg){checks++;if(!v)throw new AssertionError(msg);}
    private static final class TestSlots implements FusionProtection.Slots{
        final ItemStack[] s=new ItemStack[41];int fail=-1;boolean after;
        TestSlots(){Arrays.fill(s,ItemStack.EMPTY);}
        public int size(){return s.length;}
        public ItemStack at(int n){return s[n];}
        public void set(int n,ItemStack i){if(n==fail&&!after){fail=-1;throw new IllegalStateException("prewrite");}
            s[n]=i;if(n==fail){fail=-1;throw new IllegalStateException("postwrite");}}
    }
    private static PlayerItemBreakEvent event(Player p,ItemStack item){return new PlayerItemBreakEvent(p,CraftItemStack.asBukkitMirror(item));}
    private static int loose(TestSlots s,ItemStack bag){return (int)Arrays.stream(s.s).filter(i->ItemStack.matches(i,bag)).count();}
    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> cls,java.lang.reflect.InvocationHandler h){
        return (T)Proxy.newProxyInstance(cls.getClassLoader(),new Class[]{cls},h);
    }
    private static Inventory inv(InventoryType type,Class<? extends Inventory> c,org.bukkit.inventory.ItemStack... items){
        return proxy(c,(o,m,args)->switch(m.getName()){
            case "getType"->type;case "getSize"->items.length;case "getItem"->items[(int)args[0]];case "getMatrix"->items;
            case "getInputTemplate"->items[0];case "getInputEquipment"->items[1]; case "getInputMineral"->items[2];
            default->throw new UnsupportedOperationException(m.getName());
        });
    }
    public static void main(String[] args){
        var report=System.out;SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var codec=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,lookup));
        var fusion=new ArmorFusion(codec);
        var player=proxy(Player.class,(o,m,a)->null);
        for(var tier:MenuRules.Tier.values()){
            var id=UUID.randomUUID();var bag=NmsMenuData.create(tier,UUID.randomUUID(),id);
            var content=new ArrayList<>(NmsMenuData.read(bag).slots()); content.set(0,new ItemStack(Items.DIAMOND,17));content.set(content.size()-1,new ItemStack(Items.CHEST,25));
            bag=NmsMenuData.reencode(bag,1,content);
            var armor=new ItemStack(ArmorFusion.material(tier));var shell=fusion.combine(armor,bag);
            var slots=new TestSlots();
            var place=38;slots.s[place]=shell;var e=event(player,shell);
            shell.setDamageValue(shell.getMaxDamage()-1);
            check(FusionProtection.release(fusion,e,slots)<0&&slots.at(place)==shell,"not a final break");
            shell.setDamageValue(shell.getMaxDamage());
            check(FusionProtection.release(fusion,event(player,shell.copy()),slots)<0,"does not return from detached item");
            check(FusionProtection.release(fusion,e,slots)==0&&slots.at(place).isEmpty()&&ItemStack.matches(bag,slots.at(0)),"chest restores exact filled bag into storage");
            check(FusionProtection.release(fusion,e,slots)<0&&loose(slots,bag)==1,"same break event cannot return a second bag");
            shell.shrink(1);check(shell.isEmpty()&&loose(slots,bag)==1,"vanilla shrink consumes shell only");

            for(int at:new int[]{8,38,40}){
                slots=new TestSlots();for(int n=0;n<36;n++)slots.s[n]=new ItemStack(Items.STONE,64);
                shell=fusion.combine(armor,bag);shell.setDamageValue(shell.getMaxDamage());slots.s[at]=shell;
                check(FusionProtection.release(fusion,event(player,shell),slots)==at,"full inventory retains exact same physical slot");
                shell.shrink(1);check(slots.s[at].getCount()==1&&loose(slots,bag)==1&&ItemStack.matches(slots.at(at),bag),"no loss in full inventory or offhand");
            }
            for(boolean after:new boolean[]{false,true}){
                slots=new TestSlots();slots.fail=0;slots.after=after;shell=fusion.combine(armor,bag);shell.setDamageValue(shell.getMaxDamage());slots.s[38]=shell;
                int result=FusionProtection.release(fusion,event(player,shell),slots);
                check(result==(after?0:38)&&loose(slots,bag)==1,"single owned bag if optional transfer setter throws");
            }
            var b=CraftItemStack.asBukkitMirror(fusion.combine(armor,bag));var loose=CraftItemStack.asBukkitMirror(bag);
            var plain=CraftItemStack.asBukkitMirror(armor); var ore=CraftItemStack.asBukkitMirror(new ItemStack(Items.IRON_INGOT));
            check(FusionProtection.protectCreative(b)&&FusionProtection.protectCreative(loose)&&!FusionProtection.protectCreative(plain),"creative guards limited to bag-bearing stacks");
            check(FusionProtection.protectedWork(inv(InventoryType.ANVIL,Inventory.class,b,null,null))
                &&!FusionProtection.protectedWork(inv(InventoryType.ANVIL,Inventory.class,plain,null,null)),"ordinary anvil unchanged");
            check(FusionProtection.protectedWork(inv(InventoryType.GRINDSTONE,Inventory.class,null,b,null)),"grindstone safe");
            check(FusionProtection.protectedWork(inv(InventoryType.WORKBENCH,CraftingInventory.class,b,plain)),"vanilla repair recipe cannot consume carrier");
            check(!FusionProtection.protectedWork(inv(InventoryType.WORKBENCH,CraftingInventory.class,loose,plain)),"legitimate first-time fusion left to recipe handler");
            check(FusionProtection.protectedWork(inv(InventoryType.SMITHING,SmithingInventory.class,ore,b,ore,null)),"vanilla smithing modification denied");
            check(!FusionProtection.protectedWork(inv(InventoryType.SMITHING,SmithingInventory.class,null,b,null,null)),"valid split shape left to fusion recipe handler");
        }
        report.println("ARMOR_BREAK_CHECKS_OK assertions="+checks);
    }
}
