package net.momirealms.craftengine.core.pack.bedrock.item.plan;

import java.util.*;
import java.nio.file.*;
import java.io.IOException;
import com.google.gson.*;
import net.momirealms.craftengine.core.util.*;
import net.momirealms.craftengine.core.pack.bedrock.*;
import net.momirealms.craftengine.core.pack.bedrock.model.*;
import net.momirealms.craftengine.core.pack.bedrock.texture.*;
import net.momirealms.craftengine.core.pack.bedrock.block.*;
import net.momirealms.craftengine.core.pack.bedrock.item.*;
import net.momirealms.craftengine.core.pack.bedrock.item.plan.ItemBehaviorDescription.*;
import net.momirealms.craftengine.core.pack.bedrock.item.render.*;
import net.momirealms.craftengine.core.pack.bedrock.item.visual.*;
import net.momirealms.craftengine.core.pack.bedrock.output.*;

/** Standalone fixture calling the official CE writer on copied, already-authored Java assets; never a server or production generator. */
public final class EquipmentRouteFixture {
 static final String[] tiers={"leather","copper","iron","gold","diamond","netherite"};
 static final String[] bases={"leather","copper_ingot","iron_ingot","gold_ingot","diamond","netherite_ingot"};
 static final Key prototype=Key.of("dogbackpacks","bedrock_wear_anchor");
 static boolean test(Path input,Path vanilla,Path output,boolean equipAsset)throws Exception{
  try(var java=JavaResourcePack.openZip(input,vanilla,MinecraftVersion.byName("26.3"));
      var store=net.momirealms.craftengine.libraries.jimfs.Jimfs.newFileSystem(net.momirealms.craftengine.libraries.jimfs.Configuration.forCurrentPlatform())) {
   var lookup=ItemModelBindingCompiler.lazy(java);
   var models=new JavaModelResources(java,new BedrockTextureRescaleSettings(Map.of()));
   var writer=new BedrockItemWriter(models,new BedrockItemIconRenderer(models));
   var pack=new BedrockPackOutput(store,false);
   Files.createDirectories(pack.pack()); Files.createDirectories(pack.data());
   var meta=new net.momirealms.craftengine.core.plugin.config.Config.BedrockPack(new net.momirealms.craftengine.bedrock.BedrockPackMetadata("local model encoding fixture","not for deployment"),null);
   pack.writePackSettings(java,meta,meta,meta);   var assets=pack.createItemAssets();
   var atlas=new BedrockTerrainAtlas(assets.textures(),BedrockFlipbookSettings.DEFAULT);
   var bindings=new ArrayList<ResolvedItemBinding>();
   for(int i=0;i<tiers.length;i++){
    String tier=tiers[i];
    var id=Key.of("dogbackpacks","bedrock_wear/"+tier);
    var model=Key.of("dogbackpacks","backpack/"+tier);
    var base=Key.of("minecraft",bases[i]);
    var wear=new JsonObject();
    wear.addProperty("slot","chest");
    if(equipAsset)wear.addProperty("asset_id",prototype.toString());
    var comps=Map.<Key,JsonElement>of(Key.of("minecraft","equippable"),wear,Key.of("minecraft","max_stack_size"),new JsonPrimitive(1));
    bindings.add(new ResolvedItemBinding(id,base,model,Objects.requireNonNull(lookup.apply(model)),new ItemBehaviorDescription(new Use(UseAnimation.NONE,new Ticks(0),new Ticks(0),false),SwingAnimation.NONE,SwingAnimation.NONE,false),new ItemRegistrationProperties(comps,null,null),false));
   }
   var registration=new ItemRegistrationPlan(bindings,List.of(),Map.of(),List.of());
   var blockDefs=new BedrockBlockDefinitions(assets.identifiers());
   var ctx=new BedrockItemGenerationContext(assets,atlas,blockDefs);
   var outVariants=new LinkedHashMap<Key,List<GeneratedItemVariant>>();
   for(var bean:bindings) {
    assets.beginItem();
    var variants=writer.write(bean,ctx,128,false);
    ctx.commitItem(bean.itemId(),bean.bedrockId());
    outVariants.put(bean.bedrockId(),variants);
   }
   ctx.playerAnimations().write(pack.pack());
   ctx.animalEquipment().write(pack.pack());
   ctx.elytraEquipment().write(pack.pack());
   var aliases=ctx.itemDisplayBlocks().finish();
   ctx.itemDisplayBlocks().close();
   atlas.finish(pack.pack());
   var result=new BedrockItemResourceGenerator.Result(outVariants,ctx.elytraEquipment().variants(),aliases,Set.of());
   Path plans=pack.data().resolve("craftengine"); Files.createDirectories(plans); ItemRegistrationPlanWriter.write(registration,models,plans.resolve("items.json"),result,pack.plans(),false);
   for(var bean:bindings){
    var normal=result.variants().get(bean.bedrockId()).stream().filter(t->t.worldView()==null).findFirst().orElseThrow();
    System.out.println((equipAsset?"asset":"no-asset")+" "+bean.itemId()+" variant="+normal.id()+" block="+(normal.displayBlock()!=null)+" icon="+normal.iconTexture()+" contexts="+normal.displayModels().keySet());
   }

   Path localOutput=output.resolveSibling(output.getFileName()+".fixture.cedata");
   Path ce=pack.data().resolve("craftengine");Files.createDirectories(ce);
   for(String name:List.of("model_displays","blocks"))if(!Files.exists(ce.resolve(name+".json")))Files.writeString(ce.resolve(name+".json"),"{}");
   pack.finish(localOutput,"fixture","not for deployment");
   try(var packed=new java.util.zip.ZipFile(localOutput.toFile());var in=new java.util.zip.ZipInputStream(packed.getInputStream(packed.getEntry("client.mcpack")))){
    int n=0;
    for(java.util.zip.ZipEntry k;(k=in.getNextEntry())!=null;){
      if(k.getName().contains("attachables")&&k.getName().contains("bedrock_wear")){n++; System.out.println(k.getName());}
      if(k.getName().contains("attachable")&&!k.getName().contains("bedrock_wear"))System.out.println("generated attachment rules: "+k.getName());
    }
    System.out.println((equipAsset?"asset":"no-asset")+" explicit attachable files="+n);
    return n>=tiers.length;
   }
  }
 }
 public static void main(String[] args)throws Exception{
  Path root=Path.of(args[2]);
  boolean old=test(Path.of(args[0]),Path.of(args[1]),root.resolve("ce-no-asset-fixture.zip"),false);
  boolean now=test(Path.of(args[0]),Path.of(args[1]),root.resolve("ce-equipped-asset-fixture.zip"),true);
  if(old||!now)throw new AssertionError("CE asset/no-asset visual branch");
  System.out.println("PASS official CE writer renders all six contextual attachables with approved sample inputs only");
 }
}
