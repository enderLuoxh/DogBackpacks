package cn.bigblackdog.backpacks.integration;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import cn.bigblackdog.backpacks.menu.NmsMenuData;

/** Operator-side migration primitive for one fixed/quiescent input snapshot.
 * Not an online "trust first open" route. No live scanner or server command.
 * Inventory roots remain in their original physical storage. */
final class LegacySnapshotAdmission {
    record Located(String locator, ItemStack carrier) {
        Located { if(locator==null||locator.isBlank()||carrier==null)throw new IllegalArgumentException("missing locator");carrier=carrier.copy(); }
        public ItemStack carrier(){return carrier.copy();}
    }
    record Slice(UUID epoch,String shard,boolean complete,List<Located> roots){
        Slice {Objects.requireNonNull(epoch);Objects.requireNonNull(shard);roots=List.copyOf(roots);}
    }
    static final class Plan { private final Map<UUID,ItemStack> compatible; private final Set<UUID> disputed; Set<UUID> disputed(){return disputed;}
        private Plan(Map<UUID,ItemStack> compatible,Set<UUID> disputed) {
            var copy=new HashMap<UUID,ItemStack>();compatible.forEach((k,v)->copy.put(k,v.copy()));
            this.compatible=Map.copyOf(copy);this.disputed=Set.copyOf(disputed);
        }
        public Map<UUID,ItemStack> compatible(){
            var copy=new HashMap<UUID,ItemStack>();compatible.forEach((k,v)->copy.put(k,v.copy()));return Map.copyOf(copy);
        }
    }
    // 'required' must come from a separately enumerated, validated deployment inventory,
    // NOT from the observed slices. This primitive cannot prove a real world's coverage.
    static Plan inspect(UUID snapshot,Set<String> required,List<Slice> slices,ArmorFusion fusion){
        Objects.requireNonNull(snapshot);
        if(required.isEmpty())throw new IllegalArgumentException("no scope");
        var seen=new HashSet<String>();var locations=new HashSet<List<String>>();
        var roots=new HashMap<UUID,ItemStack>();var disputed=new HashSet<UUID>();
        for(var s:slices){
            if(!snapshot.equals(s.epoch)||!s.complete||!required.contains(s.shard)||!seen.add(s.shard))
                throw new IllegalArgumentException("incomplete or repeated input shard");
            for(var loc:s.roots){
                if(!locations.add(List.of(s.shard,loc.locator)))throw new IllegalArgumentException("repeated input location");
                var c=loc.carrier();var r=ArmorFusion.isFused(c)?fusion.bag(c):c;var id=NmsMenuData.read(r).instance();
                var old=roots.putIfAbsent(id,r.copy());
                if(old!=null&&!ItemStack.matches(old,r))disputed.add(id);
            }
        }
        if(!seen.equals(required)) throw new IllegalArgumentException("missing input shard");
        disputed.forEach(roots::remove);return new Plan(roots,disputed);
    }
    enum Admission{ENROLLED,EXISTING,CONFLICT}
    /** Insert only a consensus member of the inspected snapshot and only into the existing
     * r13 storage. Never change, roll back or settle a row created by normal use. */
    static Admission install(Plan p,UUID id,Path existingDirectory,BackpackNbt nbt)throws Exception{
        var root=p.compatible.get(id);
        if(root==null||p.disputed.contains(id))return Admission.CONFLICT;
        Path file=existingDirectory.resolve("menu-journal.sqlite").toRealPath();
        if(!Files.isRegularFile(file))throw new IllegalStateException("no existing authority");
        var data=MenuJournal.encode(nbt,root);
        try(var c=DriverManager.getConnection("jdbc:sqlite:"+file.toUri().toASCIIString()+"?mode=rw")){
            try(var st=c.createStatement()){st.execute("PRAGMA synchronous=FULL");st.execute("PRAGMA busy_timeout=500");}
            c.setAutoCommit(false);
            try{
                int inserted;
                try(var wr=c.prepareStatement("INSERT INTO roots(id,current_image) VALUES(?,?) ON CONFLICT(id) DO NOTHING")){
                    wr.setString(1,id.toString());wr.setBytes(2,data);inserted=wr.executeUpdate();
                }
                Admission result;
                try(var rd=c.prepareStatement("SELECT current_image,proposal,ticket FROM roots WHERE id=?")){
                    rd.setString(1,id.toString());try(var rs=rd.executeQuery()){
                        if(!rs.next()||rs.getBytes(2)!=null||rs.getString(3)!=null||
                            !ItemStack.matches(root,nbt.decodeInventory(rs.getBytes(1),1048576).get(0)))result=Admission.CONFLICT;
                        else result=inserted==1?Admission.ENROLLED:Admission.EXISTING;
                    }
                }
                if(result==Admission.CONFLICT)c.rollback();else c.commit();
                return result;
            }catch(Exception ex){c.rollback();throw ex;}
        }
    }
}
