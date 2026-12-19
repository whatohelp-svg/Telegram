package org.telegram.ui;

import java.util.function.LongSupplier;

/**
 * Presentation gate only: never an authorization boundary. A server must derive the caller
 * from its authenticated session and check access again on every future admin operation.
 * Confined to the UI thread; this class stores no persistent grants.
 */
final class FlyGramAdminCapabilityGate {
    static final class Grant {
        final boolean canReadDrops;
        final boolean canPreviewDrops;
        final boolean canReadOverview;
        final boolean canReadUsers;
        final boolean canReadGiftMarket;

        Grant(boolean canReadDrops) {
            this(canReadDrops, false);
        }

        Grant(boolean canReadDrops, boolean canPreviewDrops) {
            this(canReadDrops, canPreviewDrops, false);
        }

        Grant(boolean canReadDrops, boolean canPreviewDrops, boolean canReadOverview) {
            this(canReadDrops, canPreviewDrops, canReadOverview, false);
        }

        Grant(boolean canReadDrops, boolean canPreviewDrops, boolean canReadOverview, boolean canReadUsers) {
            this(canReadDrops, canPreviewDrops, canReadOverview, canReadUsers, false);
        }

        Grant(boolean canReadDrops, boolean canPreviewDrops, boolean canReadOverview, boolean canReadUsers, boolean canReadGiftMarket) {
            this.canReadDrops = canReadDrops;
            this.canPreviewDrops = canPreviewDrops;
            this.canReadOverview = canReadOverview;
            this.canReadUsers = canReadUsers;
            this.canReadGiftMarket = canReadGiftMarket;
        }
    }

    interface Result {
        void finish(Grant grant);
    }

    interface ServerSource {
        // Complete on the UI thread; null means denied, unavailable, or unverified.
        void request(Result callback);
    }

    interface Deadline {
        void schedule(Runnable timeout);
    }

    // The app and server do not yet share a verified native capability RPC.
    static final ServerSource CLOSED_UNTIL_SERVER_SUPPORT = callback -> callback.finish(null);

    private final LongSupplier activeUser;
    private final ServerSource source;
    private final Deadline deadline;
    private long generation;
    private long grantedTo;
    private Grant grant;

    FlyGramAdminCapabilityGate(LongSupplier activeUser, ServerSource source, Deadline deadline) {
        this.activeUser = activeUser;
        this.source = source;
        this.deadline = deadline;
    }

    Grant getGrant() {
        return grantedTo != 0 && grantedTo == activeUser.getAsLong() ? grant : null;
    }

    void invalidate() {
        generation++;
        grantedTo = 0;
        grant = null;
    }

    void refresh(Runnable changed) {
        invalidate();
        final long user = activeUser.getAsLong();
        if (user == 0) {
            changed.run();
            return;
        }
        final long request = generation;
        // A timeout, exception or second completion cannot grant access.
        final Result finish = value -> {
            if (request != generation) {
                return;
            }
            generation++;
            if (value != null && user == activeUser.getAsLong()) {
                grantedTo = user;
                grant = value;
            }
            changed.run();
        };
        try {
            source.request(finish);
            if (request == generation) {
                deadline.schedule(() -> finish.finish(null));
            }
        } catch (RuntimeException e) {
            finish.finish(null);
        }
    }
}
