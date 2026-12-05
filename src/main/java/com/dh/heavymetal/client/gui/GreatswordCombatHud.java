package com.dh.heavymetal.client.gui;

import com.dh.heavymetal.HeavyMetal;
import com.dh.heavymetal.client.HeavyMetalClient;
import com.dh.heavymetal.feature.greatsword.GreatswordAttack;
import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import com.dh.heavymetal.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import static com.dh.heavymetal.feature.greatsword.GreatswordCombatController.*;

public final class GreatswordCombatHud {
    private static final int WIDTH = 14;
    private static final int HEIGHT = 4;
    private static final int OFFSET_Y = 10;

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
                && player.getMainHandItem().is(ModItems.GREATSWORD.get());
    }

    public static void render(GuiGraphics graphics, float partialTick) {
        if (!shouldRender())
            return;

        LocalPlayer player = Minecraft.getInstance().player;
        float elapsed = HeavyMetalClient.getCombatElapsed(player, partialTick);

        float progress = 0.0F;
        if (GreatswordTwoHanded.canUse(player) && !player.isUsingItem()) {
            progress = switch (HeavyMetalClient.getCombatPhase()) {
                case IDLE -> 1.0F;
                case ATTACK_01 -> progress(elapsed, GreatswordAttack.FIRST.durationTicks - INPUT_BUFFER_TICKS);
                case ATTACK_02 -> progress(elapsed, GreatswordAttack.SECOND.durationTicks + GreatswordAttack.SECOND.recoveryTicks - RECOVERY_CANCEL_TICKS);
                case RECOVERY_01 -> elapsed < RECOVERY_CHAIN_TICKS ? 1.0F : recoveryProgress(elapsed, GreatswordAttack.FIRST);
                case RECOVERY_02 -> progress(GreatswordAttack.SECOND.durationTicks + elapsed, GreatswordAttack.SECOND.durationTicks + GreatswordAttack.SECOND.recoveryTicks - RECOVERY_CANCEL_TICKS);
            };
        }

        int x = (graphics.guiWidth() - WIDTH) / 2;
        int y = graphics.guiHeight() / 2 + OFFSET_Y;

        drawBar(graphics, x, y, progress);
    }

    private static float recoveryProgress(float elapsed, GreatswordAttack attack) {
        return progress(elapsed, attack.recoveryTicks - RECOVERY_CANCEL_TICKS);
    }

    private static float progress(float elapsed, int duration) {
        if (duration <= 0)
            return 1.0F;

        return Mth.clamp(elapsed / duration, 0.0F, 1.0F);
    }

    private static void drawBar(GuiGraphics graphics, int x, int y, float progress) {
        graphics.blit(BACKGROUND, x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
        int filled = Mth.floor(WIDTH * progress);
        if (filled > 0)
            graphics.blit(PROGRESS, x, y, 0, 0, filled, HEIGHT, WIDTH, HEIGHT);
    }
}