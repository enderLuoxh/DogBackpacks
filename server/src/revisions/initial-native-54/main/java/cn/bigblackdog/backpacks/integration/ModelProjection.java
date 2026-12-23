package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.MenuRules;
import cn.bigblackdog.backpacks.menu.NmsMenuData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One server entity. Java renders ITEM_DISPLAY and CraftEngine-Geyser 26.11 translates it.
 * No storage, hitbox, metadata identifying the owner, or interaction is encoded in this entity. */
final class ModelProjection {
    static final float WORN_SCALE=0.80f;
    static final float GROUND_SCALE=1.0f;
    static final double BACK_OFFSET=0.325;
    static Location back(Location feet,float yaw,boolean crouch){
        double r=Math.toRadians(yaw);
        return new Location(feet.getWorld(),feet.getX()+BACK_OFFSET*Math.sin(r),
            feet.getY()+(crouch?1.025:1.235),feet.getZ()-BACK_OFFSET*Math.cos(r),yaw+180f,0);
    }
    /** Legacy shape starts at model y=0. ItemDisplay NONE centres model y=8. */
    static Location ground(World world,int x,int y,int z,int frontQuarter){
        if(frontQuarter<0||frontQuarter>3)throw new IllegalArgumentException("quarter");
        return new Location(world,x+0.5,y+0.5*GROUND_SCALE,z+0.5,(frontQuarter+2)%4*90f,0f);
    }
    static Transformation scale(float scale){
        return new Transformation(new Vector3f(),new Quaternionf(),new Vector3f(scale,scale,scale),new Quaternionf());
    }
    /** Fail closed: despawn/remove is always the caller's responsibility; never loads chunks. */
    static ItemDisplay spawn(Location at,MenuRules.Tier tier,boolean audienceRestricted,int teleportTicks,float size){
        return spawn(at,tier,audienceRestricted,teleportTicks,size,NmsMenuData.Tint.NONE);
    }
    static ItemDisplay spawn(Location at,MenuRules.Tier tier,boolean audienceRestricted,int teleportTicks,float size,NmsMenuData.Tint tint){
        if(!Bukkit.isPrimaryThread())throw new IllegalStateException("display off main thread");
        World world=at.getWorld();
        if(world==null||!world.isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4))return null;
        var renderItem=CraftItemStack.asBukkitCopy(NmsMenuData.projection(tier,tint));
        var item=world.spawn(at,ItemDisplay.class,d->{
            d.setVisibleByDefault(!audienceRestricted);
            d.setPersistent(false);
            d.setGravity(false);
            d.setInvulnerable(true);
            d.setSilent(true);
            d.setBillboard(Display.Billboard.FIXED);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setItemStack(renderItem);
            d.setDisplayWidth(1.6f);
            d.setDisplayHeight(1.6f);
            d.setViewRange(1.0f);
            d.setTeleportDuration(teleportTicks);
            d.setTransformation(scale(size));
        });
        if(!item.isValid()){ item.remove();return null; }
        return item;
    }
    private ModelProjection(){}
}

