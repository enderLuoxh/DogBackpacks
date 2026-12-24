package cn.bigblackdog.backpacks.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class MenuScreen {
    public static final int SIZE = 54, PAGE = 45, MODULE_START = 19, MODULE_MAX = 7;
    public enum Mode { NORMAL, LOCK, MEMORY }
    public enum Tab { BAG, TOOLS, UPGRADE, EXTRAS, RECORDS }
    public enum Control {
        PREV, NEXT, SORT, STORE, RESTOCK, LOCK, MEMORY, TOOLS,
        FILTER, BACK, UPGRADE, END_EDIT, MODE_HELP,
        EXTRAS, MODULE_SLOT, MAGNET, AUTO_PICKUP, RECORDS, RECORD, RECORD_SLOT,
        UPGRADE_PRIMARY, UPGRADE_SECONDARY, PROMOTE_PRIMARY, PROMOTE_SECONDARY, GUIDE_BAG, GUIDE_EMPTY, GUIDE_ARROW,
        GUIDE_TEMPLATE, GUIDE_COPPER, GUIDE_IRON, GUIDE_GOLD, GUIDE_DIAMOND, GUIDE_NETHERITE,
        WEAR_SELECT, WEAR_REMOVE, WEAR_GUIDE, FUSED_GUIDE, SPLIT_FIRST
    }
    public enum Wear { NONE, SELECT, REMOVE, GUIDE, FUSED, FUSED_WORN }
    public enum CellType { SPACE, BAG, LOCKED, MEMORY, OUT_OF_CAPACITY, CONTROL }
    public record State(Tab tab, Mode mode, int page, MenuRules.Filter filter, int recipePage) {
        public State(Tab tab,Mode mode,int page,MenuRules.Filter filter) {this(tab,mode,page,filter,0);}
        public State {
            Objects.requireNonNull(tab); Objects.requireNonNull(mode); Objects.requireNonNull(filter);
            if (page < 0 || recipePage < 0) throw new IllegalArgumentException("page");
        }
        public static State initial() { return new State(Tab.BAG, Mode.NORMAL, 0, MenuRules.Filter.ALL); }
    }
    public record Cell(CellType type, int bag, Control control, String text) {}
    public record Frame(State state, long revision, List<Cell> cells, int totalPages, boolean extras) {
        public Frame { cells=List.copyOf(cells); if(cells.size()!=SIZE) throw new IllegalArgumentException("inventory size"); }
    }
    public record Dispatch(State state, MenuRules.Request request, Control extra, int moduleIndex) {
        public Dispatch(State state,MenuRules.Request request,Control extra) {this(state,request,extra,-1);}
        public boolean hasAction() { return request != null || extra != null; }
    }

    public record Features(boolean record, boolean magnet, boolean pickup, boolean install, Map<Integer,String> installed) {
        public static final Features NONE=new Features(false,false,false,false,Map.of());
        public Features { installed=Map.copyOf(installed); }
        public boolean hasModules(){return magnet||pickup||install||!installed.isEmpty();}
        public boolean permits(Control action,int moduleIndex) {
            return switch(action){
                case RECORD,RECORD_SLOT -> record;
                case MAGNET -> magnet;
                case AUTO_PICKUP -> pickup;
                case MODULE_SLOT -> install||installed.containsKey(moduleIndex);
                default -> false;
            };
        }
    }

    private MenuScreen() {}

    public static <T> Frame frame(State state, MenuRules.Snapshot<T> bag, MenuRules<T> rules, boolean extras) {
        return frame(state,bag,rules,extras?new Features(true,true,true,true,Map.of()):Features.NONE);
    }

    public static <T> Frame frame(State state, MenuRules.Snapshot<T> bag, MenuRules<T> rules, Features features) {
        return frame(state,bag,rules,features,Wear.NONE);
    }
    public static <T> Frame frame(State state, MenuRules.Snapshot<T> bag, MenuRules<T> rules, Features features,Wear wear) {
        if(state.tab==Tab.RECORDS&&!features.record)state=tab(state,Tab.BAG);
        if(state.tab==Tab.EXTRAS&&!features.hasModules())state=tab(state,Tab.TOOLS);
        var cells = new ArrayList<Cell>(SIZE);
        for (int i=0;i<SIZE;i++) cells.add(new Cell(CellType.SPACE,-1,null,""));
        var profile = bag.profile();
        int pages=1;
        if (state.tab == Tab.BAG) {
            pages = Math.max(1,(bag.bag().size()+PAGE-1)/PAGE);
            if (state.page >= pages) state = withPage(state,pages-1);
            for (int i=0;i<PAGE;i++) {
                int offset = state.page*PAGE + i;
                if (offset >= bag.bag().size()) {
                    cells.set(i,new Cell(CellType.OUT_OF_CAPACITY,-1,null,"未解锁"));
                    continue;
                }
                int p = offset;
                CellType type = profile.locked().contains(p) ? CellType.LOCKED
                    : profile.remembered().containsKey(p) ? CellType.MEMORY : CellType.BAG;
                cells.set(i,new Cell(type,p,null,profile.remembered().getOrDefault(p,"")));
            }
            if (state.page > 0) button(cells,45,Control.PREV,"上一页");
            if (state.page+1 < pages) button(cells,46,Control.NEXT,"下一页");
            if(state.mode==Mode.NORMAL){
                if(features.record)button(cells,47,Control.RECORDS,"随身唱片");
                button(cells,48,Control.SORT,"整理背包");
                button(cells,49,Control.STORE,"批量存入背包");
                button(cells,50,Control.RESTOCK,"补满物品栏同类");
                if(wear==Wear.SELECT)button(cells,51,Control.WEAR_SELECT,"背上背包");
                if(wear==Wear.REMOVE)button(cells,51,Control.WEAR_REMOVE,"取下背包");

                if(wear==Wear.FUSED_WORN)button(cells,51,Control.WEAR_REMOVE,"取下胸甲和背包");


                if(!features.installed().isEmpty())button(cells,52,Control.EXTRAS,"已装升级");
                button(cells,53,Control.TOOLS,"背包设置");
            }else{
                button(cells,49,Control.MODE_HELP,state.mode==Mode.LOCK
                    ?"固定格子：点格子固定或取消":"记住物品：点已有物品的格子");
                button(cells,53,Control.END_EDIT,"完成编辑，回到背包");
            }
        } else if (state.tab == Tab.TOOLS) {
            button(cells,12,Control.FILTER,"批量筛选：" + filterLabel(state.filter));
            if (!CapacityRecipes.from(profile.tier()).isEmpty()) button(cells,14,Control.UPGRADE,"升级背包");
            if(wear==Wear.SELECT)button(cells,16,Control.WEAR_SELECT,"穿上背包");
            if(wear==Wear.REMOVE)button(cells,16,Control.WEAR_REMOVE,"取下背包");
            if(wear==Wear.GUIDE)button(cells,16,Control.WEAR_GUIDE,"背包怎么穿？");
            if(wear==Wear.FUSED_WORN)button(cells,16,Control.WEAR_REMOVE,"取下胸甲和背包");
            if(wear==Wear.FUSED)button(cells,16,Control.FUSED_GUIDE,"已与胸甲合成");
            if(features.hasModules())button(cells,34,Control.EXTRAS,"背包模块");
            button(cells,30,Control.LOCK,"整理时固定格子");
            button(cells,32,Control.MEMORY,"为同类物品预留格子");
            button(cells,53,Control.BACK,"返回背包");
        } else if (state.tab == Tab.EXTRAS) {
            for (int idx=0;idx<profile.tier().modules;idx++) {
                int raw=MODULE_START+idx;
                if(features.installed.containsKey(idx))button(cells,raw,Control.MODULE_SLOT,
                    "取下"+features.installed.get(idx));
                else if(features.install)button(cells,raw,Control.MODULE_SLOT,"安装模块 "+(idx+1));
            }
            if(features.magnet)button(cells,10,Control.MAGNET,"磁铁开关");
            if(features.pickup)button(cells,13,Control.AUTO_PICKUP,"自动拾取开关");
            button(cells,53,Control.BACK,"返回设置");
        } else if (state.tab == Tab.RECORDS) {
            button(cells,16,Control.RECORD,"播放 / 停止");
            button(cells,17,Control.RECORD_SLOT,"放入唱片");
            button(cells,53,Control.BACK,"返回背包");
        } else if(state.tab==Tab.UPGRADE){
            var routes=CapacityRecipes.from(profile.tier());
            pages=Math.max(1,routes.size());
            int index=Math.min(state.recipePage(),pages-1);
            if(index!=state.recipePage())state=withRecipePage(state,index);
            if(!routes.isEmpty())guide(cells,routes.get(index),index);
            if(!routes.isEmpty()&&(wear==Wear.FUSED||wear==Wear.FUSED_WORN))button(cells,51,Control.SPLIT_FIRST,"先拆分胸甲，再升级背包");
            if(index>0)button(cells,45,Control.PREV,"上一条："+CapacityRecipes.bagName(routes.get(index-1).to));
            button(cells,49,Control.BACK,"返回背包");
            if(index+1<routes.size())button(cells,53,Control.NEXT,"下一条："+CapacityRecipes.bagName(routes.get(index+1).to));
        } else {
            throw new IllegalStateException("unknown backpack screen");
        }
        return new Frame(state,bag.revision(),cells,pages,features.record||features.hasModules());
    }

    private static void guide(List<Cell> cells,CapacityRecipes route,int index){
        // 3x3 craft grid or three smithing slots -> arrow -> result. Paying is a separate bottom action.
        int origin=route.smithing()?19:10;
        button(cells,23,Control.GUIDE_ARROW,route.smithing()?"锻造台 →":"工作台 →");
        button(cells,25,index==0?Control.UPGRADE_PRIMARY:Control.UPGRADE_SECONDARY,
            (route.smithing()?"锻造结果：":"合成结果：")+CapacityRecipes.bagName(route.to));
        button(cells,51,index==0?Control.PROMOTE_PRIMARY:Control.PROMOTE_SECONDARY,
            "直接升级为"+CapacityRecipes.bagName(route.to)+"（消耗 "+route.cost()+"）");
        for(int row=0;row<route.rows.size();row++)for(int col=0;col<3;col++){
            char key=route.rows.get(row).charAt(col);
            var control=switch(key){
                case 'B'->Control.GUIDE_BAG;
                case 'T'->Control.GUIDE_TEMPLATE;
                case 'X'->switch(route.to){
                    case COPPER->Control.GUIDE_COPPER;case IRON->Control.GUIDE_IRON;
                    case GOLD->Control.GUIDE_GOLD;case DIAMOND->Control.GUIDE_DIAMOND;
                    case NETHERITE->Control.GUIDE_NETHERITE;
                    default->throw new IllegalStateException("not an upgrade");
                };
                case ' '->Control.GUIDE_EMPTY;
                default->throw new IllegalStateException("unknown ingredient");
            };
            String text=switch(key){
                case 'B'->"自己的"+CapacityRecipes.bagName(route.from);
                case 'T'->"下界合金升级模板";
                case 'X'->route.material();
                default->"这里留空";
            };
            button(cells,origin+row*9+col,control,text);
        }
    }

    private static void button(List<Cell> cells,int p,Control control,String title) {
        cells.set(p,new Cell(CellType.CONTROL,-1,control,title));
    }
    private static String filterLabel(MenuRules.Filter f) {
        return switch (f) {case ALL -> "全部";case EXISTING -> "背包已有";case REMEMBERED -> "仅记忆物品";};
    }
    private static State withRecipePage(State s,int index) { return new State(s.tab,s.mode,s.page,s.filter,index); }
    private static State withPage(State s,int page) { return new State(s.tab,s.mode,page,s.filter); }
    private static State tab(State s,Tab tab) { return new State(tab,Mode.NORMAL,s.page,s.filter); }
    private static State mode(State s,Mode mode) { return new State(Tab.BAG,mode,s.page,s.filter); }
    private static Dispatch changed(State s) { return new Dispatch(s,null,null); }
    private static Dispatch use(State s,MenuRules.Action act,int slot,boolean single) {
        return new Dispatch(s,new MenuRules.Request(act,slot,single,s.filter,""),null);
    }

    /** The rendered frame, not the current page number, is the authoritative slot map. */
    public static Dispatch top(Frame frame,int raw,boolean acceptedClick) {
        State s=frame.state;
        if (!acceptedClick || raw<0 || raw>=SIZE) return changed(s);
        Cell c=frame.cells.get(raw);
        if (c.bag >= 0) {
            return switch(s.mode) {
                case LOCK -> use(s,MenuRules.Action.LOCK,c.bag,false);
                case MEMORY -> use(s,MenuRules.Action.REMEMBER,c.bag,false);
                case NORMAL -> c.type==CellType.LOCKED ? changed(s) : use(s,MenuRules.Action.TAKE,c.bag,false);
            };
        }
        if (c.control==null) return changed(s);
        return switch(c.control) {
            case PREV -> changed(s.tab==Tab.UPGRADE?withRecipePage(s,s.recipePage-1):withPage(s,s.page-1));
            case NEXT -> changed(s.tab==Tab.UPGRADE?withRecipePage(s,s.recipePage+1):withPage(s,s.page+1));
            case SORT -> use(s,MenuRules.Action.SORT,-1,false);
            case STORE -> use(s,MenuRules.Action.STORE_ALL,-1,false);
            case RESTOCK -> use(s,MenuRules.Action.RESTOCK,-1,false);
            case TOOLS -> changed(tab(s,Tab.TOOLS));
            case LOCK -> changed(mode(s,Mode.LOCK));
            case MEMORY -> changed(mode(s,Mode.MEMORY));
            case END_EDIT -> changed(tab(s,Tab.BAG));
            case MODE_HELP -> changed(s);
            case BACK -> changed(tab(s,s.tab==Tab.TOOLS||s.tab==Tab.RECORDS||s.tab==Tab.UPGRADE ? Tab.BAG : Tab.TOOLS));
            case FILTER -> changed(new State(s.tab,s.mode,s.page,
                    MenuRules.Filter.values()[(s.filter.ordinal()+1)%MenuRules.Filter.values().length]));
            case UPGRADE -> changed(tab(s,Tab.UPGRADE));
            case UPGRADE_PRIMARY,UPGRADE_SECONDARY,PROMOTE_PRIMARY,PROMOTE_SECONDARY,WEAR_SELECT,WEAR_REMOVE -> new Dispatch(s,null,c.control);
            case WEAR_GUIDE,FUSED_GUIDE,SPLIT_FIRST,GUIDE_BAG,GUIDE_EMPTY,GUIDE_ARROW,GUIDE_TEMPLATE,GUIDE_COPPER,GUIDE_IRON,
                 GUIDE_GOLD,GUIDE_DIAMOND,GUIDE_NETHERITE -> changed(s);
            case EXTRAS -> changed(tab(s,Tab.EXTRAS));
            case RECORDS -> changed(tab(s,Tab.RECORDS));
            case MODULE_SLOT -> new Dispatch(s,null,c.control,raw-MODULE_START);
            case MAGNET,AUTO_PICKUP,RECORD,RECORD_SLOT -> frame.extras ? new Dispatch(s,null,c.control) : changed(s);
        };
    }

    public static Dispatch bottom(Frame frame,int local,boolean acceptedClick) {
        State s=frame.state;
        if (!acceptedClick || local<0 || local>=MenuRules.PLAYER || s.mode!=Mode.NORMAL) return changed(s);
        return switch(s.tab) {
            case BAG -> use(s,MenuRules.Action.DEPOSIT,local,false);
            default -> changed(s);
        };
    }

    public static State after(Dispatch action, boolean accepted) {
        if (accepted && action.request!=null &&
                action.request.action()==MenuRules.Action.UPGRADE) {
            return tab(action.state,Tab.BAG);
        }
        return action.state;
    }
}
