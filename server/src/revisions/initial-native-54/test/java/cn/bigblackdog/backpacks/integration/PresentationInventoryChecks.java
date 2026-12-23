package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.*;
import java.net.*;import java.nio.file.*;import java.util.*;
import net.minecraft.SharedConstants;import net.minecraft.core.RegistryAccess;import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.*;import net.minecraft.network.chat.*;import net.minecraft.resources.RegistryOps;import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;import net.minecraft.world.item.component.*;
import org.bukkit.craftbukkit.CraftRegistry;

public final class PresentationInventoryChecks {
    static int count;static void ok(boolean v,String what){if(!v)throw new AssertionError(what);count++;}
    static ItemStack air(){return ItemStack.EMPTY;}
    static final class Port implements CreativeBagMoves.Slots {
        final ItemStack[] inv=new ItemStack[43];ItemStack cursor=air();boolean ready=true,gate=true;int fail=-1,writes;
        Port(){Arrays.fill(inv,air());}public boolean ready(){return ready;}public boolean allowed(int a,int b,ItemStack x,ItemStack y){return gate;}
        public int size(){return inv.length;}public ItemStack get(int i){return i<0?cursor:inv[i];}
        public void put(int i,ItemStack v){if(i<0)cursor=v;else inv[i]=v;if(++writes==fail)throw new IllegalStateException("interrupted write");}
        long matches(ItemStack wanted){return Arrays.stream(inv).filter(i->ItemStack.matches(i,wanted)).count()+(ItemStack.matches(cursor,wanted)?1:0);}
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var server=VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(server).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        var ops=RegistryOps.create(NbtOps.INSTANCE,server);var nbt=new BackpackNbt(ops);var seed=new byte[32];new java.security.SecureRandom().nextBytes(seed);
        var fusion=new ArmorFusion(nbt,seed);var engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,i->false,()->true,(i,t)->false);
        var moves=new CreativeBagMoves(engine,fusion);
        var file=Path.of(System.getProperty("dogbackpacks.legacy31"));ok(Files.isRegularFile(file),"frozen .31 reference present");
        try(var legacy=new URLClassLoader(new URL[]{file.toUri().toURL()},PresentationInventoryChecks.class.getClassLoader()){
            @Override protected synchronized Class<?> loadClass(String n,boolean resolve)throws ClassNotFoundException{
                if(!n.startsWith("cn.bigblackdog.backpacks."))return super.loadClass(n,resolve);
                var c=findLoadedClass(n);if(c==null)c=findClass(n);if(resolve)resolveClass(c);return c;
            } }){
            var nClass=legacy.loadClass("cn.bigblackdog.backpacks.integration.BackpackNbt");var oldNbt=nClass.getConstructor(RegistryOps.class).newInstance(ops);
            var ac=legacy.loadClass("cn.bigblackdog.backpacks.integration.ArmorFusion");var create=ac.getDeclaredConstructor(nClass,byte[].class);create.setAccessible(true);
            var old=create.newInstance(oldNbt,seed);var oldCombine=ac.getMethod("combine",ItemStack.class,ItemStack.class);var oldRead=ac.getMethod("bag",ItemStack.class);
            for(var tier:MenuRules.Tier.values()){
                UUID actor=UUID.randomUUID();var bag=NmsMenuData.create(tier,actor,UUID.randomUUID());
                var oldTier=legacy.loadClass("cn.bigblackdog.backpacks.menu.MenuRules$Tier");var legacyItem=(ItemStack)legacy.loadClass("cn.bigblackdog.backpacks.menu.NmsMenuData").getMethod("create",oldTier,UUID.class,UUID.class).invoke(null,oldTier.getMethod("valueOf",String.class).invoke(null,tier.name()),actor,UUID.randomUUID());
                ok(!legacyItem.has(DataComponents.EQUIPPABLE),"actual legacy standalone bag is not natively slottable");var nativeItem=NmsMenuData.dress(legacyItem.copy(),tier);var gear=nativeItem.get(DataComponents.EQUIPPABLE);ok(gear!=null&&gear.slot()==net.minecraft.world.entity.EquipmentSlot.CHEST&&!gear.damageOnHurt()&&!gear.dispensable()&&!gear.swappable()&&!gear.equipOnInteract(),"six tiers can be dragged to real armor slot, no damage and regular right-click is never equip");nativeItem.remove(DataComponents.EQUIPPABLE);ok(ItemStack.matches(legacyItem,nativeItem),"legacy repair changes only wearable capability");
                var contents=new ArrayList<ItemStack>(Collections.nCopies(tier.slots,air()));contents.set(0,new ItemStack(Items.STONE,19));
                bag=NmsMenuData.reencode(bag,1,contents);
                var armor=new ItemStack(ArmorFusion.material(tier));armor.setDamageValue(11);
                for(int variant=0;variant<5;variant++){
                    var piece=armor.copy();
                    if(variant==1){piece.set(DataComponents.CUSTOM_NAME,Component.literal("纪念胸甲").withStyle(net.minecraft.ChatFormatting.GOLD));
                        piece.set(DataComponents.LORE,new ItemLore(List.of(Component.literal("原来的说明"))));}
                    if(variant==2){piece.set(DataComponents.ITEM_NAME,Component.literal("护具"));piece.set(DataComponents.LORE,ItemLore.EMPTY);}
                    if(variant==3){var custom=new CompoundTag();custom.putString(FusionLabel.AUX,"preexisting metadata");piece.set(DataComponents.CUSTOM_DATA,CustomData.of(custom));
                        piece.set(DataComponents.LORE,new ItemLore(Collections.nCopies(ItemLore.MAX_LINES,Component.literal("原设定"))));}
                    if(variant==4){piece.remove(DataComponents.ITEM_NAME);piece.remove(DataComponents.LORE);}
                    var oldItem=(ItemStack)oldCombine.invoke(old,piece,bag);var oldSave=nbt.decodeItem(nbt.itemTag(oldItem));
                    ok(fusion.needsLabel(oldSave)&&ItemStack.matches(fusion.bag(oldSave),bag),"real .31 artifact readable");
                    var migrated=fusion.refreshLabel(oldSave);var freshly=fusion.combine(piece,bag);
                    ok(ItemStack.matches(migrated,freshly)&&!fusion.needsLabel(migrated)&&ItemStack.matches(migrated,fusion.refreshLabel(migrated)),"migration and issue match; no extra badge");
                    var persisted=nbt.decodeItem(nbt.itemTag(migrated));var parts=fusion.split(persisted);
                    ok(ItemStack.matches(parts.bag(),bag)&&ItemStack.matches(parts.armor(),piece),"exact name, lore, original data/durability and contents on split");
                    ok(ItemStack.matches((ItemStack)oldRead.invoke(old,migrated),bag),"old codec still recognizes persisted inventory");
                    var visible=migrated.getHoverName().getString();
                    ok(variant==1?visible.equals("纪念胸甲"):visible.endsWith("（背包）"),"distinct display while honoring custom name");
                    var first=migrated.get(DataComponents.LORE).lines().getFirst();ok(first.getString().contains("已装配"+tier.label),"short tier-accurate badge");
                    if(variant!=3)ok(Objects.equals(first.getStyle().getColor(),TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.GRAY)),"gray helper");
                    var update=NmsMenuData.reencode(bag,2,contents);var replaced=fusion.replaceBag(migrated,bag,update);
                    ok(ItemStack.matches(fusion.armor(replaced),piece)&&ItemStack.matches(fusion.bag(replaced),update),"no recursive label on revision");
                    var later=migrated.copy();later.set(DataComponents.CUSTOM_NAME,Component.literal("改名后"));later.setDamageValue(17);
                    var restored=fusion.armor(later);ok(restored.getDamageValue()==17&&restored.getCustomName().getString().equals("改名后"),"later armor changes preserved");
                }
                for(var item:List.of(bag,fusion.combine(armor,bag))){
                    boolean fused=ArmorFusion.isFused(item);var p=new Port();p.inv[9]=item.copy();
                    ok(moves.route(actor,p,9,air())==CreativeBagMoves.Result.ACCEPT&&p.inv[9].isEmpty()&&ItemStack.matches(p.cursor,item)&&p.matches(item)==1,"pickup to authoritative cursor");
                    ok(moves.route(actor,p,43,item)==CreativeBagMoves.Result.ACCEPT&&p.cursor.isEmpty()&&ItemStack.matches(p.inv[7],item)&&p.matches(item)==1,"cursor placement hotbar");
                    ok(moves.route(actor,p,43,air())==CreativeBagMoves.Result.ACCEPT&&p.matches(item)==1,"pickup hotbar");
                    if(fused){ok(moves.route(actor,p,6,item)==CreativeBagMoves.Result.ACCEPT&&ItemStack.matches(p.inv[38],item)&&p.cursor.isEmpty()&&p.matches(item)==1,"direct own armor slot equip");
                        ok(moves.route(actor,p,6,air())==CreativeBagMoves.Result.ACCEPT&&ItemStack.matches(p.cursor,item)&&p.inv[38].isEmpty()&&p.matches(item)==1,"direct armor slot to mouse");}
                    else {ok(moves.route(actor,p,6,item)==CreativeBagMoves.Result.ACCEPT&&ItemStack.matches(p.inv[38],item)&&p.cursor.isEmpty()&&p.matches(item)==1,"standalone bag equips in real chest");ok(moves.route(actor,p,6,air())==CreativeBagMoves.Result.ACCEPT&&ItemStack.matches(p.cursor,item)&&p.inv[38].isEmpty()&&p.matches(item)==1,"standalone chest to cursor");}
                    p.inv[15]=new ItemStack(Items.APPLE,3);ok(moves.route(actor,p,15,item)==CreativeBagMoves.Result.ACCEPT&&p.cursor.is(Items.APPLE)&&p.cursor.getCount()==3&&p.matches(item)==1,"swap with regular stack");
                    // Native acknowledgement should not create a second item, even in addition-style creative mode.
                    ok(moves.route(actor,p,15,item)==CreativeBagMoves.Result.ACCEPT&&p.matches(item)==1,"repeat confirmation idempotent");
                    p.inv[16]=new ItemStack(Items.APPLE,4);ok(moves.route(actor,p,16,new ItemStack(Items.APPLE,5))==CreativeBagMoves.Result.ACCEPT&&p.inv[16].getCount()==5&&p.cursor.getCount()==2,"displaced stack partly merged into matching inventory");
                    ok(moves.route(actor,p,17,new ItemStack(Items.APPLE,2))==CreativeBagMoves.Result.ACCEPT&&p.inv[17].getCount()==2&&p.cursor.isEmpty()&&p.matches(item)==1,"all displaced items placed once; native cursor clears");
                    ok(moves.route(actor,p,18,new ItemStack(Items.STONE))==CreativeBagMoves.Result.PASS,"ordinary creative inventory untouched after cursor release");
                    p=new Port();p.inv[2]=item.copy();ok(moves.route(actor,p,21,item)==CreativeBagMoves.Result.ACCEPT&&p.inv[2].isEmpty()&&p.matches(item)==1,"destination-first transfer only from an existing stack");
                    p=new Port();ok(moves.route(actor,p,21,item)==CreativeBagMoves.Result.DENY&&p.matches(item)==0,"missing real source untouched");
                    for(int fault:new int[]{1,2}){p=new Port();p.inv[2]=item.copy();p.fail=fault;ok(moves.route(actor,p,21,item)==CreativeBagMoves.Result.DENY&&ItemStack.matches(p.inv[2],item)&&p.inv[21].isEmpty()&&p.matches(item)==1,"interrupted move restored");}
                    p=new Port();p.inv[2]=item.copy();p.gate=false;
                    ok(moves.route(actor,p,21,item)==CreativeBagMoves.Result.DENY&&p.matches(item)==1,"cancelled route unchanged");
                }
            }
        }
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8).println("FUSION_PRESENTATION_INVENTORY_CHECKS_OK "+count);
    }
}
