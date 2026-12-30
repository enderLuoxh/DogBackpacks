package cn.bigblackdog.backpacks.release;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.HexFormat;
import java.util.regex.Pattern;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** The public key is an independent administrator-controlled trust anchor. */
public record Release(String javaPack, String cedata, String client) {
    private static final Path ROOT = File.separatorChar == '\\'
        ? Path.of("..", "dogbackpacks-trust").toAbsolutePath().normalize()
        : Path.of("/etc/dogbackpacks");

    private static final String HASH = "([0-9A-F]{64})\n";
    private static final Pattern FORMAT = Pattern.compile(
        "DogBackpacks-r22 CraftEngine-26\\.12\\.2\njava=" + HASH + "cedata=" + HASH +
        "client=" + HASH + "signature=([0-9a-f]{128})\n");

    private static byte[] trusted(String name) throws IOException {
        Path file = ROOT.resolve(name);
        for (Path p = file; p != null; p = p.getParent()) {
            var a = Files.readAttributes(p, BasicFileAttributes.class, NOFOLLOW_LINKS);
            if (a.isOther() || (p.equals(file) ? !a.isRegularFile() : !a.isDirectory()))
                throw new IOException("Invalid release path: " + p);
            if (File.separatorChar == '/') {
                var attr = Files.readAttributes(p, PosixFileAttributes.class, NOFOLLOW_LINKS);
                if (!"root".equals(attr.owner().getName()) ||
                    attr.permissions().contains(PosixFilePermission.GROUP_WRITE) ||
                    attr.permissions().contains(PosixFilePermission.OTHERS_WRITE))
                    throw new IOException("Untrusted owner or mode: " + p);
            }
        }
        try (var in = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            byte[] data = in.readNBytes(1025);
            if (data.length > 1024) throw new IOException("Oversize release file");
            return data;
        }
    }

    public static Release read() throws IOException {
        byte[] key = trusted("r22.pub");
        String text = new String(trusted("r22.release"), US_ASCII);
        var m = FORMAT.matcher(text);
        if (!m.matches()) throw new IOException("Invalid r22 release format or CE version");
        try {
            var verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(KeyFactory.getInstance("Ed25519")
                .generatePublic(new X509EncodedKeySpec(key)));
            verifier.update(text.substring(0, text.indexOf("signature=")).getBytes(US_ASCII));
            if (!verifier.verify(HexFormat.of().parseHex(m.group(4))))
                throw new IOException("Invalid r22 release signature");
        } catch (GeneralSecurityException e) {
            throw new IOException("Cannot verify r22 release", e);
        }
        return new Release(m.group(1), m.group(2), m.group(3));
    }

    public static boolean matches(Path file, String expected) throws IOException, NoSuchAlgorithmException {
        if (!Files.isRegularFile(file, NOFOLLOW_LINKS)) return false;
        var digest = MessageDigest.getInstance("SHA-256");
        try (var in = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) != -1;) digest.update(buf, 0, n);
        }
        return MessageDigest.isEqual(digest.digest(), HexFormat.of().parseHex(expected));
    }
}
