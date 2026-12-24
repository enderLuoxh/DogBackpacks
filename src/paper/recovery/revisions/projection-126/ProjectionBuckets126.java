package cn.bigblackdog.backpacks.integration;
import java.util.*;
import java.util.function.Consumer;

/** Tick-thread-only world/chunk/site identity index. */
final class ProjectionBuckets126<S,V> {
 record Key(UUID world,int x,int z){}
 private final Map<UUID,Map<Key,Map<S,V>>> worlds=new HashMap<>();
 V get(Key k,S s){var w=worlds.get(k.world);var c=w==null?null:w.get(k);return c==null?null:c.get(s);}
 void put(Key k,S s,V v){worlds.computeIfAbsent(k.world,w->new HashMap<>()).computeIfAbsent(k,c->new HashMap<>()).put(s,v);}
 V remove(Key k,S s){
  var w=worlds.get(k.world);if(w==null)return null;
  var c=w.get(k);if(c==null)return null;
  var old=c.remove(s);if(c.isEmpty())w.remove(k);
  if(w.isEmpty())worlds.remove(k.world);return old;
 }
 void removeChunk(Key k,Consumer<V> dispose){
  var w=worlds.get(k.world);if(w==null)return;
  var c=w.remove(k);if(w.isEmpty())worlds.remove(k.world);
  if(c!=null)c.values().forEach(dispose);
 }
 void removeWorld(UUID id,Consumer<V> dispose){
  var w=worlds.remove(id);if(w!=null)for(var c:w.values())c.values().forEach(dispose);
 }
 void clear(Consumer<V> dispose){for(var w:List.copyOf(worlds.keySet()))removeWorld(w,dispose);}
}
