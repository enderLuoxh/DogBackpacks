import java.nio.file.*;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

class SealCeIdentity {
    static final String H="org/geysermc/geyser/pack/ResourcePackHolder";
    static final String B="org/geysermc/geyser/session/MergedBedrockPack146";
    static final String U="org/geysermc/geyser/network/bedrock/UpstreamPacketHandler";
    static final String REQ="org/cloudburstmc/protocol/bedrock/packet/ResourcePackChunkRequestPacket";
    static void need(boolean r,String m){if(!r)throw new AssertionError(m);}
    static String sha(InputStream in)throws Exception {
      try(in){var digest=MessageDigest.getInstance("SHA-256"); var bytes=new byte[65536];for(int n;(n=in.read(bytes))!=-1;)digest.update(bytes,0,n);return HexFormat.of().withUpperCase().formatHex(digest.digest());}
    }
    static byte[] transform(byte[] in) {
      var reader=new ClassReader(in);var n=new ClassNode();reader.accept(n,0);
      int stage=0,chunk=0;
      for(var m:n.methods){
        boolean inStage=m.name.equals("sendPackDataInfo")&&m.desc.equals("(Ljava/lang/String;)V");
        boolean inChunk=m.name.equals("sendChunk")&&m.desc.equals("(L"+REQ+";)V");
        if(!inStage&&!inChunk)continue;
        for(var op:m.instructions.toArray()){
          if(!(op instanceof TypeInsnNode cast)||cast.getOpcode()!=Opcodes.CHECKCAST||!cast.desc.equals(H))continue;
          var il=new InsnList();
          if(inStage){
            il.add(new VarInsnNode(Opcodes.ALOAD,3));il.add(new InsnNode(Opcodes.ICONST_1));il.add(new InsnNode(Opcodes.AALOAD));
            stage++;
          }else{
            il.add(new VarInsnNode(Opcodes.ALOAD,1));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,REQ,"getPackVersion","()Ljava/lang/String;",false));
            chunk++;
          }
          il.add(new MethodInsnNode(Opcodes.INVOKESTATIC,B,"ceVersion","(L"+H+";Ljava/lang/String;)L"+H+";",false));
          m.instructions.insert(op,il);
        }
      }
      need(stage==1&&chunk==1,"exact Geyser seams "+stage+"/"+chunk);
      var w=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);n.accept(w);return w.toByteArray();
    }
    public static void main(String[] args)throws Exception {
      Path src=Path.of(args[0]), out=Path.of(args[1]), cl=Path.of(args[2]);
      String accepted="A6370FF9C9973104D133E8D4A48810B8F6DFCF904C2D3767388F56545C0DA00B";
      need(accepted.equals(sha(Files.newInputStream(src))),"exact baseline");
      var differing=Set.of(B+".class",U+".class");
      try(var zip=new ZipFile(src.toFile());var dst=new ZipOutputStream(Files.newOutputStream(out,StandardOpenOption.CREATE_NEW))){
        Set<String> done=new HashSet<>();
        for(var e:Collections.list(zip.entries())){
          String name=e.getName();var ce=new ZipEntry(name);
          ce.setTime(e.getTime());dst.putNextEntry(ce);
          try(var input=zip.getInputStream(e)){
            if(name.equals(B+".class")){dst.write(Files.readAllBytes(cl.resolve(name)));done.add(name);}
            else if(name.equals(U+".class")){dst.write(transform(input.readAllBytes()));done.add(name);}
            else if(name.equals(B+"$Witness.class")) {
              byte[] old=input.readAllBytes();
              need(Arrays.equals(old,Files.readAllBytes(cl.resolve(name))),"Witness unexpectedly changed");
              dst.write(old);
            } else input.transferTo(dst);
          }
          dst.closeEntry();
        }
        need(done.equals(differing),"check output deltas");
      }
      try(var a=new ZipFile(src.toFile());var b=new ZipFile(out.toFile())){
        need(a.size()==b.size(),"entry count");
        Set<String> diff=new HashSet<>();
        for(var e:Collections.list(a.entries())){
          var t=b.getEntry(e.getName());need(t!=null,"missing "+e.getName());
          if(!sha(a.getInputStream(e)).equals(sha(b.getInputStream(t))))diff.add(e.getName());
        }
        need(diff.equals(differing),"delta "+diff);
        System.out.println("CE_IDENTITY_ZIP_DELTAS="+diff+" SHA="+sha(Files.newInputStream(out)));
      }
    }
}
