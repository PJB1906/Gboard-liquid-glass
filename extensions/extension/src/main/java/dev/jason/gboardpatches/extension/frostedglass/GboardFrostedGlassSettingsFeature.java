package dev.jason.gboardpatches.extension.frostedglass;

import android.os.Build;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.Collections;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.frostedglass.GboardFrostedGlassSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesFeatureAvailability;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

/**
 * Settings entry for the Android 12+ live Window blur PoC. No change here needs a restart: the
 * runtime reads every setting again each time the keyboard is shown.
 */
public final class GboardFrostedGlassSettingsFeature
        implements GboardPatchesSettingsContract.Feature {
    private static final String TAG = "GboardPatches";
    private static final String FAQ_NOT_WORKING_URL =
            "https://github.com/jasonwu1994/Gboard-patches/issues/68";
    private static final String FAQ_FLICKERING_URL =
            "https://github.com/jasonwu1994/Gboard-patches/issues/58";
    private final String entryTitle;
    private final String entrySummary;
    private final String headerBadge;
    private final String errorTitle;
    private final String errorSummary;
    private final String sectionTitle;
    private final String enabledTitle;
    private final String enabledSummary;
    private final String transparencyHelpTitle;
    private final String transparencyHelpSummary;
    private final String radiusTitle;
    private final String radiusSummary;
    private final String radiusHint;
    private final String transparencyTitle;
    private final String transparencySummary;
    private final String transparencyTheme;
    private final String transparencyCustom;
    private final String opacityTitle;
    private final String opacitySummary;
    private final String opacityHint;
    private final String keyTransparencyTitle;
    private final String keyTransparencySummary;
    private final String keyOpacityTitle;
    private final String keyOpacitySummary;
    private final String seamlessTitle;
    private final String seamlessSummary;
    private final String faqSection;
    private final String faqNotWorkingTitle;
    private final String faqFlickeringTitle;

    public GboardFrostedGlassSettingsFeature(Context context) {
        entryTitle = text(context, R.string.gboard_patches_frosted_glass_title);
        entrySummary = text(context, R.string.gboard_patches_frosted_glass_summary);
        headerBadge = text(context, R.string.gboard_patches_header_badge);
        errorTitle = text(context, R.string.gboard_patches_frosted_glass_error_title);
        errorSummary = text(context, R.string.gboard_patches_frosted_glass_error_summary);
        sectionTitle = text(context, R.string.gboard_patches_frosted_glass_section);
        enabledTitle = text(context, R.string.gboard_patches_frosted_glass_enabled_title);
        enabledSummary = text(context, R.string.gboard_patches_frosted_glass_enabled_summary);
        transparencyHelpTitle = text(context, R.string.gboard_patches_frosted_glass_transparency_help_title);
        transparencyHelpSummary = text(context, R.string.gboard_patches_frosted_glass_transparency_help_summary);
        radiusTitle = text(context, R.string.gboard_patches_frosted_glass_radius_title);
        radiusSummary = text(context, R.string.gboard_patches_frosted_glass_radius_summary);
        radiusHint = text(context, R.string.gboard_patches_frosted_glass_radius_hint);
        transparencyTitle = text(context, R.string.gboard_patches_frosted_glass_transparency_title);
        transparencySummary = text(context, R.string.gboard_patches_frosted_glass_transparency_summary);
        transparencyTheme = text(context, R.string.gboard_patches_frosted_glass_transparency_theme);
        transparencyCustom = text(context, R.string.gboard_patches_frosted_glass_transparency_custom);
        opacityTitle = text(context, R.string.gboard_patches_frosted_glass_opacity_title);
        opacitySummary = text(context, R.string.gboard_patches_frosted_glass_opacity_summary);
        opacityHint = text(context, R.string.gboard_patches_frosted_glass_opacity_hint);
        keyTransparencyTitle = text(context, R.string.gboard_patches_frosted_glass_key_transparency_title);
        keyTransparencySummary = text(context, R.string.gboard_patches_frosted_glass_key_transparency_summary);
        keyOpacityTitle = text(context, R.string.gboard_patches_frosted_glass_key_opacity_title);
        keyOpacitySummary = text(context, R.string.gboard_patches_frosted_glass_key_opacity_summary);
        seamlessTitle = text(context, R.string.gboard_patches_frosted_glass_seamless_nav_bar_title);
        seamlessSummary = text(context, R.string.gboard_patches_frosted_glass_seamless_nav_bar_summary);
        faqSection = text(context, R.string.gboard_patches_frosted_glass_faq_section);
        faqNotWorkingTitle = text(context, R.string.gboard_patches_frosted_glass_faq_not_working_title);
        faqFlickeringTitle = text(context, R.string.gboard_patches_frosted_glass_faq_flickering_title);
    }

    private static String text(Context context, int resourceId) {
        return GboardSettingsText.get(context, resourceId);
    }

    @Override
    public String getEntryTitle() {
        return entryTitle;
    }

    @Override
    public String getEntrySummary() {
        return entrySummary;
    }

    @Override
    public boolean isAvailable(Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && GboardPatchesFeatureAvailability.hasFeature(
                context, GboardPatchesFeatureAvailability.FEATURE_FROSTED_GLASS);
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        try {
            if (host == null || host.getContext() == null) {
                return errorScreen();
            }
            Context context = host.getContext();
            SharedPreferences preferences = GboardPatchesSettings.preferences(context);
            GboardFrostedGlassSettings.ensureDefaults(preferences);
            boolean enabled = GboardFrostedGlassSettings.readEnabled(preferences);
            int strength = GboardFrostedGlassSettings.readBlurStrength(preferences);
            String transparencyMode = GboardFrostedGlassSettings.readTransparencyMode(preferences);
            int opacity = GboardFrostedGlassSettings.readCustomOpacity(preferences);
            java.util.List<GboardPatchesSettingsContract.Row> rows =
                    new java.util.ArrayList<>();
            rows.add(new GboardPatchesSettingsContract.ToggleRow(
                    enabledTitle, enabledSummary, true, enabled, value -> {
                        if (!GboardFrostedGlassSettings.writeEnabled(context, value)) {
                            Log.w(TAG, "Failed to persist frosted glass state");
                        }
                        GboardPatchesSettingsContract.refresh(host);
                    }));
            addStyleRows(rows, host, context, enabled, preferences);
            rows.add(new GboardPatchesSettingsContract.InfoRow(
                    transparencyHelpTitle, transparencyHelpSummary, true));
            rows.add(new GboardPatchesSettingsContract.SelectorRow(
                    radiusTitle, radiusSummary, Integer.toString(strength), enabled,
                    () -> GboardPatchesSettingsContract.showPositiveIntegerDialog(host,
                            radiusTitle, radiusHint, strength, value -> {
                                if (!GboardFrostedGlassSettings.writeBlurStrength(context, value)) {
                                    Log.w(TAG, "Failed to persist frosted glass radius");
                                }
                                GboardPatchesSettingsContract.refresh(host);
                            })));
            addTransparencyRows(rows, host, context, enabled, false, transparencyMode, opacity);
            addTransparencyRows(rows, host, context, enabled, true,
                    GboardFrostedGlassSettings.readKeyTransparencyMode(preferences),
                    GboardFrostedGlassSettings.readKeyCustomOpacity(preferences));
            rows.add(new GboardPatchesSettingsContract.ToggleRow(
                    seamlessTitle, seamlessSummary, enabled,
                    GboardFrostedGlassSettings.readSeamlessNavBarEnabled(preferences), value -> {
                        if (!GboardFrostedGlassSettings.writeSeamlessNavBarEnabled(context, value)) {
                            Log.w(TAG, "Failed to persist seamless navigation bar state");
                        }
                        GboardPatchesSettingsContract.refresh(host);
                    }));
            return new GboardPatchesSettingsContract.Screen(
                    entryTitle,
                    headerBadge,
                    entryTitle,
                    "",
                    Collections.emptyList(),
                    java.util.Arrays.asList(
                            new GboardPatchesSettingsContract.Section(sectionTitle, rows),
                            faqSection(host)),
                    GboardPatchesSettingsContract.RefreshPolicy.none(),
                    GboardPatchesSettingsContract.PanelStyle.FLAT);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to render frosted glass settings", throwable);
            return errorScreen();
        }
    }

    private void addStyleRows(java.util.List<GboardPatchesSettingsContract.Row> rows,
            GboardPatchesSettingsContract.FeatureHost host, Context context, boolean enabled,
            SharedPreferences preferences) {
        String style = GboardFrostedGlassSettings.readStyle(preferences);
        boolean liquid = GboardFrostedGlassSettings.STYLE_LIQUID.equals(style);
        String styleTitle = text(context, R.string.gboard_patches_frosted_glass_style_title);
        String frostedLabel = text(context, R.string.gboard_patches_frosted_glass_style_frosted);
        String liquidLabel = text(context, R.string.gboard_patches_frosted_glass_style_liquid);
        rows.add(new GboardPatchesSettingsContract.SelectorRow(styleTitle,
                text(context, R.string.gboard_patches_frosted_glass_style_summary),
                liquid ? liquidLabel : frostedLabel, enabled,
                () -> GboardPatchesSettingsContract.showChoiceDialog(host, styleTitle,
                        new String[]{frostedLabel, liquidLabel},
                        new String[]{GboardFrostedGlassSettings.STYLE_FROSTED,
                                GboardFrostedGlassSettings.STYLE_LIQUID},
                        style, "", () -> { }, value -> {
                            GboardFrostedGlassSettings.writeStyle(context, value);
                            GboardPatchesSettingsContract.refresh(host);
                        })));
        if (!liquid) return;
        rows.add(liquidSlider(context, enabled, preferences,
                R.string.gboard_patches_liquid_glass_highlight_title,
                R.string.gboard_patches_liquid_glass_highlight_summary,
                GboardFrostedGlassSettings.PREF_KEY_LIQUID_HIGHLIGHT, 0, 100, 5,
                value -> value + "%"));
        rows.add(liquidSlider(context, enabled, preferences,
                R.string.gboard_patches_liquid_glass_rim_title,
                R.string.gboard_patches_liquid_glass_rim_summary,
                GboardFrostedGlassSettings.PREF_KEY_LIQUID_RIM,
                GboardFrostedGlassSettings.MIN_LIQUID_RIM,
                GboardFrostedGlassSettings.MAX_LIQUID_RIM, 1,
                value -> value / 10 + "." + value % 10 + " dp"));
        rows.add(liquidSlider(context, enabled, preferences,
                R.string.gboard_patches_liquid_glass_depth_title,
                R.string.gboard_patches_liquid_glass_depth_summary,
                GboardFrostedGlassSettings.PREF_KEY_LIQUID_DEPTH, 0, 100, 5,
                value -> value + "%"));
        rows.add(new GboardPatchesSettingsContract.ToggleRow(
                text(context, R.string.gboard_patches_liquid_glass_keys_title),
                text(context, R.string.gboard_patches_liquid_glass_keys_summary), enabled,
                GboardFrostedGlassSettings.readLiquidKeys(preferences), value -> {
                    GboardFrostedGlassSettings.writeLiquidKeys(context, value);
                    GboardPatchesSettingsContract.refresh(host);
                }));
        if (GboardFrostedGlassSettings.readLiquidKeys(preferences)) {
            rows.add(liquidSlider(context, enabled, preferences,
                    R.string.gboard_patches_liquid_glass_zoom_title,
                    R.string.gboard_patches_liquid_glass_zoom_summary,
                    GboardFrostedGlassSettings.PREF_KEY_LIQUID_ZOOM, 0,
                    GboardFrostedGlassSettings.MAX_LIQUID_ZOOM, 1, value -> value + "%"));
        }
        String tint = GboardFrostedGlassSettings.readLiquidTint(preferences);
        String[] tints = GboardFrostedGlassSettings.liquidTints();
        String[] labels = {
                text(context, R.string.gboard_patches_liquid_glass_tint_none),
                text(context, R.string.gboard_patches_liquid_glass_tint_white),
                text(context, R.string.gboard_patches_liquid_glass_tint_black),
                text(context, R.string.gboard_patches_liquid_glass_tint_blue),
                text(context, R.string.gboard_patches_liquid_glass_tint_purple),
                text(context, R.string.gboard_patches_liquid_glass_tint_pink),
                text(context, R.string.gboard_patches_liquid_glass_tint_green),
                text(context, R.string.gboard_patches_liquid_glass_tint_orange)};
        String tintTitle = text(context, R.string.gboard_patches_liquid_glass_tint_title);
        rows.add(new GboardPatchesSettingsContract.SelectorRow(tintTitle,
                text(context, R.string.gboard_patches_liquid_glass_tint_summary),
                labels[java.util.Arrays.asList(tints).indexOf(tint)], enabled,
                () -> GboardPatchesSettingsContract.showChoiceDialog(host, tintTitle, labels, tints,
                        tint, "", () -> { }, value -> {
                            GboardFrostedGlassSettings.writeLiquidTint(context, value);
                            GboardPatchesSettingsContract.refresh(host);
                        })));
        if (!GboardFrostedGlassSettings.LIQUID_TINT_NONE.equals(tint)) {
            rows.add(liquidSlider(context, enabled, preferences,
                    R.string.gboard_patches_liquid_glass_tint_strength_title,
                    R.string.gboard_patches_liquid_glass_tint_strength_summary,
                    GboardFrostedGlassSettings.PREF_KEY_LIQUID_TINT_STRENGTH, 0, 100, 5,
                    value -> value + "%"));
        }
    }

    private static GboardPatchesSettingsContract.Row liquidSlider(Context context, boolean enabled,
            SharedPreferences preferences, int titleRes, int summaryRes, String key,
            int min, int max, int step,
            GboardPatchesSettingsContract.IntValueFormatter formatter) {
        return new GboardPatchesSettingsContract.SliderRow(text(context, titleRes),
                text(context, summaryRes), min, max, step,
                GboardFrostedGlassSettings.readLiquidNumber(preferences, key), enabled, formatter,
                value -> GboardFrostedGlassSettings.writeLiquidNumber(context, key, value));
    }

    /** Stays enabled while the glass is off: these answer why it has no effect. */
    private GboardPatchesSettingsContract.Section faqSection(
            GboardPatchesSettingsContract.FeatureHost host) {
        return new GboardPatchesSettingsContract.Section(faqSection, java.util.Arrays.asList(
                faqRow(host, faqNotWorkingTitle, FAQ_NOT_WORKING_URL),
                faqRow(host, faqFlickeringTitle, FAQ_FLICKERING_URL)));
    }

    private static GboardPatchesSettingsContract.Row faqRow(
            GboardPatchesSettingsContract.FeatureHost host, String title, String url) {
        return new GboardPatchesSettingsContract.ActionRow(title, "", true,
                () -> openFaq(host, url));
    }

    private static void openFaq(GboardPatchesSettingsContract.FeatureHost host, String url) {
        try {
            GboardPatchesSettingsContract.openExternalUrl(host, url);
        } catch (Throwable failure) {
            Log.w(TAG, "Unable to open the frosted glass FAQ", failure);
        }
    }

    private void addTransparencyRows(java.util.List<GboardPatchesSettingsContract.Row> rows,
            GboardPatchesSettingsContract.FeatureHost host, Context context, boolean enabled,
            boolean keys, String mode, int opacity) {
        String title = keys ? keyTransparencyTitle : transparencyTitle;
        String customTitle = keys ? keyOpacityTitle : opacityTitle;
        rows.add(new GboardPatchesSettingsContract.SelectorRow(
                title, keys ? keyTransparencySummary : transparencySummary,
                GboardFrostedGlassSettings.TRANSPARENCY_MODE_CUSTOM.equals(mode)
                        ? transparencyCustom : transparencyTheme,
                enabled, () -> GboardPatchesSettingsContract.showChoiceDialog(host, title,
                        new String[]{transparencyTheme, transparencyCustom},
                        new String[]{GboardFrostedGlassSettings.TRANSPARENCY_MODE_THEME,
                                GboardFrostedGlassSettings.TRANSPARENCY_MODE_CUSTOM},
                        mode, "", () -> { }, value -> {
                            if (keys) GboardFrostedGlassSettings.writeKeyTransparencyMode(context, value);
                            else GboardFrostedGlassSettings.writeTransparencyMode(context, value);
                            GboardPatchesSettingsContract.refresh(host);
                        })));
        if (GboardFrostedGlassSettings.TRANSPARENCY_MODE_CUSTOM.equals(mode)) {
            rows.add(new GboardPatchesSettingsContract.SelectorRow(
                    customTitle, keys ? keyOpacitySummary : opacitySummary, opacity + "%", enabled,
                    () -> GboardPatchesSettingsContract.showTextInputDialog(host, customTitle,
                            opacityHint, Integer.toString(opacity), value -> {
                                try {
                                    int parsed = Integer.parseInt(value.trim());
                                    if (keys) GboardFrostedGlassSettings.writeKeyCustomOpacity(context, parsed);
                                    else GboardFrostedGlassSettings.writeCustomOpacity(context, parsed);
                                    GboardPatchesSettingsContract.refresh(host);
                                } catch (NumberFormatException invalid) {
                                    GboardPatchesSettingsContract.showMessage(host, opacityHint);
                                }
                            })));
        }
    }

    private GboardPatchesSettingsContract.Screen errorScreen() {
        return new GboardPatchesSettingsContract.Screen(
                entryTitle,
                headerBadge,
                entryTitle,
                "",
                Collections.singletonList(new GboardPatchesSettingsContract.StatusBlock(
                        errorTitle,
                        errorSummary,
                        GboardPatchesSettingsContract.StatusTone.WARNING)),
                Collections.emptyList());
    }
}
