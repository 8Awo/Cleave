package com.dh.heavymetal.client;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.client.animation.AnimationController;
import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import com.dh.heavymetal.client.greatsword.GreatswordCameraAnimator;
import com.dh.heavymetal.client.greatsword.GreatswordHandRenderer;
import com.dh.heavymetal.registry.ModItems;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID, value = Dist.CLIENT)
public final class HeavyMetalClient {
    private static LocalPlayer controllerPlayer;
    private static AnimationController controller;

    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(ViewmodelAnimation.INSTANCE);
    }

    @SubscribeEvent
    public static void onAttack(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack())
            return;

        LocalPlayer player = Minecraft.getInstance().player;
        syncController(player);

        if (controller != null)
            controller.requestAttack(player.tickCount);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().is(ModItems.GREATSWORD.get()))
            return;

        LocalPlayer player = Minecraft.getInstance().player;
        ViewmodelAnimation.Pose pose = getPose(player, event.getPartialTick());

        if (pose != null)
            GreatswordHandRenderer.render(event, player, pose);
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        ViewmodelAnimation.Pose pose = getCameraPose(event.getCamera(), (float) event.getPartialTick());
        if (pose != null)
            GreatswordCameraAnimator.applyRotation(event, pose);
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
        syncController(Minecraft.getInstance().player);
    }

    private static void syncController(LocalPlayer player) {
        ViewmodelAnimation.Clips clips = ViewmodelAnimation.INSTANCE.getClips();
        if (!canRender(player) || clips == null) {
            controller = null;
            controllerPlayer = null;
            return;
        }
        if (controller == null || controllerPlayer != player || controller.clips() != clips) {
            controllerPlayer = player;
            controller = new AnimationController(clips, player.tickCount);
        }
    }
}
