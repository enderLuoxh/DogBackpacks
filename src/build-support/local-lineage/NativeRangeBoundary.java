package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.*;
import static cn.bigblackdog.backpacks.integration.GroundRadius62Core.*;
/** The existing range operation owns the source entity/marker and its recovery.
 * This gate does not create, remove, reissue, or claim any dropped item. */
final class NativeRangeBoundary {
    static boolean current(BackpackNbt codec, ItemStack root){
        try {var r=FirstUseReferences.read(codec,root);return r.state()==FirstUseReferences.State.UNSEEN||r.state()==FirstUseReferences.State.CURRENT;}
        catch(Exception e){return false;}
    }
    static Optional<Plan> plan(Target t,ItemStack bag,Origin o,ItemStack loot,Filter filter,BackpackNbt codec,Predicate<ItemStack> accepted){
        var result=GroundRadius62Core.plan(t,bag,o,loot,filter,codec,accepted);
        return result.isPresent()&&current(codec,bag)?result:Optional.empty();
    }
    static String debitDigest(BackpackNbt codec,ItemStack bag){
        return current(codec,bag)?GroundRadius62Proof.rootDigest(codec,bag):"";
    }
    static boolean live(BackpackNbt codec,ItemStack before,ItemStack after,LevelChunk chunk,NamespacedKey root,NamespacedKey mark,byte[] prior,byte[] next,byte[] stage){
        return write(codec,before,after,chunk.persistentDataContainer,chunk::markUnsaved,root,mark,prior,next,stage);
    }
    static boolean write(BackpackNbt codec,ItemStack before,ItemStack after,PersistentDataContainer data,Runnable dirty,NamespacedKey root,NamespacedKey mark,byte[] prior,byte[] next,byte[] stage){
        var bytes=PersistentDataType.BYTE_ARRAY;var oldMark=data.get(mark,bytes);
        if(oldMark==null||Arrays.equals(oldMark,stage)||Arrays.equals(prior,next)||!Arrays.equals(data.get(root,bytes),prior))return false;
        MenuJournal j;
        // Range source is an entity receipt, not a player/hopper slot. A naked
        // restored root cannot certify its movement after restart.
        try{j=NativeTicketBridge.reserve(codec,before,after,null,null,List.of());}catch(IllegalStateException refused){return false;}
        try{
            if(!Arrays.equals(data.get(root,bytes),prior)||!Arrays.equals(data.get(mark,bytes),oldMark)){NativeCuts.finish(j,false);return false;}
            data.set(root,bytes,next);data.set(mark,bytes,stage);dirty.run();
            if(!Arrays.equals(data.get(root,bytes),next)||!Arrays.equals(data.get(mark,bytes),stage))return false;
            return NativeCuts.finish(j,true);
        }catch(RuntimeException uncertain){return false;} // never fabricate a source release
    }
}
