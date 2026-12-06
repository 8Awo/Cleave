package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import com.dh.heavymetal.feature.greatsword.GreatswordSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class GreatswordNotifyHandler {
    public static void onNotify(ViewmodelAnimation.Notify notify) {
        if (!notify.type().equals("equip_sound"))
            return;

        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null)
            GreatswordSounds.EQUIP.play(player);
    }
}