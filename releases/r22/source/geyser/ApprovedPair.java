package cn.bigblackdog.backpacks.unified;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
final class ApprovedPair {
  // Only the CE 26.12.2 pair audited by map.py. The previous JAR stays paired with its old data.
  static boolean accepts(String expected, Object actual, Unified self) throws Exception {
    if (!expected.equals(actual)) return false;
    var data=self.dataFolder().resolveSibling("craftengine").resolve("data").resolve("craftengine.cedata");
    var digest=MessageDigest.getInstance("SHA-256");
    try (var in=Files.newInputStream(data)) {
      byte[] buf=new byte[65536];
      for (int n; (n=in.read(buf))!=-1;) digest.update(buf,0,n);
    }
    return MessageDigest.isEqual(digest.digest(), HexFormat.of().parseHex("A728CB8DB0A42C4478B7760D943C1714DD763CF3B7C1CFE97CBF3CE563878558"));
  }
}
