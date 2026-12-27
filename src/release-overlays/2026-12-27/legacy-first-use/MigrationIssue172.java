package cn.bigblackdog.backpacks.integration;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import cn.bigblackdog.backpacks.menu.*;
import net.minecraft.world.item.ItemStack;

/** Detached rehearsal. No command/event hook; package-private trusted issuer. */
final class MigrationIssue172 {
 static boolean strict(Connection c)throws SQLException{
  if(Boolean.getBoolean("dogbackpacks.requireMigratedAuthority172"))return true;
  try(var s=c.prepareStatement("SELECT 1 FROM sqlite_master WHERE type='table' AND name='offline_import169'");var rs=s.executeQuery()){return rs.next();}
 }
 static ItemStack issueAdmin(BackpackNbt nbt,MenuRules.Tier tier,UUID target)throws Exception {
  // No source-item, revision or instance UUID supplied by an external holder.
  var id=UUID.randomUUID();
  var item=NmsMenuData.create(tier,target,id);
  byte[] img=MenuJournal.encode(nbt,item);
  try(var c=FirstUseReferences.existing()){
   c.setAutoCommit(false);
   try(var wr=c.prepareStatement("INSERT INTO roots(id,current_image) VALUES(?,?)")){
    wr.setString(1,id.toString());wr.setBytes(2,img);if(wr.executeUpdate()!=1)throw new IllegalStateException("issuance not registered");
    c.commit();
   }catch(Exception ex){c.rollback();throw ex;}
  }
  return item; // Caller may now publish exactly this item once.
 }
}
