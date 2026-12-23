package cn.bigblackdog.backpacks.menu;
import java.util.*;
/** Frozen server/pack visual ABI, independent of items, identity or revision. Unrecognized shapes use vanilla. */
public final class GuiMasks {
    public static final int FIRST=0xE800; public static final List<Long> TABLE;
    public static long bits(int... cells){long b=0;for(int n:cells)b|=1L<<n;return b;}
    private static void variants(Set<Long>s,long fixed,int... available){
        for(int i=0;i<(1<<available.length);i++){long mask=fixed;for(int j=0;j<available.length;j++)if((i&(1<<j))!=0)mask|=1L<<available[j];s.add(mask);}
    }
    private static final Map<Long,Integer> INDEX;
    public static boolean settings(long m){long fixed=bits(12,30,32,53);return (m&fixed)==fixed&&(m&~(fixed|bits(14,16,34)))==0;}
    static{var s=new TreeSet<Long>();
        for(int rows=1;rows<=5;rows++){long bag=(1L<<(rows*9))-1;
            variants(s,bag|bits(48,49,50,53),45,46,47,51,52);
            variants(s,bag|bits(49,53),45,46);}
        variants(s,bits(10,29,33,53),14,20,22);
        variants(s,bits(53),10,13,19,20,21,22,23,24,25);
        s.add(bits(16,17,53));s.add(bits(49));
        for(long in:new long[]{bits(19,20,21),bits(10,11,12,19,20,21,28,29,30)})
            variants(s,in|bits(23,25,49,51),45,53);
        // Preserve every previous glyph number. New settings art is appended, never inserted into an existing atlas range.
        var stable=new ArrayList<>(s);var fresh=new TreeSet<Long>();variants(fresh,bits(12,30,32,53),14,16,34);
        for(var mask:fresh)if(!s.contains(mask))stable.add(mask);
        TABLE=List.copyOf(stable); if(FIRST+TABLE.size()>=0xF000)throw new IllegalStateException("oversized GUI catalog");
        var index=new HashMap<Long,Integer>();for(int i=0;i<TABLE.size();i++)index.put(TABLE.get(i),FIRST+i);INDEX=Map.copyOf(index);
    }
    public static int glyph(long mask){return INDEX.getOrDefault(mask,0);}
    public static boolean recipe(long mask){return (mask&bits(23,25,49,51))==bits(23,25,49,51)&&(mask&bits(48,50))==0;}
}
