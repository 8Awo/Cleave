package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import com.dh.heavymetal.feature.greatsword.GreatswordSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class GreatswordNotifyHandler {
    public static void onNotify(ViewmodelAnimation.Notify notify) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;

        switch (notify.type()) {
            case "sound" -> GreatswordSounds.SWING.play(player);
            case "equip_sound" -> GreatswordSounds.EQUIP.play(player);
        }
    }
}