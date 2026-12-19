package org.telegram.ui;

/** Standalone test: compile this file together with FlyWinterFrameRate.java. */
public class FlyWinterFrameRateTest {
    public static void main(String[] args) {
        FlyWinterFrameRateTest test = new FlyWinterFrameRateTest();
        test.automaticAndManualCaps();
        test.settingsAndLocaleLabels();
        test.pacedOnNonIntegralAndFractionalRefreshRates();
        test.pauseAndRateChangeDoNotCatchUp();
        System.out.println("WINTER_RATES_TESTS_OK");
    }

    private void assertEquals(float expected, float actual, float delta) { if (Math.abs(actual - expected) > delta) throw new AssertionError(expected + " != " + actual); }
    private void assertEquals(Object expected, Object actual) { if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual); }
    private void assertArrayEquals(int[] expected, int[] actual) { if (!java.util.Arrays.equals(expected, actual)) throw new AssertionError("choices mismatch"); }
    private void assertTrue(boolean value) { if (!value) throw new AssertionError("expected true"); }
    private void assertFalse(boolean value) { if (value) throw new AssertionError("expected false"); }

    public void automaticAndManualCaps() {
        assertEquals(90f, FlyWinterFrameRate.target(0, 90, false), 0.01f);
        assertEquals(120f, FlyWinterFrameRate.target(0, 144, false), 0.01f);
        assertEquals(60f, FlyWinterFrameRate.target(120, 60, false), 0.01f);
        assertEquals(90f, FlyWinterFrameRate.target(90, 144, false), 0.01f);
        assertEquals(30f, FlyWinterFrameRate.target(120, 120, true), 0.01f);
        assertEquals(24f, FlyWinterFrameRate.target(24, 120, true), 0.01f);
        assertEquals(60f, FlyWinterFrameRate.target(0, Float.NaN, false), 0.01f);
    }

    public void settingsAndLocaleLabels() {
        assertArrayEquals(new int[]{0, 24, 30, 60, 90, 120}, FlyWinterFrameRate.choices());
        assertEquals(0, FlyWinterFrameRate.sanitize(-1));
        assertEquals("Авто", FlyWinterFrameRate.label(0, true));
        assertEquals("Auto", FlyWinterFrameRate.label(45, false));
        assertEquals("120 FPS", FlyWinterFrameRate.label(120, true));
        assertEquals("24 FPS", FlyWinterFrameRate.label(24, false));
    }

    public void pacedOnNonIntegralAndFractionalRefreshRates() {
        assertEquals(600, count(90f, 60f), 1);
        assertEquals(900, count(144f, 90f), 1);
        assertEquals(1200, count(144f, 120f), 1);
        assertEquals(599, count(59.94f, 59.94f), 1);
        assertEquals(240, count(60f, 24f), 1);
        assertEquals(300, count(120f, 30f), 1);
    }

    public void pauseAndRateChangeDoNotCatchUp() {
        FlyWinterFrameRate.Pacer pacer = new FlyWinterFrameRate.Pacer();
        assertTrue(pacer.shouldDraw(1, 30f));
        assertFalse(pacer.shouldDraw(8_000_001, 30f));
        assertTrue(pacer.shouldDraw(3_000_000_001L, 30f));
        assertFalse(pacer.shouldDraw(3_008_000_001L, 30f));
        assertTrue(pacer.shouldDraw(3_008_000_001L, 60f));
        pacer.reset();
        assertTrue(pacer.shouldDraw(3_010_000_001L, 60f));
    }

    private int count(float refresh, float target) {
        FlyWinterFrameRate.Pacer pacer = new FlyWinterFrameRate.Pacer();
        int emitted = 0;
        for (int frame = 1; frame <= (int) (10 * refresh); frame++) {
            if (pacer.shouldDraw(Math.round(frame * 1_000_000_000d / refresh), target)) emitted++;
        }
        return emitted;
    }
}
