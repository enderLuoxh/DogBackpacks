package cn.bigblackdog.backpacks.menu;

import static cn.bigblackdog.backpacks.menu.MenuRules.Action.*;
import static cn.bigblackdog.backpacks.menu.MenuRules.Filter.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import org.bukkit.event.inventory.ClickType;

public final class MenuChecks {
    private static int passed;
    private record Stack(String key,int count,int max,String variant) {}
    private static final Stack EMPTY=new Stack("air",0,64,"");
    private static Stack item(String key,int n) { return new Stack("minecraft:"+key,n,64,""); }
    private static List<Stack> blank(int n) { return new ArrayList<>(Collections.nCopies(n,EMPTY)); }
    private static final MenuRules<Stack> RULES=new MenuRules<>(new MenuRules.Items<>() {
        public Stack empty(){return EMPTY;}
        public boolean empty(Stack s){return s.count==0;}
        public int count(Stack s){return s.count;}
        public int max(Stack s){return s.max;}
        public boolean same(Stack a,Stack b){return a.key.equals(b.key)&&a.variant.equals(b.variant);}
        public Stack count(Stack s,int n){return new Stack(s.key,n,s.max,s.variant);}
        public String key(Stack s){return s.key;}
        public boolean storable(Stack s){return !s.key.endsWith(":nested")&&!s.key.endsWith(":clock");}
        public boolean upgrade(Stack s,MenuRules.Tier next){return s.key.endsWith(":upgrade");}
        public MenuRules.Color dye(Stack s){return s.key.endsWith(":blue_dye")?MenuRules.Color.BLUE:null;}
    });
    private static void check(String name,boolean result) {
        if (!result) throw new AssertionError(name);
        passed++;
        System.out.println("PASS "+name);
    }
    private static MenuRules.Request request(MenuRules.Action a,int s) {return new MenuRules.Request(a,s,false,ALL,"");}
    public static void main(String[] ignored) {
        testModel(); testScreen(); testUpgradeGuide(); testNms();
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8).println(passed+" menu checks passed. No server started.");
    }
    private static void testModel() {
        var bag=blank(27); var inv=blank(36);
        bag.set(1,item("stone",60)); bag.set(2,item("apple",1)); bag.set(5,item("oak_log",4));
        inv.set(1,item("stone",10)); inv.set(2,item("apple",2)); inv.set(3,item("nested",1));
        inv.set(4,item("clock",1)); inv.set(5,item("sand",4)); inv.set(6,item("upgrade",5));
        inv.set(7,item("blue_dye",2));
        var meta=new MenuRules.Profile(MenuRules.Tier.LEATHER,MenuRules.Color.UNDYED,Set.of(2),Map.of(3,"minecraft:stone",5,"minecraft:oak_log"));
        var state=new MenuRules.Snapshot<>(0,0,meta,bag,inv);
        var out=RULES.plan(state,new MenuRules.Request(STORE_ALL,-1,false,EXISTING,"stone")).proposed();
        check("filtered storage merges and prioritizes remembered slot",out.bag().get(1).count==64 && out.bag().get(3).count==6 && out.player().get(1)==EMPTY);
        check("detached transaction does not mutate its input",state.bag().get(1).count==60 && state.player().get(1).count==10);
        check("filters ignore other matches",out.player().get(2).count==2 && out.player().get(5).count==4);
        check("clock and nested bag don't move",!RULES.plan(state,request(DEPOSIT,3)).changed() && !RULES.plan(state,request(DEPOSIT,4)).changed());
        check("held and out-of-range indexes don't move",!RULES.plan(state,request(DEPOSIT,0)).changed()&&!RULES.plan(state,request(TAKE,27)).changed());
        check("locked items cannot be taken",!RULES.plan(state,request(TAKE,2)).changed());
        var restock=RULES.plan(state,new MenuRules.Request(RESTOCK,-1,false,ALL,"stone"));
        check("restock tops up an existing stack without adding an empty player slot",restock.moved()==54 && restock.proposed().player().get(1).count==64 && restock.proposed().player().get(8)==EMPTY);
        check("restock does not touch locked stacks",restock.proposed().bag().get(2).count==1);
        var sorted=RULES.plan(state,request(SORT,-1)).proposed();
        check("sort compacts only unreserved slots",sorted.bag().get(0).count==60 && sorted.bag().get(2).count==1 && sorted.bag().get(5).count==4 && sorted.bag().get(3)==EMPTY);
        check("locked and remembered toggles work",!RULES.plan(state,request(LOCK,2)).proposed().profile().locked().contains(2)
                && !RULES.plan(state,request(REMEMBER,5)).proposed().profile().remembered().containsKey(5));
        check("remember empty unset slot does nothing",!RULES.plan(state,request(REMEMBER,7)).changed());
        var expanded=RULES.plan(state,request(UPGRADE,6)).proposed();
        check("leather to copper consumes one and preserves layout",expanded.profile().tier()==MenuRules.Tier.COPPER
                && expanded.bag().size()==36 && expanded.bag().get(5).count==4 && expanded.player().get(6).count==4);
        var step=expanded;
        for (int target : new int[]{45,54,63,81}) {
            step=RULES.plan(step,request(UPGRADE,6)).proposed();
            check("sequential upgrades reach exactly "+target,step.bag().size()==target && step.bag().get(5).count==4);
        }
        var large=step;
        check("netherite stops at 81 slots and never consumes an extra",large.profile().tier()==MenuRules.Tier.NETHERITE
                && large.revision()==5 && !RULES.plan(large,request(UPGRADE,7)).changed());
        var dyed=RULES.plan(large,request(DYE,7)).proposed();
        check("dye consumes one and can't charge for same color twice",dyed.profile().color()==MenuRules.Color.BLUE
                && dyed.player().get(7).count==1 && !RULES.plan(dyed,request(DYE,7)).changed());
        var sameSlot=blank(36); sameSlot.set(1,new Stack("minecraft:stone",1,64,"custom"));
        var custom=new MenuRules.Snapshot<>(0,0,meta,bag,sameSlot);
        check("restock uses exact components, not material alone",!RULES.plan(custom,request(RESTOCK,-1)).changed());
    }
    private static void testScreen() {
        var slots=blank(81); slots.set(80,item("oak_log",3)); slots.set(1,item("apple",1));
        var state=new MenuRules.Snapshot<>(1,0,new MenuRules.Profile(MenuRules.Tier.NETHERITE,MenuRules.Color.UNDYED,Set.of(),Map.of()),slots,blank(36));
        var first=MenuScreen.frame(MenuScreen.State.initial(),state,RULES,false);
        check("first page uses 45 storage slots with separate controls",first.cells().get(44).bag()==44 && first.cells().get(48).control()==MenuScreen.Control.SORT);
        var next=MenuScreen.frame(MenuScreen.top(first,46,true).state(),state,RULES,false);
        check("page two keeps authoritative slot indices",next.totalPages()==2 && MenuScreen.top(next,35,true).request().slot()==80);
        check("capacity placeholders never select storage",!MenuScreen.top(next,36,true).hasAction());
        check("slot 47 empty without search entry",first.cells().get(47).control()==null&&!MenuScreen.top(first,47,true).hasAction());
        check("Java and touch can use ordinary click; incompatible click types are blocked",PaperMenuUi.tap(ClickType.LEFT)
                && PaperMenuUi.tap(ClickType.RIGHT) && !PaperMenuUi.tap(ClickType.NUMBER_KEY) && !PaperMenuUi.tap(ClickType.DOUBLE_CLICK)
                && !MenuScreen.top(first,0,false).hasAction());
        var settingsState=MenuScreen.top(first,53,true).state();
        var tools=MenuScreen.frame(settingsState,state,RULES,MenuScreen.Features.NONE);
        check("core labels state exact destination and do not put editing buttons on main",first.cells().get(48).text().equals("整理背包")
            &&first.cells().get(49).text().equals("批量存入背包")&&first.cells().get(50).text().equals("补满物品栏同类")
            &&first.cells().get(51).control()==null&&first.cells().get(52).control()==null);
        check("core routes retain sort/store/restock semantics",MenuScreen.top(first,48,true).request().action()==SORT
            &&MenuScreen.top(first,49,true).request().action()==STORE_ALL&&MenuScreen.top(first,50,true).request().action()==RESTOCK);
        check("restock help describes existing stacks and no empty-slot transfer",PaperMenuUi.details(first,MenuScreen.Control.RESTOCK)
            .stream().anyMatch(x->x.contains("不会占用物品栏空格")));
        check("unavailable record/optional modules have no main or settings affordance",first.cells().get(47).control()==null
            &&tools.cells().get(34).control()==null&&!MenuScreen.top(tools,34,true).hasAction());
        check("advanced settings explain both actions",tools.cells().get(30).text().equals("整理时固定格子")
            &&tools.cells().get(32).text().equals("为同类物品预留格子")
            &&!PaperMenuUi.details(tools,MenuScreen.Control.LOCK).isEmpty()
            &&!PaperMenuUi.details(tools,MenuScreen.Control.MEMORY).isEmpty());
        var lock=MenuScreen.frame(MenuScreen.top(tools,30,true).state(),state,RULES,MenuScreen.Features.NONE);
        var memory=MenuScreen.frame(MenuScreen.top(tools,32,true).state(),state,RULES,MenuScreen.Features.NONE);
        check("edit controls still target same real slot",MenuScreen.top(lock,1,true).request().action()==LOCK
            &&MenuScreen.top(memory,1,true).request().action()==REMEMBER&&MenuScreen.top(memory,1,true).request().slot()==1);
        check("edit mode keeps contextual guidance but not bulk tools, records or bottom item transfer",
            lock.cells().get(49).control()==MenuScreen.Control.MODE_HELP
            &&!MenuScreen.top(lock,49,true).hasAction()&&!MenuScreen.bottom(memory,1,true).hasAction());
        check("both edit modes leave with a visible exit",lock.cells().get(53).control()==MenuScreen.Control.END_EDIT
            &&MenuScreen.top(lock,53,true).state().mode()==MenuScreen.Mode.NORMAL
            &&MenuScreen.top(memory,53,true).state().tab()==MenuScreen.Tab.BAG);
        var discs=new MenuScreen.Features(true,false,false,false,Map.of());
        var bagWithDisc=MenuScreen.frame(MenuScreen.State.initial(),state,RULES,discs);
        var record=MenuScreen.frame(MenuScreen.top(bagWithDisc,47,true).state(),state,RULES,discs);
        check("enabled disc has direct one-tap entry from main",bagWithDisc.cells().get(47).text().equals("随身唱片")
            &&record.state().tab()==MenuScreen.Tab.RECORDS);
        check("record playback entry remains separate from storage",MenuScreen.top(record,16,true).extra()==MenuScreen.Control.RECORD);
        check("record entry names the required vanilla item and continued playback on close",
            PaperMenuUi.details(bagWithDisc,MenuScreen.Control.RECORDS).stream().anyMatch(t->t.contains("原版唱片"))
            &&PaperMenuUi.details(bagWithDisc,MenuScreen.Control.RECORDS).stream().anyMatch(t->t.contains("关界面")));
        var recordSlot=MenuScreen.top(record,17,true);
        check("dedicated record slot is a separate ordinary-tap control",
                recordSlot.extra()==MenuScreen.Control.RECORD_SLOT && recordSlot.hasAction()
                        && !MenuScreen.top(record,17,false).hasAction());
        check("record back returns directly to storage",MenuScreen.top(record,53,true).state().tab()==MenuScreen.Tab.BAG);
        check("losing record capability backs out safely",MenuScreen.frame(record.state(),state,RULES,MenuScreen.Features.NONE)
            .state().tab()==MenuScreen.Tab.BAG);
        var allowPickup=new MenuScreen.Features(false,false,true,true,Map.of(0,"自动拾取"));
        var installedHome=MenuScreen.frame(MenuScreen.State.initial(),state,RULES,allowPickup);
        check("installed upgrade direct link is independent of tier promotion",installedHome.cells().get(52).control()==MenuScreen.Control.EXTRAS && MenuScreen.top(installedHome,52,true).state().tab()==MenuScreen.Tab.EXTRAS);
        var pickups=MenuScreen.frame(new MenuScreen.State(MenuScreen.Tab.EXTRAS,MenuScreen.Mode.NORMAL,0,MenuRules.Filter.ALL),state,RULES,allowPickup);
        check("available pickup alone shows its own switch, no magnet or records",MenuScreen.top(pickups,13,true).extra()==MenuScreen.Control.AUTO_PICKUP
            &&pickups.cells().get(10).control()==null&&pickups.cells().get(16).control()==null);
        var removalOnly=new MenuScreen.Features(false,false,false,false,Map.of(0,"磁铁"));
        var remove=MenuScreen.frame(pickups.state(),state,RULES,removalOnly);
        var inaccessibleGuide=PaperMenuUi.details(remove,MenuScreen.Control.MODULE_SLOT,false);
        check("removal-only module screen does not promise inaccessible recipes",
            inaccessibleGuide.size()==1&&inaccessibleGuide.stream().noneMatch(t->t.contains("空白升级")||t.contains("工作台")));
        var availableGuide=PaperMenuUi.details(pickups,MenuScreen.Control.MODULE_SLOT,true);
        check("actionable pickup guide includes both official layouts and the separate enable step",
            availableGuide.size()==4&&availableGuide.contains("空白升级：工作台四角线、四边铁锭、中心皮革")
            &&availableGuide.contains("拾取升级：上中黏性活塞；中行线、空白升级、线")
            &&availableGuide.contains("底行三格红石粉；装好后点自动拾取开关"));
        check("pickup switch explains native pickup and owned-claim limits",
            PaperMenuUi.details(pickups,MenuScreen.Control.AUTO_PICKUP).stream().anyMatch(t->t.contains("正常捡到"))
            &&PaperMenuUi.details(pickups,MenuScreen.Control.AUTO_PICKUP).stream().anyMatch(t->t.contains("自己允许拾取的领地")));
        check("module entry tells players how to install instead of directing them to chat",
            PaperMenuUi.details(tools,MenuScreen.Control.EXTRAS).equals(List.of("点一个空槽，再点下方物品栏里的升级")));
        check("installed module may be recovered while all placeholders and inactive actions stay hidden",
            remove.cells().get(19).text().equals("取下磁铁")&&remove.cells().get(20).control()==null
            &&remove.cells().get(10).control()==null&&remove.cells().get(13).control()==null);
        check("no module permission means no clickable module area",MenuScreen.frame(pickups.state(),state,RULES,MenuScreen.Features.NONE)
            .state().tab()==MenuScreen.Tab.TOOLS);
        check("old dye button is inert, no dye page or bottom tap",tools.cells().get(16).control()==null && !MenuScreen.top(tools,16,true).hasAction() && !MenuScreen.bottom(tools,8,true).hasAction());
        check("bottom clicked slot stays local",MenuScreen.bottom(first,8,true).request().slot()==8 && !MenuScreen.bottom(first,36,true).hasAction());
        int[][] counts={{27,1},{36,1},{45,2},{54,3},{63,5},{81,7}};
        for (MenuRules.Tier tier : MenuRules.Tier.values()) {
            int[] expected=counts[tier.ordinal()];
            var typed=new MenuRules.Snapshot<>(1,0,new MenuRules.Profile(tier,MenuRules.Color.UNDYED,Set.of(),Map.of()),
                    blank(tier.slots),blank(36));
            var screen=MenuScreen.frame(MenuScreen.State.initial(),typed,RULES,false);
            var settings=MenuScreen.frame(MenuScreen.top(screen,53,true).state(),typed,RULES,false);
            var modules=MenuScreen.frame(new MenuScreen.State(MenuScreen.Tab.EXTRAS,MenuScreen.Mode.NORMAL,0,MenuRules.Filter.ALL),typed,RULES,new MenuScreen.Features(false,false,false,true,Map.of()));
            boolean exact=tier.slots==expected[0] && tier.modules==expected[1] && screen.totalPages()==(tier.slots+44)/45;
            for(int idx=0;idx<MenuScreen.MODULE_MAX;idx++) {
                var tap=MenuScreen.top(modules,MenuScreen.MODULE_START+idx,true);
                exact &= idx<tier.modules ? tap.extra()==MenuScreen.Control.MODULE_SLOT && tap.moduleIndex()==idx : !tap.hasAction();
            }
            check(tier.name()+" capacity, page count and touchable module indexes all match",exact);
        }
    }
    private static void testUpgradeGuide(){
        for(var tier:MenuRules.Tier.values()){
            var state=new MenuRules.Snapshot<>(1,0,new MenuRules.Profile(tier,MenuRules.Color.UNDYED,Set.of(),Map.of()),
                blank(tier.slots),blank(36));
            var first=MenuScreen.frame(MenuScreen.State.initial(),state,RULES,new MenuScreen.Features(true,false,false,false,Map.of()));
            var settings=MenuScreen.frame(MenuScreen.top(first,53,true).state(),state,RULES,MenuScreen.Features.NONE);
            check(tier+" disc remains discoverable beside the upgrade guide",first.cells().get(47).control()==MenuScreen.Control.RECORDS);
            if(tier==MenuRules.Tier.NETHERITE){
                check("max tier offers no next upgrade in either view",first.cells().get(52).control()==null&&settings.cells().get(14).control()==null);
                continue;
            }
            check(tier+" upgrade guide is settings-only",first.cells().get(52).control()==null
                &&settings.cells().get(14).text().equals("升级背包"));
            var dest=MenuScreen.top(settings,14,true).state();
            var frame=MenuScreen.frame(dest,state,RULES,MenuScreen.Features.NONE);
            check(tier+" solo native guide does not attempt a shortcut with default config",
                frame.state().tab()==MenuScreen.Tab.UPGRADE&&!MenuScreen.bottom(frame,1,true).hasAction());
            check(tier+" only click-for-details header, ingredient cards never mutate",
                MenuScreen.top(frame,25,true).extra()==MenuScreen.Control.UPGRADE_PRIMARY
                &&!MenuScreen.top(frame,10,true).hasAction());
            check(tier+" explicit paid button is separate from guide and materials",
                MenuScreen.top(frame,51,true).extra()==MenuScreen.Control.PROMOTE_PRIMARY
                    &&frame.cells().get(51).text().contains("消耗")&&!MenuScreen.bottom(frame,1,true).hasAction());
            check(tier+" guide back leads directly to main storage",
                MenuScreen.top(frame,49,true).state().tab()==MenuScreen.Tab.BAG);
            if(tier==MenuRules.Tier.LEATHER){
                var second=MenuScreen.frame(MenuScreen.top(frame,53,true).state(),state,RULES,MenuScreen.Features.NONE);
                check("leather displays separate exact copper and direct iron recipes",
                    frame.cells().get(10).control()==MenuScreen.Control.GUIDE_COPPER
                    && second.cells().get(10).control()==MenuScreen.Control.GUIDE_IRON
                    && MenuScreen.top(second,25,true).extra()==MenuScreen.Control.UPGRADE_SECONDARY
                    && MenuScreen.top(second,45,true).state().equals(frame.state()));
            }
            if(tier==MenuRules.Tier.COPPER){
                check("copper upgrade guide shows four iron ingots and all corners left empty",
                    frame.cells().get(10).control()==MenuScreen.Control.GUIDE_EMPTY
                    &&frame.cells().get(12).control()==MenuScreen.Control.GUIDE_EMPTY
                    &&frame.cells().get(28).control()==MenuScreen.Control.GUIDE_EMPTY
                    &&frame.cells().get(30).control()==MenuScreen.Control.GUIDE_EMPTY
                    &&frame.cells().stream().filter(c->c.control()==MenuScreen.Control.GUIDE_IRON).count()==4);
            }
            if(tier==MenuRules.Tier.DIAMOND){
                check("smithing guide shows template then owner's bag then ingot",
                    frame.cells().get(19).control()==MenuScreen.Control.GUIDE_TEMPLATE
                    &&frame.cells().get(20).control()==MenuScreen.Control.GUIDE_BAG
                    &&frame.cells().get(21).control()==MenuScreen.Control.GUIDE_NETHERITE);
            }
        }
    }

    private static void testNms() {
        if (org.bukkit.Bukkit.getServer()!=null) throw new IllegalStateException("offline checks only");
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup)
            .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        var codec=net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE,lookup);
        UUID owner=UUID.randomUUID(), instance=UUID.randomUUID();
        ItemStack root=new ItemStack(Items.LEATHER,1);
        root.set(DataComponents.MAX_STACK_SIZE,1);
        CompoundTag outer=new CompoundTag(), identity=new CompoundTag();
        outer.putString("other_plugin","preserved");
        identity.putString("instance",instance.toString()); identity.putString("owner",owner.toString());
        identity.putInt("format",1); identity.putInt("slots",27); identity.putLong("revision",7L);
        outer.put(NmsMenuData.ROOT_KEY,identity);
        root.set(DataComponents.CUSTOM_DATA,CustomData.of(outer));
        var records=new ArrayList<ItemStack>(Collections.nCopies(27,ItemStack.EMPTY));
        records.set(26,new ItemStack(Items.STONE,21));
        root.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(records));
        var inventory=new ArrayList<ItemStack>(Collections.nCopies(36,ItemStack.EMPTY));
        inventory.set(0,root); inventory.set(1,new ItemStack(Items.DIAMOND_BLOCK,5)); inventory.set(2,new ItemStack(Items.DYE.red(),2));
        var ops=NmsMenuData.items(s->s.is(Items.CLOCK),(s,t)->s.is(Items.DIAMOND_BLOCK),s->true);
        var rules=new MenuRules<>(ops);
        var start=NmsMenuData.snapshot(inventory,0,owner);
        check("legacy NMS item reads old slots without mutation",start.profile().tier()==MenuRules.Tier.LEATHER && start.bag().get(26).getCount()==21);
        var upgrading=start;
        for (MenuRules.Tier wanted : List.of(MenuRules.Tier.COPPER,MenuRules.Tier.IRON,MenuRules.Tier.GOLD,MenuRules.Tier.DIAMOND,MenuRules.Tier.NETHERITE)) {
            var upgrade=NmsMenuData.prepare(upgrading,request(UPGRADE,1),rules);
            upgrading=NmsMenuData.snapshot(upgrade.proposed(),0,owner);
            check("NMS format 3 persists "+wanted+" without relocating the held bag",upgrading.profile().tier()==wanted && upgrading.held()==0);
        }
        var dye=NmsMenuData.prepare(upgrading,request(DYE,2),rules);
        var bag=NmsMenuData.read(dye.proposed().get(0));
        check("NMS format 3 preserves identity, owner and old contents",bag.owner().equals(owner)
                && bag.instance().equals(instance) && bag.revision()==13 && bag.slots().size()==81 && bag.slots().get(26).getCount()==21);
        check("root data outside plugin format survives change",dye.proposed().get(0).get(DataComponents.CUSTOM_DATA).copyTag().getStringOr("other_plugin","").equals("preserved"));
        check("NMS dye color and count survive roundtrip",bag.profile().color()==MenuRules.Color.RED && dye.proposed().get(2).getCount()==1);
        var deep=dye.proposed().get(0).copy();
        var deepSlots=new ArrayList<>(bag.slots());
        deepSlots.set(80,new ItemStack(Items.APPLE,17));
        deep.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(deepSlots));
        var decoded=ItemStack.CODEC.parse(codec,ItemStack.CODEC.encodeStart(codec,deep).getOrThrow()).getOrThrow();
        check("serialized NMS item retains entries beyond the v1 limit",NmsMenuData.read(decoded).slots().get(80).getCount()==17);
        var withLocked=NmsMenuData.prepare(NmsMenuData.snapshot(dye.proposed(),0,owner),request(LOCK,80),rules);
        check("locked high index persists on actual NMS root",NmsMenuData.read(withLocked.proposed().get(0)).profile().locked().contains(80));
        var memory=NmsMenuData.prepare(NmsMenuData.snapshot(withLocked.proposed(),0,owner),request(REMEMBER,26),rules);
        check("NMS memory persists canonical item key",NmsMenuData.read(memory.proposed().get(0)).profile().remembered().get(26).equals("minecraft:stone"));
        try { NmsMenuData.snapshot(memory.proposed(),0,UUID.randomUUID()); throw new AssertionError("owner mismatch allowed"); }
        catch (IllegalArgumentException expected) { check("owner mismatch is rejected",true); }
        var broken=memory.proposed().get(0).copy();
        var badData=broken.get(DataComponents.CUSTOM_DATA).copyTag();
        badData.getCompound(NmsMenuData.ROOT_KEY).orElseThrow().putInt("slots",27);
        broken.set(DataComponents.CUSTOM_DATA,CustomData.of(badData));
        try { NmsMenuData.read(broken); throw new AssertionError("bad format allowed"); }
        catch (IllegalArgumentException expected) { check("tier/size mismatch fails closed instead of truncating",true); }
        for (var legacy : Map.of("SMALL",MenuRules.Tier.LEATHER,"MEDIUM",MenuRules.Tier.GOLD,"LARGE",MenuRules.Tier.NETHERITE).entrySet()) {
            var oldRoot=prototype(root,legacy.getKey(),legacy.getValue().slots);
            var oldDecoded=NmsMenuData.read(oldRoot);
            check("format 2 "+legacy.getKey()+" maps by exact capacity; tail stack and lock survive",
                    oldDecoded.profile().tier()==legacy.getValue() && oldDecoded.slots().get(legacy.getValue().slots-1).getCount()==17
                    && oldDecoded.profile().locked().contains(legacy.getValue().slots-1));
            var oldInventory=new ArrayList<>(inventory); oldInventory.set(0,oldRoot);
            var stamped=NmsMenuData.prepare(NmsMenuData.snapshot(oldInventory,0,owner),request(DYE,2),rules);
            check("format 2 "+legacy.getKey()+" first write migrates without moving tail stack",
                    NmsMenuData.read(stamped.proposed().get(0)).slots().get(legacy.getValue().slots-1).getCount()==17
                    && stamped.proposed().get(0).get(DataComponents.CUSTOM_DATA).copyTag()
                        .getCompound(NmsMenuData.ROOT_KEY).orElseThrow().getIntOr("format",0)==3);
        }
        try { NmsMenuData.read(prototype(root,"MEDIUM",45)); throw new AssertionError("prototype shrunk"); }
        catch (IllegalArgumentException expected) { check("ambiguous MEDIUM / 45 refuses instead of shrinking",true); }
        try { NmsMenuData.read(prototype(root,"GOLD",54)); throw new AssertionError("new name accepted in old schema"); }
        catch (IllegalArgumentException expected) { check("format 2 does not reinterpret format 3 tier names",true); }
    }
    private static ItemStack prototype(ItemStack original,String tier,int slots) {
        ItemStack root=original.copy();
        CompoundTag outer=root.get(DataComponents.CUSTOM_DATA).copyTag();
        CompoundTag tag=outer.getCompound(NmsMenuData.ROOT_KEY).orElseThrow();
        tag.putInt("format",2); tag.putString("tier",tier); tag.putInt("slots",slots);
        tag.putString("color","UNDYED"); tag.putIntArray("locked",new int[]{slots-1}); tag.put("memory",new CompoundTag());
        root.set(DataComponents.CUSTOM_DATA,CustomData.of(outer));
        var oldSlots=new ArrayList<ItemStack>(Collections.nCopies(slots,ItemStack.EMPTY));
        oldSlots.set(slots-1,new ItemStack(Items.APPLE,17));
        root.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(oldSlots));
        return root;
    }
}
