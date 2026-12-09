package org.localvoice.keyboard;

final class TranscriptEdit {
    final String text;
    final int start;
    final int end;

    TranscriptEdit(String text, int start, int end) {
        this.text = text;
        if (start < 0 || end < 0) {
            this.start = text.length();
            this.end = text.length();
        } else {
            this.start = Math.min(text.length(), Math.min(start, end));
            this.end = Math.min(text.length(), Math.max(start, end));
        }
    }

    TranscriptEdit replace(String words) {
        if (words.isEmpty()) return this;
        String before = text.substring(0, start);
        String after = text.substring(end);
        String replacement = words;
        // Voice insertions at a caret should behave like new words. A selection replaces its exact span.
        if (start == end) {
            replacement = DictationText.forEditor(words, before, null, false);
            if (!after.isEmpty() && !DictationText.forEditor(after, words, null, false).equals(after)) {
                replacement += " ";
            }
        }
        int cursor = before.length() + replacement.length();
        return new TranscriptEdit(before + replacement + after, cursor, cursor);
    }
}
