package org.telegram.ui;

import java.util.Base64;
import java.util.Arrays;

public final class FlyGramAdminPreviewDocumentTest {
    public static void main(String[] args) {
        FlyGramAdminPreviewDocument result = parse(101, 77, "103", "-123", "AQID", 2, 450, "application/x-tgsticker");
        require(result != null && result.id == 103 && result.accessHash == -123 && result.dcId == 2 && result.size == 450);
        require(Arrays.equals(result.referenceFor(101, 77, true), new byte[]{1, 2, 3}));
        byte[] copy = result.referenceFor(101, 77, true);
        copy[0] = 97;
        require(result.referenceFor(101, 77, true)[0] == 1);
        require(result.referenceFor(101, 77, false) == null);
        require(result.referenceFor(10, 77, true) == null);
        require(result.referenceFor(101, 78, true) == null);
        require(parse(0, 77, "103", "-123", "AQID", 2, 450, "application/x-tgsticker") == null);
        require(parse(101, 77, null, "-123", "AQID", 2, 450, "application/x-tgsticker") == null);
        require(parse(101, 77, "001", "-123", "AQID", 2, 450, "application/x-tgsticker") == null);
        require(parse(101, 77, "103", "0", "AQID", 2, 450, "application/x-tgsticker") == null);
        require(parse(101, 77, "103", "-123", null, 2, 450, "application/x-tgsticker") == null);
        for (String invalid : new String[]{"", "A", "A===", "AB==", "AQID\n", "AQ-D", "AQD=", "AQID===="}) {
            require(parse(101, 77, "103", "-123", invalid, 2, 450, "application/x-tgsticker") == null);
        }
        require(parse(101, 77, "103", "-123", "AQ==", "2", 450, "application/x-tgsticker") == null);
        require(parse(101, 77, "103", "-123", "AQ==", 2, 524289, "application/x-tgsticker") == null);
        require(parse(101, 77, "103", "-123", "AQ==", 2, 450, "text/html") == null);
        require(parse(101, 77, "103", "-9223372036854775808", "AQ==", 2, 450, "application/x-tgsticker") != null);
        require(parse(101, 77, "103", "-123", Base64.getEncoder().encodeToString(new byte[512]), 2, 450,
                "application/x-tgsticker") != null);
        require(parse(101, 77, "103", "-123", Base64.getEncoder().encodeToString(new byte[513]), 2, 450,
                "application/x-tgsticker") == null);
        System.out.println("NATIVE_ADMIN_PREVIEW_TESTS_OK");
    }

    private static FlyGramAdminPreviewDocument parse(long viewer, long gift, Object id, Object hash, Object ref, Object dc,
            Object size, Object mime) {
        return FlyGramAdminPreviewDocument.parse(viewer, gift, id, hash, ref, dc, size, mime, Base64.getDecoder()::decode);
    }

    private static void require(boolean condition) {
        if (!condition) throw new AssertionError();
    }
}
