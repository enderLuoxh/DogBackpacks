package org.geysermc.geyser.translator.inventory;

import java.util.UUID;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.item.Items;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;

/** Scope protection: only two ordinary, separately identified DogBackpacks in the creative swap branch. */
final class DogBackpacksCreativeSwap153 {
    private DogBackpacksCreativeSwap153() { }

    static boolean needsDetachedOperands(GeyserItemStack a,GeyserItemStack b) {
        if(a==b||a.isEmpty()||b.isEmpty()||a.getAmount()!=1||b.getAmount()!=1||a.getJavaId()!=b.getJavaId())return false;
        if(a.getBundleData()!=null||b.getBundleData()!=null||a.getNetId()<=0||b.getNetId()<=0||a.getNetId()==b.getNetId())return false;
        String tier=carrierTier(a.getJavaId());
        if(tier==null)return false;
        UUID left=normalIdentity(a,tier),right=normalIdentity(b,tier);
        return left!=null&&right!=null&&!left.equals(right);
    }

    private static UUID normalIdentity(GeyserItemStack stack,String tier) {
        var data=stack.getComponent(DataComponentTypes.CUSTOM_DATA);
        if(data==null)return null;
        var bag=data.getCompound("dogbackpacks_basic");
        if(bag.getInt("format",-1)!=3||!bag.getString("tier","").equals(tier))return null;
        String id=bag.getString("instance","");
        if(id.length()!=36)return null;
        try {
            var uuid=UUID.fromString(id);
            return uuid.toString().equals(id)?uuid:null;
        } catch (IllegalArgumentException malformed) {return null;}
    }

    private static String carrierTier(int id) {
        if(id==Items.LEATHER.javaId())return "LEATHER";
        if(id==Items.COPPER_INGOT.javaId())return "COPPER";
        if(id==Items.IRON_INGOT.javaId())return "IRON";
        if(id==Items.GOLD_INGOT.javaId())return "GOLD";
        if(id==Items.DIAMOND.javaId())return "DIAMOND";
        if(id==Items.NETHERITE_INGOT.javaId())return "NETHERITE";
        return null;
    }
}
