package org.localvoice.keyboard;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.Gravity;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public final class SetupActivity extends Activity {
    private static final int BACKGROUND = 0xffeff4f8;
    private static final int INK = 0xff18273a;
    private static final int MUTED = 0xff4d6177;
    private static final String[] THEMES = {"Dark", "Light", "Follow system"};
    private Button microphone;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(44), dp(20), dp(28));
        int width = getResources().getConfiguration().screenWidthDp;
        scroll.addView(page, new android.widget.FrameLayout.LayoutParams(width > 640 ? dp(640) : -1, -2, Gravity.CENTER_HORIZONTAL));
        setContentView(scroll);
        heading(page, getApplicationInfo().loadLabel(getPackageManager()).toString(), 30);
        label(page, "မြန်မာ  ·  Offline", 16);

        SharedPreferences preferences = KeyboardPreferences.get(this);
        LinearLayout typing = card(page);
        heading(typing, "Voice typing", 20);
        Switch direct = new Switch(this);
        direct.setText("Type directly into the active field");
        direct.setTextColor(INK);
        direct.setTextSize(16);
        direct.setMinHeight(dp(48));
        direct.setSwitchPadding(dp(12));
        direct.setChecked(preferences.getBoolean(KeyboardPreferences.DIRECT, false));
        typing.addView(direct, new LinearLayout.LayoutParams(-1, -2));
        TextView mode = label(typing, modeDescription(direct.isChecked()), 14);
        direct.setOnCheckedChangeListener((view, enabled) -> {
            preferences.edit().putBoolean(KeyboardPreferences.DIRECT, enabled).apply();
            mode.setText(modeDescription(enabled));
        });

        LinearLayout appearance = card(page);
        heading(appearance, "Appearance", 20);
        ResizablePreview preview = new ResizablePreview(this, false);
        choice(appearance, "Theme", KeyboardPreferences.THEME, THEMES, 0, () -> paintPreview(preview));
        label(appearance, "Drag ↘ sideways for width or up and down for height.", 14);
        appearance.addView(preview, new LinearLayout.LayoutParams(-1, -2));
        paintPreview(preview);
        button(appearance, "Reset preview size", preview::resetSize);

        LinearLayout setup = card(page);
        heading(setup, "Offline setup", 20);
        microphone = button(setup, "Allow microphone", () -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7));
        button(setup, "Enable keyboard", () -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        button(setup, "Choose keyboard", () -> getSystemService(InputMethodManager.class).showInputMethodPicker());
        button(page, "Myanmar ASR · Notices", this::showNotices);
        button(page, "Privacy policy", this::showPrivacy);
    }

    private void showPrivacy() {
        android.webkit.WebView view = new android.webkit.WebView(this);
        view.loadUrl("file:///android_asset/privacy.html");
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
            .setTitle("Privacy policy").setView(view).setPositiveButton("Close", null).create();
        dialog.setOnDismissListener(ignored -> view.destroy());
        dialog.show();
    }

    private String modeDescription(boolean direct) {
        return direct ? "Each recognized phrase goes into your draft as you speak. Send it from your messaging app."
            : "Review the transcript in the panel, then tap Insert text.";
    }

    private void paintPreview(ResizablePreview preview) {
        boolean light = KeyboardPreferences.isLight(this);
        preview.colors(light ? 0xfff5f8fc : 0xff202b3d, light ? 0xffd2dce5 : 0xff34445c,
            light ? 0xffe6edf3 : 0xff111827, light ? MUTED : 0xffbdcada);
        preview.showText("မြန်မာစကားကို စာသားပြောင်းပါ။", light ? INK : 0xfff2f6ff, false);
    }

    private void choice(LinearLayout parent, String title, String key, String[] options, int fallback, Runnable update) {
        SharedPreferences preferences = KeyboardPreferences.get(this);
        Button row = button(parent, title + "  ·  " + options[preferences.getInt(key, fallback)], () -> { });
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setOnClickListener(view -> new android.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(options, preferences.getInt(key, fallback), (dialog, selected) -> {
                preferences.edit().putInt(key, selected).apply();
                row.setText(title + "  ·  " + options[selected]);
                update.run();
                dialog.dismiss();
            })
            .setNegativeButton("Cancel", null)
            .show());
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(0xffffffff);
        surface.setCornerRadius(dp(22));
        surface.setStroke(dp(1), 0xffdce5ee);
        card.setBackground(surface);
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(-1, -2);
        bounds.topMargin = dp(12);
        parent.addView(card, bounds);
        return card;
    }

    @Override protected void onResume() {
        super.onResume();
        updateMicrophoneButton();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == 7) updateMicrophoneButton();
    }

    private void updateMicrophoneButton() {
        boolean granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        microphone.setText(granted ? "Microphone enabled" : "Allow microphone");
        microphone.setEnabled(!granted);
    }

    private void showNotices() {
        try {
            StringBuilder text = new StringBuilder("Myanmar ASR\n\n");
            for (String name : getAssets().list("legal")) {
                try (InputStream in = getAssets().open("legal/" + name)) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int count;
                    while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
                    text.append(name).append("\n").append(bytes.toString("UTF-8")).append("\n\n");
                }
            }
            new android.app.AlertDialog.Builder(this).setTitle("Engine notices").setMessage(text).setPositiveButton("Close", null).show();
        } catch (Exception failure) {
            Toast.makeText(this, "Could not open engine notices", Toast.LENGTH_SHORT).show();
        }
    }

    private TextView label(LinearLayout page, String text, int size) {
        TextView view = new TextView(this);
        view.setTextSize(size);
        view.setText(text);
        view.setTextColor(MUTED);
        view.setPadding(0, dp(8), 0, dp(8));
        page.addView(view);
        return view;
    }

    private void heading(LinearLayout page, String text, int size) {
        TextView view = label(page, text, size);
        view.setTextColor(INK);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    private Button button(LinearLayout page, String text, Runnable action) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setTextColor(INK);
        view.setBackgroundTintList(ColorStateList.valueOf(BACKGROUND));
        view.setMinHeight(dp(48));
        view.setText(text);
        view.setOnClickListener(v -> action.run());
        page.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
