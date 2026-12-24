package cn.bigblackdog.backpacks.upgrades.highcapacity;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import static cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank.*;

/**
 * A real single SQLite transaction domain for offline use and for a future
 * canonical-storage replacement. Do NOT mirror a live vanilla hopper here.
 *
 * The caller admits an initial bag only after its old item form has been fenced
 * and removed by a separate recoverable placement transaction.
 */
public final class SqlitePlacedDomain implements Store, AutoCloseable {
    private static final int FORMAT=1, BLOB_MAX=65536;
    private final Connection db;
    public SqlitePlacedDomain(Path file) throws SQLException {
        db=DriverManager.getConnection("jdbc:sqlite:"+file.toAbsolutePath());
        try(var s=db.createStatement()) {
            s.execute("PRAGMA synchronous=FULL");
            s.execute("PRAGMA busy_timeout=0");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS placed_domains(
                  bag TEXT PRIMARY KEY, location TEXT NOT NULL UNIQUE,
                  peer_location TEXT NOT NULL UNIQUE, payload BLOB NOT NULL
                )
                """);
        } catch(SQLException bad) {
            try { db.close(); }catch(SQLException suppressed){bad.addSuppressed(suppressed);}
            throw bad;
        }
    }
    private static String location(Site x) { return x.world()+":"+x.x()+":"+x.y()+":"+x.z(); }

    /** Books are not cloned into an existing row: duplicate id, anchor, or peer rejects. */
    public synchronized boolean admitDetached(Image onlyOwner) {
        if(onlyOwner.revision()!=0||onlyOwner.bag().marker().at().equals(onlyOwner.peer().site())) return false;
        try {
            byte[] data=encode(onlyOwner);
            try(var s=db.prepareStatement("INSERT INTO placed_domains(bag,location,peer_location,payload) SELECT ?,?,?,? WHERE NOT EXISTS (SELECT 1 FROM placed_domains WHERE location=? OR peer_location=?) ON CONFLICT DO NOTHING")) {
                s.setString(1,onlyOwner.bag().marker().bag().toString());
                s.setString(2,location(onlyOwner.bag().marker().at()));s.setString(3,location(onlyOwner.peer().site()));
                s.setBytes(4,data);s.setString(5,location(onlyOwner.peer().site()));s.setString(6,location(onlyOwner.bag().marker().at()));return s.executeUpdate()==1;
            }
        } catch(SQLException|IOException corrupted) { throw new IllegalStateException("storage unavailable"); }
    }

    @Override public synchronized Image read(UUID bag) {
        try(var s=db.prepareStatement("SELECT payload FROM placed_domains WHERE bag=?")) {
            s.setString(1,bag.toString());
            try(var rs=s.executeQuery()) { return rs.next()?decode(rs.getBytes(1)):null; }
        } catch(SQLException|IOException unreadable) { throw new IllegalStateException("storage unavailable"); }
    }

    @Override public synchronized Result commit(Image expected,Image next,BooleanSupplier guard) {
        if(!expected.bag().marker().equals(next.bag().marker())||expected.bag().tier()!=next.bag().tier()
                ||!expected.peer().site().equals(next.peer().site())||expected.revision()==Long.MAX_VALUE
                ||next.revision()!=expected.revision()+1||!totals(expected).equals(totals(next))) return Result.DENIED;
        byte[] before, after;
        try { before=encode(expected); after=encode(next); }
        catch(IOException badBudget) { return Result.DENIED; }
        // An equality CAS on the whole bounded aggregate is one SQLite atomic update;
        // no intermediate state containing only one mutation can become visible.
        boolean locked=false;
        try(var boundary=db.createStatement()){
            boundary.execute("BEGIN IMMEDIATE");
            locked=true;
            if(!guard.getAsBoolean()){
                boundary.execute("ROLLBACK"); locked=false; return Result.DENIED;
            }
            int affected;
            try(var s=db.prepareStatement("UPDATE placed_domains SET payload=? WHERE bag=? AND payload=?")) {
                s.setBytes(1,after);s.setString(2,expected.bag().marker().bag().toString());s.setBytes(3,before);
                affected=s.executeUpdate();
            }
            boundary.execute("COMMIT");locked=false;
            return affected==1?Result.APPLIED:Result.CONFLICT;
        } catch(SQLException|RuntimeException uncertain) {
            if(locked)try(var rollback=db.createStatement()){rollback.execute("ROLLBACK");}catch(SQLException ignored){}
            return Result.STORAGE_UNCERTAIN;
        }
    }
    private static java.util.Map<Stack,Integer> totals(Image state) {
        var out=new java.util.HashMap<Stack,Integer>();
        java.util.stream.Stream.concat(state.bag().items().stream(),state.peer().items().stream())
            .filter(stack->!stack.empty()).forEach(stack->out.merge(stack.withCount(1),stack.count(),Integer::sum));
        return out;
    }
    @Override public synchronized void close() throws SQLException { db.close(); }

    private static byte[] encode(Image value) throws IOException {
        var b=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(b)) {
            out.writeInt(FORMAT);out.writeLong(value.revision());
            Marker m=value.bag().marker();
            uuid(out,m.bag());uuid(out,m.owner());site(out,m.at());out.writeUTF(value.bag().tier().name());
            stacks(out,value.bag().items(),b);
            site(out,value.peer().site());out.writeLong(value.peer().lastEpoch());out.writeLong(value.peer().nextTick());
            stacks(out,value.peer().items(),b);
        }
        if(b.size()>BLOB_MAX) throw new IOException("aggregate size");
        return b.toByteArray();
    }
    private static Image decode(byte[] value) throws IOException {
        if(value==null||value.length>BLOB_MAX)throw new IOException("aggregate size");
        try(var in=new DataInputStream(new ByteArrayInputStream(value))) {
            if(in.readInt()!=FORMAT)throw new IOException("version");
            long revision=in.readLong();
            Marker m=new Marker(uuid(in),uuid(in),site(in));
            Tier t=Tier.valueOf(in.readUTF());
            Bag bag=new Bag(m,t,stacks(in,t.capacity));
            Site peer=site(in);long epoch=in.readLong(),next=in.readLong();
            Peer other=new Peer(peer,stacks(in,5),epoch,next);
            if(in.read()!=-1)throw new IOException("unexpected bytes");
            return new Image(revision,bag,other);
        } catch(IllegalArgumentException malformed) { throw new IOException("invalid data",malformed); }
    }
    private static void stacks(DataOutputStream o,List<Stack> items,ByteArrayOutputStream b) throws IOException {
        o.writeInt(items.size());
        for(Stack x:items) {
            if(b.size()>BLOB_MAX)throw new IOException("aggregate size");
            o.writeUTF(x.itemKey());o.writeUTF(x.components());o.writeInt(x.count());o.writeInt(x.max());
        }
    }
    private static List<Stack> stacks(DataInputStream i,int count) throws IOException {
        if(i.readInt()!=count)throw new EOFException("slot shape");
        List<Stack> xs=new ArrayList<>(count);
        for(int slot=0;slot<count;slot++)xs.add(new Stack(i.readUTF(),i.readUTF(),i.readInt(),i.readInt()));
        return xs;
    }
    private static void uuid(DataOutputStream o,UUID v)throws IOException {o.writeLong(v.getMostSignificantBits());o.writeLong(v.getLeastSignificantBits());}
    private static UUID uuid(DataInputStream i)throws IOException {return new UUID(i.readLong(),i.readLong());}
    private static void site(DataOutputStream o,Site s)throws IOException {uuid(o,s.world());o.writeInt(s.x());o.writeInt(s.y());o.writeInt(s.z());}
    private static Site site(DataInputStream i)throws IOException {return new Site(uuid(i),i.readInt(),i.readInt(),i.readInt());}
}
