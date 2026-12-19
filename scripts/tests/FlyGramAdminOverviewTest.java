package org.telegram.ui;

import java.util.concurrent.atomic.AtomicLong;

/** Standalone: compile with FlyGramAdminOverview.java and FlyGramAdminCapabilityGate.java. */
public final class FlyGramAdminOverviewTest {
    public static void main(String[] args) {
        FlyGramAdminOverview sample = FlyGramAdminOverview.parse(1, "overview", 2_147_483_650L, 13, 4);
        require(sample != null && sample.usersTotal == 2_147_483_650L && sample.publishedDrops == 13 && sample.activeDrops == 4);
        require(FlyGramAdminOverview.parse(1, "overview", 0, 0, 0) != null);
        require(FlyGramAdminOverview.parse(1, "overview", 1, 3, 4) == null);
        require(FlyGramAdminOverview.parse(1, "overview", 1, -1, 0) == null);
        require(FlyGramAdminOverview.parse(1, "overview", null, 1, 0) == null);
        require(FlyGramAdminOverview.parse(1, "overview", "1", 1, 0) == null);
        require(FlyGramAdminOverview.parse(1, "overview", 1, 1d, 0) == null);
        require(FlyGramAdminOverview.parse(1L, "overview", 1, 1, 1) == null);
        require(FlyGramAdminOverview.parse(2, "overview", 1, 1, 1) == null);
        require(FlyGramAdminOverview.parse(1, "status", 1, 1, 1) == null);
        require(FlyGramAdminOverview.isAllowed(Boolean.TRUE));
        require(!FlyGramAdminOverview.isAllowed(Boolean.FALSE) && !FlyGramAdminOverview.isAllowed(null));
        require(!FlyGramAdminOverview.isAllowed("true") && !FlyGramAdminOverview.isAllowed(1));
        require(!new FlyGramAdminCapabilityGate.Grant(true, true).canReadOverview);

        AtomicLong user = new AtomicLong(101);
        FlyGramAdminCapabilityGate.Result[] pending = new FlyGramAdminCapabilityGate.Result[1];
        Runnable[] timeout = new Runnable[1];
        FlyGramAdminCapabilityGate gate = new FlyGramAdminCapabilityGate(user::get,
                result -> pending[0] = result, task -> timeout[0] = task);
        FlyGramAdminCapabilityGate.Grant overviewOnly = new FlyGramAdminCapabilityGate.Grant(false, false, true);
        gate.refresh(() -> { });
        timeout[0].run();
        pending[0].finish(overviewOnly);
        require(gate.getGrant() == null);
        gate.refresh(() -> { });
        user.set(102);
        pending[0].finish(overviewOnly);
        require(gate.getGrant() == null);
        gate.refresh(() -> { });
        pending[0].finish(overviewOnly);
        require(gate.getGrant().canReadOverview && !gate.getGrant().canReadDrops);
        user.set(0);
        require(gate.getGrant() == null);
        gate.invalidate();
        user.set(102);
        require(gate.getGrant() == null);
        System.out.println("NATIVE_ADMIN_OVERVIEW_TESTS_OK");
    }

    private static void require(boolean condition) {
        if (!condition) throw new AssertionError();
    }
}
