package org.telegram.ui;

/** Shared decision for the animation overlay and its status in New Year settings. */
final class FlyWinterPowerPolicy {
    static final int NONE = 0;
    static final int ANDROID = 1;
    static final int FLYGRAM = 2;

    static int blockers(boolean androidSaver, boolean appSaver) {
        return (androidSaver ? ANDROID : NONE) | (appSaver ? FLYGRAM : NONE);
    }

    static boolean hasEffect(boolean snow, int snowCount, boolean aurora, boolean stars) {
        return snow && snowCount > 0 || aurora || stars;
    }

    static boolean shouldAnimate(boolean hasEffect, int blockers) {
        return hasEffect && blockers == NONE;
    }

    private FlyWinterPowerPolicy() {
    }
}
