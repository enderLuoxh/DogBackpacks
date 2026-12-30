package cn.bigblackdog.backpacks.unified;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

// No production packs or credentials: six synthetic definitions and a manifest.
final class ManifestRewriteChecks {
    static byte[] zip(Map<String,String> values)throws IOException {
        var bytes=new ByteArrayOutputStream();
        try(var z=new ZipOutputStream(bytes)){
            for(var item:values.entrySet()){
                z.putNextEntry(new ZipEntry(item.getKey()));
                z.write(item.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
    static Map<String,String> read(byte[] bytes)throws IOException {
        var values=new HashMap<String,String>();
        try(var in=new ZipInputStream(new ByteArrayInputStream(bytes))){
            for(ZipEntry entry;(entry=in.getNextEntry())!=null;)
                values.put(entry.getName(),new String(in.readAllBytes(),StandardCharsets.UTF_8));
        }
        return values;
    }
    static byte[] rewrite(Map<String,String> base,Map<String,String> own)throws IOException {
        var bytes=new ByteArrayOutputStream();
        UnifiedAttachables.rewrite(new ByteArrayInputStream(zip(base)),new ByteArrayInputStream(zip(own)),bytes);
        return bytes.toByteArray();
    }
    static String manifest(String uuid,String a,String b){
        return "{\"header\":{\"uuid\":\""+uuid+"\",\"version\":"+a+"},\"modules\":[{\"version\":"+b+"}]}";
    }
    static void bad(Map<String,String> b,Map<String,String> o,String value)throws Exception {
        b.put("manifest.json",value);
        try {rewrite(b,o);throw new AssertionError("Bad manifest accepted");}
        catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        var base=new HashMap<String,String>();
        var own=new HashMap<String,String>();
        var uuid=UnifiedAttachables.BASE_ID.toString();
        base.put("manifest.json",manifest(uuid,"[1,0,1]","[1,0,1]"));
        base.put("unrelated.txt","keep");
        for(String tier:UnifiedAttachables.OWN){
            String file=UnifiedAttachables.ROOT+tier+".attachable.json";
            base.put(file,"original");
            own.put(file,"replaced");
        }
        var result=read(rewrite(base,own));
        if(!result.get("manifest.json").equals(manifest(uuid,"[1,0,3]","[1,0,3]")))throw new AssertionError("manifest");
        if(!result.get("unrelated.txt").equals("keep")||result.size()!=base.size())throw new AssertionError("unrelated");
        for(String file:own.keySet())if(!result.get(file).equals("replaced"))throw new AssertionError(file);
        bad(base,own,manifest(uuid,"[1,0,0]","[1,0,0]"));
        bad(base,own,manifest(uuid,"[1,0,1]","[1,0,0]"));
        bad(base,own,manifest("wrong","[1,0,1]","[1,0,1]"));
        bad(base,own,manifest(uuid,"[1,0,1]","[1,0,1]").replace("]}",",{\"version\":[1,0,1]}]}"));
        System.out.println("PASS 1.0.1 -> 1.0.3, six definitions, unrelated entries and four rejects");
    }
}