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
public final class NameWire12 {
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
  static boolean matches(CustomItemDefinition c, boolean stamp) {
    var p=(org.geysermc.geyser.api.predicate.context.item.ItemPredicateContext)java.lang.reflect.Proxy.newProxyInstance(
      NameWire12.class.getClassLoader(),
      new Class[]{org.geysermc.geyser.api.predicate.context.item.ItemPredicateContext.class},
      (o,m,a)->switch(m.getName()){
        case "customModelDataFlag" -> (int)a[0]==7&&stamp;
        case "count","maxStackSize" -> 1;
        case "dimension" -> Identifier.of("minecraft","overworld");
        case "components","chargedProjectiles" -> List.of();
        default -> throw new AssertionError("unexpected ordinary or preview predicate "+m);
      });
    if(c.predicateStrategy()!=org.geysermc.geyser.api.predicate.PredicateStrategy.AND)
      throw new AssertionError(c.predicateStrategy());
    return c.predicates().stream().allMatch(q->q.test(p));
  }
  public static void main(String[] args)throws Exception{
    Geyser.set(new LocalApi());cn.bigblackdog.backpacks.unified.PaintCheck12.test();
    var old=read(Path.of(args[0]));var neu=read(Path.of(args[1]));
    var p=new GeyserRegistrationPlan(net.momirealms.craftengine.bedrock.RegistrationPlanKind.ITEM,old.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    var items=new net.momirealms.craftengine.bedrock.geyser.item.GeyserItemRegistrationAdapter(p.sourceVersion(),p.headModels());
    for(var tier:List.of("leather","copper","iron","gold","diamond","netherite")){
      String model="dogbackpacks:backpack/"+tier;
      var orig=old.getAsJsonArray("entries").asList().stream().map(x->x.getAsJsonObject()).filter(x->model.equals(str(x,"model"))).findFirst().orElseThrow();
      var edit=neu.getAsJsonArray("entries").asList().stream().map(x->x.getAsJsonObject()).filter(x->model.equals(str(x,"model"))).findFirst().orElseThrow();
      var ref=new HashMap<String,String>();
      for(var v:orig.getAsJsonArray("variants")){
         String block=str(v.getAsJsonObject().getAsJsonObject("resources"),"display_block");
         ref.put(block,"dogbackpacks:proof/"+tier+(v.getAsJsonObject().has("world_view")?"_shelf":"_held"));
      }
      var a=items.convert(orig,ref);var b=items.convert(edit,ref);
      if(a.failed()!=0||b.failed()!=0||a.skipped()!=0||b.skipped()!=0||a.variants().size()!=3||b.variants().size()!=3)
          throw new AssertionError("mapping variant count or codec errors "+tier+" "+b);
      var normal=b.variants().stream().filter(x->x.worldView()==null&&!x.definition().bedrockIdentifier().path().endsWith("_dye_preview")).findFirst().orElseThrow();
      var dye=b.variants().stream().filter(x->x.definition().bedrockIdentifier().path().endsWith("_dye_preview")).findFirst().orElseThrow();
      var prior=a.variants().stream().filter(x->x.worldView()==null&&!x.definition().bedrockIdentifier().path().endsWith("_dye_preview")).findFirst().orElseThrow();
      var type=org.geysermc.geyser.api.item.custom.v2.component.geyser.GeyserItemDataComponents.BLOCK_PLACER;
      var nn=normal.definition(); var dd=dye.definition();
      if(!prior.definition().bedrockIdentifier().equals(nn.bedrockIdentifier())||
         !prior.definition().model().equals(nn.model())||!dd.model().equals(nn.model())||
         !nn.components().get(type).useBlockIcon()||dd.components().get(type).useBlockIcon()||
         !nn.components().get(type).block().equals(dd.components().get(type).block())||
         !matches(nn,false)||!matches(nn,true)||matches(dd,false)||!matches(dd,true)||
         dd.priority()<=nn.priority()||!Map.of("gui",0).equals(dye.tintSources()))
         throw new AssertionError("routing, held geometry or body-only tint failed "+tier+" priorities "+dd.priority()+" / "+nn.priority());
      var nw=b.componentPatch().apply(encode(str(edit,"item_type"),nn),null).getCompound("components");
      var ow=a.componentPatch().apply(encode(str(orig,"item_type"),prior.definition()),null).getCompound("components");
      if(!nw.equals(ow))throw new AssertionError("normal definition drift");
      var dw=b.componentPatch().apply(encode(str(edit,"item_type"),dd),null).getCompound("components");
             try(var z=new java.util.zip.ZipFile(args[2])){
        for(var part:List.of(nw,dw)){
         String key=part.getCompound("minecraft:display_name").getString("value");
         String label=edit.getAsJsonObject("components").getAsJsonObject("minecraft:item_name").get("text").getAsString();
         for(String locale:List.of("zh_CN","en_US","zh_TW")){
          var text=new String(z.getInputStream(z.getEntry("texts/"+locale+".lang")).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
          if(!text.lines().anyMatch(line->line.equals(key+"="+label)))throw new AssertionError(key);
         }
        }
       } if(!"slot.armor.chest".equals(nw.getCompound("minecraft:wearable").getString("slot"))||
          nw.getCompound("item_properties").getInt("max_stack_size",0)!=1||
         !dw.getCompound("item_properties").containsKey("minecraft:icon"))throw new AssertionError("wire constraints "+tier+" normal="+nw+" preview="+dw);
      System.out.println("PASS real adapter and codec "+tier+": preview priority "+dd.priority()+" vs normal "+nn.priority()+
          "; flag isolated; physical Bedrock exact NBT, 3D, chest and stack unchanged; tint index zero.");
    }
  }
}
