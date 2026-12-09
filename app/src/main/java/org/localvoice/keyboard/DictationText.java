package org.localvoice.keyboard;

final class DictationText {
    static String forEditor(String phrase, CharSequence before, CharSequence selection, boolean afterPhrase) {
        if (phrase.isEmpty() || before == null || before.length() == 0
                || (selection != null && selection.length() != 0)) return phrase;

        int last = Character.codePointBefore(before, before.length());
        int first = phrase.codePointAt(0);
        if (Character.isWhitespace(last) || Character.isSpaceChar(last) || !Character.isLetterOrDigit(first)) return phrase;

        boolean latinBoundary = Character.isLetterOrDigit(last)
            && (Character.UnicodeScript.of(last) == Character.UnicodeScript.LATIN
                || Character.UnicodeScript.of(first) == Character.UnicodeScript.LATIN);
        return afterPhrase || latinBoundary ? " " + phrase : phrase;
    }

    private DictationText() { }
}
