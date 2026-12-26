package org.telegram.ui.Stars;

import java.util.HashSet;

/** Serialized by the UI thread. Stop scheduling on failure and drain pending receipts. */
final class GiftBatchWindow {
    interface Submit { void next(); }
    interface Done { void finish(int count, String error); }
    private final int total;
    private final Done done;
    private final Submit submit;
    private int started, pending, confirmed;
    private String error;
    private boolean finished;
    private final HashSet<Long> forms = new HashSet<>();

    GiftBatchWindow(int total, Submit submit, Done done) {
        this.total = total;
        this.submit = submit;
        this.done = done;
    }

    void pump() {
        while (error == null && started < total && pending < 6) {
            started++;
            pending++;
            submit.next();
        }
        if (!finished && pending == 0) {
            finished = true;
            done.finish(confirmed, error);
        }
    }

    boolean allow(long formId) {
        return error == null && formId != 0 && forms.add(formId);
    }

    void receipt(String failure) {
        if (finished) return;
        if (failure == null) confirmed++;
        else if (error == null) error = failure;
        pending--;
        pump();
    }
}
