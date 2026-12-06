package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;

public final class GreatswordNotifyHandler {
    public static void onNotify(ViewmodelAnimation.Notify notify) {
        if (!notify.type().equals("sound"))
            return;

        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null)
            player.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.85f);
    }
}
