package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Offline planning and one-owner-tick atomic compare/apply. No server writes without the native Port. */
final class GroundHopper65Core {
 enum Flow{IN,OUT}
 enum Commit{MOVED,STALE,RESTORED,QUARANTINE}
 record Endpoint(UUID world,BlockPos position){
   Endpoint {Objects.requireNonNull(world);position=Objects.requireNonNull(position).immutable();}
 }
 record Route(Endpoint hopper,Endpoint bag,Flow flow){
   Route {Objects.requireNonNull(hopper);Objects.requireNonNull(bag);Objects.requireNonNull(flow);}
 }
 static Route route(Endpoint hopper,Endpoint bag,Flow flow,Direction facing){
   if(hopper==null||bag==null||flow==null||facing==null||!hopper.world.equals(bag.world))return null;
   var h=hopper.position;var b=bag.position;
   // Joint-save scope; never open a route across native LevelChunk boundaries.
   if((h.getX()>>4)!=(b.getX()>>4)||(h.getZ()>>4)!=(b.getZ()>>4))return null;
   if(flow==Flow.IN&&(facing==Direction.UP||!h.relative(facing).equals(b)))return null;
   if(flow==Flow.OUT&&!h.above().equals(b))return null;
   return new Route(hopper,bag,flow);
 }
 static boolean failedVanillaWindow(int age,boolean finalSearchEmpty,boolean unchanged,int postCooldown,int check,int transfer){
   return age==1&&finalSearchEmpty&&unchanged&&check>=0&&transfer>check+1&&postCooldown>=0&&postCooldown<=check;
 }
 record Plan(ItemStack beforeRoot,ItemStack afterRoot,List<ItemStack> beforeHopper,List<ItemStack> afterHopper,int sourceSlot,ItemStack move){
   Plan{
     beforeRoot=beforeRoot.copy();afterRoot=afterRoot.copy();beforeHopper=copy(beforeHopper);afterHopper=copy(afterHopper);move=move.copy();
     if(beforeHopper.size()!=5||afterHopper.size()!=5||move.isEmpty()||sourceSlot<0)throw new IllegalArgumentException("bad hopper plan");
   }
   @Override public ItemStack beforeRoot(){return beforeRoot.copy();}
   @Override public ItemStack afterRoot(){return afterRoot.copy();}
   @Override public List<ItemStack> beforeHopper(){return copy(beforeHopper);}
   @Override public List<ItemStack> afterHopper(){return copy(afterHopper);}
   @Override public ItemStack move(){return move.copy();}
 }
 static List<ItemStack> copy(List<ItemStack> l){return l.stream().map(ItemStack::copy).toList();}
 static boolean same(List<ItemStack> a,List<ItemStack>b){
   if(a.size()!=b.size())return false;
   for(int i=0;i<a.size();i++)if(!ItemStack.matches(a.get(i),b.get(i)))return false;return true;
 }
 static boolean item(ItemStack i,Predicate<ItemStack> permits){
   return i!=null&&!i.isEmpty()&&i.getCount()<=i.getMaxStackSize()&&!NmsMenuData.mightBeBackpack(i)&&!NmsMenuData.nestedContainer(i)&&
     !ArmorFusion.isFused(i)&&!CarriedModules.tokenMarker(i)&&permits.test(i);
 }
 static Optional<Plan> plan(Route route,ItemStack root,List<ItemStack> hopper,int vanillaAmount,int hopperCap,
                           IntPredicate sourceSlotAllowed,Predicate<ItemStack> permits){
   if(route==null||hopper==null||hopper.size()!=5||vanillaAmount<1||vanillaAmount>64||hopperCap<1||hopperCap>net.minecraft.world.Container.MAX_STACK)return Optional.empty();
   var b=NmsMenuData.read(root);
   if(ArmorFusion.isFused(root)||b.revision()==Long.MAX_VALUE)return Optional.empty();
   var bag=b.slots();var source=route.flow==Flow.IN?hopper:bag;
   for(int index=0;index<source.size();index++){
    var stack=source.get(index);
    if(!sourceSlotAllowed.test(index)||route.flow==Flow.OUT&&b.profile().locked().contains(index)||!item(stack,permits))continue;
    int proposed=Math.min(vanillaAmount,stack.getCount());
    var nextB=new ArrayList<>(copy(bag));var nextH=new ArrayList<>(copy(hopper));
    List<ItemStack> into=route.flow==Flow.IN?nextB:nextH;
    int left=proposed;
    String type=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    // Both sides merge only exact components before opening a new slot. Remembered slots filter bag insertion only.
    for(int pass=0;pass<(route.flow==Flow.IN?3:2)&&left>0;pass++){
     for(int dst=0;dst<into.size()&&left>0;dst++){
       String remembered=route.flow==Flow.IN?b.profile().remembered().get(dst):null;
       if(route.flow==Flow.IN&&(b.profile().locked().contains(dst)||remembered!=null&&!remembered.equals(type)))continue;
       var was=into.get(dst);
       if(pass==0?(was.isEmpty()||!ItemStack.isSameItemSameComponents(was,stack)):
          (!was.isEmpty()||route.flow==Flow.IN&&(remembered!=null)!=(pass==1)))continue;
       int cap=route.flow==Flow.IN?stack.getMaxStackSize():Math.min(hopperCap,stack.getMaxStackSize());
       int put=Math.min(left,cap-was.getCount());
       if(put>0){into.set(dst,stack.copyWithCount(was.getCount()+put));left-=put;}
     }
    }
    int moved=proposed-left;if(moved==0)continue;
    var from=route.flow==Flow.IN?nextH:nextB;int rest=stack.getCount()-moved;from.set(index,rest==0?ItemStack.EMPTY:stack.copyWithCount(rest));
    var next=NmsMenuData.reencode(root,Math.incrementExact(b.revision()),nextB);
    var b2=NmsMenuData.read(next);
    if(!b.owner().equals(b2.owner())||!b.instance().equals(b2.instance())||!b.profile().equals(b2.profile())||
       !same(nextB,b2.slots())||total(bag,hopper,stack)!=total(b2.slots(),nextH,stack))throw new IllegalStateException("stacks were not conserved");
    return Optional.of(new Plan(root,next,hopper,nextH,index,stack.copyWithCount(moved)));
   }
   return Optional.empty();
 }
 static int total(List<ItemStack> a,List<ItemStack> b,ItemStack sample){
   return java.util.stream.Stream.concat(a.stream(),b.stream()).filter(x->ItemStack.isSameItemSameComponents(x,sample)).mapToInt(ItemStack::getCount).sum();
 }
 interface Port {
   /** Shared ground/automation lease; native owner thread; joint native chunk identity; recheck position/claim. */
   boolean jointLease();
   byte[] root();
   List<ItemStack> hopper();
   /** Only detached native list and native chunk PDC writes; no event notifications or I/O inside this boundary. */
   void applyHopper(List<ItemStack> slots);
   void applyRoot(byte[] root);
   /** Called only after both body and hopper read back. Mark the exact shared LevelChunk, no async side writes. */
   void markSharedChunk();
 }
 static Commit commit(Port p,Plan plan,byte[] before,byte[] after){
   var original=plan.beforeHopper();var next=plan.afterHopper();
   if(before==null||after==null||Arrays.equals(before,after)||!p.jointLease()||
      !Arrays.equals(before,p.root())||!same(original,p.hopper()))return Commit.STALE;
   try{
    p.applyHopper(next);p.applyRoot(after);
    if(!Arrays.equals(after,p.root())||!same(next,p.hopper()))throw new IllegalStateException("joint transfer readback");
    p.markSharedChunk();return Commit.MOVED;
   }catch(RuntimeException|LinkageError failed){
    try{
      p.applyHopper(original);p.applyRoot(before);
      if(!Arrays.equals(before,p.root())||!same(original,p.hopper()))return Commit.QUARANTINE;
      p.markSharedChunk();return Commit.RESTORED;
    }catch(RuntimeException|LinkageError failedRollback){return Commit.QUARANTINE;}
   }
 }
}

