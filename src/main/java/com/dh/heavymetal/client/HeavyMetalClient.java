package com.dh.heavymetal.client;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.client.animation.AnimationController;
import com.dh.heavymetal.client.animation.CameraImpulse;
import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import com.dh.heavymetal.client.animation.ViewmodelInertia;
import com.dh.heavymetal.client.greatsword.GreatswordCameraAnimator;
import com.dh.heavymetal.client.greatsword.GreatswordHandRenderer;
import com.dh.heavymetal.client.greatsword.GreatswordNotifyHandler;
import com.dh.heavymetal.network.AttackRequestPayload;
import com.dh.heavymetal.network.HitFeedbackPayload;
import com.dh.heavymetal.registry.ModItems;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import com.dh.heavymetal.network.CombatStatePayload.Phase;
import net.minecraft.client.multiplayer.ClientLevel;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID, value = Dist.CLIENT)
public final class HeavyMetalClient {
    private static LocalPlayer controllerPlayer;
    private static AnimationController controller;
    private static final ViewmodelInertia INERTIA = new ViewmodelInertia();
    private static final CameraImpulse CAMERA_IMPULSE = new CameraImpulse();

    private static LocalPlayer combatPlayer;
    private static ClientLevel combatLevel;

    private static Phase combatPhase = Phase.IDLE;
    private static int combatPhaseTick;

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
        if (player == null || !event.isAttack())
            return;

        if (!player.getMainHandItem().is(ModItems.GREATSWORD.get()))
            return;

        event.setSwingHand(false);
        event.setCanceled(true);
    }

    private static void requestAttack() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.getOverlay() != null || !minecraft.mouseHandler.isMouseGrabbed())
            return;

        LocalPlayer player = minecraft.player;
        if (player == null || !player.isAlive() || player.isSpectator() || player.isSleeping()
                || player.isUsingItem() || !player.getMainHandItem().is(ModItems.GREATSWORD.get())
                || !player.getOffhandItem().isEmpty())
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
        GreatswordHandRenderer.render(event, player, pose, roll, pitch, verticalOffset, controller.weaponTrail(), nowTick);
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        ViewmodelAnimation.Pose pose = getCameraPose(event.getCamera(), (float) event.getPartialTick());
        if (pose != null)
            GreatswordCameraAnimator.applyRotation(event, pose, CAMERA_IMPULSE.sample());
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        ViewmodelAnimation.Pose pose = getCameraPose(event.getCamera(), (float) event.getPartialTick());
        if (pose != null)
            GreatswordCameraAnimator.applyFov(event, pose);
    }

    private static boolean canRender(LocalPlayer player) {
        return player != null
                && player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && Minecraft.getInstance().options.getCameraType().isFirstPerson()
                && player.getMainArm() == HumanoidArm.RIGHT
                && player.getMainHandItem().is(ModItems.GREATSWORD.get())
                && player.getOffhandItem().isEmpty();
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
        syncController(player);

        if (controller == null)
            return;
        controller.tick(player.tickCount, getHorizontalSpeed(player), player.isSprinting(), player.onGround());

        AnimationController.State state = controller.getState();
        boolean enabled = state != AnimationController.State.ATTACK && state != AnimationController.State.RECOVERY && state != AnimationController.State.EQUIP;
        INERTIA.tick(getLateralSpeed(player), getForwardSpeed(player), getVerticalSpeed(player), player.onGround(), enabled);
    }

    public static void onCombatPhase(Phase phase) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;

        syncController(player);
        if (combatPhase == phase)
            return;

        combatPhase = phase;
        combatPhaseTick = player.tickCount;
        if (controller != null)
            controller.applyCombatPhase(phase, player.tickCount, 0);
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
            controller = new AnimationController(clips, player.tickCount, GreatswordNotifyHandler::onNotify, GreatswordNotifyHandler::onState);
            if (combatPhase != Phase.IDLE) {
                int elapsed = Math.max(0, player.tickCount - combatPhaseTick);
                controller.applyCombatPhase(combatPhase, player.tickCount, elapsed);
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

        controller = null;
        controllerPlayer = null;
        INERTIA.reset();
        CAMERA_IMPULSE.reset();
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
            default -> false;
        };
        if (!matchingAttack)
            return;

        float strength = 1.0f + Math.min(payload.hitCount() - 1, 3) * 0.36f;
        float pitch = -300.0f * strength;
        float roll = payload.attackIndex() == 1 ? 100.0f : -100.0f;
        CAMERA_IMPULSE.trigger(pitch, roll * strength);
    }
}
