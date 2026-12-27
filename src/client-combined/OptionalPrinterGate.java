package cn.bigblackdog.backpacks.client;

import java.util.*;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.*;

/** Java 21 boundary. No modern or printer class is linked on a 1.21.x client or when the optional API is absent. */
public final class OptionalPrinterGate implements IMixinConfigPlugin {
    private IMixinConfigPlugin current;
    private static volatile boolean active;
    public static boolean active(){return active;}
    @Override public void onLoad(String mixinPackage){
        active=false;
        if(!ClientVersion.printerRuntime())return;
        try{
            var clazz=Class.forName("work.jzrxh.dogbackpacks.printer.PrinterMixinGate",true,getClass().getClassLoader());
            var candidate=(IMixinConfigPlugin)clazz.getConstructor().newInstance();
            candidate.onLoad(mixinPackage);
            current=candidate;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError err){
            System.err.println("[DogBackpacks client] Printer adapter unavailable; view behavior unchanged");
        }
    }
    @Override public List<String> getMixins(){
        if(current==null)return List.of();
        try{
            var selected=current.getMixins();
            active=selected!=null&&selected.size()==1;
            return active?selected:List.of();
        }catch(RuntimeException|LinkageError unavailable){ active=false;return List.of(); }
    }
    @Override public boolean shouldApplyMixin(String target, String mixin){
        try{return current!=null&&current.shouldApplyMixin(target,mixin);}
        catch(RuntimeException|LinkageError unavailable){active=false;return false;}
    }
    @Override public String getRefMapperConfig(){return null;}
    @Override public void acceptTargets(Set<String> mine,Set<String> others){}
    @Override public void preApply(String target,ClassNode node,String mixin,IMixinInfo info){}
    @Override public void postApply(String target,ClassNode node,String mixin,IMixinInfo info){}
}
