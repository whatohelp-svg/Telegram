package org.telegram.ui;

/** Timing policy for seasonal effects only; it never changes the display mode. */
final class FlyWinterFrameRate {
    static final String PREF_KEY = "effect_fps";
    static final int AUTO = 0;
    private static final int[] CHOICES = {AUTO, 24, 30, 60, 90, 120};
    private static final long EARLY_TOLERANCE_NANOS = 300_000L;

    private FlyWinterFrameRate() { }

    static int[] choices() {
        return CHOICES.clone();
    }

    static int sanitize(int setting) {
        for (int fps : CHOICES) {
            if (fps == setting) return fps;
        }
        return AUTO;
    }

    static String label(int setting, boolean russian) {
        int fps = sanitize(setting);
        return fps == AUTO ? (russian ? "Авто" : "Auto") : fps + " FPS";
    }

    static float target(int setting, float refreshHz, boolean restricted) {
        float panel = !Float.isNaN(refreshHz) && !Float.isInfinite(refreshHz) && refreshHz >= 1 ? refreshHz : 60;
        int configured = sanitize(setting);
        int cap = configured == AUTO ? 120 : configured;
        if (restricted) cap = Math.min(30, cap);
        return Math.min(panel, cap);
    }

    /** Uses a running deadline instead of resetting the interval on each emitted frame. */
    static final class Pacer {
        private long deadlineNanos, intervalNanos;

        void reset() {
            deadlineNanos = intervalNanos = 0;
        }

        boolean shouldDraw(long vsyncNanos, float fps) {
            long interval = Math.round(1_000_000_000d / fps);
            if (deadlineNanos == 0 || intervalNanos != interval) {
                intervalNanos = interval;
                deadlineNanos = vsyncNanos + interval;
                return true;
            }
            long late = vsyncNanos - deadlineNanos;
            if (late < -EARLY_TOLERANCE_NANOS) return false;
            // Skip missed slots after a busy UI frame instead of trying to draw bursts.
            deadlineNanos += (late < 0 ? 1 : late / interval + 1) * interval;
            return true;
        }
    }
}
