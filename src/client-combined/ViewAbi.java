package cn.bigblackdog.backpacks.client;

import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

record ViewAbi(String game,int javaVersion,String namespace,String mixin,String renderClass,String renderName,String renderDescriptor,String[][] bindings){
    static final Map<String,ViewAbi> ROUTES=load();
    private static Map<String,ViewAbi> load(){
        try(var stream=ViewAbi.class.getResourceAsStream("/dogbackpacks_client_view.tsv")){
            if(stream==null)return Map.of();
            var rows=new LinkedHashMap<String,ViewAbi>();
            var reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8));
            String line;
            while((line=reader.readLine())!=null){
                if(line.isBlank())continue;
                var f=line.split("\\t",-1);
                if(f.length!=7+15*3)throw new IOException("Invalid view table row");
                var b=new String[15][3];
                for(int i=0;i<15;i++)System.arraycopy(f,7+i*3,b[i],0,3);
                var route=new ViewAbi(f[0],Integer.parseInt(f[1]),f[2],f[3],f[4],f[5],f[6],b);
                if(rows.putIfAbsent(f[0],route)!=null)throw new IOException("Duplicate view route");
            }
            return Map.copyOf(rows);
        }catch(IOException|RuntimeException ex){
            System.err.println("[DogBackpacks client] View route table invalid; view left vanilla");
            return Map.of();
        }
    }
    static ViewAbi select(String game,int java,String namespace){
        var row=ROUTES.get(game);
        return row!=null&&java>=row.javaVersion()&&row.namespace().equals(namespace)?row:null;
    }
}
