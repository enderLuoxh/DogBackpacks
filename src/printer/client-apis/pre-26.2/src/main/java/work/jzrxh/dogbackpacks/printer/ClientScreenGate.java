package work.jzrxh.dogbackpacks.printer;

import net.minecraft.client.Minecraft;

/** Exact client API for Minecraft Java 26.1.x. */
final class ClientScreenGate {
    private ClientScreenGate(){}
    static boolean open(Minecraft client){return client.screen!=null;}
}
