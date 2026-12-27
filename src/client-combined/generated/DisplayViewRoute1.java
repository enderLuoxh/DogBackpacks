package cn.bigblackdog.backpacks.client.view.mixin;
import cn.bigblackdog.backpacks.client.ViewRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="net.minecraft.class_8138$class_8140",remap=false)
abstract class DisplayViewRoute1 {
    @Inject(method="method_62408(Lnet/minecraft/class_8113$class_8122;Lnet/minecraft/class_10038;F)V",at=@At("TAIL"),cancellable=false,remap=false,require=0)
    private void dogbackpacks$ownView(@Coerce Object entity,@Coerce Object frame, float tick,CallbackInfo ci){
        ViewRuntime.check(entity,frame);
    }
}
