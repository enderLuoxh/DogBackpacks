package cn.bigblackdog.backpacks.integration;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import cn.bigblackdog.backpacks.upgrades.PaperNativePickup;
import cn.bigblackdog.backpacks.upgrades.PaperPortableDisc;
import net.kyori.adventure.text.Component;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

/** First integration candidate: six backpack sizes, upstream menu core and transactional storage. */
public final class DogBackpacksIntegrationPlugin extends JavaPlugin implements CommandExecutor, TabCompleter {
    private BackpackEngine engine;
    private BackpackService service;
    private BackpackRecipes recipes;
    private FusionRecipes fusionRecipes;
    private MountedBackProjection projection;
    private boolean wearEnabled;
    private PaperNativePickup nativePickup;
    private PaperPortableDisc portableDisc;
    private CarriedRuntime carried;
    private CarriedWear carriedWear;
    private OwnedClaimPickupDomain ownedClaimPickup;
    private CarriedModuleRecipes carriedRecipes;
    private final EnumMap<MenuRules.Tier, Set<Material>> upgradeMaterials = new EnumMap<>(MenuRules.Tier.class);

    @Override
    public void onEnable() {
        try {
            saveDefaultConfig();
            wearEnabled=getConfig().getBoolean("wearable.enabled",false);
            boolean collect=getConfig().getBoolean("wearable.collect-models",false);
            boolean models=false;
            if(collect && getServer().getPluginManager().isPluginEnabled("CraftEngine")){
                try{
                    getServer().getPluginManager().registerEvents(new ModelBindings(this),this);
                    models=getConfig().getBoolean("wearable.use-models",false);
                }catch(RuntimeException|LinkageError unavailable){getLogger().warning("CraftEngine binding unavailable, keeping default items");}
            }
            NmsMenuData.models(models);
            readUpgradeMaterials();
            LandingBackpackWiring.applyStartup(getLogger(),
                    getConfig().getBoolean("landing.enabled", false));
            BackpackNbt nbt = BackpackNbt.forLiveServer();
            ArmorFusion fusion;
            try{fusion=ArmorFusion.persistent(nbt,getDataFolder().toPath());}
            catch(java.io.IOException e){throw new IllegalStateException("Cannot initialize armor-fusion data; restore plugin backup",e);}
            MenuClockGate clocks = MenuClockGate.discover();
            BackpackEngine.ClockGuard clocksGuard = stack -> {
                org.bukkit.inventory.ItemStack bukkit = CraftItemStack.asBukkitCopy(stack);
                return bukkit == null || clocks.refuses(bukkit);
            };
            engine = new BackpackEngine(nbt, BackpackEngine.Limits.CONSERVATIVE, clocksGuard,
                    Bukkit::isPrimaryThread, this::isUpgradeToken);
            MenuRules<ItemStack> rules = new MenuRules<>(NmsMenuData.items(
                    clocksGuard::refuses, this::isUpgradeToken, item -> true));
            service = new BackpackService(this, engine, rules);
            expansion46 = Expanded46.entry(this,nbt,engine);
            getServer().getPluginManager().registerEvents(expansion46,this);
            var ground46=new Ground46(this,expansion46.capacity);
            ground46.bind(); // Recovery and native cancellation guards remain active when new placement is disabled.
            try {
                var groundChoice=GroundAdmission48.select(getConfig().getBoolean("expanded46.enabled",false),
                    getConfig().getBoolean("expanded46.normal.enabled",false),
                    getConfig().getString("native-stock-27-pilot-world-uuid",""),
                    getConfig().getString("native-stock-27-pilot-player-uuid",""),
                    getConfig().getStringList("expanded46.normal.world-uuids"),
                    id->getServer().getWorld(id)!=null,id->{var w=getServer().getWorld(id);return w!=null&&"home_world".equals(w.getName());});
                if(groundChoice.mode()!=GroundAdmission48.Mode.OFF){
                    ground46.admission(GroundAdmission48.build(this,groundChoice));
                    expansion46.bind(ground46,groundChoice.mode()==GroundAdmission48.Mode.PILOT);
                    service.enableGround46(ground46);
                    if(getConfig().getBoolean("ground-shell48.enabled",false)){
                        try{shell48=GroundShell48.start(this,expansion46.capacity,groundChoice.worlds());ground46.shell48(shell48);}
                        catch(Exception|LinkageError off){getLogger().warning("Ground shell candidate off: "+off.getMessage());}
                    }
                    getLogger().info("Native ground backpack route mode="+groundChoice.mode()+", approved worlds="+groundChoice.worlds().size());
                }
            }catch(RuntimeException|LinkageError unavailable){getLogger().warning("Ground backpack placement refused: "+unavailable.getMessage());}
            service.enableArmorFusion(fusion);
            if(wearEnabled&&models&&getConfig().getBoolean("wearable.show-on-back",false)){
                var manager=getServer().getPluginManager();
                var inventoryPlugin=manager.getPlugin("Multiverse-Inventories");
                var sharingReady=new java.util.concurrent.atomic.AtomicBoolean(inventoryPlugin==null);
                carriedWear=new CarriedWear(engine,(viewer,durable)->{
                    var current=manager.getPlugin("Multiverse-Inventories");
                    if(!sharingReady.get()||current!=inventoryPlugin||current!=null&&!current.isEnabled())return null;
                    return WearWarzoneScope.prove(this,viewer,durable);
                });
                if(inventoryPlugin!=null&&inventoryPlugin.isEnabled()
                        &&"5.3.6".equals(inventoryPlugin.getDescription().getVersion())){
                    try{WearInventoryBoundary.install(this,carriedWear);sharingReady.set(true);}
                    catch(RuntimeException|LinkageError unavailable){getLogger().warning("Inventory profile boundary unavailable; new carried wear disabled");}
                }
                manager.registerEvents(carriedWear,this);
                service.enableCarriedWear(carriedWear);
                projection=new MountedBackProjection(this,engine,armor->ArmorFusion.isFused(armor)?fusion.bag(armor):(cn.bigblackdog.backpacks.menu.NmsMenuData.mightBeBackpack(armor)?armor:null),!getConfig().getBoolean("armor-fusion.hide-own-model",false),carriedWear::visualAllowed);
                projection.start();
            }
            if((getConfig().getBoolean("native-pickup.enabled",false)||expansion46.collecting())
                    &&getConfig().getBoolean("carried-protection.owned-residence-pickup",false)){
                try{
                    ownedClaimPickup=OwnedClaimPickupDomain.install(this);
                    if(ownedClaimPickup==null)getLogger().warning("Owned-claim pickup provider refused: unavailable, unauthenticated, or ambiguous ownership.");
                }catch(RuntimeException|LinkageError unavailable){
                    getLogger().warning("Owned-claim pickup provider unavailable. Native pickup is unchanged.");
                }
            }
            carried=new CarriedRuntime(this,engine,getConfig().getBoolean("carried-magnet.enabled",false),
                    getConfig().getBoolean("native-pickup.enabled",false),
                    getConfig().getBoolean("carried-modules.installation",false),
                    Set.copyOf(getConfig().getStringList("carried-modules.allowed-worlds")));
            carried.enableArmorFusion(fusion);
            service.enableCarried(carried);
            carried.start();
            getServer().getPluginManager().registerEvents(service, this);
            // Retain the recovery route for legacy physical chest-slot bags only.
            getServer().getPluginManager().registerEvents(new ManualWear(this, engine, true), this);
            recipes=new BackpackRecipes(this,engine);
            recipes.register();
            fusionRecipes=new FusionRecipes(this,engine,fusion);fusionRecipes.register();
            getServer().getPluginManager().registerEvents(fusionRecipes,this);
            getServer().getPluginManager().registerEvents(new FusionProtection(this,fusion,engine),this);
            getServer().getPluginManager().registerEvents(new FusionEquip(engine,fusion),this);
            getServer().getPluginManager().registerEvents(new FusionLabelRefresh(this,fusion,engine),this);
            getServer().getPluginManager().registerEvents(recipes,this);
            // No pickup recipes are registered unless the explicitly enabled owned pilot is authenticated.
            carriedRecipes = new CarriedModuleRecipes(this, p -> carried!=null
                    &&carried.canCraftOwnedPickup(p,ownedClaimPickup));
            if(ownedClaimPickup!=null&&getConfig().getBoolean("native-pickup.enabled",false)&&getConfig().getBoolean("carried-modules.installation",false)
                    &&!getConfig().getStringList("carried-modules.allowed-worlds").isEmpty())
                carriedRecipes.register(Bukkit::addRecipe);
            getServer().getPluginManager().registerEvents(carriedRecipes,this);
            if (getConfig().getBoolean("portable-disc.enabled", true)) {
                PaperPortableDisc disc = new PaperPortableDisc(this, service);
                service.enablePortableDisc(disc);
                portableDisc = disc;
                getServer().getPluginManager().registerEvents(disc, this);
                getLogger().info("Optional portable disc playback enabled (vanilla discs, own backpack only).");
            }
            if (getConfig().getBoolean("native-pickup.enabled", false)) {
                NativePickupAdapter adapter = new NativePickupAdapter(engine,
                        player -> carried.pickupStorage(player),
                        player -> carried!=null&&carried.active(player,CarriedModules.Kind.PICKUP),
                        (player,location)->carried==null?null:carried.pickupProof(player,location));
                nativePickup = new PaperNativePickup(this, adapter);
                getServer().getPluginManager().registerEvents(nativePickup, this);
                getLogger().info("Optional native pickup observer enabled (verified native full/partial receipts only; never attracts or removes drops).");
            }
            PluginCommand command = getCommand("backpack");
            if (command == null) throw new IllegalStateException("backpack command missing from plugin.yml");
            command.setExecutor(this);
            command.setTabCompleter(this);
            getLogger().info("DogBackpacks integration "+getPluginMeta().getVersion()+" enabled: six sizes, "
                    + "27-81 slots, 1-7 reserved module rows; standard crafting and smithing active");
        } catch (RuntimeException | LinkageError error) {
            getLogger().log(Level.SEVERE, "DogBackpacks integration failed to initialise; plugin disabled", error);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    boolean showPickupRecipeGuide(org.bukkit.entity.Player viewer) {
        return carriedRecipes!=null&&carriedRecipes.showGuide(viewer,key->Bukkit.getRecipe(key)!=null);
    }

    @Override
    public void onDisable() {
        if(shell48!=null){shell48.close();shell48=null;}
        if(expansion46!=null){expansion46.close();expansion46=null;}
        if(projection!=null){projection.close();projection=null;}
        if(carriedWear!=null){carriedWear.close();carriedWear=null;}
        NmsMenuData.models(false);
        if(fusionRecipes!=null){fusionRecipes.close();fusionRecipes=null;}
        if(recipes!=null){recipes.close();recipes=null;}
        if(carriedRecipes!=null){carriedRecipes.close();carriedRecipes=null;}
        CarriedRuntime runtime=carried;
        carried=null;
        if(runtime!=null)runtime.close();
        if(ownedClaimPickup!=null){ownedClaimPickup.close();ownedClaimPickup=null;}
        BackpackService current = service;
        PaperNativePickup pickup = nativePickup;
        PaperPortableDisc disc = portableDisc;
        nativePickup = null;
        portableDisc = null;
        service = null;
        engine = null;
        if (pickup != null) HandlerList.unregisterAll(pickup);
        if (disc != null) HandlerList.unregisterAll(disc);
        if (current != null) current.shutdown();
        if (disc != null) disc.shutdown();
    }

    private void readUpgradeMaterials() {
        upgradeMaterials.clear();
        for (MenuRules.Tier tier : MenuRules.Tier.values()) {
            if (tier == MenuRules.Tier.LEATHER) continue;
            EnumSet<Material> materials = EnumSet.noneOf(Material.class);
            String path = "upgrade-materials." + tier.name().toLowerCase(Locale.ROOT);
            for (String name : getConfig().getStringList(path)) {
                Material material = Material.matchMaterial(name);
                if (material == null || material.isAir() || !material.isItem() || material.isLegacy()) {
                    getLogger().warning("Ignoring invalid upgrade material '" + name + "' for " + path);
                } else {
                    materials.add(material);
                }
            }
            if (materials.isEmpty()) {
                getLogger().info("No upgrade materials configured for " + tier.name().toLowerCase(Locale.ROOT)
                        + "; menu shortcuts disabled. Standard recipes remain available.");
            }
            upgradeMaterials.put(tier, materials);
        }
    }

    boolean hasConfiguredUpgradeShortcut(MenuRules.Tier next) {
        return !upgradeMaterials.getOrDefault(next,Set.of()).isEmpty();
    }

    private boolean isUpgradeToken(ItemStack item, MenuRules.Tier next) {
        if (item == null || item.isEmpty()) return false;
        org.bukkit.inventory.ItemStack bukkit = CraftItemStack.asBukkitCopy(item);
        return bukkit != null && upgradeMaterials.getOrDefault(next, Set.of()).contains(bukkit.getType());
    }

    static boolean openBackpackCommand(CommandSender sender,BackpackService service) {
        if (!(sender instanceof Player viewer)) {
            sender.sendMessage(Component.text("只有玩家可以打开背包菜单。"));
            return true;
        }
        if (!viewer.hasPermission("dogbackpacks.integration.use")) {
            viewer.sendMessage(Component.text("你没有使用背包的权限。"));
            return true;
        }
        if (service == null) {
            viewer.sendMessage(Component.text("背包服务尚未启用。"));
            return true;
        }
        service.open(viewer);
        return true;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if(args.length==2&&args[0].equalsIgnoreCase("filter")&&sender instanceof Player p)return expansion46.command(p,args[1]);
        if (args.length == 0 || args[0].equalsIgnoreCase("open")) return openBackpackCommand(sender,service);
        if(args.length==1&&(args[0].equalsIgnoreCase("wear")||args[0].equalsIgnoreCase("unwear"))){
            boolean wear=args[0].equalsIgnoreCase("wear");
            if(!(sender instanceof Player player)||!player.hasPermission("dogbackpacks.integration.use"))return true;
            if(service.fusionEnabled()&&(wear||ArmorFusion.isFused(WearSwap.live(player).get(WearSwap.CHEST)))){
                player.sendMessage(Component.text(wear?"把同档胸甲和背包放进工作台合成，然后像胸甲一样穿上。":"打开物品栏，从胸甲格取下即可。",net.kyori.adventure.text.format.NamedTextColor.GRAY));return true;
            }
            if(wear){
                if(carriedWear==null){player.sendMessage(Component.text("背负显示尚未启用。"));return true;}
                try{
                    var slots=WearSwap.live(player);
                    if(!slots.ready()||!engine.canDress(player.getUniqueId())){
                        player.sendMessage(Component.text("请先关闭当前菜单并清空光标。"));return true;
                    }
                    var held=NmsMenuData.projectionHeader(slots.get(slots.hand()));
                    var outcome=held==null?CarriedWear.Result.UNCHANGED:
                            carriedWear.select(player,slots.hand(),held.instance(),held.revision());
                    player.sendMessage(Component.text(outcome==CarriedWear.Result.WORN
                            ?"已背负当前快捷栏的背包，不占胸甲格。":"先拿自己的背包，并确认未穿旧胸甲格背包且处于已核实的生存状态。"));
                }catch(RuntimeException|LinkageError invalid){player.sendMessage(Component.text("无法核实背包，未切换。"));}
                return true;
            }
            if(carriedWear!=null&&carriedWear.clear(player.getUniqueId())){
                player.sendMessage(Component.text("已取下背负显示，背包仍在原格。"));return true;
            }
            var legacySlots=WearSwap.live(player);
            var result=WearSwap.takeToInventory(engine,player.getUniqueId(),legacySlots,legacySlots.get(WearSwap.CHEST));
            if(result==WearSwap.Status.QUARANTINED)getLogger().severe("Chest transaction uncertain. Reconcile manually before continuing.");
            player.sendMessage(Component.text(switch(result){
                case OK -> "已脱下旧胸甲格背包。";
                case OCCUPIED -> "请先脱下胸甲或鞘翅。";
                case FULL -> "请先腾出一格物品栏。";
                case BUSY -> "请在生存模式关闭菜单并清空光标后再试。";
                case QUARANTINED -> "物品状态待管理员核对，请勿重试。";
                default -> "无法核验背包或当前位置，未切换。";
            }));
            return true;
        }
        if(args[0].equalsIgnoreCase("module")){
            if(!sender.hasPermission("dogbackpacks.integration.module.give")){
                sender.sendMessage(Component.text("你没有给予模块的权限。"));return true;
            }
            if(args.length<2||args.length>3||!Bukkit.isPrimaryThread()){
                sender.sendMessage(Component.text("用法：/backpack module <magnet|pickup> [玩家]"));return true;
            }
            CarriedModules.Kind kind;
            try{kind=CarriedModules.Kind.valueOf(args[1].toUpperCase(Locale.ROOT));}
            catch(IllegalArgumentException unknown){sender.sendMessage(Component.text("未知的模块。"));return true;}
            Player target=args.length==3?Bukkit.getPlayerExact(args[2]):(sender instanceof Player p?p:null);
            if(target==null||!target.isOnline()){sender.sendMessage(Component.text("需要指定在线玩家。"));return true;}
            int slot=target.getInventory().firstEmpty();
            if(slot<0||slot>=36){sender.sendMessage(Component.text("玩家物品栏已满，未给予模块。"));return true;}
            target.getInventory().setItem(slot,CraftItemStack.asBukkitCopy(CarriedModules.token(kind)));
            sender.sendMessage(Component.text("已给予 "+target.getName()+" "+kind.label+"。"));return true;
        }
        if (args[0].equalsIgnoreCase("give")) {
            if (!sender.hasPermission("dogbackpacks.integration.give")) {
                sender.sendMessage(Component.text("你没有给予背包的权限。"));
                return true;
            }
            Player target;
            int tierIndex;
            if (args.length == 1) {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("控制台需要指定在线玩家名：/backpack give <player> [tier]"));
                    return true;
                }
                target = player;
                tierIndex = 2;
            } else {
                target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(Component.text("找不到在线玩家：" + args[1]));
                    return true;
                }
                tierIndex = 2;
            }
            if (args.length > tierIndex + 1) {
                sender.sendMessage(Component.text("用法：/backpack [open|give [player] [tier]]"));
                return true;
            }
            MenuRules.Tier tier = MenuRules.Tier.LEATHER;
            if (args.length == tierIndex + 1) {
                tier = tierByName(args[tierIndex]);
                if (tier == null) {
                    sender.sendMessage(Component.text("未知档位，可选：leather/copper/iron/gold/diamond/netherite。"));
                    return true;
                }
            }
            give(target, tier);
            sender.sendMessage(Component.text("已给予 " + target.getName() + " 一个新的"
                    + tier.label + "（" + tier.slots + " 格）。"));
            return true;
        }
        sender.sendMessage(Component.text("用法：/backpack [open|give [player] [tier]]"));
        return true;
    }

    private void give(Player target, MenuRules.Tier tier) {
        ItemStack nms = NmsMenuData.create(tier, target.getUniqueId(), UUID.randomUUID());
        org.bukkit.inventory.ItemStack item = CraftItemStack.asBukkitCopy(nms);
        if (item == null) throw new IllegalStateException("Could not convert the generated backpack item");
        Map<Integer, org.bukkit.inventory.ItemStack> leftover = target.getInventory().addItem(item);
        for (org.bukkit.inventory.ItemStack stack : leftover.values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), stack);
        }
        target.sendMessage(Component.text("你收到了一个新的" + tier.label + "。"));
    }

    private static MenuRules.Tier tierByName(String value) {
        for (MenuRules.Tier tier : MenuRules.Tier.values()) {
            if (tier.name().equalsIgnoreCase(value)) return tier;
        }
        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String option : (carriedWear!=null?List.of("open","give","module","wear","unwear"):List.of("open","give","module"))) {
                if (option.startsWith(prefix)) out.add(option);
            }
            return out;
        }
        if(args.length==2&&args[0].equalsIgnoreCase("module"))return List.of("magnet","pickup").stream()
                .filter(kind->kind.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(player.getName());
            }
            return out;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            String prefix = args[2].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (MenuRules.Tier tier : MenuRules.Tier.values()) {
                String name = tier.name().toLowerCase(Locale.ROOT);
                if (name.startsWith(prefix)) out.add(name);
            }
            return out;
        }
        return List.of();
    }
    private GroundShell48 shell48;
    private Expanded46 expansion46;
    public Expanded46 expansion46(){return expansion46;}
}
