package work.jzrxh.dogbackpacks.printer.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import work.jzrxh.dogbackpacks.printer.PrinterCompanion;

/** Scope the observation to the one inventory-pick call for ordinary block printing only. */
@Mixin(targets="me.aleksilassila.litematica.printer.handler.handlers.print.PrintPlacementExecutor",remap=false)
abstract class JohnMaterialLookup {
    @WrapOperation(method="execute(Lme/aleksilassila/litematica/printer/printer/SchematicBlockContext;Lme/aleksilassila/litematica/printer/printer/action/Action;Lme/aleksilassila/litematica/printer/handler/handlers/print/PrintTaskAction;)Lme/aleksilassila/litematica/printer/handler/handlers/print/PrintPlacementResult;",
        at=@At(value="INVOKE",target="Lme/aleksilassila/litematica/printer/utils/InventoryUtils;switchToItems(Lnet/minecraft/client/player/LocalPlayer;[Lnet/minecraft/world/item/Item;)Z"),
        remap=false,require=1,expect=1,allow=1)
    private boolean dogbackpacks$observeNativePick(LocalPlayer player,Item[] items,Operation<Boolean> nativePick){
        boolean success=nativePick.call(player,items);
        if(!success){
            try{
                var mc=Minecraft.getInstance();
                if(mc.player==player)PrinterCompanion.requestItems(player,items);
            }catch(RuntimeException|LinkageError unavailable){/* Unchanged stock behavior. */}
        }
        return success;
    }
}
