package cn.bigblackdog.backpacks.unified;
import java.util.*;
import org.geysermc.geyser.api.entity.property.*;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
public class PaintCheck12 {
 public static void test()throws Exception{
  var out=new ArrayList<String>();
  for(int tier=1;tier<=6;tier++)for(int heading=0;heading<8;heading++)for(int body=0;body<16;body++){
   int trim=15-body;
   var b=new GroundTint.Brush(123,tier,heading,GroundTint.STANDARD[body],GroundTint.STANDARD[trim]);
   var values=new ArrayList<Integer>();
   GroundTint.paint(new BatchPropertyUpdater(){
    public <T>void update(GeyserEntityProperty<T> p,T data){values.add((Integer)data);}
   },new GeyserIntEntityProperty[7],b);
   if(!values.equals(List.of(tier,heading,heading%4*90,b.main(),b.trim(),body+1,trim+1)))throw new AssertionError(values);
   out.add(values.toString());
  }
  java.nio.file.Files.write(java.nio.file.Path.of("r12/test/paint.txt"),out);
  System.out.println("PASS "+out.size()+" public property batch captures");
 }
}
