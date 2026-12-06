package com.dh.heavymetal.feature.greatsword.aerial;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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

    private static final int SUSPEND_TICKS = 12;
    private static final int RESTORE_TICKS = 4;

    private static final double RISING_VELOCITY = 0.72;
    private static final int RISING_ASCENT_TICKS = 8;
    private static final int RISING_SUSPEND_TICKS = 32;
    private static final int RISING_RESTORE_TICKS = 4;

    private static final float MAX_ATTACK_FALL_DISTANCE = 1.5F;

    private static final Map<LivingEntity, State> STATES = new HashMap<>();

    private static final class State {
        final int startTick;
        final ItemStack weapon;
        final boolean rising;

        boolean active = true;
        boolean leftGround;

        State(LivingEntity entity, boolean rising) {
            this.startTick = entity.tickCount;
            this.rising = rising;
            this.leftGround = !entity.onGround();
            this.weapon = entity instanceof ServerPlayer player ? player.getMainHandItem() : ItemStack.EMPTY;
        }
    }

    public static void tick(LivingEntity entity) {
        State state = STATES.get(entity);
        if (state == null)
            return;

        int elapsed = entity.tickCount - state.startTick;

        if (!entity.isAlive()) {
            clear(entity);
            return;
        }

        if (!entity.onGround())
            state.leftGround = true;
        else if (state.leftGround || elapsed >= RISING_ASCENT_TICKS) {
            clear(entity);
            return;
        }

        if (!state.active)
            return;

        if (entity instanceof ServerPlayer player) {
            if (!isValid(player) || player.getMainHandItem() != state.weapon) {
                stop(player, state);
                return;
            }
        }

        if (entity instanceof Mob mob && !isValidMob(mob)) {
            clear(mob);
            return;
        }

        int ascentTicks = state.rising ? RISING_ASCENT_TICKS : 0;
        int suspendTicks = state.rising ? RISING_SUSPEND_TICKS : SUSPEND_TICKS;
        int restoreTicks = state.rising ? RISING_RESTORE_TICKS : RESTORE_TICKS;
        if (elapsed < ascentTicks)
            return;

        int airTime = elapsed - ascentTicks;
        if (airTime < suspendTicks) {
            setGravityMultiplier(entity, GRAVITY_MULTIPLIER);
            return;
        }

        if (airTime >= suspendTicks + restoreTicks) {
            stop(entity, state);
            return;
        }

        double alpha = Math.clamp((double) (airTime - suspendTicks) / restoreTicks, 0.0, 1.0);
        alpha = alpha * alpha * (3.0 - 2.0 * alpha);

        double gravity = Mth.lerp(alpha, GRAVITY_MULTIPLIER, 1.0);
        setGravityMultiplier(entity, gravity);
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

        STATES.put(player, new State(player, false));
        setGravityMultiplier(player, GRAVITY_MULTIPLIER);

        return true;
    }

    private static void stop(LivingEntity entity, State state) {
        state.active = false;
        setGravityMultiplier(entity, 1.0);
    }

    public static void clear(LivingEntity entity) {
        STATES.remove(entity);
        setGravityMultiplier(entity, 1.0);
    }

    private static void launch(LivingEntity entity, double horizontalMultiplier) {
        STATES.put(entity, new State(entity, true));

        Vec3 velocity = entity.getDeltaMovement();
        entity.setDeltaMovement(velocity.x * horizontalMultiplier, RISING_VELOCITY, velocity.z * horizontalMultiplier);
        entity.hasImpulse = true;
        entity.hurtMarked = true;
    }

    public static void launchPlayer(ServerPlayer player) {
        if (canLaunch(player))
            launch(player, 1.0);
    }

    public static boolean launchTarget(Mob target) {
        if (!isValidMob(target) || !target.onGround())
            return false;
        if (STATES.containsKey(target))
            return false;
        if (target.getAttribute(Attributes.GRAVITY) == null)
            return false;

        double resistance = target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        if (resistance >= 0.8)
            return false;

        launch(target, 0.25);

        return true;
    }

    public static boolean canLaunch(ServerPlayer player) {
        return isValid(player)
                && player.onGround()
                && !STATES.containsKey(player)
                && player.getAttribute(Attributes.GRAVITY) != null;
    }

    private static boolean isValidMob(Mob mob) {
        return mob.isAlive()
                && !mob.isPassenger()
                && !mob.isNoGravity()
                && !mob.isInWater()
                && !mob.isInLava()
                && !mob.onClimbable()
                && !mob.isFallFlying();
    }

    private static void setGravityMultiplier(LivingEntity entity, double multiplier) {
        AttributeInstance attribute = entity.getAttribute(Attributes.GRAVITY);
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

    public static boolean isActive(ServerPlayer player) {
        State state = STATES.get(player);

        return state != null
                && state.active
                && !player.onGround()
                && isValid(player)
                && player.getMainHandItem() == state.weapon;
    }
}