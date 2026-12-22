package app.spicetify.extension.spotify.theme;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;
import org.json.JSONException;
import org.json.JSONObject;

/** Targets only the Home filter bar identified by the device layout report. */
public final class HomeHeaderSurface {
    private static final String PREF = "home_header_transparent";
    private static final String APP_BAR = "com.google.android.material.appbar.AppBarLayout";
    // Keys are weak; listeners hold only weak references to their root and header.
    private static final WeakHashMap<View, Watch> watches = new WeakHashMap<>();
    private HomeHeaderSurface() {}

    // Keep the persisted IDs 0-11 stable so previously saved presets and preferences migrate safely.
    public static final int NATIVE = 0, ORIGINAL = NATIVE, CLEAR = 1, FLOATING = 2, GRADIENT = 3, EDITORIAL = 4, SOLID = 5,
            PILLS = 6, UNDERLINE = 7, COMPACT = 8, PANEL = 9, RAILS = 10, CAPS = 11,
            SEGMENTED = UNDERLINE, PRISM_DOCK = COMPACT, GLASS_LAYERS = PANEL, BRACKETS = RAILS, HORIZON = CAPS,
            LAST_STYLE = CAPS;
    // Index zero is reserved for legacy IDs, not offered in the editor.
    public static final String[] STYLE_NAMES = {
            "Retired", "Clear", "Floating capsule", "Soft gradient", "Editorial line", "Solid",
            "Floating Pills", "Segmented Deck", "Prism Dock", "Layered Glass", "Cyber Brackets", "Horizon Split"
    };
    public static final String[] COLOR_NAMES = {"Theme", "Black", "White", "Theme accent", "Custom HEX"};
    // Preserve direction IDs 0-4 from previously saved designs.
    public static final String[] DIRECTIONS = {
            "Top to bottom", "Bottom to top", "Left to right", "Right to left",
            "Top left to bottom right", "Bottom right to top left", "Top right to bottom left", "Bottom left to top right",
            "Custom angle"
    };
    public static final int LINEAR_GRADIENT = 0, REFLECTED_GRADIENT = 1, RADIAL_GRADIENT = 2, SPLIT_GRADIENT = 3,
            RIPPLE = 4, BANDS = 5, RINGS = 6, ANGULAR_GRADIENT = 7, AURORA_GRADIENT = 8, CUSTOM_ANGLE = 8;
    public static final String[] GRADIENT_MODES = {
            "Linear", "Reflected / satin", "Radial glow", "Soft split",
            "Ripple", "Color bands", "Halo rings", "Angular sweep", "Dual aurora"
    };
    public static final String[] GLOW_ORIGINS = {
            "Center", "Top", "Bottom", "Left", "Right", "Top left", "Top right", "Bottom left", "Bottom right"
    };
    public static final String[] PALETTE_NAMES = {
            "Orchid noir", "Violet chrome", "Rose quartz", "Pearl", "Burnt sunset",
            "Acid lime", "Aqua glass", "Copper", "Ink & silver", "Prism",
            "Pearl Frequency", "Afterimage", "Analog Stereo", "Smoked Glass", "Ultraviolet Mist",
            "Lilac Horizon", "Synthwave Dusk", "Cyber Jade", "Graphite Frost", "Obsidian Velvet",
            "Peach Chrome", "Emerald Mirage", "Ruby Hologram", "Moonstone"
    };
    private static final int[][] PALETTES = {
            {0xff261337, 0xff9b58c9, 0xff48194f}, {0xff312347, 0xffc5b2e9, 0xff5d428e},
            {0xff5d253c, 0xffefb1c8, 0xffa95c82}, {0xff756b72, 0xfff2e6dc, 0xffaba0b6},
            {0xff542055, 0xffd35d64, 0xfff3b279}, {0xff142d23, 0xffb1db50, 0xff347d65},
            {0xff19454b, 0xff9fe1db, 0xff317d91}, {0xff381d1b, 0xffd5a176, 0xff925740},
            {0xff18191d, 0xffa4a9b7, 0xff333746}, {0xffdc638d, 0xfffae193, 0xff73b6de},
            {0xff2e2544, 0xffe9d8f4, 0xff7cd4d8}, {0xff1b132e, 0xffb974f5, 0xff48c7e0},
            {0xff2c1a24, 0xffe69c7a, 0xff725294}, {0xff14161d, 0xff494e61, 0xff222530},
            {0xff200f3d, 0xff9f67ff, 0xffd896ff}, {0xff3d2a5c, 0xffd7b8ff, 0xff8c63b8},
            {0xff281142, 0xffe94589, 0xff38d9e8}, {0xff0f272c, 0xff29d6a3, 0xff7e63f2},
            {0xff1f2228, 0xff9aa3b2, 0xff393e4a}, {0xff0d0e14, 0xff3b3252, 0xff191724},
            {0xff472235, 0xfff59f8c, 0xffc7a2e8}, {0xff12332a, 0xff56df9f, 0xff1f6f78},
            {0xff3f1024, 0xfff0527c, 0xff7042d4}, {0xff293040, 0xffcfd9ec, 0xff627394}
    };

    public static final String[] EFFECT_NAMES = {
            "Silk Diagonal", "Turquoise-Style Aura", "Radial Core Bloom", "Corner Spotlight",
            "Satin Mirror", "Angular Conic Sweep", "Aurora Dual Layer", "Prism Bands",
            "Neon Ripple", "Halo Rings", "Soft Horizon Split", "Diagonal Split",
            "Off-Center Glow", "Velvet Vignette", "Conic Halo", "Cyber Bevel",
            "Glass Mist", "Ultra Neon"
    };

    public static final int OPACITY = 0, INSET = 1, RADIUS = 2, SPACING = 3, VERTICAL = 4, COLOR_CHOICE = 5,
            CUSTOM_COLOR = 6, OUTLINE = 7, BORDER_COLOR = 8, BORDER_OPACITY = 9, BORDER_WIDTH = 10,
            END_COLOR = 11, END_OPACITY = 12, DIRECTION = 13, MIDPOINT = 14, LINE_WIDTH = 15, BORDER_CHOICE = 16, END_CHOICE = 17,
            FILL_GRADIENT = 18, GRADIENT_MODE = 19, MIDDLE_ENABLED = 20, MIDDLE_CHOICE = 21, MIDDLE_COLOR = 22,
            MIDDLE_OPACITY = 23, GLOW_ORIGIN = 24, OUTLINE_GRADIENT = 25, BORDER_END_CHOICE = 26, BORDER_END_COLOR = 27,
            BORDER_END_OPACITY = 28, BORDER_DIRECTION = 29,
            ANGLE = 30, EDGE_ANGLE = 31, EXTRA = 32, EARLY_CHOICE = 33, EARLY_COLOR = 34, EARLY_ALPHA = 35,
            LATE_CHOICE = 36, LATE_COLOR = 37, LATE_ALPHA = 38, GLOW = 39, GLOW_CHOICE = 40, GLOW_COLOR = 41,
            GLOW_POWER = 42, GLOW_SIZE = 43,
            STOP_BIAS = 44, GLOW_SPREAD = 45, GLOW_GRADIENT = 46, GLOW_SECOND_CHOICE = 47, GLOW_SECOND_COLOR = 48;

    private static final int LEGACY_FIELD_COUNT = 18;
    private static final String[] KEYS = {
            "opacity", "inset", "radius", "spacing", "vertical_inset", "color_choice", "custom_color",
            "outline_int", "border_color", "border_opacity", "border_width", "end_color", "end_opacity",
            "direction", "midpoint", "line_width", "border_choice", "end_choice",
            "fill_gradient", "gradient_mode", "middle_enabled", "middle_choice", "middle_color", "middle_opacity", "glow_origin",
            "outline_gradient", "border_end_choice", "border_end_color", "border_end_opacity", "border_direction",
            "angle", "edge_angle", "extra", "early_choice", "early_color", "early_alpha", "late_choice", "late_color", "late_alpha",
            "glow", "glow_choice", "glow_color", "glow_power", "glow_size",
            "stop_bias", "glow_spread", "glow_gradient", "glow_second_choice", "glow_second_color"
    };

    public static final class Design {
        public final int style, opacity, inset, radius, spacing, verticalInset, colorChoice;
        public final int customColor, borderColor, borderOpacity, borderWidth, endColor, endOpacity, direction, midpoint, lineWidth, borderChoice, endChoice;
        public final boolean outline, fillGradient, middleEnabled, outlineGradient;
        public final int gradientMode, middleChoice, middleColor, middleOpacity, glowOrigin;
        public final int borderEndChoice, borderEndColor, borderEndOpacity, borderDirection;
        private final int[] values;

        public Design(int style, int opacity, int inset, int radius, int spacing, boolean outline) {
            this(style, opacity, inset, radius, spacing, outline, 2);
        }

        public Design(int style, int opacity, int inset, int radius, int spacing, boolean outline, int verticalInset) {
            this(style, opacity, inset, radius, spacing, outline, verticalInset, 0);
        }

        public Design(int style, int opacity, int inset, int radius, int spacing, boolean outline, int verticalInset, int colorChoice) {
            this(style, new int[]{
                    opacity, inset, radius, spacing, verticalInset, colorChoice, 0xffb68de8,
                    outline ? 1 : 0, 0xffe5c9ff, Math.round(clamp(opacity, 0, 100) * .75f), 2,
                    0xff30192f, style == GRADIENT ? 0 : clamp(opacity, 0, 100), style == GRADIENT ? 0 : 2, 50, 2, 3, style == GRADIENT ? 0 : 4,
                    0, LINEAR_GRADIENT, 0, 4, 0xffad86d7, 65, 0,
                    0, 4, 0xff936cca, 75, 2,
                    0, 0, 0, 4, 0xfffc83ac, 65, 4, 0xff7fe0db, 65, 0, 4, 0xffbf88ff, 55, 5,
                    0, 50, 0, 4, 0xff5bf6e6
            });
        }

        private Design(int style, int[] input) {
            this.style = validStyle(style);
            values = input.clone();
            opacity = values[OPACITY] = clamp(values[OPACITY], 0, 100);
            inset = values[INSET] = clamp(values[INSET], 0, 20);
            radius = values[RADIUS] = clamp(values[RADIUS], 0, 32);
            spacing = values[SPACING] = clamp(values[SPACING], 0, 12);
            verticalInset = values[VERTICAL] = clamp(values[VERTICAL], 0, 6);
            colorChoice = values[COLOR_CHOICE] = clamp(values[COLOR_CHOICE], 0, 4);
            customColor = values[CUSTOM_COLOR] |= 0xff000000;
            outline = (values[OUTLINE] = clamp(values[OUTLINE], 0, 1)) == 1;
            borderColor = values[BORDER_COLOR] |= 0xff000000;
            borderOpacity = values[BORDER_OPACITY] = clamp(values[BORDER_OPACITY], 0, 100);
            borderWidth = values[BORDER_WIDTH] = clamp(values[BORDER_WIDTH], 0, 8);
            endColor = values[END_COLOR] |= 0xff000000;
            endOpacity = values[END_OPACITY] = clamp(values[END_OPACITY], 0, 100);
            direction = values[DIRECTION] = clamp(values[DIRECTION], 0, DIRECTIONS.length - 1);
            midpoint = values[MIDPOINT] = clamp(values[MIDPOINT], 5, 95);
            lineWidth = values[LINE_WIDTH] = clamp(values[LINE_WIDTH], 1, 8);
            borderChoice = values[BORDER_CHOICE] = clamp(values[BORDER_CHOICE], 0, 4);
            endChoice = values[END_CHOICE] = clamp(values[END_CHOICE], 0, 4);
            fillGradient = (values[FILL_GRADIENT] = clamp(values[FILL_GRADIENT], 0, 1)) == 1;
            gradientMode = values[GRADIENT_MODE] = clamp(values[GRADIENT_MODE], 0, GRADIENT_MODES.length - 1);
            middleEnabled = (values[MIDDLE_ENABLED] = clamp(values[MIDDLE_ENABLED], 0, 1)) == 1;
            middleChoice = values[MIDDLE_CHOICE] = clamp(values[MIDDLE_CHOICE], 0, 4);
            middleColor = values[MIDDLE_COLOR] |= 0xff000000;
            middleOpacity = values[MIDDLE_OPACITY] = clamp(values[MIDDLE_OPACITY], 0, 100);
            glowOrigin = values[GLOW_ORIGIN] = clamp(values[GLOW_ORIGIN], 0, GLOW_ORIGINS.length - 1);
            outlineGradient = (values[OUTLINE_GRADIENT] = clamp(values[OUTLINE_GRADIENT], 0, 1)) == 1;
            borderEndChoice = values[BORDER_END_CHOICE] = clamp(values[BORDER_END_CHOICE], 0, 4);
            borderEndColor = values[BORDER_END_COLOR] |= 0xff000000;
            borderEndOpacity = values[BORDER_END_OPACITY] = clamp(values[BORDER_END_OPACITY], 0, 100);
            borderDirection = values[BORDER_DIRECTION] = clamp(values[BORDER_DIRECTION], 0, DIRECTIONS.length - 1);
            values[ANGLE] = clamp(values[ANGLE], 0, 359);
            values[EDGE_ANGLE] = clamp(values[EDGE_ANGLE], 0, 359);
            values[EXTRA] = clamp(values[EXTRA], 0, 2);
            values[EARLY_CHOICE] = clamp(values[EARLY_CHOICE], 0, 4);
            values[EARLY_COLOR] |= 0xff000000;
            values[EARLY_ALPHA] = clamp(values[EARLY_ALPHA], 0, 100);
            values[LATE_CHOICE] = clamp(values[LATE_CHOICE], 0, 4);
            values[LATE_COLOR] |= 0xff000000;
            values[LATE_ALPHA] = clamp(values[LATE_ALPHA], 0, 100);
            values[GLOW] = clamp(values[GLOW], 0, 1);
            values[GLOW_CHOICE] = clamp(values[GLOW_CHOICE], 0, 4);
            values[GLOW_COLOR] |= 0xff000000;
            values[GLOW_POWER] = clamp(values[GLOW_POWER], 0, 100);
            values[GLOW_SIZE] = clamp(values[GLOW_SIZE], 1, 10);
            values[STOP_BIAS] = clamp(values[STOP_BIAS], -40, 40);
            values[GLOW_SPREAD] = clamp(values[GLOW_SPREAD], 0, 100);
            values[GLOW_GRADIENT] = clamp(values[GLOW_GRADIENT], 0, 1);
            values[GLOW_SECOND_CHOICE] = clamp(values[GLOW_SECOND_CHOICE], 0, 4);
            values[GLOW_SECOND_COLOR] |= 0xff000000;
        }

        public int value(int field) { return values[field]; }

        public boolean radial() { return gradientMode == RADIAL_GRADIENT || gradientMode == RINGS; }

        public boolean usesOrigin() {
            return radial() || gradientMode == ANGULAR_GRADIENT || gradientMode == AURORA_GRADIENT;
        }

        public boolean usesAngle() {
            return (!radial() && direction == CUSTOM_ANGLE)
                    || gradientMode == ANGULAR_GRADIENT
                    || gradientMode == AURORA_GRADIENT;
        }

        public boolean usesGradient() { return style != CLEAR && (style == GRADIENT || fillGradient); }

        public Design with(int field, int value) {
            int[] copy = values.clone();
            copy[field] = value;
            return new Design(style, copy);
        }
    }

    private static int validStyle(int style) { return style >= CLEAR && style <= LAST_STYLE ? style : CLEAR; }
    private static int clamp(int n, int lo, int hi) { return Math.max(lo, Math.min(hi, n)); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE); }

    public static Design defaults(int style) {
        if (style == GLASS_LAYERS) return new Design(style, 54, 8, 14, 0, true, 2);
        if (style == BRACKETS) return new Design(style, 58, 8, 10, 0, false, 2, 3).with(LINE_WIDTH, 3);
        if (style == HORIZON) return new Design(style, 66, 8, 16, 0, true, 2).with(LINE_WIDTH, 4);
        if (style == PILLS) return new Design(style, 48, 8, 22, 0, true, 2);
        if (style == SEGMENTED) return new Design(style, 62, 8, 12, 0, true, 2).with(LINE_WIDTH, 3);
        if (style == PRISM_DOCK) return new Design(style, 62, 0, 16, 0, true, 0);
        if (style == FLOATING) return new Design(style, 30, 8, 24, 0, true, 3);
        if (style == SOLID) return new Design(style, 100, 0, 0, 0, false, 0);
        if (style == EDITORIAL) return new Design(style, 75, 4, 24, 0, true, 1);
        return new Design(style, 35, 4, 24, 0, true);
    }

    public static Design load(Context c) {
        return loadStyle(c, validStyle(prefs(c).getInt("header_style", CLEAR)));
    }

    public static Design loadStyle(Context c, int style) {
        style = validStyle(style);
        SharedPreferences p = prefs(c);
        Design d = defaults(style);
        String prefix = "header_v3_" + style + "_";
        if (p.contains(prefix + KEYS[0])) {
            int[] v = d.values.clone();
            for (int i = 0; i < KEYS.length; i++) v[i] = p.getInt(prefix + KEYS[i], v[i]);
            // 1.5 never consulted gradient stops outside the Gradient style. Initialize
            // those unused fields once, only for old slots, to a visible optional fill.
            if (style != GRADIENT && !p.contains(prefix + KEYS[FILL_GRADIENT])) {
                v[END_CHOICE] = 4;
                v[END_OPACITY] = v[OPACITY];
                v[DIRECTION] = 2;
            }
            return new Design(style, v);
        }
        // Only the last actually saved style has legacy settings. Never copy it into other slots.
        if (p.getInt("header_style", CLEAR) != style || !p.contains("header_style")) return d;
        return new Design(style, p.getInt("header_opacity", d.opacity), p.getInt("header_inset", d.inset),
                p.getInt("header_radius", d.radius), p.getInt("header_spacing", d.spacing), p.getBoolean("header_outline", d.outline),
                style == EDITORIAL ? 1 : p.getInt("header_vertical_inset", d.verticalInset), p.getInt("header_color_choice", d.colorChoice));
    }

    public static void save(Context c, Design d) { saveAll(c, d, new Design[]{d}); }
    public static void saveAll(Context c, Design selected, Design[] designs) { saveAll(c, selected, designs, null); }

    public static void saveAll(Context c, Design selected, Design[] designs, Map<String, Design> presets) {
        SharedPreferences.Editor e = prefs(c).edit();
        if (presets != null) {
            JSONObject json = new JSONObject();
            try {
                for (Map.Entry<String, Design> entry : presets.entrySet()) json.put(entry.getKey(), encode(entry.getValue()));
                e.putString("header_v3_presets", json.toString());
            } catch (JSONException ex) { throw new IllegalArgumentException("Invalid preset", ex); }
        }
        for (Design d : designs) if (d != null) writeSlot(e, d);
        writeSlot(e, selected);
        // Mirror the selected design in the old keys for rollback to 1.2.
        e.putInt("header_style", selected.style).putInt("header_opacity", selected.opacity)
                .putInt("header_inset", selected.inset).putInt("header_radius", selected.radius).putInt("header_spacing", selected.spacing)
                .putInt("header_vertical_inset", selected.verticalInset).putInt("header_color_choice", Math.min(3, selected.colorChoice))
                .putBoolean("header_outline", selected.outline).putBoolean(PREF, true).apply();
    }

    private static void writeSlot(SharedPreferences.Editor e, Design d) {
        String prefix = "header_v3_" + d.style + "_";
        for (int i = 0; i < KEYS.length; i++) e.putInt(prefix + KEYS[i], d.values[i]);
    }

    /** Export only a design, never other app settings or personal information. */
    public static String encode(Design d) {
        JSONObject json = new JSONObject();
        try {
            json.put("format", "spicetify-header-1");
            json.put("style", d.style);
            for (int i = 0; i < KEYS.length; i++) json.put(KEYS[i], d.values[i]);
            return json.toString();
        } catch (JSONException ex) { throw new IllegalArgumentException("Invalid design", ex); }
    }

    public static Design decode(String raw) {
        if (raw == null || raw.length() > 4096) throw new IllegalArgumentException("Invalid preset length");
        try {
            JSONObject json = new JSONObject(raw);
            if (!"spicetify-header-1".equals(json.getString("format"))) throw new IllegalArgumentException("Unsupported preset format");
            int style = json.getInt("style");
            if (style < CLEAR || style > LAST_STYLE) throw new IllegalArgumentException("Unsupported header style");
            // Legacy presets require their original fields; new fields fall back to
            // the old appearance. Additive JSON keeps the existing format readable by 1.5.
            int[] v = defaults(style).values.clone();
            for (int i = 0; i < KEYS.length; i++) {
                if (i < LEGACY_FIELD_COUNT || json.has(KEYS[i])) v[i] = json.getInt(KEYS[i]);
            }
            if (style != GRADIENT && !json.has(KEYS[FILL_GRADIENT])) {
                v[END_CHOICE] = 4;
                v[END_OPACITY] = v[OPACITY];
                v[DIRECTION] = 2;
            }
            return new Design(style, v);
        } catch (JSONException ex) { throw new IllegalArgumentException("Invalid preset JSON", ex); }
    }

    public static Map<String, Design> loadPresets(Context c) {
        Map<String, Design> result = new TreeMap<>();
        try {
            JSONObject json = new JSONObject(prefs(c).getString("header_v3_presets", "{}"));
            java.util.Iterator<String> names = json.keys();
            while (names.hasNext()) {
                String name = names.next();
                try { if (!name.trim().isEmpty() && name.length() <= 60 && result.size() < 50) result.put(name, decode(json.getString(name))); }
                catch (JSONException | IllegalArgumentException ignored) { /* Skip malformed individual entries. */ }
            }
        } catch (JSONException ignored) { /* Unreadable preset store; the active design is separate. */ }
        return result;
    }

    // Legacy entry points kept for binary/source compatibility; Native no longer selectable.
    public static boolean enabled(Context context) { return true; }
    public static void setEnabled(Context context, boolean enabled) { if (!enabled) save(context, defaults(CLEAR)); }

    // Retain persisted geometry fields for old imports/rollback; the layout owns placement now.
    public static final int CAPSULE_INSET_DP = 8, CAPSULE_VERTICAL_DP = 2, EDITORIAL_INSET_DP = 16;
    public static int effectiveSpacing(Design d) { return contentSpacing(d); }

    public static int contentSpacing(Design d) {
        if (d.style == FLOATING || d.style == PILLS || d.style == GLASS_LAYERS || d.style == SEGMENTED || d.style == BRACKETS || d.style == HORIZON) {
            return CAPSULE_INSET_DP + 4 + (d.outline && (d.borderOpacity > 0 || (d.outlineGradient && d.borderEndOpacity > 0)) ? (Math.min(d.borderWidth, 4) + 1) / 2 : 0);
        }
        if (d.style == PRISM_DOCK) return 8;
        return 4;
    }

    public static final class RowGeometry {
        public final int inset, viewportWidth, layoutWidth;
        public final float scale;
        RowGeometry(int inset, int viewportWidth, int layoutWidth) {
            this.inset = inset;
            this.viewportWidth = viewportWidth;
            this.layoutWidth = layoutWidth;
            scale = viewportWidth / (float) layoutWidth;
        }
    }

    /** Fit a modestly wider native row into a safe viewport; never compress beyond 12%. */
    public static RowGeometry rowGeometry(int width, float dp, float fontScale, Design d) {
        int safeWidth = Math.max(1, width);
        int guard = Math.min(Math.round(contentSpacing(d) * dp), Math.max(0, (safeWidth - 1) / 4));
        int viewport = Math.max(1, safeWidth - 2 * guard);
        // Larger accessibility text remains unscaled and can scroll naturally.
        // 384dp device: four visible filters end around 382dp, next begins near 390dp.
        int logical = fontScale > 1.15f ? viewport : Math.max(viewport, Math.min(Math.round(386 * dp), (int) Math.floor(viewport / .88f)));
        return new RowGeometry(guard, viewport, logical);
    }

    public static int resolveColor(int choice, int custom, int theme, int accent) {
        switch (choice) { case 1: return Color.BLACK; case 2: return Color.WHITE; case 3: return accent; case 4: return custom; default: return theme; }
    }

    public static int designColor(Design d, int surface, int accent) {
        return resolveColor(d.colorChoice, d.customColor, d.style == EDITORIAL ? accent : surface, accent);
    }

    private static int tint(int color, int opacity) { return (color & 0xffffff) | (Math.round(clamp(opacity, 0, 100) * 255 / 100f) << 24); }

    public static int[] paletteColors(int which) { return PALETTES[clamp(which, 0, PALETTES.length - 1)].clone(); }

    /**
     * Explicit palette action updates fill colors while preserving active gradient mode,
     * direction, angle, stop count (2-5), opacities, outline, glow and geometry.
     */
    public static Design applyPalette(Design d, int which) {
        int[] p = paletteColors(which);
        int early = averageColor(p[0], p[1]);
        int late = averageColor(p[1], p[2]);
        return d.with(FILL_GRADIENT, 1).with(COLOR_CHOICE, 4).with(CUSTOM_COLOR, p[0])
                .with(MIDDLE_ENABLED, 1).with(MIDDLE_CHOICE, 4).with(MIDDLE_COLOR, p[1]).with(MIDDLE_OPACITY, d.opacity)
                .with(EARLY_CHOICE, 4).with(EARLY_COLOR, early).with(EARLY_ALPHA, d.opacity)
                .with(LATE_CHOICE, 4).with(LATE_COLOR, late).with(LATE_ALPHA, d.opacity)
                .with(END_CHOICE, 4).with(END_COLOR, p[2]).with(END_OPACITY, d.opacity);
    }

    /**
     * Explicit effect preset changes shader mode, direction/angle, midpoint, skew, outline geometry
     * and glow parameters without resetting any user-selected colors or opacities.
     */
    public static Design applyEffect(Design d, int which) {
        int id = clamp(which, 0, EFFECT_NAMES.length - 1);
        Design r = d.with(FILL_GRADIENT, 1);
        switch (id) {
            case 0: // Silk Diagonal
                return r.with(GRADIENT_MODE, LINEAR_GRADIENT).with(DIRECTION, CUSTOM_ANGLE).with(ANGLE, 32)
                        .with(MIDPOINT, 50).with(STOP_BIAS, 0).with(GLOW, 0);
            case 1: // Turquoise-Style Aura
                return r.with(GRADIENT_MODE, LINEAR_GRADIENT).with(DIRECTION, CUSTOM_ANGLE).with(ANGLE, 74)
                        .with(MIDPOINT, 57).with(STOP_BIAS, 0)
                        .with(OUTLINE, 1).with(OUTLINE_GRADIENT, 1).with(BORDER_DIRECTION, 7).with(BORDER_WIDTH, 2)
                        .with(GLOW, 1).with(GLOW_POWER, 55).with(GLOW_SIZE, 5).with(GLOW_SPREAD, 55).with(GLOW_GRADIENT, 0);
            case 2: // Radial Core Bloom
                return r.with(GRADIENT_MODE, RADIAL_GRADIENT).with(GLOW_ORIGIN, 0)
                        .with(MIDPOINT, 45).with(STOP_BIAS, -12)
                        .with(GLOW, 1).with(GLOW_POWER, 45).with(GLOW_SIZE, 6).with(GLOW_SPREAD, 75).with(GLOW_GRADIENT, 0);
            case 3: // Corner Spotlight
                return r.with(GRADIENT_MODE, RADIAL_GRADIENT).with(GLOW_ORIGIN, 5)
                        .with(MIDPOINT, 58).with(STOP_BIAS, 15).with(GLOW, 0);
            case 4: // Satin Mirror
                return r.with(GRADIENT_MODE, REFLECTED_GRADIENT).with(DIRECTION, 2)
                        .with(MIDPOINT, 50).with(STOP_BIAS, 0)
                        .with(OUTLINE, 1).with(OUTLINE_GRADIENT, 0).with(BORDER_WIDTH, 2).with(GLOW, 0);
            case 5: // Angular Conic Sweep
                return r.with(GRADIENT_MODE, ANGULAR_GRADIENT).with(GLOW_ORIGIN, 0).with(ANGLE, 25)
                        .with(MIDPOINT, 50).with(STOP_BIAS, 0)
                        .with(GLOW, 1).with(GLOW_POWER, 40).with(GLOW_SIZE, 4).with(GLOW_SPREAD, 60).with(GLOW_GRADIENT, 0);
            case 6: // Aurora Dual Layer
                return r.with(GRADIENT_MODE, AURORA_GRADIENT).with(GLOW_ORIGIN, 6).with(ANGLE, 18)
                        .with(MIDPOINT, 54).with(STOP_BIAS, 10)
                        .with(GLOW, 1).with(GLOW_POWER, 50).with(GLOW_SIZE, 5).with(GLOW_SPREAD, 70).with(GLOW_GRADIENT, 0);
            case 7: // Prism Bands
                return r.with(GRADIENT_MODE, BANDS).with(DIRECTION, CUSTOM_ANGLE).with(ANGLE, 15)
                        .with(MIDPOINT, 50).with(STOP_BIAS, -18)
                        .with(OUTLINE, 1).with(BORDER_WIDTH, 3).with(GLOW, 0);
            case 8: // Neon Ripple
                return r.with(GRADIENT_MODE, RIPPLE).with(DIRECTION, 2)
                        .with(MIDPOINT, 50).with(STOP_BIAS, 0)
                        .with(GLOW, 1).with(GLOW_POWER, 65).with(GLOW_SIZE, 6).with(GLOW_SPREAD, 80).with(GLOW_GRADIENT, 0);
            case 9: // Halo Rings
                return r.with(GRADIENT_MODE, RINGS).with(GLOW_ORIGIN, 0)
                        .with(MIDPOINT, 52).with(STOP_BIAS, 12)
                        .with(GLOW, 1).with(GLOW_POWER, 45).with(GLOW_SIZE, 4).with(GLOW_SPREAD, 50).with(GLOW_GRADIENT, 0);
            case 10: // Soft Horizon Split
                return r.with(GRADIENT_MODE, SPLIT_GRADIENT).with(DIRECTION, 0)
                        .with(MIDPOINT, 62).with(STOP_BIAS, 0).with(GLOW, 0);
            case 11: // Diagonal Split
                return r.with(GRADIENT_MODE, SPLIT_GRADIENT).with(DIRECTION, CUSTOM_ANGLE).with(ANGLE, 135)
                        .with(MIDPOINT, 48).with(STOP_BIAS, 20)
                        .with(OUTLINE, 1).with(OUTLINE_GRADIENT, 1).with(BORDER_DIRECTION, 4).with(BORDER_WIDTH, 2).with(GLOW, 0);
            case 12: // Off-Center Glow
                return r.with(GRADIENT_MODE, RADIAL_GRADIENT).with(GLOW_ORIGIN, 8)
                        .with(MIDPOINT, 40).with(STOP_BIAS, -20)
                        .with(GLOW, 1).with(GLOW_POWER, 60).with(GLOW_SIZE, 7).with(GLOW_SPREAD, 85).with(GLOW_GRADIENT, 0);
            case 13: // Velvet Vignette
                return r.with(GRADIENT_MODE, REFLECTED_GRADIENT).with(DIRECTION, 0)
                        .with(MIDPOINT, 50).with(STOP_BIAS, 18).with(GLOW, 0);
            case 14: // Conic Halo
                return r.with(GRADIENT_MODE, ANGULAR_GRADIENT).with(GLOW_ORIGIN, 7).with(ANGLE, 315)
                        .with(MIDPOINT, 50).with(STOP_BIAS, -10)
                        .with(OUTLINE, 1).with(OUTLINE_GRADIENT, 1).with(BORDER_DIRECTION, 6).with(BORDER_WIDTH, 3)
                        .with(GLOW, 1).with(GLOW_POWER, 50).with(GLOW_SIZE, 5).with(GLOW_SPREAD, 65).with(GLOW_GRADIENT, 0);
            case 15: // Cyber Bevel
                return r.with(GRADIENT_MODE, AURORA_GRADIENT).with(GLOW_ORIGIN, 7).with(ANGLE, 65)
                        .with(MIDPOINT, 42).with(STOP_BIAS, -24)
                        .with(OUTLINE, 1).with(OUTLINE_GRADIENT, 1).with(BORDER_DIRECTION, CUSTOM_ANGLE).with(EDGE_ANGLE, 25).with(BORDER_WIDTH, 4)
                        .with(GLOW, 1).with(GLOW_POWER, 70).with(GLOW_SIZE, 6).with(GLOW_SPREAD, 40).with(GLOW_GRADIENT, 1);
            case 16: // Glass Mist
                return r.with(GRADIENT_MODE, LINEAR_GRADIENT).with(DIRECTION, 0)
                        .with(MIDPOINT, 35).with(STOP_BIAS, 25)
                        .with(OUTLINE, 1).with(OUTLINE_GRADIENT, 0).with(BORDER_WIDTH, 2)
                        .with(GLOW, 1).with(GLOW_POWER, 25).with(GLOW_SIZE, 3).with(GLOW_SPREAD, 90).with(GLOW_GRADIENT, 0);
            default: // Ultra Neon
                return r.with(GRADIENT_MODE, ANGULAR_GRADIENT).with(GLOW_ORIGIN, 0).with(ANGLE, 0)
                        .with(MIDPOINT, 50).with(STOP_BIAS, 0)
                        .with(OUTLINE, 1).with(OUTLINE_GRADIENT, 1).with(BORDER_DIRECTION, 2).with(BORDER_WIDTH, 4)
                        .with(GLOW, 1).with(GLOW_POWER, 85).with(GLOW_SIZE, 8).with(GLOW_SPREAD, 80).with(GLOW_GRADIENT, 1);
        }
    }

    /** Copies fill/gradient/outline/glow appearance onto targetLayout without overwriting its style or geometry. */
    public static Design copyColorsAndEffects(Design targetLayout, Design source) {
        int[] merged = targetLayout.values.clone();
        int[] keepFields = {INSET, RADIUS, SPACING, VERTICAL, LINE_WIDTH};
        int[] savedLayout = new int[keepFields.length];
        for (int i = 0; i < keepFields.length; i++) savedLayout[i] = merged[keepFields[i]];
        for (int i = 0; i < KEYS.length; i++) merged[i] = source.values[i];
        for (int i = 0; i < keepFields.length; i++) merged[keepFields[i]] = savedLayout[i];
        if (targetLayout.style == GRADIENT) merged[FILL_GRADIENT] = 1;
        return new Design(targetLayout.style, merged);
    }

    /** Theme at later stops retains the legacy meaning: inherit the start color. */
    public static int stopColor(Design d, int choice, int custom, int surface, int accent) {
        return resolveColor(choice, custom, designColor(d, surface, accent), accent);
    }

    private static int averageColor(int a, int b) {
        return Color.argb((Color.alpha(a) + Color.alpha(b)) / 2, (Color.red(a) + Color.red(b)) / 2,
                (Color.green(a) + Color.green(b)) / 2, (Color.blue(a) + Color.blue(b)) / 2);
    }

    static final class GradientStops {
        final int[] colors;
        final float[] positions;
        GradientStops(int[] colors, float[] positions) { this.colors = colors; this.positions = positions; }
    }

    /** Shared stop calculation for preview and real header. All stops strictly ordered. */
    static GradientStops gradientStops(Design d, int surface, int accent) {
        int start = tint(designColor(d, surface, accent), d.opacity);
        int end = tint(stopColor(d, d.endChoice, d.endColor, surface, accent), d.endOpacity);
        int mid = d.middleEnabled ? tint(stopColor(d, d.middleChoice, d.middleColor, surface, accent), d.middleOpacity)
                : averageColor(start, end);
        float p = d.midpoint / 100f;
        int extra = d.middleEnabled ? d.value(EXTRA) : 0;
        int early = tint(stopColor(d, d.value(EARLY_CHOICE), d.value(EARLY_COLOR), surface, accent), d.value(EARLY_ALPHA));
        int late = tint(stopColor(d, d.value(LATE_CHOICE), d.value(LATE_COLOR), surface, accent), d.value(LATE_ALPHA));
        float bias = d.value(STOP_BIAS) / 100f;
        float ratio = Math.max(0.15f, Math.min(0.85f, 0.5f + bias * 0.85f));
        float earlyPos = extra > 0 && bias != 0f ? p * ratio : p / 2f;
        float latePos = extra == 2 && bias != 0f ? p + (1f - p) * ratio : (1f + p) / 2f;
        int[] colors = extra == 2 ? new int[]{start, early, mid, late, end}
                : extra == 1 ? new int[]{start, early, mid, end}
                : new int[]{start, mid, end};
        float[] pos = extra == 2 ? new float[]{0, earlyPos, p, latePos, 1}
                : extra == 1 ? new float[]{0, earlyPos, p, 1}
                : new float[]{0, p, 1};
        int n = colors.length;
        if (d.gradientMode == REFLECTED_GRADIENT || d.gradientMode == RIPPLE || d.gradientMode == RINGS) {
            int segments = d.gradientMode == REFLECTED_GRADIENT ? 2 : 4;
            int[] out = new int[segments * (n - 1) + 1];
            float[] at = new float[out.length];
            for (int j = 0; j < segments; j++) for (int i = 0; i < n; i++) {
                boolean rev = (j % 2 == 0) == (d.gradientMode == REFLECTED_GRADIENT);
                int k = j * (n - 1) + i, source = rev ? n - 1 - i : i;
                out[k] = colors[source];
                at[k] = (j + (rev ? 1 - pos[source] : pos[source])) / segments;
            }
            return new GradientStops(out, at);
        }
        if (d.gradientMode == BANDS) {
            if (!d.middleEnabled) {
                float h = Math.min(.03f, .45f * Math.min(p, 1 - p));
                return new GradientStops(new int[]{start, start, end, end}, new float[]{0, p - h, p + h, 1});
            }
            int[] out = new int[n * 2];
            float[] at = new float[n * 2];
            at[2 * n - 1] = 1;
            for (int i = 0; i < n; i++) {
                out[2 * i] = out[2 * i + 1] = colors[i];
                if (i + 1 < n) {
                    float gap = pos[i + 1] - pos[i];
                    at[2 * i + 1] = pos[i] + .44f * gap;
                    at[2 * i + 2] = pos[i] + .56f * gap;
                }
            }
            return new GradientStops(out, at);
        }
        if (d.gradientMode == SPLIT_GRADIENT) {
            float half = Math.min(.10f, Math.min(p, 1 - p) * .8f);
            int[] out = new int[n + 2];
            float[] at = new float[n + 2];
            out[0] = start;
            out[n + 1] = end;
            at[n + 1] = 1;
            for (int i = 0; i < n; i++) {
                out[i + 1] = colors[i];
                at[i + 1] = pos[i] <= p ? p - half + half * pos[i] / p : p + half * (pos[i] - p) / (1 - p);
            }
            return new GradientStops(out, at);
        }
        return new GradientStops(colors, pos);
    }

    static float[] angled(RectF r, int degrees) {
        double theta = Math.toRadians(degrees);
        float x = (float) Math.cos(theta), y = (float) Math.sin(theta);
        float h = (Math.abs(x) * r.width() + Math.abs(y) * r.height()) * .5f;
        float cx = (r.left + r.right) * .5f, cy = (r.top + r.bottom) * .5f;
        return new float[]{cx - h * x, cy - h * y, cx + h * x, cy + h * y};
    }

    static float[] linearCoordinates(RectF r, int direction) {
        float l = r.left, t = r.top, b = r.bottom, right = r.right;
        switch (direction) {
            case 1: return new float[]{l, b, l, t};
            case 2: return new float[]{l, t, right, t};
            case 3: return new float[]{right, t, l, t};
            case 4: return new float[]{l, t, right, b};
            case 5: return new float[]{right, b, l, t};
            case 6: return new float[]{right, t, l, b};
            case 7: return new float[]{l, b, right, t};
            default: return new float[]{l, t, l, b};
        }
    }

    static float[] glowCenter(int origin) {
        switch (origin) {
            case 1: return new float[]{.5f, 0};
            case 2: return new float[]{.5f, 1};
            case 3: return new float[]{0, .5f};
            case 4: return new float[]{1, .5f};
            case 5: return new float[]{0, 0};
            case 6: return new float[]{1, 0};
            case 7: return new float[]{0, 1};
            case 8: return new float[]{1, 1};
            default: return new float[]{.5f, .5f};
        }
    }

    private static Shader linearShader(RectF r, int direction, int angle, int[] colors, float[] positions) {
        float[] xy = direction == CUSTOM_ANGLE ? angled(r, angle) : linearCoordinates(r, direction);
        return new LinearGradient(xy[0], xy[1], xy[2], xy[3], colors, positions, Shader.TileMode.CLAMP);
    }

    private static Shader fillShader(RectF r, Design d, int surface, int accent) {
        GradientStops stops = gradientStops(d, surface, accent);
        if (d.gradientMode == ANGULAR_GRADIENT) {
            float[] xy = glowCenter(d.glowOrigin);
            float cx = r.left + r.width() * xy[0];
            float cy = r.top + r.height() * xy[1];
            int n = stops.colors.length;
            // Close the loop seamlessly back to the start color around 360 degrees.
            int[] loopColors = new int[n + 1];
            float[] loopPos = new float[n + 1];
            for (int i = 0; i < n; i++) {
                loopColors[i] = stops.colors[i];
                loopPos[i] = stops.positions[i] * 0.85f;
            }
            loopColors[n] = stops.colors[0];
            loopPos[n] = 1f;
            SweepGradient sweep = new SweepGradient(cx, cy, loopColors, loopPos);
            Matrix matrix = new Matrix();
            matrix.setRotate(d.value(ANGLE), cx, cy);
            sweep.setLocalMatrix(matrix);
            return sweep;
        }
        if (d.gradientMode == AURORA_GRADIENT) {
            return linearShader(r, CUSTOM_ANGLE, d.value(ANGLE), stops.colors, stops.positions);
        }
        if (!d.radial()) return linearShader(r, d.direction, d.value(ANGLE), stops.colors, stops.positions);
        float[] xy = glowCenter(d.glowOrigin);
        float radius = (float) Math.hypot(Math.max(xy[0], 1 - xy[0]), Math.max(xy[1], 1 - xy[1]));
        // Elliptical glow follows the actual surface aspect ratio without changing its bounds.
        RadialGradient gradient = new RadialGradient(xy[0], xy[1], radius, stops.colors, stops.positions, Shader.TileMode.CLAMP);
        Matrix matrix = new Matrix();
        matrix.setScale(r.width(), r.height());
        matrix.postTranslate(r.left, r.top);
        gradient.setLocalMatrix(matrix);
        return gradient;
    }

    private static Shader auroraBloomShader(RectF r, Design d, int surface, int accent) {
        GradientStops stops = gradientStops(d, surface, accent);
        int highlight = stops.colors[stops.colors.length / 2];
        int outer = stops.colors[stops.colors.length - 1] & 0x00ffffff;
        float[] xy = glowCenter(d.glowOrigin);
        float radius = (float) Math.hypot(Math.max(xy[0], 1 - xy[0]), Math.max(xy[1], 1 - xy[1])) * 0.85f;
        RadialGradient bloom = new RadialGradient(xy[0], xy[1], Math.max(0.1f, radius),
                new int[]{highlight, (highlight & 0x00ffffff) | 0x44000000, outer}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        Matrix matrix = new Matrix();
        matrix.setScale(r.width(), r.height());
        matrix.postTranslate(r.left, r.top);
        bloom.setLocalMatrix(matrix);
        return bloom;
    }

    private static void drawGlow(Canvas c, Paint paint, float dp, RectF r, Path path, float radius, Design d, int surface, int accent) {
        if (d.value(GLOW) != 1 || d.value(GLOW_POWER) <= 0) return;
        int light = resolveColor(d.value(GLOW_CHOICE), d.value(GLOW_COLOR), surface, accent);
        int second = d.value(GLOW_GRADIENT) == 1
                ? resolveColor(d.value(GLOW_SECOND_CHOICE), d.value(GLOW_SECOND_COLOR), light, accent)
                : light;
        float spread = d.value(GLOW_SPREAD) / 100f;
        float baseReach = dp * d.value(GLOW_SIZE);
        paint.setStyle(Paint.Style.STROKE);
        float blurRadius = Math.max(0.5f, baseReach * (0.35f + 0.65f * spread));
        paint.setMaskFilter(new BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL));
        if (d.value(GLOW_GRADIENT) == 1) {
            paint.setColor(Color.WHITE);
            paint.setShader(linearShader(r, d.borderDirection, d.value(EDGE_ANGLE),
                    new int[]{light | 0xff000000, second | 0xff000000}, new float[]{0, 1}));
            for (int i = 5; i > 0; i--) {
                float w = baseReach * i / 3.2f;
                paint.setStrokeWidth(w);
                paint.setAlpha(Math.round(d.value(GLOW_POWER) * 2.55f * (6 - i) / (15f + 8f * spread)));
                if (path != null) c.drawPath(path, paint);
                else {
                    RectF expanded = new RectF(r);
                    expanded.inset(-w * 0.25f, -w * 0.25f);
                    c.drawRoundRect(expanded, radius + w * 0.25f, radius + w * 0.25f, paint);
                }
            }
            paint.setShader(null);
            paint.setAlpha(255);
        } else {
            for (int i = 6; i > 0; i--) {
                float w = baseReach * i / 3f;
                paint.setStrokeWidth(w);
                paint.setColor(tint(light, Math.round(d.value(GLOW_POWER) * (7 - i) / (21f + 9f * spread))));
                if (path != null) c.drawPath(path, paint);
                else {
                    RectF expanded = new RectF(r);
                    expanded.inset(-w * 0.22f * spread, -w * 0.22f * spread);
                    c.drawRoundRect(expanded, radius + w * 0.22f * spread, radius + w * 0.22f * spread, paint);
                }
            }
        }
        paint.setMaskFilter(null);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private static void paintFill(Canvas c, Paint paint, float dp, RectF r, float radius, Design d, int color, int surface, int accent) {
        if (r.width() <= 0 || r.height() <= 0) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setMaskFilter(null);
        if (d.usesGradient()) {
            paint.setColor(Color.WHITE);
            paint.setShader(fillShader(r, d, surface, accent));
            c.drawRoundRect(r, radius, radius, paint);
            if (d.gradientMode == AURORA_GRADIENT) {
                paint.setShader(auroraBloomShader(r, d, surface, accent));
                c.drawRoundRect(r, radius, radius, paint);
            }
        } else {
            paint.setColor(tint(color, d.opacity));
            c.drawRoundRect(r, radius, radius, paint);
        }
        paint.setShader(null);
        drawGlow(c, paint, dp, r, null, radius, d, surface, accent);
    }

    private static void paintPathFill(Canvas c, Paint paint, float dp, Path path, RectF bounds, Design d, int color, int surface, int accent) {
        if (bounds.width() <= 0 || bounds.height() <= 0) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setMaskFilter(null);
        if (d.usesGradient()) {
            paint.setColor(Color.WHITE);
            paint.setShader(fillShader(bounds, d, surface, accent));
            c.drawPath(path, paint);
            if (d.gradientMode == AURORA_GRADIENT) {
                paint.setShader(auroraBloomShader(bounds, d, surface, accent));
                c.drawPath(path, paint);
            }
        } else {
            paint.setColor(tint(color, d.opacity));
            c.drawPath(path, paint);
        }
        paint.setShader(null);
        drawGlow(c, paint, dp, bounds, path, 0f, d, surface, accent);
    }

    private static void outlineRect(Canvas c, Paint paint, RectF r, float radius, float dp, Design d, int surface, int accent) {
        if (!d.outline || d.borderWidth <= 0 || (d.borderOpacity <= 0 && (!d.outlineGradient || d.borderEndOpacity <= 0))) return;
        float width = Math.min(d.borderWidth, 4) * dp / 2f;
        RectF stroke = new RectF(r);
        stroke.inset(width / 2, width / 2);
        if (stroke.width() <= 0 || stroke.height() <= 0) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        int first = resolveColor(d.borderChoice, d.borderColor, surface, accent);
        if (d.outlineGradient) {
            int second = resolveColor(d.borderEndChoice, d.borderEndColor, first, accent);
            paint.setColor(Color.WHITE);
            paint.setShader(linearShader(stroke, d.borderDirection, d.value(EDGE_ANGLE),
                    new int[]{tint(first, d.borderOpacity), tint(second, d.borderEndOpacity)}, new float[]{0, 1}));
        } else {
            paint.setColor(tint(first, d.borderOpacity));
        }
        float sr = Math.max(0, radius - width / 2);
        c.drawRoundRect(stroke, sr, sr, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private static void outlinePath(Canvas c, Paint paint, Path path, RectF bounds, float dp, Design d, int surface, int accent) {
        if (!d.outline || d.borderWidth <= 0 || (d.borderOpacity <= 0 && (!d.outlineGradient || d.borderEndOpacity <= 0))) return;
        float width = Math.min(d.borderWidth, 4) * dp / 2f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        int first = resolveColor(d.borderChoice, d.borderColor, surface, accent);
        if (d.outlineGradient) {
            int second = resolveColor(d.borderEndChoice, d.borderEndColor, first, accent);
            paint.setColor(Color.WHITE);
            paint.setShader(linearShader(bounds, d.borderDirection, d.value(EDGE_ANGLE),
                    new int[]{tint(first, d.borderOpacity), tint(second, d.borderEndOpacity)}, new float[]{0, 1}));
        } else {
            paint.setColor(tint(first, d.borderOpacity));
        }
        c.drawPath(path, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private static void rounded(Canvas c, Paint paint, RectF r, float radius, float dp, Design d, int color, int surface, int accent) {
        if (r.width() <= 0 || r.height() <= 0) return;
        radius = Math.min(radius, Math.min(r.width(), r.height()) / 2f);
        paintFill(c, paint, dp, r, radius, d, color, surface, accent);
        outlineRect(c, paint, r, radius, dp, d, surface, accent);
    }

    static RectF editorialBounds(float left, float right, float rowTop, float rowBottom, float dp, Design d) {
        float inset = Math.min(EDITORIAL_INSET_DP * dp, (right - left) / 4f);
        float thickness = Math.min(d.lineWidth, 4) * dp / 2f;
        return new RectF(left + inset, Math.max(rowTop, rowBottom - thickness), right - inset, rowBottom);
    }

    public static void drawDesign(Canvas c, Paint paint, float left, float top, float right, float bottom,
            float rowTop, float rowBottom, float dp, Design d, int surface, int accent) {
        RowGeometry g = rowGeometry(Math.round(right - left), dp, 1f, d);
        drawAligned(c, paint, left, top, right, bottom, rowTop, rowBottom, dp, d, surface, accent,
                left + g.inset + (32 * dp - profileShift(d.style, dp)) * g.scale, false);
    }

    // avatarX is in header coordinates. Never infer the selected Compose chip.
    static RectF[] splitBounds(float left, float right, float t, float b, float dp, float avatarX, boolean rtl) {
        float r = Math.min(20 * dp, (b - t) / 2), cy = (t + b) / 2;
        float near = rtl ? right - avatarX : avatarX - left;
        if (r <= 0 || near < r + 2 * dp || near > 72 * dp || right - left - near - r < 60 * dp) return null;
        float edge = avatarX + (rtl ? -1 : 1) * (r + 4 * dp);
        return new RectF[]{
                new RectF(avatarX - r, cy - r, avatarX + r, cy + r),
                new RectF(rtl ? left + 8 * dp : edge, t, rtl ? edge : right - 8 * dp, b)
        };
    }

    public static void drawAligned(Canvas c, Paint paint, float left, float top, float right, float bottom,
            float rowTop, float rowBottom, float dp, Design d, int surface, int accent, float avatarX, boolean rtl) {
        if (d.style == CLEAR || right <= left || bottom <= top) return;
        float inset = Math.min(CAPSULE_INSET_DP * dp, (right - left) / 4f);
        int color = designColor(d, surface, accent);
        paint.setShader(null);
        paint.setMaskFilter(null);
        paint.setStyle(Paint.Style.FILL);

        if (d.style == SEGMENTED) {
            float t = Math.max(top, rowTop), b = Math.min(bottom, rowBottom);
            if (b <= t || right - left <= 32 * dp) return;
            float v = Math.min(2 * dp, Math.max(0, (b - t - 36 * dp) / 2));
            float sqRadius = Math.min(12, Math.max(4, d.radius)) * dp;
            RectF[] pieces = splitBounds(left, right, t + v, b - v, dp, avatarX, rtl);
            if (pieces != null) {
                rounded(c, paint, pieces[0], Math.min(sqRadius, 12 * dp), dp, d, color, surface, accent);
                rounded(c, paint, pieces[1], sqRadius, dp, d, color, surface, accent);
                float lineH = Math.min(4, d.lineWidth) * dp / 2f;
                RectF bar = new RectF(pieces[1].left + 10 * dp, pieces[1].bottom - lineH, pieces[1].right - 10 * dp, pieces[1].bottom);
                if (bar.width() > 0) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(tint(accent, Math.max(55, d.opacity)));
                    c.drawRoundRect(bar, lineH / 2f, lineH / 2f, paint);
                }
            } else {
                rounded(c, paint, new RectF(left + inset, t + v, right - inset, b - v), sqRadius, dp, d, color, surface, accent);
            }
            return;
        }

        if (d.style == PRISM_DOCK) {
            float t = Math.max(top, rowTop), b = Math.min(bottom, rowBottom);
            if (b <= t) return;
            float dockInset = Math.min(4 * dp, (right - left) / 8f);
            float bottomRadius = Math.min(22, d.radius) * dp;
            RectF dockRect = new RectF(left + dockInset, t, right - dockInset, b - 1 * dp);
            Path path = new Path();
            path.addRoundRect(dockRect, new float[]{0, 0, 0, 0, bottomRadius, bottomRadius, bottomRadius, bottomRadius}, Path.Direction.CW);
            paintPathFill(c, paint, dp, path, dockRect, d, color, surface, accent);
            outlinePath(c, paint, path, dockRect, dp, d, surface, accent);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, 1 * dp));
            paint.setColor(tint(Color.WHITE, Math.min(45, Math.max(18, d.opacity / 2))));
            c.drawLine(dockRect.left + 8 * dp, dockRect.top + 0.5f * dp, dockRect.right - 8 * dp, dockRect.top + 0.5f * dp, paint);
            paint.setStyle(Paint.Style.FILL);
            return;
        }

        if (d.style == GLASS_LAYERS) {
            float t = Math.max(top, rowTop), b = Math.min(bottom, rowBottom);
            if (b <= t || right - left <= 32 * dp) return;
            float r = Math.min(18, d.radius) * dp;
            RectF back = new RectF(left + inset + 3 * dp, t + 4 * dp, right - inset, b);
            paintFill(c, paint, dp, back, r, d.with(OPACITY, Math.max(14, Math.round(d.opacity * 0.45f))).with(GLOW, 0), color, surface, accent);
            RectF front = new RectF(left + inset, t + 1 * dp, right - inset - 3 * dp, b - 3 * dp);
            rounded(c, paint, front, r, dp, d, color, surface, accent);
            c.save();
            Path clip = new Path();
            clip.addRoundRect(front, r, r, Path.Direction.CW);
            c.clipPath(clip);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(28, 255, 255, 255));
            Path sheen = new Path();
            sheen.moveTo(front.left + 12 * dp, front.top);
            sheen.lineTo(front.left + front.width() * 0.46f, front.top);
            sheen.lineTo(front.left + front.width() * 0.30f, front.bottom);
            sheen.lineTo(front.left - 8 * dp, front.bottom);
            sheen.close();
            c.drawPath(sheen, paint);
            c.restore();
            return;
        }

        if (d.style == BRACKETS) {
            float t = Math.max(top, rowTop), b = Math.min(bottom, rowBottom);
            if (b <= t || right - left <= 40 * dp) return;
            RectF core = new RectF(left + inset + 2 * dp, t + 2 * dp, right - inset - 2 * dp, b - 2 * dp);
            float cr = Math.min(16, d.radius) * dp;
            Design inner = d.with(OPACITY, Math.max(12, Math.round(d.opacity * 0.35f)))
                    .with(EARLY_ALPHA, Math.max(12, Math.round(d.value(EARLY_ALPHA) * 0.35f)))
                    .with(MIDDLE_OPACITY, Math.max(12, Math.round(d.middleOpacity * 0.35f)))
                    .with(LATE_ALPHA, Math.max(12, Math.round(d.value(LATE_ALPHA) * 0.35f)))
                    .with(END_OPACITY, Math.max(12, Math.round(d.endOpacity * 0.35f)))
                    .with(GLOW, 0);
            paintFill(c, paint, dp, core, cr, inner, color, surface, accent);

            float armX = Math.min(18 * dp, core.width() * 0.12f);
            float armY = Math.min(12 * dp, core.height() * 0.36f);
            float strokeW = Math.max(1.5f * dp, Math.min(4, d.lineWidth) * 0.8f * dp);
            Path brackets = new Path();
            brackets.moveTo(core.left, core.top + armY);
            brackets.lineTo(core.left, core.top);
            brackets.lineTo(core.left + armX, core.top);
            brackets.moveTo(core.right - armX, core.top);
            brackets.lineTo(core.right, core.top);
            brackets.lineTo(core.right, core.top + armY);
            brackets.moveTo(core.left, core.bottom - armY);
            brackets.lineTo(core.left, core.bottom);
            brackets.lineTo(core.left + armX, core.bottom);
            brackets.moveTo(core.right - armX, core.bottom);
            brackets.lineTo(core.right, core.bottom);
            brackets.lineTo(core.right, core.bottom - armY);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(strokeW);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            if (d.usesGradient()) {
                paint.setColor(Color.WHITE);
                paint.setShader(fillShader(core, d, surface, accent));
            } else {
                paint.setColor(tint(color, Math.max(65, d.opacity)));
            }
            c.drawPath(brackets, paint);
            paint.setShader(null);
            drawGlow(c, paint, dp, core, brackets, 0f, d, surface, accent);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStrokeJoin(Paint.Join.MITER);
            paint.setStyle(Paint.Style.FILL);
            return;
        }

        if (d.style == HORIZON) {
            float t = Math.max(top, rowTop), b = Math.min(bottom, rowBottom);
            if (b <= t || right - left <= 40 * dp) return;
            if (t > top) {
                RectF veil = new RectF(left, top, right, t + 4 * dp);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(left, top, left, veil.bottom,
                        new int[]{tint(color, Math.round(d.opacity * 0.45f)), 0}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
                c.drawRect(veil, paint);
                paint.setShader(null);
            }
            float v = Math.min(2 * dp, Math.max(0, (b - t - 36 * dp) / 2));
            RectF[] pieces = splitBounds(left, right, t + v, b - v, dp, avatarX, rtl);
            RectF tray = pieces != null ? pieces[1] : new RectF(left + inset + 42 * dp, t + v, right - inset, b - v);
            float trayRadius = Math.min(20, Math.max(6, d.radius)) * dp;
            rounded(c, paint, tray, trayRadius, dp, d, color, surface, accent);
            float pillarW = Math.max(3 * dp, Math.min(4, d.lineWidth) * 1.1f * dp);
            float px = rtl ? tray.right + 3 * dp : tray.left - pillarW - 3 * dp;
            RectF beacon = new RectF(px, t + 6 * dp, px + pillarW, b - 6 * dp);
            paintFill(c, paint, dp, beacon, pillarW / 2f, d.with(OPACITY, Math.max(80, d.opacity)), accent, surface, accent);
            return;
        }

        if (d.style == PILLS) {
            float t = Math.max(top, rowTop), b = Math.min(bottom, rowBottom);
            if (b <= t) return;
            float v = Math.min(2 * dp, Math.max(0, (b - t - 36 * dp) / 2));
            float pillRadius = Math.min(22, Math.max(8, d.radius)) * dp;
            RectF[] pieces = splitBounds(left, right, t + v, b - v, dp, avatarX, rtl);
            if (pieces == null) {
                rounded(c, paint, new RectF(left + inset, t + v, right - inset, b - v), pillRadius, dp, d, color, surface, accent);
            } else {
                rounded(c, paint, pieces[0], 22 * dp, dp, d, color, surface, accent);
                rounded(c, paint, pieces[1], pillRadius, dp, d, color, surface, accent);
            }
            return;
        }

        if (d.style == SOLID || d.style == FLOATING) {
            if (d.style == SOLID) {
                rounded(c, paint, new RectF(left, top, right, bottom), 0, dp, d, color, surface, accent);
            } else {
                float vertical = Math.min(CAPSULE_VERTICAL_DP * dp, Math.max(0, (rowBottom - rowTop - 36 * dp) / 2));
                rounded(c, paint, new RectF(left + inset, Math.max(top, rowTop + vertical), right - inset, Math.min(bottom, rowBottom - vertical)),
                        Math.min(d.radius, 22) * dp, dp, d, color, surface, accent);
            }
        } else if (d.style == GRADIENT) {
            paintFill(c, paint, dp, new RectF(left, top, right, bottom), 0, d, color, surface, accent);
        } else if (d.style == EDITORIAL) {
            RectF line = editorialBounds(left, right, Math.max(top, rowTop), Math.min(bottom, rowBottom), dp, d);
            paintFill(c, paint, dp, line, Math.max(0, line.height() / 2), d, color, surface, accent);
        }
    }

    public static float profileShift(int style, float dp) { return style == PILLS ? 7 * dp : 0; }

    private static final class HeaderDrawable extends Drawable {
        final Design design;
        final int surface, accent;
        final float dp;
        final WeakReference<View> row;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int faceId;
        final int[] faceLocation = new int[2], barLocation = new int[2];

        HeaderDrawable(View row, Design design, int surface, int accent, float dp) {
            faceId = id(row, "faceheader_image");
            this.row = new WeakReference<>(row);
            this.design = design;
            this.surface = surface;
            this.accent = accent;
            this.dp = dp;
        }

        @Override public void draw(Canvas c) {
            View v = row.get();
            if (v == null) return;
            android.graphics.Rect b = getBounds();
            float center = b.left;
            boolean rtl = false;
            if ((design.style == PILLS || design.style == SEGMENTED || design.style == HORIZON)
                    && faceId != 0 && v.getParent() instanceof View) {
                View face = v.findViewById(faceId);
                if (face != null && face.isShown() && face.getWidth() > 0) {
                    face.getLocationInWindow(faceLocation);
                    ((View) v.getParent()).getLocationInWindow(barLocation);
                    center = b.left + faceLocation[0] - barLocation[0] + face.getWidth() * v.getScaleX() / 2f;
                    rtl = center > b.left + b.width() / 2f;
                }
            }
            drawAligned(c, paint, b.left, b.top, b.right, b.bottom, b.top + v.getTop(), b.top + v.getBottom(),
                    dp, design, surface, accent, center, rtl);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Called from the main activity's background setup; never attaches without an image. */
    static void install(View root) {
        if (watches.containsKey(root)) return;
        Watch watch = new Watch(root);
        watches.put(root, watch);
        root.addOnAttachStateChangeListener(watch);
        if (root.isAttachedToWindow()) watch.onViewAttachedToWindow(root);
    }

    @SuppressLint("DiscouragedApi")
    private static int id(View root, String name) {
        return root.getResources().getIdentifier(name, "id", root.getContext().getPackageName());
    }

    static View findHeader(View root, int bar, int filters, int chips, int feed) {
        if (bar == 0 || filters == 0 || chips == 0 || feed == 0) return null;
        View candidate = root.findViewById(bar);
        if (candidate == null || !candidate.isShown() || !(candidate.getParent() instanceof ViewGroup)) return null;
        if (!APP_BAR.equals(candidate.getClass().getName())) return null;
        View filter = candidate.findViewById(filters);
        View sibling = ((ViewGroup) candidate.getParent()).findViewById(feed);
        return filter != null && filter.findViewById(chips) != null && sibling != null
                && sibling.getParent() == candidate.getParent() ? candidate : null;
    }

    static void clearBackground(View view) {
        Drawable bg = view.getBackground();
        if (bg == null) return;
        int l = view.getPaddingLeft(), t = view.getPaddingTop(), r = view.getPaddingRight(), b = view.getPaddingBottom();
        view.setBackground(null);
        if (view.getPaddingLeft() != l || view.getPaddingTop() != t || view.getPaddingRight() != r || view.getPaddingBottom() != b) {
            view.setPadding(l, t, r, b);
        }
    }

    private static void clearShadowColors(View view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (view.getOutlineAmbientShadowColor() != Color.TRANSPARENT) {
                view.setOutlineAmbientShadowColor(Color.TRANSPARENT);
            }
            if (view.getOutlineSpotShadowColor() != Color.TRANSPARENT) {
                view.setOutlineSpotShadowColor(Color.TRANSPARENT);
            }
        }
    }

    static void clearSurface(View header, View gradient) {
        clearBackground(header);
        clearShadowColors(header);
        if (gradient != null) clearBackground(gradient);
    }

    private static final class Watch implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnPreDrawListener {
        private final WeakReference<View> root;
        private WeakReference<View> header = new WeakReference<>(null);
        private final int bar, filters, chips, feed, gradient;
        private final Design design;
        private final int surface, accent;
        private WeakReference<View> fittedRow = new WeakReference<>(null);
        private WeakReference<View> shiftedFace = new WeakReference<>(null);
        private float originalX, shiftedX;
        private int baseWidth, appliedWidth;
        private float baseScaleX, baseScaleY, baseTranslationX, basePivotX, basePivotY;
        private boolean baseClipChildren;
        private HeaderDrawable decoration;
        private ViewTreeObserver observer;

        Watch(View root) {
            this.root = new WeakReference<>(root);
            Context c = root.getContext();
            design = load(c);
            Map<String, Integer> colors = ThemeRuntime.roleColors(c, ThemeState.load(c));
            surface = colors.getOrDefault("card", 0xff282828);
            accent = colors.getOrDefault("button", 0xff1ed760);
            bar = id(root, "app_bar");
            filters = id(root, "filters_container");
            chips = id(root, "filter_chips_container");
            feed = id(root, "funkis_subfeed_framelayout");
            gradient = id(root, "gradient");
        }

        private void releaseFace() {
            View f = shiftedFace.get();
            if (f != null && f.getTranslationX() == shiftedX) f.setTranslationX(originalX);
            shiftedFace.clear();
        }

        private void alignFace(View row) {
            if (design.style != PILLS || decoration == null || decoration.faceId == 0) return;
            View f = row.findViewById(decoration.faceId);
            if (f != shiftedFace.get()) {
                releaseFace();
                if (f != null) {
                    shiftedFace = new WeakReference<>(f);
                    originalX = f.getTranslationX();
                }
            }
            if (f == null || row.getWidth() <= 0) return;
            shiftedX = originalX + (row.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? 1 : -1) * profileShift(PILLS, decoration.dp);
            if (f.getTranslationX() != shiftedX) f.setTranslationX(shiftedX);
        }

        private void applyChipEdgeFade(View row) {
            if (chips == 0) return;
            View chipGroup = row.findViewById(chips);
            if (chipGroup == null) return;
            int fadePx = Math.round(10 * row.getResources().getDisplayMetrics().density);
            applyFadeIfScrollable(chipGroup, fadePx);
            if (chipGroup instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) chipGroup;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    applyFadeIfScrollable(vg.getChildAt(i), fadePx);
                }
            }
        }

        private static void applyFadeIfScrollable(View v, int fadePx) {
            if (v != null && (v.canScrollHorizontally(1) || v.canScrollHorizontally(-1))) {
                if (!v.isHorizontalFadingEdgeEnabled()) {
                    v.setHorizontalFadingEdgeEnabled(true);
                    v.setFadingEdgeLength(fadePx);
                }
            }
        }

        @Override public void onViewAttachedToWindow(View v) {
            if (observer != null && observer.isAlive()) return;
            observer = v.getViewTreeObserver();
            observer.addOnGlobalLayoutListener(this);
            observer.addOnPreDrawListener(this);
            onGlobalLayout();
        }

        @Override public void onViewDetachedFromWindow(View v) {
            if (observer != null && observer.isAlive()) {
                observer.removeOnGlobalLayoutListener(this);
                observer.removeOnPreDrawListener(this);
            }
            observer = null;
            restoreRow();
            header.clear();
            decoration = null;
        }

        private void restoreRow() {
            releaseFace();
            View old = fittedRow.get();
            if (old != null) {
                ViewGroup.LayoutParams lp = old.getLayoutParams();
                if (lp != null && lp.width == appliedWidth) {
                    lp.width = baseWidth;
                    old.setLayoutParams(lp);
                }
                old.setScaleX(baseScaleX);
                old.setScaleY(baseScaleY);
                old.setTranslationX(baseTranslationX);
                old.setPivotX(basePivotX);
                old.setPivotY(basePivotY);
                if (old instanceof ViewGroup) ((ViewGroup) old).setClipChildren(baseClipChildren);
            }
            fittedRow.clear();
            appliedWidth = 0;
        }

        private RowGeometry geometry(View barView, View row) {
            return rowGeometry(barView.getWidth(), row.getResources().getDisplayMetrics().density,
                    row.getResources().getConfiguration().fontScale, design);
        }

        @Override public void onGlobalLayout() {
            View v = root.get();
            if (v == null) return;
            View found = findHeader(v, bar, filters, chips, feed);
            if (found != header.get()) {
                restoreRow();
                decoration = null;
            }
            header = new WeakReference<>(found);
            if (found == null || found.getWidth() <= 0) return;
            View row = found.findViewById(filters);
            if (row == null || row.getParent() != found || row.getLayoutParams() == null) return;
            if (row != fittedRow.get()) {
                restoreRow();
                fittedRow = new WeakReference<>(row);
                baseWidth = row.getLayoutParams().width;
                baseScaleX = row.getScaleX();
                baseScaleY = row.getScaleY();
                baseTranslationX = row.getTranslationX();
                basePivotX = row.getPivotX();
                basePivotY = row.getPivotY();
                if (row instanceof ViewGroup) baseClipChildren = ((ViewGroup) row).getClipChildren();
                decoration = null;
            }
            RowGeometry g = geometry(found, row);
            appliedWidth = g.layoutWidth;
            ViewGroup.LayoutParams lp = row.getLayoutParams();
            if (lp.width != appliedWidth) {
                lp.width = appliedWidth;
                row.setLayoutParams(lp);
            }
            if (row instanceof ViewGroup) ((ViewGroup) row).setClipChildren(true);
            applyChipEdgeFade(row);
        }

        private void fitRow(View barView, View row) {
            if (row != fittedRow.get() || row.getWidth() <= 0 || row.getHeight() <= 0) return;
            RowGeometry g = geometry(barView, row);
            float scale = Math.min(1f, g.viewportWidth / (float) row.getWidth());
            float x = g.inset + (g.viewportWidth - row.getWidth() * scale) / 2f - row.getLeft();
            row.setPivotX(0);
            row.setPivotY(row.getHeight() / 2f);
            row.setScaleX(scale);
            row.setScaleY(scale);
            row.setTranslationX(x);
        }

        @Override public boolean onPreDraw() {
            View v = header.get();
            if (v != null && v.isAttachedToWindow() && v.isShown()) {
                View g = gradient == 0 ? null : v.findViewById(gradient);
                View row = v.findViewById(filters);
                if (row == null || row.getParent() != v) return true;
                fitRow(v, row);
                if (design.style == CLEAR) {
                    clearSurface(v, g);
                } else if (design.style != ORIGINAL) {
                    if (decoration == null || decoration.row.get() != row)
                        decoration = new HeaderDrawable(row, design, surface, accent, v.getResources().getDisplayMetrics().density);
                    alignFace(row);
                    if (v.getBackground() != decoration) {
                        int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
                        v.setBackground(decoration);
                        if (v.getPaddingLeft() != l || v.getPaddingTop() != t || v.getPaddingRight() != r || v.getPaddingBottom() != b)
                            v.setPadding(l, t, r, b);
                    }
                    clearShadowColors(v);
                    if (g != null) clearBackground(g);
                }
            }
            return true;
        }
    }
}