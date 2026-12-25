package cn.bigblackdog.backpacks.integration;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;

/** The known EssentialsX command writes HEAD directly; only its own Bukkit binding is wrapped. */
final class EssentialsHat151 implements Listener {
    private static final String ESSENTIALS="Essentials";
    static final String VERSION="2.22.1-dev+27-e70bdb8";
    private static final Set<String> LABELS=Set.of("hat","ehat","head","ehead");
    private static final Map<Plugin,EssentialsHat151> INSTALLED=new HashMap<>();
    private final Plugin host;
    private Guard current;

    private EssentialsHat151(Plugin host){this.host=host;}
    static void install(Plugin host) {
        if (INSTALLED.containsKey(host)) return;
        var hook=new EssentialsHat151(host);
        try {
            host.getServer().getPluginManager().registerEvents(hook,host);
            INSTALLED.put(host,hook);
            hook.bind();
        } catch(RuntimeException|LinkageError unavailable) {
            detach(host);
            host.getLogger().warning("EssentialsX hat adapter unavailable");
        }
    }
    static void detach(Plugin host) {
        var hook=INSTALLED.remove(host);
        if(hook==null)return;
        try { if(hook.current!=null)hook.current.detach(); }
        finally { HandlerList.unregisterAll(hook); }
    }
    private void bind() {
        if(current!=null)return;
        try {
            var server=host.getServer();
            current=Guard.attach(server.getCommandMap(),server.getPluginManager().getPlugin(ESSENTIALS));
        } catch(RuntimeException|LinkageError unavailable) {
            host.getLogger().warning("EssentialsX hat adapter cannot bind");
        }
    }
    @EventHandler public void enabled(PluginEnableEvent e) {
        if (e.getPlugin().getName().equals(ESSENTIALS)) bind();
    }
    @EventHandler public void disabled(PluginDisableEvent e) {
        if(current!=null&&e.getPlugin()==current.command.getPlugin()){
            current.detach();current=null;
        }
    }

    static final class Guard implements TabExecutor {
        final PluginCommand command;
        private final CommandMap registry;
        private final CommandExecutor original;
        private Guard(PluginCommand command,CommandMap registry,CommandExecutor original) {
            this.command=command;this.registry=registry;this.original=original;
        }
        static Guard attach(CommandMap registry,Plugin essentials) {
            if(essentials==null||!essentials.isEnabled()||!ESSENTIALS.equals(essentials.getName())
                    ||!VERSION.equals(essentials.getPluginMeta().getVersion()))return null;
            if(!(registry.getCommand("essentials:hat") instanceof PluginCommand hat)
                    ||hat.getPlugin()!=essentials||!"hat".equals(hat.getName())||hat.getExecutor()!=essentials) return null;
            var guard=new Guard(hat,registry,hat.getExecutor());
            hat.setExecutor(guard);
            return guard;
        }
        void detach() {
            if (command.getExecutor()==this)command.setExecutor(original);
        }
        @Override public boolean onCommand(CommandSender sender,Command call,String label,String[] args) {
            if (call==command && sender instanceof Player player && equips(args) && ownHatAction(label)
                    && FusionProtection.protectCreative(player.getInventory().getItemInMainHand())) {
                player.sendActionBar(Component.text("背包只能穿在胸甲位"));
                return true;
            }
            return original.onCommand(sender,call,label,args);
        }
        @Override public List<String> onTabComplete(CommandSender sender,Command call,String alias,String[] args) {
            // PluginCommand still checks any explicitly registered TabCompleter before falling back here.
            return original instanceof TabCompleter fallback?fallback.onTabComplete(sender,call,alias,args):null;
        }
        private boolean ownHatAction(String label) {
            var id=label.toLowerCase(Locale.ROOT);
            String bare=id.startsWith("essentials:")?id.substring("essentials:".length()):id;
            if(!LABELS.contains(bare)||registry.getCommand(id)!=command)return false;
            // EssentialsX can forward plain hat/head to another plugin's command. If an enabled
            // alternative exists, leave the original command binding's forwarding behavior alone.
            if(!id.equals(bare)||bare.startsWith("e"))return true;
            for(var row:registry.getKnownCommands().entrySet()) {
                String key=row.getKey(); int scope=key.indexOf(':');
                if(!(scope<0?key:key.substring(scope+1)).equals(bare))continue;
                if(row.getValue()!=command&&row.getValue() instanceof PluginIdentifiableCommand other
                        &&other.getPlugin()!=command.getPlugin() && other.getPlugin().isEnabled())return false;
            }
            return true;
        }
        // The pinned Commandhat accepts its unusual legacy remove spelling; do not silently change it.
        private static boolean equips(String[] args) {
            return args.length==0||(!args[0].contains("rem")&&!args[0].contains("off")&&!args[0].equalsIgnoreCase("0"));
        }
    }
}
