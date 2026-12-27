package cn.bigblackdog.backpacks.client;
import java.util.Set;

public final class VerifyView {
    private static int checks;
    public static class C {
        static final C I=new C();public Object local=new Object();public Opt opt=new Opt();public Object camera=local;
        public static C instance(){return I;}public Object cam(){return camera;}
    }
    public static class Opt { public Cam mode=new Cam();public Cam getType(){return mode;} }
    public static class Cam { public int value;public boolean first(){return value==0;} }
    public static class Display { public Object owner;public D shown=new D();public Object owner(){return owner;}public D shown(){return shown;} }
    public static class D { public Stack stored=new Stack();public Stack stack(){return stored;} }
    public static class Key{}
    public static final class DC { public static final Key KEY=new Key(); }
    public static final class Stack { public Model model=new Model(); public Object read(Key key){return key==DC.KEY?model:null;} }
    public static final class Model {public String ns="dogbackpacks", path="backpack/iron";public String ns(){return ns;}public String path(){return path;} }
    public static final class State {public Painter content=new Painter();}
    public static final class Painter {public int cleared;public void clear(){cleared++;}}
    static void must(boolean v,String msg){if(!v)throw new AssertionError(msg);checks++;}
    static String t(Class<?> c){return "L"+c.getName().replace('.','/')+";";}
    static String[] m(Class<?> c,String n,String d){return new String[]{c.getName(),n,d};}
    static String[][] mapping(){return new String[][]{
      m(C.class,"instance","()"+t(C.class)),m(C.class,"local",t(Object.class)),m(C.class,"cam","()"+t(Object.class)),m(C.class,"opt",t(Opt.class)),
      m(Opt.class,"getType","()"+t(Cam.class)),m(Cam.class,"first","()Z"),m(Display.class,"owner","()"+t(Object.class)),
      m(Display.class,"shown","()"+t(D.class)),m(D.class,"stack","()"+t(Stack.class)),m(DC.class,"KEY",t(Key.class)),
      m(Stack.class,"read","("+t(Key.class)+")"+t(Object.class)),m(Model.class,"ns","()"+t(String.class)),m(Model.class,"path","()"+t(String.class)),
      m(State.class,"content",t(Painter.class)),m(Painter.class,"clear","()V")};}
    public static void main(String[] a)throws Exception {
        int routed=ViewAbi.ROUTES.size();
        must(routed==17,"17 view versions");
        for(var v:ViewAbi.ROUTES.values()){
            must(ViewAbi.select(v.game(),v.javaVersion(),v.namespace())==v,"known route");
            must(ViewAbi.select(v.game(),v.javaVersion()-1,v.namespace())==null,"wrong JVM");
            must(ViewAbi.select(v.game(),v.javaVersion(),"named")==null,"wrong namespace");
            must(ClientVersion.printerGame(v.game(),25,true,true)==v.game().startsWith("26."),"printer is only pinned modern");
        }
        for(String alias:Set.of("1.21","1.21.1","1.22","26.4.2","26.3-pre1","unknown","26.10"))
            must(ViewAbi.select(alias,25,"official")==null&&!ClientVersion.printerGame(alias,25,true,true),"no guessed route");
        must(!ClientVersion.printerGame("26.4",21,true,true),"printer bytecode cannot load on 21");
        must(!ClientVersion.printerGame("26.4",25,false,true),"network API optional");
        must(!ClientVersion.printerGame("26.4",25,true,false),"old loader printer off");
        var dec=new ViewRuntime.Binding(mapping(),VerifyView.class.getClassLoader());
        var d=new Display();d.owner=C.I.local;
        for(var mode=0;mode<3;mode++) for(boolean self:new boolean[]{false,true}) for(boolean wears:new boolean[]{false,true}){
            C.I.opt.mode.value=mode;C.I.camera=self?C.I.local:new Object();
            d.owner=wears?C.I.local:new Object();
            for(var model: Set.of("backpack/leather","backpack/iron","backpack/netherite","backpack/outside","placed_leather","menu/icon")){
                for(var ns:Set.of("dogbackpacks","minecraft","other")){
                    d.shown.stored.model.path=model;d.shown.stored.model.ns=ns;
                    var expected=mode==0&&self&&wears&&ns.equals("dogbackpacks")&&Set.of("backpack/leather","backpack/iron","backpack/netherite").contains(model);
                    var st=new State();dec.tryHide(d,st);
                    must(dec.shouldHide(d)==expected,"pure decision "+model+" "+mode);
                    must(st.content.cleared==(expected?1:0),"exact render clear "+model);
                }
            }
        }
        must(!dec.shouldHide(new Object()),"other entities never culled");
        System.out.println("CLIENT_VIEW_AND_FEATURE_ROUTE_PASS checks="+checks);
    }
}
