import java.nio.file.*;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;

public final class ColdKnot {
    public static void main(String[] a)throws Exception{
        // This calls Fabric's normal loader, mod discovery & Mixin bootstrap, but never Minecraft.main.
        var knot=new Knot(EnvType.CLIENT);
        var launch=knot.init(new String[]{"--gameDir",a[0],"--version",a[1],"--assetIndex",a[1]});
        var gate=Class.forName("cn.bigblackdog.backpacks.client.OptionalPrinterGate",true,launch);
        var router=Class.forName("cn.bigblackdog.backpacks.client.ClientEntrypoint",true,launch);
        if(a.length==3)router.getMethod("onInitializeClient").invoke(router.getConstructor().newInstance());
        if(!"-".equals(a[2])){
           var render=Class.forName(a[2],false,launch);
           var inject=java.util.Arrays.stream(render.getDeclaredMethods()).anyMatch(x->x.getName().contains("dogbackpacks$ownView"));
           if(!inject)throw new AssertionError("Not actually mixed into "+a[2]);
        }
        boolean printer=(boolean)gate.getMethod("active").invoke(null);
        if(a.length==4){
           if(!printer)throw new AssertionError("Approved printer was not selected");
           var hook=Class.forName(a[3],false,launch);
           if(java.util.Arrays.stream(hook.getDeclaredMethods()).noneMatch(x->x.getName().contains("dogbackpacks$requestOnlyForMissingMaterial")))
               throw new AssertionError("Approved printer Mixin was not transformed");
        }else if(printer)throw new AssertionError("Only view was requested; printer unexpectedly active");
        System.out.println("FABRIC_KNOT_COLD_PASS "+a[1]+" loader+mixins="+(!"-".equals(a[2]))+" printer="+printer+", no Minecraft.main");
    }
}
