package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.BladeRig;
import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import com.dh.heavymetal.client.animation.WeaponTrail;
import com.dh.heavymetal.client.render.HeavyMetalRenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GreatswordTrailRenderer {
    private static final float CENTER_RATIO = 0.85F;
    private static final float HALF_WIDTH = 0.12F;
    private static final float EPSILON = 0.000001F;

    private record TrailPoint(BladeRig.Segment segment, float u, float life) {}
    private record CenterPoint(Vector3f position, float u, float life) {}

    public static void render(PoseStack poseStack, MultiBufferSource buffers, WeaponTrail trail, ViewmodelAnimation.Pose pose, double nowTick) {
        Quaternionf inverseCamera = new Quaternionf(pose.cameraRotation()).invert();

        renderTrack(poseStack, buffers, trail.previous(), pose.cameraPosition(), inverseCamera, nowTick);
        renderTrack(poseStack, buffers, trail.current(), pose.cameraPosition(), inverseCamera, nowTick);
    }

    private static void renderTrack(PoseStack poseStack, MultiBufferSource buffers, WeaponTrail.Track track, Vector3f cameraPosition, Quaternionf inverseCamera, double nowTick) {
        if (track == null || track.clip().blade() == null)
            return;

        float time = track.getTime(nowTick);
        for (ViewmodelAnimation.NotifyState state : track.clip().states()) {
            if (!state.type().equals("trail"))
                continue;

            float from = Math.max(state.start(), time - WeaponTrail.LIFETIME);
            float to = Math.min(Math.min(state.end(), time), track.cutoffTime());
            if (from >= to)
                continue;

            renderWindow(poseStack, buffers, track.clip(), cameraPosition, inverseCamera, from, to, time);
        }
    }

    private static void renderWindow(PoseStack poseStack, MultiBufferSource buffers, ViewmodelAnimation.Clip clip, Vector3f cameraPosition, Quaternionf inverseCamera, float from, float to, float nowTime) {
        int steps = Math.max(1, Mth.ceil((to - from) * WeaponTrail.SAMPLE_RATE));
        CenterPoint[] points = new CenterPoint[steps + 1];
        for (int i = 0; i <= steps; i++) {
            float time = Mth.lerp((float) i / steps, from, to);
            points[i] = sampleCenter(clip, cameraPosition, inverseCamera, time, nowTime);
        }

        VertexConsumer consumer = buffers.getBuffer(HeavyMetalRenderTypes.WEAPON_TRAIL);
        PoseStack.Pose matrix = poseStack.last();

        Vector3f previousSide = null;
        TrailPoint previousSection = null;

        for (int i = 0; i <= steps; i++) {
            Vector3f previous = points[Math.max(0, i - 1)].position();
            Vector3f center = points[i].position();
            Vector3f next = points[Math.min(steps, i + 1)].position();

            Vector3f side = calculateSide(previous, center, next, previousSide);
            TrailPoint section = createSection(points[i], side);
            if (previousSection != null)
                emitQuad(consumer, matrix, previousSection, section);

            previousSide = side;
            previousSection = section;
        }
    }

    private static CenterPoint sampleCenter(ViewmodelAnimation.Clip clip, Vector3f cameraPosition, Quaternionf inverseCamera, float time, float nowTime) {
        BladeRig.Segment reference = clip.sampleReferenceBlade(time);

        Vector3f center = new Vector3f(reference.base()).lerp(reference.tip(), CENTER_RATIO);
        center = toCameraSpace(center, cameraPosition, inverseCamera);

        float age = Math.max(0.0f, nowTime - time);
        float life = 1.0f - Mth.clamp(age / WeaponTrail.LIFETIME, 0.0f, 1.0f);
        float u = time / clip.duration();

        return new CenterPoint(center, u, life);
    }

    private static Vector3f calculateSide(Vector3f previous, Vector3f center, Vector3f next, Vector3f previousSide) {
        Vector3f tangent = new Vector3f(next).sub(previous);
        Vector3f view = new Vector3f(center).negate();
        if (view.lengthSquared() < EPSILON)
            view.set(0.0f, 0.0f, 1.0f);

        view.normalize();
        if (tangent.lengthSquared() >= EPSILON)
            tangent.normalize();

        Vector3f side = tangent.cross(view);
        if (side.lengthSquared() < EPSILON) {
            if (previousSide != null)
                side.set(previousSide).sub(new Vector3f(view).mul(previousSide.dot(view)));

            if (side.lengthSquared() < EPSILON) {
                Vector3f axis = Math.abs(view.y) < 0.9f ? new Vector3f(0.0f, 1.0f, 0.0f) : new Vector3f(1.0f, 0.0f, 0.0f);

                side.set(axis).cross(view);
            }
        }

        side.normalize();
        if (previousSide != null && side.dot(previousSide) < 0.0F)
            side.negate();

        return side;
    }

    private static TrailPoint createSection(CenterPoint point, Vector3f side) {
        Vector3f offset = new Vector3f(side).mul(HALF_WIDTH);
        Vector3f left = new Vector3f(point.position()).sub(offset);
        Vector3f right = new Vector3f(point.position()).add(offset);

        return new TrailPoint(new BladeRig.Segment(left, right), point.u(), point.life());
    }

    private static Vector3f toCameraSpace(Vector3f point, Vector3f cameraPosition, Quaternionf inverseCamera) {
        return new Vector3f(point).sub(cameraPosition).rotate(inverseCamera);
    }

    private static void emitQuad(VertexConsumer consumer, PoseStack.Pose matrix, TrailPoint previous, TrailPoint current) {
        vertex(consumer, matrix, previous.segment().base(), previous.u(), 0.0f, previous.life());
        vertex(consumer, matrix, previous.segment().tip(), previous.u(), 1.0f, previous.life());

        vertex(consumer, matrix, current.segment().tip(), current.u(), 1.0f, current.life());
        vertex(consumer, matrix, current.segment().base(), current.u(), 0.0f, current.life());
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose matrix, Vector3f position, float u, float v, float life) {
        consumer.addVertex(matrix, position).setUv(u, v).setColor(1.0f, 1.0f, 1.0f, life);
    }
}