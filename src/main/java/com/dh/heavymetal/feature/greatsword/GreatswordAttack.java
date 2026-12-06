package com.dh.heavymetal.feature.greatsword;

public enum GreatswordAttack {
    FIRST(28, 16, 23, 3.5, 1.0f, 1.4f, -70.0f, -0.0f),
    SECOND(20, 17, 30, 3.5, 1.0f, 1.2f, 70.0f, 0.0f),
    AERIAL(20, 6, 0, 3.5, 0.65F, 0.35F, -45.0F, 0.0F);

    public final int durationTicks;
    public final int hitTick;
    public final int recoveryTicks;
    public final double hitboxSize;
    public final float damageMultiplier;

    public final float knockbackMultiplier;
    public final float knockbackAngle;
    public final float knockbackY;

    GreatswordAttack(int durationTicks, int hitTick, int recoveryTicks, double hitboxSize, float damageMultiplier, float knockbackMultiplier, float knockbackAngle, float knockbackY) {
        this.durationTicks = durationTicks;
        this.hitTick = hitTick;
        this.recoveryTicks = recoveryTicks;
        this.hitboxSize = hitboxSize;
        this.damageMultiplier = damageMultiplier;
        this.knockbackMultiplier = knockbackMultiplier;
        this.knockbackAngle = knockbackAngle;
        this.knockbackY = knockbackY;
    }

    private static final int SWING_BEFORE_HIT = 4;
    private static final int SWING_AFTER_HIT = 2;

    public int getSwingStartTick() {
        return Math.max(0, hitTick - SWING_BEFORE_HIT);
    }

    public int getSwingEndTick() {
        return Math.min(durationTicks - 1, hitTick + SWING_AFTER_HIT);
    }

    public boolean isSwinging(int elapsed) {
        return elapsed >= getSwingStartTick() && elapsed <= getSwingEndTick();
    }

    public int getSwingSoundTick() {
        return Math.max(0, hitTick - 1);
    }
}