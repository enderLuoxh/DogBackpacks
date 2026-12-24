package cn.bigblackdog.backpacks.integration;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.Plugin;

/** Standard workbench only: Paper alone consumes inputs and delivers the result.
 * Never turn protection on, move a drop, or grant permissions from a crafting event. */
final class CarriedModuleRecipes implements Listener {
    enum Route { BASE("upgrade_base","SIS","ILI","SIS"), PICKUP("pickup_upgrade"," P ","SBS","RRR");
        final String id; final String[] rows;
        Route(String id,String... rows){this.id=id;this.rows=rows;}
    }
    static final String BASE_MARK="dogbackpacks_blank_upgrade_v1";
    private final Plugin plugin;
    private final Predicate<Player> allowed;
    private final Map<NamespacedKey,Route> registered=new LinkedHashMap<>();
    CarriedModuleRecipes(Plugin plugin,Predicate<Player> allowed){this.plugin=plugin;this.allowed=allowed;}
    static ItemStack blank(){
        ItemStack item=new ItemStack(Items.DISC_FRAGMENT_5);
        CompoundTag tag=new CompoundTag();tag.putInt(BASE_MARK,1);
        item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        item.set(DataComponents.CUSTOM_NAME,Component.literal("空白升级").withStyle(Style.EMPTY.withItalic(false)));
        return item;
    }
    static ItemStack output(Route r){return r==Route.BASE?blank():CarriedModules.token(CarriedModules.Kind.PICKUP);}
    static ItemStack ingredient(char c){
        return switch(c){case 'S'->new ItemStack(Items.STRING);case 'I'->new ItemStack(Items.IRON_INGOT);
            case 'L'->new ItemStack(Items.LEATHER);case 'P'->new ItemStack(Items.STICKY_PISTON);
            case 'R'->new ItemStack(Items.REDSTONE);case 'B'->blank();case ' '->ItemStack.EMPTY;
            default -> throw new IllegalArgumentException("unknown ingredient");};
    }
    static boolean matches(Route r, org.bukkit.inventory.ItemStack[] grid){
        if(r==null||grid==null||grid.length!=9)return false;
        for(int i=0;i<9;i++){
            ItemStack real=CraftItemStack.asNMSCopy(grid[i]),want=ingredient(r.rows[i/3].charAt(i%3));
            if(want.isEmpty()){if(!real.isEmpty())return false;continue;}
            if(real.isEmpty()||real.getCount()>real.getMaxStackSize()||!ItemStack.isSameItemSameComponents(real,want))return false;
        }
        return true;
    }
    private static boolean hasReservedPart(org.bukkit.inventory.ItemStack[] grid){
        if(grid!=null)for(var i:grid){
            if(i==null)continue;
            // Only inspect the marker; never mutate or deep-copy an unrelated native stack.
            CustomData tag=CraftItemStack.unwrap(i).get(DataComponents.CUSTOM_DATA);
            if(tag!=null&&(tag.contains(BASE_MARK)||tag.contains(CarriedModules.TOKEN)))return true;
        }
        return false;
    }
    boolean showGuide(Player viewer,Predicate<NamespacedKey> recipeExists){
        try{
            if(registered.size()!=Route.values().length)return false;
            return registered.keySet().stream().allMatch(recipeExists)&&permitted(viewer);
        }catch(RuntimeException|LinkageError unavailable){return false;}
    }
    void register(Predicate<Recipe> add){
        for(var r:Route.values()){
            var key=new NamespacedKey(plugin,r.id);var recipe=new ShapedRecipe(key,CraftItemStack.asBukkitCopy(output(r))).shape(r.rows);
            String.join("",r.rows).chars().distinct().filter(c->c!=' ').forEach(c->
                recipe.setIngredient((char)c,new RecipeChoice.ExactChoice(CraftItemStack.asBukkitCopy(ingredient((char)c)))));
            if(!add.test(recipe))throw new IllegalStateException("Cannot register "+key);
            registered.put(key,r);
        }
    }
    void close(){for(var key:registered.keySet())Bukkit.removeRecipe(key);registered.clear();}
    private Route route(Recipe recipe){return recipe instanceof Keyed k?registered.get(k.getKey()):null;}
    private boolean permitted(org.bukkit.entity.HumanEntity viewer){
        try{return viewer instanceof Player p&&allowed.test(p);}catch(RuntimeException|LinkageError unknown){return false;}
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void preview(PrepareItemCraftEvent event){
        var inv=event.getInventory();var r=route(event.getRecipe());
        if(r==null){if(hasReservedPart(inv.getMatrix()))inv.setResult(null);return;}
        // Never restore a result previously hidden by another plugin.
        try {if(!matches(r,inv.getMatrix())
                ||!ItemStack.matches(CraftItemStack.asNMSCopy(inv.getResult()),output(r))||!permitted(event.getView().getPlayer()))inv.setResult(null);}
        catch(RuntimeException|LinkageError unknown){inv.setResult(null);}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void take(CraftItemEvent event){
        var inv=event.getInventory();var r=route(event.getRecipe());
        if(r==null){if(hasReservedPart(inv.getMatrix()))event.setCancelled(true);return;}
        try{if(!matches(r,inv.getMatrix())
                ||!ItemStack.matches(CraftItemStack.asNMSCopy(event.getCurrentItem()),output(r))||!permitted(event.getWhoClicked()))event.setCancelled(true);}
        catch(RuntimeException|LinkageError unknown){event.setCancelled(true);}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void automated(CrafterCraftEvent event){
        if(route(event.getRecipe())!=null){event.setCancelled(true);return;}
        if(event.getBlock().getState(false) instanceof org.bukkit.block.Crafter c && hasReservedPart(c.getInventory().getContents()))event.setCancelled(true);
    }
}
