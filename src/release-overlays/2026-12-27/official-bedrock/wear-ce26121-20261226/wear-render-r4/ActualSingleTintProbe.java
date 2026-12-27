package net.momirealms.craftengine.bedrock.geyser.item;
import java.util.*;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.*;
public class ActualSingleTintProbe {
    private static final int MAIN=0x2574af, TRIM=0xbd831a;
    static void assertThat(boolean b,String s) {if(!b)throw new AssertionError(s);System.out.println("PASS "+s);}
    public static void main(String[] argv) {
        var cmd=new CustomModelData(List.of(),List.of(),List.of(),List.of(MAIN,TRIM));
        var get=new GeyserItemTints.ComponentGetter(){
            @Override @SuppressWarnings("unchecked") public <T>T get(DataComponentType<T> type){
                return type==DataComponentTypes.CUSTOM_MODEL_DATA?(T)cmd:null;
            }
        };
        var base=ItemData.builder().definition(new SimpleItemDefinition("ce:dogbackpacks/bedrock_wear/netherite",7777,true)).count(1)
            .tag(NbtMap.builder().putString("fixture","unchanged").build()).build();
        var plain=GeyserItemTints.from(Map.of());
        assertThat(plain.render(get,base).getTag().equals(base.getTag()), "no exported GUI tint selector: Java payload never becomes a Bedrock color");
        assertThat(GeyserItemTints.color(get,0)==MAIN&&GeyserItemTints.color(get,1)==TRIM, "both existing Java RGB channels are readable by stock CE converter");
        var onlyMain=GeyserItemTints.from(Map.of("gui",0)).render(get,base);
        var onlyTrim=GeyserItemTints.from(Map.of("gui",1)).render(get,base);
        assertThat(onlyMain.getTag().getInt("customColor")==MAIN && onlyMain.getTag().size()==2, "GUI source 0 emits exactly one customColor");
        assertThat(onlyTrim.getTag().getInt("customColor")==TRIM && onlyTrim.getTag().size()==2, "GUI source 1 still emits one customColor, replacing source 0");
        assertThat(onlyTrim.getDefinition().equals(base.getDefinition())&&onlyTrim.getCount()==base.getCount(),"this converter alone does not mutate item count/id");
    }
}
