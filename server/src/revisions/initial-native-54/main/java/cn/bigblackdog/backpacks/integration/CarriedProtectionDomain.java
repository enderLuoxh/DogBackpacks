package cn.bigblackdog.backpacks.integration;

import java.util.Objects;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Provide exactly one verified, synchronous region + game context owner.
 * No permissive fallback. Return null for unknown/unavailable. Every sample
 * point must have known claim ownership and permission for this specific actor.
 */
public interface CarriedProtectionDomain {
    record Domain(UUID world,String claim,long generation,boolean survivalOutsideWarzone,
                  boolean magnet,boolean pickup){
        public Domain{
            Objects.requireNonNull(world);Objects.requireNonNull(claim);
            if(claim.isBlank()||claim.length()>192||generation<0)throw new IllegalArgumentException("domain");
        }
    }
    Domain at(Player actor,Location point);
    static boolean same(Domain a,Domain b,boolean magnet){
        if(a==null||b==null||!a.survivalOutsideWarzone()||!b.survivalOutsideWarzone()
                ||!a.world().equals(b.world())||!a.claim().equals(b.claim())||a.generation()!=b.generation())return false;
        return magnet?a.magnet()&&b.magnet():a.pickup()&&b.pickup();
    }
}
