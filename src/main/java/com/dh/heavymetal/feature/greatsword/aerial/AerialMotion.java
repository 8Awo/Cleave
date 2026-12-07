package com.dh.heavymetal.feature.greatsword.aerial;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.feature.greatsword.GreatswordAttack;
import com.dh.heavymetal.feature.greatsword.GreatswordMovement;
import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import com.dh.heavymetal.feature.greatsword.enchantment.GreatswordEnchantments;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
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

    private static final double GRAVITY_MULTIPLIER = 0.1;
    private static final float AIR_CONTROL_MULTIPLIER = 0.3F;

    private static final int SUSPEND_TICKS = GreatswordAttack.AERIAL.getSwingEndTick() + 2;
    private static final int RESTORE_TICKS = 6;

    public static final float MAX_ATTACK_FALL_DISTANCE = 10.0F;
    private static final double PLUNGE_VELOCITY = -0.9;

    private static final Map<ServerPlayer, State> STATES = new HashMap<>();

    private static final class State {
        final int startTick;
        final ItemStack weapon;
        boolean plungeUsed;
        boolean plungePreparing;

        boolean active = true;

        State(ServerPlayer player) {
            startTick = player.tickCount;
            weapon = player.getMainHandItem();
        }
    }

    public static boolean start(ServerPlayer player) {
        if (!isValid(player) || player.onGround())
            return false;
        if (player.fallDistance > MAX_ATTACK_FALL_DISTANCE)
            return false;
        if (STATES.containsKey(player))
            return false;
        if (player.getAttribute(Attributes.GRAVITY) == null)
            return false;

        STATES.put(player, new State(player));
        setGravityMultiplier(player, GRAVITY_MULTIPLIER);

        return true;
    }

    public static void tick(ServerPlayer player) {
        State state = STATES.get(player);
        if (state == null)
            return;

        if (!player.isAlive() || player.onGround()) {
            clear(player);
            return;
        }

        if (!state.active && !state.plungePreparing)
            return;
        if (!isValid(player) || player.getMainHandItem() != state.weapon) {
            stop(player, state);
            return;
        }
        if (state.plungePreparing)
            return;

        int elapsed = player.tickCount - state.startTick;
        if (elapsed < SUSPEND_TICKS)
            return;

        if (elapsed >= SUSPEND_TICKS + RESTORE_TICKS) {
            stop(player, state);
            return;
        }

        double alpha = Math.clamp((double) (elapsed - SUSPEND_TICKS) / RESTORE_TICKS, 0.0, 1.0);
        alpha = alpha * alpha * (3.0 - 2.0 * alpha);

        setGravityMultiplier(player, Mth.lerp(alpha, GRAVITY_MULTIPLIER, 1.0));
    }

    public static boolean tryPreparePlunge(ServerPlayer player) {
        State state = STATES.get(player);
        if (state == null || state.plungeUsed)
            return false;
        if (!canPlunge(player, state))
            return false;

        state.plungeUsed = true;
        state.plungePreparing = true;
        state.active = false;

        setGravityMultiplier(player, 0.0);

        setPlungeVelocity(player, 0.0);

        return true;
    }

    public static boolean releasePlunge(ServerPlayer player) {
        State state = STATES.get(player);
        if (state == null || !state.plungePreparing)
            return false;
        if (!canPlunge(player, state))
            return false;

        stop(player, state);

        setPlungeVelocity(player, PLUNGE_VELOCITY);

        return true;
    }

    public static void cancelPlungePreparation(ServerPlayer player) {
        State state = STATES.get(player);
        if (state != null && state.plungePreparing)
            stop(player, state);
    }

    public static void clear(LivingEntity entity) {
        STATES.remove(entity);
        setGravityMultiplier(entity, 1.0);
    }

    public static boolean isActive(ServerPlayer player) {
        State state = STATES.get(player);

        return state != null
                && state.active
                && !player.onGround()
                && isValid(player)
                && player.getMainHandItem() == state.weapon;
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

    public static boolean isValidEnvironment(ServerPlayer player) {
        return !player.isPassenger()
                && !player.isFallFlying()
                && !player.getAbilities().flying
                && !player.isInWater()
                && !player.isInLava()
                && !player.onClimbable()
                && !player.isNoGravity();
    }

    private static boolean canPlunge(ServerPlayer player, State state) {
        return isValid(player)
                && !player.onGround()
                && player.getMainHandItem() == state.weapon
                && GreatswordEnchantments.hasPlungeAttack(player);
    }

    private static void setPlungeVelocity(ServerPlayer player, double verticalSpeed) {
        Vec3 velocity = player.getDeltaMovement();
        player.setDeltaMovement(velocity.x * 0.2, verticalSpeed, velocity.z * 0.2);
        player.hasImpulse = true;
        player.hurtMarked = true;
    }

    private static boolean isValid(ServerPlayer player) {
        return player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && isValidEnvironment(player)
                && !player.isUsingItem()
                && GreatswordTwoHanded.canUse(player)
                && GreatswordEnchantments.hasAerialAttack(player);
    }

    private static void stop(LivingEntity entity, State state) {
        state.active = false;
        state.plungePreparing = false;

        setGravityMultiplier(entity, 1.0);
    }

    private static void setGravityMultiplier(LivingEntity entity, double multiplier) {
        GreatswordMovement.applyMultiplier(entity.getAttribute(Attributes.GRAVITY), MODIFIER_ID, multiplier);
    }
}