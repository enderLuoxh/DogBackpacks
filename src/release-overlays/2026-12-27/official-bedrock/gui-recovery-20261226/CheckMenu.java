import java.io.*;
import java.util.*;
import java.util.zip.*;
import net.momirealms.craftengine.bedrock.geyser.libs.bedrock.text.*;
import net.momirealms.craftengine.bedrock.geyser.libs.gson.stream.JsonReader;
import net.momirealms.craftengine.bedrock.geyser.gui.GeyserGuiMenus;
import org.geysermc.floodgate.util.UiProfile;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.geysermc.geyser.platform.spigot.shaded.net.kyori.adventure.text.Component;
import org.geysermc.geyser.platform.spigot.shaded.net.kyori.adventure.text.TextComponent;
import org.geysermc.geyser.platform.spigot.shaded.net.kyori.adventure.key.Key;
class CheckMenu {
 static String font="dogbackpacks:gui";
 static FontData read(String p)throws Exception{
  try(var z=new ZipFile(p); var r=new JsonReader(new InputStreamReader(z.getInputStream(z.getEntry("craftengine/fonts.json")),java.nio.charset.StandardCharsets.UTF_8))){return FontData.read(r);}
 }
 static String rewrite(FontData data,int glyph,UiProfile profile)throws Exception{
  var ui=new GeyserGuiMenus(new ContainerTitleLayout(data),Map.of(),true);
  var p=new ClientboundOpenScreenPacket(7,ContainerType.GENERIC_9X6,Component.empty()
   .append(Component.text("\uf807").font(Key.key("minecraft:default")))
   .append(Component.text(Character.toString(glyph)).font(Key.key(font)))
   .append(Component.text("\uf813\uf810\uf808").font(Key.key("minecraft:default")))
   .append(Component.text("下界合金背包")));
  var result=ui.rewrite(p,"zh_cn",profile);
  if(result.getContainerId()!=7||result.getType()!=ContainerType.GENERIC_9X6)throw new AssertionError("container not preserved");
  return result.getTitle() instanceof TextComponent t?t.content():"";
 }
 static void present(FontData data)throws Exception {
  var index=data.guiImages().get(font);
  if(index==null)throw new AssertionError("missing GUI texture map");
  for(int c=0xe800;c<=0xeacd;c++)if(!index.containsKey(c))throw new AssertionError("missing "+Integer.toHexString(c));
  for(var ui:List.of(UiProfile.CLASSIC,UiProfile.POCKET))for(int c:new int[]{0xe800,0xea80,0xeac5,0xeac6,0xeacd}){
   var out=rewrite(data,c,ui);if(!out.contains("ce:layout/6/")||!out.contains("~i")||!out.contains(index.get(c)))throw new AssertionError("layout dispatch "+ui+" "+Integer.toHexString(c)+" "+out);
  }
 }
 public static void main(String... args)throws Exception{
  new net.momirealms.craftengine.bedrock.geyser.config.GeyserConfig(java.nio.file.Files.createTempDirectory("ce-ui-fixture"),null);FontData before=read(args[0]);if(args.length==1){present(before);System.out.println("Standalone fresh CEDATA layout PASS: 718 gui images, 10 factory dispatches; native container id/type preserved.");return;}
  var uiIcons=new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<String>();for(int cp=0xe800;cp<=0xeacd;cp++)uiIcons.put(cp,GuiGlyphImage.encode(176,127,13,"textures/dogbackpacks/gui/"+Integer.toHexString(cp)));
  for(var ui:List.of(UiProfile.CLASSIC,UiProfile.POCKET))if(rewrite(before,0xe800,ui).contains("textures/dogbackpacks/gui/e800"))throw new AssertionError("current fallback wasn't reproduced");
  var image=new HashMap<>(before.guiImages());image.put(font,uiIcons);
  present(new FontData(before.fonts(),image));
  System.out.println("CE 26.12.1 actual title encoder: before misses artwork; with only owned font data it emits main/settings artwork for CLASSIC and POCKET, protecting container id and 9x6 size. Test comparison only, not a distributable CEDATA.");
 }
}
