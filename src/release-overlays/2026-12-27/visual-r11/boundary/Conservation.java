package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import org.bukkit.craftbukkit.CraftRegistry;
class Conservation {
 static void check(boolean ok,String where){if(!ok)throw new AssertionError(where);}
 static final UUID player=new UUID(0,123);
 static BackpackEngine engine;static ArmorFusion fusion;static BackpackNbt nbt;static Path dir;
 static final class Slots implements BackpackEngine.Storage{
    ItemStack[] a=new ItemStack[41];int writes;boolean fail;ItemStack hand=ItemStack.EMPTY;
    Slots(){Arrays.fill(a,ItemStack.EMPTY);}
    public int heldSlot(){return 0;}
    public ItemStack get(int i){return a[i].copy();}
    public void set(int i,ItemStack v){if(fail){fail=false;throw new IllegalStateException("injected");}writes++;a[i]=v.copy();}
    public ItemStack cursor(){return hand.copy();}
    public void cursor(ItemStack x){writes++;hand=x.copy();}
    int count(){return Arrays.stream(a).filter(x->x.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum()+(hand.is(Items.APPLE)?hand.getCount():0);}
 }
 static MenuRules.Request req(boolean top,int n){return new MenuRules.Request(top?MenuRules.Action.TAKE:MenuRules.Action.DEPOSIT,n,false,MenuRules.Filter.ALL,"");}
 static ItemStack bag(ItemStack item){return ArmorFusion.isFused(item)?fusion.bag(item):item;}
 static ArmorBagStorage openStorage(Slots raw){return new ArmorBagStorage(raw,fusion,()->41,0,0,ArmorFusion.isFused(raw.a[0]));}
 static BackpackEngine.Session open(ArmorBagStorage st){
    var o=engine.open(player,st);check(o.ok(),"open "+o.refusal());return o.session();
 }
 static void save(String file,ItemStack item)throws Exception{
    Files.write(dir.resolve(file),MenuJournal.encode(nbt,item),StandardOpenOption.CREATE_NEW);
 }
 static ItemStack load(String file)throws Exception{return nbt.decodeInventory(Files.readAllBytes(dir.resolve(file)),1048576).get(0);}
 static void deny(ItemStack x,String reason,boolean shift)throws Exception{
    Slots raw=new Slots();raw.a[0]=x.copy();var st=openStorage(raw);var s=open(st);
    var seen=engine.snapshot(s,st).bag().get(3);check(seen.getCount()==11,"preview");
    var r=shift?engine.submit(s,st,s.revision(),req(true,3)):engine.cursor(s,st,s.revision(),req(true,3),false,seen,ItemStack.EMPTY);
    check(!r.ok()&&reason.equals(r.detail())&&raw.writes==0&&raw.count()==0&&ItemStack.matches(x,raw.a[0]),"blocked safely "+r.refusal()+" "+r.detail());
    var message=BackpackService.class.getDeclaredMethod("explainFailure",BackpackEngine.Result.class);message.setAccessible(true);
    check(reason.equals(message.invoke(null,r)),"visible reason");
    engine.close(s);
 }
 static void run(String mode,boolean fused,boolean shift)throws Exception{
    String k=(fused?"fused":"plain")+(shift?"-shift":"-left");
    var raw=new Slots();
    if(mode.equals("prepare")){
      var clean=NmsMenuData.create(MenuRules.Tier.GOLD,player,UUID.randomUUID());
      raw.a[0]=fused?fusion.combine(new ItemStack(Items.GOLDEN_CHESTPLATE),clean):clean;
      var st=openStorage(raw);var s=open(st);raw.hand=new ItemStack(Items.APPLE,11);
      raw.fail=true;
      var fail=engine.cursor(s,st,s.revision(),req(true,3),false,ItemStack.EMPTY,raw.hand.copy());
      check(!fail.ok()&&fail.refusal()==BackpackEngine.Refusal.WRITE_FAILED&&raw.count()==11,"injected rollback "+fail.refusal());
      var fill=engine.cursor(s,st,s.revision(),req(true,3),false,ItemStack.EMPTY,raw.hand.copy());
      check(fill.ok()&&raw.count()==0,"deposit "+fill.refusal()+" "+fill.detail());engine.close(s);
      var original=raw.a[0].copy();raw.a[8]=original.copy();
      /* R11 stand test is separately run through the real stand listener in StandChecks. */save(k+"-copy",original);
      st=openStorage(raw);s=open(st);var seen=engine.snapshot(s,st).bag().get(3);check(seen.getCount()==11,"reopen 11");
      var take=shift?engine.submit(s,st,s.revision(),req(true,3)):engine.cursor(s,st,s.revision(),req(true,3),false,seen,ItemStack.EMPTY);
      check(take.ok()&&raw.count()==11&&ItemStack.matches(raw.a[8],original),"first take "+take.refusal());
      engine.close(s);save(k+"-live",raw.a[0]);
      Files.write(dir.resolve(k+"-paid"),nbt.encodeInventory(Arrays.asList(raw.a).subList(0,36),1048576),StandardOpenOption.CREATE_NEW);
      if(!shift)save(k+"-cursor",raw.hand);
      deny(raw.a[8],MenuJournal.CONFLICT,!shift);
      deny(fused?bag(original):fusion.combine(new ItemStack(Items.GOLDEN_CHESTPLATE),original),MenuJournal.CONFLICT,shift);
      System.out.println("PASS "+k+" rollback, reopen 11, paid once, second/cross-carrier blocked, copy preserved");
    }else{
      ItemStack old=load(k+"-copy");
      deny(old,MenuJournal.CONFLICT,shift);deny(old,MenuJournal.CONFLICT,!shift);
      var paid=nbt.decodeInventory(Files.readAllBytes(dir.resolve(k+"-paid")),1048576);
      for(int i=0;i<36;i++)raw.a[i]=paid.get(i);
      if(!shift)raw.hand=load(k+"-cursor");
      check(ItemStack.matches(raw.a[0],load(k+"-live"))&&raw.count()==11,"saved payout");
      var st=openStorage(raw);var s=open(st);check(engine.snapshot(s,st).bag().get(3).isEmpty(),"empty after restart");
      int src=0;while(shift&&src<36&&!raw.a[src].is(Items.APPLE))src++;
      var put=shift?engine.submit(s,st,s.revision(),req(false,src)):engine.cursor(s,st,s.revision(),req(true,3),false,ItemStack.EMPTY,raw.hand.copy());
      check(put.ok()&&raw.count()==0,"redeposit "+put.refusal()+" "+put.detail());engine.close(s);
      st=openStorage(raw);s=open(st);
      check(engine.snapshot(s,st).bag().stream().filter(x->x.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum()==11,"restored total");
      engine.close(s);deny(old,MenuJournal.CONFLICT,shift);
      String prior=System.getProperty("dogbackpacks.offline.journal");var empty=Files.createDirectory(dir.resolve(k+"-unknown"));
      System.setProperty("dogbackpacks.offline.journal",empty.toString());var migrated=new Slots();migrated.a[0]=old.copy();var fresh=openStorage(migrated);var session=open(fresh);var amount=engine.snapshot(session,fresh).bag().get(3);var first=shift?engine.submit(session,fresh,session.revision(),req(true,3)):engine.cursor(session,fresh,session.revision(),req(true,3),false,amount,ItemStack.EMPTY);check(first.ok()&&migrated.count()==11,"first-use isolated journal");engine.close(session);deny(old,MenuJournal.CONFLICT,shift);System.setProperty("dogbackpacks.offline.journal",prior);
      System.out.println("PASS "+k+" restart, stale payout 0, retained 11, redeposit 11, isolated first use paid once, stale copy unpaid");
    }
 }
 static void appearance()throws Exception{
    var a=new TrimPaper150Checks.Actor(nbt,engine);
    var root=TrimPaper150Checks.bag();FirstUseReferences.bindForMutation(nbt,root);
    a.load(root,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY);
    a.click(org.bukkit.event.block.Action.RIGHT_CLICK_AIR,org.bukkit.inventory.EquipmentSlot.HAND,root,false);
    while(!a.nextTick.isEmpty())a.nextTick.removeFirst().run(); check(a.open(),"main menu");
    var top=a.current.getTopInventory();
    int found=0;
    for(int i=0;i<top.getSize();i++){
       var item=top.getItem(i);if(item==null||item.isEmpty())continue;
       var raw=org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(item);
       var name=raw.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
       if(name==null)name=raw.get(net.minecraft.core.component.DataComponents.ITEM_NAME);
       if(name==null)continue;
       check(!name.getString().contains("随身工作台"),"portable entry");
       if(name.getString().equals("背包设置")){
         var lore=raw.get(net.minecraft.core.component.DataComponents.LORE);
         int rows=lore==null?0:lore.lines().size();
         System.out.println("settings material="+item.getType()+" lore lines="+rows+" slot="+i);
         check(item.getType()==org.bukkit.Material.PAPER&&rows==0,"settings");
         found++;
       }
    }
    check(found==1,"one settings icon");
    System.out.println("PASS main menu actor right click, exactly one PAPER settings name, no lore, no portable workbench icon");
 }
 static void controller()throws Exception{
    var a=new TrimPaper150Checks.Actor(nbt,engine);
    var root=TrimPaper150Checks.bag();FirstUseReferences.bindForMutation(nbt,root);
    a.load(root,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY);
    Slots rawStorage=new Slots();rawStorage.a[0]=root;
    var storage=openStorage(rawStorage);ArmorRefHooks.enable(storage,nbt);
    var opened=engine.open(TrimPaper150Checks.OWNER,storage);
    check(opened.ok(),"engine.open "+opened.refusal());
    var ctl=new PaperMenuController(a.player,a.plugin,new PaperMenuController.Backend(){
     public MenuRules.Snapshot<ItemStack> read(){return engine.snapshot(opened.session(),storage);}
     public PaperMenuController.Outcome submit(long v,MenuRules.Request q){throw new AssertionError("unexpected submit");}
     public PaperMenuController.Outcome cursor(long v,MenuRules.Request q,boolean f,ItemStack t,ItemStack h){throw new AssertionError("unexpected cursor");}
    },new MenuRules<>(NmsMenuData.items(i->false,(i,t)->false,i->true)));
    a.player.openInventory(ctl.inventory());
    var top=a.current.getTopInventory();
    int found=0;
    for(int i=0;i<top.getSize();i++){
       var item=top.getItem(i);if(item==null||item.isEmpty())continue;
       var raw=org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(item);
       var name=raw.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
       if(name==null)name=raw.get(net.minecraft.core.component.DataComponents.ITEM_NAME);
       if(name==null)continue;
       check(!name.getString().contains("随身工作台"),"portable entry");
       if(name.getString().equals("背包设置")){
         var lore=raw.get(net.minecraft.core.component.DataComponents.LORE);
         int rows=lore==null?0:lore.lines().size();
         System.out.println("settings material="+item.getType()+" lore lines="+rows+" slot="+i);
         check(item.getType()==org.bukkit.Material.PAPER&&rows==0,"settings");
         found++;
       }
    }
    check(found==1,"one settings icon");
    ctl.click(new org.bukkit.event.inventory.InventoryClickEvent(a.current,org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER,53,org.bukkit.event.inventory.ClickType.LEFT,org.bukkit.event.inventory.InventoryAction.PICKUP_ALL));
    check(a.nextTick.size()==1,"settings dispatch");a.nextTick.removeFirst().run();
    var removed=a.current.getTopInventory().getItem(24);check(removed==null||removed.isEmpty(),"no portable workbench");
    System.out.println("PASS engine.open + real controller settings click, exactly one PAPER settings name, no lore, no portable workbench icon");
    engine.close(opened.session());
 }
 static void pending(String mode)throws Exception{
    if(mode.equals("prepare")){
      var clean=NmsMenuData.create(MenuRules.Tier.GOLD,player,UUID.randomUUID());
      var a=new ArrayList<>(NmsMenuData.read(clean).slots());a.set(3,new ItemStack(Items.APPLE,11));
      var full=NmsMenuData.reencode(clean,1,a);
      check(MenuJournal.begin(nbt,clean,full).finish(true),"seed");
      MenuJournal.begin(nbt,full,NmsMenuData.reencode(full,2,NmsMenuData.read(clean).slots()));
      save("pending",full);
    }
    deny(load("pending"),MenuJournal.PENDING,true);
    System.out.println("PASS interrupted transfer, original image intact, payout 0 "+mode);
 }
 static void baseline(boolean fused)throws Exception{
    var clean=NmsMenuData.create(MenuRules.Tier.GOLD,player,UUID.randomUUID());
    var slots=new ArrayList<>(NmsMenuData.read(clean).slots());slots.set(3,new ItemStack(Items.APPLE,11));
    var full=NmsMenuData.reencode(clean,1,slots);
    var x=fused?fusion.combine(new ItemStack(Items.GOLDEN_CHESTPLATE),full):full;
    int total=0;
    for(int k=0;k<2;k++){
      var raw=new Slots();raw.a[0]=x.copy();var st=openStorage(raw);var s=open(st);
      check(engine.submit(s,st,s.revision(),req(true,3)).ok(),"baseline extraction");
      total+=raw.count();engine.close(s);
    }
    check(total==22,"baseline total");
    System.out.println("REPRO r12 fused="+fused+" two independent copies of 11, total payout="+total);
 }
 public static void main(String[] args)throws Exception{
  SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var regs=VanillaRegistries.createWorldLookup();
  BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(regs).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
  CraftRegistry.setMinecraftRegistry(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
  dir=Path.of(args[1]);System.setProperty("dogbackpacks.offline.journal",dir.toString());
  nbt=new BackpackNbt(RegistryOps.create(NbtOps.INSTANCE,regs));fusion=new ArmorFusion(nbt,new byte[32]);
  engine=new BackpackEngine(nbt,BackpackEngine.Limits.CONSERVATIVE,x->false,()->true,(x,y)->false);
  if(args[0].equals("baseline")){baseline(false);baseline(true);return;}
  if(args[0].equals("appearance")){appearance();return;}
  if(args[0].equals("controller")){controller();return;} pending(args[0]);
  for(boolean f:new boolean[]{false,true})for(boolean sh:new boolean[]{false,true})run(args[0],f,sh);
 }
}
