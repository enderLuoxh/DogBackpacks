package cn.bigblackdog.backpacks.menu;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Presentation-only marker for newly constructed preview/wear render copies. */
final class JavaRenderTint {
    private JavaRenderTint() {}
    static void mark(ItemStack view, NmsMenuData.Tint tint) {
        if ((tint.main() < 0) == (tint.trim() < 0)) return;
        CompoundTag tags = view.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag channels = new CompoundTag();
        if (tint.main() < 0) channels.putInt("dye_main", -1);
        if (tint.trim() < 0) channels.putInt("dye_trim", -1);
        tags.put("dogbackpacks_render_tint", channels);
        view.set(DataComponents.CUSTOM_DATA, CustomData.of(tags));
    }
}
