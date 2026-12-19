package org.telegram.ui;

/** A bounded native TGS reference tied to one authenticated drop and viewer. */
final class FlyGramAdminPreviewDocument {
    private static final String MIME = "application/x-tgsticker";
    private static final int MAX_REFERENCE_BYTES = 512;
    private static final int MAX_STICKER_BYTES = 512 * 1024;
    private static final String BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    private final long viewer, giftId;
    final long id, accessHash;
    final int dcId, size;
    final String mime;
    private final byte[] reference;

    interface Decoder {
        byte[] decode(String text);
    }

    private FlyGramAdminPreviewDocument(long viewer, long giftId, long id, long hash,
            byte[] reference, int dcId, int size) {
        this.viewer = viewer;
        this.giftId = giftId;
        this.id = id;
        this.accessHash = hash;
        this.reference = reference;
        this.dcId = dcId;
        this.size = size;
        this.mime = MIME;
    }

    static FlyGramAdminPreviewDocument parse(long viewer, long giftId, Object id, Object accessHash,
            Object reference, Object dcId, Object size, Object mime, Decoder decoder) {
        if (viewer <= 0 || giftId <= 0 || !MIME.equals(mime) || !(reference instanceof String)) return null;
        final Long document = decimal(id, false);
        final Long hash = decimal(accessHash, true);
        final int dc = boundedInt(dcId, 65535);
        final int length = boundedInt(size, MAX_STICKER_BYTES);
        if (document == null || document <= 0 || hash == null || hash == 0 || dc <= 0 || length <= 0) return null;
        final String encoded = (String) reference;
        if (!validReference(encoded)) return null;
        try {
            final byte[] decoded = decoder.decode(encoded);
            return decoded != null && decoded.length > 0 && decoded.length <= MAX_REFERENCE_BYTES
                    ? new FlyGramAdminPreviewDocument(viewer, giftId, document, hash, decoded.clone(), dc, length)
                    : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    byte[] referenceFor(long currentViewer, long currentGiftId, boolean canReadDrops) {
        return canReadDrops && currentViewer > 0 && currentViewer == viewer && currentGiftId == giftId
                ? reference.clone() : null;
    }

    private static Long decimal(Object raw, boolean signed) {
        if (!(raw instanceof String)) return null;
        String value = (String) raw;
        if (value.length() == 0 || value.length() > 20) return null;
        int start = signed && value.charAt(0) == '-' ? 1 : 0;
        if (start == value.length() || value.charAt(start) == '0' && value.length() != 1) return null;
        for (int i = start; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static int boundedInt(Object value, int max) {
        if (!(value instanceof Integer || value instanceof Long)) return 0;
        long parsed = ((Number) value).longValue();
        return parsed > 0 && parsed <= max ? (int) parsed : 0;
    }

    private static boolean validReference(String text) {
        final int length = text.length();
        if (length < 4 || length > ((MAX_REFERENCE_BYTES + 2) / 3) * 4 || length % 4 != 0) return false;
        final int pad = text.endsWith("==") ? 2 : text.endsWith("=") ? 1 : 0;
        final int decodedLength = length / 4 * 3 - pad;
        if (decodedLength <= 0 || decodedLength > MAX_REFERENCE_BYTES) return false;
        for (int i = 0; i < length - pad; i++) if (BASE64.indexOf(text.charAt(i)) < 0) return false;
        final int last = BASE64.indexOf(text.charAt(length - pad - 1));
        return pad == 0 || (last & (pad == 2 ? 15 : 3)) == 0;
    }
}
