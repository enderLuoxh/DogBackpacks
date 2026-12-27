package cn.bigblackdog.backpacks.view;
import java.util.Set;
public final class SelfBackpackView {
 private static final Set<String> BACKPACKS=Set.of("backpack/leather","backpack/copper","backpack/iron","backpack/gold","backpack/diamond","backpack/netherite");
 public static boolean hide(boolean firstPerson,boolean selfCamera,boolean ownMount,String namespace,String path){
    return firstPerson&&selfCamera&&ownMount&&"dogbackpacks".equals(namespace)&&path!=null&&BACKPACKS.contains(path);
 }
}
