import java.lang.reflect.*;
import java.nio.file.*;
import java.util.logging.*;
import io.netty.buffer.*;
import io.netty.channel.embedded.EmbeddedChannel;
import com.viaversion.viaversion.api.*;
import com.viaversion.viaversion.api.platform.*;
import com.viaversion.viaversion.api.protocol.*;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;

class ViaCreativeProbe {
 static <T>T stub(Class<T> c,java.util.Map<String,Object> actions){
  return c.cast(Proxy.newProxyInstance(c.getClassLoader(),new Class[]{c},(p,m,a)->{
   if(actions.containsKey(m.getName())) return actions.get(m.getName());
   if(m.getReturnType()==boolean.class)return false;
   if(m.getReturnType()==int.class)return 0;
   throw new IllegalStateException(c.getName()+":"+m.getName());
  }));
 }
 public static void main(String[] a)throws Exception{
  var l=Logger.getLogger("ViaOffline");
  var base=Path.of(a[0]);
  var pl=stub(ViaPlatform.class,java.util.Map.of("getLogger",l,"getDataFolder",base.toFile()));
  var pm=new com.viaversion.viaversion.protocol.ProtocolManagerImpl();
  Via.init(stub(ViaManager.class,java.util.Map.of("getPlatform",pl,"getProtocolManager",pm)));
  Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey"); var p=new Protocol26_3To26_4();
  p.setServerVersion(com.viaversion.viaversion.api.protocol.version.ProtocolVersion.v26_3); p.setClientVersion(com.viaversion.viaversion.api.protocol.version.ProtocolVersion.v26_4);
  com.viaversion.viaversion.api.data.MappingDataLoader.loadGlobalIdentifiers(); if(a.length>1) {
   var o=new com.viaversion.viaversion.protocols.v26_2to26_3.Protocol26_2To26_3();
   o.setServerVersion(com.viaversion.viaversion.api.protocol.version.ProtocolVersion.v26_2);
   o.setClientVersion(com.viaversion.viaversion.api.protocol.version.ProtocolVersion.v26_3);
   o.loadMappingData();
}
p.loadMappingData();
  var c=new UserConnectionImpl(new EmbeddedChannel(),false);
  var pipeline=new com.viaversion.viaversion.protocol.ProtocolPipelineImpl(c); pipeline.add(p);
  for(int k:new int[]{1,10,29}){
   ByteBuf x=Unpooled.wrappedBuffer(Files.readAllBytes(base.resolve("creative-slot-"+k+".bin")));
   ByteBuf o=Unpooled.buffer();
   try{
    short slot=x.readShort();
        var clientItem=p.mappedTypes().lengthPrefixedItem();
    var serverItem=p.types().lengthPrefixedItem();
    var item= (a.length>1?serverItem:clientItem).read(x);
    if(a.length>1) {
       var toClient=p.getItemRewriter().handleItemToClient(c,item);
       var pkt=Unpooled.buffer();
       try {clientItem.write(pkt,toClient); item=clientItem.read(pkt); if(pkt.isReadable())throw new IllegalStateException("trailing outbound");}
       finally {pkt.release();}
    }
    if(x.isReadable())throw new IllegalStateException("unexpected remaining client bytes");
    var mapped=p.getItemRewriter().handleItemToServer(c,item);
    o.writeShort(slot);p.types().lengthPrefixedItem().write(o,mapped);
    byte[] bytes=new byte[o.readableBytes()];o.readBytes(bytes);
    Files.write(base.resolve("via-slot-"+k+".bin"),bytes);
    System.out.println("translated slot "+k+" bytes="+bytes.length);
   }finally{x.release();o.release();}
  }
 }
}
