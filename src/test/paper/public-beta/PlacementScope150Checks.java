package cn.bigblackdog.backpacks.integration;

/** Runs the native placement flow with controlled authorization outcomes. */
final class PlacementScope150Checks {
    private static final class Endpoint implements OriginalFlow56.Endpoint {
        OriginalFlow56.Appearance current=OriginalFlow56.Appearance.AIR;
        boolean body;
        int reservations, removals;
        public OriginalFlow56.Appearance appearance(){return current;}
        public boolean emptyBody(){return !body;}
        public boolean reserve(){body=true; return true;}
        public boolean bodyExact(){return body;}
        public boolean erase(){body=false; return true;}
        public boolean install(){reservations++; current=OriginalFlow56.Appearance.EXACT; return true;}
        public boolean remove(){removals++; current=OriginalFlow56.Appearance.AIR; return true;}
    }
    private static final class Hand implements OriginalFlow56.Hand {
        boolean consumed;
        public boolean exactRoot(){return !consumed;}
        public boolean consume(){consumed=true; return true;}
        public boolean empty(){return consumed;}
    }
    private static int checks;
    public static void main(String[] args) {
        test(false,true,true,"DENIED",0,0,1,false,false);
        test(true,false,true,"RESTORED",1,1,1,false,false);
        test(true,true,false,"RESTORED",1,1,2,false,false);
        test(true,true,true,"OK",1,0,2,true,true);
        System.out.println("PAPER150_PLACEMENT_SCOPE checks="+checks);
    }
    private static void test(boolean authorizedAtStart,boolean nativeEventAllows,boolean authStillValid,
                             String expected,int reserved,int rolledBack,int authCalls,boolean finalBody,boolean handDebit) {
        var endpoint=new Endpoint(); var hand=new Hand(); int[] calls={0}; int[] events={0};
        var phase=OriginalFlow56.place(endpoint,hand,()-> {
            boolean first=calls[0]++==0;
            check((endpoint.current==OriginalFlow56.Appearance.AIR)==first,"authorization before and after provisional write");
            check(!hand.consumed&&!endpoint.body,"authorization precedes permanent mutations");
            return first?authorizedAtStart:authStillValid;
        },()-> {
            events[0]++;
            check(endpoint.current==OriginalFlow56.Appearance.EXACT&&!hand.consumed&&!endpoint.body,
                "ordinary event sees provisional block but no committed bag");
            return nativeEventAllows;
        });
        check(phase.name().equals(expected),"phase "+phase+" expected "+expected);
        check(endpoint.reservations==reserved&&endpoint.removals==rolledBack,"temporary block properly unwound");
        check(calls[0]==authCalls&&events[0]==reserved,"ordering, no duplicate event");
        check(endpoint.body==finalBody&&hand.consumed==handDebit,"bag and hand conserved");
        check((endpoint.current==OriginalFlow56.Appearance.EXACT)==finalBody,"appearance matches storage");
    }
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label); checks++;}
}
