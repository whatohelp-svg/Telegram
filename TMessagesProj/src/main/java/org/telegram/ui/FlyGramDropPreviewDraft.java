package org.telegram.ui;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;

/** User-entered preview inputs only. The server remains authoritative for availability and price. */
final class FlyGramDropPreviewDraft {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter
            .ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);

    static int positiveInt(String value) {
        final String raw = value.trim();
        if (!raw.matches("[0-9]{1,10}")) {
            throw new IllegalArgumentException();
        }
        final long parsed = Long.parseLong(raw);
        if (parsed <= 0 || parsed > Integer.MAX_VALUE) {
            throw new IllegalArgumentException();
        }
        return (int) parsed;
    }

    /** Blank means preview as immediate; nonexistent or ambiguous local times are rejected. */
    static long optionalStart(String value, ZoneId zone, long now) {
        final String raw = value.trim();
        if (raw.isEmpty()) {
            return 0;
        }
        final LocalDateTime local = LocalDateTime.parse(raw, FORMAT);
        final List<ZoneOffset> offsets = zone.getRules().getValidOffsets(local);
        if (offsets.size() != 1) {
            throw new IllegalArgumentException();
        }
        final long epoch = local.toEpochSecond(offsets.get(0));
        if (epoch <= now || epoch > 253_402_300_799L) {
            throw new IllegalArgumentException();
        }
        return epoch;
    }

    private FlyGramDropPreviewDraft() {
    }
}
