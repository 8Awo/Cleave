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
    private static final float VANILLA_USE_MOVEMENT_MULTIPLIER = 0.2F;
    private static final float GUARD_MOVEMENT_MULTIPLIER = 0.6F;

    private static final int LIFT_BLEND_TICKS = 3;
    private static final double MIN_LIFT_VELOCITY = 0.05;
    private static final double MAX_LIFT_VELOCITY = 0.08;

    private static final int PLUNGE_LOOK_BLEND_TICKS = 16;
    private static final int RISING_LIFT_BLEND_TICKS = 5;
    private static int aerialLiftDuration = LIFT_BLEND_TICKS;

    private static LocalPlayer controllerPlayer;
    private static AnimationController controller;
    private static final ViewmodelInertia INERTIA = new ViewmodelInertia();
    private static final CameraImpulse CAMERA_IMPULSE = new CameraImpulse();
    private static final GuardImpact GUARD_IMPACT = new GuardImpact();

    private static LocalPlayer combatPlayer;
    private static ClientLevel combatLevel;

    private static Phase combatPhase = Phase.IDLE;
    private static int combatPhaseTick;
    private static int guardBashStartTick = -1;

    private static GreatswordAim rotationAnchor;
    private static boolean aerialAttackUsed;

    private static float plungeStartPitch;
    private static int aerialLiftTick = LIFT_BLEND_TICKS;
    private static double aerialLiftTarget;

    private static LocalPlayer attackInputPlayer;
    private static ClientLevel attackInputLevel;

    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(ViewmodelAnimation.INSTANCE);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        tickAttackInput();
        tickAerialLift(player);
        syncController(player);
        tickPlungeRotation(player);

        if (player != null && player.onGround())
            aerialAttackUsed = false;

        getRotationAnchor(player);
        if (controller == null)
            return;
        controller.tick(player.tickCount, getHorizontalSpeed(player), player.isSprinting(), player.onGround(), isGuarding(player), player.isCrouching());

        updateInertia(player);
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
        aerialLiftDuration = LIFT_BLEND_TICKS;
        aerialLiftTick = aerialLiftDuration;
        aerialLiftTarget = 0.0;

        rotationAnchor = null;
        controller = null;
        controllerPlayer = null;
        INERTIA.reset();
        CAMERA_IMPULSE.reset();
    }

    @SubscribeEvent
    public static void onMouseAttack(InputEvent.MouseButton.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.keyAttack.matchesMouse(event.getButton()))
            handleAttackInput(event.getAction());
    }

    @SubscribeEvent
    public static void onKeyboardAttack(InputEvent.Key event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.keyAttack.matches(event.getKey(), event.getScanCode()))
            handleAttackInput(event.getAction());
    }

    @SubscribeEvent
    public static void onVanillaAttack(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!event.isAttack() || !GreatswordTwoHanded.isHoldingMainHand(player))
            return;

        event.setSwingHand(false);
        event.setCanceled(true);
    }

    private static void handleAttackInput(int action) {
        if (action == InputConstants.PRESS)
            requestAttack();
        else if (action == InputConstants.RELEASE)
            finishAttackInput(false);
    }

    private static void finishAttackInput(boolean cancelled) {
        if (attackInputPlayer == null)
            return;

        Minecraft minecraft = Minecraft.getInstance();
        boolean sameSession = minecraft.player == attackInputPlayer && minecraft.level == attackInputLevel;

        attackInputPlayer = null;
        attackInputLevel = null;

        if (!sameSession || minecraft.getConnection() == null)
            return;

        boolean cancel = cancelled || !canReceiveAttackInput(minecraft);
        PacketDistributor.sendToServer(cancel ? AttackRequestPayload.CANCEL : AttackRequestPayload.RELEASE);
    }

    private static void tickAttackInput() {
        if (attackInputPlayer == null)
            return;

        Minecraft minecraft = Minecraft.getInstance();
        if (!canReceiveAttackInput(minecraft)
                || minecraft.player != attackInputPlayer
                || minecraft.level != attackInputLevel
                || minecraft.player.isUsingItem()
                || !minecraft.options.keyAttack.isDown())
            finishAttackInput(true);
    }

    private static void requestAttack() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!canReceiveAttackInput(minecraft) || attackInputPlayer != null)
            return;

        LocalPlayer player = minecraft.player;
        if (isGuarding(player)) {
            PacketDistributor.sendToServer(GuardBashRequestPayload.INSTANCE);
            return;
        }

        if (player.isUsingItem())
            return;

        attackInputPlayer = player;
        attackInputLevel = minecraft.level;

        PacketDistributor.sendToServer(AttackRequestPayload.PRESS);
    }

    private static boolean canReceiveAttackInput(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        return minecraft.screen == null
                && minecraft.getOverlay() == null
                && minecraft.mouseHandler.isMouseGrabbed()
                && player != null
                && player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && GreatswordTwoHanded.canUse(player);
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

    private static boolean isGuarding(LocalPlayer player) {
        return player != null && player.isUsingItem() && GreatswordTwoHanded.isGreatsword(player.getUseItem());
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

        boolean fromRising = combatPhase == Phase.RISING_ATTACK;
        rotationAnchor = null;

        boolean continuingAttack = combatPhase == Phase.ATTACK_PREPARE && phase == Phase.ATTACK_01;
        combatPhase = phase;
        if (!continuingAttack)
            combatPhaseTick = player.tickCount;

        if (phase == Phase.GUARD_BASH)
            guardBashStartTick = player.tickCount;
        if (phase == Phase.AERIAL_ATTACK) {
            aerialAttackUsed = true;
            startAerialLift(player, fromRising);
        }

        if (controller != null)
            controller.applyCombatPhase(phase, player.tickCount, 0, isGuarding(player));

        if (phase == Phase.PLUNGE_RECOVERY && controller != null)
            CAMERA_IMPULSE.trigger(220.0F, 0.0F);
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
            case HitFeedbackPayload.RISING -> combatPhase == Phase.RISING_ATTACK;
            case HitFeedbackPayload.HEAVY -> combatPhase == Phase.HEAVY_ATTACK;
            default -> false;
        };

        if (!matchingAttack)
            return;

        int extraHits = Math.min(payload.hitCount() - 1, 3);
        float strength = 1.0F + extraHits * 0.1F;

        double hitStopTicks = switch (payload.attackIndex()) {
            case 1 -> 2.0;
            case 2 -> 2.5;
            case HitFeedbackPayload.RISING -> 1.5;
            case HitFeedbackPayload.AERIAL, HitFeedbackPayload.GUARD_BASH -> 1.0;
            case HitFeedbackPayload.HEAVY -> 2.5;
            default -> 0.0;
        };

        if (hitStopTicks > 0.0)
            controller.triggerHitStop(player.tickCount, hitStopTicks);

        switch (payload.attackIndex()) {
            case 1 -> CAMERA_IMPULSE.trigger(-240.0F * strength, 85.0F * strength);
            case 2 -> CAMERA_IMPULSE.trigger(-300.0F * strength, -110.0F * strength);
            case HitFeedbackPayload.RISING -> CAMERA_IMPULSE.trigger(-220.0F * strength, 0.0F);
            case HitFeedbackPayload.AERIAL -> CAMERA_IMPULSE.trigger(-140.0F * strength, 45.0F * strength);
            case HitFeedbackPayload.GUARD_BASH -> CAMERA_IMPULSE.trigger(-100.0F * strength, 0.0F);
            case HitFeedbackPayload.HEAVY -> CAMERA_IMPULSE.trigger(-320.0F * strength, 0.0F);
        }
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

    public static Phase getCombatPhase() {
        return combatPhase;
    }

    public static float getCombatElapsed(LocalPlayer player, float partialTick) {
        return Math.max(0.0F, player.tickCount - combatPhaseTick + partialTick);
    }

    public static float getGuardBashProgress(LocalPlayer player, float partialTick) {
        if (guardBashStartTick < 0)
            return 1.0F;

        float elapsed = player.tickCount - guardBashStartTick + partialTick;
        return Mth.clamp(elapsed / GreatswordGuardBash.COOLDOWN_TICKS, 0.0F, 1.0F);
    }

    public static boolean hasUsedAerialAttack() {
        return aerialAttackUsed;
    }

    private static void startAerialLift(LocalPlayer player, boolean fromRising) {
        if (player.onGround())
            return;

        Vec3 velocity = player.getDeltaMovement();
        aerialLiftDuration = fromRising ? RISING_LIFT_BLEND_TICKS : LIFT_BLEND_TICKS;
        aerialLiftTarget = Math.clamp(velocity.y * 0.5, MIN_LIFT_VELOCITY, MAX_LIFT_VELOCITY);
        aerialLiftTick = 0;

        if (!fromRising && velocity.y < 0.025)
            player.setDeltaMovement(velocity.x, 0.025, velocity.z);
    }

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

    private static float samplePlungePitch(float elapsed) {
        float alpha = Math.clamp(elapsed / PLUNGE_LOOK_BLEND_TICKS, 0.0F, 1.0F);
        alpha = alpha * alpha * (3.0F - 2.0F * alpha);

        return Mth.lerp(alpha, plungeStartPitch, 0.0F);
    }

    public static float getBaseCameraPitch(LocalPlayer player, float vanillaPitch, float partialTick) {
        if (!isPlungePitchLocked(player))
            return vanillaPitch;

        float elapsed = player.tickCount - combatPhaseTick - 1.0F + partialTick;
        return samplePlungePitch(elapsed);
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

        GreatswordAttack attack = getCurrentAttack();

        int elapsed = player.tickCount - combatPhaseTick;
        if (attack == null || !attack.isSwinging(elapsed)) {
            rotationAnchor = null;
            return null;
        }

        if (rotationAnchor == null)
            rotationAnchor = new GreatswordAim(player.getYRot(), player.getXRot());

        return rotationAnchor;
    }

    public static float getRotationRelease(LocalPlayer player) {
        GreatswordAttack attack = getCurrentAttack();

        if (attack == null)
            return 1.0F;

        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        float elapsed = player.tickCount - combatPhaseTick + partialTick;

        float start = attack.hitTick;
        float end = attack.getSwingEndTick() + 1.0F;

        float t = Mth.clamp((elapsed - start) / (end - start), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static GreatswordAttack getCurrentAttack() {
        return switch (combatPhase) {
            case ATTACK_01 -> GreatswordAttack.FIRST;
            case ATTACK_02 -> GreatswordAttack.SECOND;
            case AERIAL_ATTACK -> GreatswordAttack.AERIAL;
            case RISING_ATTACK -> GreatswordAttack.RISING;
            case HEAVY_ATTACK -> GreatswordAttack.HEAVY;
            default -> null;
        };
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

        double nowTick = controller.getAnimationTick(player.tickCount + (double) partialTick);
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

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        ViewmodelAnimation.Pose pose = getCameraPose(event.getCamera(), (float) event.getPartialTick());
        if (pose != null)
            GreatswordCameraAnimator.applyFov(event, pose);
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

    public static boolean hasCustomViewmodel() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        return minecraft.getCameraEntity() == player && hasActiveController(player);
    }

    private static boolean hasActiveController(LocalPlayer player) {
        return canRender(player)
                && controller != null
                && controllerPlayer == player
                && controller.clips() == ViewmodelAnimation.INSTANCE.getClips();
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
        if (camera.getEntity() != player)
            return null;

        return getPose(player, partialTick);
    }

    private static ViewmodelAnimation.Pose getPose(LocalPlayer player, float partialTick) {
        if (!hasActiveController(player))
            return null;

        return controller.sample(player.tickCount + (double) partialTick);
    }

    private static float getHorizontalSpeed(LocalPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance > 1.0)
            return 0.0f;

        return (float) (distance * 20.0);
    }

    private static void updateInertia(LocalPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        float lateralSpeed = 0.0F;
        float forwardSpeed = 0.0F;

        if (dx * dx + dz * dz <= 1.0) {
            float yaw = player.getYRot() * Mth.DEG_TO_RAD;
            double sin = Mth.sin(yaw);
            double cos = Mth.cos(yaw);
            lateralSpeed = (float) ((dx * -cos + dz * -sin) * 20.0);
            forwardSpeed = (float) ((dx * -sin + dz * cos) * 20.0);
        }

        INERTIA.tick(lateralSpeed, forwardSpeed, getVerticalSpeed(player), player.onGround(), controller.isLocomotion(), player.isCrouching() && isGuarding(player));
    }

    private static float getVerticalSpeed(LocalPlayer player) {
        double dy = player.getY() - player.yo;
        if (Math.abs(dy) > 4.0)
            return 0.0f;

        return (float) (dy * 20.0);
    }
}
