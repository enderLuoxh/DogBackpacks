import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

final class PatchSupportBlast157 implements Opcodes {
    static final String ROOT="cn/bigblackdog/backpacks/integration/";
    static final String HOST=ROOT+"OriginalGroundEvents56";
    static final String MOD=ROOT+"SupportBlast157";
    static final String ENTITY="Lorg/bukkit/event/entity/EntityExplodeEvent;";
    static final String BREAK="Lorg/bukkit/event/block/BlockBreakEvent;";
    static final String BLOCK="Lorg/bukkit/block/Block;";
    static String sha(byte[] b)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
    static MethodNode need(ClassNode c,String name,String desc){
        return c.methods.stream().filter(m->m.name.equals(name)&&m.desc.equals(desc)).findFirst().orElseThrow();
    }
    static byte[] patch(byte[] raw) {
        var node=new ClassNode(); new ClassReader(raw).accept(node,0);
        var method=need(node,"explosion","("+ENTITY+")V");
        var original=need(node,"supportBreak","("+BREAK+")V");
        var support=new MethodNode(ASM9,ACC_PRIVATE|ACC_SYNTHETIC,"blastSupportBreak158",original.desc,
            original.signature,original.exceptions.toArray(String[]::new));
        original.accept(support);
        node.methods.add(support);
        var calls=Arrays.stream(support.instructions.toArray()).filter(MethodInsnNode.class::isInstance)
            .map(MethodInsnNode.class::cast).toList();
        var starts=calls.stream().filter(c->c.owner.equals(ROOT+"SupportDrop63")&&c.name.equals("begin")).toList();
        var tasks=calls.stream().filter(c->c.owner.equals("org/bukkit/scheduler/BukkitScheduler")&&c.name.equals("runTask")
            && c.desc.equals("(Lorg/bukkit/plugin/Plugin;Ljava/lang/Runnable;)Lorg/bukkit/scheduler/BukkitTask;")).toList();
        if(starts.size()!=1||tasks.size()!=1||calls.indexOf(starts.getFirst())>=calls.indexOf(tasks.getFirst())
           ||!(starts.getFirst().getNext() instanceof VarInsnNode v)||v.getOpcode()!=ASTORE||v.var!=10
           ||tasks.getFirst().getNext().getOpcode()!=POP)
            throw new IllegalStateException("Unrecognized audited support staging seam");
        var mark=new InsnList();
        mark.add(new InsnNode(DUP));
        mark.add(new VarInsnNode(ALOAD,1));mark.add(new InsnNode(SWAP));
        mark.add(new VarInsnNode(ALOAD,0));mark.add(new FieldInsnNode(GETFIELD,HOST,"supportDrop","L"+ROOT+"SupportDrop63;"));
        mark.add(new VarInsnNode(ALOAD,10));
        mark.add(new VarInsnNode(ALOAD,0));mark.add(new FieldInsnNode(GETFIELD,HOST,"held","Ljava/util/Set;"));
        mark.add(new VarInsnNode(ALOAD,2));mark.add(new MethodInsnNode(INVOKEVIRTUAL,HOST+"$At","tag","()[B",false));
        mark.add(new MethodInsnNode(INVOKESTATIC,MOD,"noteStaged","("+BREAK+"Lorg/bukkit/scheduler/BukkitTask;L"+
            ROOT+"SupportDrop63;L"+ROOT+"SupportDrop63$Row;Ljava/util/Set;[B)V",false));
        support.instructions.insert(tasks.getFirst(),mark);
        need(node,"stored","("+BLOCK+")Z");
        var old=Arrays.stream(method.instructions.toArray()).filter(InvokeDynamicInsnNode.class::isInstance)
            .map(InvokeDynamicInsnNode.class::cast).findFirst().orElseThrow();
        if(old.bsmArgs.length!=3 || !(old.bsmArgs[1] instanceof Handle h) ||
           !h.getOwner().equals(HOST)||!h.getName().equals("protects"))throw new IllegalStateException("Unexpected old predicate");
        if(Arrays.stream(method.instructions.toArray()).filter(n->n instanceof MethodInsnNode call&&call.name.equals("removeIf")).count()!=1)
            throw new IllegalStateException("Unexpected explosion guard");
        var predicate="(L"+HOST+";)Ljava/util/function/Predicate;";
        var consumer="(L"+HOST+";)Ljava/util/function/Consumer;";
        var body=method.instructions; body.clear(); method.tryCatchBlocks.clear(); method.localVariables=null;
        body.add(new VarInsnNode(ALOAD,1));
        body.add(new VarInsnNode(ALOAD,0));
        body.add(new InvokeDynamicInsnNode("test",predicate,old.bsm,old.bsmArgs));
        body.add(new VarInsnNode(ALOAD,0));
        body.add(new InvokeDynamicInsnNode("test",predicate,old.bsm,Type.getMethodType("(Ljava/lang/Object;)Z"),
            new Handle(H_INVOKEVIRTUAL,HOST,"stored","("+BLOCK+")Z",false),Type.getMethodType("("+BLOCK+")Z")));
        body.add(new VarInsnNode(ALOAD,0));
        body.add(new InvokeDynamicInsnNode("accept",consumer,old.bsm,Type.getMethodType("(Ljava/lang/Object;)V"),
            new Handle(H_INVOKEVIRTUAL,HOST,"blastSupportBreak158","("+BREAK+")V",false),Type.getMethodType("("+BREAK+")V")));
        body.add(new MethodInsnNode(INVOKESTATIC,MOD,"handle","("+ENTITY+"Ljava/util/function/Predicate;Ljava/util/function/Predicate;Ljava/util/function/Consumer;)V",false));
        body.add(new InsnNode(RETURN));
        var writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);node.accept(writer);return writer.toByteArray();
    }
    static byte[] read(JarFile jar,String name)throws Exception {
        try(var in=jar.getInputStream(jar.getJarEntry(name))){return in.readAllBytes();}
    }
    public static void main(String[] args)throws Exception {
        if(args.length!=4)throw new IllegalArgumentException("exact-original-551C.jar input.jar compiled-dir out.jar");
        try(var baseline=new JarFile(args[0]);var in=new JarFile(args[1])){
            var host=HOST+".class";
            var baselineBytes=read(baseline,host);
            if(!sha(Files.readAllBytes(Path.of(args[0]))).equals("551c944e68471263cc1f96385e280bb84215882bf347270d51914cee45c87310"))
                throw new IllegalStateException("wrong baseline");
            var inputHost=read(in,host);
                        if(!Arrays.equals(baselineBytes,inputHost)) {
                String pair="f04a0c556b17b7be84889870590edd700d1b8de1432ee4bb665f226bce8438dd";
                String pairHost="14e9083185fcc2686325c7ae48ac739270549bd597b3ac6f2669b87aaaec2fa7";
                if(!sha(Files.readAllBytes(Path.of(args[1]))).equals(pair)||!sha(inputHost).equals(pairHost))
                    throw new IllegalStateException("ground host changed; needs reviewed exact rebase");
            }
            for(var e:in.stream().toList())if(e.getName().startsWith(MOD))throw new IllegalStateException("already patched");
            var additions=List.of(MOD+".class",MOD+"$Key.class",MOD+"$View.class");
            try(var out=new JarOutputStream(Files.newOutputStream(Path.of(args[3]),StandardOpenOption.CREATE_NEW))){
                for(var e:in.stream().toList()){
                    var name=e.getName(); var o=new JarEntry(name);o.setTime(0);out.putNextEntry(o);
                    if(!e.isDirectory())out.write(name.equals(host)?patch(inputHost):read(in,name));out.closeEntry();
                }
                for(var name:additions){
                    var o=new JarEntry(name);o.setTime(0);out.putNextEntry(o);
                    out.write(Files.readAllBytes(Path.of(args[2],name)));out.closeEntry();
                }
            }
            System.out.println("SUPPORT_BLAST_OFFLINE_HASH="+sha(Files.readAllBytes(Path.of(args[3]))));
        }
    }
}
