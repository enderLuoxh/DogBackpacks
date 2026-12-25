package cn.bigblackdog.backpacks.view.mixin;

import cn.bigblackdog.backpacks.view.OwnWornView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clear the cosmetic render-state item; leave the vanilla entity, mount and all tracking intact. */
@Mixin(DisplayRenderer.ItemDisplayRenderer.class)
abstract class ItemDisplayViewMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Display$ItemDisplay;"
            + "Lnet/minecraft/client/renderer/entity/state/ItemDisplayEntityRenderState;F)V", at = @At("RETURN"))
    private void dogbackpacks$hideOwnFirstPerson(Display.ItemDisplay display,
                                                ItemDisplayEntityRenderState state, float partialTick, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        var self = mc.player;
        if (self == null || !mc.options.getCameraType().isFirstPerson() ||
                mc.getCameraEntity() != self || display.getVehicle() != self) return;
        var item = display.itemRenderState();
        if (item != null && OwnWornView.hide(true, true, true, item.itemTransform(), item.itemStack())) {
            state.item.clear();
        }
    }
}
