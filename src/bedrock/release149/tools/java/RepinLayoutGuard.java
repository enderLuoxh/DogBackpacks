package cn.bigblackdog.backpacks.proof;
import java.net.*;
import java.nio.file.*;
import java.io.*;
public final class RepinLayoutGuard {
  static boolean verify(String path)throws Exception{
    try(var l=new URLClassLoader(new URL[]{Path.of(path).toUri().toURL()},null)){
      PaperFused141.pin(l);return true;
    }catch(IOException denied){return false;}
  }
  public static void main(String[]a)throws Exception{
    var where=PaperFused141.class.getProtectionDomain().getCodeSource().getLocation().toExternalForm();
    if(!where.endsWith("DogBackpacks-Native-Fused-R14-LAYOUT142-R2-LOCAL.jar")||!verify(a[0])||verify(a[1])||verify(a[2]))throw new AssertionError(where);
    System.out.println("LAYOUT142_PIN_GUARD_OK new_exact=true old_exact_refused=true missing_refused=true");
  }
}
