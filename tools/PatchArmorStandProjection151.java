import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Offline patch: two cosmetic lifecycle call-sites. No Paper/Geyser startup, no existing archive overwrite. */
public final class PatchArmorStandProjection151 {
    static final String PKG="cn/bigblackdog/backpacks/integration/";
    static final String SERVICE=PKG+"BackpackService";
    static final String PROJ=PKG+"ArmorStandBackProjection151";
    static final String START="(L"+SERVICE+";Lorg/bukkit/plugin/Plugin;L"+PKG+"BackpackEngine;L"+PKG+"ArmorFusion;)V";
    static final String STOP="(L"+SERVICE+";)V";
    static final String ENABLE="(L"+PKG+"ArmorFusion;)V";
    static final String ENTRY=SERVICE+".class";
    static final Set<String> ADDED=Set.of(PROJ+".class",PROJ+"$View.class",PROJ+"$Snapshot.class");

    static void must(boolean b,String details){if(!b)throw new IllegalArgumentException(details);}
    static ClassNode parse(byte[] b){var n=new ClassNode();new ClassReader(b).accept(n,0);return n;}
    static byte[] emit(ClassNode n,int flags){var cw=new ClassWriter(flags);n.accept(cw);return cw.toByteArray();}
    static MethodNode method(ClassNode c,String name,String desc){
        var matches=c.methods.stream().filter(m->m.name.equals(name)&&m.desc.equals(desc)).toList();
        must(matches.size()==1,"exact lifecycle method was not found: "+name);
        return matches.getFirst();
    }
    static List<AbstractInsnNode> instructions(MethodNode m){
        return Arrays.stream(m.instructions.toArray()).filter(x->x.getOpcode()>=0).toList();
    }
    static boolean isField(AbstractInsnNode n,int opcode,String name,String desc) {
        return n instanceof FieldInsnNode f&&f.getOpcode()==opcode&&f.owner.equals(SERVICE)&&
            f.name.equals(name)&&f.desc.equals(desc);
    }
    static MethodInsnNode call(String method,String descriptor) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC,PROJ,method,descriptor,false);
    }
    static void checkField(ClassNode n,String name,String desc) {
        must(n.fields.stream().filter(f->f.name.equals(name)&&f.desc.equals(desc)&&(f.access&Opcodes.ACC_STATIC)==0).count()==1,
            "expected service field "+name);
    }
    static void removeDelta(ClassNode n) {
        var enable=method(n,"enableArmorFusion",ENABLE);
        var stop=method(n,"shutdown","()V");
        var en=Arrays.stream(enable.instructions.toArray()).filter(x->x instanceof MethodInsnNode m&&m.owner.equals(PROJ)&&m.name.equals("start")&&m.desc.equals(START)).toList();
        var st=Arrays.stream(stop.instructions.toArray()).filter(x->x instanceof MethodInsnNode m&&m.owner.equals(PROJ)&&m.name.equals("stop")&&m.desc.equals(STOP)).toList();
        must(en.size()==1&&st.size()==1,"expected two exact cosmetic method calls");
        AbstractInsnNode top=en.getFirst();for(int i=0;i<7;i++){var prev=top.getPrevious();enable.instructions.remove(top);top=prev;}
        top=st.getFirst();for(int i=0;i<2;i++){var prev=top.getPrevious();stop.instructions.remove(top);top=prev;}
    }
    static byte[] patch(byte[] before){
        var n=parse(before);must(n.name.equals(SERVICE),"wrong class");
        checkField(n,"plugin","Lorg/bukkit/plugin/Plugin;");checkField(n,"engine","L"+PKG+"BackpackEngine;");
        checkField(n,"armorFusion","L"+PKG+"ArmorFusion;");
        var e=method(n,"enableArmorFusion",ENABLE);
        var meaningful=instructions(e);
        must(meaningful.size()==6&&meaningful.getLast().getOpcode()==Opcodes.RETURN&&
            isField(meaningful.get(4),Opcodes.PUTFIELD,"armorFusion","L"+PKG+"ArmorFusion;"),"unexpected enable route");
        var entry=new InsnList();
        entry.add(new VarInsnNode(Opcodes.ALOAD,0));
        entry.add(new VarInsnNode(Opcodes.ALOAD,0));entry.add(new FieldInsnNode(Opcodes.GETFIELD,SERVICE,"plugin","Lorg/bukkit/plugin/Plugin;"));
        entry.add(new VarInsnNode(Opcodes.ALOAD,0));entry.add(new FieldInsnNode(Opcodes.GETFIELD,SERVICE,"engine","L"+PKG+"BackpackEngine;"));
        entry.add(new VarInsnNode(Opcodes.ALOAD,1));entry.add(call("start",START));
        e.instructions.insertBefore(meaningful.getLast(),entry);
        var sh=method(n,"shutdown","()V");var first=instructions(sh).getFirst();
        must(first.getOpcode()==Opcodes.NEW && ((TypeInsnNode)first).desc.equals("java/util/ArrayList"),"unexpected shutdown route");
        var exit=new InsnList();exit.add(new VarInsnNode(Opcodes.ALOAD,0));exit.add(call("stop",STOP));
        sh.instructions.insertBefore(first,exit);
        byte[] after=emit(n,ClassWriter.COMPUTE_MAXS);
        var reversed=parse(after);removeDelta(reversed);
        must(Arrays.equals(emit(parse(before),ClassWriter.COMPUTE_MAXS),emit(reversed,ClassWriter.COMPUTE_MAXS)),
            "reverse proof: unrelated service code changed");
        return after;
    }
    static String sha(Path p)throws Exception{
        try(var in=Files.newInputStream(p)){
            var digest=MessageDigest.getInstance("SHA-256");byte[] b=new byte[16384];int n;
            while((n=in.read(b))>0)digest.update(b,0,n);
            return HexFormat.of().withUpperCase().formatHex(digest.digest());
        }
    }
    static List<String> names(ZipFile z){
        var names=z.stream().map(ZipEntry::getName).toList();must(names.size()==new HashSet<>(names).size(),"duplicate archive entries");return names;
    }
    static byte[] read(ZipFile z,String entry)throws IOException{
        ZipEntry key=z.getEntry(entry);if(key==null)throw new IOException("missing "+entry);
        try(var in=z.getInputStream(key)){return in.readAllBytes();}
    }
    public static void main(String[] a)throws Exception{
        must(a.length==4,"usage: baseline-plugin.jar independently-approved-sha compiled-classes/ fresh-output.jar");
        Path base=Path.of(a[0]),dir=Path.of(a[2]),out=Path.of(a[3]);
        must(a[1].matches("[0-9A-Fa-f]{64}")&&sha(base).equalsIgnoreCase(a[1])&&!Files.exists(out),"wrong baseline or existing output");
        var newFiles=new TreeMap<String,byte[]>();
        for(String name:ADDED){
            byte[] b=Files.readAllBytes(dir.resolve(name));
            must(new ClassReader(b).getClassName().concat(".class").equals(name),"wrong renderer class name");
            newFiles.put(name,b);
        }
        Path temp=out.resolveSibling(out.getFileName()+".part");
        boolean own=false;
        try(ZipFile src=new ZipFile(base.toFile())){
            var list=names(src);
            must(Collections.disjoint(list,ADDED),"existing stand renderer");
            must(list.stream().noneMatch(x->x.matches("(?i)META-INF/[^/]+\\.(SF|RSA|DSA|EC)")),"signed baseline");
            byte[] patched=patch(read(src,ENTRY));
            var stream=Files.newOutputStream(temp,java.nio.file.StandardOpenOption.CREATE_NEW);
            own=true;
            try(var dst=new ZipOutputStream(stream)){
                for(String name:list){
                    var before=src.getEntry(name);var next=new ZipEntry(name);
                    next.setTime(before.getTime());
                    dst.putNextEntry(next);dst.write(name.equals(ENTRY)?patched:read(src,name));dst.closeEntry();
                }
                for(var n:newFiles.entrySet()){
                    var e=new ZipEntry(n.getKey());e.setTime(0);
                    dst.putNextEntry(e);dst.write(n.getValue());dst.closeEntry();
                }
            }
            try(var check=new ZipFile(temp.toFile())){
                var beforeSet=new HashSet<>(list);var afterSet=new HashSet<>(names(check));afterSet.removeAll(beforeSet);
                must(afterSet.equals(ADDED)&&check.size()==src.size()+ADDED.size(),"unexpected archive members");
                for(String name:list)must(Arrays.equals(name.equals(ENTRY)?patched:read(src,name),read(check,name)),"unexpected delta "+name);
                for(var e:newFiles.entrySet())must(Arrays.equals(e.getValue(),read(check,e.getKey())),"wrong new class");
            }
            must(sha(base).equalsIgnoreCase(a[1]),"input changed during proof");
            Files.move(temp,out);own=false;
            System.out.println("DBP_STAND_SEAL_PASS sha256="+sha(out)+" changed="+ENTRY+" added="+ADDED.size()+" unchanged="+(src.size()-1));
        } finally {if(own)Files.deleteIfExists(temp);}
    }
}
