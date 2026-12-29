package cn.bigblackdog.backpacks.unified;
import java.util.UUID;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.util.Identifier;
final class Stage {
  static volatile GeyserIntEntityProperty prop;
  static void define(GeyserDefineEntityPropertiesEvent e){
    prop=e.registerIntegerProperty(GroundTint.ID,Identifier.of("dogbackpacks","stage_b3"),0,10,0);
  }
  static void visual(org.geysermc.geyser.api.entity.type.GeyserEntity e){
    e.override(org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes.WIDTH,0f);
    e.override(org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes.HEIGHT,0f);
  }
  static boolean paint(Unified ext,UUID viewer,Object[] args){
    if(args.length==8 && args[3] instanceof Integer cmd && (cmd==-3||cmd==-4)
       && args[4] instanceof Integer x && args[5] instanceof Integer y && args[6] instanceof Integer z
       && args[7] instanceof long[] progress){
      return MiningInput.probe(GeyserApi.api().connectionByUuid(viewer),
          org.cloudburstmc.math.vector.Vector3i.from(x,y,z),progress,cmd==-4);
    }
    if(prop==null || (args.length!=4 && args.length!=7) || !(args[1] instanceof UUID id) || !(args[2] instanceof Integer nativeId) ||
       !(args[3] instanceof Integer stage) || stage>10 || (args.length==4 ? stage< -2 || stage==-1 : stage!=-1))return false;
    var con=GeyserApi.api().connectionByUuid(viewer);
    if(con==null || !ext.readyForNative(con))return false;
    var entity=con.entities().byUuid(id);
    if(entity==null || entity.javaId()!=nativeId || !id.equals(entity.uuid()) || !GroundTint.ID.equals(entity.definition().identifier()))return false;
    if(stage==-2){
      entity.override(org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes.SCALE,.44f);
      return true;
    }
    if(stage==-1){
      if(!(con instanceof org.geysermc.geyser.session.GeyserSession session))return false;
      var pos=session.getBlockBreakHandler().getCurrentBlockPos();
      return pos!=null && args[4].equals(pos.getX()) && args[5].equals(pos.getY()) && args[6].equals(pos.getZ());
    }
    entity.updatePropertiesBatched(batch->batch.update(prop,stage),true);
    return true;
  }
}
