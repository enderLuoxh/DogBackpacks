package cn.bigblackdog.backpacks.client.view.mixin;
import cn.bigblackdog.backpacks.client.ViewRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="net.minecraft.client.renderer.entity.DisplayRenderer$ItemDisplayRenderer",remap=false)
abstract class DisplayViewRoute0 {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/Display$ItemDisplay;Lnet/minecraft/client/renderer/entity/state/ItemDisplayEntityRenderState;F)V",at=@At("TAIL"),cancellable=false,remap=false,require=0)
    private void dogbackpacks$ownView(@Coerce Object entity,@Coerce Object frame, float tick,CallbackInfo ci){
        ViewRuntime.check(entity,frame);
    }
}
