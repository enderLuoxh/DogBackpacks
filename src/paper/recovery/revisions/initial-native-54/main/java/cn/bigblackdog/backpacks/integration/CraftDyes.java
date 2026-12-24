package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.world.item.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.DyedItemColor;
import org.bukkit.*;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.plugin.Plugin;

/** Only the native crafting result slot delivers items and consumes ingredients. */
final class CraftDyes {
    private CraftDyes(){}
    static ItemStack placeholder(){return new ItemStack(Items.LEATHER);}
    static void register(Plugin plugin,Predicate<Recipe> add,Set<NamespacedKey> keys){
        var bases=new RecipeChoice.MaterialChoice(Material.LEATHER,Material.COPPER_INGOT,Material.IRON_INGOT,
            Material.GOLD_INGOT,Material.DIAMOND,Material.NETHERITE_INGOT);
        var colors=new RecipeChoice.MaterialChoice(Arrays.stream(org.bukkit.DyeColor.values())
            .map(c->Material.valueOf(c.name()+"_DYE")).toList());
        for(int count=1;count<=8;count++){
            var key=new NamespacedKey(plugin,"backpack_dye_"+count);
            var recipe=new ShapelessRecipe(key,CraftItemStack.asBukkitCopy(placeholder()));
            recipe.setGroup("dogbackpacks_dye");
            recipe.addIngredient(bases);for(int i=0;i<count;i++)recipe.addIngredient(colors);
            if(!add.test(recipe))throw new IllegalStateException("Cannot register "+key);keys.add(key);
        }
    }
    static ItemStack prepare(BackpackEngine engine,UUID actor,List<ItemStack> grid){
        int width=grid.size()==9?3:grid.size()==4?2:0,index=-1;
        if(width==0)return ItemStack.EMPTY;
        for(int i=0;i<grid.size();i++)if(NmsMenuData.mightBeBackpack(grid.get(i))){
            if(index>=0)return ItemStack.EMPTY;index=i;
        }
        if(index<0)return ItemStack.EMPTY;
        ItemStack bag=grid.get(index);
        var left=new ArrayList<net.minecraft.world.item.DyeColor>();var right=new ArrayList<net.minecraft.world.item.DyeColor>();
        for(int i=0;i<grid.size();i++){
            var in=grid.get(i);if(i==index||in.isEmpty())continue;
            var dye=in.get(DataComponents.DYE);
            if(dye==null||in.getCount()>in.getMaxStackSize()||!(in.getItem() instanceof DyeItem) ||
                    !ItemStack.isSameItemSameComponents(in,new ItemStack(in.getItem())))return ItemStack.EMPTY;
            if(i%width<=index%width)left.add(dye);if(i%width>=index%width)right.add(dye);
        }
        if(left.isEmpty()&&right.isEmpty())return ItemStack.EMPTY;
        engine.checkCraftRoot(bag,actor);
        var header=NmsMenuData.projectionHeader(bag);var old=header.tint();
        int a=blend(old.main(),left),b=blend(old.trim(),right);
        if(a==old.main()&&b==old.trim())return ItemStack.EMPTY;
        var out=NmsMenuData.recolor(bag,new NmsMenuData.Tint(a,b));
        engine.checkCraftRoot(out,actor);return out;
    }
    private static int blend(int before,List<net.minecraft.world.item.DyeColor> dyes){
        return dyes.isEmpty()?before:DyedItemColor.applyDyes(before<0?null:new DyedItemColor(before),dyes).rgb()&0xffffff;
    }
    static ItemStack forViewer(BackpackEngine engine,HumanEntity actor,List<ItemStack> grid){
        if(actor==null||actor.getGameMode()==GameMode.SPECTATOR||!actor.hasPermission("dogbackpacks.integration.use"))return ItemStack.EMPTY;
        var out=prepare(engine,actor.getUniqueId(),grid);if(out.isEmpty())return out;
        var id=NmsMenuData.projectionHeader(out).instance();
        // The physical input is in the crafting matrix, not the player's real slots or carried cursor.
        var inventory=actor.getInventory();if(inventory==null)return ItemStack.EMPTY;
        for(var i:inventory.getContents())if(sameId(i,id))return ItemStack.EMPTY;
        return sameId(actor.getItemOnCursor(),id)?ItemStack.EMPTY:out;
    }
    private static boolean sameId(org.bukkit.inventory.ItemStack i,UUID id){
        if(i==null)return false;
        var raw=CraftItemStack.unwrap(i);return NmsMenuData.mightBeBackpack(raw)&&NmsMenuData.projectionHeader(raw).instance().equals(id);
    }
}
