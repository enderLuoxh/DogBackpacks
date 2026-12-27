package cn.bigblackdog.backpacks.integration;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.minecraft.world.item.ItemStack;
import java.sql.*;
import java.util.*;

/** Ephemeral live-readback evidence is NOT reused after restart. Persisted receipts
 * carry only source/site and participant fingerprints; "roots" owns the one balance. */
final class NativeCuts {
    record Key(String id,long rev,String hash){}
    record Ticket(String token,String id,long rev,byte[] prior,byte[] post){}
    enum Recovery { NONE, UNRELATED, UNDISPATCHED_ABORTED, DURABLY_APPLIED, AMBIGUOUS }
    private static final Map<MenuJournal,Ticket> active=Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Key,Boolean> hot=Collections.synchronizedMap(new LinkedHashMap<>(256,.75f,true){
        protected boolean removeEldestEntry(Map.Entry<Key,Boolean> eldest){return size()>8192;}
    });
    static boolean seenInThisProcess(String id,long rev,byte[] hash){return hot.get(new Key(id,rev,HexFormat.of().formatHex(hash)))!=null;}
    static void schema(Connection c)throws SQLException{
        try(var s=c.createStatement()){s.execute("CREATE TABLE IF NOT EXISTS native_receipt_v3(token TEXT PRIMARY KEY,id TEXT NOT NULL,rev INTEGER NOT NULL,prev BLOB NOT NULL,next BLOB NOT NULL,origin TEXT NOT NULL,peer_mask INTEGER NOT NULL,peer_before BLOB,peer_after BLOB NOT NULL,phase INTEGER NOT NULL)");s.execute("CREATE INDEX IF NOT EXISTS native_lookup_v3 ON native_receipt_v3(id,rev,origin)");}
    }
    static Ticket prepare(MenuJournal journal,BackpackNbt codec,ItemStack before,ItemStack after,String origin,List<ItemStack> peers0,List<ItemStack> peers1)throws Exception{
        var b=NmsMenuData.read(before);String id=b.instance().toString();byte[] a=FirstUseReferences.digest(codec,before),z=FirstUseReferences.digest(codec,after);
        try(var c=FirstUseReferences.existing()){
            c.setAutoCommit(false);try{
                String token;
                try(var s=c.prepareStatement("SELECT ticket,current_image,proposal FROM roots WHERE id=?")){
                    s.setString(1,id);try(var r=s.executeQuery()){
                        if(!r.next()||(token=r.getString(1))==null||!ItemStack.matches(before,FirstUseReferences.decode(codec,r.getBytes(2)))||!ItemStack.matches(after,FirstUseReferences.decode(codec,r.getBytes(3))))throw new IllegalStateException(MenuJournal.PENDING);
                    }
                }
                try(var w=c.prepareStatement("INSERT INTO native_receipt_v3 VALUES(?,?,?,?,?,?,?,?,?,0)")){
                    w.setString(1,token);w.setString(2,id);w.setLong(3,b.revision());w.setBytes(4,a);w.setBytes(5,z);
                    long mask=FirstUseReferences.changedMask(peers0,peers1);
                    w.setString(6,origin==null||mask<0?"":origin);w.setLong(7,mask);
                    w.setBytes(8,mask<0?null:FirstUseReferences.peersHash(codec,peers0,mask));w.setBytes(9,mask<0?new byte[0]:FirstUseReferences.peersHash(codec,peers1,mask));w.executeUpdate();
                }
                c.commit();var t=new Ticket(token,id,b.revision(),a,z);active.put(journal,t);return t;
            }catch(Exception e){c.rollback();throw e;}
        }
    }
    static void dispatch(Ticket t)throws Exception{
        try(var c=FirstUseReferences.existing();var w=c.prepareStatement("UPDATE native_receipt_v3 SET phase=1 WHERE token=? AND phase=0 AND EXISTS (SELECT 1 FROM roots WHERE id=? AND ticket=?)")){
            w.setString(1,t.token);w.setString(2,t.id);w.setString(3,t.token);
            if(w.executeUpdate()!=1)throw new IllegalStateException(MenuJournal.PENDING);
        }
    }
    static boolean finish(MenuJournal j,boolean applied){
        var t=active.remove(j);boolean ok=j.finish(applied);
        if(ok&&applied&&t!=null&&!Arrays.equals(t.prior,t.post))hot.put(new Key(t.id,t.rev,HexFormat.of().formatHex(t.prior)),true);
        return ok;
    }
    // Read the two sides from the SAME bound native persisted participant, not from packets.
    // No compensation is issued. Abort is possible only before any physical application
    // was permitted. A dispatched old image can already have paid an external entity.
    static Recovery recover(BackpackNbt codec,String origin,ItemStack savedRoot,List<ItemStack> savedPeers)throws Exception{
        if(origin==null||origin.isBlank())return Recovery.UNRELATED;
        var image=NmsMenuData.read(savedRoot);String id=image.instance().toString();byte[] hash=FirstUseReferences.digest(codec,savedRoot);
        try(var c=FirstUseReferences.existing()){
            c.setAutoCommit(false);try{
                String token;byte[] before,after;
                try(var s=c.prepareStatement("SELECT ticket,current_image,proposal FROM roots WHERE id=?")){
                    s.setString(1,id);try(var r=s.executeQuery()){if(!r.next()||(token=r.getString(1))==null)return Recovery.NONE;before=r.getBytes(2);after=r.getBytes(3);}
                }
                boolean abort,settle;long previous;
                try(var s=c.prepareStatement("SELECT rev,prev,next,peer_before,peer_after,phase,peer_mask FROM native_receipt_v3 WHERE token=? AND id=? AND origin=?")){
                    s.setString(1,token);s.setString(2,id);s.setString(3,origin);try(var r=s.executeQuery()){
                        if(!r.next())return Recovery.UNRELATED;previous=r.getLong(1);
                        if(!Arrays.equals(r.getBytes(2),FirstUseReferences.digest(codec,FirstUseReferences.decode(codec,before)))||!Arrays.equals(r.getBytes(3),FirstUseReferences.digest(codec,FirstUseReferences.decode(codec,after))))return Recovery.AMBIGUOUS;
                        var peers=FirstUseReferences.peersHash(codec,savedPeers,r.getLong(7));
                        abort=r.getInt(6)==0&&Arrays.equals(hash,r.getBytes(2))&&Arrays.equals(peers,r.getBytes(4));
                        settle=r.getInt(6)==1&&Arrays.equals(hash,r.getBytes(3))&&Arrays.equals(peers,r.getBytes(5));
                    }
                }
                if(!abort&&!settle)return Recovery.AMBIGUOUS;
                try(var w=c.prepareStatement("UPDATE roots SET current_image=?,proposal=NULL,ticket=NULL WHERE id=? AND ticket=?")){
                    w.setBytes(1,settle?after:before);w.setString(2,id);w.setString(3,token);if(w.executeUpdate()!=1)return Recovery.AMBIGUOUS;
                }
                if(settle)try(var w=c.prepareStatement("INSERT OR IGNORE INTO confirmed_alias_v1 VALUES(?,?,?)")){
                    w.setString(1,id);w.setLong(2,previous);w.setBytes(3,FirstUseReferences.digest(codec,FirstUseReferences.decode(codec,before)));w.executeUpdate();
                }
                c.commit();return settle?Recovery.DURABLY_APPLIED:Recovery.UNDISPATCHED_ABORTED;
            }catch(Exception e){c.rollback();throw e;}
        }
    }
}
