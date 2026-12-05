package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.AnimationPlayer;
import com.dh.heavymetal.client.animation.BladeRig;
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
            player.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.85f);
    }

    public static void onState(AnimationPlayer.WindowSlice slice) {
        if (!slice.state().type().equals("hit"))
            return;

        BladeRig.Segment previous = slice.clip().sampleReferenceBlade(slice.from());
        BladeRig.Segment current = slice.clip().sampleReferenceBlade(slice.to());
        if (previous == null || current == null)
            return;

        LOGGER.info("Previous blade: {} -> {}", previous.base(), previous.tip());
        LOGGER.info("Current blade: {} -> {}", current.base(), current.tip());
        LOGGER.info("Blade length: {}", current.length());
    }
}