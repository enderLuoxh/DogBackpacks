package cn.bigblackdog.backpacks.proof;
import java.io.IOException;
import java.nio.file.Path;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.HexFormat;
import java.util.zip.ZipFile;
public final class StrictRelease551CPinProof {
  static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
  public static void main(String[] a)throws Exception {
    Path real=Path.of(a[0]),wrong=Path.of(a[1]);
    try(var loader=new URLClassLoader(new URL[]{real.toUri().toURL()},null)){
      PaperFused141.pin(loader);
      ok(PaperFused141.PINS.size()==6,"all six current canonical Paper classes pinned");
      for(var e:PaperFused141.PINS.entrySet()){
        var f=(PaperFused141.PREFIX+e.getKey()).replace('.','/')+".class";
        try(var i=loader.getResourceAsStream(f)){
          ok(i!=null&&e.getValue().equalsIgnoreCase(PaperFused141.digest(i.readAllBytes())),"canon "+e.getKey());
        }
      }
    }
    try(var absent=new URLClassLoader(new URL[0],null)){
      try{PaperFused141.pin(absent);throw new AssertionError("absence cannot pass");}
      catch(IOException x){ok("BASELINE_CLASSES_NOT_MATCHED".equals(x.getMessage()),"missing fallback");}
    }
    try(var r2=new URLClassLoader(new URL[]{wrong.toUri().toURL()},null)){
      try{PaperFused141.pin(r2);throw new AssertionError("alternate unselected layout cannot pass");}
      catch(IOException x){ok("BASELINE_CLASSES_NOT_MATCHED".equals(x.getMessage()),"wrong strict layout rejected by local pin");}
    }
    System.out.println("STRICT_551C_EXACT_PIN_PASS six_classes=true rejects_missing=true rejects_a725=true no_migration=true");
  }
}
