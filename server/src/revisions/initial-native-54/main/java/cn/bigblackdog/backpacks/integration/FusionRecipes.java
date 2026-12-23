package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.minecraft.world.item.ItemStack;
import org.bukkit.*;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;

/** The original workbench takes the inputs; smithing explicitly commits both outputs to the player's real inventory. */
final class FusionRecipes implements Listener {
    private final Plugin plugin;private final BackpackEngine engine;private final ArmorFusion fusion;
    private final Set<NamespacedKey> keys=new HashSet<>();private final Set<UUID> scheduled=new HashSet<>();
    FusionRecipes(Plugin p,BackpackEngine e,ArmorFusion f){plugin=p;engine=e;fusion=f;}
    static boolean fusionKey(Recipe r,Plugin p){if(!(r instanceof Keyed k))return false;var key=k.getKey();
        for(var t:MenuRules.Tier.values())if(key.equals(new NamespacedKey(p,"fuse_"+t.name().toLowerCase(Locale.ROOT))))return true;return false;}
    static Material carrier(MenuRules.Tier t){return switch(t){case LEATHER->Material.LEATHER;case COPPER->Material.COPPER_INGOT;case IRON->Material.IRON_INGOT;case GOLD->Material.GOLD_INGOT;case DIAMOND->Material.DIAMOND;case NETHERITE->Material.NETHERITE_INGOT;};}
    static Material armorType(MenuRules.Tier t){return CraftItemStack.asBukkitCopy(new ItemStack(ArmorFusion.material(t))).getType();}
    void register(){register(Bukkit::addRecipe);}
    void register(java.util.function.Predicate<Recipe> add){for(var t:MenuRules.Tier.values()){
        var k=new NamespacedKey(plugin,"fuse_"+t.name().toLowerCase(Locale.ROOT));
        var recipe=new ShapelessRecipe(k,new org.bukkit.inventory.ItemStack(Material.PAPER));
        recipe.addIngredient(armorType(t));recipe.addIngredient(t==MenuRules.Tier.GOLD?new RecipeChoice.MaterialChoice(carrier(t),Material.LEATHER):new RecipeChoice.MaterialChoice(carrier(t)));
        if(!add.test(recipe))throw new IllegalStateException("fusion recipe "+k);keys.add(k);
    }}
    void close(){for(var k:keys)Bukkit.removeRecipe(k);keys.clear();scheduled.clear();}
    static ItemStack prepare(ArmorFusion fusion,BackpackEngine engine,UUID player,List<ItemStack> grid){
        if(grid.size()!=9||player==null)return ItemStack.EMPTY;ItemStack chest=null,bag=null;
        for(var item:grid){
            if(item.isEmpty())continue;if(item.getCount()!=1||ArmorFusion.isFused(item))return ItemStack.EMPTY;
            if(NmsMenuData.mightBeBackpack(item)){if(bag!=null)return ItemStack.EMPTY;bag=item;}
            else if(ArmorFusion.tier(item)!=null){if(chest!=null)return ItemStack.EMPTY;chest=item;}
            else return ItemStack.EMPTY;
        }
        if(chest==null||bag==null||engine==null||!engine.canDress(player))return ItemStack.EMPTY;
        try{engine.checkCraftRoot(bag,player);return fusion.combine(chest,bag);}
        catch(RuntimeException|LinkageError invalid){return ItemStack.EMPTY;}
    }
    private static boolean allowed(HumanEntity v){return v instanceof Player p&&p.isOnline()&&!p.isDead()&&p.getGameMode()!=GameMode.SPECTATOR&&p.hasPermission("dogbackpacks.integration.use");}
    private static boolean token(ItemStack s){return !s.isEmpty()&&ArmorFusion.isFused(s);}
    private ItemStack shown(CraftingInventory inv,InventoryView view){
        if(view.getType()!=InventoryType.WORKBENCH||!allowed(view.getPlayer()))return ItemStack.EMPTY;
        var result=prepare(fusion,engine,view.getPlayer().getUniqueId(),Arrays.stream(inv.getMatrix()).map(CraftItemStack::asNMSCopy).toList());
        if(result.isEmpty())return result;
        var id=NmsMenuData.read(fusion.bag(result)).instance();var p=(Player)view.getPlayer();
        if(hasId(nms(view.getCursor()),id))return ItemStack.EMPTY;
        for(int i=0;i<p.getInventory().getSize();i++)if(hasId(nms(p.getInventory().getItem(i)),id))return ItemStack.EMPTY;
        return result;
    }
    private boolean hasId(ItemStack item,UUID id){return BackpackEngine.sameBag(item,id)||(token(item)&&BackpackEngine.sameBag(fusion.bag(item),id));}
    @EventHandler(priority=EventPriority.HIGHEST) public void prepare(PrepareItemCraftEvent e){
        if(!fusionKey(e.getRecipe(),plugin))return;
        try{var result=shown(e.getInventory(),e.getView());var prior=nms(e.getInventory().getResult());
            boolean stock=ItemStack.matches(prior,new ItemStack(net.minecraft.world.item.Items.PAPER));
            e.getInventory().setResult(!result.isEmpty()&&(stock||ItemStack.matches(prior,result))?CraftItemStack.asBukkitCopy(result):null);}
        catch(RuntimeException|LinkageError invalid){e.getInventory().setResult(null);}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent e){
        if(!fusionKey(e.getRecipe(),plugin))return;
        try{var c=e.getClick();var expected=shown(e.getInventory(),e.getView());
            if(!e.getView().getCursor().isEmpty()||c!=ClickType.LEFT&&c!=ClickType.RIGHT&&c!=ClickType.SHIFT_LEFT&&c!=ClickType.SHIFT_RIGHT
                    ||expected.isEmpty()||!ItemStack.matches(expected,nms(e.getCurrentItem())))e.setCancelled(true);
        }catch(RuntimeException|LinkageError invalid){e.setCancelled(true);}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void crafter(CrafterCraftEvent e){if(fusionKey(e.getRecipe(),plugin))e.setCancelled(true);}
    private static ItemStack nms(org.bukkit.inventory.ItemStack item){return CraftItemStack.asNMSCopy(item);}
    static boolean splitOnly(SmithingInventory inv){return inv!=null&&nms(inv.getInputTemplate()).isEmpty()&&nms(inv.getInputMineral()).isEmpty()
            &&ArmorFusion.isFused(nms(inv.getInputEquipment()));}
    private static org.bukkit.inventory.ItemStack icon(Material m,String label){
        var item=new org.bukkit.inventory.ItemStack(m);var meta=item.getItemMeta();meta.displayName(Component.text(label));item.setItemMeta(meta);return item;
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void smithPreview(PrepareSmithingEvent e){
        var inv=e.getInventory();if(!splitOnly(inv))return;
        try{if(allowed(e.getView().getPlayer())){var parts=fusion.split(nms(inv.getInputEquipment()));engine.checkCraftRoot(parts.bag(),e.getView().getPlayer().getUniqueId());
            e.setResult(icon(Material.SHEARS,"拆分胸甲和背包（需两个空位）"));return;}}
        catch(RuntimeException|LinkageError ignored){}e.setResult(null);
    }
    private final class Station implements InventoryHolder{
        final org.bukkit.block.Block block;final UUID who;final int hand;final ItemStack expected;final Inventory inv;
        Station(org.bukkit.block.Block block,Player p,ItemStack item){this.block=block;who=p.getUniqueId();hand=p.getInventory().getHeldItemSlot();expected=item.copy();
            inv=Bukkit.createInventory(this,9,Component.text("锻造台：拆分胸甲和背包"));
            var parts=fusion.split(item);var header=NmsMenuData.projectionHeader(parts.bag());
            if(header==null)throw new IllegalArgumentException("unknown backpack model");
            // Present new illustrations, not signed items or storage-bearing roots.
            inv.setItem(2,icon(armorType(header.profile().tier()),"原胸甲（保留耐久和附魔）"));
            inv.setItem(4,icon(Material.SHEARS,"确认拆分（需一个空位）"));
            var preview=CraftItemStack.asBukkitCopy(NmsMenuData.previewModel(header.profile().tier(),header.tint()));
            var meta=preview.getItemMeta();meta.itemName(Component.text(header.profile().tier().label));
            meta.lore(List.of(Component.text("拆分后保留内容和颜色",net.kyori.adventure.text.format.NamedTextColor.GRAY)));
            preview.setItemMeta(meta);inv.setItem(6,preview);
        }
        public Inventory getInventory(){return inv;}
        boolean near(Player p){return p.getWorld()==block.getWorld()&&p.getLocation().distanceSquared(block.getLocation().add(.5,.5,.5))<=64
                &&block.getType()==Material.SMITHING_TABLE&&p.getInventory().getHeldItemSlot()==hand;}
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void station(PlayerInteractEvent e){
        if(e.getHand()!=EquipmentSlot.HAND||e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getClickedBlock()==null||e.getClickedBlock().getType()!=Material.SMITHING_TABLE
                ||e.useInteractedBlock()==Event.Result.DENY||e.useItemInHand()==Event.Result.DENY||!allowed(e.getPlayer()))return;
        var p=e.getPlayer();var item=nms(p.getInventory().getItemInMainHand());if(!ArmorFusion.isFused(item))return;
        try{engine.checkCraftRoot(fusion.bag(item),p.getUniqueId());}catch(RuntimeException|LinkageError invalid){return;}
        var block=e.getClickedBlock();e.setCancelled(true);var station=new Station(block,p,item);
        Bukkit.getScheduler().runTask(plugin,()->{if(allowed(p)&&station.near(p)&&ItemStack.matches(nms(p.getInventory().getItemInMainHand()),item)
                  &&p.getItemOnCursor().isEmpty()&&(p.getOpenInventory().getType()==InventoryType.CRAFTING||p.getOpenInventory().getType()==InventoryType.CREATIVE))p.openInventory(station.inv);});
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void splitClick(InventoryClickEvent e){
        var view=e.getView();var top=view.getTopInventory();var own=top.getHolder() instanceof Station holder?holder:null;
        var smith=top instanceof SmithingInventory s?s:null;
        if(own==null&&(smith==null||e.getRawSlot()!=3||!splitOnly(smith)))return;
        boolean refused=e.isCancelled();e.setCancelled(true);
        if(refused||!(e.getWhoClicked() instanceof Player p)||!allowed(p)||e.getClick()!=ClickType.LEFT&&e.getClick()!=ClickType.RIGHT
                ||e.getWhoClicked()!=view.getPlayer()||!p.getItemOnCursor().isEmpty())return;
        if(own!=null&&(own.inv!=top||!own.who.equals(p.getUniqueId())||e.getRawSlot()!=4||!own.near(p)))return;
        ItemStack expected=own!=null?own.expected:nms(smith.getInputEquipment());int src=own!=null?own.hand:36;
        if(!scheduled.add(p.getUniqueId()))return;
        Bukkit.getScheduler().runTask(plugin,()->{
            try{
                var port=new FusionSplit.Port(){
                    public boolean ready(){return allowed(p)&&p.getOpenInventory().getTopInventory()==top&&p.getItemOnCursor().isEmpty()
                        &&(own!=null?own.near(p):nms(smith.getInputTemplate()).isEmpty()&&nms(smith.getInputMineral()).isEmpty());}
                    public ItemStack get(int n){return n==36?nms(smith.getInputEquipment()):nms(p.getInventory().getItem(n));}
                    public void set(int n,ItemStack value){var b=value.isEmpty()?null:CraftItemStack.asBukkitCopy(value);
                        if(n==36)smith.setInputEquipment(b);else p.getInventory().setItem(n,b);}
                    public int extras(UUID id){int n=hasId(nms(p.getItemOnCursor()),id)?1:0;
                        for(int i=36;i<p.getInventory().getSize();i++)if(hasId(nms(p.getInventory().getItem(i)),id))n++;return n;}
                };
                var result=FusionSplit.run(engine,fusion,p.getUniqueId(),port,src,expected);
                if(result==FusionSplit.Result.OK){if(own!=null)p.closeInventory();else smith.setResult(null);
                    p.updateInventory();}
                else if(result==FusionSplit.Result.FULL)p.sendActionBar(Component.text(own!=null?"请先空出一格。":"请先空出两格。"));
            }finally{scheduled.remove(p.getUniqueId());}
        });
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Station)e.setCancelled(true);}
}
