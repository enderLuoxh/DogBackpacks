package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules.Tier;
import cn.bigblackdog.backpacks.menu.CapacityRecipes;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.bukkit.*;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.*;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;

/** Per-view results only. Paper handles consumption, re-prepare and destination space. */
final class BackpackRecipes implements Listener {
    enum Route {
        BASE(CapacityRecipes.BASE), COPPER(CapacityRecipes.COPPER), IRON(CapacityRecipes.IRON),
        IRON_FROM_COPPER(CapacityRecipes.IRON_FROM_COPPER), GOLD(CapacityRecipes.GOLD),
        DIAMOND(CapacityRecipes.DIAMOND), NETHERITE(CapacityRecipes.NETHERITE);
        final CapacityRecipes definition;
        final Tier from,to;
        final String[] rows;
        Route(CapacityRecipes definition){
            this.definition=definition;
            this.from=definition.from;this.to=definition.to;this.rows=definition.rows.toArray(String[]::new);
        }
        Item ingredient(char c){
            return switch(c){
                case 'S'->Items.STRING;
                case 'L'->Items.LEATHER;
                case 'C'->Items.CHEST;
                case 'T'->Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE;
                case 'B'->material(from);
                case 'X'->material(to);
                default->throw new IllegalArgumentException();
            };
        }
    }
    private static Item material(Tier tier){
        return switch(tier){
            case LEATHER->Items.LEATHER;
            case COPPER->Items.COPPER_INGOT;
            case IRON->Items.IRON_INGOT;
            case GOLD->Items.GOLD_INGOT;
            case DIAMOND->Items.DIAMOND;
            case NETHERITE->Items.NETHERITE_INGOT;
        };
    }
    private final Plugin plugin;
    private final BackpackEngine engine;
    private final Set<NamespacedKey> dyes=new HashSet<>();
    private final Map<NamespacedKey,Route> registered=new HashMap<>();
    BackpackRecipes(Plugin plugin,BackpackEngine engine){this.plugin=plugin;this.engine=engine;}
    private static Material type(Item item){return CraftItemStack.asBukkitCopy(new ItemStack(item)).getType();}
    private static RecipeChoice choice(Item item){return new RecipeChoice.MaterialChoice(type(item));}
    // Format 2 pre-tier-carrier backpacks were all leather. Material pre-routing lets the
    // same recipe reach prepare(); true tier, owner and complete stack data are checked there.
    private static RecipeChoice baseChoice(Route r){
        Material canonical=type(r.ingredient('B'));
        return r.from!=Tier.GOLD ? new RecipeChoice.MaterialChoice(canonical)
                : new RecipeChoice.MaterialChoice(canonical,Material.LEATHER);
    }
    void register(){ register(Bukkit::addRecipe); }
    void register(java.util.function.Predicate<Recipe> add){
        for(Route r:Route.values()){
            var key=new NamespacedKey(plugin,"backpack_"+r.name().toLowerCase(Locale.ROOT));
            var result=CraftItemStack.asBukkitCopy(new ItemStack(material(r.to)));
            Recipe recipe;
            if(r.definition.smithing()){
                recipe=new SmithingTransformRecipe(key,result,choice(r.ingredient('T')),
                        baseChoice(r),choice(r.ingredient('X')),false);
            }else{
                var shaped=new ShapedRecipe(key,result).shape(r.rows);
                String.join("",r.rows).chars().distinct().filter(c->c!=' ')
                        .forEach(c->{if(c=='B')shaped.setIngredient('B',baseChoice(r));
                            else shaped.setIngredient((char)c,type(r.ingredient((char)c)));});
                recipe=shaped;
            }
            if(!add.test(recipe))throw new IllegalStateException("Cannot register "+key);
            registered.put(key,r);
        }
        CraftDyes.register(plugin,add,dyes);
    }
    private boolean dyeRecipe(Recipe r){return r instanceof Keyed k && dyes.contains(k.getKey());}
    void close(){for(var k:dyes)Bukkit.removeRecipe(k);dyes.clear();for(var k:registered.keySet())Bukkit.removeRecipe(k);registered.clear();}
    private Route route(Recipe recipe){return recipe instanceof Keyed k?registered.get(k.getKey()):null;}

    static ItemStack prepare(BackpackEngine engine,Route route,UUID owner,List<ItemStack> grid,UUID preview){
        if(route==null||owner==null||grid.size()!=3*route.rows.length)return ItemStack.EMPTY;
        ItemStack root=null;
        for(int i=0;i<grid.size();i++){
            ItemStack in=grid.get(i);
            char c=route.rows[i/3].charAt(i%3);
            if(c==' '){if(!in.isEmpty())return ItemStack.EMPTY;continue;}
            if(in.isEmpty()||in.getCount()>in.getMaxStackSize())return ItemStack.EMPTY;
            if(c=='B'){
                if(in.getCount()!=1||!NmsMenuData.mightBeBackpack(in))return ItemStack.EMPTY;
                var bag=NmsMenuData.read(in);
                if(bag.profile().tier()!=route.from)return ItemStack.EMPTY;
                engine.checkCraftRoot(in,owner);
                root=in;
            }else if(!ItemStack.isSameItemSameComponents(in,new ItemStack(route.ingredient(c))))return ItemStack.EMPTY;
        }
        var out=root==null?NmsMenuData.create(route.to,owner,preview):NmsMenuData.promote(root,route.to);
        engine.checkCraftRoot(out,owner);
        return out;
    }
    private static List<ItemStack> inputs(org.bukkit.inventory.ItemStack... in){
        return Arrays.stream(in).map(CraftItemStack::asNMSCopy).toList();
    }
    private static List<ItemStack> smith(SmithingInventory inv){
        return inputs(inv.getInputTemplate(),inv.getInputEquipment(),inv.getInputMineral());
    }
    private static boolean marked(List<ItemStack> grid){return grid.stream().anyMatch(NmsMenuData::mightBeBackpack);}
    private ItemStack result(HumanEntity who,Route r,List<ItemStack> grid,UUID id){
        if(!who.hasPermission("dogbackpacks.integration.use")||who.getGameMode()==GameMode.SPECTATOR)return ItemStack.EMPTY;
        return prepare(engine,r,who.getUniqueId(),grid,id);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void preview(PrepareItemCraftEvent e){
        var inv=e.getInventory();
        if(FusionRecipes.fusionKey(e.getRecipe(),plugin))return;
        var r=route(e.getRecipe());
        try{
            var grid=inputs(inv.getMatrix());
            if(dyeRecipe(e.getRecipe())){
                var shown=CraftItemStack.asNMSCopy(inv.getResult());
                var expected=CraftDyes.forViewer(engine,e.getView().getPlayer(),grid);
                boolean valid=!expected.isEmpty() && (ItemStack.matches(shown,CraftDyes.placeholder())||ItemStack.matches(shown,expected));
                inv.setResult(valid?CraftItemStack.asBukkitCopy(expected):null);return;
            }
            if(r==null&&!marked(grid))return;
            inv.setResult(CraftItemStack.asBukkitCopy(result(e.getView().getPlayer(),r,grid,UUID.randomUUID())));
        }catch(RuntimeException|LinkageError invalid){inv.setResult(null);}
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void previewSmith(PrepareSmithingEvent e){
        var inv=e.getInventory();
        if(FusionRecipes.splitOnly(inv))return;
        try{
            var grid=smith(inv);
            var r=route(inv.getRecipe());
            if(r==null&&!marked(grid))return;
            e.setResult(CraftItemStack.asBukkitCopy(result(e.getView().getPlayer(),r,grid,UUID.randomUUID())));
        }catch(RuntimeException|LinkageError invalid){e.setResult(null);}
    }
    private void validate(InventoryClickEvent e,Route r,List<ItemStack> grid){
        var shown=CraftItemStack.asNMSCopy(e.getCurrentItem());
        if(r==null&&!marked(grid)&&!NmsMenuData.mightBeBackpack(shown))return;
        if(r!=null&&NmsMenuData.mightBeBackpack(shown)){
            var expected=result(e.getWhoClicked(),r,grid,NmsMenuData.read(shown).instance());
            if(!expected.isEmpty()&&ItemStack.matches(expected,shown))return;
        }
        e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void take(CraftItemEvent e){
        if(FusionRecipes.fusionKey(e.getRecipe(),plugin))return;
        try{var grid=inputs(e.getInventory().getMatrix());
            if(dyeRecipe(e.getRecipe())){
                var want=CraftDyes.forViewer(engine,e.getWhoClicked(),grid);
                if(want.isEmpty()||!ItemStack.matches(want,CraftItemStack.asNMSCopy(e.getCurrentItem())))e.setCancelled(true);
                return;
            }validate(e,route(e.getRecipe()),grid);}
        catch(RuntimeException|LinkageError invalid){e.setCancelled(true);}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void takeSmith(SmithItemEvent e){
        if(FusionRecipes.splitOnly(e.getInventory()))return;
        try{validate(e,route(e.getInventory().getRecipe()),smith(e.getInventory()));}
        catch(RuntimeException|LinkageError invalid){e.setCancelled(true);}
    }
    @EventHandler(ignoreCancelled=true)
    public void automated(CrafterCraftEvent e){
        if(route(e.getRecipe())!=null||dyeRecipe(e.getRecipe()))e.setCancelled(true);
    }
}
