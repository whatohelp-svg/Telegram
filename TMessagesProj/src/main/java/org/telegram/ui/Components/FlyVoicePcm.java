package org.telegram.ui.Components;

import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Decode directly into the recognizer pipe. No plaintext audio files. */
final class FlyVoicePcm {
    static void stream(File file, OutputStream sink) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        try {
            extractor.setDataSource(file.getAbsolutePath());
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null || !mime.startsWith("audio/")) continue;
                extractor.selectTrack(i);
                decoder = MediaCodec.createDecoderByType(mime);
                decoder.configure(format, null, null, 0);
                decoder.start();
                break;
            }
            if (decoder == null) throw new IOException("No audio");
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean eof = false;
            int phase = 0, count = 0, sum = 0, idle = 0, samples = 0;
            byte[] chunk = new byte[8192];
            int size = 0;
            while (!Thread.currentThread().isInterrupted()) {
                if (++idle > 500) throw new IOException("Decoder timeout");
                if (!eof) {
                    int index = decoder.dequeueInputBuffer(10000);
                    if (index >= 0) {
                        int n = extractor.readSampleData(decoder.getInputBuffer(index), 0);
                        eof = n < 0;
                        decoder.queueInputBuffer(index, 0, Math.max(n, 0), eof ? 0 : extractor.getSampleTime(),
                                eof ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                        if (!eof) extractor.advance();
                    }
                }
                int index = decoder.dequeueOutputBuffer(info, 10000);
                if (index < 0) continue;
                idle = 0;
                try {
                    if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        MediaFormat out = decoder.getOutputFormat(index);
                        int hz = out.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        int channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        if (hz < 16000 || hz > 192000 || channels < 1 || channels > 2 ||
                                out.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) != AudioFormat.ENCODING_PCM_16BIT)
                            throw new IOException("Unsupported PCM");
                        ByteBuffer b = decoder.getOutputBuffer(index).order(ByteOrder.LITTLE_ENDIAN);
                        while (b.remaining() >= channels * 2) {
                            for (int c = 0; c < channels; c++) sum += b.getShort();
                            count += channels;
                            phase += 16000;
                            if (phase >= hz) {
                                phase -= hz;
                                int sample = sum / count;
                                sum = count = 0;
                                if (++samples > 16000 * 300) throw new IOException("Duration");
                                chunk[size++] = (byte) sample;
                                chunk[size++] = (byte) (sample >> 8);
                                if (size == chunk.length) {
                                    sink.write(chunk);
                                    size = 0;
                                }
                            }
                        }
                    }
                } finally {
                    decoder.releaseOutputBuffer(index, false);
                }
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
            if (samples == 0) throw new IOException("Empty audio");
            sink.write(chunk, 0, size);
        } finally {
            extractor.release();
            if (decoder != null) decoder.release();
        }
    }
}
