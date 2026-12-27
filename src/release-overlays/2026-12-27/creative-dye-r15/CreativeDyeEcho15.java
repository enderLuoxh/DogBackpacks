package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

final class CreativeDyeEcho15 {
    private CreativeDyeEcho15() {}

    /**
     * This is ONLY an echo comparison: the live authoritative item is always the
     * source of a move. Do not use for internal snapshots or protected storage.
     */
    static boolean equal(ItemStack authoritative, ItemStack proposed, java.util.UUID actor) {
        if (ItemStack.matches(authoritative, proposed)) return true;
        if (authoritative.isEmpty() || proposed.isEmpty() ||
                authoritative.getCount()!=1 || proposed.getCount()!=1 ||
                authoritative.getItem()!=proposed.getItem() ||
                !NmsMenuData.mightBeBackpack(authoritative) ||
                ArmorFusion.isFused(authoritative)) return false;
        var a=authoritative.get(DataComponents.CUSTOM_MODEL_DATA);
        if(a==null||a.colors().size()!=2||!javaConnection(actor))return false;
        var model=authoritative.get(DataComponents.ITEM_MODEL);
        if(model==null||!model.getNamespace().equals("dogbackpacks")||!model.getPath().startsWith("backpack/")) return false;
        final NmsMenuData.BagHeader header;
        try { header=NmsMenuData.projectionHeader(authoritative); }
        catch (IllegalArgumentException|IllegalStateException invalid) {return false;}
        if(header==null||header.tint()==null||(header.tint().main()<0&&header.tint().trim()<0))return false;
        final int main=header.tint().main()<0?0xCC613A:header.tint().main();
        final int trim=header.tint().trim()<0?0x622E1A:header.tint().trim();
        if(!serverRgb(a.colors().get(0),main)||!serverRgb(a.colors().get(1),trim))return false;
        var comparable=proposed.copy();
        comparable.set(DataComponents.CUSTOM_MODEL_DATA,a);
        return ItemStack.matches(authoritative,comparable);
    }
    private static boolean serverRgb(int a,int expected) {
        return a==expected || a==(expected|0xFF000000);
    }
    private static boolean javaConnection(java.util.UUID actor) {
        if(actor==null)return false;
        try {
            if(!org.geysermc.api.Geyser.isRegistered())return true; var geyser=org.geysermc.geyser.api.GeyserApi.api();
            return geyser==null||geyser.connectionByUuid(actor)==null;
        } catch (NoClassDefFoundError absent) {
            return true;
        } catch (RuntimeException | LinkageError unverified) {
            return false;
        }
    }
}
