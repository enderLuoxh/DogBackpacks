package org.geysermc.geyser.translator.inventory;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.*;
import io.netty.buffer.Unpooled;
import org.cloudburstmc.protocol.bedrock.data.PacketRecipient;
import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.common.SimpleDefinitionRegistry;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.*;
import org.geysermc.geyser.GeyserResources;
import org.geysermc.geyser.entity.type.LivingEntity;
import org.geysermc.geyser.inventory.*;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.registry.populator.DataComponentRegistryPopulator;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EquipmentSlot;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/**
 * Run exact b1352 InventoryContent/InventorySlot method bodies with only item conversion,
 * unrelated player-head/glider/crafting and captured I/O replaced at test seams.
 * No clients, player data, network, or runtime classpatch. This excludes resource rendering.
 */
public final class EquipmentWire151Checks {
    static final String NAME=EquipmentWire151Checks.class.getName().replace('.','/');
    static final String SOURCE=PlayerInventoryTranslator.class.getName().replace('.','/');
    static final String STACK=GeyserItemStack.class.getName().replace('.','/');
    static final int HELMET=5, CHEST=6, MAIN=36, OFF=45;
    static final Map<GeyserItemStack,ItemData> ITEMS=new IdentityHashMap<>();
    static final Map<Integer,ItemDefinition> DEFINITIONS=new HashMap<>();
    static int n;
    static void ck(boolean ok,String what){if(!ok)throw new AssertionError(what);n++;}
    static boolean serialized;
    static BedrockPacket capture(BedrockPacket source){
        if(!serialized)return source;
        var defs=new HashMap<>(DEFINITIONS);
        defs.put(ItemData.AIR.getDefinition().getRuntimeId(),ItemData.AIR.getDefinition());
        var channels=SimpleDefinitionRegistry.<ItemDefinition>builder().addAll(defs.values()).build();
        var codec=GameProtocol.getBedrockCodec(2259);
        var h=codec.createHelper();h.setItemDefinitions(channels);
        var b=Unpooled.buffer();
        try {
            codec.tryEncode(h,b,source);
            // Geyser encodes outbound equipment; its server-side codec intentionally refuses
            // receipt of inventory content. Use the bundled native client-facing codec as reader.
            var reader=Bedrock_v2259.CODEC.createHelper();reader.setItemDefinitions(channels);
            reader.setBlockDefinitions(SimpleDefinitionRegistry.<BlockDefinition>builder().build());
            var decoded=Bedrock_v2259.CODEC.tryDecode(reader,b,codec.getPacketDefinition(source.getClass()).getId(),PacketRecipient.CLIENT);
            ck(!b.isReadable()&&decoded.getClass()==source.getClass(),"native 2259 wire consumed only this packet");
            if(source instanceof InventoryContentPacket plain && decoded instanceof InventoryContentPacket read){
                ck(plain.getContainerId()==read.getContainerId()&&plain.getContents().size()==read.getContents().size(),"same wire container");
                for(int i=0;i<plain.getContents().size();i++)wireItem(plain.getContents().get(i),read.getContents().get(i));
            }else if(source instanceof InventorySlotPacket plain && decoded instanceof InventorySlotPacket read){
                ck(plain.getContainerId()==read.getContainerId()&&plain.getSlot()==read.getSlot(),"same wire targeted slot");
                wireItem(plain.getItem(),read.getItem());
            }else throw new AssertionError("unexpected native wire packet");
            return decoded;
        }finally{b.release();}
    }
    static void wireItem(ItemData before,ItemData after){
        ck(before.getCount()==after.getCount()&&before.getDefinition().getRuntimeId()==after.getDefinition().getRuntimeId()
            &&before.getNetId()==after.getNetId()&&before.isUsingNetId()==after.isUsingNetId(),
            "wire preserved appearance and independent item identity");
    }

    static final class Session extends GeyserSession {
        Session(){super(null,null,null);throw new AssertionError("offline has no network");}
        List<BedrockPacket> emitted;
        @Override public void sendUpstreamPacket(BedrockPacket packet){emitted.add(packet);}
    }
    @SuppressWarnings({"unchecked","removal"})
    static <T>T blank(Class<T> t)throws Exception{
        var f=sun.misc.Unsafe.class.getDeclaredField("theUnsafe");f.setAccessible(true);
        return (T)((sun.misc.Unsafe)f.get(null)).allocateInstance(t);
    }
    static void field(Object obj,Class<?> owner,String key,Object value)throws Exception{
        var f=owner.getDeclaredField(key);f.setAccessible(true);f.set(obj,value);
    }
    public static ItemData item(GeyserItemStack s,GeyserSession session){
        if(s==GeyserItemStack.EMPTY)return ItemData.AIR;
        return Objects.requireNonNull(ITEMS.get(s),"unexpected item identity");
    }
    public static boolean notPlayerHead(GeyserItemStack source,Item unused){return false;}
    public static void unrelatedCraft(GeyserSession s,PlayerInventory inv){}
    public static void noHeadSkin(GeyserSession s,LivingEntity player){}
    public static ItemData normalArmor(GeyserSession s,GeyserItemStack stack,ItemData item){return item;}
    static Class<?> exactBodies()throws Exception{
        var node=new ClassNode();
        try(var f=PlayerInventoryTranslator.class.getResourceAsStream("PlayerInventoryTranslator.class")){
            new ClassReader(Objects.requireNonNull(f)).accept(node,ClassReader.SKIP_DEBUG);
        }
        var body=new ClassNode();
        body.version=node.version;body.name=SOURCE+"WireFixture151";body.superName="java/lang/Object";
        body.access=Opcodes.ACC_PUBLIC|Opcodes.ACC_FINAL;
        var sites=new HashMap<String,Integer>();
        for(var method:node.methods){
            if(!(method.name.equals("updateInventory")||method.name.equals("updateSlot"))||
                    !method.desc.contains("PlayerInventory;"))continue;
            // The exact bodies have a receiver local only by convention and never load it.
            for(var ins:method.instructions.toArray()){
                if(ins instanceof VarInsnNode v&&v.var==0)throw new AssertionError("unexpected receiver dependency");
                if(!(ins instanceof MethodInsnNode c))continue;
                final String seam,desc;
                if(c.owner.equals(STACK)&&c.name.equals("getItemData")){
                    seam="item";desc="(L"+STACK+";"+c.desc.substring(1);
                }else if(c.owner.equals(STACK)&&c.name.equals("is")){
                    seam="notPlayerHead";desc="(L"+STACK+";"+c.desc.substring(1);
                    var reg=c.getPrevious();
                    if(!(reg instanceof FieldInsnNode f)||!f.name.equals("PLAYER_HEAD"))throw new AssertionError("head source");
                    method.instructions.set(reg,new InsnNode(Opcodes.ACONST_NULL));
                }else if(c.owner.equals(SOURCE)&&c.name.equals("updateCraftingGrid")){
                    seam="unrelatedCraft";desc=c.desc;
                }else if(c.owner.endsWith("/FakeHeadProvider")&&c.name.equals("restoreOriginalSkin")){
                    seam="noHeadSkin";desc=c.desc;
                }else if(c.owner.endsWith("/GliderUtils")&&c.name.equals("toBedrockChest")){
                    seam="normalArmor";desc=c.desc;
                }else continue;
                sites.merge(seam,1,Integer::sum);
                method.instructions.set(c,new MethodInsnNode(Opcodes.INVOKESTATIC,NAME,seam,desc,false));
            }
            method.access=Opcodes.ACC_PUBLIC|Opcodes.ACC_STATIC;method.signature=null;
            method.desc="(Ljava/lang/Object;"+method.desc.substring(1);
            body.methods.add(method);
        }
        ck(body.methods.size()==2&&sites.equals(Map.of("item",5,"notPlayerHead",2,"unrelatedCraft",1,"noHeadSkin",1,"normalArmor",2)),
                "exact test seams only: "+sites);
        var writer=new ClassWriter(ClassWriter.COMPUTE_FRAMES|ClassWriter.COMPUTE_MAXS);
        body.accept(writer);
        return MethodHandles.lookup().defineClass(writer.toByteArray());
    }
    static GeyserItemStack stack(String id,int network,int javaId,int runtime){
        var stack=GeyserItemStack.of(null,javaId,1);
        var definition=DEFINITIONS.computeIfAbsent(runtime,key->new SimpleItemDefinition(id,key,true));
        ck(definition.getIdentifier().equals(id),"one registered item definition per Bedrock palette ID");
        ITEMS.put(stack,ItemData.builder().definition(definition)
                .count(1).usingNetId(true).netId(network).build());
        return stack;
    }
    static ItemData at(Map<Integer,List<ItemData>> grid,int container,int slot){return grid.get(container).get(slot);}
    static void sendFull(Method full,Session session,PlayerInventory data,Map<Integer,List<ItemData>> visible)throws Exception{
        session.emitted.clear();
        full.invoke(null,null,session,data);
        ck(session.emitted.size()==3,"full sync emits inventory, armor and offhand");
        for(var emitted:session.emitted){
            var p=capture(emitted);
            ck(p instanceof InventoryContentPacket,"full native content packet");
            var part=(InventoryContentPacket)p;
            ck(visible.put(part.getContainerId(),new ArrayList<>(part.getContents()))==null,"one full packet per container");
        }
        ck(visible.keySet().equals(Set.of(0,120,119))&&visible.get(0).size()==36&&visible.get(120).size()==4&&
                visible.get(119).size()==1,"separate containers");
    }
    static void sendOne(Method edit,Session session,PlayerInventory data,Map<Integer,List<ItemData>> visible,int menu)throws Exception{
        session.emitted.clear();edit.invoke(null,null,session,data,menu);
        ck(session.emitted.size()==1,"only changed slot emitted");
        var p=capture(session.emitted.getFirst());
        if(menu==OFF){
            ck(p instanceof InventoryContentPacket t&&t.getContainerId()==119&&t.getContents().size()==1,"offhand content on 119");
            visible.put(119,new ArrayList<>(((InventoryContentPacket)p).getContents()));
        }else{
            ck(p instanceof InventorySlotPacket,"native single slot update");
            var t=(InventorySlotPacket)p;
            ck(t.getContainerId()==(menu==MAIN?0:120)&&t.getSlot()==(menu==CHEST?1:0),"changed location only");
            visible.get(t.getContainerId()).set(t.getSlot(),t.getItem());
        }
    }
    static void state(Map<Integer,List<ItemData>> data,GeyserItemStack head,GeyserItemStack body,GeyserItemStack main,GeyserItemStack off){
        ck(at(data,120,0).equals(item(head,null)),"helmet did not borrow a bag");
        ck(at(data,120,1).equals(item(body,null)),"body independent");
        ck(at(data,0,0).equals(item(main,null)),"main hand independent");
        ck(at(data,119,0).equals(item(off,null)),"offhand independent");
        ck(at(data,120,2).equals(ItemData.AIR)&&at(data,120,3).equals(ItemData.AIR),"unused armor slots unchanged");
    }
    public static void main(String[] args)throws Exception{
        serialized=List.of(args).contains("--bedrock2259");
        DataComponentRegistryPopulator.load(GeyserResources.DEFAULT);
        var detached=exactBodies();
        var full=detached.getMethod("updateInventory",Object.class,GeyserSession.class,PlayerInventory.class);
        var edit=detached.getMethod("updateSlot",Object.class,GeyserSession.class,PlayerInventory.class,int.class);
        var session=blank(Session.class);session.emitted=new ArrayList<>();
        var inv=blank(PlayerInventory.class);
        var a=new GeyserItemStack[46];field(inv,Inventory.class,"items",a);field(inv,Inventory.class,"size",a.length);
        var empty=GeyserItemStack.EMPTY;
        var helmet=stack("minecraft:iron_helmet",100,1,400);
        var shield=stack("minecraft:shield",101,2,401);
        var suffixes=List.of("leather","copper","iron","gold","diamond","netherite");
        for(int tier=0;tier<6;tier++){
            // Same translated definition can legitimately represent three distinct instances/network IDs.
            String id="dogbackpacks_fixture:"+suffixes.get(tier);
            var bag=stack(id,200+tier,123,500+tier);
            var separateMain=stack(id,300+tier,123,500+tier);
            var separateOff=stack(id,400+tier,123,500+tier);
            for(boolean offhandHasShield:new boolean[]{false,true}){
                Arrays.fill(a,empty);a[HELMET]=helmet;a[CHEST]=bag;a[OFF]=offhandHasShield?shield:empty;
                var client=new HashMap<Integer,List<ItemData>>();
                sendFull(full,session,inv,client);state(client,a[HELMET],a[CHEST],a[MAIN],a[OFF]);
                var gear=inv.getEquipment();
                ck(gear.get(EquipmentSlot.HELMET)==helmet&&gear.get(EquipmentSlot.CHESTPLATE)==bag&&
                    gear.get(EquipmentSlot.MAIN_HAND)==empty&&gear.get(EquipmentSlot.OFF_HAND)==a[OFF],"actual entity equipment getters");
                a[CHEST]=empty;sendOne(edit,session,inv,client,CHEST);
                a[MAIN]=bag;sendOne(edit,session,inv,client,MAIN);state(client,a[HELMET],a[CHEST],a[MAIN],a[OFF]);
                a[MAIN]=empty;sendOne(edit,session,inv,client,MAIN);
                a[OFF]=bag;sendOne(edit,session,inv,client,OFF);state(client,a[HELMET],a[CHEST],a[MAIN],a[OFF]);
                a[CHEST]=bag;a[MAIN]=separateMain;a[OFF]=separateOff;
                for(int slot:new int[]{OFF,CHEST,MAIN})sendOne(edit,session,inv,client,slot);
                state(client,a[HELMET],a[CHEST],a[MAIN],a[OFF]);
                ck(Set.of(at(client,120,1).getNetId(),at(client,0,0).getNetId(),at(client,119,0).getNetId()).size()==3,
                        "three legitimate matching models never collapse their identities");
                a[HELMET]=empty;sendOne(edit,session,inv,client,HELMET);state(client,a[HELMET],a[CHEST],a[MAIN],a[OFF]);
            }
        }
        System.out.println("B1352_NATIVE_EQUIPMENT_WIRE_SCOPED_PASS assertions="+n+" serialized2259="+serialized+" no_client_render=true");
    }
}
