package dev.jason.gboardpatches.extension.frostedglass;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.RequiresApi;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The Liquid Glass look, drawn over the live blur: lit rims, a sheen and a press glow.
 *
 * <p>An app cannot read the pixels behind its own window, so this never bends the backdrop; the
 * compositor only offers blur. Everything here lives in View overlays: no View, background,
 * padding or touch handling is changed, and {@link #clear} removes every trace.
 */
@RequiresApi(Build.VERSION_CODES.S)
final class GboardLiquidGlass {
    /** One immutable snapshot of the user's settings. */
    static final class Config {
        final int highlight;
        final int rimTenthsDp;
        final int depth;
        final boolean keys;
        /** ARGB painted over the blur and under the keyboard; 0 for none. */
        final int tint;
        /** How much a pressed key grows, in percent; 0 keeps its size. */
        final int zoom;

        Config(int highlight, int rimTenthsDp, int depth, boolean keys, int tint, int zoom) {
            this.highlight = highlight;
            this.rimTenthsDp = rimTenthsDp;
            this.depth = depth;
            this.keys = keys;
            this.tint = tint;
            this.zoom = zoom;
        }

        boolean sameLook(Config other) {
            return other != null && highlight == other.highlight && depth == other.depth
                    && rimTenthsDp == other.rimTenthsDp && zoom == other.zoom;
        }
    }

    /** Creates a live blur region of the given shape; null when the platform has none. */
    interface BlurSource {
        Drawable create(View view, GboardFrostedGlassShape shape) throws ReflectiveOperationException;
    }

    private static final float PANEL_FADE_DP = 28f;
    private static final float PANEL_GLOW_DP = 14f;

    private final Map<View, KeyGlass> keys = new WeakHashMap<>();
    private WeakReference<View> panelView = new WeakReference<>(null);
    private PanelGlass panel;

    /** {@code floating}: the whole outline is lit; a docked panel is lit from its top edge. */
    void updatePanel(View root, GboardFrostedGlassShape shape, boolean floating, Config config) {
        if (panelView.get() != root) clearPanel();
        if (panel != null && panel.matches(root, shape, floating, config)) return;
        clearPanel();
        PanelGlass next = new PanelGlass(shape, floating, config, density(root));
        next.setBounds(0, 0, root.getWidth(), root.getHeight());
        root.getOverlay().add(next);
        panel = next;
        panelView = new WeakReference<>(root);
    }

    /** {@code filled}: the keycap is visible now; a transparent idle key gets no rim. */
    void updateKey(View view, boolean filled, Config config) {
        Drawable background = view.getBackground();
        KeyGlass current = keys.get(view);
        int width = view.getWidth();
        int height = view.getHeight();
        if (!filled && current != null && background != null && current.inUse(view)
                && current.matches(background, width, height, config)) {
            // Gboard clears a pressed keycap while its popup shows; the glass is what swells.
            current.followPress(view);
            return;
        }
        if (!filled || background == null || width <= 0 || height <= 0) {
            if (current != null) removeKey(view, current);
            return;
        }
        if (current != null && current.matches(background, width, height, config)) {
            current.followPress(view);
            return;
        }
        if (current != null) removeKey(view, current);
        Rect bounds = background.getBounds();
        if (bounds.width() != width || bounds.height() != height) {
            // View does exactly this at its next draw; an inset keycap needs it to be measured.
            background.setBounds(0, 0, width, height);
        }
        GboardFrostedGlassShape shape = GboardFrostedGlassShape.resolve(view, background);
        if (shape != null && !claimPlace(view, shape)) shape = null;
        KeyGlass next = new KeyGlass(view, background, shape, config, density(view));
        next.setBounds(0, 0, width, height);
        // An unresolvable shape is remembered too, so it is not measured again on every frame.
        keys.put(view, next);
        if (next.shape != null) view.getOverlay().add(next);
    }

    /**
     * A key can be several stacked Views, e.g. the space bar's square wrapper and its rounded
     * keycap. Only one of them is lit: the rounded one, or else the first.
     */
    private boolean claimPlace(View view, GboardFrostedGlassShape shape) {
        int[] here = new int[2];
        int[] there = new int[2];
        view.getLocationInWindow(here);
        for (Map.Entry<View, KeyGlass> entry : keys.entrySet()) {
            View other = entry.getKey();
            KeyGlass glass = entry.getValue();
            if (other == null || glass.shape == null || glass.yielded
                    || other.getWidth() != view.getWidth()
                    || other.getHeight() != view.getHeight()) continue;
            other.getLocationInWindow(there);
            if (here[0] != there[0] || here[1] != there[1]) continue;
            if (shape.isSquare() || !glass.shape.isSquare()) return false;
            glass.yielded = true;
            glass.release();
            removeOverlay(other, glass);
        }
        return true;
    }

    /**
     * The bubble shown above a pressed key: its own blur, a glass edge, and a zoom out of the
     * key. Without {@code blur} it keeps its solid fill. True when a blur region was created.
     */
    boolean updatePopup(View view, Config config, BlurSource blur, int fillAlpha) {
        KeyGlass current = keys.get(view);
        Drawable background = view.getBackground();
        if (background instanceof PopupBackground ours) background = ours.original;
        int width = view.getWidth();
        int height = view.getHeight();
        if (background == null || width <= 0 || height <= 0) {
            if (current != null) removeKey(view, current);
            return false;
        }
        if (!view.isShown()) {
            // Gboard reuses the bubble: keep its glass, and zoom again the next time it shows.
            if (current != null) current.leavePlace();
            return false;
        }
        boolean blurred = false;
        if (current == null || !current.matches(background, width, height, config)
                || !current.ownsBackground(view)) {
            if (current != null) removeKey(view, current);
            GboardFrostedGlassShape shape = GboardFrostedGlassShape.resolve(view, background);
            current = new KeyGlass(view, background, shape, config, density(view));
            current.setBounds(0, 0, width, height);
            keys.put(view, current);
            if (shape != null) {
                view.getOverlay().add(current);
                if (blur != null) {
                    current.popup = PopupBackground.install(view, background, shape, blur,
                            config.tint, fillAlpha);
                    blurred = current.popup != null;
                }
            }
        }
        // A row of long-press choices is picked by position: never move it under the finger.
        if (width <= height * 1.4f) current.followPlace(view);
        return blurred;
    }

    void retainKeys(Set<View> live) {
        for (View view : new ArrayList<>(keys.keySet())) {
            if (!live.contains(view)) removeKey(view, keys.get(view));
        }
    }

    boolean isEmpty() {
        return panel == null && keys.isEmpty();
    }

    void clear() {
        clearPanel();
        for (View view : new ArrayList<>(keys.keySet())) removeKey(view, keys.get(view));
        keys.clear();
    }

    private void clearPanel() {
        View view = panelView.get();
        PanelGlass old = panel;
        panel = null;
        panelView = new WeakReference<>(null);
        if (view != null && old != null) removeOverlay(view, old);
    }

    private void removeKey(View view, KeyGlass glass) {
        keys.remove(view);
        if (glass != null) {
            glass.release();
            if (glass.popup != null) glass.popup.uninstall(view);
            glass.popup = null;
        }
        if (glass != null && glass.shape != null) removeOverlay(view, glass);
    }

    private static void removeOverlay(View view, Drawable drawable) {
        try {
            view.getOverlay().remove(drawable);
        } catch (Throwable ignored) {
            // One detached View must not strand the overlays of the others.
        }
    }

    private static float density(View view) {
        return view.getResources().getDisplayMetrics().density;
    }

    private static int white(float alpha) {
        return Color.argb(Math.max(0, Math.min(255, Math.round(alpha * 255f))), 255, 255, 255);
    }

    private static int black(float alpha) {
        return Color.argb(Math.max(0, Math.min(255, Math.round(alpha * 255f))), 0, 0, 0);
    }

    private static Path inset(GboardFrostedGlassShape shape, float by, float extraBottom) {
        RectF rect = new RectF(shape.bounds);
        rect.inset(by, by);
        rect.bottom += extraBottom;
        float[] radii = shape.pathRadii();
        for (int i = 0; i < radii.length; i++) radii[i] = Math.max(0f, radii[i] - by);
        Path path = new Path();
        path.addRoundRect(rect, radii, Path.Direction.CW);
        return path;
    }

    /** Blur, tint and a translucent copy of the state of the bubble's own background. */
    private static final class PopupBackground extends GboardFrostedGlassLayerDrawable {
        final Drawable original;
        private final Drawable blur;
        private final Drawable fill;
        private final int fillAlpha;
        private final Object windowToken;

        private PopupBackground(View view, Drawable original, Drawable blur, Drawable tint,
                Drawable fill, GboardFrostedGlassShape shape) {
            super(new Drawable[]{blur, tint, original}, blur);
            this.original = original;
            this.blur = blur;
            this.fill = fill;
            fillAlpha = fill.getAlpha();
            windowToken = view.getWindowToken();
            Rect b = shape.bounds;
            for (int layer = 0; layer < 2; layer++) {
                setLayerInset(layer, b.left, b.top, view.getWidth() - b.right,
                        view.getHeight() - b.bottom);
            }
        }

        static PopupBackground install(View view, Drawable original,
                GboardFrostedGlassShape shape, BlurSource source, int tintColor, int alpha) {
            Drawable fill = GboardFrostedGlassRuntime.opacityTarget(original);
            if (fill == null) return null;
            Drawable blur;
            try {
                blur = source.create(view, shape);
            } catch (ReflectiveOperationException unavailable) {
                return null;
            }
            if (blur == null) return null;
            GradientDrawable tint = new GradientDrawable();
            tint.setColor(tintColor);
            tint.setCornerRadii(shape.pathRadii());
            PopupBackground next = new PopupBackground(view, original, blur, tint, fill, shape);
            GboardFrostedGlassRuntime.setSurfaceAlpha(fill, Math.min(next.fillAlpha, alpha));
            // If the blur cannot draw, a see-through bubble would be unreadable over the keys.
            next.setBlurFailureListener(failure ->
                    GboardFrostedGlassRuntime.setSurfaceAlpha(fill, next.fillAlpha));
            setKeepingPadding(view, next);
            return next;
        }

        void uninstall(View view) {
            try {
                GboardFrostedGlassRuntime.setSurfaceAlpha(fill, fillAlpha);
                if (view.getBackground() == this) setKeepingPadding(view, original);
                blur.setVisible(false, false);
            } catch (Throwable ignored) {
                // One bubble must not strand the rest of the cleanup.
            }
        }

        private static void setKeepingPadding(View view, Drawable background) {
            int left = view.getPaddingLeft();
            int top = view.getPaddingTop();
            int right = view.getPaddingRight();
            int bottom = view.getPaddingBottom();
            view.setBackground(background);
            view.setPadding(left, top, right, bottom);
        }

        @Override public void getOutline(Outline outline) {
            // The bubble's shadow keeps the theme's shape.
            original.getOutline(outline);
        }
    }

    private abstract static class Glass extends Drawable {
        final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        Glass(Config config, float density) {
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(Math.max(1f, config.rimTenthsDp / 10f * density));
        }

        abstract void paint(Canvas canvas);

        @Override public final void draw(Canvas canvas) {
            int saved = canvas.save();
            try {
                paint(canvas);
            } catch (Throwable ignored) {
                // Runs during the View traversal, outside every lifecycle boundary.
            } finally {
                canvas.restoreToCount(saved);
            }
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class PanelGlass extends Glass {
        private final GboardFrostedGlassShape shape;
        private final boolean floating;
        private final Config config;
        private final Path outline;
        private final Path rimPath;

        PanelGlass(GboardFrostedGlassShape shape, boolean floating, Config config, float density) {
            super(config, density);
            this.shape = shape;
            this.floating = floating;
            this.config = config;
            float light = config.highlight / 100f;
            float half = rim.getStrokeWidth() / 2f;
            float top = shape.bounds.top;
            outline = shape.path(0, 0);
            // A docked panel continues into the navigation area: its lower edge is not an edge.
            rimPath = inset(shape, half, floating ? 0f : rim.getStrokeWidth() * 2f);
            rim.setShader(floating
                    ? new LinearGradient(shape.bounds.left, top, shape.bounds.right,
                            shape.bounds.bottom,
                            new int[]{white(.85f * light), white(.15f * light), white(.5f * light)},
                            null, Shader.TileMode.CLAMP)
                    : new LinearGradient(0, top, 0,
                            top + PANEL_FADE_DP * density + shape.topLeft,
                            white(.8f * light), white(0f), Shader.TileMode.CLAMP));
            fill.setShader(new LinearGradient(0, top, 0, top + PANEL_GLOW_DP * density,
                    white(.22f * config.depth / 100f), white(0f), Shader.TileMode.CLAMP));
        }

        boolean matches(View root, GboardFrostedGlassShape other, boolean isFloating, Config next) {
            return shape.sameGeometry(other) && floating == isFloating && config.sameLook(next)
                    && getBounds().width() == root.getWidth()
                    && getBounds().height() == root.getHeight();
        }

        @Override void paint(Canvas canvas) {
            canvas.drawPath(outline, fill);
            canvas.clipPath(outline);
            canvas.drawPath(rimPath, rim);
        }
    }

    private static final class KeyGlass extends Glass {
        final GboardFrostedGlassShape shape;
        /** Another View in the same place is lit instead. */
        boolean yielded;
        private final WeakReference<View> host;
        private final WeakReference<Drawable> background;
        private final Config config;
        private final Path outline;
        private final Path rimPath;
        private static final long PRESS_MS = 90L;
        private static final long RELEASE_MS = 380L;
        private static final long PRESS_POLL_MS = 48L;
        private static final long APPEAR_MS = 260L;
        /** The {@link Config#zoom} at which a popup starts from half its size. */
        private static final float FULL_POPUP_ZOOM = 12f;
        private int[] place;
        PopupBackground popup;
        private final float glow;
        private float press;
        private boolean pressed;
        private boolean releasePending;
        private boolean scaled;
        private ValueAnimator animator;
        private final Runnable pressPoll = this::pollPress;

        KeyGlass(View view, Drawable background, GboardFrostedGlassShape shape, Config config,
                float density) {
            super(config, density);
            host = new WeakReference<>(view);
            this.background = new WeakReference<>(background);
            this.shape = shape;
            this.config = config;
            float light = config.highlight / 100f;
            float depth = config.depth / 100f;
            glow = .45f * light;
            if (shape == null) {
                outline = rimPath = null;
                return;
            }
            Rect b = shape.bounds;
            outline = shape.path(0, 0);
            rimPath = inset(shape, rim.getStrokeWidth() / 2f, 0f);
            rim.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                    new int[]{white(.75f * light), white(.12f * light), white(.42f * light)},
                    null, Shader.TileMode.CLAMP));
            // Kept faint: the sheen is above the label, which must stay readable.
            fill.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                    new int[]{white(.20f * depth), white(0f), black(.12f * depth)},
                    new float[]{0f, .5f, 1f}, Shader.TileMode.CLAMP));
        }

        boolean matches(Drawable drawable, int width, int height, Config next) {
            return background.get() == drawable && getBounds().width() == width
                    && getBounds().height() == height && config.sameLook(next);
        }

        @Override void paint(Canvas canvas) {
            if (shape == null) return;
            canvas.drawPath(outline, fill);
            if (press > 0f) {
                canvas.save();
                canvas.clipPath(outline);
                canvas.drawColor(white(glow * Math.min(1f, press)));
                canvas.restore();
            }
            canvas.drawPath(rimPath, rim);
        }

        boolean inUse(View view) {
            return shape != null && !yielded
                    && (view.isPressed() || pressed || animator != null && animator.isRunning());
        }

        /** False once the theme replaced the bubble's background or it moved to a new Window. */
        boolean ownsBackground(View view) {
            return popup == null || view.getBackground() == popup
                    && (view.getWindowToken() == null
                    || view.getWindowToken() == popup.windowToken);
        }

        void leavePlace() {
            if (place == null) return;
            release();
            place = null;
        }

        /** Zooms the popup in when it appears or moves to another key. */
        void followPlace(View view) {
            int[] next = {0, 0};
            // The parent's place: the zoom itself moves this View's own corner.
            View anchor = view.getParent() instanceof View parent ? parent : view;
            anchor.getLocationInWindow(next);
            if (place != null && place[0] == next[0] && place[1] == next[1]) return;
            place = next;
            if (config.zoom <= 0 || !scaled && (view.getScaleX() != 1f || view.getScaleY() != 1f)) {
                return;
            }
            if (animator != null) animator.cancel();
            float from = 1f - .5f * Math.min(1f, config.zoom / FULL_POPUP_ZOOM);
            ValueAnimator appear = ValueAnimator.ofFloat(from, 1f);
            appear.setDuration(APPEAR_MS);
            appear.setInterpolator(new OvershootInterpolator(2f));
            appear.addUpdateListener(animation -> {
                if (animator == appear) setScale(host.get(), (float) animation.getAnimatedValue(),
                        (float) animation.getAnimatedValue());
            });
            animator = appear;
            setScale(view, from, from);
            appear.start();
        }

        private void setScale(View view, float x, float y) {
            if (view == null) return;
            view.setScaleX(x);
            view.setScaleY(y);
            scaled = x != 1f || y != 1f;
        }

        /** Called before each draw; pressing a key always draws, releasing it may not. */
        void followPress(View view) {
            boolean now = view.isPressed();
            if (shape == null || yielded || now == pressed) return;
            pressed = now;
            view.removeCallbacks(pressPoll);
            if (now) {
                releasePending = false;
                animateTo(1f, PRESS_MS);
                view.postDelayed(pressPoll, PRESS_POLL_MS);
            } else if (animator != null && animator.isRunning()) {
                // A quick tap still swells fully before it springs back.
                releasePending = true;
            } else {
                animateTo(0f, RELEASE_MS);
            }
        }

        private void pollPress() {
            View view = host.get();
            if (view == null || !pressed) return;
            if (view.isPressed()) view.postDelayed(pressPoll, PRESS_POLL_MS);
            else followPress(view);
        }

        private void animateTo(float target, long duration) {
            if (animator != null) animator.cancel();
            ValueAnimator next = ValueAnimator.ofFloat(press, target);
            next.setDuration(duration);
            next.setInterpolator(target > 0f
                    ? new DecelerateInterpolator() : new OvershootInterpolator(2.5f));
            next.addUpdateListener(animation -> {
                if (animator != next) return;
                setPress((float) animation.getAnimatedValue());
                if (animation.getAnimatedFraction() >= 1f && releasePending) {
                    releasePending = false;
                    View view = host.get();
                    if (view != null) view.post(() -> {
                        if (animator == next && !pressed) animateTo(0f, RELEASE_MS);
                    });
                }
            });
            animator = next;
            next.start();
        }

        private void setPress(float value) {
            press = value;
            View view = host.get();
            if (view == null) return;
            // Only the drawn size changes: layout and the touch area stay where they are.
            if (config.zoom > 0 && (scaled || view.getScaleX() == 1f && view.getScaleY() == 1f)) {
                // A wide key grows by as many pixels as a letter key, not by its own width.
                float grow = config.zoom / 100f * value
                        * Math.min(view.getWidth(), view.getHeight());
                setScale(view, 1f + grow / Math.max(1, view.getWidth()),
                        1f + grow / Math.max(1, view.getHeight()));
            }
            invalidateSelf();
        }

        /** Ends any press at once and gives the View its own size back. */
        void release() {
            ValueAnimator running = animator;
            animator = null;
            if (running != null) running.cancel();
            releasePending = pressed = false;
            press = 0f;
            View view = host.get();
            if (view == null) return;
            view.removeCallbacks(pressPoll);
            if (scaled) {
                scaled = false;
                view.setScaleX(1f);
                view.setScaleY(1f);
            }
        }
    }
}
