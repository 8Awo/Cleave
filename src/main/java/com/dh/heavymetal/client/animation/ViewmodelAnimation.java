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

    public record Frame(float[] position, float[] rotation) {};
    public record Pose(Vector3f position, Quaternionf rotation) {};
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

            Vector3f position = toPosition(a).lerp(toPosition(b), alpha);
            Quaternionf rotation = toRotation(a).slerp(toRotation(b), alpha);

            return new Pose(position, rotation);
        }

        private static Vector3f toPosition(Frame frame) {
            float[] p = frame.position();
            return new Vector3f(p[0], p[1], p[2]);
        }

        private static Quaternionf toRotation(Frame frame) {
            float[] q = frame.rotation();
            return new Quaternionf(q[0], q[1], q[2], q[3]).normalize();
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
