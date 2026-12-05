package com.dh.heavymetal.client;

import com.dh.heavymetal.HeavyMetal;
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
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = HeavyMetal.MOD_ID, value = Dist.CLIENT)
public final class HeavyMetalClient {
    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(ViewmodelAnimation.INSTANCE);
    }

    @SubscribeEvent
    public static void onAttack(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (event.isAttack() && canRender(player))
            GreatswordHandRenderer.startAttack(player);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!canRender(player) || event.getHand() != InteractionHand.MAIN_HAND)
            return;
        if (event.getItemStack().is(ModItems.GREATSWORD.get()))
            GreatswordHandRenderer.render(event, player);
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
        return player != null && !player.isSpectator() && player.getMainArm() == HumanoidArm.RIGHT && player.getMainHandItem().is(ModItems.GREATSWORD.get()) && player.getOffhandItem().isEmpty();
    }

    public static ViewmodelAnimation.Pose getCameraPose(Camera camera, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (!canRender(player))
            return null;
        if (!minecraft.options.getCameraType().isFirstPerson())
            return null;
        if (camera.getEntity() != player || player.isSleeping())
            return null;

        ViewmodelAnimation.Clips clips = ViewmodelAnimation.INSTANCE.getClips();
        if (clips == null)
            return null;

        return GreatswordHandRenderer.getPose(player, partialTick, clips);
    }
}
