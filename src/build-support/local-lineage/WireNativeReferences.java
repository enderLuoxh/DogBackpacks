import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
/** Keep the concrete ArmorBagStorage type so existing wear/world/permission checks still run.
 * Install only in BackpackService.open; preview/recipes/printer do not auto-enable a view. */
class WireNativeReferences {
    static final String P=WireNativeHopper.P, A=P+"ArmorBagStorage", I="Lnet/minecraft/world/item/ItemStack;", R="L"+P+"ReferencedRoot;", S="L"+P+"BackpackEngine$Storage;", V="L"+P+"ProjectionCarrier;";
    static ClassNode load(ZipFile z,String name)throws Exception {var n=new ClassNode();try(var in=z.getInputStream(z.getEntry(name+".class"))){new ClassReader(in).accept(n,0);}return n;}
    static void save(Path dir,ClassNode n)throws Exception {var w=new ClassWriter(ClassWriter.COMPUTE_MAXS);n.accept(w);var dst=dir.resolve(n.name+".class");Files.createDirectories(dst.getParent());Files.write(dst,w.toByteArray(),StandardOpenOption.CREATE_NEW);}
    static MethodNode method(ClassNode a,String name,String desc){var m=new MethodNode(ACC_PUBLIC,name,desc,null,null);a.methods.add(m);return m;}
    static MethodNode find(ClassNode a,String n,String d){var l=a.methods.stream().filter(m->m.name.equals(n)&&m.desc.equals(d)).toList();if(l.size()!=1)throw new AssertionError(n+d);return l.getFirst();}
    static void fieldAccess(ClassNode a,String field,String type,String method,boolean write){
        var m=method(a,method,write?"("+type+")V":"()"+type);m.visitVarInsn(ALOAD,0);
        if(write)m.visitVarInsn(ALOAD,1);m.visitFieldInsn(write?PUTFIELD:GETFIELD,A,field,type);
        m.visitInsn(write?RETURN:type.equals("I")?IRETURN:ARETURN);
    }
    public static void main(String[] args)throws Exception{
        var dir=Path.of(args[1]);try(var z=new ZipFile(args[0])){
            var a=load(z,A);
            if(a.fields.stream().noneMatch(f->f.name.equals("address")&&f.desc.equals("I"))||a.interfaces.contains(P+"ProjectionCarrier"))throw new AssertionError("unrecognized armor view");
            a.interfaces.add(P+"ProjectionCarrier");a.fields.add(new FieldNode(ACC_PRIVATE,"referenceView",R,null,null));
            find(a,"get","(I)"+I).name="physicalGet";find(a,"set","(I"+I+")V").name="physicalSet";
            fieldAccess(a,"referenceView",R,"projection",false);fieldAccess(a,"referenceView",R,"projection",true);fieldAccess(a,"address","I","address",false);
            var g=method(a,"get","(I)"+I);g.visitVarInsn(ALOAD,0);g.visitVarInsn(ILOAD,1);g.visitMethodInsn(INVOKESTATIC,P+"ArmorRefHooks","get","("+V+"I)"+I,false);g.visitInsn(ARETURN);
            var s=method(a,"set","(I"+I+")V");s.visitVarInsn(ALOAD,0);s.visitVarInsn(ILOAD,1);s.visitVarInsn(ALOAD,2);s.visitMethodInsn(INVOKESTATIC,P+"ArmorRefHooks","set","("+V+"I"+I+")V",false);s.visitInsn(RETURN);save(dir,a);
            var service=load(z,P+"BackpackService");int sites=0;for(var m:service.methods)if(m.name.equals("open"))for(var ins:m.instructions)if(ins instanceof MethodInsnNode i&&i.owner.equals(P+"BackpackEngine")&&i.name.equals("open")&&i.desc.startsWith("(Ljava/util/UUID;"+S)){
                m.instructions.insertBefore(i,new InsnNode(DUP));m.instructions.insertBefore(i,new MethodInsnNode(INVOKESTATIC,P+"ArmorRefHooks","enable","("+S+")V",false));sites++;
            }
            if(sites!=1)throw new AssertionError("expected one held/worn menu open, found "+sites);save(dir,service);
            System.out.println("Pinned concrete ArmorBagStorage remains concrete and bound by held/worn BackpackService.open; no session on preview");
        }
    }
}
