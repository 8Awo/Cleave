package com.dh.heavymetal.feature.greatsword.aerial;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

public final class AerialMotion {
    private static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "aerial_gravity");

    private static final double GRAVITY_MULTIPLIER = 0.2;
    private static final double MIN_LIFT_VELOCITY = 0.1;
    private static final float AIR_CONTROL_MULTIPLIER = 0.5F;

    private static final int SUSPEND_TICKS = 16;
    private static final int RESTORE_TICKS = 4;

    private static final Map<ServerPlayer, State> STATES = new HashMap<>();

    private static final class State {
        final int startTick;
        final ItemStack weapon;

        boolean active = true;

        State(ServerPlayer player) {
            startTick = player.tickCount;
            weapon = player.getMainHandItem();
        }
    }

    public static void tick(ServerPlayer player) {
        State state = STATES.get(player);
        if (state == null)
            return;

        if (player.onGround() || !player.isAlive()) {
            clear(player);
            return;
        }

        if (!state.active)
            return;

        if (!isValid(player) || player.getMainHandItem() != state.weapon) {
            stop(player, state);
            return;
        }

        int elapsed = player.tickCount - state.startTick;
        if (elapsed < SUSPEND_TICKS)
            return;

        if (elapsed >= SUSPEND_TICKS + RESTORE_TICKS) {
            stop(player, state);
            return;
        }

        double alpha = Math.clamp((double) (elapsed - SUSPEND_TICKS) / RESTORE_TICKS, 0.0, 1.0);
        alpha = alpha * alpha * (3.0 - 2.0 * alpha);

        double gravity = GRAVITY_MULTIPLIER + (1.0 - GRAVITY_MULTIPLIER) * alpha;
        setGravityMultiplier(player, gravity);
    }

    public static boolean start(ServerPlayer player) {
        if (!isValid(player) || player.onGround())
            return false;
        if (STATES.containsKey(player))
            return false;
        if (player.getAttribute(Attributes.GRAVITY) == null)
            return false;

        STATES.put(player, new State(player));
        Vec3 velocity = player.getDeltaMovement();
        double vertical = Math.max(velocity.y * 0.5, MIN_LIFT_VELOCITY);

        player.setDeltaMovement(velocity.x, vertical, velocity.z);
        player.hasImpulse = true;
        player.hurtMarked = true;
        setGravityMultiplier(player, GRAVITY_MULTIPLIER);

        return true;
    }

    private static void stop(ServerPlayer player, State state) {
        state.active = false;
        setGravityMultiplier(player, 1.0);
    }

    public static void clear(ServerPlayer player) {
        STATES.remove(player);
        setGravityMultiplier(player, 1.0);
    }

    private static void setGravityMultiplier(ServerPlayer player, double multiplier) {
        AttributeInstance attribute = player.getAttribute(Attributes.GRAVITY);
        if (attribute == null)
            return;

        AttributeModifier existing = attribute.getModifier(MODIFIER_ID);
        if (multiplier >= 1.0) {
            if (existing != null)
                attribute.removeModifier(MODIFIER_ID);

            return;
        }

        double amount = multiplier - 1.0;
        if (existing != null && existing.amount() == amount)
            return;

        attribute.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    public static float getAirControlMultiplier(Player player) {
        AttributeInstance attribute = player.getAttribute(Attributes.GRAVITY);
        if (attribute == null)
            return 1.0F;

        AttributeModifier modifier = attribute.getModifier(MODIFIER_ID);
        if (modifier == null)
            return 1.0F;

        double gravity = 1.0 + modifier.amount();
        double alpha = Math.clamp((gravity - GRAVITY_MULTIPLIER) / (1.0 - GRAVITY_MULTIPLIER), 0.0, 1.0);

        return Mth.lerp((float) alpha, AIR_CONTROL_MULTIPLIER, 1.0F);
    }

    private static boolean isValid(ServerPlayer player) {
        return player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && !player.isPassenger()
                && !player.isFallFlying()
                && !player.getAbilities().flying
                && !player.isInWater()
                && !player.isInLava()
                && !player.onClimbable()
                && !player.isNoGravity()
                && !player.isUsingItem()
                && GreatswordTwoHanded.canUse(player);
    }
}