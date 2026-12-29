package cn.bigblackdog.backpacks.integration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
class OutlineNativeCheck {
 static void ok(boolean p,String why){if(!p)throw new AssertionError(why);}
 public static void main(String[] args){
  net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
  var bag=BlockPos.ZERO;var below=bag.below();var obstacle=bag.north();
  var getter=EmptyBlockGetter.INSTANCE;
  var bagShape=Blocks.GLOW_LICHEN.defaultBlockState().getShape(getter,bag,CollisionContext.empty());
  var grassShape=Blocks.GRASS_BLOCK.defaultBlockState().getShape(getter,below,CollisionContext.empty());
  var boundary=bagShape.bounds();
  ok(boundary.minX==0&&boundary.maxX==1&&boundary.minY==0&&boundary.maxY==1&&boundary.minZ==0&&boundary.maxZ==1,"raised carrier inherited full lichen outline");
  var eye=new Vec3(.5,1.55,-1.8);var end=new Vec3(.5,-.4,.6);
  var bagFirst=bagShape.clip(eye,end,bag);var grassLater=grassShape.clip(eye,end,below);
  ok(bagFirst!=null&&grassLater!=null&&bagFirst.getLocation().distanceToSqr(eye)<grassLater.getLocation().distanceToSqr(eye),"nose to support crosses exact raised outline first");
  eye=new Vec3(.5,.2,-1.5);end=new Vec3(.5,-.55,.5);
  ok(bagShape.clip(eye,end,bag)==null&&grassShape.clip(eye,end,below)!=null,"legitimate exposed support side is not in bag outline");
  eye=new Vec3(.5,.55,-1.5);end=new Vec3(.5,.55,.8);
  var obstruction=grassShape.clip(eye,end,obstacle);bagFirst=bagShape.clip(eye,end,bag);
  ok(obstruction!=null&&bagFirst!=null&&obstruction.getLocation().distanceToSqr(eye)<bagFirst.getLocation().distanceToSqr(eye),"occluder wins");
  System.out.println("PASS real Paper voxel outlines distinguish bag-first, exposed support, and nearer occlusion");
 }
}