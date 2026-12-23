package cn.bigblackdog.backpacks.upgrades;

import org.bukkit.craftbukkit.inventory.CraftItemStack;
import net.minecraft.world.item.JukeboxSong;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** Shared Java/Geyser menu actions. Sound is sent to the invoking Player only. */
public final class PaperPortableDisc implements Listener {
    public enum Result { PLAYING, STOPPED, DENIED }
    public record Disc(UUID bag, long revision, ItemStack copy) {}
    public interface Port {
        /** Return one detached disc from the canonical server-side bag and validated player context. */
        Disc disc(Player p);
        boolean retains(Player p, UUID bag, org.bukkit.Material type);
    }

    private record Playback(UUID bag, String sound, BukkitTask timeout) {}
    private final Plugin plugin;
    private final Port port;
    private final Map<UUID, Playback> current = new HashMap<>();
    public PaperPortableDisc(Plugin plugin, Port port) {
        this.plugin = Objects.requireNonNull(plugin);
        this.port = Objects.requireNonNull(port);
    }
    public Result play(Player p, UUID expectedBag, long expectedRevision) {
        if (!plugin.getServer().isPrimaryThread() || !plugin.isEnabled() || !p.isOnline() || p.isDead()
                || p.getGameMode() != GameMode.SURVIVAL) return Result.DENIED;
        try {
            Disc selected = port.disc(p);
            if (selected == null || expectedBag == null || !expectedBag.equals(selected.bag())
                    || expectedRevision < 0 || selected.revision() != expectedRevision) return Result.DENIED;
            ItemStack item = selected.copy();
            if (item == null || item.isEmpty() || item.getAmount() != 1
                    || !item.getType().name().startsWith("MUSIC_DISC_")) return Result.DENIED;
            var stack=CraftItemStack.asNMSCopy(item);
            if(!net.minecraft.world.item.ItemStack.matches(stack,new net.minecraft.world.item.ItemStack(stack.getItem())))
                return Result.DENIED;
            var entry=JukeboxSong.fromStack(stack).orElseThrow();
            if(!"minecraft".equals(entry.unwrapKey().orElseThrow().identifier().getNamespace()))return Result.DENIED;
            var song=entry.value();
            var key=song.soundEvent().value().location();
            if(!"minecraft".equals(key.getNamespace()))return Result.DENIED;
            double seconds=song.lengthInSeconds();
            if(!Double.isFinite(seconds) || seconds<=0 || seconds>600) return Result.DENIED;
            if(stop(p)!=Result.STOPPED)return Result.DENIED;
            UUID id = p.getUniqueId();
            String sound = key.toString();
            var type=item.getType();
            BukkitTask timeout = plugin.getServer().getScheduler().runTaskTimer(plugin, new Runnable(){
                long left=(long)Math.ceil(seconds*20);
                public void run(){
                    left-=5;
                    try{
                        if(left>0 && p.isOnline()&&!p.isDead()&&p.getGameMode()==GameMode.SURVIVAL
                                &&port.retains(p,expectedBag,type))return;
                    }catch(RuntimeException|LinkageError unavailable){ /* fail closed */ }
                    stop(p);
                }
            },5L,5L);
            current.put(id, new Playback(expectedBag,sound, timeout));
            try {
                // Send only to the viewer; attach origin to that player for movement.
                p.playSound(p, sound, SoundCategory.RECORDS, 1f, 1f);
            } catch (RuntimeException | LinkageError failed) {
                timeout.cancel(); current.remove(id); return Result.DENIED;
            }
            return Result.PLAYING;
        } catch (RuntimeException | LinkageError unavailable) { return Result.DENIED; }
    }
    public Result stop(Player p) {
        if (!plugin.getServer().isPrimaryThread()) return Result.DENIED;
        Playback prev = current.remove(p.getUniqueId());
        if (prev != null) {
            prev.timeout().cancel();
            try { p.stopSound(prev.sound(), SoundCategory.RECORDS); }
            catch (RuntimeException | LinkageError unavailable) { return Result.DENIED; }
        }
        return Result.STOPPED;
    }
    /** True only while this helper has an active, server-scheduled playback for the player. */
    public boolean isPlaying(UUID player, UUID bag) { Playback active=current.get(player);return active!=null&&active.bag().equals(bag); }
    @EventHandler public void quit(PlayerQuitEvent e) { stop(e.getPlayer()); }
    @EventHandler public void died(PlayerDeathEvent e) { stop(e.getEntity()); }
    @EventHandler public void movedWorld(PlayerChangedWorldEvent e) { stop(e.getPlayer()); }
    public void shutdown() {
        for (UUID id : java.util.List.copyOf(current.keySet())) {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null) stop(p);
            else { Playback dead = current.remove(id); if (dead != null) dead.timeout().cancel(); }
        }
    }
}
