package cn.bigblackdog.backpacks.client;

import net.fabricmc.api.ClientModInitializer;

/** Keep modern networking types out of the shared entrypoint descriptor/constant pool. */
public final class ClientEntrypoint implements ClientModInitializer {
    @Override public void onInitializeClient(){
        if(!ClientVersion.printerRuntime()||!OptionalPrinterGate.active())return;
        try{
            var clazz=Class.forName("work.jzrxh.dogbackpacks.printer.UniversalInitializer",true,getClass().getClassLoader());
            var initializer=(ClientModInitializer)clazz.getConstructor().newInstance();
            initializer.onInitializeClient();
        }catch(ReflectiveOperationException|RuntimeException|LinkageError err){
            System.err.println("[DogBackpacks client] Optional printer initialization failed; first-person view unchanged");
        }
    }
}
