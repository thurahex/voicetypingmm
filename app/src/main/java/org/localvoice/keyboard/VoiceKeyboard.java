package org.localvoice.keyboard;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import java.util.ArrayDeque;

public final class VoiceKeyboard extends InputMethodService {
    private int paper;
    private int ink;
    private int muted;
    private int outline;
    private int well;
    private int action;
    private int actionInk;
    private int recordingColor;
    private int recordingInk;

    private LiveDictation dictation;
    private LiveDictation.Session session;
    private InputConnection editor;
    private long attempt;
    private boolean privateField;
    private boolean finishing;
    private boolean direct;
    private boolean insertedPhrase;
    private boolean reviewing;
    private String liveText = "";
    private String draft = "";
    private String message;
    private TranscriptEdit revision;
    private final ArrayDeque<TranscriptEdit> undo = new ArrayDeque<>();

    private LinearLayout panel;
    private Button overflow;
    private TextView heading;
    private TextView status;
    private ResizablePreview preview;
    private LinearLayout tools;
    private Button revise;
    private Button undoEdit;
    private Button eraseDraft;
    private Button primary;
    private Button secondary;

    @Override public void onCreate() {
        super.onCreate();
        dictation = new LiveDictation(this);
    }

    @Override public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override public View onCreateInputView() {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = row();
        LinearLayout headings = new LinearLayout(this);
        headings.setOrientation(LinearLayout.VERTICAL);
        headings.setPadding(dp(2), dp(2), dp(6), dp(2));
        header.addView(headings, new LinearLayout.LayoutParams(0, -2, 1));
        heading = new TextView(this);
        heading.setText("Voice composer");
        heading.setTextSize(17);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        headings.addView(heading);
        status = new TextView(this);
        status.setTextSize(13);
        status.setMaxLines(2);
        status.setEllipsize(TextUtils.TruncateAt.END);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        headings.addView(status);

        overflow = button("⋯", this::openMenu);
        overflow.setTextSize(24);
        overflow.setContentDescription("Composer options");
        header.addView(overflow, new LinearLayout.LayoutParams(dp(48), dp(48)));

        preview = new ResizablePreview(this, true);
        preview.onEdit(previous -> {
            if (reviewing && session == null) {
                remember(previous);
                draft = preview.editedText();
                updateEditActions();
            }
        });
        LinearLayout.LayoutParams transcriptBounds = new LinearLayout.LayoutParams(-1, -2);
        transcriptBounds.topMargin = dp(8);
        panel.addView(preview, transcriptBounds);

        tools = row();
        revise = button("Edit by voice", () -> start(preview.selection()));
        tools.addView(revise, new LinearLayout.LayoutParams(0, -2, 2));
        undoEdit = button("Undo", this::undoEdit);
        LinearLayout.LayoutParams undoBounds = new LinearLayout.LayoutParams(0, -2, 1);
        undoBounds.setMarginStart(dp(6));
        tools.addView(undoEdit, undoBounds);
        eraseDraft = button("⌫", preview::backspace);
        eraseDraft.setTextSize(22);
        eraseDraft.setContentDescription("Backspace in transcript");
        LinearLayout.LayoutParams eraseBounds = new LinearLayout.LayoutParams(dp(52), dp(48));
        eraseBounds.setMarginStart(dp(6));
        tools.addView(eraseDraft, eraseBounds);

        LinearLayout footer = row();
        primary = button("", this::primaryAction);
        primary.setTextSize(17);
        primary.setMinimumHeight(dp(54));
        footer.addView(primary, new LinearLayout.LayoutParams(0, -2, 1));
        secondary = button("", this::secondaryAction);
        LinearLayout.LayoutParams sideBounds = new LinearLayout.LayoutParams(-2, -2);
        sideBounds.setMarginStart(dp(8));
        footer.addView(secondary, sideBounds);
        panel.setOnApplyWindowInsetsListener((view, insets) -> {
            WindowInsets rootInsets = view.getRootWindowInsets();
            applyNavigationClearance(rootInsets == null ? insets : rootInsets);
            return insets;
        });
        applyNavigationClearance(panel.getRootWindowInsets());
        applyAppearance();
        render();
        return panel;
    }

    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        int type = info == null ? 0 : info.inputType;
        int kind = type & InputType.TYPE_MASK_CLASS;
        int variation = type & InputType.TYPE_MASK_VARIATION;
        privateField = type == InputType.TYPE_NULL || (kind == InputType.TYPE_CLASS_TEXT
            && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
            || (kind == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        discard();
    }

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        if (panel != null) panel.requestApplyInsets();
        applyAppearance();
        render();
    }

    @Override public void onFinishInputView(boolean finishingInput) {
        discard();
        super.onFinishInputView(finishingInput);
    }

    @Override public void onFinishInput() {
        discard();
        super.onFinishInput();
    }

    @Override public void onDestroy() {
        clear();
        dictation.close();
        super.onDestroy();
    }

    private void primaryAction() {
        if (privateField || finishing) return;
        if (session != null) {
            finishing = true;
            session.stop();
            render();
        } else if (reviewing) {
            insert();
        } else {
            start(null);
        }
    }

    private void secondaryAction() {
        if (revision != null) {
            TranscriptEdit original = revision;
            invalidateRecording();
            render();
            preview.select(original);
        } else if (session != null && !direct) {
            discard();
        } else {
            backspaceInField();
        }
    }

    private void start(TranscriptEdit edit) {
        if (privateField || session != null) return;
        if (!configured()) {
            openSettings();
            return;
        }
        editor = getCurrentInputConnection();
        if (editor == null) return;
        long recording = ++attempt;
        revision = edit;
        direct = edit == null && directTyping();
        if (edit == null) insertedPhrase = false;
        message = null;
        liveText = "";
        session = dictation.start(new LiveDictation.Listener() {
            @Override public void phrase(String text) {
                if (!isCurrent(recording)) return;
                liveText = appendPhrase(liveText, text);
                if (direct) {
                    if (commit(editor, text)) insertedPhrase = true;
                    else {
                        direct = false;
                        message = "Some text needs review";
                    }
                }
                if (!direct && revision == null) draft = appendPhrase(draft, text);
                render();
            }

            @Override public void processing() {
                if (!isCurrent(recording)) return;
                finishing = true;
                render();
            }

            @Override public void finished(String error) {
                if (isCurrent(recording)) finish(error);
            }
        });
        render();
    }

    private void finish(String error) {
        TranscriptEdit caret = revision;
        if (revision != null) {
            if (error == null && !liveText.isEmpty()) {
                remember(revision);
                caret = revision.replace(liveText);
                draft = caret.text;
            }
            reviewing = true;
        } else {
            reviewing = !draft.isEmpty();
        }
        if (error != null) message = error;
        else if (liveText.isEmpty()) message = "No speech detected. Try again.";
        else if (direct) message = "Text added to the active field";
        session = null;
        revision = null;
        finishing = false;
        direct = false;
        liveText = "";
        render();
        if (caret != null) preview.select(caret);
        dictation.releaseWhenIdle();
    }

    private boolean isCurrent(long recording) {
        return attempt == recording && session != null && !privateField && editor == getCurrentInputConnection();
    }

    private void invalidateRecording() {
        ++attempt;
        if (session != null) session.cancel();
        session = null;
        finishing = false;
        direct = false;
        revision = null;
        liveText = "";
        message = null;
        dictation.releaseWhenIdle();
    }

    private void clear() {
        invalidateRecording();
        editor = null;
        insertedPhrase = false;
        reviewing = false;
        draft = "";
        undo.clear();
    }

    private void discard() {
        clear();
        render();
    }

    private void remember(TranscriptEdit change) {
        if (undo.size() == 16) undo.removeLast();
        undo.push(change);
    }

    private void undoEdit() {
        if (undo.isEmpty()) return;
        TranscriptEdit previous = undo.pop();
        draft = previous.text;
        render();
        preview.select(previous);
    }

    private void clearDraft() {
        remember(preview.selection());
        draft = "";
        render();
    }

    private void insert() {
        InputConnection connection = getCurrentInputConnection();
        if (connection == null || connection != editor) {
            discard();
            return;
        }
        draft = preview.editedText();
        if (draft.trim().isEmpty()) return;
        if (commit(connection, draft)) discard();
        else {
            message = "The app could not accept this text";
            render();
        }
    }

    private void backspaceInField() {
        InputConnection connection = getCurrentInputConnection();
        if (connection == null || (session != null && connection != editor)) return;
        CharSequence selection = connection.getSelectedText(0);
        if (selection != null && selection.length() > 0) {
            connection.commitText("", 1);
        } else if (!connection.deleteSurroundingTextInCodePoints(1, 0)) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
        }
    }

    private static String appendPhrase(String existing, String phrase) {
        return existing.isEmpty() ? phrase : existing + " " + phrase;
    }

    private boolean commit(InputConnection connection, String text) {
        CharSequence before = connection.getTextBeforeCursor(2, 0);
        return connection.commitText(DictationText.forEditor(text, before, connection.getSelectedText(0), insertedPhrase), 1);
    }

    private boolean configured() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void render() {
        if (primary == null) return;
        boolean recording = session != null;
        boolean review = reviewing && !recording;
        boolean setup = !privateField && !recording && !review && !configured();

        String subtitle;
        if (privateField) subtitle = "Voice unavailable in this field";
        else if (finishing) subtitle = revision == null ? "Finishing transcript…" : "Finishing edit…";
        else if (recording) subtitle = revision != null ? "Listening for your edit" : direct ? "Listening · Direct typing" : "Listening offline";
        else if (message != null) subtitle = message;
        else if (review) subtitle = "Tap to move the cursor. Hold to select.";
        else subtitle = directTyping() ? "Direct typing · Offline" : "Draft mode · Offline";
        status.setText(subtitle);
        status.setTextColor(muted);

        preview.setVisibility(privateField ? View.GONE : View.VISIBLE);
        preview.compact(!recording && !review);
        if (!review) preview.editable(false);
        String text = revision != null ? revision.replace(liveText).text : recording ? liveText : draft;
        String placeholder = setup ? "Set up offline speech to start." : recording ? "Your transcript will appear here."
            : "Speak Burmese.";
        preview.showText(review ? draft : text.isEmpty() ? placeholder : text,
            !review && text.isEmpty() ? muted : ink, recording);
        if (review) preview.editable(true);

        tools.setVisibility(review ? View.VISIBLE : View.GONE);
        primary.setText(finishing ? "Transcribing…" : recording ? "Stop recording" : review ? "Insert text" : setup ? "Set up voice typing" : "Speak");
        primary.setEnabled(!privateField && !finishing && (!review || !draft.trim().isEmpty()));
        style(primary, recording && !finishing ? recordingColor : action, recording && !finishing ? recordingInk : actionInk);

        secondary.setVisibility(review ? View.GONE : View.VISIBLE);
        boolean cancel = recording && !direct;
        secondary.setText(cancel ? "Cancel" : "Backspace");
        secondary.setContentDescription(cancel ? "Cancel recording" : "Backspace in active field");
        updateEditActions();
    }

    private void updateEditActions() {
        if (reviewing && session == null) {
            primary.setEnabled(!draft.trim().isEmpty());
            undoEdit.setEnabled(!undo.isEmpty());
            eraseDraft.setEnabled(!draft.isEmpty());
        }
    }

    private boolean directTyping() {
        return KeyboardPreferences.get(this).getBoolean(KeyboardPreferences.DIRECT, false);
    }

    private void hideComposer() {
        discard();
        requestHideSelf(0);
    }

    private void openSettings() {
        hideComposer();
        startActivity(new Intent(this, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void openMenu() {
        PopupMenu menu = new PopupMenu(this, overflow);
        if (reviewing && session == null) {
            menu.getMenu().add("Clear draft").setOnMenuItemClickListener(item -> {
                clearDraft();
                return true;
            });
        } else if (session == null) {
            menu.getMenu().add(directTyping() ? "Switch to draft mode" : "Switch to direct typing")
                .setOnMenuItemClickListener(item -> {
                    KeyboardPreferences.get(this).edit().putBoolean(KeyboardPreferences.DIRECT, !directTyping()).apply();
                    render();
                    return true;
                });
        }
        menu.getMenu().add("Choose keyboard").setOnMenuItemClickListener(item -> {
            getSystemService(InputMethodManager.class).showInputMethodPicker();
            return true;
        });
        menu.getMenu().add("Hide composer").setOnMenuItemClickListener(item -> {
            hideComposer();
            return true;
        });
        menu.getMenu().add("Settings").setOnMenuItemClickListener(item -> {
            openSettings();
            return true;
        });
        menu.show();
    }

    private void applyAppearance() {
        if (panel == null) return;
        boolean light = KeyboardPreferences.isLight(this);
        paper = light ? 0xfffaf7f2 : 0xff191a20;
        ink = light ? 0xff242125 : 0xfff7f2ee;
        muted = light ? 0xff655f66 : 0xffc4bac3;
        outline = light ? 0xffdcd3cd : 0xff4a404f;
        well = light ? 0xffefe8e2 : 0xff2a2531;
        action = light ? 0xff633d77 : 0xffe7c6fb;
        actionInk = light ? 0xffffffff : 0xff352140;
        recordingColor = light ? 0xff993e36 : 0xffffb6a4;
        recordingInk = light ? 0xffffffff : 0xff421b15;
        panel.setBackgroundColor(paper);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getWindow().getInsetsController();
            if (controller != null) {
                int flag = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(light ? flag : 0, flag);
            }
        }
        heading.setTextColor(ink);
        preview.colors(light ? 0xfffffdfa : 0xff222027, outline, well, muted);
        preview.reloadSize();
        for (Button control : new Button[]{overflow, revise, undoEdit, eraseDraft, secondary}) style(control, well, ink);
    }

    @SuppressWarnings("deprecation")
    private void applyNavigationClearance(WindowInsets insets) {
        int bottom = 0;
        int left = 0;
        int right = 0;
        boolean sideNavigation = false;
        if (insets != null && Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets navigation = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars());
            android.graphics.Insets safe = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()
                | WindowInsets.Type.captionBar() | WindowInsets.Type.displayCutout()
                | WindowInsets.Type.tappableElement() | WindowInsets.Type.mandatorySystemGestures());
            bottom = safe.bottom;
            left = Math.max(navigation.left, insets.getInsets(WindowInsets.Type.displayCutout()).left);
            right = Math.max(navigation.right, insets.getInsets(WindowInsets.Type.displayCutout()).right);
            sideNavigation = bottom == 0 && (navigation.left > 0 || navigation.right > 0);
        } else if (insets != null) {
            left = insets.getStableInsetLeft();
            right = insets.getStableInsetRight();
            bottom = insets.getStableInsetBottom();
        }
        // Some gesture-navigation builds report only the pill inset while drawing IME buttons above it.
        int fallback = Build.VERSION.SDK_INT >= 30 && !sideNavigation ? dp(48) : 0;
        int clearance = Math.max(bottom, fallback);
        int padding = clearance + dp(10);
        int horizontal = dp(14);
        if (panel.getPaddingLeft() != horizontal + left || panel.getPaddingRight() != horizontal + right
                || panel.getPaddingBottom() != padding) {
            panel.setPadding(horizontal + left, dp(5), horizontal + right, padding);
            preview.navigationClearance(Math.round(clearance / getResources().getDisplayMetrics().density));
        }
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(-1, -2);
        if (panel.getChildCount() > 0) bounds.topMargin = dp(8);
        panel.addView(row, bounds);
        return row;
    }

    private Button button(String text, Runnable action) {
        Button view = new Button(this);
        view.setText(text);
        view.setTextSize(14);
        view.setAllCaps(false);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setMinWidth(0);
        view.setMinimumWidth(dp(48));
        view.setMinimumHeight(dp(48));
        view.setPadding(dp(8), 0, dp(8), 0);
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private void style(Button view, int background, int foreground) {
        int[][] states = {{-android.R.attr.state_enabled}, {}};
        view.setTextColor(new ColorStateList(states, new int[]{muted, foreground}));
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(new ColorStateList(states, new int[]{well, background}));
        surface.setCornerRadius(dp(18));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x325c496b), surface, null));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
