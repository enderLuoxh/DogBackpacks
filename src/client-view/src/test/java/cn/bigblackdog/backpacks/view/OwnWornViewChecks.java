package cn.bigblackdog.backpacks.view;

import net.minecraft.SharedConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

public final class OwnWornViewChecks {
    private static int checks;
    private static void ck(boolean b,String name){if(!b)throw new AssertionError(name);checks++;}
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        var registries=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)
            .forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        var exact = DisplayRenderer.ItemDisplayRenderer.class.getDeclaredMethod("extractRenderState",
                Display.ItemDisplay.class,ItemDisplayEntityRenderState.class,float.class);
        ck(!exact.isBridge() && exact.getReturnType()==void.class, "native renderer entry");
        ck(ItemDisplayEntityRenderState.class.getField("item").getType().getMethod("clear").getReturnType()==void.class,
                "native render-state clear");
        var colors=new String[]{"leather","copper","iron","gold","diamond","netherite"};
        var items=new Item[]{Items.LEATHER,Items.COPPER_INGOT,Items.IRON_INGOT,Items.GOLD_INGOT,Items.DIAMOND,Items.NETHERITE_INGOT};
        for(int i=0;i<items.length;i++){
            var bag=new ItemStack(items[i]);
            bag.set(DataComponents.ITEM_MODEL,Identifier.fromNamespaceAndPath("dogbackpacks","backpack/"+colors[i]));
            for(var cam:CameraType.values())for(boolean ownCamera:new boolean[]{false,true})
                for(boolean ownRide:new boolean[]{false,true})for(var context:ItemDisplayContext.values()){
                    boolean hid=OwnWornView.hide(cam.isFirstPerson(),ownCamera,ownRide,context,bag);
                    ck(hid==(cam==CameraType.FIRST_PERSON && ownCamera&&ownRide&&context==ItemDisplayContext.NONE),
                            "only request scope: "+colors[i]+" "+cam+" "+context);
                }
            var dye=bag.copy(); dye.set(DataComponents.CUSTOM_MODEL_DATA,new net.minecraft.world.item.component.CustomModelData(
                    java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(0xffa95710,0xff201ad6)));
            ck(OwnWornView.hide(true,true,true,ItemDisplayContext.NONE,dye),"colored inert projection");
            for(int kind=0;kind<4;kind++){
                var changed=bag.copy();
                switch(kind){
                    case 0 -> changed.setCount(2);
                    case 1 -> {var tag=new CompoundTag();tag.putString("not_a_projection","test");changed.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));}
                    case 2 -> changed.set(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
                    default -> changed.set(DataComponents.ITEM_MODEL,Identifier.fromNamespaceAndPath("dogbackpacks","backpack/"+colors[(i+1)%6]));
                }
                ck(!OwnWornView.hide(true,true,true,ItemDisplayContext.NONE,changed),"not exact inert projection "+kind);
            }
        }
        ck(!OwnWornView.hide(true,true,true,ItemDisplayContext.NONE,ItemStack.EMPTY),"empty");
        System.out.println("DBP_CLIENT_VIEW_CHECKS_PASS "+checks);
    }
}
