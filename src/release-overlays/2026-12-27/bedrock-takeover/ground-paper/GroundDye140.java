package cn.bigblackdog.backpacks.integration;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
final class GroundDye140 {
 static final int NONE=-1, MAX=0xffffff;
 static final String FLAG="dogbackpacks.ground140.enableJavaPack";
 static final String OLD="9128415452895ef86237dd9c87bd351d1a858e35c3ab366ac5cc29afe13e4734", NEW="ece18543dd787a2a1e1ebd574eb6655deff2479d91e7c18fdb0781e7147f7134"; static String javaPin(String old) { if(!OLD.equals(old))throw new IllegalStateException("ground Java pack gate changed"); return Boolean.getBoolean(FLAG)?NEW:OLD; } static long read(ItemStack source){
   if(source==null||source.isEmpty()) return 0;
   try {
     var h=NmsMenuData.projectionHeader(source);
     if(h==null||h.tint()==null)return 0;
     return pack(h.tint().main(),h.tint().trim());
   }catch(RuntimeException malformed){return 0;}
 }
 static long pack(int main,int trim) {
   if(main<NONE||trim<NONE||main>MAX||trim>MAX)return 0;
   return ((long)(main+1)<<25)|(trim+1L);
 }
 static ItemStack project(ItemStack render,long packed) {
   if(!Boolean.getBoolean(FLAG)||packed==0)return render;
   int main=((int)(packed>>>25))-1, trim=((int)(packed&0x1ffffff))-1;
   if(main<NONE||trim<NONE||main>MAX||trim>MAX)return render;
   // One disposable ItemDisplay stack only, not the authoritative storage or held Items.
   render.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(List.of(),List.of(main>=0,trim>=0),List.of(),List.of(
     0xff000000|(main<0?0xCC613A:main),0xff000000|(trim<0?0x622E1A:trim))));
   return render;
 }
}
