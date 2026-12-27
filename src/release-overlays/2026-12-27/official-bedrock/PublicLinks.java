import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.*;
class PublicLinks {
 static class Index implements AutoCloseable {
  ZipFile jar;Map<String,ClassModel> cache=new HashMap<>();
  Index(String file)throws IOException{jar=new ZipFile(file);}
  public void close()throws IOException{jar.close();}
  ClassModel model(String owner)throws IOException{
   if(cache.containsKey(owner))return cache.get(owner);
   var e=jar.getEntry(owner+".class");
   try(var in=e!=null?jar.getInputStream(e):owner.startsWith("java/")?ClassLoader.getPlatformClassLoader().getResourceAsStream(owner+".class"):null){
    var c=in==null?null:ClassFile.of().parse(in.readAllBytes());cache.put(owner,c);return c;
   }
  }
  boolean has(String owner,String name,String desc)throws IOException{
   var c=model(owner);if(c==null)return false;
   for(var m:c.methods())if(m.methodName().equalsString(name)&&m.methodType().equalsString(desc))return true;
   for(var f:c.fields())if(f.fieldName().equalsString(name)&&f.fieldType().equalsString(desc))return true;
   if(name.equals("<init>"))return false;
   for(var i:c.interfaces())if(has(i.asInternalName(),name,desc))return true;
   return c.superclass().isPresent()&&has(c.superclass().get().asInternalName(),name,desc);
  }
 }
 public static void main(String[] args)throws Exception{
 for(String base:List.of(args[1]+"/upstream1352.bin",args[1]+"/Geyser-Spigot.jar"))try(var idx=new Index(base)){
 for(String source:List.of(args[0],args[1]+"/craft-engine-geyser-extension-26.12.1.jar"))try(var jar=new ZipFile(source)){
  var refs=new TreeSet<String>();var missing=new TreeSet<String>();
  for(var e:Collections.list(jar.entries()))if(e.getName().endsWith(".class"))try(var in=jar.getInputStream(e)){
   var model=ClassFile.of().parse(in.readAllBytes());
   for(var t:model.constantPool()){
    if(t instanceof Utf8Entry u&&source.equals(args[0])&&u.stringValue().matches(".*org/geysermc/geyser/(?!api/).*"))throw new AssertionError("non API dependency");
    if(t instanceof MemberRefEntry r){
     String owner=r.owner().asInternalName(),n=r.name().stringValue(),d=r.type().stringValue();
     if(!owner.startsWith("org/geysermc/"))continue;
     if(refs.add(owner+"."+n+d)&&!idx.has(owner,n,d))missing.add(owner+"."+n+d);
    }
   }
  }
  System.out.println(base+" "+Path.of(source).getFileName()+" refs="+refs.size()+" missing="+missing.size());missing.forEach(System.out::println);
  if(source.equals(args[0])&&!missing.isEmpty())throw new AssertionError();
 }
 }
 }
}
