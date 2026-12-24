package cn.bigblackdog.backpacks.menu;
import org.bukkit.entity.Player;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.Material;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import io.papermc.paper.adventure.PaperAdventure;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
final class GuiSkin {
    private static final Key FONT=Key.key("dogbackpacks","gui");
    static long mask(MenuScreen.Frame f){long out=0;for(int i=0;i<f.cells().size();i++)switch(f.cells().get(i).type()){
        case BAG,LOCKED,MEMORY,CONTROL -> out|=1L<<i; default -> {}
    }return out;}
    static boolean bedrock(Player p){String brand=p.getClientBrandName();return brand!=null&&brand.toLowerCase(java.util.Locale.ROOT).contains("geyser");}
    static boolean available(Player p,boolean enabled,boolean bedrockEnabled){
        if(!enabled || !(p instanceof CraftPlayer))return false;
        return bedrock(p)?bedrockEnabled:p.getResourcePackStatus()==PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED;
    }
    static Component title(String name,int glyph,boolean bedrock){
        if(glyph==0)return Component.text(name);
        String chars="\uf000"+(char)glyph+"\uf001"; Component art=bedrock?Component.empty().append(Component.text("\uf807").font(Key.key("minecraft","default"))).append(Component.text(Character.toString((char)glyph)).font(FONT)).append(Component.text("\uf813\uf810\uf808").font(Key.key("minecraft","default"))):Component.translatable("dogbackpacks.gui."+Integer.toHexString(glyph),"");
        // Transparent fallback when Java has a different pack but not these resources.
        return Component.empty().append(art.font(FONT).color(NamedTextColor.WHITE)).append(Component.text(name,NamedTextColor.DARK_GRAY));
    }
    static void retitle(Player p,Inventory top,Component title){
        if(p.getOpenInventory().getTopInventory()!=top || !(p instanceof CraftPlayer c))return;
        var n=c.getHandle();var menu=n.containerMenu;if(menu==n.inventoryMenu||!p.getItemOnCursor().getType().isAir())return;
        n.connection.send(new ClientboundOpenScreenPacket(menu.containerId,menu.getType(),PaperAdventure.asVanilla(title)));menu.sendAllDataToRemote();
    }
    private GuiSkin(){}
}
