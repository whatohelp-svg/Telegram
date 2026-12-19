package org.telegram.ui;

import java.util.HashMap;
import java.util.Map;

/** Standalone JVM QA capability fixture; no phone, bot, or server credentials. */
public final class FlySantaEntryContractTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static Map<String, Object> ready() {
        return new HashMap<>(Map.of(
                "ready", true, "protocol", "flygram-santa-v1", "scope", "qa",
                "user_id", "901001", "bot_id", "901005", "bot_username", "santa_fixture_bot"
        ));
    }

    public static void main(String[] args) {
        check(!FlySantaEntryContract.isQaRoute("org.telegram.messenger", "flygram.up.railway.app"), "production");
        check(!FlySantaEntryContract.isQaRoute("org.telegram.messenger.santaqa", "flygram.up.railway.app"), "no QA HTTP transport");
        check(!FlySantaEntryContract.isQaRoute("org.telegram.messenger", "flygram-santa-qa.test.invalid"), "no isolated app storage");
        check(FlySantaEntryContract.isQaRoute("org.telegram.messenger.santaqa", "flygram-santa-qa.test.invalid"), "fixture QA route");
        check(FlySantaEntryContract.parse(null, 901001) == null, "no config");
        check(FlySantaEntryContract.parse(Map.of(), 901001) == null, "no capability");
        FlySantaEntryContract.Ticket ticket = FlySantaEntryContract.parse(ready(), 901001);
        check(FlySantaEntryContract.matchesPeer(ticket, 901001, 901005, 901005, true, false, false), "verified native bot");
        check(!FlySantaEntryContract.matchesPeer(ticket, 901001, 901006, 901005, true, false, false), "resolver mismatch");
        check(!FlySantaEntryContract.matchesPeer(ticket, 901001, 901005, 901006, true, false, false), "profile mismatch");
        check(!FlySantaEntryContract.matchesPeer(ticket, 901001, -901005, 901005, true, false, false), "group peer");
        check(!FlySantaEntryContract.matchesPeer(ticket, 901001, 901005, 901005, false, false, false), "human impersonator");
        check(!FlySantaEntryContract.matchesPeer(ticket, 901001, 901005, 901005, true, true, false), "deleted bot");
        check(!FlySantaEntryContract.matchesPeer(ticket, 901001, 901005, 901005, true, false, true), "incomplete profile");
        check(!FlySantaEntryContract.matchesPeer(ticket, 901002, 901005, 901005, true, false, false), "switched account");
        check(FlySantaEntryContract.parse(ready(), 0) == null, "signed out");
        check(FlySantaEntryContract.parse(ready(), 901002) == null, "wrong QA account");
        var revoked = ready();
        revoked.put("ready", false);
        check(FlySantaEntryContract.parse(revoked, 901001) == null, "worker not ready");
        var untyped = ready();
        untyped.put("ready", "true");
        check(FlySantaEntryContract.parse(untyped, 901001) == null, "invalid boolean type");
        var numeric = ready();
        numeric.put("bot_id", 901005);
        check(FlySantaEntryContract.parse(numeric, 901001) == null, "numeric bot ID not accepted");
        var overflow = ready();
        overflow.put("bot_id", "9223372036854775808");
        check(FlySantaEntryContract.parse(overflow, 901001) == null, "bot ID overflow");
        var url = ready();
        url.put("bot_username", "https://example.invalid/bot");
        check(FlySantaEntryContract.parse(url, 901001) == null, "no external redirect");
        var unsupported = ready();
        unsupported.put("protocol", "flygram-santa-v2");
        check(FlySantaEntryContract.parse(unsupported, 901001) == null, "version unsupported");
        var prod = ready();
        prod.put("scope", "production");
        check(FlySantaEntryContract.parse(prod, 901001) == null, "requires QA scope");
        System.out.println("23 Android Santa QA contract checks passed");
    }
}
