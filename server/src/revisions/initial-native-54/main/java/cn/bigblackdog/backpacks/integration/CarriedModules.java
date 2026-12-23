package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** Module tokens use one exact canonical stack, so installing/returning preserves the whole item. */
final class CarriedModules {
    static final String INSTALLED="dogbackpacks_carried_v1", TOKEN="dogbackpacks_carried_token_v1";
    enum Kind {
        MAGNET("磁铁升级","dogbackpacks.integration.magnet"),
        PICKUP("拾取升级","dogbackpacks.integration.pickup");
        final String label,permission;
        Kind(String label,String permission){this.label=label;this.permission=permission;}
    }
    record Entry(Kind kind,boolean enabled){Entry{Objects.requireNonNull(kind);}}
    record Outcome(ItemStack root,List<ItemStack> next,String message) {}
    record Change(int index,int source,ItemStack expected,Kind toggle) {
        static Change install(int index,int source,ItemStack exact){return new Change(index,source,exact.copy(),null);}
        static Change remove(int index){return new Change(index,-1,ItemStack.EMPTY,null);}
        static Change toggle(Kind kind){return new Change(-1,-1,ItemStack.EMPTY,kind);}
    }
    private CarriedModules(){}
    static ItemStack token(Kind kind) {
        ItemStack item=new ItemStack(kind==Kind.MAGNET?Items.AMETHYST_SHARD:Items.PRISMARINE_SHARD,1);
        item.set(DataComponents.MAX_STACK_SIZE,1);
        item.set(DataComponents.CUSTOM_NAME,Component.literal(kind.label).withStyle(net.minecraft.network.chat.Style.EMPTY.withItalic(false)));
        var data=new CompoundTag();data.putString(TOKEN,kind.name());
        item.set(DataComponents.CUSTOM_DATA,CustomData.of(data));return item;
    }
    static boolean tokenMarker(ItemStack stack) {
        return stack!=null&&!stack.isEmpty()&&stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().contains(TOKEN);
    }
    static Kind canonical(ItemStack x) {
        if (!tokenMarker(x) || x.getCount()!=1) return null;
        try {
            Kind kind=Kind.valueOf(x.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY)
                    .copyTag().getStringOr(TOKEN,""));
            var expected=token(kind);
            if(ItemStack.matches(x,expected))return kind;
            // Accept only exact .7 issues alongside canonical current tokens.
            expected.set(DataComponents.CUSTOM_NAME,Component.literal(kind==Kind.MAGNET?"磁铁模块":"普通拾取模块"));
            return ItemStack.matches(x,expected)?kind:null;
        } catch(RuntimeException invalid){return null;}
    }
    static Map<Integer,Entry> read(ItemStack root,int moduleCap) {
        CompoundTag raw=root.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(!raw.contains(INSTALLED)) return Map.of();
        CompoundTag config=raw.getCompound(INSTALLED).orElseThrow();
        if(config.keySet().size()>moduleCap) throw new IllegalArgumentException("模块超出档位");
        Map<Integer,Entry> entries=new HashMap<>();var types=new HashSet<Kind>();
        for(String key:config.keySet()){
            int i=Integer.parseInt(key);
            if(i<0||i>=moduleCap||!Integer.toString(i).equals(key)) throw new IllegalArgumentException("无效模块槽");
            CompoundTag value=config.getCompound(key).orElseThrow();
            if(value.keySet().size()!=2||!(value.get("on") instanceof IntTag)) throw new IllegalArgumentException("无效模块标记");
            Kind kind=Kind.valueOf(value.getStringOr("kind",""));
            int on=value.getIntOr("on",-1);
            if(on<0||on>1||!types.add(kind)) throw new IllegalArgumentException("重复或无效模块");
            entries.put(i,new Entry(kind,on==1));
        }
        return Map.copyOf(entries);
    }
    static boolean active(ItemStack root,UUID owner,Kind type){
        if(!NmsMenuData.mightBeBackpack(root))return false;
        NmsMenuData.Bag bag=NmsMenuData.read(root);
        return owner!=null&&isOn(read(root,bag.profile().tier().modules),type);
    }
    static boolean isOn(Map<Integer,Entry> entries,Kind type){
        return entries.values().stream().anyMatch(x->x.kind()==type&&x.enabled());
    }
    static Outcome plan(List<ItemStack> before,int held,long revision,Change c) {
        Objects.requireNonNull(c);
        if(before.size()!=BackpackEngine.ledgerSize(held)||held<0||(held>=9&&held!=BackpackEngine.PLAYER_SLOTS)) throw new IllegalArgumentException("无效主手");
        ItemStack root=before.get(held);
        NmsMenuData.Bag bag=NmsMenuData.read(root);
        if(bag.revision()!=revision)throw new IllegalArgumentException("背包已变化");
        var modules=new HashMap<>(read(root,bag.profile().tier().modules));
        var next=before.stream().map(ItemStack::copy).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        String note;
        if(c.toggle()!=null){
            var wanted=modules.entrySet().stream().filter(e->e.getValue().kind()==c.toggle()).findFirst()
                    .orElseThrow(()->new IllegalArgumentException("请先安装"+c.toggle().label+"。"));
            boolean on=!wanted.getValue().enabled();modules.put(wanted.getKey(),new Entry(c.toggle(),on));
            note=c.toggle().label+(on?"已开启。":"已关闭。");
        } else {
            if(c.index()<0||c.index()>=bag.profile().tier().modules)throw new IllegalArgumentException("模块槽未解锁。");
            Entry old=modules.get(c.index());
            if(c.source()>=0){
                if(old!=null||c.source()==held||c.source()>=36)throw new IllegalArgumentException("目标模块槽或来源无效。");
                ItemStack offered=before.get(c.source());
                if(!ItemStack.matches(offered,c.expected()))throw new IllegalArgumentException("模块来源槽已变化。");
                Kind kind=canonical(offered);
                if(kind==null)throw new IllegalArgumentException("请选择一张原样的背包模块。");
                if(modules.values().stream().anyMatch(e->e.kind()==kind))throw new IllegalArgumentException("该模块已经装过。");
                modules.put(c.index(),new Entry(kind,false));
                next.set(c.source(),ItemStack.EMPTY); note=kind.label+"已安装，默认关闭。";
            }else{
                if(old==null)throw new IllegalArgumentException("该槽没有已安装的模块。");
                int found=-1;
                for(int i=0;i<36;i++)if(i!=held&&before.get(i).isEmpty()){found=i;break;}
                if(found<0)throw new IllegalArgumentException("物品栏没有空位，模块未卸下。");
                next.set(found,token(old.kind()));modules.remove(c.index()); note=old.kind().label+"已原样退回物品栏。";
            }
        }
        ItemStack encoded=NmsMenuData.reencode(root,Math.incrementExact(revision),bag.slots());
        CompoundTag wrap=encoded.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if(modules.isEmpty()) wrap.remove(INSTALLED);
        else{
            CompoundTag packed=new CompoundTag();
            modules.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e->{
                CompoundTag tag=new CompoundTag();tag.putString("kind",e.getValue().kind().name());tag.putInt("on",e.getValue().enabled()?1:0);
                packed.put(Integer.toString(e.getKey()),tag);
            });
            wrap.put(INSTALLED,packed);
        }
        encoded.set(DataComponents.CUSTOM_DATA,CustomData.of(wrap));next.set(held,encoded);
        return new Outcome(encoded,List.copyOf(next),note);
    }
}
