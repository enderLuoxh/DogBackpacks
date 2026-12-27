package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.minecraft.world.item.ItemStack;
import java.nio.file.*;
import java.sql.*;
import java.security.MessageDigest;
import java.util.*;

/**
 * Local source candidate. "roots" is the single authority already used in r13; no
 * duplicate bag balance is created. Cached physical shells are not independent purses.
 * An alias is exposed only after a real durable participant reread; hot readback is
 * deliberately not such evidence. Unknown forks and originals remain untouched.
 */
final class FirstUseReferences {
    enum State { UNSEEN, CURRENT, KNOWN_ALIAS, UNCONFIRMED_OR_FORK, PENDING }
    record Reading(State state,ItemStack bag){
        Reading {bag=bag.copy();}
        public ItemStack bag(){return bag.copy();}
        boolean usable(){return state==State.UNSEEN||state==State.CURRENT||state==State.KNOWN_ALIAS;}
    }
    static Connection existing() throws Exception {
        String cfg=System.getProperty("dogbackpacks.offline.journal");
        if(cfg==null||cfg.isBlank())throw new IllegalStateException("no configured authority");
        Path dir=Path.of(cfg).toRealPath();
        var c=DriverManager.getConnection("jdbc:sqlite:"+dir.resolve("menu-journal.sqlite"));
        try(var st=c.createStatement()){
            st.execute("PRAGMA synchronous=FULL");st.execute("PRAGMA busy_timeout=500");
            st.execute("CREATE TABLE IF NOT EXISTS roots(id TEXT PRIMARY KEY,current_image BLOB NOT NULL,proposal BLOB,ticket TEXT)");
            NativeCuts.schema(c);
            st.execute("CREATE TABLE IF NOT EXISTS confirmed_alias_v1(id TEXT NOT NULL,rev INTEGER NOT NULL,image_hash BLOB NOT NULL,PRIMARY KEY(id,rev,image_hash))");
        }catch(Exception ex){c.close();throw ex;}
        return c;
    }
    private static void tagged(net.minecraft.nbt.Tag t,java.io.DataOutput out)throws Exception{
        out.writeByte(t.getId());
        if(t instanceof net.minecraft.nbt.CompoundTag c){
            var keys=new java.util.ArrayList<>(c.keySet());keys.sort(String::compareTo);out.writeInt(keys.size());
            for(String key:keys){out.writeUTF(key);tagged(c.get(key),out);}
        }else if(t instanceof net.minecraft.nbt.ListTag list){
            out.writeInt(list.size());for(int n=0;n<list.size();n++)tagged(list.get(n),out);
        }else t.write(out);
    }
    private static byte[] canonical(byte[] encoded)throws Exception {
        var md=MessageDigest.getInstance("SHA-256");
        var data=net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(encoded)),net.minecraft.nbt.NbtAccounter.create(1048576));
        var stream=new java.security.DigestOutputStream(java.io.OutputStream.nullOutputStream(),md);
        try(var out=new java.io.DataOutputStream(stream)){tagged(data,out);}
        return md.digest();
    }
    static byte[] digest(BackpackNbt codec,ItemStack x)throws Exception {
        return canonical(MenuJournal.encode(codec,x));
    }
    static ItemStack decode(BackpackNbt codec,byte[] bytes){return codec.decodeInventory(bytes,1048576).get(0);}
    /** On physical mutation only. Never on opening or rendering. First valid physical
     * before-image establishes the starting balance once (not a statement that it is the
     * newest historical image). An existing row can only match, not be re-initialized. */
    static long changedMask(List<ItemStack> prior,List<ItemStack> after){
        if(prior==null||after==null||prior.size()!=after.size()||after.size()>43)return -1;
        long m=0;for(int i=0;i<prior.size();i++)if(!ItemStack.matches(prior.get(i),after.get(i)))m|=1L<<i;
        return m;
    }
    static byte[] peersHash(BackpackNbt codec,List<ItemStack> peers,long mask)throws Exception{
        if(peers.size()>43||mask<0||(mask>>>peers.size())!=0)throw new IllegalArgumentException("invalid participant slots");
        var d=MessageDigest.getInstance("SHA-256");d.update((byte)peers.size());
        for(int i=0;i<peers.size();i++)if((mask&(1L<<i))!=0){d.update((byte)i);d.update(digest(codec,peers.get(i)));}
        return d.digest();
    }
    static void bindForMutation(BackpackNbt codec,ItemStack expected)throws Exception {
        var doc=NmsMenuData.read(expected);var id=doc.instance().toString();var bytes=MenuJournal.encode(codec,expected);
        try(var c=existing()){
            c.setAutoCommit(false);
            try{
                if(!MigrationIssue172.strict(c))try(var st=c.prepareStatement("INSERT INTO roots(id,current_image) VALUES(?,?) ON CONFLICT(id) DO NOTHING")){
                    st.setString(1,id);st.setBytes(2,bytes);st.executeUpdate();
                }
                try(var st=c.prepareStatement("SELECT current_image,ticket FROM roots WHERE id=?")){
                    st.setString(1,id);try(var rs=st.executeQuery()){
                        if(!rs.next()||rs.getString(2)!=null)throw new IllegalStateException(MenuJournal.PENDING);
                        if(!ItemStack.matches(expected,decode(codec,rs.getBytes(1))))throw new IllegalStateException(MenuJournal.CONFLICT);
                    }
                }
                c.commit();
            }catch(Exception e){c.rollback();throw e;}
        }
    }
    static Reading read(BackpackNbt codec,ItemStack physical)throws Exception {
        var b=NmsMenuData.read(physical);var id=b.instance().toString();
        try(var c=existing()){
            c.setAutoCommit(false);
            try(var st=c.prepareStatement("SELECT current_image,ticket FROM roots WHERE id=?")){
                st.setString(1,id);try(var rs=st.executeQuery()){
                    if(!rs.next())return new Reading(MigrationIssue172.strict(c)?State.UNCONFIRMED_OR_FORK:State.UNSEEN,physical);
                    var authority=decode(codec,rs.getBytes(1));
                    if(rs.getString(2)!=null)return new Reading(State.PENDING,physical);
                    if(ItemStack.matches(physical,authority))return new Reading(State.CURRENT,authority);
                    if(NativeCuts.seenInThisProcess(id,b.revision(),digest(codec,physical)))return new Reading(State.KNOWN_ALIAS,authority);
                    try(var h=c.prepareStatement("SELECT 1 FROM confirmed_alias_v1 WHERE id=? AND rev=? AND image_hash=?")){
                        h.setString(1,id);h.setLong(2,b.revision());h.setBytes(3,digest(codec,physical));
                        try(var v=h.executeQuery()){if(v.next())return new Reading(State.KNOWN_ALIAS,authority);}
                    }
                    return new Reading(State.UNCONFIRMED_OR_FORK,physical);
                }
            }
        }
    }
    /** Must be called only by a writer that held the relevant native participants until it
     * read back BOTH durable post-images. This package-private primitive is not a command
     * or a generic "trust item" API; incomplete saves never create an alias witness.
     * Caller must supply a post-image previously committed from precisely 'prior', not
     * a user-provided before-image. A real durable participant hook is not yet installed. */
    static boolean confirmDurable(BackpackNbt codec,String origin,ItemStack prior,ItemStack after,
                                  ItemStack savedRoot,List<ItemStack> savedPeers)throws Exception{
        if(!InventoryCommit.validTransition(prior,after,false)||!ItemStack.matches(after,savedRoot)
           ||origin==null||origin.isBlank())return false;
        var old=NmsMenuData.read(prior);
        try(var c=existing()){
            c.setAutoCommit(false);try{
                try(var st=c.prepareStatement("SELECT current_image,ticket FROM roots WHERE id=?")){
                    st.setString(1,old.instance().toString());try(var rs=st.executeQuery()){
                        if(!rs.next()||rs.getString(2)!=null||!ItemStack.matches(after,decode(codec,rs.getBytes(1))))return false;
                    }
                }
                try(var ev=c.prepareStatement("SELECT peer_mask,peer_after FROM native_receipt_v3 WHERE id=? AND rev=? AND prev=? AND next=? AND origin=? AND phase=1")){
                    ev.setString(1,old.instance().toString());ev.setLong(2,old.revision());ev.setBytes(3,digest(codec,prior));ev.setBytes(4,digest(codec,after));ev.setString(5,origin);
                    boolean matched=false;try(var rs=ev.executeQuery()){while(rs.next()){long mask=rs.getLong(1);if(mask>=0&&Arrays.equals(rs.getBytes(2),peersHash(codec,savedPeers,mask))){matched=true;break;}}}if(!matched)return false;
                }
                try(var st=c.prepareStatement("INSERT INTO confirmed_alias_v1 VALUES(?,?,?) ON CONFLICT DO NOTHING")){
                    st.setString(1,old.instance().toString());st.setLong(2,old.revision());st.setBytes(3,digest(codec,prior));st.executeUpdate();
                }
                c.commit();return true;
            } catch(Exception ex){c.rollback();throw ex;}
        }
    }
}
