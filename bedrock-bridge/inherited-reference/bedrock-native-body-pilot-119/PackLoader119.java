package org.geysermc.geyser.session;
import java.nio.file.*;
import java.net.*;
import java.util.zip.*;
import java.io.*;
import org.geysermc.geyser.extension.*;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.network.bedrock.UpstreamPacketHandler;

public final class PackLoader119 {
 static int n;
 static void ck(boolean t,String m){if(!t)throw new AssertionError(m);n++;}
 static void origin(Class<?> c,Path p)throws Exception{
  ck(Path.of(c.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath().equals(p.toRealPath()),"wrong JAR "+c.getName());
 }
 public static void main(String[] args)throws Exception{
  var dog=Path.of(args[0]);var g=Path.of(args[1]);var ce=Path.of(args[2]);var data=Path.of(args[3]);var mc=Path.of(args[4]);
  ck(!Boolean.getBoolean(WearBody118.FLAG),"compiled production entrypoint default off");
  var geyser=WearBody118.class.getClassLoader();origin(WearBody118.class,g);origin(GeyserSession.class,g);origin(Entity.class,g);origin(UpstreamPacketHandler.class,g);
  GeyserExtensionDescription desc;
  try(var z=new ZipFile(ce.toFile());var r=new InputStreamReader(z.getInputStream(z.getEntry("extension.yml")))){desc=GeyserExtensionDescription.fromYaml(r);}
  var manager=VerifyWearBody118.raw(GeyserExtensionLoader.class);
  var map=Class.forName("org.geysermc.geyser.platform.spigot.shaded.it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap");
  VerifyWearBody118.field(GeyserExtensionLoader.class,manager,"classes",map.getConstructor().newInstance());
  try(var x=new GeyserExtensionClassLoader(manager,geyser,ce,desc);var p=new URLClassLoader(new URL[]{dog.toUri().toURL()},geyser)){
   origin(Class.forName("net.momirealms.craftengine.bedrock.geyser.CraftEngineGeyserExtension",true,x),ce);
   origin(Class.forName("net.momirealms.craftengine.bedrock.geyser.entity.display.GeyserModelDisplayEntity",true,x),ce);
   ck(Class.forName(WearBody118.class.getName(),false,x)==WearBody118.class,"real CE extension loader uses Geyser shared gate");
   origin(Class.forName("cn.bigblackdog.backpacks.integration.MountedBackProjection",false,p),dog);
   origin(Class.forName("cn.bigblackdog.backpacks.integration.PaperWearIdentity114",false,p),dog);
   origin(Class.forName("cn.bigblackdog.backpacks.integration.OriginalGroundEntry57",false,p),dog);
   var read=Class.forName("net.momirealms.craftengine.bedrock.geyser.pack.GeyserExtensionData",true,x).getMethod("read",Path.class,Path.class);
   var staging=Files.createTempDirectory(Path.of("proof"),"read-");
   var loaded=read.invoke(null,data,staging);
   ck(loaded!=null&&Files.mismatch(staging.resolve("client.mcpack"),mc)==-1,"real CE nested pack extraction exact matched bytes");
   Thread.currentThread().setContextClassLoader(x);
   try{VerifyWearBody118.main(new String[]{mc.toString()});}finally{Thread.currentThread().setContextClassLoader(geyser);}
  }
  System.out.println("NATIVE_BODY119_PACKAGED_PASS archiveChecks="+n+" actualCEExtensionClassLoader=true actualCEDATAReader=true");
 }
}

