package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.registry.ModItems;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

public final class GreatswordTargeting {
    public static final double REACH = 3.0;

    private static final double PICK_RADIUS = 0.3;
    private static final double PICK_HEIGHT = 2.0;

    public static ItemEntity findTarget(Player player) {
        if (!player.isAlive() || player.isSpectator() || player.isSleeping() || player.isUsingItem())
            return null;

        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(REACH));

        end = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        AABB searchBox = new AABB(start, end).inflate(PICK_HEIGHT);

        ItemEntity closest = null;
        double closestDistance = start.distanceToSqr(end);

        for (ItemEntity entity : player.level().getEntitiesOfClass(ItemEntity.class, searchBox, GreatswordTargeting::isTargetable)) {
            AABB bounds = getInteractionBounds(entity);
            Optional<Vec3> hit = bounds.contains(start) ? Optional.of(start) : bounds.clip(start, end);
            if (hit.isEmpty())
                continue;

            double distance = start.distanceToSqr(hit.get());
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = entity;
            }
        }

        return closest;
    }

    private static boolean isTargetable(ItemEntity entity) {
        return entity.isAlive() && entity.getItem().is(ModItems.GREATSWORD.get());
    }

    private static AABB getInteractionBounds(ItemEntity entity) {
        if (!entity.onGround() || entity.isInWater() || entity.isInLava())
            return entity.getBoundingBox().inflate(PICK_RADIUS);

        return new AABB(
                entity.getX() - PICK_RADIUS,
                entity.getY(),
                entity.getZ() - PICK_RADIUS,
                entity.getX() + PICK_RADIUS,
                entity.getY() + PICK_HEIGHT,
                entity.getZ() + PICK_RADIUS
        );
    }
}