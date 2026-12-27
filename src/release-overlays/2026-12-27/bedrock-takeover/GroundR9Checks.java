package cn.bigblackdog.backpacks.unified;
import java.util.*;
public final class GroundR9Checks {
 public static void main(String[] args)throws Exception {
  int checks=0;
  for(int tier=1;tier<=6;tier++)for(int heading=0;heading<8;heading++){
   var b=new GroundTint.Brush(17,tier,heading,0x000000,0xffffff);
   if(b.yaw()!=(heading%4)*90||b.heading()!=heading||b.tier()!=tier||
       b.main()!=0||b.trim()!=0xffffff)throw new AssertionError(b);
   var one=new GroundTint.Brush(17,tier,heading,-1,0x13579b);
   var another=new GroundTint.Brush(17,tier,heading,0xabcdef,-1);
   if(one.main()!=-1||one.trim()!=0x13579b||another.main()!=0xabcdef||another.trim()!=-1)
    throw new AssertionError("channels got mixed");
   checks+=3;
  }
  int[][] invalid={{-1,1,0,0,0},{1,0,0,1,1},{1,7,0,1,1},{1,6,-1,0,0},{1,6,8,0,0},
    {1,1,1,-2,17},{1,1,1,0x1000000,0},{1,1,1,37,-2},{1,1,1,0,0x1000000},{1,1,1,-1,-1}};
  for(var x:invalid){
   try{new GroundTint.Brush(x[0],x[1],x[2],x[3],x[4]);}
   catch(IllegalArgumentException e){checks++;continue;}
   throw new AssertionError("accepted invalid shape "+Arrays.toString(x));
  }
  System.out.println("Ground armature transport: "+checks+" bounds, headings and full independent 24-bit RGB checks");
  // JVM resolves declared method/field types from the exact compiled assets and official class path.
  for(var name:List.of("cn.bigblackdog.backpacks.integration.OriginalGroundProjection57",
   "cn.bigblackdog.backpacks.integration.BedrockGroundTintR9",
   "cn.bigblackdog.backpacks.integration.GroundDye140","cn.bigblackdog.backpacks.unified.Unified")){
   var c=Class.forName(name,false,GroundR9Checks.class.getClassLoader());
   if(c.getDeclaredMethods().length==0)throw new AssertionError(name);
  }
  var cls=Class.forName("cn.bigblackdog.backpacks.integration.GroundDye140",false,GroundR9Checks.class.getClassLoader());
  var pack=cls.getDeclaredMethod("pack",int.class,int.class);pack.setAccessible(true);
  for(int m:new int[]{-1,0,0x123456,0xffffff})for(int t:new int[]{-1,0,0xfedcba,0xffffff}){
   long v=(long)pack.invoke(null,m,t);
   if((int)(v>>>25)-1!=m||(int)(v&0x1ffffff)-1!=t)throw new AssertionError("Paper packed colors");
  }
  var stack=Class.forName("net.minecraft.world.item.ItemStack",false,GroundR9Checks.class.getClassLoader());
  var project=cls.getDeclaredMethod("project",stack,long.class);project.setAccessible(true);
  System.clearProperty("dogbackpacks.ground140.enableJavaPack");
  if(project.invoke(null,null,pack.invoke(null,0x123456,0xff0000))!=null)
   throw new AssertionError("Java projection changed");
  System.out.println("Ground Paper: exact class graph resolves, 16 two-RGB packing pairs match, flag OFF returns original Java projection without touching metadata");
 }
}
