package cn.bigblackdog.backpacks.integration;

import java.util.Objects;
import java.util.UUID;
import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.upgrades.highcapacity.PlacedBank;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;

/** Visual seam only. It is intentionally not called by a listener or a player command.
 * The implementing authority must supply a committed world/site/id/front snapshot and
 * remove the projection on unpublish/unload. The entity never stores or owns a bag.
 */
final class PlacedBackpackVisual {
    record CommittedView(UUID bag,long revision,PlacedBank.Site site,MenuRules.Tier tier,int frontQuarter) {
        CommittedView{
            Objects.requireNonNull(bag);Objects.requireNonNull(site);Objects.requireNonNull(tier);
            if(revision<0||frontQuarter<0||frontQuarter>3)throw new IllegalArgumentException("not a committed display view");
        }
        Location anchor(World world){
            if(world==null||!site.world().equals(world.getUID()))
                throw new IllegalArgumentException("placement world mismatch");
            return ModelProjection.ground(world,site.x(),site.y(),site.z(),frontQuarter);
        }
    }
    /** May only be invoked by the future placement authority after a verified commit.
     * It does not grant access, update item counts, create a block, open a menu or feed a hopper.
     */
    static ItemDisplay spawnCommitted(CommittedView view){
        if(!Bukkit.isPrimaryThread())throw new IllegalStateException("display off main thread");
        World exact=Bukkit.getWorld(view.site().world());
        return exact==null?null:ModelProjection.spawn(view.anchor(exact),view.tier(),false,0,ModelProjection.GROUND_SCALE);
    }
    private PlacedBackpackVisual(){}
}

