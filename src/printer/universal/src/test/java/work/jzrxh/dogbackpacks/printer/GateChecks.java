package work.jzrxh.dogbackpacks.printer;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class GateChecks {
  record Mock(String id,String version,Map<String,String> files) implements PrinterMixinGate.Installed {
    public boolean owns(String resource){return files.containsKey(resource);}
    public String digest(String resource){return files.get(resource);}
  }
  static int checks;
  static void ensure(boolean test){if(!test)throw new AssertionError("Gate check "+checks); checks++;}
  public static void main(String[] args) throws Exception {
    var routes=PrinterMixinGate.routes(Files.newInputStream(Path.of("seed/dogbackpacks_printer_routes.tsv")));
    var pairs=new HashSet<String>();
    for(var row:routes){
      Map<String,String> files=new HashMap<>();files.put(row.target(),row.targetHash());if(!row.helper().equals("-"))files.put(row.helper(),row.helperHash());
      var single=new Mock(row.id(),row.version(),files);
      var expected=PrinterMixinGate.choose(row.game(),List.of(single),routes);
      ensure(expected!=null&&expected.mixin().equals(row.mixin())&&expected.target().equals(row.target()));
      pairs.add(row.game()+"/"+row.mixin());
      ensure(PrinterMixinGate.choose(row.game(),List.of(),routes)==null);
      ensure(PrinterMixinGate.choose("26.99",List.of(single),routes)==null);
      ensure(PrinterMixinGate.choose(row.game(),List.of(new Mock(row.id(),"unknown",files)),routes)==null);
      ensure(PrinterMixinGate.choose(row.game(),List.of(single,new Mock(row.id(),"different",Map.of())),routes)==null);
      ensure(PrinterMixinGate.choose(row.game(),List.of(single,new Mock("unapproved-fork","1",Map.of(row.target(),row.targetHash()))),routes)==null);
      if(!row.helper().equals("-")){
        ensure(PrinterMixinGate.choose(row.game(),List.of(single,new Mock("unapproved-helper","1",Map.of(row.helper(),row.helperHash()))),routes)==null);
        var tampered=new HashMap<>(files);tampered.put(row.helper(),"unknown");
        ensure(PrinterMixinGate.choose(row.game(),List.of(new Mock(row.id(),row.version(),tampered)),routes)==null);
      }
      var corrupted=new HashMap<>(files);corrupted.put(row.target(),"unknown");
      ensure(PrinterMixinGate.choose(row.game(),List.of(new Mock(row.id(),row.version(),corrupted)),routes)==null);
      ensure(PrinterMixinGate.choose(row.game(),List.of(single,new Mock("other","1",Map.of())),routes)!=null);
    }
    ensure(pairs.size()==21);
    ensure(new PrinterMixinGate().getMixins().isEmpty());
    ensure(!new PrinterMixinGate().shouldApplyMixin("any","any"));
    System.out.println("UNIVERSAL_GATE_OFFLINE_CHECKS "+checks+" across "+pairs.size()+" combinations; "+routes.size()+" unique upstream signature routes");
  }
}
