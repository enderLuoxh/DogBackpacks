package work.jzrxh.dogbackpacks.printer.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import work.jzrxh.dogbackpacks.printer.PrinterCompanion;

/** Only observe 4th's normal Print module after it has determined that block materials are missing. */
@Mixin(targets="me.aleksilassila.litematica.printer.handler.handlers.Print",remap=false)
abstract class FourthMaterialLookup {
    @Inject(method="recordMissingMaterial([Lnet/minecraft/world/item/Item;)V",
        at=@At("HEAD"),remap=false,require=1)
    private void dogbackpacks$requestOnlyOnNormalPrint(Item[] items,CallbackInfo allowed){
        try{
            var mc=Minecraft.getInstance();
            PrinterCompanion.requestItems(mc.player,items);
        }catch(RuntimeException|LinkageError unavailable){/* Unchanged stock behavior. */}
        // No cancellation, return/status modification, placement or mining.
    }
}
