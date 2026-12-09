package org.localvoice.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

final class KeyboardPreferences {
    static final String DIRECT = "direct_typing";
    static final String THEME = "theme";
    static final String PREVIEW = "preview_height";
    static final String PREVIEW_WIDTH = "preview_width_percent";
    static final String PREVIEW_HEIGHT_DP = "preview_height_dp";

    static SharedPreferences get(Context context) {
        return context.getSharedPreferences("voice_panel", Context.MODE_PRIVATE);
    }


    static boolean isLight(Context context) {
        int theme = get(context).getInt(THEME, 0);
        int system = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return theme == 1 || (theme == 2 && system != Configuration.UI_MODE_NIGHT_YES);
    }

    static int savedPreviewHeight(SharedPreferences preferences) {
        int size = preferences.getInt(PREVIEW, 1);
        int legacy = size == 0 ? 88 : size == 2 ? 192 : 136;
        return preferences.getInt(PREVIEW_HEIGHT_DP, legacy);
    }

    private KeyboardPreferences() { }
}
