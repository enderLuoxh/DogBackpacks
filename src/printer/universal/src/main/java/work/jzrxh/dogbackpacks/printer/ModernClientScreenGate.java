package work.jzrxh.dogbackpacks.printer;

import net.minecraft.client.Minecraft;

/** Client GUI API used by 26.2 and later audited targets. */
final class ModernClientScreenGate {
    private ModernClientScreenGate(){}
    static boolean open(Minecraft client){return client.gui.screen()!=null;}
}
