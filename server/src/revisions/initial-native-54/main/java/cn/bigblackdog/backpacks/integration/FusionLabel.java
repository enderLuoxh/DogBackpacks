package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Pure decoration on already accepted server items. Never an identity, routing token or bag source. */
final class FusionLabel {
    static final String AUX="dogbackpacks:fused_presentation_v1";
    static final String KIND="dogbackpacks_fusion_tooltip_v1";
    static boolean present(CompoundTag outer){
        var data=outer.getCompound(AUX).orElse(null);
        return data!=null&&data.getString("kind").orElse("").equals(KIND);
    }
    private static Component badge(MenuRules.Tier t){return Component.literal("已装配"+t.label)
            .withStyle(Style.EMPTY.withColor(ChatFormatting.GRAY).withItalic(false));}
    private static Component name(Component base){return Component.empty().append(base).append(Component.literal("（背包）"));}
    private static Component dense(Component first,Component mark){return Component.empty().append(mark).append(Component.literal(" · ")).append(first);}
    static void add(ItemStack out,CompoundTag outer,MenuRules.Tier tier){
        var annotation=new CompoundTag();annotation.putString("kind",KIND);
        var prev=outer.get(AUX);if(prev!=null)annotation.put("previous",prev.copy());
        var oldName=out.get(DataComponents.ITEM_NAME);
        if(!out.has(DataComponents.CUSTOM_NAME)){
            annotation.putBoolean("named",true);annotation.putBoolean("had_name",oldName!=null);
            out.set(DataComponents.ITEM_NAME,name(oldName!=null?oldName:Component.translatable(out.getItem().getDescriptionId())));
        }
        var lore=out.get(DataComponents.LORE);annotation.putBoolean("had_lore",lore!=null);
        var lines=lore==null?new ArrayList<Component>():new ArrayList<Component>(lore.lines());
        if(lines.size()<ItemLore.MAX_LINES)lines.add(0,badge(tier));
        else{annotation.putBoolean("dense",true);lines.set(0,dense(lines.get(0),badge(tier)));}
        out.set(DataComponents.LORE,new ItemLore(lines));outer.put(AUX,annotation);
    }
    static void remove(ItemStack out,CompoundTag outer,MenuRules.Tier tier){
        if(!present(outer))return;
        var annotation=outer.getCompound(AUX).orElseThrow();var current=out.get(DataComponents.ITEM_NAME);
        // Only remove the exact wrapper we drew. A later administrator rename is not undone.
        if(annotation.getBooleanOr("named",false)&&current!=null&&current.getSiblings().size()==2){
            var original=current.getSiblings().get(0);if(current.equals(name(original))){
                if(annotation.getBooleanOr("had_name",false))out.set(DataComponents.ITEM_NAME,original);else out.remove(DataComponents.ITEM_NAME);
            }
        }
        var lore=out.get(DataComponents.LORE);var mark=badge(tier);
        if(lore!=null&&!lore.lines().isEmpty()){
            var lines=new ArrayList<>(lore.lines());var first=lines.get(0);boolean edited=false;
            if(annotation.getBooleanOr("dense",false)){
                if(first.getSiblings().size()==3){var original=first.getSiblings().get(2);
                    if(first.equals(dense(original,mark))){lines.set(0,original);edited=true;}}
            }else if(first.equals(mark)){lines.remove(0);edited=true;}
            if(edited){if(lines.isEmpty()&&!annotation.getBooleanOr("had_lore",false))out.remove(DataComponents.LORE);
                else out.set(DataComponents.LORE,new ItemLore(lines));}
        }
        var previous=annotation.get("previous");outer.remove(AUX);if(previous!=null)outer.put(AUX,previous.copy());
    }
    private FusionLabel(){}
}
