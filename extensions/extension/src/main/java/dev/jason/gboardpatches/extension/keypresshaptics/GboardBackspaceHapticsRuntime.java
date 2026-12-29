package dev.jason.gboardpatches.extension.keypresshaptics;

import android.content.Context;
import android.os.SystemClock;
import dev.jason.gboardpatches.extension.flagsettings.GboardFlagRuntimeContext;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;

/**
 * Decides whether one repeated delete of a held Backspace vibrates. Gboard vibrates when a key is
 * touched, but not when holding it repeats it; the patch then plays Gboard's own key vibration,
 * so the user's vibration switch and strength still apply. Runs on the keyboard's UI thread.
 */
public final class GboardBackspaceHapticsRuntime {
    private static final int DELETE = 67;
    /** A held key repeats many times a second: do not read the setting for each one. */
    static final long REFRESH_MS = 1_000L;

    private static boolean enabled;
    private static boolean loaded;
    private static long loadedAt;

    private GboardBackspaceHapticsRuntime() {}

    /** {@code repeatCount} is 0 for the first press, which Gboard has already vibrated for. */
    public static boolean shouldVibrate(int keyCode, int repeatCount) {
        if (keyCode != DELETE || repeatCount <= 0) return false;
        try {
            return isEnabled(GboardFlagRuntimeContext.resolveContext(), SystemClock.uptimeMillis());
        } catch (Throwable unavailable) {
            return false;
        }
    }

    static boolean isEnabled(Context context, long now) {
        if (!loaded || now - loadedAt >= REFRESH_MS) {
            enabled = Boolean.TRUE.equals(GboardPatchesSettings.readRuntimeSetting(context,
                    GboardKeypressHapticsSettings::readBackspaceEnabled, (Boolean) null));
            loaded = true;
            loadedAt = now;
        }
        return enabled;
    }

    static void resetForTest() {
        loaded = enabled = false;
    }
}
