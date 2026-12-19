package org.telegram.ui;

import java.util.concurrent.atomic.AtomicLong;

public final class FlyGramAdminGiftMarketTest {
    public static void main(String[] args) {
        FlyGramAdminGiftMarket market = FlyGramAdminGiftMarket.parse(1, "gift_market", 0, 99, 2_147_483_649L);
        check(market != null && market.activeListings == 0 && market.suspendedListings == 99 && market.openOffers == 2_147_483_649L);
        check(FlyGramAdminGiftMarket.parse(1, "gift_market", 2, 1, 1) != null);
        check(FlyGramAdminGiftMarket.parse(1, "gift_market", "", 0, 0) == null);
        check(FlyGramAdminGiftMarket.parse(1, "gift_market", 0, -1, 0) == null);
        check(FlyGramAdminGiftMarket.parse(1, "gift_market", 0, 0, 1d) == null);
        check(FlyGramAdminGiftMarket.parse(1, "gift_market", 0, 0, null) == null);
        check(FlyGramAdminGiftMarket.parse(1L, "gift_market", 0, 0, 1) == null);
        check(FlyGramAdminGiftMarket.parse(1, "market", 0, 0, 1) == null);
        check(FlyGramAdminGiftMarket.isAllowed(true));
        check(!FlyGramAdminGiftMarket.isAllowed("true") && !FlyGramAdminGiftMarket.isAllowed(null));
        check(!new FlyGramAdminCapabilityGate.Grant(true, true, true, true).canReadGiftMarket);

        final AtomicLong account = new AtomicLong(20);
        final FlyGramAdminCapabilityGate.Result[] pending = new FlyGramAdminCapabilityGate.Result[1];
        final Runnable[] timeout = new Runnable[1];
        final FlyGramAdminCapabilityGate gate = new FlyGramAdminCapabilityGate(account::get,
            r -> pending[0] = r, r -> timeout[0] = r);
        final FlyGramAdminCapabilityGate.Grant marketOnly = new FlyGramAdminCapabilityGate.Grant(false, false, false, false, true);
        gate.refresh(() -> { });
        timeout[0].run();
        pending[0].finish(marketOnly);
        check(gate.getGrant() == null);
        gate.refresh(() -> { });
        account.set(21);
        pending[0].finish(marketOnly);
        check(gate.getGrant() == null);
        gate.refresh(() -> { });
        pending[0].finish(marketOnly);
        check(gate.getGrant().canReadGiftMarket && !gate.getGrant().canReadDrops);
        gate.invalidate();
        check(gate.getGrant() == null);
        System.out.println("NATIVE_ADMIN_GIFT_MARKET_TESTS_OK");
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }
}
