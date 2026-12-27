package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.NmsMenuData;
import net.minecraft.world.item.ItemStack;
import java.nio.file.*;
import java.sql.*;
import java.util.*;

/** Offline trial. This journal covers BackpackEngine.commit only.
 * Never guess the initial balance of an already-filled unregistered carrier. */
final class MenuJournal {
    static final String CONFLICT = "背包版本已变化，原物品已保留。请使用上次保存的背包。";
    static final String UNVERIFIED = "旧背包缺少可核对的库存记录，已保留原物品，待核验。";
    static final String PENDING = "背包有待核验的存取记录，已暂停本次操作。";
    static final String IO = "库存记录暂时不可用，未开始本次存取。";
    private static final int LIMIT = 1024 * 1024;
    private final UUID id;
    private final String ticket;
    private final String url;

    private MenuJournal(UUID id,Path directory) {
        this.id=id;
        ticket=UUID.randomUUID().toString();
        url="jdbc:sqlite:"+directory.resolve("menu-journal.sqlite");
    }
    private Connection connect() throws SQLException {
        var c=DriverManager.getConnection(url);
        try(var s=c.createStatement()) {
            s.execute("PRAGMA synchronous=FULL");
            s.execute("PRAGMA busy_timeout=500");
            s.execute("CREATE TABLE IF NOT EXISTS roots (id TEXT PRIMARY KEY, current_image BLOB NOT NULL, proposal BLOB, ticket TEXT)");
            return c;
        } catch(SQLException ex) { c.close(); throw ex; }
    }
    static byte[] encode(BackpackNbt nbt,ItemStack item) {
        var slots=new ArrayList<>(Collections.nCopies(36,ItemStack.EMPTY));
        slots.set(0,item);
        byte[] out=nbt.encodeInventory(slots,LIMIT);
        if(!ItemStack.matches(nbt.decodeInventory(out,LIMIT).get(0),item))throw new IllegalArgumentException(IO);
        return out;
    }
    static MenuJournal begin(BackpackNbt nbt,ItemStack before,ItemStack after) {
        var old=NmsMenuData.read(before);
        var fresh=NmsMenuData.read(after);
        if(!old.instance().equals(fresh.instance())||!old.owner().equals(fresh.owner())
            ||fresh.revision()<old.revision())throw new IllegalStateException(CONFLICT);
        String path=System.getProperty("dogbackpacks.offline.journal");
        if(path==null||path.isBlank()||!Files.isDirectory(Path.of(path)))throw new IllegalStateException(IO);
        var j=new MenuJournal(old.instance(),Path.of(path).toAbsolutePath());
        byte[] prior=encode(nbt,before),next=encode(nbt,after);
        try(var c=j.connect()) {
            c.setAutoCommit(false);
            // Only initialize empty generation-zero bags. A physical item alone is
            // insufficient evidence of a legacy balance, even when the ID is unique.
            var pristine=NmsMenuData.create(old.profile().tier(),old.owner(),old.instance());
            if(!MigrationIssue172.strict(c)&&old.revision()==0&&ItemStack.matches(pristine,before)) {
                try(var s=c.prepareStatement("INSERT OR IGNORE INTO roots(id,current_image) VALUES(?,?)")) {
                    s.setString(1,j.id.toString());s.setBytes(2,prior);s.executeUpdate();
                }
            }
            byte[] stored;
            try(var s=c.prepareStatement("SELECT current_image,ticket FROM roots WHERE id=?")) {
                s.setString(1,j.id.toString());
                try(var r=s.executeQuery()) {
                    if(!r.next())throw new IllegalStateException(UNVERIFIED);
                    if(r.getString(2)!=null)throw new IllegalStateException(PENDING);
                    stored=r.getBytes(1);
                }
            }
            if(!ItemStack.matches(nbt.decodeInventory(stored,LIMIT).get(0),before))throw new IllegalStateException(CONFLICT);
            try(var s=c.prepareStatement("UPDATE roots SET proposal=?,ticket=? WHERE id=? AND ticket IS NULL AND current_image=?")) {
                s.setBytes(1,next);s.setString(2,j.ticket);s.setString(3,j.id.toString());s.setBytes(4,stored);
                if(s.executeUpdate()!=1)throw new IllegalStateException(CONFLICT);
            }
            c.commit();
            return j;
        }catch(SQLException e){throw new IllegalStateException(IO,e);}
    }

    // An interrupted or uncertain write leaves both images pending for review.
    boolean finish(boolean success) {
        try(var c=connect();var s=c.prepareStatement(
            "UPDATE roots SET current_image="+(success?"proposal":"current_image")+
            ",proposal=NULL,ticket=NULL WHERE id=? AND ticket=?")) {
            s.setString(1,id.toString());s.setString(2,ticket);
            return s.executeUpdate()==1;
        }catch(SQLException|RuntimeException|LinkageError e){return false;}
    }
}
