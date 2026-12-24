package cn.bigblackdog.backpacks.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;

/** Components and ordinary chest clicks only; no Bedrock-only inputs, listener or inventory writes to the player. */
public final class PaperMenuUi {
    private PaperMenuUi() {}

    public static final class Holder implements InventoryHolder {
        private final UUID viewer;
        private Inventory inventory;
        int glyph; String caption;

        public Holder(UUID viewer) { this.viewer=Objects.requireNonNull(viewer); }
        public UUID viewer() { return viewer; }
        @Override public Inventory getInventory() { return inventory; }
        public boolean owns(Inventory top) { return top!=null && top==inventory && top.getHolder()==this; }
    }

    public static Inventory create(Holder holder,MenuRules.Tier tier) {
        return create(holder,tier,0,false);
    }
    static Inventory create(Holder holder,MenuRules.Tier tier,int glyph,boolean bedrock) {
        if (holder.inventory!=null) throw new IllegalStateException("holder bound");
        holder.glyph=glyph;holder.caption=tier.label;
        holder.inventory=Bukkit.createInventory(holder,MenuScreen.SIZE,GuiSkin.title(tier.label,glyph,bedrock));
        return holder.inventory;
    }
    public static boolean tap(ClickType click) {
        return click==ClickType.LEFT || click==ClickType.RIGHT
                || click==ClickType.SHIFT_LEFT || click==ClickType.SHIFT_RIGHT;
    }
    public static boolean cursorAction(ClickType click,MenuRules.Request r){
        return (click==ClickType.LEFT||click==ClickType.RIGHT)&&r!=null
                &&(r.action()==MenuRules.Action.TAKE||r.action()==MenuRules.Action.DEPOSIT);
    }
    public static MenuScreen.Dispatch click(Holder holder, MenuScreen.Frame expected,
                                             MenuRules.Snapshot<ItemStack> live, InventoryClickEvent event) {
        Inventory top=event.getView().getTopInventory();
        if (!holder.owns(top)) return null;
        // Always cancel vanilla edits: double clicks, number keys, cursor swaps and drops too.
        event.setCancelled(true);
        if (!holder.viewer.equals(event.getWhoClicked().getUniqueId()) || expected.revision()!=live.revision()
                || !tap(event.getClick()) || event.getRawSlot()<0) return null;
        var clicked=event.getClickedInventory();
        if (clicked==top) return MenuScreen.top(expected,event.getRawSlot(),true);
        if (clicked==event.getView().getBottomInventory()) {
            // Paper converts raw chest slots to the actual main-inventory / hotbar indexes.
            // raw-54 is not the real PlayerInventory index.
            return MenuScreen.bottom(expected,event.getSlot(),true);
        }
        return null;
    }
    public static void cancelDrag(Holder holder,InventoryDragEvent event) {
        if (holder.owns(event.getView().getTopInventory())) event.setCancelled(true);
    }

    public static void paint(Holder holder, MenuScreen.Frame frame, MenuRules.Snapshot<ItemStack> snapshot) {
        paint(holder,frame,snapshot,false);
    }
    static void paint(Holder holder,MenuScreen.Frame frame,MenuRules.Snapshot<ItemStack> snapshot,
                      boolean pickupGuide) {
        Inventory view=holder.getInventory();
        if (!holder.owns(view) || frame.revision()!=snapshot.revision()) throw new IllegalArgumentException("stale menu");
        for (int p=0;p<MenuScreen.SIZE;p++) {
            var cell=frame.cells().get(p);
            org.bukkit.inventory.ItemStack shown=null;
            switch (cell.type()) {
                case SPACE -> { }
                case OUT_OF_CAPACITY -> { if(holder.glyph==0)shown=icon(Material.GRAY_STAINED_GLASS_PANE,cell.text(),NamedTextColor.GRAY); }
                case CONTROL -> {
                    if(holder.glyph!=0 && (cell.control()==MenuScreen.Control.GUIDE_EMPTY || cell.control().name().equals("GUIDE_ARROW")))break;
                    var preview=RecipePreview.icon(frame,cell,snapshot);
                    shown=preview!=null ? CraftItemStack.asBukkitCopy(preview)
                            : icon(material(cell.control()),cell.text(),NamedTextColor.WHITE,details(frame,cell.control(),pickupGuide));
                }
                case BAG,LOCKED,MEMORY -> {
                    ItemStack value=snapshot.bag().get(cell.bag());
                    if (value.isEmpty()) {
                        if (cell.type()==MenuScreen.CellType.MEMORY) shown=icon(Material.LIGHT_BLUE_STAINED_GLASS_PANE,
                                "给指定物品预留的格子",NamedTextColor.AQUA);
                        if (cell.type()==MenuScreen.CellType.LOCKED) shown=icon(Material.IRON_BARS,
                                "已固定的格子",NamedTextColor.GOLD);
                        if (shown==null && frame.state().mode()!=MenuScreen.Mode.NORMAL) {
                            shown=icon(Material.GREEN_STAINED_GLASS_PANE, "空格 " + (cell.bag()+1),NamedTextColor.GREEN);
                        }
                    } else {
                        shown=CraftItemStack.asBukkitCopy(value);
                        if(cell.type()==MenuScreen.CellType.LOCKED) appendHint(shown,"已固定：批量整理和移动会跳过这一格");
                        if(cell.type()==MenuScreen.CellType.MEMORY) appendHint(shown,"已记住：此格留给这种物品");
                    }
                }
            }
            view.setItem(p,shown);
        }
    }
    private static Material material(MenuScreen.Control control) {
        return switch(control) {
            case PREV,NEXT,BACK,END_EDIT,GUIDE_ARROW -> Material.ARROW;
            case SORT -> Material.NAME_TAG;
            case STORE -> Material.HOPPER;
            case RESTOCK -> Material.CHEST;
            case LOCK -> Material.IRON_BARS;
            case MEMORY -> Material.BOOK;
            case TOOLS,EXTRAS -> Material.CRAFTING_TABLE;
            case FILTER,MODE_HELP -> Material.OAK_SIGN;
            case UPGRADE -> Material.BOOK;
            case UPGRADE_PRIMARY,UPGRADE_SECONDARY,GUIDE_BAG -> throw new IllegalStateException("recipe preview must use tier model");
            case PROMOTE_PRIMARY,PROMOTE_SECONDARY -> Material.SMITHING_TABLE;
            case WEAR_GUIDE,FUSED_GUIDE -> Material.IRON_CHESTPLATE;
            case SPLIT_FIRST -> Material.SMITHING_TABLE;
            case WEAR_SELECT -> Material.LEATHER;
            case WEAR_REMOVE -> Material.STRING;

            case GUIDE_EMPTY -> Material.GRAY_STAINED_GLASS_PANE;
            case GUIDE_TEMPLATE -> Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE;
            case GUIDE_COPPER -> Material.COPPER_INGOT;
            case GUIDE_IRON -> Material.IRON_INGOT;
            case GUIDE_GOLD -> Material.GOLD_INGOT;
            case GUIDE_DIAMOND -> Material.DIAMOND;
            case GUIDE_NETHERITE -> Material.NETHERITE_INGOT;
            case MODULE_SLOT -> Material.IRON_NUGGET;
            case MAGNET,AUTO_PICKUP -> Material.IRON_INGOT;
            case RECORDS,RECORD -> Material.MUSIC_DISC_13;
            case RECORD_SLOT -> Material.JUKEBOX;
        };
    }
    static List<String> details(MenuScreen.Frame frame,MenuScreen.Control control){
        return details(frame,control,false);
    }
    static List<String> details(MenuScreen.Frame frame,MenuScreen.Control control,boolean pickupGuide){
        return switch(control){
            case SORT -> List.of("整理背包内物品，跳过固定和预留的格子");
            case STORE -> List.of("把下方物品栏中符合筛选的物品存入背包");
            case RESTOCK -> List.of("从背包取出物品，补满下方已有的同类堆叠","不会占用物品栏空格");
            case LOCK -> List.of("选中后点格子固定或取消","固定后不会被整理或批量移动");
            case MEMORY -> List.of("先把要记住的物品放进背包，再点它所在的格子","该格以后留给此类物品；再点一次取消");
            case MODE_HELP -> frame.state().mode()==MenuScreen.Mode.LOCK
                ? List.of("点一下固定，再点一下取消","完成后点右下角返回普通背包")
                : List.of("点已有物品的格子设为预留，再点一次取消","完成后点右下角返回普通背包");
            case UPGRADE -> List.of("查看升级配方");
            case UPGRADE_PRIMARY,UPGRADE_SECONDARY -> List.of("点一下，把这一条配方发到聊天栏","合成时请关闭背包，在对应原版工作台或锻造台摆放");
            case PROMOTE_PRIMARY,PROMOTE_SECONDARY -> List.of("使用物品栏中的材料升级");
            case WEAR_GUIDE -> List.of("放进空胸甲格；要和胸甲一起穿，就在工作台合并同档装备");
            case FUSED_GUIDE -> List.of("穿戴融合胸甲即可背上；锻造台可拆分");
            case SPLIT_FIRST -> List.of("先在锻造台拆分胸甲和背包");
            case WEAR_SELECT -> frame.state().tab()==MenuScreen.Tab.BAG?List.of():List.of("放进空胸甲格；要和胸甲一起穿，就在工作台合并同档装备");
            case WEAR_REMOVE -> frame.state().tab()==MenuScreen.Tab.BAG?List.of():List.of("取下后，装备会放到鼠标上");
            case RECORDS -> List.of("放入一张原版唱片，再点播放","背包带在身上，关界面也能继续听");
            case RECORD -> List.of("仅自己听到；播放时再次点击会停止");
            case RECORD_SLOT -> List.of("空槽：点这里，再点下方一张原版唱片","有唱片：点这里取出");
            case EXTRAS -> frame.state().tab()==MenuScreen.Tab.BAG?List.of("查看已安装的升级"):List.of("点一个空槽，再点下方物品栏里的升级");
            case AUTO_PICKUP -> List.of("把正常捡到的普通材料放进背包","仅在自己允许拾取的领地生效，安装后需手动开启");
            case MODULE_SLOT -> pickupGuide ? List.of("点空槽，再点物品栏里的升级；点已装的可取下",
                     "空白升级：工作台四角线、四边铁锭、中心皮革",
                     "拾取升级：上中黏性活塞；中行线、空白升级、线",
                     "底行三格红石粉；装好后点自动拾取开关")
                : List.of("点空槽和物品栏里的升级来安装；点已装的可取下");
            default -> List.of();
        };
    }
    private static Component line(String text,TextColor color){
        return Component.text(text,color).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC,false);
    }
    private static void appendHint(org.bukkit.inventory.ItemStack icon,String msg){
        ItemMeta meta=icon.getItemMeta();
        var before=meta.lore();
        List<Component> lore=before==null?new ArrayList<>():new ArrayList<>(before);
        lore.add(line(msg,NamedTextColor.GRAY));
        meta.lore(lore);icon.setItemMeta(meta);
    }
    private static org.bukkit.inventory.ItemStack icon(Material material,String label,TextColor color) {
        return icon(material,label,color,List.of());
    }
    private static org.bukkit.inventory.ItemStack icon(Material material,String label,TextColor color,List<String> details){
        var icon=new org.bukkit.inventory.ItemStack(material);
        ItemMeta meta=icon.getItemMeta();
        meta.itemName(line(label,color));
        if(!details.isEmpty())meta.lore(details.stream().map(t->line(t,NamedTextColor.GRAY)).toList());
        icon.setItemMeta(meta);
        return icon;
    }
}
