package dev.jason.gboardpatches.extension.keypresshaptics;

import android.content.SharedPreferences;

public final class GboardKeypressHapticsSettings {
    // Retain the accepted experiment's setting across this extraction.
    public static final String PREF_KEY_ENABLED = "pref_modern_keypress_haptics_enabled";
    public static final String PREF_KEY_BACKSPACE_ENABLED = "pref_backspace_repeat_haptics_enabled";
    public static final boolean DEFAULT_ENABLED = false;

    private GboardKeypressHapticsSettings() {}

    public static boolean readEnabled(SharedPreferences preferences) {
        return read(preferences, PREF_KEY_ENABLED);
    }

    /** Vibrate on every repeated delete while Backspace is held. */
    public static boolean readBackspaceEnabled(SharedPreferences preferences) {
        return read(preferences, PREF_KEY_BACKSPACE_ENABLED);
    }

    private static boolean read(SharedPreferences preferences, String key) {
        if (preferences == null) return DEFAULT_ENABLED;
        Object value = preferences.getAll().get(key);
        // Accept preferences stored as either booleans or strings.
        return Boolean.TRUE.equals(value)
                || value instanceof String text && "true".equalsIgnoreCase(text);
    }
}
