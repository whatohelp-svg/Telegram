package org.telegram.ui;

import android.text.InputFilter;

/** Keeps the editable value bare while accepting copied FlyGram usernames/links. */
public final class FlyUsernameInput {
    // Also accept links copied by previous versions.
    public static final String DISPLAY_PREFIX = "t.me/";

    public static String displayLink(String link) {
        String bare = link.startsWith("https://") ? link.substring(8) : link;
        String host = org.telegram.messenger.BuildVars.RISEGRAM_LINK_HOST + "/";
        return bare.regionMatches(true, 0, host, 0, host.length())
                ? DISPLAY_PREFIX + bare.substring(host.length()) : bare;
    }

    private FlyUsernameInput() {}

    static InputFilter filter(String linkPrefix) {
        return (source, start, end, dest, dstart, dend) -> {
            if (start == end || dstart != 0 || dend != dest.length()) {
                return null;
            }
            String pasted = source.subSequence(start, end).toString();
            String stripped = stripPrefix(pasted, linkPrefix);
            return stripped.equals(pasted) ? null : stripped;
        };
    }

    static String stripPrefix(String input, String linkPrefix) {
        if (input.startsWith("@")) {
            return input.substring(1);
        }
        if (linkPrefix == null || linkPrefix.isEmpty()) {
            return input;
        }
        final String prefix = linkPrefix + "/";
        final int offset = input.regionMatches(true, 0, "https://", 0, 8) ? 8 :
            input.regionMatches(true, 0, "http://", 0, 7) ? 7 : 0;
        String legacy = org.telegram.messenger.BuildVars.RISEGRAM_LINK_HOST + "/";
        if (input.regionMatches(true, offset, legacy, 0, legacy.length())) {
            return input.substring(offset + legacy.length());
        }
        if (input.regionMatches(true, offset, DISPLAY_PREFIX, 0, DISPLAY_PREFIX.length())) {
            return input.substring(offset + DISPLAY_PREFIX.length());
        }
        if (input.regionMatches(true, offset, prefix, 0, prefix.length())
                && input.length() > offset + prefix.length()) {
            return input.substring(offset + prefix.length());
        }
        return input;
    }
}
