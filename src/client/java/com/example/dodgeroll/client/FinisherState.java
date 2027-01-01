package com.example.dodgeroll.client;

/** Extra data carried on a living entity's render state. */
public interface FinisherState {
    float dodgeroll$swing();
    boolean dodgeroll$headless();
    int dodgeroll$kind();
    float dodgeroll$tilt();
    void dodgeroll$setTilt(float tilt);
    void dodgeroll$set(float swing, boolean headless, int kind);
}
