import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Source-only increment over the exact released Paper 551C. Not a deployment tool. */
final class TrimPaper150 implements Opcodes {
    private static final String BASE = "551c944e68471263cc1f96385e280bb84215882bf347270d51914cee45c87310";
    private static final String PREFIX = "cn/bigblackdog/backpacks/";
    private static final String ENGINE = PREFIX + "integration/BackpackEngine";
    private static final String HOPPER = PREFIX + "integration/GroundHopper65Native";
    private static final String SERVICE = PREFIX + "integration/BackpackService";
    private static final String STARTUP = PREFIX + "integration/DogBackpacksIntegrationPlugin";
    private static final String LANDING = PREFIX + "integration/LandingBackpackWiring";
    private static final String GROUND = PREFIX + "integration/OriginalGroundEvents56";
    private static final String ADMISSION = PREFIX + "integration/GroundAdmission48";
    private static final Set<String> DISTRIBUTION_REMOVALS = Set.of(LANDING,
        PREFIX + "integration/BackProjection", PREFIX + "integration/PlacedBackpackVisual",
        PREFIX + "upgrades/highcapacity/SqlitePlacedDomain", PREFIX + "upgrades/highcapacity/PlacedBank",
        PREFIX + "upgrades/highcapacity/PaperHighCapacityHopper");
    private static final String HAND_WEAR = PREFIX + "integration/HandWear150";
    private static final Set<String> STANDARD = Set.of("wearable.enabled", "wearable.collect-models",
        "wearable.use-models", "wearable.show-on-back", "portable-disc.enabled",
        "ui-overlay.enabled", "ui-overlay.bedrock", "native-pickup.enabled",
        "carried-magnet.enabled", "carried-modules.installation", "carried-protection.owned-residence-pickup",
        "ground-original57.enabled", "ground-original57.place-new", "ground-original57.cracks66",
        "ground-original57.support-drop63", "ground-radius62.enabled", "ground-radius62.accept-new",
        "ground-hopper65.enabled");
    private static final Set<String> RETIRED = Set.of("expanded46.enabled",
        "expanded46.collect", "expanded46.normal.collect", "ground-shell48.enabled",
        "ground-original57.cracks66-migrate-existing", "ground-radius62.experimental-batch83");
    private static final String GROUND_SCOPE = "expanded46.normal.world-uuids";
    private static final String OLD_SCOPE_SWITCH = "expanded46.normal.enabled";
    private static final Map<String,Integer> hits = new TreeMap<>();

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("base.jar compiled-class-dir clean-config.yml output.jar");
        Path base=Path.of(args[0]), classes=Path.of(args[1]), out=Path.of(args[3]);
        String sha=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(base)));
        if (!BASE.equals(sha)) throw new IllegalArgumentException("Expected exact Paper 551C");
        if (Files.exists(out)) throw new FileAlreadyExistsException(out.toString());
        Map<String,byte[]> entries=new LinkedHashMap<>();
        Map<String,byte[]> replacement=new TreeMap<>();
        try(var stream=Files.list(classes.resolve(PREFIX+"integration"))){
            for(var file:stream.filter(p->p.getFileName().toString().matches("(?:GroundHopper65Native|HandWear150)(?:\\$.*)?\\.class")).toList())
                replacement.put(PREFIX+"integration/"+file.getFileName(),Files.readAllBytes(file));
        }
        if(!replacement.containsKey(HOPPER+".class")||!replacement.containsKey(HAND_WEAR+".class")
            ||replacement.containsKey(HOPPER+"$Stamp.class")
            ||replacement.containsKey(HOPPER+"$PendingPlace.class")) throw new IllegalArgumentException("Expected rebuilt hopper and hand-wear sources");
        Set<String> removed=new TreeSet<>();
        try(var jar=new JarFile(base.toFile())) {
            for(var e:jar.stream().toList()) {
                String name=e.getName();
                if(name.equals(HOPPER+".class")||name.startsWith(HOPPER+"$")) continue;
                if (DISTRIBUTION_REMOVALS.stream().anyMatch(type -> name.equals(type+".class") || name.startsWith(type+"$")&&name.endsWith(".class"))) {
                    removed.add(name.substring(0,name.length()-6)); continue;
                }
                byte[] bytes;
                try(var in=jar.getInputStream(e)){bytes=in.readAllBytes();}
                if(name.equals("config.yml")) bytes=Files.readAllBytes(Path.of(args[2]));
                if(name.startsWith(PREFIX)&&name.endsWith(".class")) bytes=transform(bytes);
                entries.put(name,bytes);
            }
        }
        if(!hits.keySet().containsAll(Set.of("inventory-sizing","wearable.enabled","ui-overlay.enabled",
             OLD_SCOPE_SWITCH,"ground-hopper65.enabled","ground-radius62.enabled","portable-disc.enabled","carried-magnet.materials","incoming-item-root-ceiling","hand-wear-route","landing-startup-removed","duplicate-place-preflight")))
            throw new IllegalStateException("Expected 551C anchors missing: "+hits);
        entries.putAll(replacement);
        if (removed.size()!=27 || !removed.containsAll(DISTRIBUTION_REMOVALS))
            throw new IllegalStateException("Unexpected retired-class set: "+removed);
        requireReferenceClosure(entries,removed);
        System.out.println("Distribution-only class removals = "+removed.size());
        try(var jar=new JarOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))) {
            for(var e:entries.entrySet()) {
                var zip=new JarEntry(e.getKey()); zip.setTime(0);
                jar.putNextEntry(zip); jar.write(e.getValue()); jar.closeEntry();
            }
        }
        hits.forEach((key,count)->System.out.println(key+" = "+count));
    }

    private static byte[] transform(byte[] bytes) {
        ClassNode node=new ClassNode();
        new ClassReader(bytes).accept(node,ClassReader.EXPAND_FRAMES);
        if (node.name.equals(STARTUP))
            node.innerClasses.removeIf(c -> c.name.equals(LANDING)||c.name.startsWith(LANDING+"$"));
        boolean changed=false;
        for(var m:node.methods) {
            if (node.name.equals(STARTUP) && m.name.equals("onEnable")) {
                removeLandingStartup(m); changed=true;
            }
            if (node.name.equals(GROUND) && m.name.equals("use")) {
                dropDuplicateDestinationBuildCheck(m); changed=true;
            }
            if(node.name.equals(ENGINE)&&m.name.equals("validateState")) {
                trimInventorySizing(m); changed=true;
            }
            if(node.name.equals(ENGINE)&&m.name.equals("measureItem")) {
                var cap=Arrays.stream(m.instructions.toArray()).filter(n->n instanceof MethodInsnNode c
                    &&c.owner.equals(ENGINE+"$Limits")&&c.name.equals("itemBytes")).toList();
                if(cap.size()!=1) throw new IllegalStateException("Expected one individual item limit");
                // Use the whole backpack ceiling when evaluating an incoming item; do not accept unencodable data.
                ((MethodInsnNode)cap.getFirst()).name="bagBytes";
                hits.merge("incoming-item-root-ceiling",1,Integer::sum); changed=true;
            }
            if (node.name.equals(SERVICE)&&m.name.equals("onPlayerInteract")) {
                weaveHandWear(m); changed=true;
            }
            for(var i:m.instructions.toArray()) {
                if (i instanceof LdcInsnNode l && l.cst instanceof String message) {
                    if(node.name.equals(PREFIX+"integration/BackpackService")) {
                        if(message.equals("背包或物品栏超出保守体积预算，未打开且未修改"))
                            l.cst="当前背包数据超出容量上限，未修改";
                        else if(message.contains("portable-disc.enabled"))
                            l.cst="随身唱片当前不可用";
                        else continue;
                        changed=true;
                    }
                    if(node.name.equals(PREFIX+"integration/CarriedRuntime") && message.equals("carried-magnet.materials")){
                        var config=i.getPrevious();
                        var list=i.getNext();
                        var parse=list.getNext();
                        if(!(config instanceof MethodInsnNode g)||!g.name.equals("getConfig")
                           ||!(list instanceof MethodInsnNode get)||!get.name.equals("getStringList")
                           ||!(parse instanceof MethodInsnNode p)||!p.name.equals("materialList"))
                            throw new IllegalStateException("Unexpected magnet-material anchor");
                        var all=new InsnList();
                        all.add(new LdcInsnNode(Type.getObjectType("org/bukkit/Material")));
                        all.add(new MethodInsnNode(INVOKESTATIC,"java/util/EnumSet","allOf",
                            "(Ljava/lang/Class;)Ljava/util/EnumSet;",false));
                        m.instructions.insertBefore(config,all);
                        m.instructions.remove(config); m.instructions.remove(i);
                        m.instructions.remove(list); m.instructions.remove(parse);
                        hits.merge(message,1,Integer::sum); changed=true;
                    }
                    continue;
                }
                if(!(i instanceof MethodInsnNode call) || !call.name.equals("getBoolean")
                   || !call.owner.startsWith("org/bukkit/configuration/")) continue;
                boolean two=call.desc.equals("(Ljava/lang/String;Z)Z");
                if(!two&&!call.desc.equals("(Ljava/lang/String;)Z")) continue;
                var defaultValue=i.getPrevious();
                var key=two?defaultValue.getPrevious():defaultValue;
                if(!(key instanceof LdcInsnNode literal)||!(literal.cst instanceof String k)
                   ||!STANDARD.contains(k)&&!RETIRED.contains(k)&&!OLD_SCOPE_SWITCH.equals(k)) continue;
                if(two&&defaultValue.getOpcode()!=ICONST_0&&defaultValue.getOpcode()!=ICONST_1)
                    throw new IllegalStateException("Unexpected boolean default for "+k);
                InsnList use=new InsnList();
                if(OLD_SCOPE_SWITCH.equals(k)){
                    use.add(new LdcInsnNode(GROUND_SCOPE));
                    use.add(new MethodInsnNode(INVOKEVIRTUAL,call.owner,"getStringList","(Ljava/lang/String;)Ljava/util/List;",false));
                    use.add(new MethodInsnNode(INVOKEINTERFACE,"java/util/List","isEmpty","()Z",true));
                    use.add(new InsnNode(ICONST_1)); use.add(new InsnNode(IXOR));
                } else {
                    use.add(new InsnNode(POP));
                    use.add(new InsnNode(STANDARD.contains(k)?ICONST_1:ICONST_0));
                }
                m.instructions.insertBefore(key,use);
                m.instructions.remove(key); if(two)m.instructions.remove(defaultValue);
                m.instructions.remove(i); hits.merge(k,1,Integer::sum); changed=true;
            }
        }
        if(!changed) return bytes;
        var w=new ClassWriter(0); node.accept(w); return w.toByteArray();
    }

    static void requireReferenceClosure(Map<String,byte[]> kept,Set<String> removed) {
        // Raw UTF8 matching is intentionally conservative: covers descriptors, constant-pool
        // class/handle references, full binary class name strings, and text service resources.
        for (var e:kept.entrySet()) {
            var encoded=new String(e.getValue(),StandardCharsets.ISO_8859_1);
            for (String type:removed) {
                if (encoded.contains(type) || encoded.contains(type.replace('/','.')))
                    throw new IllegalStateException("Retired class still referenced: "+type+" in "+e.getKey());
            }
        }
    }

    private static void removeLandingStartup(MethodNode m) {
        var calls=Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode c
            &&c.getOpcode()==INVOKESTATIC&&c.owner.equals(LANDING)&&c.name.equals("applyStartup")).toList();
        if (calls.size()!=1) throw new IllegalStateException("Expected one retirement-only Landing startup");
        var call=calls.getFirst(); var discard=nextReal(call);
        var get=previousReal(call); var def=previousReal(get); var key=previousReal(def);
        var config=previousReal(key); var cfgThis=previousReal(config);
        var logger=previousReal(cfgThis); var start=previousReal(logger);
        if(discard.getOpcode()!=POP||!(get instanceof MethodInsnNode g)||!g.name.equals("getBoolean")
            ||def.getOpcode()!=ICONST_0||!(key instanceof LdcInsnNode k)||!k.cst.equals("landing.enabled")
            ||!(config instanceof MethodInsnNode c)||!c.name.equals("getConfig")
            ||!local(cfgThis,ALOAD,0)||!(logger instanceof MethodInsnNode l)||!l.name.equals("getLogger")
            ||!local(start,ALOAD,0)) throw new IllegalStateException("Unexpected Landing startup operands");
        var after=discard.getNext();
        for(var i=start;i!=after;) {var next=i.getNext(); if(i.getOpcode()>=0) m.instructions.remove(i); i=next;}
        hits.merge("landing-startup-removed",1,Integer::sum);
    }

    private static void dropDuplicateDestinationBuildCheck(MethodNode m) {
        // The initial clicked-face check and late clicked+destination checks are independent.
        // Keep those checks, Reach/loaded world, the real BlockPlaceEvent and transaction gates.
        // Only remove the second of two early direct calls: the exact destination is rechecked
        // by the placement transaction before its temporary write and cancellable native event.
        var calls=Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode c
            &&c.owner.equals(ADMISSION)&&c.name.equals("build")
            &&c.desc.equals("(Lorg/bukkit/entity/Player;Lorg/bukkit/block/Block;)Z")).toList();
        if (calls.size()!=2) throw new IllegalStateException("Expected early face and destination checks");
        var call=calls.getLast(); var jump=nextReal(call); var field=previousReal(call);
        var destination=previousReal(field); var player=previousReal(destination);
        var access=previousReal(player); var start=previousReal(access);
        if (!(jump instanceof JumpInsnNode j)||j.getOpcode()!=IFEQ
            ||!(field instanceof FieldInsnNode f)||!f.owner.equals(GROUND+"$At")||!f.name.equals("b")
            ||!local(destination,ALOAD,4)||!local(player,ALOAD,3)
            ||!(access instanceof FieldInsnNode a)||!a.owner.equals(GROUND)||!a.name.equals("access")
            ||!local(start,ALOAD,0))
            throw new IllegalStateException("Unexpected preliminary placement operands");
        var after=jump.getNext();
        for(var i=start;i!=after;) {var next=i.getNext(); if(i.getOpcode()>=0) m.instructions.remove(i); i=next;}
        hits.merge("duplicate-place-preflight",1,Integer::sum);
    }

    private static void weaveHandWear(MethodNode m) {
        final String event="org/bukkit/event/player/PlayerInteractEvent";
        final String player="org/bukkit/entity/Player";
        final String stack="net/minecraft/world/item/ItemStack";
        final String source=SERVICE+"$HandSource";
        final String openDesc="(L"+player+";L"+SERVICE+"$OpenSource;L"+source+";)Z";
        var open=Arrays.stream(m.instructions.toArray()).filter(n->n instanceof MethodInsnNode c&&
                c.owner.equals(SERVICE)&&c.name.equals("open")&&c.desc.equals(openDesc)).toList();
        if(!m.desc.equals("(L"+event+";)V")||open.size()!=1)
            throw new IllegalStateException("Unexpected held-backpack open route");
        var at=open.getFirst();
        if(!(previousReal(at) instanceof MethodInsnNode make)||!make.owner.equals(source)||!make.name.equals("<init>"))
            throw new IllegalStateException("Held-source construction missing");
        // Match the complete open-dispatch operand sequence back to its empty-stack boundary.
        at=previousReal(make);
        if(!local(at,ALOAD,5)||!local(at=previousReal(at),ILOAD,7)||previousReal(at).getOpcode()!=DUP
           ||!((at=previousReal(previousReal(at))) instanceof TypeInsnNode create)||create.getOpcode()!=NEW||!create.desc.equals(source)
           ||!((at=previousReal(at)) instanceof FieldInsnNode click)||click.getOpcode()!=GETSTATIC||!click.name.equals("CLICK")
           ||!local(at=previousReal(at),ALOAD,3)||!local(at=previousReal(at),ALOAD,0)
           ||!local(previousReal(at),ISTORE,7))
            throw new IllegalStateException("Unexpected held-source dispatch operands");
        var continuation=new LabelNode();
        var internals=new Object[]{SERVICE,event,"org/bukkit/inventory/EquipmentSlot",player,
            "org/bukkit/inventory/PlayerInventory",stack,INTEGER,INTEGER};
        var instructions=new InsnList();
        instructions.add(new VarInsnNode(ALOAD,0));
        instructions.add(new FieldInsnNode(GETFIELD,SERVICE,"engine","L"+ENGINE+";"));
        instructions.add(new VarInsnNode(ALOAD,1));
        instructions.add(new VarInsnNode(ALOAD,5));
        instructions.add(new MethodInsnNode(INVOKESTATIC,HAND_WEAR,"handle",
                "(L"+ENGINE+";L"+event+";L"+stack+";)Z",false));
        instructions.add(new JumpInsnNode(IFEQ,continuation));
        instructions.add(new InsnNode(RETURN));
        instructions.add(continuation);
        instructions.add(new FrameNode(F_NEW,internals.length,internals,0,null));
        m.instructions.insertBefore(at,instructions);
        hits.merge("hand-wear-route",1,Integer::sum);
    }

    private static boolean local(AbstractInsnNode at,int opcode,int index) {
        return at instanceof VarInsnNode variable && variable.getOpcode()==opcode && variable.var==index;
    }

    private static AbstractInsnNode nextReal(AbstractInsnNode at) {
        while((at=at.getNext())!=null&&at.getOpcode()<0) {}
        return at;
    }

    private static AbstractInsnNode previousReal(AbstractInsnNode at) {
        while((at=at.getPrevious())!=null&&at.getOpcode()<0) {}
        return at;
    }

    private static void trimInventorySizing(MethodNode m) {
        var ins=m.instructions;
        var item=Arrays.stream(ins.toArray()).filter(n->n instanceof MethodInsnNode c
             &&c.owner.equals(ENGINE)&&c.name.equals("measureItem")).toList();
        var root=Arrays.stream(ins.toArray()).filter(n->n instanceof MethodInsnNode c
             &&c.owner.equals(ENGINE)&&c.name.equals("measureRoot")).toList();
        var inventory=Arrays.stream(ins.toArray()).filter(n->n instanceof MethodInsnNode c
             &&c.owner.equals(PREFIX+"integration/BackpackNbt")&&c.name.equals("measureInventory")).toList();
        if(item.size()!=2||root.size()!=1||inventory.size()!=1)
            throw new IllegalStateException("Unexpected inventory budget layout");
        AbstractInsnNode start=item.getFirst();
        while(start!=null&&!(start instanceof VarInsnNode v&&v.getOpcode()==ISTORE&&v.var==6)) start=start.getPrevious();
        var end=ins.getLast(); while(end!=null&&end.getOpcode()<0) end=end.getPrevious();
        if(start==null||start.getPrevious().getOpcode()!=ICONST_0||end==null||end.getOpcode()!=ARETURN
           ||!(end.getPrevious() instanceof VarInsnNode load)||load.getOpcode()!=ALOAD||load.var!=4)
            throw new IllegalStateException("Unexpected validation tail");
        start=start.getPrevious();
        var body=new HashSet<AbstractInsnNode>();
        for(var i=start;i!=end;i=i.getNext()) body.add(i);
        for(var t:m.tryCatchBlocks) if(!body.contains(t.start)&&(body.contains(t.end)||body.contains(t.handler)))
            throw new IllegalStateException("Validation handler crosses removed tail");
        m.tryCatchBlocks.removeIf(t->body.contains(t.start));
        m.localVariables=null;
        m.visibleLocalVariableAnnotations=null; m.invisibleLocalVariableAnnotations=null;
        var check=new InsnList(); check.add(new VarInsnNode(ALOAD,0)); check.add(new VarInsnNode(ALOAD,1));
        var original=(MethodInsnNode)root.getFirst();
        check.add(new MethodInsnNode(original.getOpcode(),original.owner,original.name,original.desc,false));
        check.add(new InsnNode(POP)); check.add(new VarInsnNode(ALOAD,4));
        ins.insertBefore(start,check);
        // The pre-existing entry label/frame before start remains a valid target.
        for(var i=start;i!=end;){var next=i.getNext();ins.remove(i);i=next;}
        hits.merge("inventory-sizing",1,Integer::sum);
    }
}