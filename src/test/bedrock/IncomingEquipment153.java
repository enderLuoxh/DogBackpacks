import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import io.netty.buffer.Unpooled;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.data.PacketRecipient;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.*;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.*;
import org.cloudburstmc.protocol.bedrock.packet.*;
import org.geysermc.geyser.GeyserResources;
import org.geysermc.geyser.*;
import org.geysermc.geyser.inventory.*;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.registry.populator.DataComponentRegistryPopulator;
import org.geysermc.geyser.registry.type.*;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BundleCache;
import org.geysermc.geyser.translator.inventory.PlayerInventoryTranslator;
import org.geysermc.geyser.translator.protocol.bedrock.BedrockItemStackRequestTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EquipmentSlot;
import org.geysermc.mcprotocollib.protocol.data.game.level.sound.BuiltinSound;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseStatus;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.*;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.*;

public final class IncomingEquipment153 {
    static int n,creativeAlias,cursorAlias,offhandAlias;
    static void ck(boolean test,String label){if(!test)throw new AssertionError(label); n++;}
    static final class Detached extends GeyserSession {
        Detached(){super(null,null,null);throw new AssertionError("No live Geyser permitted");}
        final List<Packet> down=new ArrayList<>();
        final List<BedrockPacket> up=new ArrayList<>();
        @Override public void sendDownstreamGamePacket(Packet packet){down.add(packet);}
        @Override public void sendUpstreamPacket(BedrockPacket packet){up.add(packet);}
    }
    @SuppressWarnings({"unchecked","removal"})
    static <T>T blank(Class<T> type)throws Exception{
        var f=sun.misc.Unsafe.class.getDeclaredField("theUnsafe");f.setAccessible(true);
        return (T)((sun.misc.Unsafe)f.get(null)).allocateInstance(type);
    }
    static void field(Object object,Class<?> type,String name,Object value)throws Exception{
        var f=type.getDeclaredField(name);f.setAccessible(true);f.set(object,value);
    }
    static List<Item> tiers;
    static List<ItemStack> paperBags;
    static final int HEAD=5,CHEST=6,CARRIED=-1,HOTBAR=36,OFFHAND=45,STORAGE=9;
    static ItemMappings mappings(){
        var sample=new ArrayList<>(tiers);sample.addAll(List.of(Items.AIR,Items.IRON_HELMET,Items.SHIELD,Items.LEATHER_CHESTPLATE,Items.IRON_CHESTPLATE));
        var list=new ItemMapping[sample.stream().mapToInt(Item::javaId).max().orElseThrow()+1];
        Arrays.fill(list,ItemMapping.AIR);
        int runtime=500;
        for(var item:sample){
            int id=item.javaId();if(item==Items.AIR)continue;
            list[id]=ItemMapping.builder().javaItem(item).bedrockIdentifier(item.javaKey().asString())
                  .bedrockDefinition(new SimpleItemDefinition(item.javaKey().asString(),runtime++,false)).build();
        }
        return ItemMappings.builder().items(list).build();
    }
    static Detached fixture(GameMode mode)throws Exception{
        var s=blank(Detached.class);
        field(s,GeyserSession.class,"geyser",GeyserImpl.getInstance());
        field(s,GeyserSession.class,"playerEntity",blank(org.geysermc.geyser.entity.type.player.SessionPlayerEntity.class));
        field(s,Detached.class,"down",new ArrayList<Packet>());
        field(s,Detached.class,"up",new ArrayList<BedrockPacket>());
        field(s,GeyserSession.class,"itemNetId",new AtomicInteger(100));
        field(s,GeyserSession.class,"inventoryClicksLeft",512); // Exact constructor default, deliberately not replenished.
        field(s,GeyserSession.class,"gameMode",mode);
        field(s,GeyserSession.class,"bundleCache",new BundleCache(s));
        var registrySet=org.geysermc.geyser.registry.java.BuiltInJavaRegistries.PROVIDER;
        field(s,GeyserSession.class,"javaRegistries",registrySet);
        field(s,GeyserSession.class,"componentCache",new org.geysermc.geyser.session.cache.ComponentCache(registrySet));
        s.setItemMappings(mappings());
        s.setEmulatePost1_13Logic(true);
        s.setEmulatePost1_16Logic(true);
        s.setEmulatePost1_18Logic(true);
        var type=new PlayerInventoryTranslator();
        var inventory=new PlayerInventory(s);
        var holder=new InventoryHolder<>(s,inventory,type);
        field(s,GeyserSession.class,"playerInventoryHolder",holder);
        s.setInventoryHolder(holder);
        return s;
    }
    static GeyserItemStack item(Detached s,Item item,String label){
        if(paperBags!=null&&tiers.contains(item)&&label.startsWith("bag-")){
            var incoming=paperBags.get(tiers.indexOf(item)*2+(label.equals("bag-a")?0:1));
            ck(incoming.getId()==item.javaId(),"actual Paper item registration matches Geyser");
            return GeyserItemStack.from(s,incoming);
        }
        var data=new DataComponents(new HashMap<>());
        var custom=NbtMap.builder().putString("fixture",label);
        if(tiers.contains(item)&&label.startsWith("bag-")){
            int material=tiers.indexOf(item);
            String tier=List.of("LEATHER","COPPER","IRON","GOLD","DIAMOND","NETHERITE").get(material);
            custom.putCompound("dogbackpacks_basic",NbtMap.builder().putInt("format",3).putString("tier",tier)
                    .putString("instance",new UUID(0,1000L+material*2+(label.equals("bag-a")?0:1)).toString()).build());
        }
        data.put(DataComponentTypes.CUSTOM_DATA,custom.build());
        if(tiers.contains(item)){
            data.put(DataComponentTypes.MAX_STACK_SIZE,1);
            data.put(DataComponentTypes.EQUIPPABLE,Equippable.builder().slot(EquipmentSlot.CHESTPLATE)
                    .equipSound(BuiltinSound.ITEM_ARMOR_EQUIP_GENERIC).shearingSound(BuiltinSound.ITEM_SHEARS_SNIP).build());
        }
        return item.newItemStack(s,1,data);
    }
    static ItemStackRequestSlotData ref(Detached s,int javaSlot){
        var source=javaSlot<0?s.getPlayerInventory().getCursor():s.getPlayerInventory().getItem(javaSlot);
        var type=switch(javaSlot){
            case HEAD,CHEST -> ContainerSlotType.ARMOR;
            case OFFHAND -> ContainerSlotType.OFFHAND;
            case HOTBAR -> ContainerSlotType.HOTBAR;
            case STORAGE -> ContainerSlotType.INVENTORY;
            case CARRIED -> ContainerSlotType.CURSOR;
            default -> throw new IllegalArgumentException("fixture slot");
        };
        int cell=switch(javaSlot){case CARRIED,HEAD,HOTBAR->0;case CHEST,OFFHAND->1;default->javaSlot;};
        return new ItemStackRequestSlotData(type,cell,source.isEmpty()?0:source.getNetId(),new FullContainerName(type,null));
    }
    static PlaceAction place(Detached s,int from,int to){return new PlaceAction(1,ref(s,from),ref(s,to));}
    static TakeAction take(Detached s,int from,int to){return new TakeAction(1,ref(s,from),ref(s,to));}
    static SwapAction swap(Detached s,int from,int to){return new SwapAction(ref(s,from),ref(s,to));}
    static void simulate(Detached s,ItemStackRequestAction... actions){
        s.down.clear();s.up.clear();
        var request=new ItemStackRequestPacket();
        request.getRequests().add(new ItemStackRequest(-57,actions,new String[0]));
        var reader=GameProtocol.getBedrockCodec(2259);
        var writer=Bedrock_v2259.CODEC;
        int clickBudget=s.getInventoryClicksLeft();
        var b=Unpooled.buffer();
        try{
            writer.tryEncode(writer.createHelper(),b,request);
            var decoded=(ItemStackRequestPacket)reader.tryDecode(reader.createHelper(),b,reader.getPacketDefinition(ItemStackRequestPacket.class).getId(),PacketRecipient.SERVER);
            ck(!b.isReadable(),"2259 input fully decoded");
            new BedrockItemStackRequestTranslator().translate(s,decoded);
        }finally{b.release();}
        var response=s.up.stream().filter(ItemStackResponsePacket.class::isInstance).map(ItemStackResponsePacket.class::cast).toList();
        ck(response.size()==1&&response.getFirst().getEntries().size()==1,"one response to one input action");
        ck(response.getFirst().getEntries().getFirst().getResult()==ItemStackResponseStatus.OK,"valid ordinary request accepted: "+Arrays.toString(actions));
        if(s.getGameMode()==GameMode.SURVIVAL)ck(!s.down.isEmpty()&&s.getInventoryClicksLeft()<clickBudget,"real click plan applied");
    }
    static String marker(GeyserItemStack stack){
        if(stack.isEmpty())return "";
        var custom=stack.getComponent(DataComponentTypes.CUSTOM_DATA);
        if(stack.isEmpty())return "";
        return marker(custom);
    }
    static String marker(NbtMap custom){
        if(custom==null)return "";
        var tag=custom.getString("fixture","");
        if(!tag.isEmpty())return tag;
        var id=custom.getCompound("dogbackpacks_basic").getString("instance","");
        if(id.isEmpty())return "";
        long code=UUID.fromString(id).getLeastSignificantBits();
        if(code>=500&&code<=505)return "bag-a";
        if(code>=900&&code<=905)return "bag-b";
        throw new IllegalArgumentException("test does not accept arbitrary item identities");
    }
    static void paperInput(java.nio.file.Path input)throws Exception{
        ck(java.nio.file.Files.size(input)>0&&java.nio.file.Files.size(input)<16384,"synthetic Paper export bounded");
        var b=Unpooled.wrappedBuffer(java.nio.file.Files.readAllBytes(input));
        var prepared=new ArrayList<ItemStack>();
        try {
            for(int i=0;i<12;i++){
                var stack=MinecraftTypes.readOptionalItemStack(b);
                ck(stack!=null&&stack.getAmount()==1,"one exported ordinary Paper stack");
                var data=stack.getDataComponentsPatch();
                ck(marker(data.get(DataComponentTypes.CUSTOM_DATA)).equals(i%2==0?"bag-a":"bag-b"),"recorded synthetic Paper identity");
                ck(data.get(DataComponentTypes.EQUIPPABLE).slot()==EquipmentSlot.CHESTPLATE,"normal Paper equipment body only");
                prepared.add(stack);
            }
            ck(!b.isReadable(),"exact 12-stack Paper payload consumed");
        } finally {b.release();}
        paperBags=List.copyOf(prepared);
    }
    static void expect(Detached s,Map<String,Integer> expected){expect(s,expected,true);}
    static void expect(Detached s,Map<String,Integer> expected,boolean requireDistinctNetIds){
        var inv=s.getPlayerInventory();var seen=new HashMap<String,Integer>();var ids=new HashSet<Integer>();
        for(int slot=CARRIED;slot<inv.getSize();slot++){
            var stack=slot==CARRIED?inv.getCursor():inv.getItem(slot);
            var tag=marker(stack);
            if(!tag.isEmpty()){
                ck(stack.getAmount()==1&&seen.put(tag,slot)==null,"independent fixture identity in one location");
                if(requireDistinctNetIds)ck(ids.add(stack.getNetId()),"distinct populated slot IDs");
            }
        }
        ck(seen.equals(expected),"expected observed slots; got "+seen+" not "+expected);
    }
    static void downstream(Detached s,Set<Integer> allowed,Set<Integer> actualTargets){
        var seen=new HashSet<Integer>();
        for(var packet:s.down){
            ck(packet instanceof ServerboundContainerClickPacket,"ordinary action must not synthesize creative slot writes");
            var click=(ServerboundContainerClickPacket)packet;
            ck(click.getContainerId()==0&&allowed.contains(click.getSlot()),"correct Java personal menu targets: "+click.getSlot());
            ck(allowed.containsAll(click.getChangedSlots().keySet()),"other armor untouched by click prediction");
            seen.add(click.getSlot());
        }
        ck(seen.equals(actualTargets),"only the requested click plan uses these targets: "+seen+" expected "+actualTargets);
    }
    static Map<String,Integer> state(int first,int second,int shield){
        var result=new HashMap<String,Integer>();
        result.put("helmet",HEAD);result.put("shield",shield);result.put("bag-a",first);
        if(second!=Integer.MIN_VALUE)result.put("bag-b",second);
        return result;
    }
    @SuppressWarnings("unchecked")
    static void bundledLocale() throws Exception {
        Class<?> type=org.geysermc.geyser.text.GeyserLocale.class;
        field(null,type,"DEFAULT_LOCALE","en_US");
        var f=type.getDeclaredField("LOCALE_MAPPINGS");f.setAccessible(true);
        var properties=new Properties();
        try(var in=Objects.requireNonNull(type.getResourceAsStream("/languages/texts/en_US.properties"))){
            properties.load(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8));
        }
        ((Map<String,Properties>)f.get(null)).put("en_US",properties);
    }
    static void detachedBootstrap() throws Exception {
        var logger=(GeyserLogger)java.lang.reflect.Proxy.newProxyInstance(GeyserLogger.class.getClassLoader(),new Class<?>[]{GeyserLogger.class},(proxy,m,a)->{
            if(m.getName().equals("isDebug"))return false;
            if(m.getName().equals("error")||m.getName().equals("severe"))System.err.println("detached logger (synthetic only): "+Arrays.toString(a));
            if(m.getReturnType()==void.class)return null;
            throw new IllegalStateException("No logger access for "+m.getName());
        });
        var config=(org.geysermc.geyser.configuration.GeyserConfig)java.lang.reflect.Proxy.newProxyInstance(
                org.geysermc.geyser.configuration.GeyserConfig.class.getClassLoader(),
                new Class<?>[]{org.geysermc.geyser.configuration.GeyserConfig.class},(proxy,m,a)->{
                    if(m.getName().equals("debugMode"))return false;
                    throw new IllegalStateException("Detached config does not provide "+m.getName());
                });
        var boot=(GeyserBootstrap)java.lang.reflect.Proxy.newProxyInstance(GeyserBootstrap.class.getClassLoader(),new Class<?>[]{GeyserBootstrap.class},(proxy,m,a)->{
            return switch(m.getName()){
                case "getResourceOrThrow" -> GeyserResources.DEFAULT.getResourceOrThrow((String)a[0]);
                case "getGeyserLogger" -> logger;
                case "config" -> config;
                default -> throw new IllegalStateException("Detached does not provide "+m.getName());
            };
        });
        var geyser=blank(GeyserImpl.class);
        field(geyser,GeyserImpl.class,"bootstrap",boot);
        field(null,GeyserImpl.class,"instance",geyser);
        org.geysermc.api.Geyser.set(geyser);
    }
    static int creativePlacement(Detached s,Map<String,Integer> before,Map<String,Integer> after,int first,int last){
        var inverse=new HashMap<Integer,String>();before.forEach((id,slot)->inverse.put(slot,id));
        var effects=new HashSet<Integer>();int max=1;
        for(var p:s.down){
            ck(p instanceof ServerboundSetCreativeModeSlotPacket,"ordinary creative UI uses the dedicated Java slot operation");
            var write=(ServerboundSetCreativeModeSlotPacket)p;
            var slot=(int)write.getSlot();
            ck(slot==first||slot==last,"creative move never writes unrelated armor");
            ck(effects.add(slot),"one creative write to each participating slot");
            var value=write.getClickedItem();
            if(value==null||value.getAmount()==0){inverse.remove(slot);}else{
                ck(value.getAmount()==1,"no expanded identity stack size");
                var name=marker(value.getDataComponentsPatch().get(DataComponentTypes.CUSTOM_DATA));
                inverse.put(slot,name);
            }
            var seen=new HashMap<String,Integer>();
            for(String id:inverse.values())max=Math.max(max,seen.merge(id,1,Integer::sum));
        }
        var result=new HashMap<Integer,String>();after.forEach((id,slot)->result.put(slot,id));
        ck(effects.size()==2&&inverse.equals(result),"after both writes, Java view has exactly the desired identities");
        return max;
    }
    static boolean aliasOnResponse(Detached s,int a,int b,ContainerSlotType left,ContainerSlotType right){
        var inv=s.getPlayerInventory();
        var source=a==CARRIED?inv.getCursor():inv.getItem(a);
        var dest=b==CARRIED?inv.getCursor():inv.getItem(b);
        boolean alias=source.getNetId()==dest.getNetId();
        var response=s.up.stream().filter(ItemStackResponsePacket.class::isInstance).map(ItemStackResponsePacket.class::cast).findFirst().orElseThrow().getEntries().getFirst();
        var ids=response.getContainers().stream().filter(c->c.getContainer()==left||c.getContainer()==right)
                .flatMap(c->c.getItems().stream()).map(c->c.getStackNetworkId()).toList();
        ck(ids.size()==2&&ids.get(0).equals(ids.get(1))==alias,"Bedrock response reflects two final bridge operands");
        return alias;
    }
    static void cursorSwaps(Item tier)throws Exception{
        for(boolean sourceCursor:new boolean[]{false,true}){
            var s=fixture(GameMode.CREATIVE);var inv=s.getPlayerInventory();
            inv.setItem(HEAD,item(s,Items.IRON_HELMET,"helmet"),s);
            inv.setItem(CHEST,item(s,tier,"bag-b"),s);
            inv.setItem(OFFHAND,item(s,Items.SHIELD,"shield"),s);
            inv.setCursor(item(s,tier,"bag-a"),s);
            expect(s,state(CARRIED,CHEST,OFFHAND));
            simulate(s,sourceCursor?swap(s,CARRIED,CHEST):swap(s,CHEST,CARRIED));
            expect(s,state(CHEST,CARRIED,OFFHAND),false);
            if(aliasOnResponse(s,CHEST,CARRIED,ContainerSlotType.ARMOR,ContainerSlotType.CURSOR))cursorAlias++;
            ck(s.down.size()==1&&s.down.getFirst() instanceof ServerboundSetCreativeModeSlotPacket write
                    &&write.getSlot()==CHEST&&marker(write.getClickedItem().getDataComponentsPatch().get(DataComponentTypes.CUSTOM_DATA)).equals("bag-a"),
                    "cursor swap writes exactly the intended chest stack once");
        }
    }
    static int creative(Item tier)throws Exception{
        var s=fixture(GameMode.CREATIVE);var inv=s.getPlayerInventory();int peak=1;
        inv.setItem(HEAD,item(s,Items.IRON_HELMET,"helmet"),s);
        inv.setItem(HOTBAR,item(s,tier,"bag-a"),s);
        inv.setItem(OFFHAND,item(s,Items.SHIELD,"shield"),s);
        var in=state(HOTBAR,Integer.MIN_VALUE,OFFHAND);var out=state(CHEST,Integer.MIN_VALUE,OFFHAND);
        expect(s,in);simulate(s,place(s,HOTBAR,CHEST));expect(s,out);
        peak=Math.max(peak,creativePlacement(s,in,out,HOTBAR,CHEST));
        simulate(s,place(s,CHEST,HOTBAR));expect(s,in);
        peak=Math.max(peak,creativePlacement(s,out,in,CHEST,HOTBAR));
        inv.setItem(CHEST,item(s,tier,"bag-b"),s);
        in=state(HOTBAR,CHEST,OFFHAND);out=state(CHEST,HOTBAR,OFFHAND);
        expect(s,in);simulate(s,swap(s,HOTBAR,CHEST));expect(s,out,false);
        if(aliasOnResponse(s,HOTBAR,CHEST,ContainerSlotType.HOTBAR,ContainerSlotType.ARMOR))creativeAlias++;
        peak=Math.max(peak,creativePlacement(s,in,out,HOTBAR,CHEST));
        in=out;out=state(CHEST,OFFHAND,HOTBAR);
        simulate(s,swap(s,HOTBAR,OFFHAND));expect(s,out);
        peak=Math.max(peak,creativePlacement(s,in,out,HOTBAR,OFFHAND));
        var off=fixture(GameMode.CREATIVE);var offInv=off.getPlayerInventory();
        offInv.setItem(HEAD,item(off,Items.IRON_HELMET,"helmet"),off);
        offInv.setItem(CHEST,item(off,tier,"bag-a"),off);
        offInv.setItem(OFFHAND,item(off,tier,"bag-b"),off);
        in=Map.of("helmet",HEAD,"bag-a",CHEST,"bag-b",OFFHAND);out=Map.of("helmet",HEAD,"bag-a",OFFHAND,"bag-b",CHEST);
        expect(off,in);simulate(off,swap(off,CHEST,OFFHAND));expect(off,out,false);
        if(aliasOnResponse(off,CHEST,OFFHAND,ContainerSlotType.ARMOR,ContainerSlotType.OFFHAND))offhandAlias++;
        peak=Math.max(peak,creativePlacement(off,in,out,CHEST,OFFHAND));
        cursorSwaps(tier);
        return peak;
    }
    static void unrelatedCreative()throws Exception{
        var s=fixture(GameMode.CREATIVE);var inv=s.getPlayerInventory();
        inv.setItem(HEAD,item(s,Items.IRON_HELMET,"helmet"),s);
        inv.setItem(HOTBAR,item(s,Items.LEATHER_CHESTPLATE,"vanilla-leather"),s);
        inv.setItem(CHEST,item(s,Items.IRON_CHESTPLATE,"vanilla-iron"),s);
        inv.setItem(OFFHAND,item(s,Items.SHIELD,"shield"),s);
        var before=Map.of("helmet",HEAD,"vanilla-leather",HOTBAR,"vanilla-iron",CHEST,"shield",OFFHAND);
        var after=Map.of("helmet",HEAD,"vanilla-leather",CHEST,"vanilla-iron",HOTBAR,"shield",OFFHAND);
        expect(s,before);simulate(s,swap(s,HOTBAR,CHEST));expect(s,after);
        creativePlacement(s,before,after,HOTBAR,CHEST);
        var witness=new StringBuilder();
        for(var p:s.down){
            var slot=(ServerboundSetCreativeModeSlotPacket)p;
            witness.append(slot.getSlot()).append(':').append(slot.getClickedItem().getId()).append(';');
        }
        for(int loc:new int[]{HEAD,CHEST,HOTBAR,OFFHAND})witness.append(loc).append('=').append(inv.getItem(loc).getNetId()).append(';');
        var data=witness.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        System.out.println("B1352_CREATIVE_UNRELATED_VANILLA_PASS assertions="+n+" witness="+
                HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data)));
    }
    public static void main(String[] args)throws Exception{
        detachedBootstrap();
        bundledLocale();
        org.geysermc.geyser.registry.Registries.BLOCK_ENTITIES.load();
        DataComponentRegistryPopulator.load(GeyserResources.DEFAULT);
        Items.bootstrap();
        tiers=List.of(Items.LEATHER,Items.COPPER_INGOT,Items.IRON_INGOT,Items.GOLD_INGOT,Items.DIAMOND,Items.NETHERITE_INGOT);
        org.geysermc.geyser.registry.java.BuiltInJavaRegistries.bootstrap();
        org.geysermc.geyser.registry.java.BuiltInJavaRegistries.freeze();
        for(String a:args)if(a.startsWith("--paper="))paperInput(java.nio.file.Path.of(a.substring(8)));
        if(List.of(args).contains("--unrelated")){unrelatedCreative();return;}
        if(List.of(args).contains("--creative")){
            int peak=1;for(var tier:tiers)peak=Math.max(peak,creative(tier));
            boolean fixed=List.of(args).contains("--fixed");
            ck(creativeAlias==(fixed?0:6)&&offhandAlias==(fixed?0:6)&&cursorAlias==(fixed?0:12),"expect exact old or fixed results by test variant");
            System.out.println("B1352_BEDROCK2259_CREATIVE_INPUT_PASS assertions="+n+" intermediateIdentityPeak="+peak+" chestHotbarAlias="+creativeAlias+" chestOffhandAlias="+offhandAlias+" chestCursorAlias="+cursorAlias+" no_client_no_server=true");
            return;
        }
        for(var tier:tiers){
            var s=fixture(GameMode.SURVIVAL);var inv=s.getPlayerInventory();
            inv.setItem(HEAD,item(s,Items.IRON_HELMET,"helmet"),s);
            inv.setItem(HOTBAR,item(s,tier,"bag-a"),s);
            inv.setItem(OFFHAND,item(s,Items.SHIELD,"shield"),s);
            expect(s,state(HOTBAR,Integer.MIN_VALUE,OFFHAND));
            simulate(s,place(s,HOTBAR,CHEST));
            downstream(s,Set.of(HOTBAR,CHEST),Set.of(HOTBAR,CHEST));expect(s,state(CHEST,Integer.MIN_VALUE,OFFHAND));
            simulate(s,take(s,CHEST,CARRIED));
            downstream(s,Set.of(CHEST),Set.of(CHEST));expect(s,state(CARRIED,Integer.MIN_VALUE,OFFHAND));
            simulate(s,place(s,CARRIED,HOTBAR));
            downstream(s,Set.of(HOTBAR),Set.of(HOTBAR));expect(s,state(HOTBAR,Integer.MIN_VALUE,OFFHAND));
            // A second, genuinely distinct same-appearance fixture is supplied by the synthetic baseline.
            inv.setItem(CHEST,item(s,tier,"bag-b"),s);
            simulate(s,swap(s,HOTBAR,CHEST));
            downstream(s,Set.of(HOTBAR,CHEST),Set.of(HOTBAR,CHEST));expect(s,state(CHEST,HOTBAR,OFFHAND));
            simulate(s,swap(s,HOTBAR,OFFHAND));
            downstream(s,Set.of(HOTBAR,OFFHAND),Set.of(HOTBAR,OFFHAND));expect(s,state(CHEST,OFFHAND,HOTBAR));
            simulate(s,swap(s,HOTBAR,OFFHAND));
            downstream(s,Set.of(HOTBAR,OFFHAND),Set.of(HOTBAR,OFFHAND));expect(s,state(CHEST,HOTBAR,OFFHAND));
            simulate(s,place(s,CHEST,STORAGE));
            downstream(s,Set.of(CHEST,STORAGE),Set.of(CHEST,STORAGE));expect(s,state(STORAGE,HOTBAR,OFFHAND));
        }
        System.out.println("B1352_BEDROCK2259_EQUIPMENT_INPUT_PASS assertions="+n+" detached_handler=true no_client_no_server=true");
    }
}
