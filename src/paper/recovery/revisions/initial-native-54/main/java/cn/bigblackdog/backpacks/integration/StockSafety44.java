package cn.bigblackdog.backpacks.integration;
import java.util.*;
import org.bukkit.GameMode;

/** Positional same-tick authority. No scheduler or payout lives here. */
final class StockSafety44 {
 enum BreakDecision { VANILLA, KEEP, RESERVE_EMPTY }
 static boolean protectPick(boolean marked, GameMode mode){return marked && mode==GameMode.CREATIVE;}
 static BreakDecision breakPolicy(boolean marked,boolean dropAllowed,boolean gameRule,boolean validTemplate,
                                  boolean creative,boolean empty){
   if(!marked)return BreakDecision.VANILLA;
   if(!dropAllowed||!gameRule||!validTemplate)return BreakDecision.KEEP;
   if(!creative||!empty)return BreakDecision.VANILLA;
   return BreakDecision.RESERVE_EMPTY;
 }
 record Key(UUID world,int x,int y,int z,UUID player) {
   Key { Objects.requireNonNull(world); Objects.requireNonNull(player); }
 }
 private record Pending(int tick,byte[] marker) {}
 private final Map<Key,Pending> pending=new HashMap<>();
 boolean reserve(Key key,int tick,byte[] marker){
   pending.values().removeIf(entry->entry.tick()!=tick);
   if(marker==null||marker.length==0||pending.size()>=64)return false;
   return pending.putIfAbsent(key,new Pending(tick,marker.clone()))==null;
 }
 boolean claim(Key key,int tick,byte[] marker,boolean creative,boolean emptyBox,boolean realAir,boolean nativeDropsEmpty){
   var p=pending.get(key);
   if(p==null||p.tick()!=tick||!creative||!emptyBox||!realAir||!nativeDropsEmpty||!Arrays.equals(p.marker(),marker))return false;
   return pending.remove(key,p);
 }
}
