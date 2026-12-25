import java.nio.file.*;
import java.util.zip.ZipFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/// Creates a test-only copy of RecipeUtil with two mock I/O seams.
/// Never emit this class into a deployment jar.
public final class StageRecipeFixture {
    static final String R = "org/geysermc/geyser/inventory/recipe/";
    static final String U = R + "RecipeUtil";
    static final String P = "org/geysermc/geyser/session/GeyserSession";
    static final String D = "org/geysermc/mcprotocollib/protocol/data/game/recipe/display/slot/SlotDisplay";
    static final String PAIR = "org/geysermc/geyser/platform/spigot/shaded/it/unimi/dsi/fastutil/Pair";
    static final String COMBO = "(L"+P+";L"+D+";Ljava/util/List;)L"+PAIR+";";
    static final String BASE = "(L"+P+";L"+D+";)";
    public static void main(String[] a) throws Exception{
        if (a.length != 2) throw new IllegalArgumentException("probe.jar test-only-dir");
        var node=new ClassNode();
        var w = Path.of(a[1]).resolve(U + ".class");
        byte[] data;
        try (var z = new ZipFile(a[0]); var in = z.getInputStream(z.getEntry(U + ".class"))) {
            data = in.readAllBytes();
        }
        var reader = new ClassReader(data);
        reader.accept(node, 0);
        int input = 0, output = 0;
        for (var m : node.methods) if (m.name.equals("combinations") && m.desc.equals(COMBO)) {
            for (var ins : m.instructions.toArray()) {
                if (!(ins instanceof MethodInsnNode c) || !c.owner.equals(U) || !c.desc.startsWith(BASE)) continue;
                if (c.name.equals("translateToInput") && c.desc.endsWith("Ljava/util/List;")) {
                    m.instructions.set(c,new MethodInsnNode(Opcodes.INVOKESTATIC,R+"OfflineFusionPreviewChecks","translatedInput",c.desc,false));
                    input++;
                } else if (c.name.equals("translateToOutput") && c.desc.endsWith("L"+PAIR+";")) {
                    m.instructions.set(c,new MethodInsnNode(Opcodes.INVOKESTATIC,R+"OfflineFusionPreviewChecks","translatedOutput",c.desc,false));
                    output++;
                }
            }
        }
        if (input != 1 || output != 1) throw new AssertionError("fixture seams not exact: "+input+"/"+output);
        var writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        Files.createDirectories(w.getParent());
        Files.write(w,writer.toByteArray(),StandardOpenOption.CREATE_NEW);
    }
}
