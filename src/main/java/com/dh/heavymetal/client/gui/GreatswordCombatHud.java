package com.dh.heavymetal.client.gui;

import com.dh.heavymetal.client.HeavyMetalClient;
import com.dh.heavymetal.feature.greatsword.GreatswordAttack;
import com.dh.heavymetal.feature.greatsword.GreatswordTwoHanded;
import com.dh.heavymetal.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

import static com.dh.heavymetal.feature.greatsword.GreatswordCombatController.*;

public final class GreatswordCombatHud {
    private static final int WIDTH = 13;
    private static final int HEIGHT = 4;
    private static final int GAP = 2;
    private static final int OFFSET_Y = 10;

    private static final int BORDER = 0xB0101010;
    private static final int BACKGROUND = 0x90606060;
    private static final int CHARGING = 0xFFA0A0A0;
    private static final int READY = 0xFFF0F0F0;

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

        float first = 0.0F;
        float second = 0.0F;
        if (GreatswordTwoHanded.canUse(player) && !player.isUsingItem()) {
            switch (HeavyMetalClient.getCombatPhase()) {
                case IDLE -> first = 1.0F;
                case ATTACK_01 -> second = progress(elapsed, GreatswordAttack.FIRST.durationTicks - INPUT_BUFFER_TICKS);
                case ATTACK_02 -> {
                    first = 0.0F;
                    second = 0.0F;
                }

                case RECOVERY_01 -> {
                    first = recoveryProgress(elapsed, GreatswordAttack.FIRST);
                    second = elapsed < RECOVERY_CHAIN_TICKS ? 1.0F : 0.0F;
                }

                case RECOVERY_02 -> first = recoveryProgress(elapsed, GreatswordAttack.SECOND);
            }
        }

        int x = (graphics.guiWidth() - WIDTH * 2 - GAP) / 2;
        int y = graphics.guiHeight() / 2 + OFFSET_Y;

        drawSegment(graphics, x, y, first);
        drawSegment(graphics, x + WIDTH + GAP, y, second);
    }

    private static float recoveryProgress(float elapsed, GreatswordAttack attack) {
        return progress(elapsed, attack.recoveryTicks - RECOVERY_CANCEL_TICKS);
    }

    private static float progress(float elapsed, int duration) {
        if (duration <= 0)
            return 1.0F;

        return Mth.clamp(elapsed / duration, 0.0F, 1.0F);
    }

    private static void drawSegment(GuiGraphics graphics, int x, int y, float progress) {
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, BORDER);
        graphics.fill(x + 1, y + 1, x + WIDTH - 1, y + HEIGHT - 1, BACKGROUND);

        int filled = (int) ((WIDTH - 2) * progress);
        int color = progress >= 1.0F ? READY : CHARGING;
        if (filled > 0)
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + HEIGHT - 1, color);
    }
}