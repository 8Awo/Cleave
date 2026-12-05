package com.dh.heavymetal.feature.greatsword;

public enum GreatswordAttack {
    FIRST(28, 16, 23, 3.5, 1.0f),
    SECOND(20, 17, 30, 3.5, 1.0f);

    public final int durationTicks;
    public final int hitTick;
    public final int recoveryTicks;

    public final double hitboxSize;
    public final float damageMultiplier;

    GreatswordAttack(int durationTicks, int hitTick, int recoveryTicks, double hitboxSize, float damageMultiplier) {
        this.durationTicks = durationTicks;
        this.hitTick = hitTick;
        this.recoveryTicks = recoveryTicks;
        this.hitboxSize = hitboxSize;
        this.damageMultiplier = damageMultiplier;
    }
}