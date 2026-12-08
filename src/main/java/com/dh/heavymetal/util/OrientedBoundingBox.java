package com.dh.heavymetal.util;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public record OrientedBoundingBox(Vec3 center, Vec3 forward, Vec3 right, double halfWidth, double halfHeight, double halfLength) {
    public static OrientedBoundingBox fromYaw(Vec3 center, float yaw, double width, double height, double length) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
        Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
        return new OrientedBoundingBox(center, forward, right, width * 0.5, height * 0.5, length * 0.5);
    }

    public AABB enclosingAABB() {
        double extentX = Math.abs(right.x) * halfWidth + Math.abs(forward.x) * halfLength;
        double extentZ = Math.abs(right.z) * halfWidth + Math.abs(forward.z) * halfLength;
        return new AABB(center.x - extentX, center.y - halfHeight, center.z - extentZ, center.x + extentX, center.y + halfHeight, center.z + extentZ);
    }

    public boolean intersects(AABB box) {
        Vec3 delta = box.getCenter().subtract(center);

        double ex = box.getXsize() * 0.5;
        double ey = box.getYsize() * 0.5;
        double ez = box.getZsize() * 0.5;
        if (Math.abs(delta.y) > halfHeight + ey)
            return false;

        double obbX = Math.abs(right.x) * halfWidth + Math.abs(forward.x) * halfLength;
        double obbZ = Math.abs(right.z) * halfWidth + Math.abs(forward.z) * halfLength;
        if (Math.abs(delta.x) > obbX + ex)
            return false;
        if (Math.abs(delta.z) > obbZ + ez)
            return false;

        double projectedRight = ex * Math.abs(right.x) + ez * Math.abs(right.z);
        double projectedForward = ex * Math.abs(forward.x) + ez * Math.abs(forward.z);
        if (Math.abs(delta.dot(right)) > halfWidth + projectedRight)
            return false;
        if (Math.abs(delta.dot(forward)) > halfLength + projectedForward)
            return false;

        return true;
    }

    public float yaw() {
        return (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
    }
}