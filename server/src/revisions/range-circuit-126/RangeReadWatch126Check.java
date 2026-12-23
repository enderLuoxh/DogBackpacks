package cn.bigblackdog.backpacks.integration;
final class RangeReadWatch126Check {
 static void check(boolean a){if(!a)throw new AssertionError();}
 public static void main(String[] ign){
   var w=new RangeReadWatch126();check(!w.blocking());
   w.start(10);check(!w.expire(209));check(w.finish(209));
   w.start(80);check(w.expire(280));check(w.blocking());check(!w.expire(680));
   try{w.start(281);throw new AssertionError("overlapping read accepted");}catch(IllegalStateException right){}
   check(!w.finish(281));check(!w.blocking());w.start(290);check(w.finish(291));
   w.start(1000);check(!w.finish(1200)); // callback precedes the watchdog poll
   w.start(Integer.MAX_VALUE-3);check(!w.expire(Integer.MIN_VALUE+180));check(w.expire(Integer.MIN_VALUE+196));check(!w.finish(Integer.MIN_VALUE+200));
   System.out.println("PASS early / timeout / single in-flight / stale callback / subsequent fresh proof / wrapped tick");
 }
}
