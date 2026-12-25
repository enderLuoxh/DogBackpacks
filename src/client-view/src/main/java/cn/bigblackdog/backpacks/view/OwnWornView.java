package cn.bigblackdog.backpacks.view;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Camera-local presentation only. This never sends a network packet or changes equipment. */
public final class OwnWornView {
    private OwnWornView() {}

    public static boolean hide(boolean firstPerson, boolean ownCamera, boolean ridesSelf,
                               ItemDisplayContext context, ItemStack stack) {
        if (!firstPerson || !ownCamera || !ridesSelf || context != ItemDisplayContext.NONE ||
                stack == null || stack.isEmpty() || stack.getCount() != 1 ||
                stack.has(DataComponents.CUSTOM_DATA) || stack.has(DataComponents.CONTAINER) ||
                stack.has(DataComponents.EQUIPPABLE)) return false;
        var model = stack.get(DataComponents.ITEM_MODEL);
        if (model == null || !"dogbackpacks".equals(model.getNamespace())) return false;
        Item material = switch (model.getPath()) {
            case "backpack/leather" -> Items.LEATHER;
            case "backpack/copper" -> Items.COPPER_INGOT;
            case "backpack/iron" -> Items.IRON_INGOT;
            case "backpack/gold" -> Items.GOLD_INGOT;
            case "backpack/diamond" -> Items.DIAMOND;
            case "backpack/netherite" -> Items.NETHERITE_INGOT;
            default -> null;
        };
        return material != null && stack.is(material);
    }
}
