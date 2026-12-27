import java.awt.image.*;import javax.imageio.*;import java.nio.file.*;import java.util.regex.*;
public class CheckDefaultMask{
 public static void main(String[] args)throws Exception {
  var root=Path.of(args[0]);var rx=Pattern.compile("^PASS (\\w+).* -> ([0-9a-f]+\\.png) / ([0-9a-f]+\\.tga)$");
  var max=new int[3];
  for(var line:Files.readAllLines(root.resolve("mask-shape-fixture.log"))){
   var a=rx.matcher(line);if(!a.matches())continue;
   var dir=root.resolve("rendered-fixture").resolve("textures/ce/shared");
   var normal=ImageIO.read(dir.resolve(a.group(2)).toFile());
   var b=Files.readAllBytes(dir.resolve(a.group(3))); boolean top=(b[17]&32)!=0;
   int count=0,mismatch=0;
   for(int j=0;j<64;j++)for(int k=0;k<64;k++){
     int i=18+(j*64+k)*4;
     if((b[i+3]&255)!=255)continue;
     int p=normal.getRGB(k,top?j:63-j);
     int r=(p>>16)&255,g=(p>>8)&255,z=p&255;
     for(int idx=0;idx<3;idx++)max[idx]=Math.max(max[idx],new int[]{r,g,z}[idx]);
     if(r>204 || g>97 || z>58)count++;
     if((b[i+2]&255)*204/255!=r||(b[i+1]&255)*97/255!=g||(b[i]&255)*58/255!=z)mismatch++;
   }
   System.out.printf("%s cannot multiply default to original pixels %d; mismatches using current mask %d; max %d,%d,%d%n",a.group(1),count,mismatch,max[0],max[1],max[2]);
  }
 }
}
