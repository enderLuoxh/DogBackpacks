package cn.bigblackdog.backpacks.menu;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import java.util.*;
/** Standalone, offline Paper 26.3 guide-frame / NMS component / Bukkit stack round-trip. */
public final class RecipeIconChecks {
    static int checks;
    static void ck(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;}
    public static void main(String[] args){
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var regs=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        org.bukkit.craftbukkit.CraftRegistry.setMinecraftRegistry(net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        for(boolean models:new boolean[]{true,false}) for(boolean dyed:new boolean[]{true,false}) run(models,dyed);
        NmsMenuData.models(false);
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out),true,java.nio.charset.StandardCharsets.UTF_8).println("RECIPE_ICON_CHECKS_OK "+checks);
    }
    static void run(boolean models,boolean dyed) {
        NmsMenuData.models(models);var inputs=EnumSet.noneOf(MenuRules.Tier.class);var outputs=EnumSet.noneOf(MenuRules.Tier.class);
        int ingredients=0,results=0;
        for(var tier:MenuRules.Tier.values()){
            var owner=UUID.randomUUID();var src=NmsMenuData.create(tier,owner,UUID.randomUUID());
            if(dyed)src=NmsMenuData.recolor(src,new NmsMenuData.Tint(0xf0a33c,0x2376b7));
            var storage=new ArrayList<>(Collections.nCopies(MenuRules.PLAYER,ItemStack.EMPTY));storage.set(1,src);
            var snap=NmsMenuData.snapshot(storage,1,owner);
            var routes=CapacityRecipes.from(tier);
            for (int page=0;page<routes.size();page++) {
            var route=routes.get(page);
            var frame=MenuScreen.frame(new MenuScreen.State(MenuScreen.Tab.UPGRADE,MenuScreen.Mode.NORMAL,1,MenuRules.Filter.ALL,page),snap,null,false);
            ck(frame.totalPages()==routes.size()&&frame.state().recipePage()==page,"single route");
            ck(frame.cells().get(23).control()==MenuScreen.Control.GUIDE_ARROW&&!MenuScreen.top(frame,23,true).hasAction(),"inert separate arrow");
            ck(MenuScreen.top(frame,49,true).state().page()==1&&MenuScreen.top(frame,49,true).state().tab()==MenuScreen.Tab.BAG,"return to same storage page");
            ck((frame.cells().get(45).control()!=null)==(page>0)&&(frame.cells().get(53).control()!=null)==(page+1<routes.size()),"navigation only at real route boundaries");
            ck(MenuScreen.top(frame,51,true).extra()==(page==0?MenuScreen.Control.PROMOTE_PRIMARY:MenuScreen.Control.PROMOTE_SECONDARY),"only current paid route");
            for(int j=0;j<route.rows.size();j++) for(int k=0;k<3;k++){
                int raw=(route.smithing()?19:10)+j*9+k;char expected=route.rows.get(j).charAt(k);
                ck(frame.cells().get(raw).control()==switch(expected){case 'B'->MenuScreen.Control.GUIDE_BAG;case ' '->MenuScreen.Control.GUIDE_EMPTY;case 'T'->MenuScreen.Control.GUIDE_TEMPLATE;case 'X'->MenuScreen.Control.valueOf("GUIDE_"+route.to.name());default->throw new AssertionError("bad pattern");},"fixed-position recipe");
            }
            int slot=0;
            for(var cell:frame.cells()){
                int index=slot++;if(cell.type()!=MenuScreen.CellType.CONTROL)continue;
                var icon=RecipePreview.icon(frame,cell,snap);var c=cell.control();
                if(c!=MenuScreen.Control.GUIDE_BAG&&c!=MenuScreen.Control.UPGRADE_PRIMARY&&c!=MenuScreen.Control.UPGRADE_SECONDARY){
                    ck(icon==null,"unrelated ingredient/action intact");continue;
                }
                var dst=tier;
                if(c==MenuScreen.Control.GUIDE_BAG){inputs.add(tier);ingredients++;for(boolean single:new boolean[]{false,true})ck(!MenuScreen.top(frame,index,single).hasAction(),"read-only ingredient");}
                else{dst=CapacityRecipes.from(tier).get(c==MenuScreen.Control.UPGRADE_PRIMARY?0:1).to;outputs.add(dst);results++;ck(MenuScreen.top(frame,index,true).extra()==c,"result retains recipe hint");}
                var round=CraftItemStack.asNMSCopy(CraftItemStack.asBukkitCopy(icon));
                ck(ItemStack.matches(icon,round),"Bukkit GUI stack roundtrip");
                var correct=NmsMenuData.create(dst,owner,UUID.randomUUID());
                ck(icon.getItem()==correct.getItem()&&!icon.is(Items.BUNDLE)&&icon.get(DataComponents.ITEM_MODEL).equals(correct.get(DataComponents.ITEM_MODEL)),"registered base item and exact model");
                ck(!NmsMenuData.mightBeBackpack(icon)&&!icon.has(DataComponents.CUSTOM_DATA)&&!icon.has(DataComponents.BUNDLE_CONTENTS)&&!icon.has(DataComponents.CONTAINER)&&!icon.has(DataComponents.EQUIPPABLE),"no usable root, stash, ID, bundle tooltip or wearable");
                ck(icon.get(DataComponents.ITEM_NAME).getString().equals(cell.text())&&!icon.has(DataComponents.CUSTOM_NAME),"label");
                var lore=icon.get(DataComponents.LORE);
                ck((lore==null?List.of():lore.lines().stream().map(net.minecraft.network.chat.Component::getString).toList()).equals(PaperMenuUi.details(frame,c)),"unchanged tooltip hints");
                var cmd=icon.get(DataComponents.CUSTOM_MODEL_DATA);
                ck(dyed&&models?cmd!=null&&cmd.colors().equals(List.of(0xfff0a33c,0xff2376b7)):cmd==null,"color/fallback");
                ck(icon.getCount()==1&&snap.player().get(1).getCount()==1&&NmsMenuData.read(src).instance().equals(NmsMenuData.read(snap.player().get(1)).instance()),"physical source untouched");
            }
            }
        }
        ck(ingredients==6&&results==6,"every upgrade recipe");
        inputs.addAll(outputs);ck(inputs.equals(EnumSet.allOf(MenuRules.Tier.class)),"all six visual tiers");
    }
}
