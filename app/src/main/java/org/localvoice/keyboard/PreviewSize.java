package org.localvoice.keyboard;

final class PreviewSize {
    static int width(int available, int percent) {
        int minimum = Math.min(176, available);
        return Math.max(minimum, Math.min(available, Math.round(available * (percent / 100f))));
    }

    static int height(int screenHeight, int preferred, int navigationClearance) {
        int proportionalLimit = screenHeight * 52 / 100 - 74;
        int remainingHeight = screenHeight - 232 - navigationClearance;
        int maximum = Math.max(52, Math.min(420, Math.min(proportionalLimit, remainingHeight)));
        return Math.max(52, Math.min(maximum, preferred));
    }

    static int percentage(int actualWidth, int available) {
        return Math.max(1, Math.min(100, Math.round(100f * actualWidth / Math.max(1, available))));
    }

    private PreviewSize() { }
}
