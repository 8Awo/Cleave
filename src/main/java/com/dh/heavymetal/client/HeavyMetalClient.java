package com.dh.heavymetal.client;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.client.animation.*;
import com.dh.heavymetal.client.greatsword.GreatswordCameraAnimator;
import com.dh.heavymetal.client.greatsword.GreatswordHandRenderer;
import com.dh.heavymetal.client.greatsword.GreatswordNotifyHandler;
import com.dh.heavymetal.feature.greatsword.*;
import com.dh.heavymetal.feature.greatsword.aerial.AerialMotion;
import com.dh.heavymetal.network.AttackRequestPayload;
import com.dh.heavymetal.network.CombatStatePayload.Phase;
import com.dh.heavymetal.network.GuardBashRequestPayload;
import com.dh.heavymetal.network.GuardImpactPayload;
import com.dh.heavymetal.network.HitFeedbackPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID, value = Dist.CLIENT)
public final class HeavyMetalClient {
    private static LocalPlayer controllerPlayer;
    private static AnimationController controller;
    private static final ViewmodelInertia INERTIA = new ViewmodelInertia();
    private static final CameraImpulse CAMERA_IMPULSE = new CameraImpulse();
    private static final GuardImpact GUARD_IMPACT = new GuardImpact();

    private static final float VANILLA_USE_MOVEMENT_MULTIPLIER = 0.2F;
    private static final float GUARD_MOVEMENT_MULTIPLIER = 0.6F;

    private static LocalPlayer combatPlayer;
    private static ClientLevel combatLevel;

    private static Phase combatPhase = Phase.IDLE;
    private static int combatPhaseTick;
    private static int guardBashStartTick = -1;

    private static GreatswordAim rotationAnchor;
    private static boolean aerialAttackUsed;

    private static final int LIFT_BLEND_TICKS = 3;
    private static final double MIN_LIFT_VELOCITY = 0.05;
    private static final double MAX_LIFT_VELOCITY = 0.08;

    private static final int PLUNGE_LOOK_BLEND_TICKS = 16;

    private static float plungeStartPitch;
    private static int aerialLiftTick = LIFT_BLEND_TICKS;
    private static double aerialLiftTarget;

    private static void tickAerialLift(LocalPlayer player) {
        if (aerialLiftTick >= LIFT_BLEND_TICKS)
            return;

        if (player == null || player.onGround() || !player.isAlive() || combatPhase != Phase.AERIAL_ATTACK || !GreatswordTwoHanded.canUse(player)) {
            aerialLiftTick = LIFT_BLEND_TICKS;
            return;
        }

        Vec3 velocity = player.getDeltaMovement();
        double alpha = 1.0 / (LIFT_BLEND_TICKS - aerialLiftTick);
        double vertical = Mth.lerp(alpha, velocity.y, aerialLiftTarget);
        player.setDeltaMovement(velocity.x, vertical, velocity.z);

        aerialLiftTick++;
    }

    private static float samplePlungePitch(float elapsed) {
        float alpha = Math.clamp(elapsed / PLUNGE_LOOK_BLEND_TICKS, 0.0F, 1.0F);
        alpha = alpha * alpha * (3.0F - 2.0F * alpha);

        return Mth.lerp(alpha, plungeStartPitch, 0.0F);
    }

    public static boolean isPlungePitchLocked(LocalPlayer player) {
        return player != null
                && player == combatPlayer
                && combatPhase == Phase.PLUNGE
                && !player.onGround()
                && canRender(player);
    }

    private static void tickPlungeRotation(LocalPlayer player) {
        if (!isPlungePitchLocked(player))
            return;

        float elapsed = player.tickCount - combatPhaseTick;
        player.xRotO = samplePlungePitch(elapsed - 1.0F);
        player.setXRot(samplePlungePitch(elapsed));
    }

    private static double smoothstep(double t) {
        return t * t * (3.0 - 2.0 * t);
    }

    private static void startAerialLift(LocalPlayer player) {
        if (player.onGround())
            return;

        Vec3 velocity = player.getDeltaMovement();
        aerialLiftTarget = Math.clamp(velocity.y * 0.5, MIN_LIFT_VELOCITY, MAX_LIFT_VELOCITY);
        aerialLiftTick = 0;

        if (velocity.y < 0.025)
            player.setDeltaMovement(velocity.x, 0.025, velocity.z);
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer player))
            return;
        if (player.isPassenger() || !GreatswordTwoHanded.canUse(player))
            return;

        Input input = event.getInput();
        if (isGuarding(player)) {
            float compensation = GUARD_MOVEMENT_MULTIPLIER / VANILLA_USE_MOVEMENT_MULTIPLIER;

            input.forwardImpulse *= compensation;
            input.leftImpulse *= compensation;
            return;
        }

        if (!player.onGround()) {
            float multiplier = AerialMotion.getAirControlMultiplier(player);
            if (multiplier >= 1.0F)
                return;

            float length = Mth.sqrt(input.forwardImpulse * input.forwardImpulse + input.leftImpulse * input.leftImpulse);
            float scale = multiplier / Math.max(1.0F, length);

            input.forwardImpulse *= scale;
            input.leftImpulse *= scale;
        }
    }

    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(ViewmodelAnimation.INSTANCE);
    }

    @SubscribeEvent
    public static void onMouseAttack(InputEvent.MouseButton.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getAction() == InputConstants.PRESS && minecraft.options.keyAttack.matchesMouse(event.getButton()))
            requestAttack();
    }

    @SubscribeEvent
    public static void onKeyboardAttack(InputEvent.Key event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getAction() == InputConstants.PRESS && minecraft.options.keyAttack.matches(event.getKey(), event.getScanCode()))
            requestAttack();
    }

    @SubscribeEvent
    public static void onVanillaAttack(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!event.isAttack() || !GreatswordTwoHanded.isHoldingMainHand(player))
            return;

        event.setSwingHand(false);
        event.setCanceled(true);
    }

    private static void requestAttack() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.getOverlay() != null || !minecraft.mouseHandler.isMouseGrabbed())
            return;

        LocalPlayer player = minecraft.player;
        if (player == null || !player.isAlive() || player.isSpectator() || player.isSleeping() || !GreatswordTwoHanded.canUse(player))
            return;

        if (isGuarding(player)) {
            PacketDistributor.sendToServer(GuardBashRequestPayload.INSTANCE);
            return;
        }

        if (player.isUsingItem())
            return;

        PacketDistributor.sendToServer(AttackRequestPayload.INSTANCE);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        ViewmodelAnimation.Pose pose = getPose(player, event.getPartialTick());

        if (pose == null)
            return;

        if (event.getHand() != InteractionHand.MAIN_HAND) {
            event.setCanceled(true);
            return;
        }

        float partialTick = event.getPartialTick();

        float roll = INERTIA.getRoll(partialTick);
        float pitch = INERTIA.getPitch(partialTick);
        float verticalOffset = INERTIA.getVerticalOffset(partialTick);

        double nowTick = player.tickCount + (double) partialTick;
        GreatswordHandRenderer.render(event, player, pose, roll, pitch, verticalOffset, controller.weaponTrail(), nowTick, GUARD_IMPACT.sample());
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        float partialTick = (float) event.getPartialTick();
        ViewmodelAnimation.Pose pose = getCameraPose(event.getCamera(), partialTick);
        if (pose == null)
            return;

        LocalPlayer player = Minecraft.getInstance().player;
        event.setPitch(getBaseCameraPitch(player, event.getPitch(), partialTick));

        CameraImpulse.Offset camera = CAMERA_IMPULSE.sample();
        GuardImpact.Offset guard = GUARD_IMPACT.sample();
        CameraImpulse.Offset combined = new CameraImpulse.Offset(camera.pitch() + guard.pitch() * 0.25F, camera.roll() + guard.roll() * 0.2F);

        GreatswordCameraAnimator.applyRotation(event, pose, combined, combatPhase == Phase.PLUNGE);
    }

    public static float getBaseCameraPitch(LocalPlayer player, float vanillaPitch, float partialTick) {
        if (!isPlungePitchLocked(player))
            return vanillaPitch;

        float elapsed = player.tickCount - combatPhaseTick - 1.0F + partialTick;
        return samplePlungePitch(elapsed);
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        ViewmodelAnimation.Pose pose = getCameraPose(event.getCamera(), (float) event.getPartialTick());
        if (pose != null)
            GreatswordCameraAnimator.applyFov(event, pose);
    }

    public static GreatswordAim getRotationAnchor(LocalPlayer player) {
        if (player == null || player != combatPlayer
                || Minecraft.getInstance().level != combatLevel
                || !player.isAlive() || player.isSpectator()
                || player.isSleeping() || player.isUsingItem()
                || !GreatswordTwoHanded.canUse(player)) {
            rotationAnchor = null;
            return null;
        }

        GreatswordAttack attack = switch (combatPhase) {
            case ATTACK_01 -> GreatswordAttack.FIRST;
            case ATTACK_02 -> GreatswordAttack.SECOND;
            case AERIAL_ATTACK -> GreatswordAttack.AERIAL;
            default -> null;
        };

        int elapsed = player.tickCount - combatPhaseTick;
        if (attack == null || !attack.isSwinging(elapsed)) {
            rotationAnchor = null;
            return null;
        }

        if (rotationAnchor == null)
            rotationAnchor = new GreatswordAim(player.getYRot(), player.getXRot());

        return rotationAnchor;
    }

    public static void onGuardImpact(GuardImpactPayload payload) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!isGuarding(player))
            return;

        syncController(player);
        if (controller == null || combatPhase != Phase.IDLE)
            return;

        float damage = payload.blockedDamage();
        if (!Float.isFinite(damage) || damage <= 0.0F)
            return;

        GUARD_IMPACT.trigger(damage);
    }

    private static boolean canRender(LocalPlayer player) {
        return player != null
                && player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && Minecraft.getInstance().options.getCameraType().isFirstPerson()
                && player.getMainArm() == HumanoidArm.RIGHT
                && GreatswordTwoHanded.canUse(player);
    }

    public static ViewmodelAnimation.Pose getCameraPose(Camera camera, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (!canRender(player) || camera.getEntity() != player)
            return null;

        return getPose(player, partialTick);
    }

    private static ViewmodelAnimation.Pose getPose(LocalPlayer player, float partialTick) {
        if (!canRender(player) || controller == null || controllerPlayer != player)
            return null;
        if (controller.clips() != ViewmodelAnimation.INSTANCE.getClips())
            return null;

        return controller.sample(player.tickCount + (double) partialTick);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        tickAerialLift(player);
        syncController(player);
        tickPlungeRotation(player);

        if (player != null && player.onGround())
            aerialAttackUsed = false;

        getRotationAnchor(player);
        if (controller == null)
            return;
        controller.tick(player.tickCount, getHorizontalSpeed(player), player.isSprinting(), player.onGround(), isGuarding(player), player.isCrouching());

        AnimationController.State state = controller.getState();

        boolean enabled = switch (state) {
            case IDLE, WALK, SPRINT, CROUCH_IDLE, CROUCH_WALK, AIRBORNE -> true;
            default -> false;
        };

        boolean crouchGuarding = player.isCrouching() && isGuarding(player);
        INERTIA.tick(getLateralSpeed(player), getForwardSpeed(player), getVerticalSpeed(player), player.onGround(), enabled, crouchGuarding);
    }

    @SubscribeEvent
    public static void onComputeFovModifier(ComputeFovModifierEvent event) {
        Player player = event.getPlayer();
        if (player != Minecraft.getInstance().player)
            return;

        AttributeInstance attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute == null)
            return;

        AttributeModifier modifier = attribute.getModifier(GreatswordMovement.MODIFIER_ID);
        if (modifier == null)
            return;

        double multiplier = 1.0 + modifier.amount();
        double walkingSpeed = player.getAbilities().getWalkingSpeed();
        if (multiplier <= 0.0 || walkingSpeed <= 0.0)
            return;

        double currentSpeed = attribute.getValue();
        double originalSpeed = currentSpeed / multiplier;

        double currentFactor = (currentSpeed / walkingSpeed + 1.0) * 0.5;
        double originalFactor = (originalSpeed / walkingSpeed + 1.0) * 0.5;

        float corrected = (float) (event.getFovModifier() * originalFactor / currentFactor);
        float effectScale = Minecraft.getInstance().options.fovEffectScale().get().floatValue();

        float correction = (corrected - event.getFovModifier()) * effectScale;
        event.setNewFovModifier(event.getNewFovModifier() + correction);
    }

    private static boolean isGuarding(LocalPlayer player) {
        return player != null && player.isUsingItem() && GreatswordTwoHanded.isGreatsword(player.getUseItem());
    }

    public static float getRotationRelease(LocalPlayer player) {
        GreatswordAttack attack = switch (combatPhase) {
            case ATTACK_01 -> GreatswordAttack.FIRST;
            case ATTACK_02 -> GreatswordAttack.SECOND;
            case AERIAL_ATTACK -> GreatswordAttack.AERIAL;
            default -> null;
        };

        if (attack == null)
            return 1.0F;

        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        float elapsed = player.tickCount - combatPhaseTick + partialTick;

        float start = attack.hitTick;
        float end = attack.getSwingEndTick() + 1.0F;

        float t = Mth.clamp((elapsed - start) / (end - start), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    public static void onCombatPhase(Phase phase) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;

        syncController(player);
        if (combatPhase == phase)
            return;
        if (phase == Phase.PLUNGE)
            plungeStartPitch = player.getXRot();

        rotationAnchor = null;
        combatPhase = phase;
        combatPhaseTick = player.tickCount;

        if (phase == Phase.GUARD_BASH)
            guardBashStartTick = player.tickCount;
        if (phase == Phase.AERIAL_ATTACK) {
            aerialAttackUsed = true;
            startAerialLift(player);
        }

        if (controller != null)
            controller.applyCombatPhase(phase, player.tickCount, 0, isGuarding(player));

        if (phase == Phase.PLUNGE_RECOVERY && controller != null)
            CAMERA_IMPULSE.trigger(220.0F, 0.0F);
    }

    public static float getGuardBashProgress(LocalPlayer player, float partialTick) {
        if (guardBashStartTick < 0)
            return 1.0F;

        float elapsed = player.tickCount - guardBashStartTick + partialTick;
        return Mth.clamp(elapsed / GreatswordGuardBash.COOLDOWN_TICKS, 0.0F, 1.0F);
    }

    private static void syncController(LocalPlayer player) {
        syncCombatSession(player);

        ViewmodelAnimation.Clips clips = ViewmodelAnimation.INSTANCE.getClips();
        if (!canRender(player) || clips == null) {
            controller = null;
            controllerPlayer = null;
            INERTIA.reset();
            return;
        }

        if (controller == null || controllerPlayer != player || controller.clips() != clips) {
            controllerPlayer = player;
            controller = new AnimationController(clips, player.tickCount, GreatswordNotifyHandler::onNotify);
            if (combatPhase != Phase.IDLE) {
                int elapsed = Math.max(0, player.tickCount - combatPhaseTick);
                controller.applyCombatPhase(combatPhase, player.tickCount, elapsed, isGuarding(player));
            }

            INERTIA.reset();
            CAMERA_IMPULSE.reset();
        }
    }

    private static void syncCombatSession(LocalPlayer player) {
        ClientLevel level = Minecraft.getInstance().level;
        if (combatPlayer == player && combatLevel == level)
            return;

        combatPlayer = player;
        combatLevel = level;

        combatPhase = Phase.IDLE;
        combatPhaseTick = 0;
        guardBashStartTick = -1;
        aerialAttackUsed = false;
        aerialLiftTick = LIFT_BLEND_TICKS;
        aerialLiftTarget = 0.0;

        rotationAnchor = null;
        controller = null;
        controllerPlayer = null;
        INERTIA.reset();
        CAMERA_IMPULSE.reset();
    }

    public static boolean hasUsedAerialAttack() {
        return aerialAttackUsed;
    }

    private static float getHorizontalSpeed(LocalPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance > 1.0)
            return 0.0f;

        return (float) (distance * 20.0);
    }

    public static boolean hasCustomViewmodel() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        return canRender(player)
                && minecraft.getCameraEntity() == player
                && controller != null
                && controllerPlayer == player
                && controller.clips() == ViewmodelAnimation.INSTANCE.getClips();
    }

    private static float getLateralSpeed(LocalPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        if (dx * dx + dz * dz > 1.0)
            return 0.0F;

        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double rightX = -Mth.cos(yaw);
        double rightZ = -Mth.sin(yaw);

        return (float) ((dx * rightX + dz * rightZ) * 20.0);
    }

    private static float getForwardSpeed(LocalPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        if (dx * dx + dz * dz > 1.0)
            return 0.0f;

        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double forwardX = -Mth.sin(yaw);
        double forwardZ = Mth.cos(yaw);

        return (float) ((dx * forwardX + dz * forwardZ) * 20.0);
    }

    private static float getVerticalSpeed(LocalPlayer player) {
        double dy = player.getY() - player.yo;
        if (Math.abs(dy) > 4.0)
            return 0.0f;

        return (float) (dy * 20.0);
    }

    public static void onHitFeedback(HitFeedbackPayload payload) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || payload.hitCount() <= 0)
            return;

        syncController(player);
        if (controller == null)
            return;

        boolean matchingAttack = switch (payload.attackIndex()) {
            case 1 -> combatPhase == Phase.ATTACK_01;
            case 2 -> combatPhase == Phase.ATTACK_02;
            case HitFeedbackPayload.GUARD_BASH -> combatPhase == Phase.GUARD_BASH;
            case HitFeedbackPayload.AERIAL -> combatPhase == Phase.AERIAL_ATTACK;
            default -> false;
        };

        if (!matchingAttack)
            return;

        if (payload.attackIndex() == HitFeedbackPayload.AERIAL) {
            float strength = 1.0F + Math.min(payload.hitCount() - 1, 3) * 0.18F;

            CAMERA_IMPULSE.trigger(-160.0F * strength, 60.0F * strength);
            return;
        }

        if (payload.attackIndex() == HitFeedbackPayload.GUARD_BASH) {
            float strength = 1.0F + Math.min(payload.hitCount() - 1, 3) * 0.18F;

            CAMERA_IMPULSE.trigger(-100.0F * strength, 0.0F);
            return;
        }

        float strength = 1.0F + Math.min(payload.hitCount() - 1, 3) * 0.36F;
        float pitch = -300.0F * strength;
        float roll = payload.attackIndex() == 1 ? 100.0F : -100.0F;

        CAMERA_IMPULSE.trigger(pitch, roll * strength);
    }

    public static Phase getCombatPhase() {
        return combatPhase;
    }

    public static float getCombatElapsed(LocalPlayer player, float partialTick) {
        return Math.max(0.0F, player.tickCount - combatPhaseTick + partialTick);
    }
}
