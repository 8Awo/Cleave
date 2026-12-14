package com.dh.cleave.client.animation;

import com.dh.cleave.Cleave;
import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;

public final class ViewmodelAnimation extends SimplePreparableReloadListener<ViewmodelAnimation.Clips> {
    private static final Gson GSON = new Gson();
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final Set<String> NOTIFY_TYPES = Set.of("sound", "hit", "equip_sound");

    public static final ViewmodelAnimation INSTANCE = new ViewmodelAnimation();

    private Clips clips;

    public record Frame(float[] position, float[] rotation, float[] cameraPosition, float[] cameraRotation, float cameraFovOffset, ArmFrame rightArm, ArmFrame leftArm) {}
    public record Pose(Vector3f position, Quaternionf rotation, Vector3f cameraPosition, Quaternionf cameraRotation, float cameraFovOffset, ArmPose rightArm, ArmPose leftArm) {
        public static Pose blend(Pose a, Pose b, float alpha) {
            alpha = Mth.clamp(alpha, 0.0f, 1.0f);
            return new Pose(
                    new Vector3f(a.position()).lerp(b.position(), alpha),
                    new Quaternionf(a.rotation()).slerp(b.rotation(), alpha).normalize(),
                    new Vector3f(a.cameraPosition()).lerp(b.cameraPosition(), alpha),
                    new Quaternionf(a.cameraRotation()).slerp(b.cameraRotation(), alpha).normalize(),
                    Mth.lerp(alpha, a.cameraFovOffset(), b.cameraFovOffset()),
                    blendArm(a.rightArm(), b.rightArm(), alpha),
                    blendArm(a.leftArm(), b.leftArm(), alpha)
            );
        }

        private static ArmPose blendArm(ArmPose a, ArmPose b, float alpha) {
            if (a == null)
                return b;
            if (b == null)
                return a;
            return new ArmPose(
                    new Vector3f(a.position()).lerp(b.position(), alpha),
                    new Quaternionf(a.rotation()).slerp(b.rotation(), alpha).normalize()
            );
        }
    }

    public record ArmFrame(float[] position, float[] rotation) {}
    public record ArmPose(Vector3f position, Quaternionf rotation) {}
    public record Clips(Clip idle, Clip attack, Clip equip, Clip walk, Clip sprint, Clip airborne, Clip attack2, Clip recovery1, Clip recovery2,
                        Clip guard, Clip guardEnter, Clip guardExit, Clip crouchIdle, Clip crouchWalk, Clip guardBash, Clip aerialAttack, Clip aerialAttackCombo,
                        Clip plungeEnter, Clip plungeImpact, Clip plungeRecovery, Clip risingAttack) {}

    public record Clip(float duration, Frame[] frames, Notify[] notifies, NotifyState[] states, BladeRig blade) {
        public Clip {
            if (notifies == null)
                notifies = new Notify[0];
            if (states == null)
                states = new NotifyState[0];
        }

        public Pose sample(float time) {
            float progress = duration > 0.0f ? Mth.clamp(time / duration, 0.0f, 1.0f) : 0.0f;
            float frameIndex = progress * (frames.length - 1);

            int first = Mth.floor(frameIndex);
            int second = Math.min(first + 1, frames.length - 1);
            float alpha = frameIndex - first;

            Frame a = frames[first];
            Frame b = frames[second];

            Vector3f position = toVector(a.position()).lerp(toVector(b.position()), alpha);
            Quaternionf rotation = toQuaternion(a.rotation()).slerp(toQuaternion(b.rotation()), alpha);

            Vector3f cameraPosition = toVector(a.cameraPosition()).lerp(toVector(b.cameraPosition()), alpha);
            Quaternionf cameraRotation = toQuaternion(a.cameraRotation()).slerp(toQuaternion(b.cameraRotation()), alpha);
            float cameraFovOffset = Mth.lerp(alpha, a.cameraFovOffset(), b.cameraFovOffset());

            ArmPose rightArm = sampleArm(a.rightArm(), b.rightArm(), alpha);
            ArmPose leftArm = sampleArm(a.leftArm(), b.leftArm(), alpha);

            return new Pose(position, rotation, cameraPosition, cameraRotation, cameraFovOffset, rightArm, leftArm);
        }

        private static ArmPose sampleArm(ArmFrame first, ArmFrame second, float alpha) {
            if (first == null || second == null)
                return null;

            Vector3f position = toVector(first.position()).lerp(toVector(second.position()), alpha);
            Quaternionf rotation = toQuaternion(first.rotation()).slerp(toQuaternion(second.rotation()), alpha);

            return new ArmPose(position, rotation);
        }

        public BladeRig.Segment sampleReferenceBlade(float time) {
            if (blade == null)
                return null;

            return blade.sampleReference(sample(time));
        }

        private static Vector3f toVector(float[] value) {
            return new Vector3f(value[0], value[1], value[2]);
        }

        private static Quaternionf toQuaternion(float[] value) {
            return new Quaternionf(value[0], value[1], value[2], value[3]).normalize();
        }
    }

    public record Notify(String type, float time) {}
    public record NotifyState(String type, float start, float end) {}

    @Override
    protected Clips prepare(ResourceManager manager, ProfilerFiller profiler) {
        try {
            return new Clips(
                    load(manager, "idle"),
                    loadAction(manager, "attack_01"),
                    load(manager, "equip"),
                    load(manager, "walk"),
                    load(manager, "sprint"),
                    load(manager, "airborne"),
                    loadAction(manager, "attack_02"),
                    loadAction(manager, "recovery_01"),
                    loadAction(manager, "recovery_02"),
                    loadAction(manager, "guard_idle"),
                    loadAction(manager, "guard_enter"),
                    loadAction(manager, "guard_exit"),
                    loadAction(manager, "crouch_idle"),
                    loadAction(manager, "crouch_walk"),
                    loadAction(manager, "guard_bash"),
                    loadAction(manager, "aerial_attack"),
                    loadAction(manager, "aerial_attack_combo"),
                    loadAction(manager, "plunge_enter"),
                    loadAction(manager, "plunge_impact"),
                    loadAction(manager, "plunge_recovery"),
                    loadAction(manager, "rising_attack")
            );
        } catch (Exception e) {
            LOGGER.error("Failed to load greatsword animations", e);
            return null;
        }
    }

    @Override
    protected void apply(Clips prepared, ResourceManager manager, ProfilerFiller profiler) {
        clips = prepared;
    }

    public Clips getClips() {
        return clips;
    }

    private static Clip loadAction(ResourceManager manager, String name) throws IOException {
        Clip clip = load(manager, name);
        if (clip.duration() <= 0.0f)
            throw new IOException("Action animation must have a positive duration: " + name);

        return clip;
    }

    private static Clip load(ResourceManager manager, String name) throws IOException {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Cleave.MOD_ID, "animations/greatsword/" + name + ".json");
        try (BufferedReader reader = manager.openAsReader(id)) {
            Clip clip = GSON.fromJson(reader, Clip.class);
            if (clip == null || clip.frames() == null || clip.frames().length == 0)
                throw new IOException("Invalid animation: " + id);
            if (!Float.isFinite(clip.duration()) || clip.duration() < 0.0F)
                throw new IOException("Invalid duration: " + id);

            for (Frame frame : clip.frames()) {
                if (frame == null || !hasTransform(frame.position(), frame.rotation()))
                    throw new IOException("Invalid frame: " + id);
                if (!hasTransform(frame.cameraPosition(), frame.cameraRotation()) || !Float.isFinite(frame.cameraFovOffset()))
                    throw new IOException("Invalid camera frame: " + id);
            }

            validateEvents(clip, id);
            validateBlade(clip, id);

            return clip;
        }
    }

    private static boolean hasTransform(float[] position, float[] rotation) {
        return position != null && position.length == 3 && rotation != null && rotation.length == 4;
    }

    private static void validateEvents(Clip clip, ResourceLocation id) throws IOException {
        for (Notify notify : clip.notifies()) {
            if (notify == null || notify.type() == null || !NOTIFY_TYPES.contains(notify.type()))
                throw new IOException("Invalid notify type: " + id);

            if (!Float.isFinite(notify.time()) || notify.time() < 0.0F || notify.time() > clip.duration())
                throw new IOException("Invalid notify time: " + id);
        }

        NotifyState[] states = clip.states();
        for (NotifyState state : states) {
            if (state == null || !"trail".equals(state.type()))
                throw new IOException("Invalid notify state type: " + id);

            if (!Float.isFinite(state.start()) || !Float.isFinite(state.end())
                    || state.start() < 0.0F || state.end() <= state.start() || state.end() > clip.duration())
                throw new IOException("Invalid notify state range: " + id);
        }

        Arrays.sort(clip.notifies(), Comparator.comparingDouble(Notify::time));
        Arrays.sort(states, Comparator.comparingDouble(NotifyState::start));

        for (int i = 1; i < states.length; i++)
            if (states[i].start() < states[i - 1].end())
                throw new IOException("Overlapping notify states: " + id);
    }

    private static void validateBlade(Clip clip, ResourceLocation id) throws IOException {
        BladeRig blade = clip.blade();
        if (blade == null)
            return;
        if (!isValidPoint(blade.base()) || !isValidPoint(blade.tip()))
            throw new IOException("Invalid blade sockets: " + id);

        float distance = Clip.toVector(blade.base()).distance(Clip.toVector(blade.tip()));
        if (!Float.isFinite(distance) || distance <= 0.0001F)
            throw new IOException("Invalid blade length: " + id);
    }

    private static boolean isValidPoint(float[] point) {
        if (point == null || point.length != 3)
            return false;

        for (float component : point)
            if (!Float.isFinite(component))
                return false;

        return true;
    }
}
