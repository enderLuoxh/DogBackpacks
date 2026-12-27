import java.nio.file.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
// Writes a single isolated class file for the pinned r13 developer fixture, never a server JAR.
class WireNativeHopper {
    static final String P="cn/bigblackdog/backpacks/integration/";
    static final String N=P+"GroundHopper65Native", C=P+"GroundHopper65Core";
    public static void main(String[] args)throws Exception{
        ClassNode c=new ClassNode();
        try(ZipFile z=new ZipFile(args[0]);var in=z.getInputStream(z.getEntry(N+".class"))){
            new ClassReader(in).accept(c,0);
        }
        int matches=0;
        for(var m:c.methods)for(var ins:m.instructions)if(ins instanceof MethodInsnNode i &&
                i.getOpcode()==Opcodes.INVOKESTATIC&&i.owner.equals(C)&&i.name.equals("commit")){
            if(!m.name.equals("execute")||!i.desc.equals("(L"+C+"$Port;L"+C+"$Plan;[B[B)L"+C+"$Commit;"))throw new AssertionError("signature mismatch");
            matches++;m.instructions.insertBefore(i,new VarInsnNode(Opcodes.ALOAD,1));
            m.instructions.insertBefore(i,new MethodInsnNode(Opcodes.INVOKEVIRTUAL,N+"$Signal","route","()L"+C+"$Route;",false));
            i.owner=P+"NativeHopperBoundary";i.name="live";i.desc=i.desc.replace(")L","L"+C+"$Route;)L");
        }
        if(matches!=1)throw new AssertionError("unrecognized native hook count "+matches);
        var out=Path.of(args[1],N+".class");if(Files.exists(out))throw new IllegalStateException("existing output");
        var writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(writer);Files.createDirectories(out.getParent());
        Files.write(out,writer.toByteArray(),StandardOpenOption.CREATE_NEW);
        ClassNode menu=new ClassNode();
        try(ZipFile z=new ZipFile(args[0]);var in=z.getInputStream(z.getEntry(P+"BackpackEngine.class"))){
            new ClassReader(in).accept(menu,0);
        }
        matches=0;
        for(var m:menu.methods)for(var ins:m.instructions)if(ins instanceof MethodInsnNode i&&i.getOpcode()==Opcodes.INVOKESTATIC&&i.owner.equals(P+"MenuJournal")&&i.name.equals("begin")){
            if(!m.name.equals("commit")||!i.desc.equals("(L"+P+"BackpackNbt;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)L"+P+"MenuJournal;"))throw new AssertionError("unrecognized menu hook");
            matches++; for(int v:new int[]{1,2,3,4,9,10})m.instructions.insertBefore(i,new VarInsnNode(Opcodes.ALOAD,v));i.owner=P+"NativeTicketBridge";
            i.desc=i.desc.replace(")L","L"+P+"BackpackEngine$Session;L"+P+"BackpackEngine$Storage;Ljava/util/List;Ljava/util/List;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)L");
        }
        if(matches!=1)throw new AssertionError("wrong menu hook count "+matches);
        int ends=0;for(var m:menu.methods)if(m.name.equals("commit"))for(var ins:m.instructions)if(ins instanceof MethodInsnNode i&&i.owner.equals(P+"MenuJournal")&&i.name.equals("finish")&&i.desc.equals("(Z)Z")){
            ends++;i.setOpcode(Opcodes.INVOKESTATIC);i.owner=P+"NativeCuts";i.desc="(L"+P+"MenuJournal;Z)Z";
        }
        if(ends!=2)throw new AssertionError("unexpected number of completion points "+ends);
        writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);menu.accept(writer);
        Files.write(Path.of(args[1],P+"BackpackEngine.class"),writer.toByteArray(),StandardOpenOption.CREATE_NEW);
        System.out.println("Pinned r13 native BackpackEngine.commit ticket bound to shared InventoryCommit");
        System.out.println("Pinned r13 ground native execute: replaced the sole matched final commit call; unchanged stack descriptor");
    }
}
