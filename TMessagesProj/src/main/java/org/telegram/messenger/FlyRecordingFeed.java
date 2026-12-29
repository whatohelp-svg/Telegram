package org.telegram.messenger;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicReference;

/** Bounded tap on the voice-note recorder. Never wait for recognition on the capture thread. */
public final class FlyRecordingFeed implements AutoCloseable {
    private static final AtomicReference<FlyRecordingFeed> active = new AtomicReference<>();
    private final ArrayBlockingQueue<byte[]> queue = new ArrayBlockingQueue<>(40);
    private static final byte[] END = new byte[0];
    private final int account, guid;
    private int sum, count;

    public FlyRecordingFeed(int account, int guid) {
        this.account = account;
        this.guid = guid;
        FlyRecordingFeed previous = active.getAndSet(this);
        if (previous != null) previous.close();
    }

    static void offer(int account, int guid, ByteBuffer pcm, int size, int rate) {
        FlyRecordingFeed feed = active.get();
        if (feed == null || feed.account != account || feed.guid != guid || size < 2) return;
        if (rate != 48000 || size > pcm.limit() || (size & 1) != 0) {
            feed.close();
            return;
        }
        // Both recorders capture mono signed PCM16 at 48 kHz. Keep the encoder's buffer intact.
        ByteBuffer input = pcm.duplicate().order(ByteOrder.nativeOrder());
        byte[] data = new byte[((size / 2 + feed.count) / 3) * 2];
        int pos = 0;
        for (int i = 0; i < size; i += 2) {
            feed.sum += input.getShort(i);
            if (++feed.count == 3) {
                int s = feed.sum / 3;
                data[pos++] = (byte) s;
                data[pos++] = (byte) (s >> 8);
                feed.sum = feed.count = 0;
            }
        }
        if (pos > 0 && !feed.queue.offer(data)) feed.close();
    }

    public byte[] take() throws InterruptedException {
        byte[] data = queue.take();
        return data == END ? null : data;
    }

    @Override public void close() {
        active.compareAndSet(this, null);
        queue.clear();
        queue.offer(END);
    }
}
