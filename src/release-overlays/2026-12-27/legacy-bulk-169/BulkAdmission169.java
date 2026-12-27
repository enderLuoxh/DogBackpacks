package cn.bigblackdog.backpacks.integration;

import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.world.item.ItemStack;

/** Non-writing preflight for independently enumerated stopped 36-slot BackpackNbt exports. */
public final class BulkAdmission169 {
 static Path root(String v)throws Exception{
  Path p=Path.of(v).toAbsolutePath().normalize();
  if(!p.equals(p.toRealPath())||!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))throw new IllegalArgumentException("noncanonical input");
  return p;
 }
 static Path file(Path root,String rel)throws Exception{
  Path p=root.resolve(rel).normalize();
  if(!p.startsWith(root)||!p.equals(p.toRealPath())||!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))
   throw new IllegalArgumentException("missing or unsafe snapshot export");
  return p;
 }
 static List<String> records(Path p)throws Exception{
  return Files.readAllLines(p).stream().filter(x->!x.isBlank()&&!x.startsWith("#")).toList();
 }
 static int count(String raw){
  int n=Integer.parseInt(raw);if(n<0||n>36)throw new IllegalArgumentException("batch must contain 0..36 physical roots");return n;
 }
 public static void main(String[] args)throws Exception{
  if(args.length!=5)throw new IllegalArgumentException("usage: stopped-export-directory canonical-synthetic-plugin-root snapshot-uuid new-output-dir --synthetic-only");
  if(!args[4].equals("--synthetic-only"))throw new IllegalArgumentException("synthetic rehearsal only");
  Path dir=root(args[0]), layout=root(args[1]);var epoch=UUID.fromString(args[2]);
  var manifests=new ArrayList<byte[]>();
  for(String f:List.of("required.tsv","exported.tsv")) {
   Path mf=file(dir,f); if(Files.size(mf)>16*1048576)throw new IllegalArgumentException("oversized manifest");
   manifests.add(Files.readAllBytes(mf));
  }
  var expected=new LinkedHashMap<String,Integer>();var categories=new HashSet<String>();
  var reqCategories=Set.of("players","containers","entities","placed","plugin");
  for(String line:new String(manifests.get(0),java.nio.charset.StandardCharsets.UTF_8).lines().filter(x->!x.isBlank()&&!x.startsWith("#")).toList()){
   var a=line.split("\t",-1);
   if(a.length!=3||!a[0].matches("[A-Za-z0-9._-]{1,90}")||!reqCategories.contains(a[1])||
      expected.putIfAbsent(a[0],count(a[2]))!=null)throw new IllegalArgumentException("invalid or duplicate required holder");
   categories.add(a[1]);
  }
  if(!categories.equals(reqCategories))throw new IllegalArgumentException("all five independently enumerated holder classes are required, including verified empty scopes");
  if(!Files.isRegularFile(layout.resolve("armor-fusion.key"))&&!Files.isRegularFile(layout.resolve("data/armor-fusion.key")))throw new IllegalArgumentException("missing synthetic fixture key");
  var nbt=OldImages.bootstrap();var fusion=ArmorFusion.persistent(nbt,layout);
  var files=new HashSet<Path>();var seen=new HashSet<String>();var slices=new ArrayList<LegacySnapshotAdmission.Slice>();
  for(String row:new String(manifests.get(1),java.nio.charset.StandardCharsets.UTF_8).lines().filter(x->!x.isBlank()&&!x.startsWith("#")).toList()){
   var a=row.split("\t",-1);
   if(a.length!=6||!a[0].equals(epoch.toString())||!a[2].equals("complete")||
      !Objects.equals(expected.get(a[1]),count(a[3]))||!seen.add(a[1]))
     throw new IllegalArgumentException("incomplete, mismatched or duplicate observed holder");
   var path=file(dir,a[4]);
   if(!files.add(path)||Files.size(path)>1048576)throw new IllegalArgumentException("duplicate or oversized shard");
   byte[] content=Files.readAllBytes(path);
   if(!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)).equalsIgnoreCase(a[5]))
     throw new IllegalArgumentException("bad snapshot SHA-256");
   var items=nbt.decodeInventory(content,1048576);
   var loc=new ArrayList<LegacySnapshotAdmission.Located>();
   for(int i=0;i<items.size();i++)if(!items.get(i).isEmpty())loc.add(new LegacySnapshotAdmission.Located("slot-"+i,items.get(i)));
   if(loc.size()!=expected.get(a[1]))throw new IllegalArgumentException("decoded root count differs");
   slices.add(new LegacySnapshotAdmission.Slice(epoch,a[1],true,loc));
  }
  var plan=LegacySnapshotAdmission.inspect(epoch,expected.keySet(),slices,fusion);
  if(!plan.disputed().isEmpty())throw new IllegalArgumentException("HOLD: "+plan.disputed().size()+" divergent legacy UUIDs");
  var out=Path.of(args[3]).toAbsolutePath().normalize();
  if(!out.getParent().equals(out.getParent().toRealPath())||out.startsWith(layout)||out.startsWith(dir))throw new IllegalArgumentException("separate new destination required");
  var roots=plan.compatible();
  // Recheck manifest and exact bytes before publication; this is not source completeness proof.
  var binding=MessageDigest.getInstance("SHA-256");
  for(byte[] m:manifests)binding.update(MessageDigest.getInstance("SHA-256").digest(m));
  Files.createDirectory(out);
  var work=out.resolve("unpublished.sqlite");var finalDb=out.resolve("menu-journal.sqlite");
  try(var con=java.sql.DriverManager.getConnection("jdbc:sqlite:"+work.toString())){
   try(var st=con.createStatement()){st.execute("PRAGMA synchronous=FULL");st.execute("PRAGMA journal_mode=DELETE");}
   con.setAutoCommit(false);
   try {
    try(var st=con.createStatement()){
     st.execute("CREATE TABLE roots(id TEXT PRIMARY KEY,current_image BLOB NOT NULL,proposal BLOB,ticket TEXT)");
     st.execute("CREATE TABLE confirmed_alias_v1(id TEXT NOT NULL,rev INTEGER NOT NULL,image_hash BLOB NOT NULL,PRIMARY KEY(id,rev,image_hash))");
     st.execute("CREATE TABLE offline_import169(epoch TEXT NOT NULL,manifest_hash TEXT NOT NULL,root_count INTEGER NOT NULL)");
    }
    try(var wr=con.prepareStatement("INSERT INTO roots(id,current_image) VALUES(?,?)")){
     for(var id:new TreeSet<>(roots.keySet())){wr.setString(1,id.toString());wr.setBytes(2,MenuJournal.encode(nbt,roots.get(id)));if(wr.executeUpdate()!=1)throw new IllegalStateException("import failed");}
    }
    try(var wr=con.prepareStatement("INSERT INTO offline_import169 VALUES(?,?,?)")){
     wr.setString(1,epoch.toString());wr.setString(2,HexFormat.of().formatHex(binding.digest()));wr.setInt(3,roots.size());wr.executeUpdate();
    }
    con.commit();
   }catch(Exception e){con.rollback();throw e;}
  }
  try(var con=java.sql.DriverManager.getConnection("jdbc:sqlite:"+work.toUri().toASCIIString()+"?mode=ro");var st=con.createStatement()){
   try(var rs=st.executeQuery("PRAGMA integrity_check")){if(!rs.next()||!"ok".equals(rs.getString(1)))throw new IllegalStateException("integrity");}
   try(var rs=st.executeQuery("SELECT id,current_image,ticket,proposal FROM roots")){
    int n=0;while(rs.next()){
     var v=roots.get(UUID.fromString(rs.getString(1)));
     if(v==null||rs.getString(3)!=null||rs.getBytes(4)!=null||
        !ItemStack.matches(v,nbt.decodeInventory(rs.getBytes(2),1048576).get(0)))throw new IllegalStateException("readback mismatch");
     n++;
    }if(n!=roots.size())throw new IllegalStateException("readback count");
   }
  }
  Files.move(work,finalDb,StandardCopyOption.ATOMIC_MOVE);
  System.out.println("BULK169 synthetic snapshot imported, exact readback roots="+roots.size());
 }
}
