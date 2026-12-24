import java.util.*;
import java.lang.invoke.MethodHandles;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.translator.inventory.PlayerInventoryTranslator;
import org.geysermc.geyser.translator.protocol.java.inventory.JavaSetPlayerInventoryTranslator;

/** Exact upstream b1352 ordinary slot mapping; no Geyser session or client started. */
public final class EquipmentSlot150Checks {
    static int assertions;
    static void check(boolean ok,String note){if(!ok)throw new AssertionError(note);assertions++;}
    static final int[] PAPER={39,38,37,36,40,0,8};
    static final int[] MENU={5,6,7,8,45,36,44};
    static final int[] CLIENT={0,1,2,3,1,0,8};
    static final ContainerSlotType[] TYPES={
        ContainerSlotType.ARMOR,ContainerSlotType.ARMOR,ContainerSlotType.ARMOR,ContainerSlotType.ARMOR,
        ContainerSlotType.OFFHAND,ContainerSlotType.HOTBAR,ContainerSlotType.HOTBAR
    };

    static Class<?> isolatedMappingMethods()throws Exception {
        // The real translator's base class statically initializes other protocol translators and locales.
        // Retain the two original pure method bodies and their original local indexes, without running that bootstrap.
        String owner=PlayerInventoryTranslator.class.getName().replace('.','/');
        ClassNode real=new ClassNode();
        try(var in=PlayerInventoryTranslator.class.getResourceAsStream("PlayerInventoryTranslator.class")){
            new ClassReader(Objects.requireNonNull(in)).accept(real,ClassReader.SKIP_DEBUG);
        }
        var test=new ClassNode();
        test.version=real.version;test.name=owner+"150Detached";test.superName="java/lang/Object";
        test.access=Opcodes.ACC_PUBLIC|Opcodes.ACC_FINAL;
        for(var m:real.methods) {
            boolean toJava=m.name.equals("bedrockSlotToJava")&&m.desc.endsWith(";)I");
            boolean toBedrock=m.name.equals("javaSlotToBedrockContainer")&&m.desc.startsWith("(ILorg/geysermc/geyser/inventory/PlayerInventory;");
            if(!toJava&&!toBedrock)continue;
            for(var n:m.instructions.toArray())
                if(n instanceof VarInsnNode v&&v.var==0)throw new AssertionError("pure mapper unexpectedly uses receiver");
            m.access=Opcodes.ACC_PUBLIC|Opcodes.ACC_STATIC;m.signature=null;
            m.desc="(Ljava/lang/Object;"+m.desc.substring(1);test.methods.add(m);
        }
        check(test.methods.size()==2,"exact methods found");
        var writer=new ClassWriter(ClassWriter.COMPUTE_FRAMES|ClassWriter.COMPUTE_MAXS);
        test.accept(writer);
        return MethodHandles.privateLookupIn(PlayerInventoryTranslator.class,MethodHandles.lookup()).defineClass(writer.toByteArray());
    }

    static void checkAccessors()throws Exception {
        // GeyserItemStack initializes the whole registry; read the shipped getter bodies instead.
        ClassNode type=new ClassNode();
        try(var in=PlayerInventory.class.getResourceAsStream("PlayerInventory.class")){
            new ClassReader(Objects.requireNonNull(in)).accept(type,ClassReader.SKIP_DEBUG);
        }
        var equipment=meaningful(type,"getEquipment","()Ljava/util/Map;");
        var wants=Map.of("HELMET",5,"CHESTPLATE",6,"LEGGINGS",7,"BOOTS",8,"OFF_HAND",45);
        var seen=new HashSet<String>();
        for(int i=0;i<equipment.size();i++){
            if(!(equipment.get(i) instanceof FieldInsnNode f)||f.getOpcode()!=Opcodes.GETSTATIC
               ||!f.owner.endsWith("/EquipmentSlot"))continue;
            check(seen.add(f.name),"one accessor per slot");
            if(f.name.equals("MAIN_HAND")){
                check(equipment.get(i+2) instanceof MethodInsnNode getter&&getter.name.equals("getItemInHand"),"main uses selected accessor");
            }else{
                check(equipment.get(i+2) instanceof FieldInsnNode values&&values.name.equals("items")
                        &&number(equipment.get(i+3))==wants.getOrDefault(f.name,-1)
                        &&equipment.get(i+4).getOpcode()==Opcodes.AALOAD,"independent backing index "+f.name);
            }
        }
        check(seen.size()==wants.size()+1,"complete physical equipment accessor");
        var off=meaningful(type,"getOffhand","()Lorg/geysermc/geyser/inventory/GeyserItemStack;");
        check(off.size()==5&&number(off.get(2))==45&&off.get(3).getOpcode()==Opcodes.AALOAD,"offhand getter reads menu 45");
        var held=meaningful(type,"getItemInHand","()Lorg/geysermc/geyser/inventory/GeyserItemStack;");
        int tail=held.size();
        check(held.get(tail-2).getOpcode()==Opcodes.AALOAD&&held.get(tail-3).getOpcode()==Opcodes.IADD
              &&held.get(tail-4) instanceof FieldInsnNode h&&h.name.equals("heldItemSlot")
              &&number(held.get(tail-6))==36&&held.get(tail-7) instanceof FieldInsnNode a&&a.name.equals("items"),
              "main uses 36 plus actual selected hotbar index");
    }
    static List<AbstractInsnNode> meaningful(ClassNode owner,String name,String desc){
        return Arrays.stream(owner.methods.stream().filter(m->m.name.equals(name)&&m.desc.equals(desc)).findFirst()
            .orElseThrow().instructions.toArray()).filter(i->i.getOpcode()>=0).toList();
    }
    static int number(AbstractInsnNode n){
        if(n instanceof IntInsnNode i)return i.operand;
        if(n.getOpcode()>=Opcodes.ICONST_M1&&n.getOpcode()<=Opcodes.ICONST_5)return n.getOpcode()-Opcodes.ICONST_0;
        return Integer.MIN_VALUE;
    }

    public static void main(String[] unused)throws Exception {
        var convert=JavaSetPlayerInventoryTranslator.class.getDeclaredMethod("toMenuSlot",int.class);
        convert.setAccessible(true);
        var mapping=isolatedMappingMethods();
        var toBedrock=mapping.getMethod("javaSlotToBedrockContainer",Object.class,int.class,PlayerInventory.class);
        var toJava=mapping.getMethod("bedrockSlotToJava",Object.class,ItemStackRequestSlotData.class);
        for(int i=0;i<PAPER.length;i++) {
            check((int)convert.invoke(null,PAPER[i])==MENU[i],"Paper index -> Java menu "+PAPER[i]);
            var slot=(org.geysermc.geyser.inventory.BedrockContainerSlot)toBedrock.invoke(null,null,MENU[i],null);
            check(slot.container()==TYPES[i]&&slot.slot()==CLIENT[i],"Java menu -> Bedrock container "+MENU[i]);
            var request=new ItemStackRequestSlotData(TYPES[i],CLIENT[i],0,new FullContainerName(TYPES[i],null));
            check((int)toJava.invoke(null,null,request)==MENU[i],"Bedrock container -> Java menu "+MENU[i]);
        }
        checkAccessors();
        System.out.println("B1352_EQUIPMENT_SLOTS_OK assertions="+assertions);
    }
}
