package cn.bigblackdog.backpacks.client.view.mixin;
import cn.bigblackdog.backpacks.client.ViewRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="net.minecraft.class_897",remap=false)
abstract class DisplayViewRoute2 {
    @Inject(method="method_3933(Lnet/minecraft/class_1297;Lnet/minecraft/class_4604;DDD)Z",at=@At("HEAD"),cancellable=true,remap=false,require=0)
    private void dogbackpacks$ownView(@Coerce Object entity,@Coerce Object frame, double x,double y,double z,CallbackInfoReturnable<Boolean> ci){
        if(ViewRuntime.hideBeforeRender(entity))ci.setReturnValue(false);
    }
}
