package net.momirealms.craftengine.core.pack.bedrock.item.visual;
import java.util.*;
import java.nio.file.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import com.mojang.datafixers.util.Either;
import net.momirealms.craftengine.core.util.*;
import net.momirealms.craftengine.core.pack.bedrock.*;
import net.momirealms.craftengine.core.pack.bedrock.model.*;
import net.momirealms.craftengine.core.pack.bedrock.texture.*;
import net.momirealms.craftengine.core.pack.bedrock.item.plan.*;
import net.momirealms.craftengine.core.pack.model.definition.tint.CustomModelDataTint;
import net.momirealms.craftengine.core.pack.model.definition.tint.Tint;
import net.momirealms.craftengine.core.pack.model.generation.display.DisplayPosition;

public class ExactIconMaskProbe {
    static final String[] T={"leather","copper","iron","gold","diamond","netherite"};
    static void render(BedrockDyedItemIcon out,JavaModelResources res,String path,List<Tint> tints)throws Exception{
        var builder=new BedrockItemGeometryBuilder(res.models(),res.textures(),TextureUsage.ITEM,true);
        var rule=new ItemBindingRule(List.of(),new ItemRenderTarget.Model(Key.of("dogbackpacks",path),tints),List.of(),"GUI fixture only");
        var geo=builder.build(rule,true);
        if(geo.cubes().isEmpty())throw new AssertionError("model did not resolve "+path);
        out.render(geo,builder.materials(),DisplayPosition.GUI);
    }
    static Path locate(Path root,String logical,String ext)throws Exception{
        for(var high:List.of(root,root.resolve("textures"),root.resolve("textures/items"))){
            var p=high.resolve(logical.endsWith("."+ext)?logical:logical+"."+ext);if(Files.isRegularFile(p)) return p;
        }
        throw new java.io.FileNotFoundException(logical+"."+ext);
    }
    static int originPixel(BufferedImage img,int x,int y,boolean top){
        return img.getRGB(x,top?y:img.getHeight()-1-y);
    }
    public static void main(String[] args)throws Exception{
        Path out=Path.of(args[2]);
        try(var pack=JavaResourcePack.openZip(Path.of(args[0]),Path.of(args[1]),MinecraftVersion.byName("26.3"))){
            var res=new JavaModelResources(pack,new BedrockTextureRescaleSettings(Map.of()));
            var textures=new BedrockItemTextures(out);
            for(var tier:T){
               var fixedDefault=new BedrockDyedItemIcon(64);
               render(fixedDefault,res,"item/backpack/"+tier,List.of());
               var fixedKey=Key.of("dogbackpacks","gui_mask/test_default_"+tier);
               var pngRef=fixedDefault.write(fixedKey,textures);
               var withMask=new BedrockDyedItemIcon(64);
               render(withMask,res,"item/gui_probe/"+tier+"_0",List.of(new CustomModelDataTint(Either.left(0xffffff),0)));
               var masked=Key.of("dogbackpacks","gui_mask/test_mask_"+tier);
               var ignored=withMask.write(masked,textures);
               var tgaRef=textures.dyedMask(masked);
               var norm=locate(out,pngRef,"png");
               var dye=locate(out,tgaRef,"tga");
               BufferedImage original=ImageIO.read(norm.toFile());
               byte[] b=Files.readAllBytes(dye);
               ByteBuffer h=ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
               int mode=b[2]&255, w=h.getShort(12)&65535, v=h.getShort(14)&65535, depth=b[16]&255;
               int offset=18+(b[0]&255), i=offset;
               if(w!=64||v!=64||depth!=32||mode!=2||b.length<offset+w*v*4)throw new AssertionError("TGA unexpected format "+tier+" "+mode+" "+depth);
               boolean top=(b[17]&32)!=0;
               int moved=0,protectedPixels=0,mask=0,whole=0, nonDefault=0;
               for(int y=0;y<v;y++)for(int x=0;x<w;x++){
                  int blue=b[i++]&255,green=b[i++]&255,red=b[i++]&255,alpha=b[i++]&255;
                  int rgb=red<<16|green<<8|blue;
                  int plain=originPixel(original,x,y,top);
                  if((plain>>>24)>0)whole++;
                  if(alpha>0&&(plain>>>24)==0)moved++;
                  if(alpha==0&&(plain>>>24)>0)moved++;
                  if(alpha==3){
                      protectedPixels++;
                      if(rgb!=(plain&0xffffff))throw new AssertionError("protected trim pixel changed "+tier+" x="+x+" y="+y);
                  }
                  if(alpha==255){ mask++; int defaultRGB=((red*204/255)<<16)|((green*98/255)<<8)|(blue*58/255); if(defaultRGB!=(plain&0xffffff))nonDefault++; }
                  else if(alpha!=0&&alpha!=3)throw new AssertionError("unproved TGA tint alpha");
               }
               if(moved!=0||mask==0||protectedPixels==0||whole!=mask+protectedPixels)throw new AssertionError("changed silhouette or missing independent masks "+tier+" "+moved+"/"+mask+"/"+protectedPixels+"/"+whole);
               System.out.println("PASS "+tier+" exact current outline "+whole+"; original fixed trim pixels "+protectedPixels+"; dyeable body pixels "+mask+"; stock body default multiplication mismatch "+nonDefault+" -> "+norm.getFileName()+" / "+dye.getFileName());
            }
        }
    }
}
