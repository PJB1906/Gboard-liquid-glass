package dev.jason.gboardpatches.extension.keypresshaptics;

import static org.junit.Assert.*;

import android.content.Context;
import android.os.UserManager;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsTestHost;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class GboardBackspaceHapticsRuntimeTest {
    private Context context;

    @Before public void prepare() {
        context = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(context.getSystemService(UserManager.class)).setUserUnlocked(true);
        context.getSharedPreferences(GboardPatchesSettings.PREF_FILE, 0).edit().clear().commit();
        GboardBackspaceHapticsRuntime.resetForTest();
    }

    @After public void reset() { GboardBackspaceHapticsRuntime.resetForTest(); }

    @Test public void offByDefaultAndAChangeAppliesWithoutARestart() {
        assertFalse(GboardBackspaceHapticsRuntime.isEnabled(context, 5_000));
        assertTrue(GboardPatchesSettings.writeBackspaceHapticsEnabled(context, true));
        assertFalse("Not read again for every repeat",
                GboardBackspaceHapticsRuntime.isEnabled(context, 5_050));
        assertTrue(GboardBackspaceHapticsRuntime.isEnabled(context, 6_000));
    }

    @Test public void onlyRepeatedDeletesVibrate() {
        assertTrue(GboardPatchesSettings.writeBackspaceHapticsEnabled(context, true));
        assertTrue(GboardBackspaceHapticsRuntime.isEnabled(context,
                android.os.SystemClock.uptimeMillis()));
        assertTrue(GboardBackspaceHapticsRuntime.shouldVibrate(67, 1));
        assertFalse("Gboard already vibrated for the touch",
                GboardBackspaceHapticsRuntime.shouldVibrate(67, 0));
        assertFalse(GboardBackspaceHapticsRuntime.shouldVibrate(62, 3));
    }

    @Test public void lockedStorageNeverVibrates() {
        assertTrue(GboardPatchesSettings.writeBackspaceHapticsEnabled(context, true));
        Shadows.shadowOf(context.getSystemService(UserManager.class)).setUserUnlocked(false);
        assertFalse(GboardBackspaceHapticsRuntime.isEnabled(context, 5_000));
    }

    @Test public void theSettingsPageOffersTheSwitchAndKeepsTheOtherOneFirst() {
        List<GboardPatchesSettingsContract.Row> rows = rows();
        assertEquals(2, rows.size());
        assertTrue(rows.get(0).isRestartRequired());
        GboardPatchesSettingsContract.ToggleRow backspace =
                (GboardPatchesSettingsContract.ToggleRow) rows.get(1);
        assertFalse(backspace.isRestartRequired());
        assertFalse(backspace.isChecked());
        backspace.getToggleAction().accept(true);
        assertTrue(((GboardPatchesSettingsContract.ToggleRow) rows().get(1)).isChecked());
        assertFalse(((GboardPatchesSettingsContract.ToggleRow) rows().get(0)).isChecked());
    }

    private List<GboardPatchesSettingsContract.Row> rows() {
        return new GboardKeypressHapticsSettingsFeature(null)
                .buildScreen(new GboardPatchesSettingsTestHost(context) { })
                .getSections().get(0).getItems();
    }
}
