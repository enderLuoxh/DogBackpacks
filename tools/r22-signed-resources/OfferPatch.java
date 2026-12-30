import java.nio.file.*;
import java.util.jar.JarFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

// r22 provides Unified as a binary plus source patches. Replace exactly the
// expected client digest operand with a verified Release, keeping the actual
// PackCodec digest, control flow, catch handler and recordPackOffer intact.
public class OfferPatch implements Opcodes {
    public static void main(String[] args) throws Exception {
        String owner = "cn/bigblackdog/backpacks/unified/";
        String release = "cn/bigblackdog/backpacks/release/Release";
        String name = owner + "Unified.class";
        ClassNode c = new ClassNode();
        try (var jar = new JarFile(args[0]); var in = jar.getInputStream(jar.getJarEntry(name))) {
            new ClassReader(in).accept(c, 0);
        }
        int hits = 0;
        for (var m : c.methods) {
            if (!m.name.equals("offer") || !m.desc.equals("(Lorg/geysermc/geyser/api/event/bedrock/SessionLoadResourcePacksEvent;)V")) continue;
            for (var ins : m.instructions.toArray()) {
                if (!(ins instanceof MethodInsnNode call) || !call.owner.equals(owner+"ApprovedPair") ||
                    !call.name.equals("accepts") || !call.desc.equals("(Ljava/lang/String;Ljava/lang/Object;L"+owner+"Unified;)Z"))
                    continue;
                var load = ins.getPrevious().getPrevious().getPrevious();
                if (!(load instanceof LdcInsnNode ldc) ||
                    !"9E7A192188A93BD9C56D74F16173F090CAB7123A713A7FBE339B78F46DE4D79D".equals(ldc.cst))
                    throw new AssertionError("Not the r22 offer site");
                m.instructions.set(load, new MethodInsnNode(INVOKESTATIC, release,"read","()L"+release+";",false));
                call.desc = "(L"+release+";Ljava/lang/Object;L"+owner+"Unified;)Z";
                hits++;
            }
        }
        if (hits != 1) throw new AssertionError("Unexpected offer call count "+hits);
        var w = new ClassWriter(0);
        c.accept(w);
        Files.write(Path.of(args[1],name), w.toByteArray());
    }
}
