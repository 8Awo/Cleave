package com.dh.heavymetal.client.animation;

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

public final class ViewmodelAnimation extends SimplePreparableReloadListener<ViewmodelAnimation.Clips> {
    private static final Gson GSON = new Gson();
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final ViewmodelAnimation INSTANCE = new ViewmodelAnimation();

    private Clips clips;

    public record Frame(float[] position, float[] rotation, float[] cameraPosition, float[] cameraRotation, float cameraFovOffset) {};
    public record Pose(Vector3f position, Quaternionf rotation, Vector3f cameraPosition, Quaternionf cameraRotation, float cameraFovOffset) {};
    public record Clips(Clip idle, Clip attack) {};
    public record Clip(float duration, Frame[] frames) {
        public Pose sample(float time) {
            float progress = duration > 0.0f ? Mth.clamp(time / duration, 0.0f, 1.0f) : 0.0f;
            float frameIndex = progress * (frames.length - 1);

            int first = Mth.floor(frameIndex);
            int second = Math.min(first + 1, frames.length - 1);
            float alpha = frameIndex - first;

            Frame a = frames[first];
            Frame b = frames[second];

            Vector3f position = toVector(a.position()).lerp(toVector(b.position()), alpha);
            Quaternionf rotation = toQuaternion(a.rotation()).slerp(toQuaternion(b.rotation), alpha);

            Vector3f cameraPosition = toVector(a.cameraPosition()).lerp(toVector(b.cameraPosition()), alpha);
            Quaternionf cameraRotation = toQuaternion(a.cameraRotation()).slerp(toQuaternion(b.cameraRotation()), alpha);
            float cameraFovOffset = Mth.lerp(alpha, a.cameraFovOffset(), b.cameraFovOffset());

            return new Pose(position, rotation, cameraPosition, cameraRotation, cameraFovOffset);
        }

        private static Vector3f toVector(float[] value) {
            return new Vector3f(value[0], value[1], value[2]);
        }

        private static Quaternionf toQuaternion(float[] value) {
            return new Quaternionf(value[0], value[1], value[2], value[3]).normalize();
        }
    }

    private static Clip load(ResourceManager manager, String name) throws IOException {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("heavy_metal", "animations/greatsword/" + name + ".json");
        try(BufferedReader reader = manager.openAsReader(id)) {
            Clip clip = GSON.fromJson(reader, Clip.class);
            if (clip == null || clip.frames() == null || clip.frames().length == 0)
                throw new IOException("Invalid animation: " + id);
            if (!Float.isFinite(clip.duration()) || clip.duration() < 0.0F)
                throw new IOException("Invalid duration: " + id);

            for (Frame frame : clip.frames()) {
                if (frame == null || frame.position() == null || frame.position().length != 3 || frame.rotation() == null || frame.rotation().length != 4)
                    throw new IOException("Invalid frame: " + id);
                if (frame.cameraPosition() == null || frame.cameraPosition().length != 3 || frame.cameraRotation() == null || frame.cameraRotation().length != 4 || !Float.isFinite(frame.cameraFovOffset()))
                    throw new IOException("Invalid camera frame: " + id);
            }

            return clip;
        }
    }

    @Override
    protected Clips prepare(ResourceManager manager, ProfilerFiller profiler) {
        try {
            return new Clips(load(manager, "idle"), load(manager, "attack_01"));
        } catch(Exception e) {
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
}
