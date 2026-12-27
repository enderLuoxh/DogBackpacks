package cn.bigblackdog.backpacks.integration;
import java.nio.file.*;
import java.util.*;
import cn.bigblackdog.backpacks.menu.*;
class Gate172 {
 public static void main(String[] a)throws Exception{
  System.setProperty("dogbackpacks.offline.journal",a[0]);
  var nbt=OldImages.bootstrap();
  var imported=nbt.decodeInventory(Files.readAllBytes(Path.of(a[1])),1048576).stream().filter(i->!i.isEmpty()).findFirst().orElseThrow();
  if(FirstUseReferences.read(nbt,imported).state()!=FirstUseReferences.State.CURRENT)throw new AssertionError("import lost");
  var owner=NmsMenuData.read(imported).owner();
  var rt=Class.forName("cn.bigblackdog.backpacks.integration.BackpackRecipes$Route");
  var base=rt.getEnumConstants()[0];if(!base.toString().equals("BASE"))throw new AssertionError("recipe route");
  var fl=rt.getDeclaredField("rows");fl.setAccessible(true);
  var ing=rt.getDeclaredMethod("ingredient",char.class);ing.setAccessible(true);
  var matrix=new ArrayList<net.minecraft.world.item.ItemStack>();
  for(String row:(String[])fl.get(base))for(char ch:row.toCharArray())
   matrix.add(ch==' '?net.minecraft.world.item.ItemStack.EMPTY:new net.minecraft.world.item.ItemStack((net.minecraft.world.item.Item)ing.invoke(base,ch)));
  var prepare=BackpackRecipes.class.getDeclaredMethod("prepare",BackpackEngine.class,rt,UUID.class,List.class,UUID.class);
  prepare.setAccessible(true);
  var preview=(net.minecraft.world.item.ItemStack)prepare.invoke(null,new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false),base,owner,matrix,UUID.randomUUID());
  if(preview.isEmpty())throw new AssertionError("real recipe preview missing");
  if(FirstUseReferences.read(nbt,preview).usable()||count()!=1)throw new AssertionError("preview registered");
  try{FirstUseReferences.bindForMutation(nbt,preview);throw new AssertionError("unknown adopted by bind");}catch(IllegalStateException expected){}
  try{MenuJournal.begin(nbt,preview,preview);throw new AssertionError("unknown adopted by journal");}catch(IllegalStateException expected){}
  if(count()!=1)throw new AssertionError("refusals wrote rows");
  var issued=MigrationIssue172.issueAdmin(nbt,MenuRules.Tier.LEATHER,owner);
  if(FirstUseReferences.read(nbt,issued).state()!=FirstUseReferences.State.CURRENT||count()!=2)throw new AssertionError("issuer did not precommit");
  FirstUseReferences.bindForMutation(nbt,issued);
  if(!MenuJournal.begin(nbt,issued,issued).finish(true))throw new AssertionError("normal use blocked");
  System.out.println("GATE172_EXACT_IMPORTED_UNKNOWN_PREVIEW_ADMIN_PASS");
 }
 static int count()throws Exception {try(var c=FirstUseReferences.existing();var s=c.createStatement();var rs=s.executeQuery("SELECT count(*) FROM roots")){rs.next();return rs.getInt(1);}}
}
