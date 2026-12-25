import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Offline patch and strict inverse for a pinned exact b1352 PlayerInventoryTranslator. */
public final class SealCreativeSwap153 {
    static final String DIR="org/geysermc/geyser/translator/inventory/";
    static final String TARGET=DIR+"PlayerInventoryTranslator";
    static final String HELPER=DIR+"DogBackpacksCreativeSwap153";
    static final String STACK="org/geysermc/geyser/inventory/GeyserItemStack";
    static final String INV="org/geysermc/geyser/inventory/PlayerInventory";
    static final String SES="org/geysermc/geyser/session/GeyserSession";
    static final String REQ="org/cloudburstmc/protocol/bedrock/data/inventory/itemstack/request/ItemStackRequest";
    static final String RESP="org/cloudburstmc/protocol/bedrock/data/inventory/itemstack/response/ItemStackResponse";
    static final String ACTIONS="org/cloudburstmc/protocol/bedrock/data/inventory/itemstack/request/action/";
    static final String DESC="(L"+SES+";L"+INV+";L"+REQ+";)L"+RESP+";";
    static final String CHECK="(L"+STACK+";L"+STACK+";)Z";
    static final String ORIGINAL_JAR="e8868d588b05acda489f94a64369fef93d1c88c9a61bda9dce6e7ab90bbeb62d";
    static final String ORIGINAL_CLASS="a3d95ef07c8d29a41c10afc287c768e565899b202c67eba2b8c025f6e9f226be";

    static void need(boolean agrees,String reason){if(!agrees)throw new IllegalStateException(reason);}
    static String sha(byte[] bytes)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
    static ClassNode node(byte[] b){var type=new ClassNode();new ClassReader(b).accept(type,ClassReader.EXPAND_FRAMES);return type;}
    static byte[] canonical(ClassNode n){var writer=new ClassWriter(ClassWriter.COMPUTE_FRAMES|ClassWriter.COMPUTE_MAXS);n.accept(writer);return writer.toByteArray();}
    static MethodNode method(ClassNode n){return n.methods.stream().filter(m->m.name.equals("translateRequest")&&m.desc.equals(DESC)).findFirst().orElseThrow();}
    static boolean call(AbstractInsnNode op,String name){return op instanceof MethodInsnNode m&&m.owner.equals(INV)&&m.name.equals(name);}
    static boolean var(AbstractInsnNode op,int opcode,int index){return op instanceof VarInsnNode v&&v.getOpcode()==opcode&&v.var==index;}
    static boolean cast(AbstractInsnNode op,String name){return op instanceof TypeInsnNode t&&t.getOpcode()==Opcodes.CHECKCAST&&t.desc.equals(ACTIONS+name);}
    static void copy(InsnList code,int local){
        code.add(new VarInsnNode(Opcodes.ALOAD,local));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,STACK,"copy","()L"+STACK+";",false));
        code.add(new VarInsnNode(Opcodes.ASTORE,local));
    }
    static void add(MethodNode m,AbstractInsnNode anchor,int a,int b){
        var extra=new InsnList();var skip=new LabelNode();
        extra.add(new VarInsnNode(Opcodes.ALOAD,a));extra.add(new VarInsnNode(Opcodes.ALOAD,b));
        extra.add(new MethodInsnNode(Opcodes.INVOKESTATIC,HELPER,"needsDetachedOperands",CHECK,false));
        extra.add(new JumpInsnNode(Opcodes.IFEQ,skip));
        copy(extra,a);copy(extra,b);extra.add(skip);
        m.instructions.insert(anchor,extra);
    }
    static byte[] patched(byte[] exact)throws Exception{
        need(sha(exact).equals(ORIGINAL_CLASS),"unexpected translator class");
        var n=node(exact);need(n.name.equals(TARGET)&&n.version==Opcodes.V21,"unexpected class version");
        var m=method(n);var code=Arrays.stream(m.instructions.toArray()).filter(i->i.getOpcode()>=0).toList();
        boolean inSwap=false;int touched=0;
        for(int i=1;i+5<code.size();i++){
            if(cast(code.get(i),"SwapAction")){need(!inSwap&&touched==0,"second swap branch");inSwap=true;continue;}
            if(cast(code.get(i),"DropAction")&&inSwap){inSwap=false;break;}
            if(!inSwap)continue;
            var tail=code.get(i);
            if(var(tail,Opcodes.ASTORE,13)&&call(code.get(i-1),"getCursor")
                    &&var(code.get(i+1),Opcodes.ALOAD,4)&&var(code.get(i+2),Opcodes.ALOAD,12)
                    &&var(code.get(i+3),Opcodes.ALOAD,1)&&call(code.get(i+4),"setCursor")){
                need(touched==0,"unexpected cursor destination order");add(m,tail,12,13);touched++;
            }else if(var(tail,Opcodes.ASTORE,13)&&call(code.get(i-1),"getItem")
                    &&var(code.get(i+1),Opcodes.ALOAD,2)&&var(code.get(i+2),Opcodes.ILOAD,11)
                    &&var(code.get(i+3),Opcodes.ALOAD,12)&&var(code.get(i+4),Opcodes.ALOAD,1)&&call(code.get(i+5),"setItem")){
                need(touched==1,"unexpected cursor source order");add(m,tail,12,13);touched++;
            }else if(var(tail,Opcodes.ASTORE,14)&&call(code.get(i-1),"getItem")
                    &&var(code.get(i+1),Opcodes.ALOAD,2)&&var(code.get(i+2),Opcodes.ILOAD,12)
                    &&var(code.get(i+3),Opcodes.ALOAD,13)&&var(code.get(i+4),Opcodes.ALOAD,1)&&call(code.get(i+5),"setItem")){
                need(touched==2,"unexpected direct swap order");add(m,tail,13,14);touched++;
            }
        }
        need(!inSwap&&touched==3,"expected exactly three creative swap operand sites");
        var candidate=canonical(n);
        var undo=node(candidate);var undoMethod=method(undo);int removed=0;
        for(var i:undoMethod.instructions.toArray()){
            if(!(i instanceof MethodInsnNode op)||!op.owner.equals(HELPER)||!op.name.equals("needsDetachedOperands"))continue;
            var branch=(JumpInsnNode)i.getNext();var previous=i.getPrevious().getPrevious();
            while(previous!=branch.label){var next=previous.getNext();undoMethod.instructions.remove(previous);previous=next;}
            removed++;
        }
        need(removed==3,"inverse removed exactly three snippets");
        need(Arrays.equals(canonical(undo),canonical(node(exact))),"inverse did not yield exact original class structure");
        return candidate;
    }
    static void exactMembers(Path base,Path candidate)throws IOException{
        try(var before=new ZipFile(base.toFile());var after=new ZipFile(candidate.toFile())){
            var counted=new HashSet<String>();int preserved=0,changed=0;
            for(var entries=before.entries();entries.hasMoreElements();){
                var e=entries.nextElement();var copy=after.getEntry(e.getName());
                need(counted.add(e.getName())&&copy!=null,"original archive member lost or duplicated");
                try(var left=before.getInputStream(e);var right=after.getInputStream(copy)){
                    boolean equal=Arrays.equals(left.readAllBytes(),right.readAllBytes());
                    if(e.getName().equals(TARGET+".class")){need(!equal,"expected translator delta missing");changed++;}
                    else {need(equal,"unrelated member changed: "+e.getName());preserved++;}
                }
            }
            var allAfter=new HashSet<String>();for(var entries=after.entries();entries.hasMoreElements();){
                need(allAfter.add(entries.nextElement().getName()),"duplicate member in result");
            }
            need(counted.add(HELPER+".class")&&allAfter.equals(counted),"unexpected candidate members");
            System.out.println("CREATIVE_SWAP153_ARCHIVE_PASS unchanged="+preserved+" changed="+changed+" added=1");
        }
    }
    public static void main(String[] args)throws Exception{
        need(args.length==3,"Usage: original.jar compiled-helper.class fresh-output-directory");
        var base=Path.of(args[0]);var out=Path.of(args[2]);need(Files.isDirectory(out),"missing output directory");
        need(sha(Files.readAllBytes(base)).equals(ORIGINAL_JAR),"unexpected Geyser jar");
        var helper=Files.readAllBytes(Path.of(args[1]));need(node(helper).name.equals(HELPER)&&node(helper).version==Opcodes.V21,"unexpected helper");
        var target=out.resolve("Geyser-E886-CreativeSwap153-OFFLINE.jar");
        byte[] compiled;
        try(var original=new ZipFile(base.toFile())){
            need(original.getEntry(HELPER+".class")==null,"preexisting helper");
            try(var in=original.getInputStream(original.getEntry(TARGET+".class"))){compiled=patched(in.readAllBytes());}
            try(var result=new ZipOutputStream(Files.newOutputStream(target,StandardOpenOption.CREATE_NEW))){
                var entries=original.entries();while(entries.hasMoreElements()){
                    var e=entries.nextElement();var next=new ZipEntry(e.getName());next.setTime(e.getTime());
                    result.putNextEntry(next);
                    if(e.getName().equals(TARGET+".class"))result.write(compiled);
                    else try(var in=original.getInputStream(e)){in.transferTo(result);}
                    result.closeEntry();
                }
                var entry=new ZipEntry(HELPER+".class");entry.setTime(0);result.putNextEntry(entry);result.write(helper);result.closeEntry();
            }
        }
        exactMembers(base,target);
        Files.write(out.resolve("PlayerInventoryTranslator.class"),compiled,StandardOpenOption.CREATE_NEW);
        System.out.println("CREATIVE_SWAP153_PATCH_OK sites=3 inverse=true target="+sha(compiled)+" helper="+sha(helper)+" jar="+sha(Files.readAllBytes(target)));
    }
}
