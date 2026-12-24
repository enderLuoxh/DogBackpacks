package cn.bigblackdog.backpacks.menu;

import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.Plugin;

/** One live controller per session and exact top inventory; integrate through the existing listener. */
public final class PaperMenuController {
    public record Outcome(boolean changed, boolean close, String message) {
        public Outcome { Objects.requireNonNull(message); }
    }
    /** Bag indices are absolute (0..80); player storage uses PLAYER + inventory-local slot. */
    public record ChestGesture(Kind kind, java.util.List<Integer> slots, int hotbar) {
        public static final int PLAYER=100;
        public enum Kind { DRAG_ONE, DRAG_EVEN, COLLECT, SWAP }
        public ChestGesture { Objects.requireNonNull(kind); slots=java.util.List.copyOf(slots); }
    }
    public interface Backend {
        default Outcome gesture(ChestGesture input,MenuRules.Snapshot<ItemStack> painted,ItemStack cursor){
            return new Outcome(false,false,"");
        }
        /** Revalidate owner/instance, current root, selected slot, world/context and session. */
        MenuRules.Snapshot<ItemStack> read();
        /** All commits must check expected revision again and use the engine's atomic boundary. */
        Outcome submit(long revision, MenuRules.Request request);
        Outcome cursor(long revision, MenuRules.Request request,boolean right,ItemStack expected,ItemStack expectedCursor);
        default MenuScreen.Features features() { return MenuScreen.Features.NONE; }
        default boolean showPickupRecipeGuide(){return false;}
        default MenuScreen.Wear wear(){return MenuScreen.Wear.NONE;}
        default Outcome chooseWear(long revision,boolean remove){return new Outcome(false,false,"背负未启用。");}
        default Outcome menuUpgrade(long revision,CapacityRecipes recipe,java.util.List<ItemStack> shown){
            return new Outcome(false,false,"当前不能在菜单升级。");
        }
        default boolean moduleOccupied(int index){return false;}
        default boolean canInstallModule(){return false;}
        default Outcome installModule(long revision,int index,int source,ItemStack expected) {
            return new Outcome(false,false,"模块安装未启用。");
        }
        /** Zero-based slot. Caller checks tier/revision; the engine must check them again before committing. */
        default Outcome moduleSlot(long revision,int index) {
            return new Outcome(false,false,"模块槽 " + (index+1) + " 尚未接入安装");
        }
        default Outcome extra(long revision, MenuScreen.Control action) {
            return new Outcome(false,false,"当前未启用此模块");
        }
        default boolean recordOccupied(){return false;}
        default boolean canStoreRecord(){return false;}
        default Outcome storeRecord(long revision,int source,ItemStack expected) {
            return new Outcome(false,false,"随身唱片未启用。");
        }
        default Outcome takeRecord(long revision) {
            return new Outcome(false,false,"随身唱片未启用。");
        }
    }
    private final Player viewer;
    private final Plugin plugin;
    private final Backend backend;
    private final MenuRules<ItemStack> rules;
    private final PaperMenuUi.Holder holder;
    private MenuScreen.Frame shown;
    private MenuRules.Snapshot<ItemStack> painted;
    private boolean active=true, queued;
    private int selectedModule=-1;
    private boolean selectedRecord;

    public PaperMenuController(Player viewer,Plugin plugin,Backend backend,MenuRules<ItemStack> rules) {
        this.viewer=Objects.requireNonNull(viewer); this.plugin=Objects.requireNonNull(plugin);
        this.backend=Objects.requireNonNull(backend); this.rules=Objects.requireNonNull(rules);
        holder=new PaperMenuUi.Holder(viewer.getUniqueId());
        var initial=Objects.requireNonNull(backend.read());
        redraw(MenuScreen.State.initial(),initial);
    }

    /** The original service owns opening/closing the underlying transaction session. */
    public Inventory inventory() { return holder.getInventory(); }
    public void invalidate() { active=false; queued=false; selectedModule=-1; selectedRecord=false; }
    public boolean click(InventoryClickEvent event) {
        if (!holder.owns(event.getView().getTopInventory())) return false;
        boolean refused=event.isCancelled();
        event.setCancelled(true);
        if (!active || queued || refused || !holder.viewer().equals(event.getWhoClicked().getUniqueId())) return true;
        var click=event.getClick();
        if(click==org.bukkit.event.inventory.ClickType.NUMBER_KEY || click==org.bukkit.event.inventory.ClickType.DOUBLE_CLICK){
            int target=address(event.getView(),event.getRawSlot());
            if(target<0)return true;
            var cur=org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getCursor());
            if(click==org.bukkit.event.inventory.ClickType.NUMBER_KEY && cur.isEmpty()
                    &&event.getHotbarButton()>=0&&event.getHotbarButton()<9){
                enqueue(new ChestGesture(ChestGesture.Kind.SWAP,java.util.List.of(target),event.getHotbarButton()),cur);
            }else if(click==org.bukkit.event.inventory.ClickType.DOUBLE_CLICK&&!cur.isEmpty()){
                var visible=new java.util.ArrayList<Integer>();
                for(int raw=0;raw<MenuScreen.SIZE+36;raw++){int addr=address(event.getView(),raw);if(addr>=0)visible.add(addr);}
                enqueue(new ChestGesture(ChestGesture.Kind.COLLECT,visible,-1),cur);
            }
            return true;
        }
        MenuScreen.Frame captured=shown;
        MenuScreen.Dispatch dispatch=PaperMenuUi.click(holder,captured,painted,event);
        if(dispatch!=null&&selectedRecord&&captured.state().tab()==MenuScreen.Tab.RECORDS
                &&event.getClickedInventory()==event.getView().getBottomInventory()&&event.getSlot()>=0&&event.getSlot()<36){
            int source=event.getSlot();
            var expected=painted.player().get(source)==null?ItemStack.EMPTY:painted.player().get(source).copy();
            queued=true;
            Bukkit.getScheduler().runTask(plugin,()->storeRecord(captured,source,expected));
            return true;
        }
        if(dispatch!=null&&selectedModule>=0&&captured.state().tab()==MenuScreen.Tab.EXTRAS
                &&event.getClickedInventory()==event.getView().getBottomInventory()&&event.getSlot()>=0&&event.getSlot()<36){
            int target=selectedModule, source=event.getSlot();
            var expected=painted.player().get(source).copy();
            queued=true;
            Bukkit.getScheduler().runTask(plugin,()->install(captured,target,source,expected));
            return true;
        }
        if (dispatch==null || (!dispatch.hasAction() && dispatch.state().equals(captured.state()))) return true;
        var cursor=org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getCursor());
        if(PaperMenuUi.cursorAction(event.getClick(),dispatch.request())){
            var req=dispatch.request();
            var expected=(req.action()==MenuRules.Action.TAKE?painted.bag():painted.player()).get(req.slot()).copy();
            boolean right=event.getClick()==org.bukkit.event.inventory.ClickType.RIGHT;
            queued=true;
            Bukkit.getScheduler().runTask(plugin,()->cursor(captured,req,right,expected,cursor));
            return true;
        }
        if(!cursor.isEmpty()&&(dispatch.hasAction() || !dispatch.state().equals(captured.state())))return true;
        queued=true;
        // Avoid opening/closing or repainting a view in the Bukkit InventoryClickEvent itself.
        Bukkit.getScheduler().runTask(plugin,() -> dispatch(captured,dispatch));
        return true;
    }
    private int address(org.bukkit.inventory.InventoryView view,int raw){
        if(shown.state().tab()!=MenuScreen.Tab.BAG||shown.state().mode()!=MenuScreen.Mode.NORMAL
                ||raw<0||raw>=MenuScreen.SIZE+MenuRules.PLAYER)return -1;
        if(raw<MenuScreen.SIZE){
            var c=shown.cells().get(raw);
            return c.type()==MenuScreen.CellType.BAG||c.type()==MenuScreen.CellType.MEMORY?c.bag():-1;
        }
        int index=view.convertSlot(raw);
        return index>=0&&index<MenuRules.PLAYER&&index!=painted.held()?ChestGesture.PLAYER+index:-1;
    }
    public void drag(InventoryDragEvent event){
        if(!holder.owns(event.getView().getTopInventory()))return;
        boolean refused=event.isCancelled();
        event.setCancelled(true); // Paper restores oldCursor after dispatching the cancelled event.
        if(refused||queued||!active||!holder.viewer().equals(event.getWhoClicked().getUniqueId()))return;
        if(event.getView() instanceof org.bukkit.craftbukkit.inventory.CraftInventoryView<?,?> cv
                && cv.getHandle().quickcraftType==2)return; // never clone-fill a virtual inventory
        var cur=org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getOldCursor());
        if(cur.isEmpty())return;
        var slots=new java.util.ArrayList<Integer>();
        event.getRawSlots().stream().sorted().forEach(raw->{int addr=address(event.getView(),raw);if(addr>=0)slots.add(addr);});
        if(!slots.isEmpty())enqueue(new ChestGesture(event.getType()==org.bukkit.event.inventory.DragType.SINGLE?
                ChestGesture.Kind.DRAG_ONE:ChestGesture.Kind.DRAG_EVEN,slots,-1),cur);
    }
    private void enqueue(ChestGesture input,ItemStack cursor){
        var captured=shown;
        var expected=painted;
        queued=true;
        Bukkit.getScheduler().runTask(plugin,()->{
            try{
                if(!active||!viewer.isOnline()||shown!=captured||!holder.owns(viewer.getOpenInventory().getTopInventory()))return;
                var result=backend.gesture(input,expected,cursor);
                if(result.close()){invalidate();viewer.closeInventory();return;}
                redraw(captured.state(),backend.read());
            }catch(RuntimeException|LinkageError bad){
                invalidate();if(holder.owns(viewer.getOpenInventory().getTopInventory()))viewer.closeInventory();
            }finally{queued=false;}
        });
    }
    private void cursor(MenuScreen.Frame captured,MenuRules.Request req,boolean right,ItemStack expected,ItemStack cursor){
        try{
            if(!active||!viewer.isOnline()||shown!=captured||!holder.owns(viewer.getOpenInventory().getTopInventory()))return;
            var outcome=backend.cursor(captured.revision(),req,right,expected,cursor);
            if(outcome.close()){invalidate();viewer.closeInventory();return;}
            redraw(captured.state(),backend.read());
            if(!outcome.message().isBlank())viewer.sendActionBar(Component.text(outcome.message(),NamedTextColor.GOLD));
        }catch(RuntimeException|LinkageError failed){
            invalidate();if(holder.owns(viewer.getOpenInventory().getTopInventory()))viewer.closeInventory();
        }finally{queued=false;}
    }
    private void dispatch(MenuScreen.Frame captured,MenuScreen.Dispatch request) {
        try {
            if (!active || !viewer.isOnline() || shown!=captured
                    || !holder.owns(viewer.getOpenInventory().getTopInventory())) return;
            MenuRules.Snapshot<ItemStack> now=Objects.requireNonNull(backend.read());
            if (now.revision()!=captured.revision()) {
                selectedModule=-1;
                selectedRecord=false;
                redraw(captured.state(),now);
                viewer.sendActionBar(Component.text("背包已更新，请重试",NamedTextColor.GOLD));
                return;
            }
            if (!request.hasAction()) {
                if(request.state().tab()!=MenuScreen.Tab.EXTRAS)selectedModule=-1;
                if(request.state().tab()!=MenuScreen.Tab.RECORDS)selectedRecord=false;
                redraw(request.state(),now);
                return;
            }
            if(captured.state().tab()==MenuScreen.Tab.UPGRADE&&(request.extra()==MenuScreen.Control.UPGRADE_PRIMARY
                    ||request.extra()==MenuScreen.Control.UPGRADE_SECONDARY)){
                var choices=CapacityRecipes.from(now.profile().tier());
                int idx=request.extra()==MenuScreen.Control.UPGRADE_PRIMARY?0:1;
                if(idx<choices.size())viewer.sendMessage(Component.text(choices.get(idx).instruction(),NamedTextColor.WHITE));
                return;
            }
            if(captured.state().tab()==MenuScreen.Tab.UPGRADE&&(request.extra()==MenuScreen.Control.PROMOTE_PRIMARY
                    ||request.extra()==MenuScreen.Control.PROMOTE_SECONDARY)){
                int idx=request.extra()==MenuScreen.Control.PROMOTE_PRIMARY?0:1;
                var choices=CapacityRecipes.from(now.profile().tier());
                if(idx>=choices.size()){redraw(captured.state(),now);return;}
                var result=backend.menuUpgrade(now.revision(),choices.get(idx),painted.player());
                if(!result.message().isBlank())viewer.sendActionBar(Component.text(result.message(),
                    result.changed()?NamedTextColor.GREEN:NamedTextColor.GOLD));
                // A new tier has a new fixed chest window title; do not reuse the old title.
                if(result.close()||result.changed()){invalidate();viewer.closeInventory();return;}
                redraw(captured.state(),backend.read());
                return;
            }
            if((captured.state().tab()==MenuScreen.Tab.TOOLS||captured.state().tab()==MenuScreen.Tab.BAG)
                    &&(request.extra()==MenuScreen.Control.WEAR_SELECT||request.extra()==MenuScreen.Control.WEAR_REMOVE)){
                boolean remove=request.extra()==MenuScreen.Control.WEAR_REMOVE;
                MenuScreen.Wear required=remove?MenuScreen.Wear.REMOVE:MenuScreen.Wear.SELECT;
                if(backend.wear()==required||(remove&&backend.wear()==MenuScreen.Wear.FUSED_WORN)){
                    Outcome result=Objects.requireNonNull(backend.chooseWear(now.revision(),remove));
                    if(!active||!holder.owns(viewer.getOpenInventory().getTopInventory()))return;
                    if(!result.message().isBlank())viewer.sendActionBar(Component.text(result.message(),
                            result.changed()?NamedTextColor.GREEN:NamedTextColor.GOLD));
                    if(result.close()){invalidate();viewer.closeInventory();return;}
                    now=Objects.requireNonNull(backend.read());
                }
                redraw(captured.state(),now);
                return;
            }
            if(request.extra()!=null&&!backend.features().permits(request.extra(),request.moduleIndex())){
                selectedModule=-1;selectedRecord=false;
                redraw(captured.state(),now);return;
            }
            if (request.extra()==MenuScreen.Control.RECORD_SLOT) {
                selectedModule=-1;
                if (selectedRecord) {
                    selectedRecord=false;
                    redraw(captured.state(),now);
                    return;
                }
                if (!backend.recordOccupied()) {
                    selectedRecord=backend.canStoreRecord();
                    redraw(captured.state(),now);
                    return;
                }
                selectedRecord=false;
                Outcome taken=Objects.requireNonNull(backend.takeRecord(now.revision()));
                if (!taken.message().isBlank()) viewer.sendActionBar(Component.text(taken.message(),
                        taken.changed() ? NamedTextColor.GREEN : NamedTextColor.GOLD));
                if (taken.close()) { invalidate(); viewer.closeInventory(); return; }
                redraw(captured.state(),Objects.requireNonNull(backend.read()));
                return;
            }
            selectedRecord=false;
            boolean module = request.extra()==MenuScreen.Control.MODULE_SLOT;
            if (module && (request.moduleIndex()<0 || request.moduleIndex()>=now.profile().tier().modules)) {
                redraw(captured.state(),now);
                return;
            }
            if(module&&!backend.moduleOccupied(request.moduleIndex())){
                selectedModule=backend.canInstallModule()?request.moduleIndex():-1;
                redraw(captured.state(),now);
                return;
            }
            selectedModule=-1;
            Outcome result=Objects.requireNonNull(module ? backend.moduleSlot(now.revision(),request.moduleIndex())
                    : request.extra()!=null ? backend.extra(now.revision(),request.extra())
                    : backend.submit(now.revision(),request.request()));
            if (!result.message().isBlank()) viewer.sendActionBar(Component.text(result.message(),
                    result.changed() ? NamedTextColor.GREEN : NamedTextColor.GOLD));
            if (result.close()) { invalidate(); viewer.closeInventory(); return; }
            redraw(MenuScreen.after(request,result.changed()),Objects.requireNonNull(backend.read()));
        } catch (RuntimeException | LinkageError failure) {
            invalidate();
            viewer.sendActionBar(Component.text("背包状态无法验证，已关闭",NamedTextColor.RED));
            if (holder.owns(viewer.getOpenInventory().getTopInventory())) viewer.closeInventory();
            plugin.getLogger().warning("DogBackpacks menu rejected its session: " + failure.getClass().getSimpleName());
        } finally { queued=false; }
    }
    private void install(MenuScreen.Frame captured,int target,int source,ItemStack expected){
        try{
            if(!active||!viewer.isOnline()||shown!=captured||selectedModule!=target
                    ||!holder.owns(viewer.getOpenInventory().getTopInventory()))return;
            selectedModule=-1;
            var now=Objects.requireNonNull(backend.read());
            if(now.revision()!=captured.revision()){
                redraw(captured.state(),now);viewer.sendActionBar(Component.text("背包已更新，请重试",NamedTextColor.GOLD));return;
            }
            if(!backend.features().install()){
                redraw(captured.state(),now);return;
            }
            Outcome result=backend.installModule(now.revision(),target,source,expected);
            if(!result.message().isBlank())viewer.sendActionBar(Component.text(result.message(),result.changed()?NamedTextColor.GREEN:NamedTextColor.GOLD));
            if(result.close()){invalidate();viewer.closeInventory();return;}
            if(!result.changed()&&!backend.moduleOccupied(target)&&backend.canInstallModule())selectedModule=target;
            redraw(captured.state(),Objects.requireNonNull(backend.read()));
        }catch(RuntimeException|LinkageError bad){
            invalidate();
            if(holder.owns(viewer.getOpenInventory().getTopInventory()))viewer.closeInventory();
            viewer.sendActionBar(Component.text("模块界面无法核验，已关闭。",NamedTextColor.RED));
            }finally{queued=false;}
        }
    private void storeRecord(MenuScreen.Frame captured,int source,ItemStack expected){
        try{
            if(!active||!viewer.isOnline()||shown!=captured||!selectedRecord
                    ||!holder.owns(viewer.getOpenInventory().getTopInventory()))return;
            selectedRecord=false;
            var now=Objects.requireNonNull(backend.read());
            if(now.revision()!=captured.revision()){
                redraw(captured.state(),now);
                viewer.sendActionBar(Component.text("背包已更新，请重试",NamedTextColor.GOLD));
                return;
            }
            if(!backend.features().record()){
                redraw(captured.state(),now);return;
            }
            Outcome result=backend.storeRecord(now.revision(),source,expected);
            if(!result.message().isBlank())viewer.sendActionBar(Component.text(result.message(),
                    result.changed()?NamedTextColor.GREEN:NamedTextColor.GOLD));
            if(result.close()){invalidate();viewer.closeInventory();return;}
            redraw(captured.state(),Objects.requireNonNull(backend.read()));
        }catch(RuntimeException|LinkageError bad){
            invalidate();
            if(holder.owns(viewer.getOpenInventory().getTopInventory()))viewer.closeInventory();
            viewer.sendActionBar(Component.text("唱片专用槽无法核验，已关闭。",NamedTextColor.RED));
        }finally{queued=false;}
    }
    private void redraw(MenuScreen.State state,MenuRules.Snapshot<ItemStack> snapshot) {
        var wear=(state.tab()==MenuScreen.Tab.UPGRADE||state.tab()==MenuScreen.Tab.TOOLS||state.tab()==MenuScreen.Tab.BAG&&state.mode()==MenuScreen.Mode.NORMAL)?backend.wear():MenuScreen.Wear.NONE;
        MenuScreen.Frame frame=MenuScreen.frame(state,snapshot,rules,backend.features(),wear);
        var cells=new java.util.ArrayList<>(frame.cells());
        if(frame.state().tab()==MenuScreen.Tab.EXTRAS&&selectedModule>=0){
            int raw=MenuScreen.MODULE_START+selectedModule;
            var old=cells.get(raw);
            if(old.control()==MenuScreen.Control.MODULE_SLOT)
                cells.set(raw,new MenuScreen.Cell(old.type(),old.bag(),old.control(),"点下方模块来安装"));
            else selectedModule=-1;
        }else if(frame.state().tab()==MenuScreen.Tab.RECORDS){
            var old=cells.get(17);
            boolean occupied=backend.recordOccupied();
            if(occupied)selectedRecord=false;
            String text=occupied?"取出唱片":selectedRecord?"点下方的唱片放入":"放入唱片";
            cells.set(17,new MenuScreen.Cell(old.type(),old.bag(),old.control(),text));
        }else {
            selectedModule=-1;selectedRecord=false;
        }
        frame=new MenuScreen.Frame(frame.state(),frame.revision(),cells,frame.totalPages(),frame.extras());
        boolean pickupGuide=frame.state().tab()==MenuScreen.Tab.EXTRAS
                &&frame.cells().stream().anyMatch(c->c.control()==MenuScreen.Control.MODULE_SLOT)
                &&backend.showPickupRecipeGuide();
        Component nextTitle=null;
        boolean real=viewer instanceof org.bukkit.craftbukkit.entity.CraftPlayer;
        boolean enabled=real && plugin.getConfig().getBoolean("ui-overlay.enabled", false);
        boolean bedrockEnabled=enabled && plugin.getConfig().getBoolean("ui-overlay.bedrock", false);
        var guiTitle=snapshot.profile().tier().label;
        boolean graphics=GuiSkin.available(viewer,enabled,bedrockEnabled);
        int glyph=graphics?GuiMasks.glyph(GuiSkin.mask(frame)):0;
        boolean bed=graphics&&GuiSkin.bedrock(viewer);
        if(holder.getInventory()==null)PaperMenuUi.create(holder,snapshot.profile().tier(),glyph,bed);
        else if((holder.glyph!=glyph||!guiTitle.equals(holder.caption))&&holder.owns(viewer.getOpenInventory().getTopInventory())){
            // Navigation is rejected with a held cursor; ordinary drags never change shape or reach here.
            if(viewer.getItemOnCursor().getType().isAir()){
                nextTitle=GuiSkin.title(guiTitle,glyph,bed);
                holder.glyph=glyph;holder.caption=guiTitle;
            }
        }
        PaperMenuUi.paint(holder,frame,snapshot,pickupGuide);
        if(nextTitle!=null)GuiSkin.retitle(viewer,holder.getInventory(),nextTitle);
        shown=frame; painted=snapshot;
    }
}
