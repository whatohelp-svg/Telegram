package org.telegram.ui;
import java.time.ZoneId;

public final class FlyGateCheck {
    public static void main(String[] args) {
        long[] uid = {101};
        FlyGramAdminCapabilityGate.Result[] response = new FlyGramAdminCapabilityGate.Result[1];
        Runnable[] timeout = new Runnable[1];
        FlyGramAdminCapabilityGate gate = new FlyGramAdminCapabilityGate(
                () -> uid[0], done -> response[0] = done, timer -> timeout[0] = timer);
        FlyGramAdminCapabilityGate.Grant admin = new FlyGramAdminCapabilityGate.Grant(true, true, true, true);
        for (long id : new long[]{101, 102}) {
            uid[0] = id;
            gate.refresh(() -> {});
            assert gate.getGrant() == null;
            response[0].finish(admin);
            assert gate.getGrant().canWriteDrops;
            uid[0] = 103;
            assert gate.getGrant() == null;
            gate.refresh(() -> {});
            response[0].finish(null);
            assert gate.getGrant() == null;
        }
        uid[0] = 101;
        gate.refresh(() -> {});
        FlyGramAdminCapabilityGate.Result stale = response[0];
        gate.invalidate();
        uid[0] = 103;
        gate.refresh(() -> {});
        stale.finish(admin);
        assert gate.getGrant() == null;
        timeout[0].run();
        response[0].finish(admin);
        assert gate.getGrant() == null;
        uid[0] = 102;
        gate.refresh(() -> {});
        response[0].finish(new FlyGramAdminCapabilityGate.Grant(true, true));
        assert !gate.getGrant().canWriteDrops && !gate.getGrant().canTestTrades;
        uid[0] = 0;
        assert gate.getGrant() == null;
        assert FlyGramDropPreviewDraft.positiveInt("50") == 50;
        for (String raw : new String[]{"-1", "0", "1.5", "2147483648"}) {
            try { FlyGramDropPreviewDraft.positiveInt(raw); throw new AssertionError(raw); }
            catch (IllegalArgumentException expected) {}
        }
        assert FlyGramDropPreviewDraft.optionalStart("", ZoneId.of("UTC"), 0) == 0;
        assert FlyGramDropPreviewDraft.optionalStart("2030-01-01 03:00", ZoneId.of("Europe/Moscow"), 0)
                == FlyGramDropPreviewDraft.optionalStart("2030-01-01 00:00", ZoneId.of("UTC"), 0);
        System.out.println("PASS: accounts, logout, stale responses, timeouts, permissions, draft limits and clock");
    }
}
