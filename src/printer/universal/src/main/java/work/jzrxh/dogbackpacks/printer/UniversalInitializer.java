package work.jzrxh.dogbackpacks.printer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/** Do not initialize channels or game bindings when no exact adapter was selected. */
public final class UniversalInitializer implements ClientModInitializer {
    @Override public void onInitializeClient(){
        if(PrinterMixinGate.enabled())new PrinterCompanion().onInitializeClient();
    }
}
final class ClientScreenGate {
    private static final boolean LEGACY = FabricLoader.getInstance().getModContainer("minecraft")
      .map(c->c.getMetadata().getVersion().getFriendlyString()).orElse("").startsWith("26.1");
    private ClientScreenGate(){}
    static boolean open(Minecraft client){
        return LEGACY?LegacyClientScreenGate.open(client):ModernClientScreenGate.open(client);
    }
}
