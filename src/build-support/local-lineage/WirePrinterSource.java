import java.nio.file.*;import java.security.*;import java.util.*;
/** Apply minimal edits to the verified printer source, not a forked implementation. */
public class WirePrinterSource{
  static String only(String s,String find,String next){if(!s.contains(find)||s.indexOf(find)!=s.lastIndexOf(find))throw new AssertionError(find);return s.replace(find,next);}
  public static void main(String[] args)throws Exception{
   Path src=Path.of(args[0]);String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(src)));
   if(!hash.equalsIgnoreCase("8C3843263C4A264637DB28580FFB4BAC745555637E11F1FEA312E42B9657A0EB"))throw new AssertionError("unrecognized source");
   var s=Files.readString(src).replace("\r\n","\n");
   s=only(s,"final int source=pick.slot();","""
       final int source=pick.slot();
       var peer0=new ArrayList<>(before.subList(0,36));if(source<36)peer0.set(source,ItemStack.EMPTY);
       var peer1=new ArrayList<>(peer0);peer1.set(dest,output);
       // Reserve AFTER all original printer, slot and permission checks; before physical writes.
       var receipt=NativeTicketBridge.reserve(engine.wornCodec(),selected.inner(),updatedInner,"player:"+owner+":"+source,peer0,peer1);
       """);
   s=only(s,"return Result.APPLIED;","return NativeCuts.finish(receipt,true)?Result.APPLIED:Result.QUARANTINED;");
   s=only(s,"if(noDestination&&restore(slots,source,selected.root(),remainder)&&unchanged(slots,before))return Result.UNCHANGED;",
       "if(noDestination&&restore(slots,source,selected.root(),remainder)&&unchanged(slots,before))return NativeCuts.finish(receipt,false)?Result.UNCHANGED:Result.QUARANTINED;");
   Files.writeString(Path.of(args[1]),s,StandardOpenOption.CREATE_NEW);
  }
}
