package cn.bigblackdog.backpacks.menu;

import java.util.Arrays;
import java.util.List;
import cn.bigblackdog.backpacks.menu.MenuRules.Tier;

/** Original Sophisticated Backpacks 1.21.x capacity recipes (vanilla ingredients only). */
public enum CapacityRecipes {
    BASE(null,Tier.LEATHER,"SLS","SCS","LLL"),
    COPPER(Tier.LEATHER,Tier.COPPER,"XXX","XBX","XXX"),
    IRON(Tier.LEATHER,Tier.IRON,"XXX","XBX","XXX"),
    IRON_FROM_COPPER(Tier.COPPER,Tier.IRON," X ","XBX"," X "),
    GOLD(Tier.IRON,Tier.GOLD,"XXX","XBX","XXX"),
    DIAMOND(Tier.GOLD,Tier.DIAMOND,"XXX","XBX","XXX"),
    NETHERITE(Tier.DIAMOND,Tier.NETHERITE,"TBX");

    public final Tier from,to;
    public final List<String> rows;
    CapacityRecipes(Tier from,Tier to,String... rows){this.from=from;this.to=to;this.rows=List.of(rows);}
    public boolean smithing(){return this==NETHERITE;}
    public static List<CapacityRecipes> from(Tier tier){return Arrays.stream(values()).filter(r->r.from==tier).toList();}
    public int materialCount(){ return (int)rows.stream().flatMapToInt(String::chars).filter(c->c=='X').count(); }
    public String material(){
        return switch(to){
            case LEATHER->"皮革";case COPPER->"铜锭";case IRON->"铁锭";case GOLD->"金锭";
            case DIAMOND->"钻石";case NETHERITE->"下界合金锭";
        };
    }
    public static String bagName(Tier tier){return tier.label.endsWith("背包")?tier.label:tier.label+"背包";}
    public String cost(){return smithing()?"1 张下界合金升级模板 + 1 个下界合金锭":materialCount()+" 个"+material();}
    public String instruction(){
        if(smithing()) return "锻造台从左到右：下界合金升级模板、自己的"+bagName(from)+"、下界合金锭。";
        String around=materialCount()==4?"摆在上、下、左、右四格，四个角留空。":"围满外圈八格。";
        return "工作台升级为"+bagName(to)+"：中间放自己的"+bagName(from)+"，"+materialCount()+" 个"+material()+around;
    }
}

