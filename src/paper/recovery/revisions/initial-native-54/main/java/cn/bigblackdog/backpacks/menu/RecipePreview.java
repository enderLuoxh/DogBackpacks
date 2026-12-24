package cn.bigblackdog.backpacks.menu;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Fresh, inert ingredient/result presentations for the upgrade recipe guide only. */
final class RecipePreview {
    private RecipePreview() {}
    static ItemStack icon(MenuScreen.Frame frame, MenuScreen.Cell cell, MenuRules.Snapshot<ItemStack> snapshot) {
        var control=cell.control();
        if (control != MenuScreen.Control.GUIDE_BAG && control != MenuScreen.Control.UPGRADE_PRIMARY
                && control != MenuScreen.Control.UPGRADE_SECONDARY) return null;
        var current=snapshot.profile().tier();
        var target=current;
        if (control!=MenuScreen.Control.GUIDE_BAG) {
            var routes=CapacityRecipes.from(current);
            int route=control==MenuScreen.Control.UPGRADE_SECONDARY ? 1 : 0;
            target=routes.get(route).to;
        }
        var source=NmsMenuData.projectionHeader(snapshot.root());
        var tint=source!=null && source.profile().tier()==current ? source.tint() : NmsMenuData.Tint.NONE;
        var out=NmsMenuData.previewModel(target,tint);
        out.set(DataComponents.ITEM_NAME,line(cell.text(),ChatFormatting.WHITE));
        List<String> hints=PaperMenuUi.details(frame,control);
        if (!hints.isEmpty()) out.set(DataComponents.LORE,new ItemLore(hints.stream().map(s->line(s,ChatFormatting.GRAY)).toList()));
        return out;
    }
    private static Component line(String text,ChatFormatting color) {
        return Component.literal(text).withStyle(Style.EMPTY.withColor(color).withItalic(false));
    }
}
