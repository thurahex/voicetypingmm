package org.localvoice.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.icu.text.BreakIterator;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.Consumer;

/** A centered transcript card. The upper grip on the IME matches its bottom-anchored window. */
final class ResizablePreview extends FrameLayout {
    private final FrameLayout card;
    private final ScrollView scroll;
    private final EditText text;
    private final Grip grip;
    private final boolean bottomAnchored;
    private final SharedPreferences preferences;
    private int widthPercent;
    private int preferredHeight;
    private int navigationClearance;
    private boolean settingText;
    private boolean compact;

    ResizablePreview(Context context, boolean bottomAnchored) {
        super(context);
        this.bottomAnchored = bottomAnchored;
        preferences = KeyboardPreferences.get(context);

        card = new FrameLayout(context);
        addView(card, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        card.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        text = new EditText(context);
        text.setBackground(null);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        text.setShowSoftInputOnFocus(false);
        text.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        text.setTextSize(19);
        text.setLineSpacing(dp(3), 1);
        text.setGravity(Gravity.TOP | Gravity.START);
        scroll.addView(text, new ScrollView.LayoutParams(-1, -2));
        grip = new Grip(context);
        FrameLayout.LayoutParams gripBounds = new FrameLayout.LayoutParams(dp(48), dp(48),
            Gravity.RIGHT | (bottomAnchored ? Gravity.TOP : Gravity.BOTTOM));
        card.addView(grip, gripBounds);
        // Reserve a strip beside the grip so neither the glyph nor its hit target covers the words.
        text.setPadding(dp(14), dp(12), dp(49), dp(12));
        editable(false);
        reloadSize();
    }

    void reloadSize() {
        widthPercent = preferences.getInt(KeyboardPreferences.PREVIEW_WIDTH, 100);
        preferredHeight = KeyboardPreferences.savedPreviewHeight(preferences);
        requestLayout();
    }

    void navigationClearance(int clearance) {
        navigationClearance = clearance;
        requestLayout();
    }

    void resetSize() {
        preferences.edit().remove(KeyboardPreferences.PREVIEW_WIDTH)
            .remove(KeyboardPreferences.PREVIEW_HEIGHT_DP).remove(KeyboardPreferences.PREVIEW).apply();
        reloadSize();
    }

    void colors(int surface, int border, int gripBackground, int gripInk) {
        GradientDrawable background = rounded(surface, 18);
        background.setStroke(dp(1), border);
        card.setBackground(background);
        grip.setTextColor(gripInk);
        grip.setBackground(new RippleDrawable(ColorStateList.valueOf(0x3a78899f),
            rounded(gripBackground, 14), null));
    }

    void showText(String value, int ink, boolean followEnd) {
        boolean changed = !value.contentEquals(text.getText());
        if (changed) {
            settingText = true;
            text.setText(value);
            settingText = false;
        }
        text.setTextColor(ink);
        if (changed) scroll.post(() -> scroll.scrollTo(0, followEnd ? Math.max(0, text.getHeight() - scroll.getHeight()) : 0));
    }

    void compact(boolean compact) {
        if (this.compact == compact) return;
        this.compact = compact;
        grip.setVisibility(compact ? View.GONE : View.VISIBLE);
        text.setPadding(dp(14), dp(12), dp(compact ? 14 : 49), dp(12));
        requestLayout();
    }

    void onEdit(Consumer<TranscriptEdit> listener) {
        text.addTextChangedListener(new TextWatcher() {
            private TranscriptEdit previous;

            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {
                previous = !settingText && text.isFocusable() ? selection() : null;
            }

            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { }

            @Override public void afterTextChanged(Editable value) {
                if (previous != null) listener.accept(previous);
                previous = null;
            }
        });
    }

    TranscriptEdit selection() {
        return new TranscriptEdit(editedText(), text.getSelectionStart(), text.getSelectionEnd());
    }

    void select(TranscriptEdit snapshot) {
        text.setSelection(Math.min(snapshot.start, text.length()), Math.min(snapshot.end, text.length()));
    }

    void editable(boolean enabled) {
        if (text.isFocusable() == enabled) return;
        if (!enabled) text.clearFocus();
        text.setFocusable(enabled);
        text.setFocusableInTouchMode(enabled);
        text.setCursorVisible(enabled);
        text.setLongClickable(enabled);
        if (enabled) text.setSelection(text.length());
    }

    String editedText() {
        return text.getText().toString();
    }

    void backspace() {
        int anchor = text.getSelectionStart();
        int focus = text.getSelectionEnd();
        int start = anchor < 0 || focus < 0 ? text.length() : Math.min(anchor, focus);
        int end = anchor < 0 || focus < 0 ? text.length() : Math.max(anchor, focus);
        if (start == end && start > 0) {
            BreakIterator graphemes = BreakIterator.getCharacterInstance();
            graphemes.setText(editedText());
            start = graphemes.preceding(start);
        }
        if (start >= 0 && start < end) {
            text.getText().delete(start, end);
            text.setSelection(start);
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int available = MeasureSpec.getSize(widthSpec);
        int availableDp = pxToDp(available);
        int desired = dp(PreviewSize.width(availableDp, widthPercent));
        int height = dp(compact ? 62 : allowedHeight(preferredHeight));
        card.getLayoutParams().width = Math.min(available, desired);
        card.getLayoutParams().height = height;
        super.onMeasure(widthSpec, heightSpec);
    }

    private void resize(int widthDp, int heightDp, boolean changeWidth, boolean changeHeight) {
        if (changeWidth) {
            int available = pxToDp(getWidth());
            widthPercent = PreviewSize.percentage(PreviewSize.width(available,
                PreviewSize.percentage(widthDp, available)), available);
        }
        if (changeHeight) {
            preferredHeight = allowedHeight(heightDp);
        }
        requestLayout();
    }

    private int allowedHeight(int target) {
        return PreviewSize.height(getResources().getConfiguration().screenHeightDp, target, navigationClearance);
    }

    private void save(boolean width, boolean height) {
        SharedPreferences.Editor edit = preferences.edit();
        if (width) edit.putInt(KeyboardPreferences.PREVIEW_WIDTH, widthPercent);
        if (height) edit.putInt(KeyboardPreferences.PREVIEW_HEIGHT_DP, preferredHeight);
        edit.apply();
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int units) { return Math.round(units * getResources().getDisplayMetrics().density); }

    private int pxToDp(float px) { return Math.round(px / getResources().getDisplayMetrics().density); }

    private final class Grip extends TextView {
        private final int wider = View.generateViewId();
        private final int narrower = View.generateViewId();
        private final int taller = View.generateViewId();
        private final int shorter = View.generateViewId();
        private final int touchSlop;
        private float startX;
        private float startY;
        private int startWidth;
        private int startHeight;
        private boolean dragging;
        private boolean movedWidth;
        private boolean movedHeight;

        Grip(Context context) {
            super(context);
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            setText(bottomAnchored ? "↗" : "↘");
            setTextSize(24);
            setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            setGravity(Gravity.CENTER);
            setContentDescription("Resize transcript");
            setTooltipText(bottomAnchored ? "Drag sideways or up to resize" : "Drag sideways or down to resize");
            setFocusable(true);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = event.getRawX();
                    startY = event.getRawY();
                    startWidth = pxToDp(card.getWidth());
                    startHeight = pxToDp(card.getHeight());
                    dragging = true;
                    movedWidth = false;
                    movedHeight = false;
                    setPressed(true);
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging) return true;
                    float deltaX = event.getRawX() - startX;
                    float deltaY = event.getRawY() - startY;
                    movedWidth |= Math.abs(deltaX) > touchSlop;
                    movedHeight |= Math.abs(deltaY) > touchSlop;
                    if (movedWidth || movedHeight) {
                        resize(startWidth + pxToDp(2 * deltaX),
                            startHeight + pxToDp(bottomAnchored ? -deltaY : deltaY), movedWidth, movedHeight);
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) reloadSize();
                    endDrag();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (dragging && (movedWidth || movedHeight)) save(movedWidth, movedHeight);
                    endDrag();
                    return true;
                default:
                    return true;
            }
        }

        private void endDrag() {
            dragging = false;
            setPressed(false);
            getParent().requestDisallowInterceptTouchEvent(false);
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(wider, "Increase width"));
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(narrower, "Decrease width"));
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(taller, "Increase height"));
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(shorter, "Decrease height"));
        }

        @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
            boolean width = action == wider || action == narrower;
            boolean height = action == taller || action == shorter;
            if (!width && !height) return super.performAccessibilityAction(action, arguments);
            resize(pxToDp(card.getWidth()) + (action == wider ? 24 : -24),
                pxToDp(card.getHeight()) + (action == taller ? 24 : -24), width, height);
            save(width, height);
            announceForAccessibility("Preview size saved");
            return true;
        }
    }
}
