package cn.bigblackdog.backpacks.integration;
import java.util.*;
import org.bukkit.GameMode;
/** Deliberate look-down crouch gesture; no per-tick scanning or item needed. */
final class WornTapGate {
    private record Tap(int tick,UUID world,GameMode mode,boolean released){}
    private final Map<UUID,Tap> first=new HashMap<>();
    boolean edge(UUID player,UUID world,GameMode mode,int tick,boolean down,boolean eligible){
        if(player==null||world==null||!eligible){clear(player);return false;}
        var m=first.get(player);
        if(m!=null&&(Integer.compareUnsigned(tick-m.tick(),14)>0||!world.equals(m.world())||mode!=m.mode())){clear(player);m=null;}
        if(!down){if(m!=null)first.put(player,new Tap(m.tick(),world,mode,true));return false;}
        if(m==null){first.put(player,new Tap(tick,world,mode,false));return false;}
        if(m.released()&&Integer.compareUnsigned(tick-m.tick(),2)>=0){clear(player);return true;}
        return false;
    }
    void clear(UUID id){first.remove(id);} void clear(){first.clear();}
}
