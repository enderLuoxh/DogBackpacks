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
    private static final String FUSION_PROTECTION = PREFIX + "integration/FusionProtection";
    private static final String SLOT_GUARD = PREFIX + "integration/WearSlot151";
    private static final String MENU_SCREEN = PREFIX + "menu/MenuScreen";
    private static final String MENU_CONTROLLER = PREFIX + "menu/PaperMenuController";
    private static final String PORTABLE_WORKBENCH = PREFIX + "menu/PortableWorkbench151";
    private static final String ESSENTIALS_HAT = PREFIX + "integration/EssentialsHat151";
    private static final Set<String> REBUILT_CLASSES = Set.of(HOPPER,HAND_WEAR,SLOT_GUARD,PORTABLE_WORKBENCH,ESSENTIALS_HAT);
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
        try(var stream=Files.walk(classes.resolve(PREFIX))){
            for (var file:stream.filter(Files::isRegularFile).toList()) {
                String name=classes.relativize(file).toString().replace(java.io.File.separatorChar,'/');
                if (REBUILT_CLASSES.stream().anyMatch(type -> name.equals(type+".class")
                        || name.startsWith(type+"$") && name.endsWith(".class"))) replacement.put(name,Files.readAllBytes(file));
            }
        }
        if(REBUILT_CLASSES.stream().anyMatch(type -> !replacement.containsKey(type+".class"))
            ||replacement.containsKey(HOPPER+"$Stamp.class")
            ||replacement.containsKey(HOPPER+"$PendingPlace.class")) throw new IllegalArgumentException("Expected rebuilt hopper, wear, workbench and compatibility sources");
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
                if(name.equals("plugin.yml")) {
                    String yaml=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
                    String old="  dogbackpacks.integration.range:\n    description: Configure five-block pickup for one's placed backpack in a verified owned claim\n    default: op";
                    String rangeMetadata="  dogbackpacks.integration.range:\n    description: Configure nearby item pickup for an authorized placed backpack\n    default: true";
                    if(yaml.indexOf(old)<0||yaml.indexOf(old)!=yaml.lastIndexOf(old)) throw new IllegalStateException("Unexpected range permission metadata");
                    bytes=yaml.replace(old,rangeMetadata).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                }
                if(name.startsWith(PREFIX)&&name.endsWith(".class")) bytes=transform(bytes);
                entries.put(name,bytes);
            }
        }
        if(!hits.keySet().containsAll(Set.of("inventory-sizing","wearable.enabled","ui-overlay.enabled",
             OLD_SCOPE_SWITCH,"ground-hopper65.enabled","ground-radius62.enabled","portable-disc.enabled","carried-magnet.materials","incoming-item-root-ceiling","hand-wear-route","landing-startup-removed","duplicate-place-preflight")))
            throw new IllegalStateException("Expected 551C anchors missing: "+hits);
        for (var branch:List.of("wear-armor-click","wear-armor-drag","portable-workbench-frame","portable-workbench-click","essentials-hat-enable","essentials-hat-disable"))
            if (hits.getOrDefault(branch,0)!=1) throw new IllegalStateException("Unexpected "+branch+" anchors");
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
            if (node.name.equals(MENU_SCREEN) && m.name.equals("frame") && Type.getArgumentTypes(m.desc).length==6) {
                decorateMenuFrame(m); changed=true;
            }
            if (node.name.equals(MENU_CONTROLLER)&&m.name.equals("click")) {
                weavePortableWorkbench(m); changed=true;
            }
            if (node.name.equals(FUSION_PROTECTION)&&(m.name.equals("click")||m.name.equals("drag"))) {
                weaveSlotGuard(m); changed=true;
            }
            if (node.name.equals(STARTUP) && m.name.equals("onEnable")) {
                removeLandingStartup(m);
                weaveEssentialsHatLifecycle(m,true);changed=true;
            }
            if (node.name.equals(STARTUP) && m.name.equals("onDisable")) {
                weaveEssentialsHatLifecycle(m,false);changed=true;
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
                        all.add(new InsnNode(POP)); // consume the Plugin receiver left by getConfig removal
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

    private static void decorateMenuFrame(MethodNode m) {
        String frame="L"+MENU_SCREEN+"$Frame;";
        var exits=Arrays.stream(m.instructions.toArray()).filter(i -> i.getOpcode()==ARETURN).toList();
        if (exits.size()!=1 || !m.desc.endsWith(frame)) throw new IllegalStateException("Unexpected MenuScreen frame result");
        m.instructions.insertBefore(exits.getFirst(),new MethodInsnNode(INVOKESTATIC,PORTABLE_WORKBENCH,"decorate","("+frame+")"+frame,false));
        hits.merge("portable-workbench-frame",1,Integer::sum);
    }

    private static void weavePortableWorkbench(MethodNode m) {
        String event="org/bukkit/event/inventory/InventoryClickEvent";
        var get=Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode c
                && c.owner.equals(event)&&c.name.equals("getClick")).findFirst().orElseThrow();
        var anchor=previousReal(get);var pass=previousReal(anchor);var stop=previousReal(pass);
        if (!m.desc.equals("(L"+event+";)Z") || !local(anchor,ALOAD,1)
                || pass.getOpcode()!=IRETURN||stop.getOpcode()!=ICONST_1
                || !(previousReal(stop) instanceof JumpInsnNode gate)||gate.getOpcode()!=IFNE)
            throw new IllegalStateException("Unexpected active menu click gate");
        var instructions=new InsnList();
        instructions.add(new VarInsnNode(ALOAD,1));
        String frame="L"+MENU_SCREEN+"$Frame;";
        instructions.add(new VarInsnNode(ALOAD,0));instructions.add(new FieldInsnNode(GETFIELD,MENU_CONTROLLER,"shown",frame));
        instructions.add(new VarInsnNode(ALOAD,0));instructions.add(new FieldInsnNode(GETFIELD,MENU_CONTROLLER,"viewer","Lorg/bukkit/entity/Player;"));
        instructions.add(new VarInsnNode(ALOAD,0));instructions.add(new FieldInsnNode(GETFIELD,MENU_CONTROLLER,"plugin","Lorg/bukkit/plugin/Plugin;"));
        instructions.add(new MethodInsnNode(INVOKESTATIC,PORTABLE_WORKBENCH,"click",
            "(L"+event+";"+frame+"Lorg/bukkit/entity/Player;Lorg/bukkit/plugin/Plugin;)Z",false));
        var nativeClick=new LabelNode();instructions.add(new JumpInsnNode(IFEQ,nativeClick));
        instructions.add(new InsnNode(ICONST_1));instructions.add(new InsnNode(IRETURN));
        instructions.add(nativeClick);
        instructions.add(new FrameNode(F_NEW,3,new Object[]{MENU_CONTROLLER,event,INTEGER},0,null));
        m.instructions.insertBefore(anchor,instructions);m.maxStack=Math.max(4,m.maxStack);
        hits.merge("portable-workbench-click",1,Integer::sum);
    }

    private static void weaveEssentialsHatLifecycle(MethodNode m,boolean enabling) {
        if (!m.desc.equals("()V")) throw new IllegalStateException("Unexpected plugin lifecycle method");
        var exits=Arrays.stream(m.instructions.toArray()).filter(i->i.getOpcode()==RETURN).toList();
        if (exits.size()!=1) throw new IllegalStateException("Expected one return in "+m.name+", found "+exits.size());
        var call=new InsnList();call.add(new VarInsnNode(ALOAD,0));
        call.add(new MethodInsnNode(INVOKESTATIC,ESSENTIALS_HAT,enabling?"install":"detach","(Lorg/bukkit/plugin/Plugin;)V",false));
        if (enabling) m.instructions.insertBefore(exits.getFirst(),call);
        else m.instructions.insert(call);
        hits.merge(enabling?"essentials-hat-enable":"essentials-hat-disable",1,Integer::sum);
    }

    private static void weaveSlotGuard(MethodNode m) {
        boolean click=m.name.equals("click");
        var event="org/bukkit/event/inventory/Inventory"+(click?"Click":"Drag")+"Event";
        if (!m.desc.equals("(L"+event+";)V")) throw new IllegalStateException("Unexpected armor slot event descriptor");
        var start=new InsnList();start.add(new VarInsnNode(ALOAD,1));
        start.add(new MethodInsnNode(INVOKESTATIC,SLOT_GUARD,m.name,m.desc,false));
        m.instructions.insert(start);
        hits.merge(click?"wear-armor-click":"wear-armor-drag",1,Integer::sum);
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