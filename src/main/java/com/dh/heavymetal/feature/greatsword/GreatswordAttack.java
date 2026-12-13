package com.dh.heavymetal.feature.greatsword;

public enum GreatswordAttack {
    FIRST(28, 16, 23, 3.5, 2.5, 3.5, 1.0F, 1.4F, -70.0F, 0.0F),
    SECOND(28, 17, 23, 3.5, 2.5, 3.5, 1.2F, 1.2F, 70.0F, 0.0F),
    AERIAL(30, 13, 0, 3.5, 2.5, 3.5, 0.7F, 0.25F, 0.0F, 0.0F),
    RISING(26, 12, 0, 2.0, 3.0, 3.5, 0.65F, 0.25F, 0.0F, 0.95F),
    HEAVY(24, 5, 0, 1.35, 1.8, 5.0, 1.3F, 1.6F, 0.0F, 0.0F);

    public final int durationTicks;
    public final int hitTick;
    public final int recoveryTicks;
    public final double hitboxWidth;
    public final double hitboxHeight;
    public final double hitboxLength;
    public final float damageMultiplier;

    public final float knockbackMultiplier;
    public final float knockbackAngle;
    public final float knockbackY;

    GreatswordAttack(int durationTicks, int hitTick, int recoveryTicks, double hitboxWidth, double hitboxHeight, double hitboxLength, float damageMultiplier, float knockbackMultiplier, float knockbackAngle, float knockbackY) {
        this.durationTicks = durationTicks;
        this.hitTick = hitTick;
        this.recoveryTicks = recoveryTicks;

        this.hitboxWidth = hitboxWidth;
        this.hitboxHeight = hitboxHeight;
        this.hitboxLength = hitboxLength;

        this.damageMultiplier = damageMultiplier;
        this.knockbackMultiplier = knockbackMultiplier;
        this.knockbackAngle = knockbackAngle;
        this.knockbackY = knockbackY;
    }

    private static final int SWING_BEFORE_HIT = 4;
    private static final int SWING_AFTER_HIT = 2;

    public int getSwingStartTick() {
        if (this == AERIAL)
            return 12;

        return Math.max(0, hitTick - SWING_BEFORE_HIT);
    }

    public int getSwingEndTick() {
        if (this == AERIAL)
            return 17;

        return Math.min(durationTicks - 1, hitTick + SWING_AFTER_HIT);
    }

    public boolean isSwinging(int elapsed) {
        return elapsed >= getSwingStartTick() && elapsed <= getSwingEndTick();
    }

    public int getSwingSoundTick() {
        return Math.max(0, hitTick - 1);
    }
}