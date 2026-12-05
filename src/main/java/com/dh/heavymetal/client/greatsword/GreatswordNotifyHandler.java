package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.AnimationPlayer;
import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import org.slf4j.Logger;

public final class GreatswordNotifyHandler {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static void onNotify(ViewmodelAnimation.Notify notify) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;

        if (notify.type().equals("sound"))
            player.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.8F);
    }

    public static void onState(AnimationPlayer.WindowSlice slice) {
        switch (slice.state().type()) {
            case "hit" -> LOGGER.info("Hit Window: {} -> {}", slice.from(), slice.to());
            case "trail" -> LOGGER.info("Trail Window: {} -> {}", slice.from(), slice.to());
        }
    }
}