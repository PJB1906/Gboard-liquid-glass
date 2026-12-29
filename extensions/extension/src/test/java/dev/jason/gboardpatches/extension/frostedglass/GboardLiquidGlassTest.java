package dev.jason.gboardpatches.extension.frostedglass;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import com.google.android.libraries.inputmethod.inputview.InputView;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsTestHost;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class GboardLiquidGlassTest {
    private static final GboardLiquidGlass.Config LOOK =
            new GboardLiquidGlass.Config(100, 20, 100, true, 0, 12);

    // ---- "Follow theme" over an opaque theme ----

    @Test public void anOpaqueSolidThemeGetsTheAutomaticOpacity() throws Exception {
        try (Fixture f = new Fixture()) {
            assertEquals(153, f.resolve(-1, 153));
            f.apply(153);
            assertEquals("Its own faded alpha is not mistaken for a translucent theme",
                    153, f.resolve(-1, 153));
        }
    }

    @Test public void translucentAndImageThemesKeepTheirOwnAlpha() throws Exception {
        try (Fixture f = new Fixture()) {
            f.bodyTheme.setColor(0x80000000);
            assertEquals(-1, f.resolve(-1, 153));
            f.body.setBackground(new BitmapDrawable(f.context().getResources(),
                    Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)));
            assertEquals(-1, f.resolve(-1, 153));
        }
    }

    @Test public void customOpacityWinsAndUnsupportedBlurStaysOpaque() throws Exception {
        try (Fixture f = new Fixture()) {
            assertEquals(20, f.resolve(20, 153));
            assertEquals(-1, f.resolve(-1, -1));
        }
    }

    // ---- The system-drawn navigation strip ----

    @Test public void theWindowStripGetsItsOwnBlurAndLosesItOnDisable() throws Exception {
        try (Fixture f = new Fixture()) {
            View bar = f.addNavigationBarView();
            f.apply(77);
            LayerDrawable strip = f.stripSurface();
            assertNotNull(strip);
            assertTrue(strip.getDrawable(0).getClass().getName().endsWith("BackgroundBlurDrawable"));
            assertEquals(bar.getHeight(), strip.getBounds().height());
            f.apply(77);
            assertSame("A stable frame keeps its region", strip, f.stripSurface());
            f.disable();
            assertNull(f.stripSurface());
        }
    }

    @Test public void theStripBlurFollowsTheNavigationSetting() throws Exception {
        try (Fixture f = new Fixture()) {
            f.addNavigationBarView();
            f.set("navigationEnabled", false);
            f.apply(77);
            assertNull(f.stripSurface());
        }
    }

    // ---- Liquid Glass ----

    @Test public void theFrostedStyleAddsNoOverlay() throws Exception {
        try (Fixture f = new Fixture()) {
            f.apply(77);
            f.liquid(null);
            assertTrue(((GboardLiquidGlass) f.get("liquidGlass")).isEmpty());
        }
    }

    @Test public void liquidGlassLightsTheKeyEdgeAndClearRestoresIt() throws Exception {
        try (Fixture f = new Fixture()) {
            f.apply(77);
            int stock = f.keyPixel(50, 0);
            f.liquid(LOOK);
            assertTrue(Color.red(f.keyPixel(50, 0)) > Color.red(stock) + 20);
            assertSame("The keycap itself is not replaced", f.keyTheme, f.key.getBackground());
            f.liquid(null);
            assertEquals(stock, f.keyPixel(50, 0));
        }
    }

    @Test public void aFillWithATransparentColorGetsNoRim() throws Exception {
        try (Fixture f = new Fixture()) {
            f.keyTheme.setColor(Color.TRANSPARENT);
            f.apply(77);
            int stock = f.keyPixel(50, 0);
            f.liquid(LOOK);
            assertEquals(stock, f.keyPixel(50, 0));
        }
    }

    @Test public void aSquareWrapperYieldsToTheRoundedKeycapInTheSamePlace() throws Exception {
        try (Fixture f = new Fixture()) {
            f.body.removeView(f.key);
            f.keyTheme.setCornerRadius(30);
            FrameLayout wrapper = new FrameLayout(f.context());
            wrapper.setTag(".space_bar");
            GradientDrawable square = new GradientDrawable();
            square.setColor(Color.DKGRAY);
            wrapper.setBackground(square);
            wrapper.addView(f.key);
            f.body.addView(wrapper);
            f.layout();
            wrapper.layout(10, 10, 110, 110);
            f.key.layout(0, 0, 100, 100);
            f.set("structureDirty", true);
            f.apply(77);
            int corner = f.pixel(wrapper, 0, 0);
            int edge = f.pixel(wrapper, 50, 0);
            f.liquid(LOOK);
            assertEquals("No square corner behind the round key", corner, f.pixel(wrapper, 0, 0));
            assertTrue(Color.red(f.pixel(wrapper, 50, 0)) > Color.red(edge) + 20);
        }
    }

    @Test public void aPressedKeySwellsAndSpringsBackToItsOwnSize() throws Exception {
        try (Fixture f = new Fixture()) {
            f.idle(100);
            int width = f.key.getWidth();
            f.apply(77);
            f.liquid(LOOK);
            f.key.setPressed(true);
            f.liquid(LOOK);
            f.idle(200);
            float grown = .12f * Math.min(width, f.key.getHeight());
            assertEquals("A wide key grows by the same pixels", 1f + grown / width,
                    f.key.getScaleX(), .001f);
            assertEquals(1f + grown / f.key.getHeight(), f.key.getScaleY(), .001f);
            assertEquals("Layout is untouched", width, f.key.getWidth());
            f.key.setPressed(false);
            f.idle(1000);
            assertEquals("Released without another frame", 1f, f.key.getScaleX(), 0f);
            assertEquals(1f, f.key.getScaleY(), 0f);
        }
    }

    @Test public void aKeycapClearedWhilePressedStillSwells() throws Exception {
        try (Fixture f = new Fixture()) {
            f.idle(100);
            f.apply(77);
            f.liquid(LOOK);
            f.key.setPressed(true);
            f.keyTheme.setAlpha(0);
            f.liquid(LOOK);
            f.idle(200);
            assertTrue(f.key.getScaleX() > 1f);
            f.key.setPressed(false);
            f.keyTheme.setAlpha(255);
            f.idle(1000);
            assertEquals(1f, f.key.getScaleX(), 0f);
        }
    }

    @Test public void thePopupZoomsInOnceAndEndsAtItsOwnSize() throws Exception {
        try (Fixture f = new Fixture()) {
            f.idle(100);
            View popup = f.addPopup(100, 100);
            f.apply(77);
            f.liquid(LOOK);
            assertEquals(.5f, popup.getScaleX(), .001f);
            f.idle(500);
            assertEquals(1f, popup.getScaleX(), 0f);
            f.liquid(LOOK);
            assertEquals("A stable popup is not animated again", 1f, popup.getScaleX(), 0f);
        }
    }

    @Test public void thePopupIsBlurredGlassAndGetsItsOwnBackgroundBack() throws Exception {
        try (Fixture f = new Fixture()) {
            f.idle(100);
            View popup = f.addPopup(100, 100);
            android.graphics.drawable.Drawable stock = popup.getBackground();
            popup.setPadding(1, 2, 3, 4);
            f.apply(77);
            f.set("autoOpacity", 115);
            f.liquid(LOOK);
            LayerDrawable glass = (LayerDrawable) popup.getBackground();
            assertTrue(glass.getDrawable(0).getClass().getName().endsWith("BackgroundBlurDrawable"));
            assertEquals(110, stock.getAlpha());
            assertEquals(4, popup.getPaddingBottom());
            f.liquid(LOOK);
            assertSame("A stable popup keeps its region", glass, popup.getBackground());
            f.disable();
            assertSame(stock, popup.getBackground());
            assertEquals(255, stock.getAlpha());
            assertEquals(4, popup.getPaddingBottom());
        }
    }

    @Test public void thePopupStaysSolidWithoutLiveBlur() throws Exception {
        try (Fixture f = new Fixture()) {
            f.idle(100);
            View popup = f.addPopup(100, 100);
            android.graphics.drawable.Drawable stock = popup.getBackground();
            f.apply(77);
            f.liquid(LOOK);
            assertSame(stock, popup.getBackground());
            assertEquals(255, stock.getAlpha());
        }
    }

    @Test public void aRowOfLongPressChoicesNeverMoves() throws Exception {
        try (Fixture f = new Fixture()) {
            f.idle(100);
            View popup = f.addPopup(400, 100);
            f.apply(77);
            f.liquid(LOOK);
            assertEquals(1f, popup.getScaleX(), 0f);
        }
    }

    @Test public void disablingWhilePressedRestoresTheKeySize() throws Exception {
        try (Fixture f = new Fixture()) {
            f.apply(77);
            f.liquid(LOOK);
            f.key.setPressed(true);
            f.liquid(LOOK);
            f.idle(200);
            f.disable();
            assertEquals(1f, f.key.getScaleX(), 0f);
            f.idle(500);
            assertEquals(1f, f.key.getScaleX(), 0f);
        }
    }

    @Test public void disablingRemovesEveryLiquidOverlay() throws Exception {
        try (Fixture f = new Fixture()) {
            f.apply(77);
            f.liquid(LOOK);
            GboardLiquidGlass glass = (GboardLiquidGlass) f.get("liquidGlass");
            assertFalse(glass.isEmpty());
            f.disable();
            assertTrue(glass.isEmpty());
        }
    }

    @Test public void aTransparentIdleKeyGetsNoRim() throws Exception {
        try (Fixture f = new Fixture()) {
            f.keyTheme.setAlpha(0);
            f.apply(77);
            int stock = f.keyPixel(50, 0);
            f.liquid(LOOK);
            assertEquals(stock, f.keyPixel(50, 0));
        }
    }

    // ---- Settings ----

    @Test public void theStyleDefaultsToFrostedAndNumbersAreClamped() {
        Context context = RuntimeEnvironment.getApplication();
        SharedPreferences preferences = GboardPatchesSettings.preferences(context);
        assertNull(GboardFrostedGlassSettings.readLiquidGlass(preferences));
        GboardFrostedGlassSettings.writeStyle(context, GboardFrostedGlassSettings.STYLE_LIQUID);
        GboardFrostedGlassSettings.writeLiquidNumber(context,
                GboardFrostedGlassSettings.PREF_KEY_LIQUID_RIM, 900);
        GboardFrostedGlassSettings.writeLiquidTint(context, "blue");
        GboardLiquidGlass.Config config = GboardFrostedGlassSettings.readLiquidGlass(preferences);
        assertEquals(GboardFrostedGlassSettings.MAX_LIQUID_RIM, config.rimTenthsDp);
        assertEquals(GboardFrostedGlassSettings.DEFAULT_LIQUID_HIGHLIGHT, config.highlight);
        assertEquals(0x400a84ff, config.tint);
        GboardFrostedGlassSettings.writeLiquidTint(context, "unknown");
        assertEquals(0, GboardFrostedGlassSettings.readLiquidGlass(preferences).tint);
    }

    @Test public void theLiquidRowsAppearOnlyForThatStyle() {
        Context context = RuntimeEnvironment.getApplication();
        GboardFrostedGlassSettings.writeEnabled(context, true);
        assertEquals(0, sliders(context));
        GboardFrostedGlassSettings.writeStyle(context, GboardFrostedGlassSettings.STYLE_LIQUID);
        assertEquals(4, sliders(context));
        GboardFrostedGlassSettings.writeLiquidTint(context, "pink");
        assertEquals(5, sliders(context));
    }

    @Test public void noChangeOnThisPageRestartsGboard() {
        Context context = RuntimeEnvironment.getApplication();
        int[] restarts = {0};
        GboardPatchesSettingsTestHost host = new GboardPatchesSettingsTestHost(context) {
            @Override public void requestTargetRestart() { restarts[0]++; }
        };
        for (boolean value : new boolean[]{true, false}) {
            for (GboardPatchesSettingsContract.Row row : new GboardFrostedGlassSettingsFeature(null)
                    .buildScreen(host).getSections().get(0).getItems()) {
                if (row instanceof GboardPatchesSettingsContract.ToggleRow toggle) {
                    toggle.getToggleAction().accept(value);
                }
            }
        }
        assertEquals(0, restarts[0]);
    }

    private static int sliders(Context context) {
        List<GboardPatchesSettingsContract.Section> sections = new GboardFrostedGlassSettingsFeature(
                null).buildScreen(new GboardPatchesSettingsTestHost(context) { }).getSections();
        int count = 0;
        for (GboardPatchesSettingsContract.Row row : sections.get(0).getItems()) {
            if (row instanceof GboardPatchesSettingsContract.SliderRow) count++;
        }
        return count;
    }

    private static final class Fixture implements AutoCloseable {
        final ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class).setup().visible();
        final Window window = controller.get().getWindow();
        final InputView input = new InputView(controller.get());
        final FrameLayout root = new FrameLayout(controller.get());
        final FrameLayout body = new FrameLayout(controller.get());
        final View key = new View(controller.get());
        final GradientDrawable bodyTheme = new GradientDrawable();
        final GradientDrawable keyTheme = new GradientDrawable();
        final Class<?> stateClass;
        final Object state;
        View bar;

        Fixture() throws Exception {
            GradientDrawable theme = new GradientDrawable();
            theme.setColor(Color.BLACK);
            bodyTheme.setColor(Color.BLACK);
            keyTheme.setColor(Color.DKGRAY);
            root.setTag(".keyboard-base-area.keyboard-outline");
            root.setBackground(theme);
            body.setTag(".keyboard-body-area");
            body.setBackground(bodyTheme);
            key.setTag(".keytop");
            key.setBackground(keyTheme);
            body.addView(key);
            root.addView(body);
            input.addView(root, new FrameLayout.LayoutParams(1000, 700));
            controller.get().setContentView(input);
            layout();
            stateClass = Class.forName(GboardFrostedGlassRuntime.class.getName() + "$State");
            state = call("stateFor", new Class<?>[]{Window.class}, window);
            set("settingsLoaded", true);
        }

        void layout() {
            input.layout(0, 0, 1000, 1000);
            root.layout(0, 300, 1000, 1000);
            body.layout(0, 0, 1000, 700);
            key.layout(10, 10, 110, 110);
            if (bar != null) bar.layout(0, 1000, 1000, 1100);
        }

        Context context() { return controller.get(); }

        View addNavigationBarView() {
            ViewGroup decor = (ViewGroup) window.getDecorView();
            View stock = decor.findViewById(android.R.id.navigationBarBackground);
            if (stock != null) decor.removeView(stock);
            bar = new View(context());
            bar.setId(android.R.id.navigationBarBackground);
            decor.addView(bar);
            layout();
            return bar;
        }

        int resolve(int custom, int automatic) throws Exception {
            set("customOpacity", custom);
            set("autoOpacity", automatic);
            Field pass = stateClass.getDeclaredField("pass");
            pass.setAccessible(true);
            pass.setLong(state, pass.getLong(state) + 1);
            return (int) call("resolveOpacity", new Class<?>[]{View.class, View.class, stateClass},
                    window.getDecorView(), root, state);
        }

        void apply(int alpha) throws Exception {
            assertEquals(true, call("applyMiuiLocalBlur", new Class<?>[]{Window.class, View.class,
                    int.class, int.class, stateClass}, window, window.getDecorView(), 32, alpha,
                    state));
        }

        void liquid(GboardLiquidGlass.Config config) throws Exception {
            set("liquid", config);
            call("applyLiquidGlass", new Class<?>[]{View.class, GboardFrostedGlassShape.class,
                    stateClass}, root, get("localShape"), state);
            assertEquals(false, get("liquidFailed"));
        }

        View addPopup(int width, int height) throws Exception {
            View popup = new View(context());
            GradientDrawable background = new GradientDrawable();
            background.setColor(Color.WHITE);
            background.setCornerRadius(40);
            popup.setTag(".popup");
            popup.setBackground(background);
            root.addView(popup, new FrameLayout.LayoutParams(width, height));
            idle(100);
            popup.layout(0, 0, width, height);
            set("structureDirty", true);
            return popup;
        }

        void idle(long millis) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                    .idleFor(java.time.Duration.ofMillis(millis));
        }

        int keyPixel(int x, int y) {
            return pixel(key, x, y);
        }

        int pixel(View view, int x, int y) {
            Bitmap bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.BLACK);
            view.draw(new Canvas(bitmap));
            int color = bitmap.getPixel(x, y);
            bitmap.recycle();
            return color;
        }

        LayerDrawable stripSurface() throws Exception {
            Object strip = get("windowStrip");
            Field surface = strip.getClass().getDeclaredField("surface");
            surface.setAccessible(true);
            return (LayerDrawable) surface.get(strip);
        }

        Object get(String name) throws Exception {
            Field field = stateClass.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(state);
        }

        void set(String name, Object value) throws Exception {
            Field field = stateClass.getDeclaredField(name);
            field.setAccessible(true);
            field.set(state, value);
        }

        static Object call(String name, Class<?>[] types, Object... args) throws Exception {
            Method method = GboardFrostedGlassRuntime.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(null, args);
        }

        void disable() throws Exception {
            call("disable", new Class<?>[]{Window.class}, window);
        }

        @Override public void close() throws Exception {
            disable();
            controller.pause().stop().destroy();
        }
    }
}
