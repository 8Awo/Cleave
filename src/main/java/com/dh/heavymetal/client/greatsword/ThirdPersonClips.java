package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.HeavyMetal;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.BufferedReader;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

public final class ThirdPersonClips extends SimplePreparableReloadListener<Map<ThirdPersonClips.Motion, ThirdPersonClips.Clip>> {
    public static final ThirdPersonClips INSTANCE = new ThirdPersonClips();
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "animations/greatsword/third_person.json");

    enum Motion {
        EQUIP, IDLE, WALK, SPRINT, CROUCH_IDLE, CROUCH_WALK, AIRBORNE,
        GUARD_ENTER, GUARD_IDLE, GUARD_EXIT, GUARD_BASH,
        ATTACK_01, ATTACK_02, RECOVERY_01, RECOVERY_02,
        AERIAL_ATTACK, AERIAL_ATTACK_COMBO, RISING_ATTACK, PLUNGE, PLUNGE_RECOVERY
    }

    // Model pixels and degrees. Positive yaw turns toward the main hand, positive lift points up.
    static final int TIME = 0, TWIST = 1, LEAN = 2, REACH_YAW = 3, REACH_LIFT = 4, REACH = 5;
    static final int BLADE_YAW = 6, BLADE_LIFT = 7, ROLL = 8, STRIDE = 9, BRACE = 10;
    static final int BANK = 11, HEAD_YAW = 12, HEAD_PITCH = 13, CHANNELS = 14;

    private Map<Motion, Clip> clips = Map.of();

    @Override
    protected Map<Motion, Clip> prepare(ResourceManager manager, ProfilerFiller profiler) {
        try (BufferedReader reader = manager.openAsReader(FILE)) {
            return read(reader);
        } catch (Exception e) {
            LogUtils.getLogger().error("Unable to load {}", FILE, e);
            return Map.of();
        }
    }

    static Map<Motion, Clip> read(BufferedReader reader) {
        Map<Motion, Clip> result = new EnumMap<>(Motion.class);
        Gson gson = new Gson();
        JsonObject data = gson.fromJson(reader, JsonObject.class);
        for (Motion motion : Motion.values()) {
            String key = motion.name().toLowerCase(Locale.ROOT);
            float[][] keys = gson.fromJson(data.get(key), float[][].class);
            if (keys == null || keys.length < 2)
                throw new IllegalArgumentException("Missing animation " + key);

            float previous = -1;
            for (float[] frame : keys) {
                if (frame == null || frame.length != CHANNELS || frame[TIME] <= previous || frame[REACH] <= 0
                        || frame[BRACE] < 0 || frame[BRACE] > 1)
                    throw new IllegalArgumentException("Invalid keyframe in " + key);
                for (float value : frame) {
                    if (!Float.isFinite(value))
                        throw new IllegalArgumentException("Non-finite keyframe in " + key);
                }
                previous = frame[TIME];
            }
            if (keys[0][TIME] != 0)
                throw new IllegalArgumentException("Missing initial pose in " + key);

            result.put(motion, new Clip(keys));
        }
        return result;
    }

    @Override
    protected void apply(Map<Motion, Clip> prepared, ResourceManager manager, ProfilerFiller profiler) {
        if (!prepared.isEmpty())
            clips = prepared;
    }

    Clip get(Motion motion) {
        return clips.get(motion);
    }

    static final class Clip {
        private final float[][] keys;
        private final float[][] slopes;

        Clip(float[][] keys) {
            this.keys = keys;
            slopes = new float[keys.length][CHANNELS];

            // Monotone cubic interpolation keeps the swing flowing through contact without overshooting holds.
            for (int i = 1; i < keys.length - 1; i++) {
                float[] a = keys[i - 1], b = keys[i], c = keys[i + 1];
                for (int j = 1; j < CHANNELS; j++) {
                    float before = (b[j] - a[j]) / (b[TIME] - a[TIME]);
                    float after = (c[j] - b[j]) / (c[TIME] - b[TIME]);
                    if (before * after > 0)
                        slopes[i][j] = 2 * before * after / (before + after);
                }
            }
        }

        float duration() {
            return keys[keys.length - 1][TIME];
        }

        void sample(float tick, float[] pose) {
            int i = 0;
            while (i < keys.length - 2 && keys[i + 1][TIME] < tick)
                i++;

            float[] a = keys[i], b = keys[i + 1];
            float span = b[TIME] - a[TIME];
            float t = Math.clamp((tick - a[TIME]) / span, 0.0F, 1.0F);
            float blend = t * t * (3 - 2 * t);
            float slope = span * t * (1 - t);
            for (int j = 1; j < CHANNELS; j++)
                pose[j] = a[j] + (b[j] - a[j]) * blend + slope * ((1 - t) * slopes[i][j] - t * slopes[i + 1][j]);
        }
    }
}
