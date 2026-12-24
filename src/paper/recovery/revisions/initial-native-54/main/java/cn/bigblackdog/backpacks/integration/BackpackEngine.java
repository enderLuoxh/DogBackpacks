package cn.bigblackdog.backpacks.integration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.CapacityRecipes;
import cn.bigblackdog.backpacks.menu.NmsMenuData;

/**
 * One authoritative transaction engine for every tier and every entrance.
 * The first 36 slots are always the player's physical storage. If the worn bag is
 * addressed, internal slot 36 is the separately persisted root, never an armor or
 * UI slot. The root stack is the sole authority for the bag's container.
 */
public final class BackpackEngine {
    public static final int PLAYER_SLOTS = 36;
    public static final int WORN_SLOT = PLAYER_SLOTS;
    static int ledgerSize(int root){return PLAYER_SLOTS+(root==WORN_SLOT?1:0);}

    public enum Refusal {
        WRONG_THREAD, SESSION_BUSY, SESSION_CLOSED, INVALID_SESSION, INVALID_ITEM,
        INVALID_SLOT, NESTED_ITEM, MENU_CLOCK, BUDGET, TARGET_FULL,
        PLAYER_FULL, SELF_SLOT, STALE, EMPTY, STORAGE_ERROR, ENCODING_ERROR,
        INVALID_REQUEST, WRITE_FAILED, ROLLBACK_FAILED, UNEXPECTED
    }

    public record Limits(int itemBytes, int bagBytes, int inventoryBytes) {
        public static final Limits CONSERVATIVE = new Limits(8192, 65536, 131072);
        public Limits {
            if (itemBytes < 1 || bagBytes < 1 || inventoryBytes < 1) throw new IllegalArgumentException("budget");
        }
    }

    /** Implementations must return and accept detached NMS item copies. */
    public interface Storage {
        int heldSlot();
        default boolean extraContains(UUID instance){return false;}
        ItemStack get(int slot);
        void set(int slot, ItemStack stack);
        default ItemStack cursor(){throw new UnsupportedOperationException();}
        default void cursor(ItemStack value){throw new UnsupportedOperationException();}
    }

    @FunctionalInterface
    public interface ClockGuard {
        boolean refuses(ItemStack stack);
    }

    public record Opened(boolean accepted, Refusal refusal, String detail,
                         Session session, List<ItemStack> slots) {
        public boolean ok() { return accepted; }
    }

    public record Result(boolean accepted, Refusal refusal, String detail, int moved,
                         long revision, List<ItemStack> slots) {
        public boolean ok() { return accepted; }
    }

    public static final class Session {
        private final UUID viewerId;
        private final Storage boundStorage;
        private final UUID instance;
        private final UUID owner;
        private final int heldSlot;
        private long revision;
        private ItemStack expectedRoot;
        private boolean closed;

        private Session(UUID viewerId, UUID instance, UUID owner, int heldSlot,
                        long revision, ItemStack expectedRoot, Storage boundStorage) {
            this.boundStorage=boundStorage;
            this.viewerId = viewerId; this.instance = instance; this.owner = owner;
            this.heldSlot = heldSlot; this.revision = revision; this.expectedRoot = expectedRoot;
        }
        public UUID viewerId() { return viewerId; }
        public UUID instance() { return instance; }
        public UUID owner() { return owner; }
        public int heldSlot() { return heldSlot; }
        public long revision() { return revision; }
        public boolean closed() { return closed; }
    }

    private static final class Rejected extends RuntimeException {
        private final Refusal refusal;
        private final String detail;
        Rejected(Refusal refusal, String detail) {
            super(detail == null ? refusal.name() : detail, null, false, false);
            this.refusal = refusal; this.detail = detail;
        }
        Refusal refusal() { return refusal; }
        String detail() { return detail; }
    }

    private final BackpackNbt codec;
    private final Limits limits;
    private final ClockGuard clocks;
    private final BooleanSupplier mainThread;
    private final BiPredicate<ItemStack, MenuRules.Tier> upgradeToken;
    private final Map<UUID, Session> byViewer = new ConcurrentHashMap<>();
    private final Map<UUID, Session> byInstance = new ConcurrentHashMap<>();
    private final Set<UUID> quarantined = ConcurrentHashMap.newKeySet();

    public BackpackEngine(BackpackNbt codec, Limits limits, ClockGuard clocks,
                          BooleanSupplier mainThread,
                          BiPredicate<ItemStack, MenuRules.Tier> upgradeToken) {
        this.codec = Objects.requireNonNull(codec, "codec");
        this.limits = Objects.requireNonNull(limits, "limits");
        this.clocks = Objects.requireNonNull(clocks, "clocks");
        this.mainThread = Objects.requireNonNull(mainThread, "mainThread");
        this.upgradeToken = Objects.requireNonNull(upgradeToken, "upgradeToken");
    }

    BackpackNbt wornCodec(){return codec;}

    private boolean onMainThread() {
        try { return mainThread.getAsBoolean(); } catch (RuntimeException error) { return false; }
    }

    private static Opened denied(Refusal refusal, String detail) {
        return new Opened(false, refusal, detail == null ? "" : detail, null, List.of());
    }

    private static Result failed(Session session, Refusal refusal, String detail) {
        return new Result(false, refusal, detail == null ? "" : detail, 0,
                session == null ? -1L : session.revision, List.of());
    }

    private static String message(Throwable error) {
        String text = error.getMessage();
        return text == null || text.isBlank() ? error.getClass().getSimpleName() : text;
    }

    private static List<ItemStack> readLedger(Storage storage,int root) {
        int count=ledgerSize(root);
        List<ItemStack> regular = new ArrayList<>(count);
        for (int slot = 0; slot < count; slot++) {
            ItemStack stack = storage.get(slot);
            regular.add(stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
        }
        return regular;
    }

    public Opened open(UUID viewerId, Storage storage) {
        if (!onMainThread()) return denied(Refusal.WRONG_THREAD, "必须在服务器主线程打开背包");
        if (viewerId == null || storage == null) return denied(Refusal.INVALID_SESSION, "玩家或存储不可用");
        if (byViewer.containsKey(viewerId)) return denied(Refusal.SESSION_BUSY, "这个玩家已经有打开的背包菜单");
        int heldSlot;
        try { heldSlot = storage.heldSlot(); }
        catch (RuntimeException error) { return denied(Refusal.STORAGE_ERROR, "无法读取主手槽位"); }
        if (heldSlot < 0 || heldSlot > WORN_SLOT) return denied(Refusal.INVALID_ITEM, "主手槽位超出玩家物品栏");

        List<ItemStack> regular;
        try { regular = readLedger(storage,heldSlot); }
        catch (RuntimeException error) { return denied(Refusal.STORAGE_ERROR, "无法读取玩家物品栏"); }
        ItemStack root = regular.get(heldSlot);
        if (root.isEmpty()) return denied(Refusal.INVALID_ITEM, "主手没有背包");

        NmsMenuData.Bag parsed;
        try {
            parsed = NmsMenuData.read(root);
            if(storage.extraContains(parsed.instance()))return denied(Refusal.INVALID_ITEM,"背包实例重复，未打开。");
            validateState(root, regular, heldSlot);
        } catch (Rejected rejected) {
            return denied(rejected.refusal(), rejected.detail());
        } catch (RuntimeException | LinkageError error) {
            return denied(Refusal.INVALID_ITEM, "主手物品不是有效的背包：" + message(error));
        }
        if (quarantined.contains(parsed.instance())) {
            return denied(Refusal.ROLLBACK_FAILED, "这个背包上次保存失败且回滚不完整，当前引擎已停止操作它");
        }
        Session prior=byInstance.get(parsed.instance());
        if(prior!=null){
            // A transferred item may outlive the old GUI. Never steal an ambiguous or live lease.
            try{
                if (!ItemStack.matches(prior.expectedRoot,root) || prior.boundStorage.extraContains(prior.instance)
                    || readLedger(prior.boundStorage,prior.heldSlot).stream().anyMatch(item->sameBag(item,prior.instance)))
                    return denied(Refusal.SESSION_BUSY,"这个背包已经在打开中");
                deactivate(prior);
            }catch(RuntimeException|LinkageError unreadable){return denied(Refusal.SESSION_BUSY,"旧会话无法核验");}
        }
        Session session = new Session(viewerId, parsed.instance(), parsed.owner(), heldSlot,
                parsed.revision(), root.copy(), storage);
        byViewer.put(viewerId, session);
        byInstance.put(parsed.instance(), session);
        return new Opened(true, null, "", session, parsed.slots());
    }

    public boolean isActive(Session session) {
        return session != null && !session.closed
                && byViewer.get(session.viewerId) == session
                && byInstance.get(session.instance) == session;
    }

    /** Returns true only when this call ended an active session. Never writes storage. */
    public boolean close(Session session) {
        if (session == null || !isActive(session)) return false;
        deactivate(session);
        return true;
    }

    private void deactivate(Session session) {
        session.closed = true;
        byViewer.remove(session.viewerId, session);
        byInstance.remove(session.instance, session);
    }

    static boolean sameBag(ItemStack item, UUID id){
        var header=NmsMenuData.projectionHeader(item);
        return header!=null && header.instance().equals(id);
    }

    private static void checkAmount(ItemStack stack) {
        int count = stack.getCount(), max;
        try { max = stack.getMaxStackSize(); }
        catch (RuntimeException error) { throw new Rejected(Refusal.INVALID_ITEM, "无法读取物品堆叠上限"); }
        if (count < 1 || max < 1 || max > 99 || count > max) {
            throw new Rejected(Refusal.INVALID_ITEM, "物品数量不在安全范围");
        }
    }

    private static boolean nested(ItemStack stack) {
        return NmsMenuData.nestedContainer(stack);
    }

    private boolean clockRefuses(ItemStack stack) {
        try { return clocks.refuses(stack); }
        catch (RuntimeException | LinkageError error) { return true; }
    }

    /** Same fail-closed item classification used by menu deposits and auto-pickup. */
    public boolean acceptable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        try {
            checkAmount(stack);
            if (nested(stack) || clockRefuses(stack)) return false;
            measureItem(stack);
            return true;
        } catch (RuntimeException | LinkageError error) {
            return false;
        }
    }

    private NmsMenuData.Bag validateState(ItemStack root, List<ItemStack> regular, int heldSlot) {
        if (regular == null || regular.size() != ledgerSize(heldSlot)) {
            throw new Rejected(Refusal.INVALID_ITEM, "玩家物品栏必须为36格");
        }
        NmsMenuData.Bag bag;
        try { bag = NmsMenuData.read(root); }
        catch (RuntimeException error) { throw new Rejected(Refusal.INVALID_ITEM, message(error)); }
        try { CarriedModules.read(root,bag.profile().tier().modules); }
        catch(RuntimeException malformed) { throw new Rejected(Refusal.INVALID_ITEM,"背包模块标记无效，未修改。"); }
        try { PortableDiscSlot.read(root, codec); }
        catch(RuntimeException | LinkageError malformed) {
            throw new Rejected(Refusal.INVALID_ITEM, "背包唱片专用槽标记无效，未修改。");
        }
        int slotCount = bag.profile().tier().slots;
        if (bag.slots().size() != slotCount || heldSlot < 0 || heldSlot > WORN_SLOT
                || regular.get(heldSlot) == null || !ItemStack.matches(regular.get(heldSlot), root)) {
            throw new Rejected(Refusal.INVALID_ITEM, "主手背包与物品栏不一致");
        }
        for (int i = 0; i < PLAYER_SLOTS; i++) {
            ItemStack stack = regular.get(i);
            if (stack == null) throw new Rejected(Refusal.INVALID_ITEM, "物品栏存在空引用");
            if (!stack.isEmpty()) checkAmount(stack);
            if(i!=heldSlot && sameBag(stack,bag.instance()))
                throw new Rejected(Refusal.INVALID_ITEM,"背包实例重复，未执行操作。");
        }
        for (ItemStack stack : bag.slots()) {
            if (stack.isEmpty()) continue;
            checkAmount(stack);
            if (nested(stack)) throw new Rejected(Refusal.NESTED_ITEM, "背包内不能存放容器或嵌套背包");
            if (clockRefuses(stack)) throw new Rejected(Refusal.MENU_CLOCK, "背包内有仍受菜单钟保护的物品");
        }
        for (int i = 0; i < PLAYER_SLOTS; i++) {
            if (i != heldSlot && !regular.get(i).isEmpty()) measureItem(regular.get(i));
        }
        for (ItemStack stack : bag.slots()) if (!stack.isEmpty()) measureItem(stack);
        int bytes=measureRoot(root);
        int inventoryBudget=limits.inventoryBytes()-(heldSlot==WORN_SLOT?bytes:0);
        if(inventoryBudget<=0)throw new Rejected(Refusal.BUDGET,"背包和物品栏合计超限");
        try { codec.measureInventory(regular.subList(0,PLAYER_SLOTS), inventoryBudget); }
        catch (BackpackNbt.BudgetExceeded error) { throw new Rejected(Refusal.BUDGET, error.getMessage()); }
        catch (RuntimeException error) { throw new Rejected(Refusal.ENCODING_ERROR, message(error)); }
        return bag;
    }

    private void measureItem(ItemStack stack) {
        try { codec.measureItem(stack, limits.itemBytes()); }
        catch (BackpackNbt.BudgetExceeded error) {
            throw new Rejected(Refusal.BUDGET, "单个物品超限：" + error.getMessage());
        } catch (RuntimeException error) { throw new Rejected(Refusal.ENCODING_ERROR, message(error)); }
    }

    private int measureRoot(ItemStack root) {
        try { return codec.measureItem(root, limits.bagBytes()); }
        catch (BackpackNbt.BudgetExceeded error) {
            throw new Rejected(Refusal.BUDGET, "背包根物品超限：" + error.getMessage());
        } catch (RuntimeException error) { throw new Rejected(Refusal.ENCODING_ERROR, message(error)); }
    }

    private List<ItemStack> verified(Session session, Storage storage) {
        if (!onMainThread()) throw new Rejected(Refusal.WRONG_THREAD, "必须在服务器主线程操作背包");
        if (session == null || !isActive(session)) {
            throw new Rejected(Refusal.SESSION_CLOSED, "这次打开会话已关闭或已过期");
        }
        if (storage == null || storage != session.boundStorage) throw new Rejected(Refusal.INVALID_SESSION, "会话对应的物品栏不匹配");
        int heldSlot;
        try { heldSlot = storage.heldSlot(); }
        catch (RuntimeException error) { throw new Rejected(Refusal.STORAGE_ERROR, "无法读取主手槽位"); }
        if (heldSlot != session.heldSlot) throw new Rejected(Refusal.STALE, "主手已经切换，当前打开会话失效");
        List<ItemStack> regular;
        try { regular = readLedger(storage,heldSlot); }
        catch (RuntimeException error) { throw new Rejected(Refusal.STORAGE_ERROR, "无法读取玩家物品栏"); }
        ItemStack root = regular.get(heldSlot);
        if (!ItemStack.matches(root, session.expectedRoot)) {
            throw new Rejected(Refusal.STALE, "主手背包已被替换或外部修改，当前打开会话失效");
        }
        if(storage.extraContains(session.instance))throw new Rejected(Refusal.INVALID_ITEM,"背包实例重复，未执行操作。");
        NmsMenuData.Bag bag = validateState(root, regular, heldSlot);
        if (!bag.instance().equals(session.instance) || !bag.owner().equals(session.owner)
                || bag.revision() != session.revision) {
            throw new Rejected(Refusal.STALE, "背包身份或修订号已变化");
        }
        return regular;
    }

    /** Re-reads and validates the current state for a UI redraw or a test assertion. */
    public MenuRules.Snapshot<ItemStack> snapshot(Session session, Storage storage) {
        try {
            List<ItemStack> regular = verified(session, storage);
            return NmsMenuData.snapshot(regular, session.heldSlot, session.owner);
        } catch (Rejected rejected) {
            throw new IllegalStateException(rejected.detail(), rejected);
        }
    }

    public Result submit(Session session, Storage storage, long expectedRevision, MenuRules.Request request) {
        if (!onMainThread()) return failed(session, Refusal.WRONG_THREAD, "必须在服务器主线程操作背包");
        try {
            if (request == null) throw new Rejected(Refusal.INVALID_REQUEST, "缺少操作请求");
            List<ItemStack> before = verified(session, storage);
            MenuRules.Snapshot<ItemStack> current =
                    NmsMenuData.snapshot(before, session.heldSlot, session.owner);
            if (expectedRevision != session.revision || current.revision() != session.revision) {
                throw new Rejected(Refusal.STALE, "背包修订号已变化，请重新查看");
            }
            if (request.action() == MenuRules.Action.DEPOSIT
                    && request.slot() >= 0 && request.slot() < PLAYER_SLOTS
                    && request.slot() != session.heldSlot) {
                ItemStack source = before.get(request.slot());
                if (nested(source)) {
                    throw new Rejected(Refusal.NESTED_ITEM, "不能存入容器或另一个背包");
                }
                if (clockRefuses(source)) {
                    throw new Rejected(Refusal.MENU_CLOCK, "这个菜单钟仍与菜单绑定，不能存入");
                }
            }
            MenuRules<ItemStack> rules = new MenuRules<>(NmsMenuData.items(
                    this::clockRefuses, upgradeToken, dye -> true));
            NmsMenuData.Proposal proposal;
            try { proposal = NmsMenuData.prepare(current, request, rules); }
            catch (RuntimeException error) { throw new Rejected(Refusal.INVALID_REQUEST, message(error)); }
            if (proposal.revision() == current.revision()) {
                return new Result(true, null, "没有可执行的变化", 0, current.revision(), current.bag());
            }
            if (session.revision == Long.MAX_VALUE
                    || proposal.revision() != session.revision + 1L
                    || proposal.proposed().size() != ledgerSize(session.heldSlot)) {
                throw new Rejected(Refusal.UNEXPECTED, "事务生成了无效的修订号或物品栏");
            }
            List<ItemStack> after = proposal.proposed();
            NmsMenuData.Bag afterBag = validateState(after.get(session.heldSlot), after, session.heldSlot);
            if (!afterBag.instance().equals(session.instance) || !afterBag.owner().equals(session.owner)
                    || afterBag.revision() != proposal.revision()) {
                throw new Rejected(Refusal.UNEXPECTED, "事务改变了背包身份");
            }
            return commit(session, storage, before, after, proposal.moves(), proposal.revision(), afterBag.slots());
        } catch (Rejected rejected) {
            return failed(session, rejected.refusal(), rejected.detail());
        } catch (RuntimeException | LinkageError error) {
            return failed(session, Refusal.UNEXPECTED, message(error));
        }
    }

    /** Paid menu promotion, using only ordinary ingredients for a registered native recipe. */
    Result menuUpgrade(Session session,Storage storage,long revision,CapacityRecipes recipe,
                       List<ItemStack> shown,BooleanSupplier permit) {
        if(!onMainThread())return failed(session,Refusal.WRONG_THREAD,"必须在主线程升级背包");
        try{
            if(recipe==null||recipe.from==null||permit==null||!permit.getAsBoolean())
                return failed(session,Refusal.INVALID_REQUEST,"现在不能升级背包。");
            var before=verified(session,storage);
            if(session.revision!=revision||shown==null||!sameStacks(before.subList(0,PLAYER_SLOTS),shown)||!storage.cursor().isEmpty())
                return failed(session,Refusal.STALE,"物品栏或背包已变化，请重新打开。");
            var root=before.get(session.heldSlot);
            if(NmsMenuData.read(root).profile().tier()!=recipe.from)
                return failed(session,Refusal.INVALID_REQUEST,"这不是当前背包可用的升级配方。");
            var route=BackpackRecipes.Route.valueOf(recipe.name());
            var required=new java.util.LinkedHashMap<net.minecraft.world.item.Item,Integer>();
            for(String row:route.rows)for(int j=0;j<row.length();j++){
                char key=row.charAt(j);
                if(key=='X'||key=='T')required.merge(route.ingredient(key),1,Integer::sum);
            }
            if(required.isEmpty())return failed(session,Refusal.INVALID_REQUEST,"配方无有效材料，未升级。");
            var after=new ArrayList<>(before);
            int consumed=0;
            for(var ingredient:required.entrySet()){
                int left=ingredient.getValue();
                var ordinary=new ItemStack(ingredient.getKey());
                for(int slot=0;slot<PLAYER_SLOTS&&left>0;slot++){
                    if(slot==session.heldSlot)continue;
                    var stack=after.get(slot);
                    if(stack.isEmpty()||!ItemStack.isSameItemSameComponents(stack,ordinary)||!acceptable(stack))continue;
                    int count=Math.min(left,stack.getCount());
                    after.set(slot,count==stack.getCount()?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-count));
                    left-=count;consumed+=count;
                }
                if(left>0)return failed(session,Refusal.EMPTY,"材料不足，需要"+recipe.cost());
            }
            if(consumed!=required.values().stream().mapToInt(Integer::intValue).sum())
                return failed(session,Refusal.UNEXPECTED,"材料计数有误，未升级。");
            var nextRoot=NmsMenuData.promote(root,recipe.to);
            after.set(session.heldSlot,nextRoot);
            var check=validateState(nextRoot,after,session.heldSlot);
            if(!check.owner().equals(session.owner)||!check.instance().equals(session.instance)
                    ||check.profile().tier()!=recipe.to||check.revision()!=Math.incrementExact(revision))
                return failed(session,Refusal.UNEXPECTED,"新档位背包无法验证，未升级。");
            if(!permit.getAsBoolean()||!sameStacks(before,verified(session,storage))||!storage.cursor().isEmpty())
                return failed(session,Refusal.STALE,"物品栏或背包已变化，请重新打开。");
            return commit(session,storage,before,after,consumed,check.revision(),check.slots());
        }catch(Rejected rejected){
            return failed(session,rejected.refusal(),rejected.detail());
        }catch(RuntimeException|LinkageError invalid){
            return failed(session,Refusal.UNEXPECTED,message(invalid));
        }
    }

    /**
     * Commits the relocation of items that vanilla has already picked up.
     * The caller supplies the complete expected/next snapshots from the pure
     * UpgradeRules.nativePickup rule; this method still re-reads the authoritative
     * inventory, checks identity/revision/locks/memory rules, budgets and item guards,
     * and uses the same fenced commit and rollback as a menu operation.
     */
    public Result submitPickup(Session session, Storage storage, long expectedRevision,
                               List<ItemStack> expectedStorage, List<ItemStack> expectedBag,
                               List<ItemStack> nextStorage, List<ItemStack> nextBag, int moved) {
        if (!onMainThread()) return failed(session, Refusal.WRONG_THREAD, "必须在服务器主线程操作背包");
        try {
            if (moved < 1) throw new Rejected(Refusal.INVALID_REQUEST, "自动拾取没有可提交的移动数量");
            List<ItemStack> before = verified(session, storage);
            MenuRules.Snapshot<ItemStack> current =
                    NmsMenuData.snapshot(before, session.heldSlot, session.owner);
            if (expectedRevision != session.revision || current.revision() != session.revision) {
                throw new Rejected(Refusal.STALE, "背包修订号已变化，自动拾取未提交");
            }
            List<ItemStack> expectedItems = copyShape(expectedStorage, PLAYER_SLOTS, "保存后的玩家物品栏");
            List<ItemStack> expectedContents = copyShape(expectedBag, current.bag().size(), "自动拾取前的背包");
            List<ItemStack> nextItems = copyShape(nextStorage, PLAYER_SLOTS, "自动拾取后的玩家物品栏");
            List<ItemStack> nextContents = copyShape(nextBag, current.bag().size(), "自动拾取后的背包");
            if (!sameStacks(current.player(), expectedItems)) {
                throw new Rejected(Refusal.STALE, "玩家物品栏在自动拾取后发生变化");
            }
            if (!sameStacks(current.bag(), expectedContents)) {
                throw new Rejected(Refusal.STALE, "背包内容在自动拾取后发生变化");
            }
            for (int i = 0; i < nextContents.size(); i++) {
                if (ItemStack.matches(expectedContents.get(i), nextContents.get(i))) continue;
                if (nextContents.get(i).isEmpty()) {
                    throw new Rejected(Refusal.INVALID_REQUEST, "自动拾取不能从背包移除物品");
                }
                if (current.profile().locked().contains(i)) {
                    throw new Rejected(Refusal.INVALID_REQUEST, "自动拾取落点是锁定槽位");
                }
                String remembered = current.profile().remembered().get(i);
                if (remembered != null && !remembered.equals(
                        BuiltInRegistries.ITEM.getKey(nextContents.get(i).getItem()).toString())) {
                    throw new Rejected(Refusal.INVALID_REQUEST, "自动拾取落点与记忆格不匹配");
                }
            }
            if (session.heldSlot!=WORN_SLOT && !ItemStack.matches(nextItems.get(session.heldSlot), current.root())) {
                throw new Rejected(Refusal.INVALID_REQUEST, "自动拾取不得改写主手根物品");
            }
            long nextRevision;
            try { nextRevision = Math.incrementExact(session.revision); }
            catch (ArithmeticException error) { throw new Rejected(Refusal.UNEXPECTED, "修订号已到上限"); }
            ItemStack nextRoot;
            try {
                nextRoot = NmsMenuData.reencode(current.root(), nextRevision, nextContents);
            } catch (RuntimeException error) {
                throw new Rejected(Refusal.INVALID_REQUEST, "无法编码自动拾取结果：" + message(error));
            }
            List<ItemStack> after = new ArrayList<>(nextItems);
            if(session.heldSlot==WORN_SLOT)after.add(nextRoot);else after.set(session.heldSlot, nextRoot);
            NmsMenuData.Bag afterBag = validateState(nextRoot, after, session.heldSlot);
            if (!afterBag.instance().equals(session.instance) || !afterBag.owner().equals(session.owner)
                    || afterBag.revision() != nextRevision
                    || !sameStacks(afterBag.slots(), nextContents)) {
                throw new Rejected(Refusal.UNEXPECTED, "自动拾取生成了不一致的背包");
            }
            return commit(session, storage, before, after, moved, nextRevision, afterBag.slots());
        } catch (Rejected rejected) {
            return failed(session, rejected.refusal(), rejected.detail());
        } catch (RuntimeException | LinkageError error) {
            return failed(session, Refusal.UNEXPECTED, message(error));
        }
    }

    private static List<ItemStack> copyShape(List<ItemStack> source, int size, String label) {
        if (source == null || source.size() != size) {
            throw new Rejected(Refusal.INVALID_REQUEST, label + "格数不正确");
        }
        List<ItemStack> copy = new ArrayList<>(size);
        for (ItemStack stack : source) {
            if (stack == null) throw new Rejected(Refusal.INVALID_REQUEST, label + "包含空引用");
            copy.add(stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
        }
        return copy;
    }

    private static boolean sameStacks(List<ItemStack> left, List<ItemStack> right) {
        if (left == null || right == null || left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) {
            if (!ItemStack.matches(left.get(i), right.get(i))) return false;
        }
        return true;
    }

    private static ItemStack detached(ItemStack stack) {
        return stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }

    // Detached recipe inputs never acquire a menu lease or write a player slot.
    void checkCraftRoot(ItemStack root,UUID owner) {
        var bag=NmsMenuData.read(root);
        if(owner==null||!permitsPassive(bag.instance())||byInstance.containsKey(bag.instance()))
            throw new IllegalArgumentException("unavailable backpack");
        var storage=new ArrayList<>(java.util.Collections.nCopies(PLAYER_SLOTS,ItemStack.EMPTY));
        storage.set(0,root);
        validateState(root,storage,0);
    }

    boolean retainsDisc(Storage storage,UUID owner,UUID instance,org.bukkit.Material type) {
        return retainsDisc(storage,owner,instance,type,ItemStack.EMPTY);
    }

    boolean retainsDisc(Storage storage,UUID owner,UUID instance,org.bukkit.Material type,ItemStack... extra) {
        boolean found=false;
        for(int slot=0;slot<PLAYER_SLOTS+extra.length;slot++){
            ItemStack root=slot>=PLAYER_SLOTS?extra[slot-PLAYER_SLOTS]:storage.get(slot);
            if(!NmsMenuData.mightBeBackpack(root))continue;
            var bag=NmsMenuData.read(root);
            if(!instance.equals(bag.instance()))continue;
            if(found||owner==null||!permitsPassive(instance))return false;
            ItemStack disc=PortableDiscSlot.read(root,codec);
            if(disc.isEmpty()||org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(disc).getType()!=type)return false;
            found=true;
        }
        return found;
    }

    boolean canDress(UUID viewer){return onMainThread()&&!byViewer.containsKey(viewer);}
    void freezeWear(UUID instance){quarantined.add(instance);}

    boolean permitsPassive(UUID instance) {
        return onMainThread()&&instance!=null&&!quarantined.contains(instance);
    }

    java.util.Map<Integer,CarriedModules.Entry> modules(Session session,Storage storage) {
        var before=verified(session,storage);
        var root=before.get(session.heldSlot);
        return CarriedModules.read(root,NmsMenuData.read(root).profile().tier().modules);
    }

    record DiscView(UUID instance, long revision, ItemStack disc) { }

    DiscView portableDisc(Session session,Storage storage) {
        List<ItemStack> before=verified(session,storage);
        ItemStack root=before.get(session.heldSlot);
        NmsMenuData.Bag bag=NmsMenuData.read(root);
        return new DiscView(bag.instance(),bag.revision(),PortableDiscSlot.read(root,codec));
    }

    record DiscTransfer(Result transaction,String notice) {}
    DiscTransfer submitDisc(Session session,Storage storage,long revision,PortableDiscSlot.Change change,
                            BooleanSupplier permit) {
        try {
            if(!onMainThread())throw new Rejected(Refusal.WRONG_THREAD,"唱片专用槽操作必须在主线程。");
            if(change==null||permit==null)throw new Rejected(Refusal.INVALID_REQUEST,"缺少有效的唱片专用槽操作。");
            List<ItemStack> before=verified(session,storage);
            if(revision!=session.revision)throw new Rejected(Refusal.STALE,"背包已变化。");
            if(!permit.getAsBoolean())throw new Rejected(Refusal.INVALID_REQUEST,"此处不允许存取唱片专用槽。");
            PortableDiscSlot.Outcome drafted;
            try { drafted=PortableDiscSlot.plan(before,session.heldSlot,revision,change,codec); }
            catch(IllegalArgumentException rejected){throw new Rejected(Refusal.INVALID_REQUEST,message(rejected));}
            var next=drafted.next();
            var afterBag=validateState(drafted.root(),next,session.heldSlot);
            if(!afterBag.instance().equals(session.instance)||!afterBag.owner().equals(session.owner)
                    ||afterBag.revision()!=Math.incrementExact(revision))
                throw new Rejected(Refusal.UNEXPECTED,"唱片专用槽操作无法核验背包身份。");
            if(!permit.getAsBoolean()||!sameStacks(before,verified(session,storage)))
                throw new Rejected(Refusal.STALE,"物品或状态已变化，唱片专用槽未修改。");
            Result committed=commit(session,storage,before,next,1,afterBag.revision(),afterBag.slots());
            return new DiscTransfer(committed,committed.ok()?drafted.message():committed.detail());
        } catch(Rejected denied){
            return new DiscTransfer(failed(session,denied.refusal(),denied.detail()),denied.detail());
        } catch(RuntimeException|LinkageError unavailable) {
            return new DiscTransfer(failed(session,Refusal.UNEXPECTED,"无法安全完成唱片专用槽操作。"),"无法安全完成唱片专用槽操作。");
        }
    }

    record ModuleTransfer(Result transaction,String notice) {}
    ModuleTransfer submitModule(Session session,Storage storage,long revision,CarriedModules.Change change,
                                BooleanSupplier permit) {
        try {
            if(!onMainThread())throw new Rejected(Refusal.WRONG_THREAD,"模块操作必须在主线程。");
            List<ItemStack> before=verified(session,storage);
            if(revision!=session.revision)throw new Rejected(Refusal.STALE,"背包已变化。");
            if(!permit.getAsBoolean())throw new Rejected(Refusal.INVALID_REQUEST,"此处未授权该模块操作。");
            CarriedModules.Outcome drafted;
            try { drafted=CarriedModules.plan(before,session.heldSlot,revision,change); }
            catch(IllegalArgumentException rejected){throw new Rejected(Refusal.INVALID_REQUEST,message(rejected));}
            var next=drafted.next();
            var afterBag=validateState(drafted.root(),next,session.heldSlot);
            if(!afterBag.instance().equals(session.instance)||!afterBag.owner().equals(session.owner)
                    ||afterBag.revision()!=Math.incrementExact(revision))
                throw new Rejected(Refusal.UNEXPECTED,"模块操作无法核验背包身份。");
            if(!permit.getAsBoolean()||!sameStacks(before,verified(session,storage)))
                throw new Rejected(Refusal.STALE,"物品或权限已变化，模块未修改。");
            Result committed=commit(session,storage,before,next,change.toggle()==null?1:0,afterBag.revision(),afterBag.slots());
            return new ModuleTransfer(committed,committed.ok()?drafted.message():committed.detail());
        } catch(Rejected denied){
            return new ModuleTransfer(failed(session,denied.refusal(),denied.detail()),denied.detail());
        } catch(RuntimeException|LinkageError unavailable) {
            return new ModuleTransfer(failed(session,Refusal.UNEXPECTED,"无法安全完成模块操作。"),"无法安全完成模块操作。");
        }
    }

    /** Bin-addressed native gestures share one fenced transaction, never apply the event's proposed items. */
    Result gesture(Session session,Storage storage,cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture action,
                   MenuRules.Snapshot<ItemStack> shown,ItemStack expectedCursor){
        if(!onMainThread())return failed(session,Refusal.WRONG_THREAD,"");
        try{
            final int playerBase=cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture.PLAYER;
            var before=verified(session,storage);
            var state=NmsMenuData.snapshot(before,session.heldSlot,session.owner);
            var hand=detached(storage.cursor());
            if(shown==null||state.revision()!=shown.revision()||state.held()!=shown.held()
                    ||!sameStacks(before.subList(0,PLAYER_SLOTS),shown.player())||!ItemStack.matches(before.get(session.heldSlot),shown.root())||!sameStacks(state.bag(),shown.bag())
                    ||!ItemStack.matches(hand,expectedCursor))return failed(session,Refusal.STALE,"");
            var addrs=action.slots();
            var unique=new java.util.HashSet<>(addrs);
            if(addrs.isEmpty()||addrs.size()>81||unique.size()!=addrs.size())
                return failed(session,Refusal.INVALID_REQUEST,"");
            var after=new ArrayList<>(before);
            var contents=new ArrayList<>(state.bag());
            var profile=state.profile();
            for(int n:addrs)if(n<0 || (n>=contents.size()&&(n<playerBase||n>=playerBase+PLAYER_SLOTS))
                    ||n==playerBase+session.heldSlot || (n<playerBase&&profile.locked().contains(n)))
                return failed(session,Refusal.INVALID_REQUEST,"");
            java.util.function.IntFunction<ItemStack> get=n->n<playerBase?contents.get(n):after.get(n-playerBase);
            java.util.function.BiConsumer<Integer,ItemStack> set=(n,v)->{
                if(n<playerBase)contents.set(n,v);else after.set(n-playerBase,v);
            };
            var next=hand.copy();
            int changed=0;
            switch(action.kind()){
                case DRAG_ONE,DRAG_EVEN -> {
                    if(!acceptable(hand))return failed(session,Refusal.INVALID_REQUEST,"");
                    var targets=new ArrayList<Integer>();
                    var key=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(hand.getItem()).toString();
                    for(int n:addrs){
                        var old=get.apply(n);
                        var filter=n<playerBase?profile.remembered().get(n):null;
                        if((filter==null||filter.equals(key))
                                &&(old.isEmpty()||ItemStack.isSameItemSameComponents(old,hand)&&old.getCount()<hand.getMaxStackSize()))
                            targets.add(n);
                    }
                    if(targets.isEmpty())break;
                    int type=action.kind()==cn.bigblackdog.backpacks.menu.PaperMenuController.ChestGesture.Kind.DRAG_ONE?1:0;
                    int share=net.minecraft.world.inventory.AbstractContainerMenu.getQuickCraftPlaceCount(targets.size(),type,hand);
                    for(int n:targets){
                        var old=get.apply(n);
                        int delta=Math.min(Math.min(hand.getMaxStackSize()-old.getCount(),share),next.getCount());
                        if(delta<=0)continue;
                        set.accept(n,hand.copyWithCount(old.getCount()+delta));next.shrink(delta);changed+=delta;
                    }
                }
                case COLLECT -> {
                    if(!acceptable(hand))return failed(session,Refusal.INVALID_REQUEST,"");
                    for(int pass=0; pass<2;pass++)for(int n:addrs){
                        var old=get.apply(n);
                        if(old.isEmpty()||!ItemStack.isSameItemSameComponents(old,hand)
                                ||pass==0&&old.getCount()==old.getMaxStackSize())continue;
                        int take=Math.min(old.getCount(),next.getMaxStackSize()-next.getCount());
                        if(take<=0)continue;
                        set.accept(n,old.copyWithCount(old.getCount()-take));next.grow(take);changed+=take;
                    }
                }
                case SWAP -> {
                    int key=action.hotbar();
                    if(!hand.isEmpty()||addrs.size()!=1||key<0||key>=9||key==session.heldSlot)
                        return failed(session,Refusal.INVALID_REQUEST,"");
                    int n=addrs.getFirst();
                    var a=get.apply(n);var b=after.get(key);
                    if(n==playerBase+key||ItemStack.matches(a,b))break;
                    if(!a.isEmpty()&&!acceptable(a)||!b.isEmpty()&&!acceptable(b))return failed(session,Refusal.INVALID_REQUEST,"");
                    var filter=n<playerBase?profile.remembered().get(n):null;
                    if(filter!=null&&!b.isEmpty()&&!filter.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(b.getItem()).toString()))return failed(session,Refusal.INVALID_REQUEST,"");
                    set.accept(n,b.copy());after.set(key,a.copy());changed=Math.max(a.getCount(),b.getCount());
                }
            }
            if(changed==0)return new Result(true,null,"",0,state.revision(),state.bag());
            long rev=state.revision();
            if(!sameStacks(contents,state.bag()))after.set(session.heldSlot,NmsMenuData.reencode(before.get(session.heldSlot),rev=Math.incrementExact(rev),contents));
            var checked=validateState(after.get(session.heldSlot),after,session.heldSlot);
            if(!sameStacks(before,verified(session,storage))||!ItemStack.matches(storage.cursor(),hand))return failed(session,Refusal.STALE,"");
            return commit(session,storage,before,after,changed,rev,checked.slots(),hand,next);
        }catch(Rejected rejected){return failed(session,rejected.refusal(),rejected.detail());}
        catch(RuntimeException|LinkageError bad){return failed(session,Refusal.UNEXPECTED,message(bad));}
    }
    /** Ordinary chest clicks. The actual carried stack belongs to Paper, including on close. */
    Result cursor(Session session,Storage storage,long revision,MenuRules.Request req,boolean right,
                  ItemStack expected,ItemStack expectedCursor){
        if(!onMainThread())return failed(session,Refusal.WRONG_THREAD,"");
        try{
            var before=verified(session,storage);
            var state=NmsMenuData.snapshot(before,session.heldSlot,session.owner);
            var hand=detached(storage.cursor());
            boolean top=req.action()==MenuRules.Action.TAKE;
            int slot=req.slot();
            if(!top&&req.action()!=MenuRules.Action.DEPOSIT||slot<0||slot>=(top?state.bag().size():PLAYER_SLOTS)
                    ||(!top&&slot==session.heldSlot)||top&&state.profile().locked().contains(slot))
                return failed(session,Refusal.INVALID_REQUEST,"");
            var current=(top?state.bag():before).get(slot);
            if(session.revision!=revision||!ItemStack.matches(current,expected)||!ItemStack.matches(hand,expectedCursor))
                return failed(session,Refusal.STALE,"");
            if(!hand.isEmpty()&&!acceptable(hand)||!current.isEmpty()&&!acceptable(current))
                return failed(session,Refusal.INVALID_REQUEST,"");
            ItemStack put=current.copy(),next=hand.copy();
            int count;
            if(hand.isEmpty()){
                count=right?(current.getCount()+1)/2:current.getCount();
                next=put.split(count);
            }else if(current.isEmpty()||ItemStack.isSameItemSameComponents(current,hand)){
                count=Math.min(right?1:hand.getCount(),hand.getMaxStackSize()-current.getCount());
                if(count>0){put=hand.copyWithCount(current.getCount()+count);next.shrink(count);}
            }else{
                count=hand.getCount();put=hand.copy();next=current.copy();
            }
            if(count<=0)return new Result(true,null,"",0,revision,state.bag());
            var after=new ArrayList<>(before);
            long nextRevision=revision;
            if(top){
                var memory=state.profile().remembered().get(slot);
                if(memory!=null&&!put.isEmpty()&&!memory.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(put.getItem()).toString()))
                    return failed(session,Refusal.INVALID_REQUEST,"");
                var contents=new ArrayList<>(state.bag());contents.set(slot,put);
                nextRevision=Math.incrementExact(revision);
                after.set(session.heldSlot,NmsMenuData.reencode(before.get(session.heldSlot),nextRevision,contents));
            }else after.set(slot,put);
            var checked=validateState(after.get(session.heldSlot),after,session.heldSlot);
            if(!sameStacks(before,verified(session,storage))||!ItemStack.matches(storage.cursor(),hand))
                return failed(session,Refusal.STALE,"");
            return commit(session,storage,before,after,count,nextRevision,checked.slots(),hand,next);
        }catch(Rejected rejected){return failed(session,rejected.refusal(),rejected.detail());}
        catch(RuntimeException|LinkageError failure){return failed(session,Refusal.UNEXPECTED,message(failure));}
    }

    private Result commit(Session session, Storage storage, List<ItemStack> before,
                          List<ItemStack> after, int moved, long nextRevision,List<ItemStack> newBag) {
        return commit(session,storage,before,after,moved,nextRevision,newBag,null,null);
    }
    private Result commit(Session session, Storage storage, List<ItemStack> before,
                          List<ItemStack> after, int moved, long nextRevision,
                          List<ItemStack> newBag,ItemStack oldCursor,ItemStack newCursor) {
        // Include the separate PDC root in the same verified write/rollback set as all touched real slots.
        if(before.size()!=ledgerSize(session.heldSlot)||after.size()!=before.size())return failed(session,Refusal.INVALID_REQUEST,"");
        List<Integer> changed = new ArrayList<>();
        for (int slot = 0; slot < before.size(); slot++) {
            if (!ItemStack.matches(before.get(slot), after.get(slot))) changed.add(slot);
        }
        try {
            for (int slot : changed) storage.set(slot, detached(after.get(slot)));
            if(oldCursor!=null){
                storage.cursor(detached(newCursor));
                if(!ItemStack.matches(storage.cursor(),newCursor))throw new IllegalStateException("cursor");
            }
            for (int slot : changed) {
                if (!ItemStack.matches(storage.get(slot), after.get(slot))) {
                    throw new IllegalStateException("写入后读取不一致");
                }
            }
        } catch (RuntimeException | LinkageError failure) {
            boolean restored = true;
            if(oldCursor!=null){
                try{storage.cursor(detached(oldCursor));restored=ItemStack.matches(storage.cursor(),oldCursor);}
                catch(RuntimeException|LinkageError unavailable){restored=false;}
            }
            for (int i = changed.size() - 1; i >= 0; i--) {
                int slot = changed.get(i);
                try { storage.set(slot, detached(before.get(slot))); }
                catch (RuntimeException rollbackError) { restored = false; }
            }
            if (restored) {
                for (int slot : changed) {
                    try {
                        if (!ItemStack.matches(storage.get(slot), before.get(slot))) {
                            restored = false; break;
                        }
                    } catch (RuntimeException verifyError) { restored = false; break; }
                }
            }
            if (!restored) {
                quarantined.add(session.instance);
                deactivate(session);
                return new Result(false, Refusal.ROLLBACK_FAILED,
                        "写入失败且回滚不完整，已结束会话：" + message(failure),
                        0, session.revision, List.of());
            }
            return new Result(false, Refusal.WRITE_FAILED,
                    "写入失败，已完整回滚：" + message(failure), 0, session.revision, List.of());
        }
        session.revision = nextRevision;
        session.expectedRoot = after.get(session.heldSlot).copy();
        return new Result(true, null, "", moved, nextRevision, newBag.stream().map(ItemStack::copy).toList());
    }
}
