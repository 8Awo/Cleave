package com.dh.heavymetal.client.gui;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.client.HeavyMetalClient;
import com.dh.heavymetal.feature.greatsword.GreatswordAttack;
import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import com.dh.heavymetal.feature.greatsword.aerial.AerialMotion;
import com.dh.heavymetal.feature.greatsword.enchantment.GreatswordEnchantments;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import static com.dh.heavymetal.feature.greatsword.GreatswordCombatController.*;

public final class GreatswordCombatHud {
    private static final int WIDTH = 15;
    private static final int HEIGHT = 3;
    private static final int OFFSET_Y = 8;

    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "textures/gui/attack_bar_background.png");
    private static final ResourceLocation PROGRESS = ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "textures/gui/attack_bar_progress.png");

    public static boolean shouldRender() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        return player != null
                && player.isAlive()
                && !player.isSpectator()
                && !player.isSleeping()
                && minecraft.getCameraEntity() == player
                && minecraft.options.getCameraType().isFirstPerson()
                && !minecraft.gui.getDebugOverlay().showDebugScreen()
                && GreatswordTwoHanded.isHoldingMainHand(player);
    }

    public static void render(GuiGraphics graphics, float partialTick) {
        if (!shouldRender())
            return;

        LocalPlayer player = Minecraft.getInstance().player;
        int x = (graphics.guiWidth() - WIDTH) / 2;
        int y = graphics.guiHeight() / 2 + OFFSET_Y;

        drawBar(graphics, x, y, getProgress(player, partialTick));
    }

    private static float getProgress(LocalPlayer player, float partialTick) {
        if (!GreatswordTwoHanded.canUse(player))
            return 0.0F;

        if (player.isUsingItem()) {
            if (!GreatswordTwoHanded.isGreatsword(player.getUseItem()) || !player.isBlocking())
                return 0.0F;

            return HeavyMetalClient.getGuardBashProgress(player, partialTick);
        }

        float elapsed = HeavyMetalClient.getCombatElapsed(player, partialTick);
        int secondReadyTick = GreatswordAttack.SECOND.durationTicks + GreatswordAttack.SECOND.recoveryTicks - RECOVERY_CANCEL_TICKS;

        boolean hasAerial = GreatswordEnchantments.hasAerialAttack(player);
        boolean aerialUnavailable = hasAerial && !player.onGround() && (HeavyMetalClient.hasUsedAerialAttack() || player.fallDistance > AerialMotion.MAX_ATTACK_FALL_DISTANCE);

        return switch (HeavyMetalClient.getCombatPhase()) {
            case IDLE -> 1.0F;
            case AERIAL_ATTACK -> {
                if (!player.onGround() && GreatswordEnchantments.hasPlungeAttack(player))
                    yield progress(elapsed, PLUNGE_BUFFER_TICK);

                yield 0.0F;
            }

            case PLUNGE -> 0.0F;
            case PLUNGE_RECOVERY -> progress(elapsed, PLUNGE_RECOVERY_TICKS);
            case ATTACK_PREPARE -> 0.0F;
            case ATTACK_01 -> progress(elapsed, GreatswordAttack.FIRST.durationTicks - INPUT_BUFFER_TICKS);
            case ATTACK_02 -> {
                if (!player.onGround() && hasAerial) {
                    if (aerialUnavailable)
                        yield 0.0F;
                    yield progress(elapsed, AERIAL_BUFFER_TICK);
                }
                yield progress(elapsed, secondReadyTick);
            }
            case RECOVERY_01 -> elapsed < RECOVERY_CHAIN_TICKS ? 1.0F : progress(elapsed, GreatswordAttack.FIRST.recoveryTicks - RECOVERY_CANCEL_TICKS);
            case RECOVERY_02 -> {
                if (aerialUnavailable)
                    yield 0.0F;
                if (hasAerial && !player.onGround() && elapsed < AERIAL_CHAIN_TICKS)
                    yield 1.0F;

                yield progress(GreatswordAttack.SECOND.durationTicks + elapsed, secondReadyTick);
            }
            case GUARD_BASH -> 0.0F;
            case RISING_ATTACK -> {
                if (player.onGround() || aerialUnavailable)
                    yield 0.0F;

                yield progress(elapsed, RISING_BUFFER_TICK);
            }
            case HEAVY_CHARGE -> progress(elapsed, HEAVY_MAX_CHARGE_TICKS - HEAVY_THRESHOLD_TICKS);
            case HEAVY_ATTACK -> progress(elapsed, GreatswordAttack.HEAVY.durationTicks);
        };
    }

    private static float progress(float elapsed, int duration) {
        if (duration <= 0)
            return 1.0F;

        return Mth.clamp(elapsed / duration, 0.0F, 1.0F);
    }

    private static void drawBar(GuiGraphics graphics, int x, int y, float progress) {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR,
                GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO
        );

        try {
            graphics.blit(BACKGROUND, x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);

            int filled = Mth.floor(WIDTH * progress);
            if (filled > 0)
                graphics.blit(PROGRESS, x, y, 0, 0, filled, HEIGHT, WIDTH, HEIGHT);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }
}
