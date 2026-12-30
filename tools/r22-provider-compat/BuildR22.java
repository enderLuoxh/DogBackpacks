import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public class BuildR22 implements Opcodes {
    static final String PKG="cn/bigblackdog/backpacks/integration/",API=PKG+"Pair26122";
    static final String P="(Lorg/bukkit/plugin/Plugin;)Z";
    static void check(boolean ok,String msg){if(!ok)throw new IllegalArgumentException(msg);}
    static MethodNode method(ClassNode c,String name){return c.methods.stream().filter(x->x.name.equals(name)).findFirst().orElseThrow();}
    static void cut(InsnList list,AbstractInsnNode a,AbstractInsnNode end){
        while(a!=end){var next=a.getNext();list.remove(a);a=next;}
    }
    static AbstractInsnNode following(AbstractInsnNode v){var x=v.getNext();while(x.getOpcode()<0)x=x.getNext();return x;}
    static int changeVersion(ClassNode c,String version,String probe){
        int hits=0;
        for(var m:c.methods)for(var i:m.instructions.toArray()){
            if(!(i instanceof LdcInsnNode v)||!v.cst.equals(version))continue;
            var plugin=i.getNext();while(plugin.getOpcode()<0)plugin=plugin.getNext();
            var next=following(plugin);
            if(!(next instanceof MethodInsnNode meta) || !(meta.name.equals("getPluginMeta")||meta.name.equals("getDescription")))continue;
            check(plugin.getOpcode()==ALOAD && following(next) instanceof MethodInsnNode get && get.name.equals("getVersion"),"unexpected getter");
            var end=following(following(next));
            check(end instanceof MethodInsnNode cmp&&(cmp.name.equals("equals")||cmp.name.equals("version")),"unexpected check");
            m.instructions.remove(i);
            cut(m.instructions,next,end);
            m.instructions.set(end,new MethodInsnNode(INVOKESTATIC,API,probe,P,false));
            hits++;
            System.out.println(c.name+"."+m.name+" -> "+probe);
        }
        return hits;
    }
    static void packs(ClassNode c){
        c.fields.removeIf(f->f.name.equals("MODERN"));
        c.methods.removeIf(m->m.name.equals("version"));
        int checked=0;
        for(var m:c.methods){
            if(!m.name.equals("javaPack")&&!m.name.equals("bedrockPack"))continue;
            if(m.desc.contains("Lorg/bukkit/plugin/Plugin;")){
                var l=m.instructions;
                var call=Arrays.stream(l.toArray()).filter(x->x instanceof MethodInsnNode op&&op.name.equals(m.name)).findFirst().orElseThrow();
                var start=l.getFirst();while(start.getOpcode()!=ALOAD)start=start.getNext();
                cut(l,start,call);
                l.insertBefore(call,new VarInsnNode(ALOAD,0));
                l.insertBefore(call,new VarInsnNode(ALOAD,1));
                l.insertBefore(call,new InsnNode(ACONST_NULL));
                continue;
            }
            var l=m.instructions;
            var op=Arrays.stream(l.toArray()).filter(x->x instanceof MethodInsnNode a && a.owner.equals(PKG+"Pair26122") && a.name.equals("check")).findFirst().orElseThrow();
            var pass=(JumpInsnNode)op.getNext();check(pass.getOpcode()==IFNE,"missing semantic checks");
            var start=op.getPrevious().getPrevious().getPrevious().getPrevious();
            check(start instanceof LdcInsnNode x && x.cst.equals("26.12.1"),"not r22");
            cut(l,start,op.getPrevious().getPrevious());
            l.set(op,new MethodInsnNode(INVOKESTATIC,API,"signedPack","(Ljava/nio/file/Path;Z)Z",false));
            // Every provider uses the authenticated r22 resource contract. No legacy fallback.
            cut(l,pass.getNext(),pass.label);
            l.insertBefore(pass.label,new InsnNode(ICONST_0));
            l.insertBefore(pass.label,new InsnNode(IRETURN));
            checked++;
        }
        check(checked==2,"asset checks");
    }
    // Replace only the three startup class-byte comparisons in each admission method.
    // Keep their existing conditional denial paths and all other formal methods.
    static void admissionOwners(ClassNode c,String name) {
        var m=method(c,name.equals("GroundAdmission48")?"build":"install");
        int residenceLocal=name.equals("GroundAdmission48")?3:4;
        int warzoneLocal=name.equals("GroundAdmission48")?4:5;
        int count=0;
        for(var i:m.instructions.toArray()) {
            if(!(i instanceof LdcInsnNode v) || !(v.cst instanceof String digest))continue;
            int owner=switch(digest) {
                case "e9c23b1ef58a5d6338147f1f7f1a2910a2546d7cc5ed4c8beed0d94d1adf618b",
                     "94b56e170c142c597fb651af69d16ef9568fa8c19193d6b44068164f08d01fe5" -> residenceLocal;
                case "09b33baa9e784ff8acfdb2cbb9a56483cfd927f631ee7a928e0867c440866173" -> warzoneLocal;
                default -> -1;
            };
            if(owner<0)continue;
            var call=following(i);
            check(call instanceof MethodInsnNode old && (old.name.equals("pinned") || old.name.equals("classMatches"))
                && old.desc.equals("(Ljava/lang/Class;Ljava/lang/String;)Z"),"unexpected admission pin");
            check(following(call) instanceof JumpInsnNode branch && (branch.getOpcode()==IFEQ||branch.getOpcode()==IFNE),
                "admission comparison must still branch on result");
            m.instructions.set(i,new VarInsnNode(ALOAD,owner));
            m.instructions.set(call,new MethodInsnNode(INVOKESTATIC,API,"ownedClass",
                "(Ljava/lang/Class;Lorg/bukkit/plugin/Plugin;)Z",false));
            count++;
        }
        check(count==3,name+" admission pins");
        // A method no longer called after the above narrow replacement can be discarded.
        if(name.equals("GroundAdmission48")){
            check(c.methods.stream().flatMap(x->Arrays.stream(x.instructions.toArray()))
                .noneMatch(i->i instanceof MethodInsnNode x && x.owner.equals(c.name)&&x.name.equals("pinned")),
                "pinned still referenced");
            c.methods.removeIf(x->x.name.equals("pinned"));
        }
    }
    static void edit(ClassNode c,String name){
        int n=0;
        n+=changeVersion(c,"6.0.4.2","territory");
        n+=changeVersion(c,"2.2.9","warzone");
        n+=changeVersion(c,"5.3.6","inventory");
        n+=changeVersion(c,"2.22.1-dev+27-e70bdb8","essentials");
        n+=changeVersion(c,"26.11","engine");
        switch(name){
            case "GroundAdmission48","OwnedClaimPickupDomain"->{check(n==2,name);admissionOwners(c,name);}
            case "EssentialsHat151"->c.fields.removeIf(f->f.name.equals("VERSION"));
            case "GroundAssetContract26121"->packs(c);
            case "GroundDye140"->{
                c.fields.removeIf(f->f.name.equals("NEW")||f.name.equals("OLD"));
                c.methods.removeIf(m->m.name.equals("javaPin"));
            }
            case "OriginalGroundEntry57"->{
                check(n==1,name);
                c.fields.removeIf(f->f.name.equals("JAVA")||f.name.equals("BEDROCK"));
                var m=method(c,"defer");int hits=0;
                for(var i:m.instructions.toArray())if(i instanceof LdcInsnNode ldc && ldc.cst instanceof String s){
                    if(s.matches("[0-9a-f]{64}")){
                        if(i.getNext() instanceof MethodInsnNode call&&call.name.equals("javaPin"))m.instructions.remove(call);
                        m.instructions.set(i,new InsnNode(ACONST_NULL));hits++;
                    }
                    if(s.startsWith("Supported CraftEngine "))ldc.cst="Compatible CraftEngine block API required";
                }
                check(hits==2,"resource args");
            }
            default->check(n==1,name);
        }
    }
    public static void main(String[] args)throws Exception{
        Path src=Path.of(args[0]),dest=Path.of(args[1]);
        String sha=HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(src)));
        check(sha.equals("6AFEE673213B8D178FBE47FB840929A5DFDB1F48EB31F7B327544B4E8ACC7778"),"incorrect formal r22");
        try(var jar=new JarFile(src.toFile())){
            for(String name:List.of("GroundAdmission48","OwnedClaimPickupDomain","WearWarzoneScope","PrinterMaterialBridge",
                "DogBackpacksIntegrationPlugin","EssentialsHat151","EssentialsHat151$Guard","OriginalGroundEntry57","GroundDye140","GroundShell48","GroundAssetContract26121")){
                ClassNode c=new ClassNode();var key=PKG+name+".class";
                try(var in=jar.getInputStream(jar.getJarEntry(key))){new ClassReader(in).accept(c,0);}
                edit(c,name);
                var cw=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(cw);
                Files.write(dest.resolve(key),cw.toByteArray());
            }
        }
    }
}
