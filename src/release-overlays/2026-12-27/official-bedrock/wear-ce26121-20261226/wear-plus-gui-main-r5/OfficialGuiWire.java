package net.momirealms.craftengine.bedrock.geyser.pack;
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
public final class OfficialGuiWire {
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
  static net.momirealms.craftengine.bedrock.geyser.libs.gson.JsonObject read(Path p)throws Exception {
    try(var f=new java.util.zip.ZipFile(p.toFile()); var r=new java.io.InputStreamReader(f.getInputStream(f.getEntry("craftengine/items.json")),java.nio.charset.StandardCharsets.UTF_8)){
      return net.momirealms.craftengine.bedrock.geyser.libs.gson.JsonParser.parseReader(r).getAsJsonObject();
    }
  }
  static NbtMap encode(String base,CustomItemDefinition cd) throws Exception {
    var dc=new DataComponents(new HashMap<>());
    dc.put(DataComponentTypes.MAX_STACK_SIZE,64);
    var item=new Item(base,Item.builder().components(dc).resolvableComponents(List.of()));
    var reference=new GeyserMappingItem(base,0,null,null,false);
    var output=CustomItemRegistryPopulator.registerCustomItem(item,reference,cd,77,2259,true);
    return ((SimpleItemDefinition)output.itemDefinition()).getComponentData();
  }
  static String str(net.momirealms.craftengine.bedrock.geyser.libs.gson.JsonObject jo,String k){return jo.get(k).getAsString();}
  public static void main(String[] args)throws Exception{
    Geyser.set(new LocalApi());
    var old=read(Path.of(args[0]));var neu=read(Path.of(args[1]));
    var plan=new GeyserRegistrationPlan(net.momirealms.craftengine.bedrock.RegistrationPlanKind.ITEM,old.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    var newPlan=new GeyserRegistrationPlan(net.momirealms.craftengine.bedrock.RegistrationPlanKind.ITEM,neu.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    if(plan.sourceVersion()!=newPlan.sourceVersion())throw new AssertionError("source version unexpectedly changed");
    var items=new net.momirealms.craftengine.bedrock.geyser.item.GeyserItemRegistrationAdapter(plan.sourceVersion(),plan.headModels());
    for(var tier:List.of("leather","copper","iron","gold","diamond","netherite")){
      String model="dogbackpacks:backpack/"+tier;
      var source=old.getAsJsonArray("entries").asList().stream().map(x->x.getAsJsonObject()).filter(x->model.equals(str(x,"model"))).findFirst().orElseThrow();
      var edited=neu.getAsJsonArray("entries").asList().stream().map(x->x.getAsJsonObject()).filter(x->model.equals(str(x,"model"))).findFirst().orElseThrow();
      var realNames=new HashMap<String,String>();
      for(var v:source.getAsJsonArray("variants")){
         String ref=str(v.getAsJsonObject().getAsJsonObject("resources"),"display_block");
         // Synthetic block identifiers in this offline codec fixture, mapped from identical real resource keys.
         realNames.put(ref,"dogbackpacks:fixture/"+tier+(v.getAsJsonObject().has("world_view")?"_shelf":"_held"));
      }
      var prior=items.convert(source,realNames);var after=items.convert(edited,realNames);
      if(prior.failed()!=0||after.failed()!=0||prior.skipped()!=0||after.skipped()!=0||prior.variants().size()!=2||after.variants().size()!=2)throw new AssertionError("variant conversion "+tier);
      var a=prior.variants().stream().filter(x->x.worldView()==null).findFirst().orElseThrow();
      var b=after.variants().stream().filter(x->x.worldView()==null).findFirst().orElseThrow();
      var component=org.geysermc.geyser.api.item.custom.v2.component.geyser.GeyserItemDataComponents.BLOCK_PLACER;
      var ba=a.definition().components().get(component);var bb=b.definition().components().get(component);
      if(ba==null||bb==null||!ba.block().equals(bb.block())||!ba.useBlockIcon()||bb.useBlockIcon())throw new AssertionError("exact original display block + independent sprite "+tier);
      if(!a.definition().bedrockIdentifier().equals(b.definition().bedrockIdentifier())||!a.definition().model().equals(b.definition().model())||
         !Objects.equals(a.definition().displayName(),b.definition().displayName())||prior.placesBlock()!=after.placesBlock()||
         !Map.of("gui",0).equals(b.tintSources()))throw new AssertionError("original identity or selector drift "+tier);
      var newWire=after.componentPatch().apply(encode(str(edited,"item_type"),b.definition()),null).getCompound("components");
      var oldWire=prior.componentPatch().apply(encode(str(source,"item_type"),a.definition()),null).getCompound("components");
      if(!newWire.getCompound("minecraft:wearable").equals(oldWire.getCompound("minecraft:wearable"))||
         !"slot.armor.chest".equals(newWire.getCompound("minecraft:wearable").getString("slot"))||
         newWire.getCompound("item_properties").getInt("max_stack_size",0)!=1)throw new AssertionError("chest/stack drift "+tier);
      if(!Objects.equals(b.definition().bedrockOptions().defaultDyeableColor(),13394234)||
         !b.definition().bedrockOptions().icons().defaultIcon().equals("dbp:bag_main_"+tier)||
         !b.definition().bedrockOptions().icons().dyedIcon().equals("dbp:bag_main_"+tier+"_dyed"))throw new AssertionError("icon options wrong "+tier);
      System.out.println("PASS official CE adapter + Geyser b1352 encoder "+tier+": same 3D block, independent dyed icon, gui source 0, unchanged chest/count/name");
    }
  }
}
