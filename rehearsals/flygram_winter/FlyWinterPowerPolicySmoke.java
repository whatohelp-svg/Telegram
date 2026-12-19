package org.telegram.ui;

/** Run on a JDK without a phone, accounts, or Android API access. */
public final class FlyWinterPowerPolicySmoke {
    private static void expect(boolean value, String label) {
        if (!value) throw new AssertionError(label);
    }

    private static boolean active(boolean configured, boolean androidSaver, boolean flySaver) {
        return FlyWinterPowerPolicy.shouldAnimate(configured, FlyWinterPowerPolicy.blockers(androidSaver, flySaver));
    }

    public static void main(String[] args) {
        final boolean snowAndStars = FlyWinterPowerPolicy.hasEffect(true, 160, false, true);
        expect(active(snowAndStars, false, false), "enabled starts");
        expect(!active(snowAndStars, true, false), "Android blocks both effects");
        expect(!active(snowAndStars, false, true), "FlyGram blocks both effects");
        expect(FlyWinterPowerPolicy.blockers(true, true) ==
                (FlyWinterPowerPolicy.ANDROID | FlyWinterPowerPolicy.FLYGRAM), "show both reasons");
        expect(!active(snowAndStars, true, true), "both savers pause");
        expect(!active(snowAndStars, false, true), "turning one off doesn't bypass the other");
        expect(active(snowAndStars, false, false), "resume without preference changes");
        expect(!FlyWinterPowerPolicy.hasEffect(true, 0, false, false), "snow with zero density does not draw");
        expect(FlyWinterPowerPolicy.hasEffect(false, 0, false, true), "stars do not need snow");
        expect(FlyWinterPowerPolicy.hasEffect(false, 0, true, false), "aurora does not need snow");
        expect(!active(false, false, false), "nothing configured never starts");
        System.out.println("Winter power-policy pause and resume checks passed.");
    }
}
