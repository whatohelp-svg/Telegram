package org.telegram.ui;

import java.util.concurrent.atomic.AtomicLong;

public final class FlyGramAdminUsersTest {
    public static void main(String[] args) {
        FlyGramAdminUsers.Row row = FlyGramAdminUsers.parseRow(" Пример ", true, "demo_user", "registered");
        check(row != null && "Пример".equals(row.displayName) && "demo_user".equals(row.username));
        check(FlyGramAdminUsers.parseRow("", false, null, "registered") != null);
        check(FlyGramAdminUsers.parseRow("A\u202eB\nC", false, null, "registered").displayName.equals("A B C"));
        check(FlyGramAdminUsers.parseRow(null, false, null, "registered") == null);
        check(FlyGramAdminUsers.parseRow("a".repeat(129), false, null, "registered") == null);
        check(FlyGramAdminUsers.parseRow("Name", true, null, "registered") == null);
        check(FlyGramAdminUsers.parseRow("Name", true, "@wrong", "registered") == null);
        check(FlyGramAdminUsers.parseRow("Name", false, null, "deleted") == null);
        check(FlyGramAdminUsers.cursor(true, "9223372036854775807", 0, 20) == Long.MAX_VALUE);
        check(FlyGramAdminUsers.cursor(true, "8", 9, 20) == 8);
        check(FlyGramAdminUsers.cursor(true, "9", 9, 20) < 0);
        check(FlyGramAdminUsers.cursor(true, "10", 9, 20) < 0);
        check(FlyGramAdminUsers.cursor(true, "8", 9, 0) < 0);
        check(FlyGramAdminUsers.cursor(true, "8", 9, 21) < 0);
        check(FlyGramAdminUsers.cursor(true, 8, 9, 20) < 0);
        check(FlyGramAdminUsers.cursor(true, "08", 9, 20) < 0);
        check(FlyGramAdminUsers.cursor(true, "9223372036854775808", 0, 1) < 0);
        check(FlyGramAdminUsers.cursor(false, null, 9, 0) == 0);
        check(FlyGramAdminUsers.isAllowed(true) && !FlyGramAdminUsers.isAllowed("true") && !FlyGramAdminUsers.isAllowed(null));
        check(!new FlyGramAdminCapabilityGate.Grant(true, true, true).canReadUsers);
        final AtomicLong account = new AtomicLong(1);
        final FlyGramAdminCapabilityGate.Result[] result = new FlyGramAdminCapabilityGate.Result[1];
        final Runnable[] expire = new Runnable[1];
        final FlyGramAdminCapabilityGate gate = new FlyGramAdminCapabilityGate(account::get, r -> result[0] = r, r -> expire[0] = r);
        final FlyGramAdminCapabilityGate.Grant users = new FlyGramAdminCapabilityGate.Grant(false, false, false, true);
        gate.refresh(() -> { });
        expire[0].run();
        result[0].finish(users);
        check(gate.getGrant() == null);
        gate.refresh(() -> { });
        account.set(2);
        result[0].finish(users);
        check(gate.getGrant() == null);
        gate.refresh(() -> { });
        result[0].finish(users);
        check(gate.getGrant().canReadUsers && !gate.getGrant().canReadOverview);
        account.set(0);
        check(gate.getGrant() == null);
        System.out.println("NATIVE_ADMIN_USERS_TESTS_OK");
    }

    private static void check(boolean result) {
        if (!result) throw new AssertionError();
    }
}
