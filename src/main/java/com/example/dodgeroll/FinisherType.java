package com.example.dodgeroll;

/** Which finisher plays, and how long it lasts in ticks. */
public enum FinisherType {
    AXE(16, 8), SWORD(34, 30), TRIDENT(40, 26), MACE(30, 20), SPEAR(34, 23), RANGED(48, 38);

    public final int length;
    public final int killAt;

    FinisherType(int length, int killAt) {
        this.length = length;
        this.killAt = killAt;
    }
}
