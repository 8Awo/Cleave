package com.dh.cleave.client.greatsword;

import com.dh.cleave.client.animation.BladeRig;
import com.dh.cleave.client.animation.ViewmodelAnimation;
import com.dh.cleave.client.animation.WeaponTrail;
import com.dh.cleave.client.render.CleaveRenderTypes;
import com.dh.cleave.client.render.WeaponTrailTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class GreatswordTrailRenderer {
    static final float CENTER_RATIO = 0.85F;
    private static final float MIN_HALF_WIDTH = 0.055F;
    private static final float MAX_HALF_WIDTH = 0.18F;

    private static final float HEAD_TAPER_TIME = 0.035F;
    private static final float TAIL_TAPER_TIME = 0.045F;

    private static final float MIN_SPEED = 2.0F;
    private static final float MAX_SPEED = 15.0F;
    private static final float EPSILON = 0.00001F;

    private record TrailPoint(BladeRig.Segment segment, float u, float life) {}
    private record CenterPoint(Vector3f position, float time, float u, float life) {}

    @FunctionalInterface
    interface CenterSampler {
        Vector3f sample(float time);
    }

    public static void render(PoseStack poseStack, MultiBufferSource buffers, WeaponTrail trail, ViewmodelAnimation.Pose pose, double nowTick) {
        Quaternionf inverseCamera = new Quaternionf(pose.cameraRotation()).invert();

        renderTrack(poseStack, buffers, trail.previous(), pose.cameraPosition(), inverseCamera, nowTick);
        renderTrack(poseStack, buffers, trail.current(), pose.cameraPosition(), inverseCamera, nowTick);
    }

    private static void renderTrack(PoseStack poseStack, MultiBufferSource buffers, WeaponTrail.Track track, Vector3f cameraPosition, Quaternionf inverseCamera, double nowTick) {
        if (track == null || track.clip().blade() == null)
            return;

        renderTrack(poseStack, buffers, track, nowTick, 0, track.cutoffTime(), time -> {
            BladeRig.Segment reference = track.clip().sampleReferenceBlade(time);
            return new Vector3f(reference.base()).lerp(reference.tip(), CENTER_RATIO).sub(cameraPosition).rotate(inverseCamera);
        });
    }

    static void renderTrack(PoseStack poseStack, MultiBufferSource buffers, WeaponTrail.Track track, double nowTick, float first, float last, CenterSampler sampler) {
        float time = track.getTime(nowTick);
        for (ViewmodelAnimation.NotifyState state : track.clip().states()) {
            if (!state.type().equals("trail"))
                continue;

            float from = Math.max(first, Math.max(state.start(), time - WeaponTrail.LIFETIME));
            float to = Math.min(Math.min(state.end(), time), Math.min(last, track.cutoffTime()));
            if (from >= to)
                continue;

            renderWindow(poseStack, buffers, track.clip().duration(), sampler, from, to, time);
        }
    }

    private static void renderWindow(PoseStack poseStack, MultiBufferSource buffers, float duration, CenterSampler sampler, float from, float to, float nowTime) {
        List<CenterPoint> points = collectPoints(duration, sampler, from, to, nowTime);
        boolean colorOnly = CleaveRenderTypes.useColorTrail();
        VertexConsumer consumer = buffers.getBuffer(colorOnly ? CleaveRenderTypes.COLOR_TRAIL : CleaveRenderTypes.WEAPON_TRAIL);
        WeaponTrailTexture contour = colorOnly ? new WeaponTrailTexture() : null;
        PoseStack.Pose matrix = poseStack.last();

        Vector3f previousSide = null;
        TrailPoint previousSection = null;

        for (int i = 0; i < points.size(); i++) {
            CenterPoint previous = points.get(Math.max(0, i - 1));
            CenterPoint current = points.get(i);
            CenterPoint next = points.get(Math.min(points.size() - 1, i + 1));

            Vector3f side = calculateSide(previous.position(), current.position(), next.position(), previousSide);

            float speed = calculateSpeed(previous, current, next);
            float taper = calculateTaper(current.time(), from, to);
            float width = calculateWidth(speed, taper);
            TrailPoint section = createSection(current, side, width);
            if (previousSection != null) {
                if (contour != null)
                    contour.emit(consumer, matrix, previousSection.segment(), section.segment(), previousSection.u(), section.u(), previousSection.life(), section.life());
                else
                    emitQuad(consumer, matrix, previousSection, section);
            }

            previousSide = side;
            previousSection = section;
        }
    }

    private static List<CenterPoint> collectPoints(float duration, CenterSampler sampler, float from, float to, float nowTime) {
        List<CenterPoint> points = new ArrayList<>();
        points.add(sampleCenter(duration, sampler, from, nowTime));

        int first = Mth.floor(from * WeaponTrail.SAMPLE_RATE) + 1;
        for (int i = first; ; i++) {
            float time = (float) i / WeaponTrail.SAMPLE_RATE;
            if (time >= to - EPSILON)
                break;
            if (time > from + EPSILON)
                points.add(sampleCenter(duration, sampler, time, nowTime));
        }

        if (points.size() == 1) {
            float middle = (from + to) * 0.5F;
            points.add(sampleCenter(duration, sampler, middle, nowTime));
        }

        points.add(sampleCenter(duration, sampler, to, nowTime));
        return points;
    }

    private static CenterPoint sampleCenter(float duration, CenterSampler sampler, float time, float nowTime) {
        float age = Math.max(0.0F, nowTime - time);
        float life = 1.0F - Mth.clamp(age / WeaponTrail.LIFETIME, 0.0F, 1.0F);
        return new CenterPoint(sampler.sample(time), time, time / duration, life);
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

    private static float calculateSpeed(CenterPoint previous, CenterPoint current, CenterPoint next) {
        float deltaTime = next.time() - previous.time();
        if (deltaTime <= EPSILON)
            return 0.0f;

        float distance = previous.position().distance(current.position()) + current.position().distance(next.position());
        return distance / deltaTime;
    }

    private static float calculateTaper(float time, float from, float to) {
        float duration = to - from;

        if (duration <= EPSILON)
            return 0.0f;

        float headDuration = Math.min(HEAD_TAPER_TIME, duration * 0.5f);
        float tailDuration = Math.min(TAIL_TAPER_TIME, duration * 0.5f);

        float head = smoothstep((to - time) / headDuration);
        float tail = smoothstep((time - from) / tailDuration);

        return head * tail;
    }

    private static float calculateWidth(float speed, float taper) {
        float t = smoothstep((speed - MIN_SPEED) / (MAX_SPEED - MIN_SPEED));
        float width = Mth.lerp(t, MIN_HALF_WIDTH, MAX_HALF_WIDTH);

        return width * taper;
    }

    private static TrailPoint createSection(CenterPoint point, Vector3f side, float halfWidth) {
        Vector3f offset = new Vector3f(side).mul(halfWidth);
        Vector3f left = new Vector3f(point.position()).sub(offset);
        Vector3f right = new Vector3f(point.position()).add(offset);

        return new TrailPoint(new BladeRig.Segment(left, right), point.u(), point.life());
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

    private static float smoothstep(float value) {
        float t = Mth.clamp(value, 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}
