import org.geysermc.api.Geyser;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.command.CommandSource;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.EventBus;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.extension.ExtensionManager;
import org.geysermc.geyser.api.network.*;
import org.geysermc.geyser.api.util.*;
import org.geysermc.geyser.api.item.custom.v2.CustomItemDefinition;
import org.geysermc.geyser.api.item.custom.v2.component.java.*;
import org.geysermc.geyser.registry.loader.ProviderRegistryLoader;
import org.geysermc.geyser.registry.provider.ProviderSupplier;
import org.geysermc.geyser.registry.populator.CustomItemRegistryPopulator;
import org.geysermc.geyser.registry.type.GeyserMappingItem;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.*;
import org.geysermc.cumulus.form.Form;
import org.geysermc.cumulus.form.util.FormBuilder;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import java.nio.file.Path;
import java.util.*;

/** One process, no session/channel, no deployment; invokes verified upstream b1352 encoder itself. */
public final class OfficialWearWire {
  private static final class LocalApi implements GeyserApi {
    private final Map<Class<?>,ProviderSupplier> codecs=new ProviderRegistryLoader().load(new HashMap<>());
    public <R extends T,T> R provider(Class<T> c,Object... values) {
      var f=codecs.get(c); if(f==null)throw new IllegalStateException("missing provider "+c);
      @SuppressWarnings("unchecked") R out=(R)c.cast(f.create(values)); return out;
    }
    public GeyserConnection connectionByUuid(UUID x){return null;}
    public GeyserConnection connectionByXuid(String x){return null;}
    public List<GeyserConnection> onlineConnections(){return List.of();}
    public ExtensionManager extensionManager(){return null;}
    public EventBus<EventRegistrar> eventBus(){return null;}
    public RemoteServer defaultRemoteServer(){return null;}
    public BedrockListener bedrockListener(){return null;}
    public Path configDirectory(){throw new UnsupportedOperationException();}
    public Path packDirectory(){throw new UnsupportedOperationException();}
    public PlatformType platformType(){return null;}
    public MinecraftVersion supportedJavaVersion(){return null;}
    public List<MinecraftVersion> supportedBedrockVersions(){return List.of();}
    public CommandSource consoleCommandSource(){return null;}
    public boolean isBedrockPlayer(UUID id){return false;}
    public boolean sendForm(UUID id,Form f){return false;}
    public boolean sendForm(UUID id,FormBuilder<?,?,?> f){return false;}
    public boolean transfer(UUID id,String address,int port){throw new UnsupportedOperationException();}
    public int onlineConnectionsCount(){return 0;}
    public String usernamePrefix(){return "";}
  }
  private static NbtMap encode(String tier,String base,boolean wear) throws Exception {
    var cd=CustomItemDefinition.builder(Identifier.of("dogbackpacks","wear_fixture_"+tier),Identifier.of("dogbackpacks","backpack/"+tier));
    if(wear)cd.component(JavaItemDataComponents.EQUIPPABLE,JavaEquippable.of(JavaEquippable.EquipmentSlot.CHEST))
                .component(JavaItemDataComponents.MAX_STACK_SIZE,1);
    var dc=new DataComponents(new HashMap<>());
    dc.put(DataComponentTypes.MAX_STACK_SIZE,64);
    var item=new Item("minecraft:"+base,Item.builder().components(dc).resolvableComponents(List.of()));
    var reference=new GeyserMappingItem("minecraft:"+base,0,null,null,false);
    var output=CustomItemRegistryPopulator.registerCustomItem(item,reference,cd.build(),17,2259,true);
    return ((SimpleItemDefinition)output.itemDefinition()).getComponentData();
  }
  public static void main(String[] args)throws Exception{
    Geyser.set(new LocalApi());
    String[] tiers={"leather","copper","iron","gold","diamond","netherite"},
      bases={"leather","copper_ingot","iron_ingot","gold_ingot","diamond","netherite_ingot"};
    for(int i=0;i<6;i++){
      var current=encode(tiers[i],bases[i],false).getCompound("components");
      var candidate=encode(tiers[i],bases[i],true).getCompound("components");
      var armor=candidate.getCompound("minecraft:wearable");
      int max=candidate.getCompound("item_properties").getInt("max_stack_size",0);
      if (!"slot.armor.chest".equals(armor.getString("slot"))||max!=1
          || !current.getCompound("minecraft:wearable").isEmpty()
          || current.getCompound("item_properties").getInt("max_stack_size",0)!=64)
        throw new AssertionError(tiers[i]+": got "+armor+" / "+max+"; candidate keys "+candidate.keySet()+" / prior keys "+current.keySet());
      System.out.println("PASS official b1352 wire "+tiers[i]+": native slot.armor.chest, stack=1; no wearable and stack64 in negative control");
    }
  }
}
