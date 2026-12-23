package work.jzrxh.dogbackpacks.printer.mixin;

import java.util.List;
import java.util.Optional;
import me.aleksilassila.litematica.printer.guides.placement.PlacementGuide;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import work.jzrxh.dogbackpacks.printer.PrinterCompanion;

@Mixin(targets="me.aleksilassila.litematica.printer.guides.Guide",remap=false)
abstract class MaterialLookup {
    @Shadow(remap=false) protected abstract List<ItemStack> getRequiredItems();

    @Inject(method="getRequiredItem(Lnet/minecraft/client/player/LocalPlayer;)Ljava/util/Optional;",
        at=@At("RETURN"),remap=false,require=1)
    private void dogbackpacks$requestOnlyForMissingMaterial(LocalPlayer player,CallbackInfoReturnable<Optional<ItemStack>> cir){
        if((Object)this instanceof PlacementGuide && cir.getReturnValue().isEmpty()) {
            try { if(PrinterCompanion.ready(player))PrinterCompanion.sendReady(getRequiredItems()); }
            catch (RuntimeException | LinkageError unavailable) { /* Leave the upstream printer unchanged. */ }
        }
        // Do not replace Optional.empty, slot search, stock action scheduling, or placement.
    }
}

