package cn.bigblackdog.backpacks.integration;
/** Owner-tick circuit breaker. Expiration does not cancel or retire the outstanding native read. */
final class RangeReadWatch126 {
 private int start;
 private boolean waiting, late;
 void start(int now){if(waiting)throw new IllegalStateException("native read already active");waiting=true;late=false;start=now;}
 boolean expire(int now){if(!waiting||late||Integer.toUnsignedLong(now-start)<200)return false;late=true;return true;}
 boolean blocking(){return waiting&&late;}
 boolean finish(int now){expire(now);if(!waiting)throw new IllegalStateException("no native read");boolean stale=late;waiting=false;late=false;return !stale;}
}


