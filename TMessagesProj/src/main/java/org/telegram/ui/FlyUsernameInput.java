package org.telegram.ui;

import android.text.InputFilter;

/** Keeps the editable value bare while accepting copied FlyGram usernames/links. */
final class FlyUsernameInput {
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
        if (input.regionMatches(true, offset, prefix, 0, prefix.length())
                && input.length() > offset + prefix.length()) {
            return input.substring(offset + prefix.length());
        }
        return input;
    }
}
