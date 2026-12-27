import java.util.*;
import java.io.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.SecretKeySpec;
public class Epoch173 {
 record Holder(UUID epoch, UUID instance, UUID owner, String tier, int revision) {}
 static byte[] issue(byte[] key, Holder v) throws Exception {
  if(v.revision()!=0)throw new IllegalArgumentException();
  var buf=new ByteArrayOutputStream();
  try(var out=new DataOutputStream(buf)){
   out.writeUTF("DOGBACKPACKS_SYNTHETIC_EPOCH173");
   for(var x:List.of(v.epoch(),v.instance(),v.owner())){out.writeLong(x.getMostSignificantBits());out.writeLong(x.getLeastSignificantBits());}
   out.writeUTF(v.tier());out.writeInt(v.revision());
  }
  Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(key,"HmacSHA256"));return m.doFinal(buf.toByteArray());
 }
 static boolean verify(byte[] key,UUID epoch,Holder v,boolean exactPristine,byte[] supplied)throws Exception {
  return v.epoch.equals(epoch)&&v.revision==0&&exactPristine&&supplied!=null&&supplied.length==32&&
    MessageDigest.isEqual(issue(key,v),supplied);
 }
 public static void main(String[] args)throws Exception{
  var key=new byte[32];new SecureRandom().nextBytes(key);
  var epoch=UUID.randomUUID();var owner=UUID.randomUUID();var id=UUID.randomUUID();
  var preview=new Holder(epoch,id,owner,"LEATHER",0);
  var sameCraftedObject=new Holder(epoch,id,owner,"LEATHER",0);
  var other=new Holder(epoch,UUID.randomUUID(),owner,"LEATHER",0);
  var signed=issue(key,preview);
  if(!verify(key,epoch,sameCraftedObject,true,signed))throw new AssertionError("strict expected equality");
  if(!verify(key,epoch,preview,true,signed))throw new AssertionError("preview and terminal unexpectedly distinguishable");
  if(verify(key,epoch,other,true,signed)||verify(key,epoch,preview,false,signed)||
     verify(key,UUID.randomUUID(),preview,true,signed)||verify(key,epoch,preview,true,null)||
     verify(key,epoch,new Holder(epoch,id,owner,"COPPER",0),true,signed)||
     verify(key,epoch,new Holder(epoch,id,UUID.randomUUID(),"LEATHER",0),true,signed))throw new AssertionError("wrong binding accepted");
  System.out.println("EPOCH173_BINDING_PASS_BUT_PREVIEW_EQUALS_TERMINAL");
 }
}
