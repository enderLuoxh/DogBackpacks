package cn.bigblackdog.backpacks.menu;
import java.util.*;
class MaskChecks{
 public static void main(String...a){int n=0;var used=new HashSet<Long>();for(var t:MenuRules.Tier.values()){
 var profile=new MenuRules.Profile(t,MenuRules.Color.UNDYED,Set.of(1),Map.of(0,"minecraft:stone"));
 var sn=new MenuRules.Snapshot<>(11,0,profile,Collections.nCopies(t.slots,""),Collections.nCopies(36,""));
 for(var mode:MenuScreen.Mode.values())for(var wear:MenuScreen.Wear.values())for(int p=0;p<2;p++)for(int r=0;r<2;r++)
 for(var tab:MenuScreen.Tab.values())for(int bits=0;bits<16;bits++){
 var ft=new MenuScreen.Features((bits&1)>0,(bits&2)>0,(bits&4)>0,(bits&8)>0,Map.of());
 var frame=MenuScreen.frame(new MenuScreen.State(tab,mode,p,MenuRules.Filter.ALL,r),sn,null,ft,wear);
 long m=GuiSkin.mask(frame);if(GuiMasks.glyph(m)==0)throw new AssertionError("missing "+t+"/"+tab+"/"+mode+"/"+p+"/"+r+"/"+bits+"/"+wear+" mask="+Long.toHexString(m));
 for(int i=0;i<54;i++){var c=frame.cells().get(i);boolean blocked=c.type()==MenuScreen.CellType.SPACE||c.type()==MenuScreen.CellType.OUT_OF_CAPACITY;if(blocked==((m&(1L<<i))!=0))throw new AssertionError("slot invariant");}
 n++;used.add(m);
 }}System.out.println(n+" integrated .31 frame permutations (6 tiers, 5 screens, 3 modes, 6 wear states, 2 storage and 2 recipe pages, 16 feature flags); checks for every visible/hidden slot, "+used.size()+" distinct layouts actually visited.");
 for(int mods=0;mods<128;mods++){var ins=new HashMap<Integer,String>();for(int j=0;j<7;j++)if((mods&(1<<j))!=0)ins.put(j,"item");for(var t:MenuRules.Tier.values()){var sn=new MenuRules.Snapshot<>(11,0,new MenuRules.Profile(t,MenuRules.Color.UNDYED,Set.of(),Map.of()),Collections.nCopies(t.slots,""),Collections.nCopies(36,""));var f=MenuScreen.frame(new MenuScreen.State(MenuScreen.Tab.EXTRAS,MenuScreen.Mode.NORMAL,0,MenuRules.Filter.ALL),sn,null,new MenuScreen.Features(false,true,true,false,ins),MenuScreen.Wear.NONE);if(GuiMasks.glyph(GuiSkin.mask(f))==0)throw new AssertionError();}}
 if(GuiMasks.glyph(1L)!=0)throw new AssertionError("Unknown future layouts must remain vanilla");System.out.println("GUI_MASKS_OK checks=768 Sparse modules: 768/768; unexpected future layouts fall back to vanilla="+(GuiMasks.glyph(1L)==0));}
}
