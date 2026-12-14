package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.BladeRig;
import com.dh.heavymetal.client.animation.WeaponTrail;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

final class BladeHistory implements GreatswordTrailRenderer.CenterSampler {
    private static final int CAPACITY = (int) Math.ceil(WeaponTrail.LIFETIME * WeaponTrail.SAMPLE_RATE) + 3;
    private final Vector3d[] positions = new Vector3d[CAPACITY];
    private final float[] times = new float[CAPACITY];
    private final Vector3f center;
    private final Vector3f transformed = new Vector3f();
    private int count;
    private int newest;
    private Vec3 camera;

    BladeHistory(BladeRig blade) {
        center = new Vector3f(blade.base()).lerp(new Vector3f(blade.tip()), GreatswordTrailRenderer.CENTER_RATIO);
        for (int i = 0; i < CAPACITY; i++)
            positions[i] = new Vector3d();
    }

    void record(Matrix4f model, Vec3 eye, float time) {
        model.transformPosition(center, transformed);
        double x = eye.x + transformed.x, y = eye.y + transformed.y, z = eye.z + transformed.z;
        if (count > 0 && (time < times[newest] || time - times[newest] >= WeaponTrail.LIFETIME || positions[newest].distanceSquared(x, y, z) > 36))
            count = 0;

        // Keep the live tip and one observation per sample interval, independent of render FPS.
        boolean keepLast = count < 2 || (times[newest] - times[index(1)]) * WeaponTrail.SAMPLE_RATE >= 0.9999F;
        if (count == 0 || (time > times[newest] && keepLast)) {
            newest = (newest + 1) % CAPACITY;
            count = Math.min(count + 1, CAPACITY);
        }
        times[newest] = time;
        positions[newest].set(x, y, z);
    }

    void clear() {
        count = 0;
    }

    boolean prepare(Vec3 eye) {
        camera = eye;
        return count >= 2;
    }

    float firstTime() {
        return times[index(count - 1)];
    }

    float lastTime() {
        return times[newest];
    }

    private int index(int back) {
        return (newest + CAPACITY - back) % CAPACITY;
    }

    @Override
    public Vector3f sample(float time) {
        int i = 1;
        while (i < count - 1 && times[index(i)] > time)
            i++;

        int a = index(i), b = index(i - 1);
        float t = Mth.clamp((time - times[a]) / (times[b] - times[a]), 0, 1);
        Vector3d start = positions[a], end = positions[b];
        // Subtract the camera in double precision before converting to render coordinates.
        return new Vector3f((float) (Mth.lerp(t, start.x, end.x) - camera.x),
                (float) (Mth.lerp(t, start.y, end.y) - camera.y),
                (float) (Mth.lerp(t, start.z, end.z) - camera.z));
    }
}
