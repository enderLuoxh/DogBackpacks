package cn.bigblackdog.backpacks.client;

import cn.bigblackdog.backpacks.view.SelfBackpackView;
import java.lang.invoke.MethodType;
import java.lang.reflect.*;

public final class ViewRuntime {
    private static ViewAbi target;
    private static Binding binding;
    private static boolean unavailable;
    private ViewRuntime(){}
    static void select(ViewAbi row){target=row;}

    public static void check(Object display,Object state){
        if(unavailable||target==null||display==null||state==null)return;
        try{
            var b=binding;
            if(b==null){b=new Binding(target.bindings(),display.getClass().getClassLoader());binding=b;}
            b.tryHide(display,state);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError err){
            unavailable=true;
            System.err.println("[DogBackpacks client] Local render bindings unavailable; vanilla view retained");
        }
    }

    public static boolean hideBeforeRender(Object display){
        if(unavailable||target==null||display==null)return false;
        try{
            var b=binding;
            if(b==null){b=new Binding(target.bindings(),display.getClass().getClassLoader());binding=b;}
            return b.shouldHide(display);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError err){
            unavailable=true;
            System.err.println("[DogBackpacks client] Optional culling bounds unavailable; view left vanilla");
            return false;
        }
    }

    static final class Binding {
        final Method client,camEntity,camType,isFirst,vehicle,render,stack,component,namespace,path,clear;
        final Field local,opts,model,item;
        Binding(String[][] row,ClassLoader loader)throws ReflectiveOperationException{
            client=method(row[0],loader);local=field(row[1],loader);camEntity=method(row[2],loader);opts=field(row[3],loader);
            camType=method(row[4],loader);isFirst=method(row[5],loader);vehicle=method(row[6],loader);render=method(row[7],loader);
            stack=method(row[8],loader);model=field(row[9],loader);component=method(row[10],loader);
            namespace=method(row[11],loader);path=method(row[12],loader);item="-".equals(row[13][0])?null:field(row[13],loader);clear=item==null?null:method(row[14],loader);
        }
        private static Class<?> cl(String n,ClassLoader l)throws ClassNotFoundException{return Class.forName(n.replace('/','.'),false,l);}
        private static Method method(String[] a,ClassLoader l)throws ReflectiveOperationException{
            var sig=MethodType.fromMethodDescriptorString(a[2],l);
            var m=cl(a[0],l).getMethod(a[1],sig.parameterArray());
            if(m.getReturnType()!=sig.returnType())throw new NoSuchMethodException(a[1]);
            return m;
        }
        private static Field field(String[] a,ClassLoader l)throws ReflectiveOperationException{
            var f=cl(a[0],l).getField(a[1]);
            if(f.getType()!=MethodType.fromMethodDescriptorString("()"+a[2],l).returnType())throw new NoSuchFieldException(a[1]);
            return f;
        }
        void tryHide(Object display,Object state)throws ReflectiveOperationException{
            if(clear!=null&&shouldHide(display))clear.invoke(item.get(state));
        }
        boolean shouldHide(Object display)throws ReflectiveOperationException{
            if(!render.getDeclaringClass().isInstance(display))return false;
            var mc=client.invoke(null);
            if(mc==null)return false;
            var player=local.get(mc);
            if(player==null||camEntity.invoke(mc)!=player||vehicle.invoke(display)!=player)return false;
            var camera=camType.invoke(opts.get(mc));
            if(!Boolean.TRUE.equals(isFirst.invoke(camera)))return false;
            var shown=render.invoke(display);
            if(shown==null)return false;
            var held=stack.invoke(shown);
            if(held==null)return false;
            var modelId=component.invoke(held,model.get(null));
            return modelId!=null&&SelfBackpackView.hide(true,true,true,(String)namespace.invoke(modelId),(String)path.invoke(modelId));
        }
    }
}