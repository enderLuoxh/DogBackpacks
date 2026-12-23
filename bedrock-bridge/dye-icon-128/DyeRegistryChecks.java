import java.nio.file.*;import java.util.*;import java.util.zip.*;
import net.momirealms.craftengine.bedrock.BedrockPackLayout;
import net.momirealms.craftengine.bedrock.geyser.pack.GeyserExtensionData;
import net.momirealms.craftengine.bedrock.geyser.item.GeyserItemRegistrationAdapter;
import net.momirealms.craftengine.bedrock.geyser.libs.gson.*;
final class DyeRegistryChecks {
 public static void main(String[] a)throws Exception {
  var defs=new HashMap<Class<?>,org.geysermc.geyser.registry.provider.ProviderSupplier>();
  var api=org.geysermc.geyser.api.GeyserApi.class;
  org.geysermc.api.Geyser.set((org.geysermc.geyser.api.GeyserApi)java.lang.reflect.Proxy.newProxyInstance(api.getClassLoader(),new Class[]{api},(o,m,p)->{
   if(m.getName().equals("provider"))return defs.get((Class<?>)p[0]).create((Object[])p[1]);
   return null;
  }));
  new org.geysermc.geyser.registry.loader.ProviderRegistryLoader().load(defs);
  var data=GeyserExtensionData.read(Path.of(a[0]),Files.createTempDirectory(Path.of(a[2]),"dyereg-"));
  var items=data.items();
  var converter=new GeyserItemRegistrationAdapter(items.get("source_version").getAsString());int count=0;
  try(var z=new ZipFile(a[1])){
   var atlas=JsonParser.parseReader(new java.io.InputStreamReader(z.getInputStream(z.getEntry("textures/item_texture.json")))).getAsJsonObject().getAsJsonObject("texture_data");
   for(var e:items.getAsJsonArray("entries")){
    var o=e.getAsJsonObject();if(!o.has("model")||!o.get("model").getAsString().startsWith("dogbackpacks:backpack/"))continue;
    var id=o.get("bedrock_identifier").getAsString();var k=BedrockPackLayout.dyedIconKey(id);
    var variant=java.util.stream.StreamSupport.stream(o.getAsJsonArray("variants").spliterator(),false).map(e1->e1.getAsJsonObject()).filter(o1->o1.get("bedrock_identifier").getAsString().equals(id)).findFirst().orElseThrow();
    var resource=variant.getAsJsonObject("resources");
    var builder=org.geysermc.geyser.api.item.custom.v2.CustomItemDefinition.Builder.class;
    var options=new java.util.ArrayList<org.geysermc.geyser.api.item.custom.v2.CustomItemBedrockOptions>();
    var stub=java.lang.reflect.Proxy.newProxyInstance(builder.getClassLoader(),new Class[]{builder},(ob,method,params)->{
     if(method.getName().equals("bedrockOptions"))options.add(((org.geysermc.geyser.api.item.custom.v2.CustomItemBedrockOptions.Builder)params[0]).build());
     return ob;
    });
    var active=GeyserItemRegistrationAdapter.class.getDeclaredMethod("applyResources",builder,org.geysermc.geyser.api.util.Identifier.class,JsonObject.class,Map.class);
    active.setAccessible(true);
    active.invoke(null,stub,org.geysermc.geyser.api.util.Identifier.of(id),resource,Map.of());
    if(options.size()!=1 || !k.equals(options.getFirst().icons().dyedIcon()) || resource.getAsJsonObject("tint_sources").get("gui").getAsInt()!=0 || !atlas.has(k) || z.getEntry(atlas.getAsJsonObject(k).get("textures").getAsString()+".tga")==null)throw new AssertionError("registration or icon check "+id);    count++;
   }
  }
  if(count!=6)throw new AssertionError("expected 6: "+count);
  System.out.println("DYE_ATLAS_NATIVE_REGISTRATION_PASS count="+count);
 }
}



