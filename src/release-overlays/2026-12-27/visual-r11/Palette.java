import net.minecraft.world.item.DyeColor;import net.minecraft.world.item.component.DyedItemColor;import java.util.*;
class Palette{public static void main(String[] args){for(var color:DyeColor.values())System.out.println(color.name()+" "+(DyedItemColor.applyDyes((DyedItemColor)null,List.of(color)).rgb()&0xffffff));}}
