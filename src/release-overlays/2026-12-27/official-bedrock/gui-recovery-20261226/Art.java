import cn.bigblackdog.backpacks.menu.GuiMasks;
import java.nio.file.*;import java.io.*;import java.util.zip.*;import javax.imageio.ImageIO;import java.awt.image.BufferedImage;import java.util.*;
class Art {
 public static void main(String[] args)throws Exception{
 int settings=GuiMasks.glyph(GuiMasks.bits(12,30,32,53,14,16,34));
 int main=GuiMasks.glyph(((1L<<45)-1)|GuiMasks.bits(48,49,50,53,45,46,47,51,52));
 int[] cells={main,settings};var image=new BufferedImage(352,127,BufferedImage.TYPE_INT_ARGB);var g=image.createGraphics();
 try(var zip=new ZipFile(args[0])){
  for(int i=0;i<2;i++){
   int v=cells[i]-GuiMasks.FIRST,pg=(v/64)*64,off=v%64;
   var entry=zip.getEntry("assets/dogbackpacks/textures/gui/overlay_"+pg+".png");
   var atlas=ImageIO.read(zip.getInputStream(entry));int w=atlas.getWidth()/8,h=127;
   g.drawImage(atlas.getSubimage((off%8)*w,(off/8)*h,w,h),i*176,0,176,127,null);
   System.out.println(Integer.toHexString(cells[i])+" with atlas="+atlas.getWidth()+"x"+atlas.getHeight());
  }
 }
 g.dispose();ImageIO.write(image,"png",Path.of(args[1]).toFile());
 }
}
