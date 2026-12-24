package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.function.BooleanSupplier;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.minecraft.world.item.ItemStack;

/** Two outputs, one synchronous commit, with compensating writes only after positive identity readback. */
final class FusionSplit {
    enum Result { OK,FULL,DENIED,QUARANTINED }
    interface Port { ItemStack get(int position);void set(int position,ItemStack item);boolean ready();int extras(UUID bag); }
    /** Source is player hand (0..8) or smithing equipment (36). Two outputs go to real player inventory. */
    static Result run(BackpackEngine engine,ArmorFusion fusion,UUID player,Port port,int source,ItemStack expected){
        if(source<0||source>8&&source!=36)return Result.DENIED;
        try{
            if(!port.ready()||!engine.canDress(player))return Result.DENIED;
            List<ItemStack> before=new ArrayList<>();for(int i=0;i<(source==36?37:36);i++)before.add(port.get(i).copy());
            if(!ItemStack.matches(before.get(source),expected))return Result.DENIED;
            var parts=fusion.split(expected);var id=NmsMenuData.read(parts.bag()).instance();engine.checkCraftRoot(parts.bag(),player);
            if(port.extras(id)!=0)return Result.DENIED;
            int a=source==36?-1:source,b=-1;
            for(int n=0;n<36;n++){int i=(n+9)%36;
                if(i!=source){var item=before.get(i);
                    if(BackpackEngine.sameBag(item,id))return Result.DENIED;
                    if(ArmorFusion.isFused(item)&&BackpackEngine.sameBag(fusion.bag(item),id))return Result.DENIED;}
                if(i!=source&&before.get(i).isEmpty()){if(a<0)a=i;else if(b<0)b=i;}
            }
            if(a<0||b<0)return Result.FULL;if(!port.ready()||!same(port,before)||port.extras(id)!=0)return Result.DENIED;
            var after=new ArrayList<>(before);after.set(source,ItemStack.EMPTY);after.set(a,parts.armor());after.set(b,parts.bag());
            try{if(source!=a)port.set(source,ItemStack.EMPTY);port.set(a,parts.armor().copy());port.set(b,parts.bag().copy());
                if(!port.ready()||!same(port,after)||port.extras(id)!=0)throw new IllegalStateException("split verification");return Result.OK;
            }catch(RuntimeException|LinkageError failure){
                try{
                    // Do not restore a source when any unrelated mutation or ownership change makes the image ambiguous.
                    for(int i=0;i<before.size();i++)if(i!=a&&i!=b&&i!=source&&!ItemStack.matches(port.get(i),before.get(i)))throw new IllegalStateException();
                    if(!port.ready()||port.extras(id)!=0)throw new IllegalStateException();
                    if(ItemStack.matches(port.get(b),parts.bag()))port.set(b,ItemStack.EMPTY);
                    if(ItemStack.matches(port.get(a),parts.armor()))port.set(a,ItemStack.EMPTY);
                    if(port.get(b).isEmpty()&&(a==source||port.get(a).isEmpty())&&port.get(source).isEmpty())port.set(source,expected.copy());
                    if(same(port,before))return Result.DENIED;
                }catch(RuntimeException|LinkageError unknown){/* Preserve evidence; never blindly restore duplicate roots. */}
                engine.freezeWear(id);return Result.QUARANTINED;
            }
        }catch(RuntimeException|LinkageError invalid){return Result.DENIED;}
    }
    private static boolean same(Port p,List<ItemStack> image){for(int i=0;i<image.size();i++)if(!ItemStack.matches(image.get(i),p.get(i)))return false;return true;}
}
