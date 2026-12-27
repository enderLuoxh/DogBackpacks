package cn.bigblackdog.backpacks.client;

import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.*;

public final class OptionalViewGate implements IMixinConfigPlugin {
    private ViewAbi selected;
    private String prefix;
    @Override public void onLoad(String mixinPackage){
        prefix=mixinPackage+".";
        try{
            var loader=FabricLoader.getInstance();
            var row=ViewAbi.select(ClientVersion.game(),Runtime.version().feature(),loader.getMappingResolver().getCurrentRuntimeNamespace());
            if(row!=null&&hasRenderMethod(row,OptionalViewGate.class.getClassLoader())){
                selected=row;
                ViewRuntime.select(row);
            }
        }catch(RuntimeException|LinkageError unavailable){ selected=null; }
    }
    static boolean hasRenderMethod(ViewAbi row,ClassLoader loader){
        try(var in=loader.getResourceAsStream(row.renderClass()+".class")){
            if(in==null)return false;
            var result=new boolean[1];
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9){
                @Override public MethodVisitor visitMethod(int access,String name,String desc,String sig,String[] ex){
                    if(name.equals(row.renderName())&&desc.equals(row.renderDescriptor())
                         &&(access&(Opcodes.ACC_PUBLIC|Opcodes.ACC_STATIC))==Opcodes.ACC_PUBLIC)result[0]=true;
                    return null;
                }
            },ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
            return result[0];
        }catch(java.io.IOException|RuntimeException|LinkageError err){return false;}
    }
    @Override public List<String> getMixins(){return selected==null?List.of():List.of(selected.mixin());}
    @Override public boolean shouldApplyMixin(String target,String mixin){
        return selected!=null&&mixin.equals(prefix+selected.mixin())&&target.equals(selected.renderClass().replace('/','.'));
    }
    @Override public String getRefMapperConfig(){return null;}
    @Override public void acceptTargets(Set<String> mine,Set<String> others){}
    @Override public void preApply(String target,ClassNode node,String mixin,IMixinInfo info){}
    @Override public void postApply(String target,ClassNode node,String mixin,IMixinInfo info){}
}
