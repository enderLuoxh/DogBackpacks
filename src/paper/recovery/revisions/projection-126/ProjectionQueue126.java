package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.function.*;

/** Per-loaded-chunk coalescing and fair root-thread re-discovery without spawning per chunk tasks. */
final class ProjectionQueue126<A,C,K> {
 static final int CHUNKS_PER_TICK=24, KEYS_PER_TICK=128, KEYS_PER_CHUNK=16, MODELS_PER_TICK=16;
 private static final class Scan<C,K>{final C chunk;Iterator<K> keys;Scan(C chunk){this.chunk=chunk;}}
 private final LinkedHashMap<A,Scan<C,K>> queue=new LinkedHashMap<>();
 boolean isEmpty(){return queue.isEmpty();}
 void add(A key,C chunk){if(!queue.containsKey(key))queue.put(key,new Scan<>(chunk));}
 void remove(A key){queue.remove(key);}
 void removeIf(Predicate<A> predicate){queue.keySet().removeIf(predicate);}
 void clear(){queue.clear();}
 void drain(Predicate<C> valid,Function<C,Iterator<K>> entries,BiPredicate<C,K> inspect){
   int keys=KEYS_PER_TICK, models=MODELS_PER_TICK, chunks=Math.min(CHUNKS_PER_TICK,queue.size());
   while(!queue.isEmpty()&&chunks-->0&&keys>0&&models>0){
     var front=queue.firstEntry();var k=front.getKey();var scan=front.getValue();var c=scan.chunk;
     queue.putLast(k,scan);
     try{
      if(!valid.test(c)){queue.remove(k,scan);continue;}
      if(scan.keys==null)scan.keys=entries.apply(c);
      for(int remaining=KEYS_PER_CHUNK;remaining>0&&keys>0&&models>0&&queue.get(k)==scan&&scan.keys.hasNext();remaining--){
       --keys;if(inspect.test(c,scan.keys.next()))--models;
      }
      if(!scan.keys.hasNext())queue.remove(k,scan);
     }catch(RuntimeException|LinkageError unavailable){queue.remove(k,scan);}
   }
 }
}
