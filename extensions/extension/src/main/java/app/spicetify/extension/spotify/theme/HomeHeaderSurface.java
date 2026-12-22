package app.spicetify.extension.spotify.theme;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONObject;
import org.json.JSONException;

/** Targets only the Home filter bar identified by the device layout report. */
public final class HomeHeaderSurface {
    private static final String PREF = "home_header_transparent";
    private static final String APP_BAR = "com.google.android.material.appbar.AppBarLayout";
    // Keys are weak; listeners hold only weak references to their root and header.
    private static final WeakHashMap<View, Watch> watches = new WeakHashMap<>();
    private HomeHeaderSurface() {}

    // Keep the persisted IDs 0–4 stable; append Solid to avoid migrating existing designs.
    public static final int NATIVE = 0, ORIGINAL = NATIVE, CLEAR = 1, FLOATING = 2, GRADIENT = 3, EDITORIAL = 4, SOLID = 5, PILLS = 6, UNDERLINE = 7, COMPACT = 8, PANEL=9, RAILS=10, CAPS=11, LAST_STYLE = CAPS;
    // Index zero is reserved for legacy IDs, not offered in the editor.
    public static final String[] STYLE_NAMES = {"Retired", "Clear", "Floating capsule", "Soft gradient", "Editorial line", "Solid", "Floating Pills", "Equalizer", "Liquid Ribbon", "Vinyl Orbit", "Stereo Wave", "Tape Glitch"};
    public static final String[] COLOR_NAMES = {"Theme", "Black", "White", "Theme accent", "Custom HEX"};
    // Preserve direction IDs 0–4 from previously saved designs.
    public static final String[] DIRECTIONS = {"Top to bottom", "Bottom to top", "Left to right", "Right to left",
            "Top left to bottom right", "Bottom right to top left", "Top right to bottom left", "Bottom left to top right", "Custom angle"};
    public static final int LINEAR_GRADIENT=0, REFLECTED_GRADIENT=1, RADIAL_GRADIENT=2, SPLIT_GRADIENT=3;
    public static final String[] GRADIENT_MODES={"Linear", "Reflected / satin", "Radial glow", "Soft split", "Ripple", "Color bands", "Halo rings"};
    public static final String[] GLOW_ORIGINS={"Center","Top","Bottom","Left","Right","Top left","Top right","Bottom left","Bottom right"};
    public static final String[] PALETTE_NAMES={"Orchid noir","Violet chrome","Rose quartz","Pearl","Burnt sunset","Acid lime","Aqua glass","Copper","Ink & silver","Prism",
            "Disco sunrise",
            "Lilac foil",
            "Opal milk",
            "Magenta vinyl",
            "Mint laser",
            "Solar flare",
            "Velvet curtain",
            "Violet alloy",
            "Peach sorbet",
            "Candy rave",
            "Ice mint",
            "Soft graphite",
            "Rose mirror",
            "Tangerine dream",
            "Plum blush",
            "Amber smoke",
            "Jade silk",
            "Laser orchid",
            "Dusty lilac",
            "Espresso",
            "Cherry cola",
            "Acid press",
            "Pearl shell",
            "Blacklight",
            "VHS tracking",
            "Laserdisc",
            "Dreamcast",
            "After hours",
            "Miami tape",
            "Magnetic violet",
            "Acid house",
            "Bubblegum CRT",
            "Pink static",
            "Citrus club",
            "Amethyst ice",
            "MiniDisc",
            "Liquid platinum",
            "Champagne satin",
            "Black pearl",
            "Malachite",
            "Pink opal",
            "Coral reef",
            "Tiger eye",
            "Moonstone",
            "Plum velvet",
            "Boudoir",
            "Powder compact",
            "Rosewood",
            "Aubergine",
            "Burnt film",
            "Sepia print",
            "Desert dusk",
            "Papaya ice",
            "Pistachio",
            "Negative print",
            "Ultraviolet",
            "Green room",
            "Cherry laser",
            "Orchid haze",
            "Poolside",
            "Sunset drive",
            "Red corridor",
            "Sugar glass",
            "Carbon paper"};
    private static final int[][] PALETTES={
            {0xff261337,0xff9b58c9,0xff48194f},{0xff312347,0xffc5b2e9,0xff5d428e},
            {0xff5d253c,0xffefb1c8,0xffa95c82},{0xff756b72,0xfff2e6dc,0xffaba0b6},
            {0xff542055,0xffd35d64,0xfff3b279},{0xff142d23,0xffb1db50,0xff347d65},
            {0xff19454b,0xff9fe1db,0xff317d91},{0xff381d1b,0xffd5a176,0xff925740},
            {0xff18191d,0xffa4a9b7,0xff333746},{0xffdc638d,0xfffae193,0xff73b6de},
            {0xffC0494B,0xffFAC424,0xff63DECE,0xff9835A7},
            {0xff381545,0xffA576EA,0xffFFE9FF,0xff9B74CF,0xff513064},
            {0xffF6CBC4,0xffFFF6DF,0xffA8F3E0,0xffC3AFFB,0xffECA7D9},
            {0xff190E1D,0xffA61569,0xffF94599,0xff431337},
            {0xff07342E,0xff1CE7AB,0xffE7FF92,0xff3FCE9F,0xff234B3C},
            {0xff5F101D,0xffFF4433,0xffFFA120,0xffFFF7A4},
            {0xff260710,0xff971237,0xffDF3761,0xff6B0E2C,0xff230513},
            {0xff292533,0xffB1A8CB,0xffFFFCF8,0xff806C9C,0xff34273D},
            {0xffFF8179,0xffFFB884,0xffFFEBCD},
            {0xff8D26DB,0xffF844B2,0xffFF8B6A,0xffF6FF75,0xff5EFADC},
            {0xff247070,0xff93F3E5,0xffF4FFFC,0xff94B0CF},
            {0xff0E1010,0xff56565F,0xffAAA9B1,0xff393941,0xff17161A},
            {0xff6F394A,0xffDCA1AF,0xffFFF5E6,0xffE795A5,0xff99415E},
            {0xffF95C16,0xffFFB630,0xffFFE789,0xffDE458A},
            {0xff331234,0xff713263,0xffC67DB4,0xffF6CEDA},
            {0xff19130F,0xff604026,0xffD59540,0xffFBCB77,0xff42221A},
            {0xff10342A,0xff2B9271,0xffAAE4AC,0xff4B8269},
            {0xff35134F,0xffC635F6,0xffF999FF,0xff31F5DC},
            {0xff59485A,0xffAC8DB8,0xffD8C3DB},
            {0xff1F1210,0xff774638,0xffC29579,0xffF7DEC0},
            {0xff210A12,0xffB71B3F,0xffF75D62,0xff450E20},
            {0xff18191B,0xff828582,0xffE4FF0E,0xff32392C},
            {0xff976775,0xffF2AC9B,0xffFCE8CD,0xffC9DBFF,0xffBE91CD},
            {0xff130D18,0xff5D1699,0xffDA48EE,0xff8C37E1,0xff221129},
            {0xff281A34,0xffE13696,0xffFC7553,0xff86DACC,0xff57406C},
            {0xff493E51,0xffC6ABEB,0xffE5FFF7,0xffFFBCDC,0xff68577A},
            {0xffF04317,0xffFF954F,0xffFFF9DA,0xff90D6DD},
            {0xff161019,0xff802153,0xffE55074,0xffA93296,0xff341937},
            {0xff5D1BAB,0xffF0499D,0xffFFC466,0xff37E9D2},
            {0xff24102F,0xff7D36C9,0xffC798FF,0xff9D2B93,0xff381342},
            {0xff151513,0xff867F21,0xffFBFF00,0xffE9FF89,0xff1B6728},
            {0xffF876B9,0xffFFC7E3,0xffE5CBFF,0xffAAF5EF},
            {0xff30192B,0xffFF2383,0xffFFDEEF,0xffFF4E6C,0xff6E1C46},
            {0xff357442,0xffBAF541,0xffF3F878,0xffFF9422},
            {0xff573772,0xffB99BE2,0xffE4EEFF,0xff98CCD3,0xff8160BC},
            {0xff343038,0xff929091,0xffEAF0EA,0xffAEB2CD,0xff604893},
            {0xff3F353D,0xffF9E0D8,0xffFFFFFF,0xff99A6AC,0xff4F5158},
            {0xff865849,0xffDFAC84,0xffFFF5CA,0xffE5B88D,0xff8A5240},
            {0xff120F17,0xff524557,0xffB0A9BB,0xff787784,0xff221D25},
            {0xff092C29,0xff257351,0xff81E5B7,0xff21836C,0xff122B22},
            {0xffB57391,0xffF6BEC6,0xffFEEADF,0xffE7C5FF},
            {0xff045D62,0xff50CBB1,0xffFCE2B3,0xffFF7458},
            {0xff30160C,0xffB1501B,0xffFEC960,0xffE88C2B,0xff622818},
            {0xffA4ABB4,0xffD8E4EE,0xffFCF5DF,0xffF6C0DF,0xffB7A8D5},
            {0xff1D0E26,0xff511450,0xffAF3B79,0xff772A66,0xff1F1129},
            {0xff632739,0xffA44F72,0xffE6A593,0xffEBC7A5},
            {0xff875C67,0xffC38994,0xffF4CBB7,0xffF7E4D0},
            {0xff2C1416,0xff81373E,0xffCE856B,0xff543036},
            {0xff291D2F,0xff5D385F,0xff916692},
            {0xff290D15,0xff9F3021,0xffFF612C,0xffFFC359,0xffFFF0A0},
            {0xff312A24,0xffA88767,0xffE2D0AE,0xff806648},
            {0xff75304E,0xffE67863,0xffFEBA72,0xffDF8E8A,0xff854D86},
            {0xffFF753A,0xffFFB455,0xffFFF4BB,0xff92EDCD},
            {0xff617750,0xffA3BC7F,0xffE9E6A5,0xffFDF6E5},
            {0xffFFEAC4,0xffC38BCD,0xff5D2990,0xff1D102B},
            {0xff160C21,0xff5620BE,0xffC53DF0,0xffFEA9FF,0xff6B1595},
            {0xff171F18,0xff3D624C,0xff8FBC82,0xffC3D9B7},
            {0xff28070E,0xffF4153C,0xffFF9DAB,0xffE50052,0xff3C071E},
            {0xff553460,0xff9D65B7,0xffD6B6F6,0xffF7D0E3},
            {0xff035D71,0xff12BEB5,0xff8BFFD9,0xffFFF0A4},
            {0xff592070,0xffD03281,0xffFF6749,0xffFFBD67,0xff9FF1C2},
            {0xff170908,0xff7F0611,0xffFC2418,0xff980B0F,0xff250506},
            {0xffE3AFC2,0xffF9EAFB,0xffBCE1F4,0xffE9FCD7},
            {0xff141414,0xff3F3B40,0xff80777F,0xff39343B}};

    public static final int RIPPLE=4, BANDS=5, RINGS=6, CUSTOM_ANGLE=8;
    public static final int OPACITY=0, INSET=1, RADIUS=2, SPACING=3, VERTICAL=4, COLOR_CHOICE=5,
            CUSTOM_COLOR=6, OUTLINE=7, BORDER_COLOR=8, BORDER_OPACITY=9, BORDER_WIDTH=10,
            END_COLOR=11, END_OPACITY=12, DIRECTION=13, MIDPOINT=14, LINE_WIDTH=15, BORDER_CHOICE=16, END_CHOICE=17,
            FILL_GRADIENT=18, GRADIENT_MODE=19, MIDDLE_ENABLED=20, MIDDLE_CHOICE=21, MIDDLE_COLOR=22,
            MIDDLE_OPACITY=23, GLOW_ORIGIN=24, OUTLINE_GRADIENT=25, BORDER_END_CHOICE=26, BORDER_END_COLOR=27,
            BORDER_END_OPACITY=28, BORDER_DIRECTION=29,
            ANGLE=30, EDGE_ANGLE=31, EXTRA=32, EARLY_CHOICE=33, EARLY_COLOR=34, EARLY_ALPHA=35, LATE_CHOICE=36, LATE_COLOR=37, LATE_ALPHA=38, GLOW=39, GLOW_CHOICE=40, GLOW_COLOR=41, GLOW_POWER=42, GLOW_SIZE=43,
            LIGHT_MODE=44, LIGHT_MID_CHOICE=45, LIGHT_MID=46, LIGHT_END_CHOICE=47, LIGHT_END=48, LIGHT_DIRECTION=49, LIGHT_ANGLE=50, LIGHT_BALANCE=51, EQ_HEIGHT=52, EQ_PATTERN=53, EQ_SPEED=54, EQ_PITCH=55;
    public static final String[] LIGHT_MODES={"Solid","Two colors","Three colors","Follow fill gradient"};
    public static final String[] EQ_PATTERNS={"Classic","Rolling wave","Center peak","Stereo peaks"};
    public static final String[] EQ_SPEEDS={"Still","Slow","Groove","Fast"};
    private static final int LEGACY_FIELD_COUNT=18;
    private static final String[] KEYS = {"opacity", "inset", "radius", "spacing", "vertical_inset", "color_choice", "custom_color",
            "outline_int", "border_color", "border_opacity", "border_width", "end_color", "end_opacity", "direction", "midpoint", "line_width", "border_choice", "end_choice",
            "fill_gradient","gradient_mode","middle_enabled","middle_choice","middle_color","middle_opacity","glow_origin",
            "outline_gradient","border_end_choice","border_end_color","border_end_opacity","border_direction",
            "angle","edge_angle","extra","early_choice","early_color","early_alpha","late_choice","late_color","late_alpha","glow","glow_choice","glow_color","glow_power","glow_size",
            "light_mode","light_mid_choice","light_mid","light_end_choice","light_end","light_direction","light_angle","light_balance","eq_height","eq_pattern","eq_speed","eq_pitch"};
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
            this(style, new int[]{opacity, inset, radius, spacing, verticalInset, colorChoice, 0xffb68de8,
                    outline ? 1 : 0, 0xffe5c9ff, Math.round(clamp(opacity,0,100)*.75f), 2,
                    0xff30192f, style==GRADIENT ? 0 : clamp(opacity,0,100), style==GRADIENT ? 0 : 2, 50, 2, 3, style==GRADIENT ? 0 : 4,
                    0, LINEAR_GRADIENT, 0, 4, 0xffad86d7, 65, 0,
                    0, 4, 0xff936cca, 75, 2,
                    0,0,0,4,0xfffc83ac,65,4,0xff7fe0db,65,0,4,0xffbf88ff,55,5,
                    0,4,0xffff70ce,4,0xff6dfbf4,2,0,50,6,0,0,5});
        }
        private Design(int style, int[] input) {
            this.style = validStyle(style);
            values = input.clone();
            opacity = values[OPACITY] = clamp(values[OPACITY],0,100);
            inset = values[INSET] = clamp(values[INSET],0,20);
            radius = values[RADIUS] = clamp(values[RADIUS],0,32);
            spacing = values[SPACING] = clamp(values[SPACING],0,12);
            verticalInset = values[VERTICAL] = clamp(values[VERTICAL],0,6);
            colorChoice = values[COLOR_CHOICE] = clamp(values[COLOR_CHOICE],0,4);
            customColor = values[CUSTOM_COLOR] |= 0xff000000;
            outline = (values[OUTLINE] = clamp(values[OUTLINE],0,1)) == 1;
            borderColor = values[BORDER_COLOR] |= 0xff000000;
            borderOpacity = values[BORDER_OPACITY] = clamp(values[BORDER_OPACITY],0,100);
            borderWidth = values[BORDER_WIDTH] = clamp(values[BORDER_WIDTH],0,8);
            endColor = values[END_COLOR] |= 0xff000000;
            endOpacity = values[END_OPACITY] = clamp(values[END_OPACITY],0,100);
            direction = values[DIRECTION] = clamp(values[DIRECTION],0,DIRECTIONS.length-1);
            midpoint = values[MIDPOINT] = clamp(values[MIDPOINT],5,95);
            lineWidth = values[LINE_WIDTH] = clamp(values[LINE_WIDTH],1,8);
            borderChoice = values[BORDER_CHOICE] = clamp(values[BORDER_CHOICE],0,4);
            endChoice = values[END_CHOICE] = clamp(values[END_CHOICE],0,4);
            fillGradient = (values[FILL_GRADIENT] = clamp(values[FILL_GRADIENT],0,1)) == 1;
            gradientMode = values[GRADIENT_MODE] = clamp(values[GRADIENT_MODE],0,GRADIENT_MODES.length-1);
            middleEnabled = (values[MIDDLE_ENABLED] = clamp(values[MIDDLE_ENABLED],0,1)) == 1;
            middleChoice = values[MIDDLE_CHOICE] = clamp(values[MIDDLE_CHOICE],0,4);
            middleColor = values[MIDDLE_COLOR] |= 0xff000000;
            middleOpacity = values[MIDDLE_OPACITY] = clamp(values[MIDDLE_OPACITY],0,100);
            glowOrigin = values[GLOW_ORIGIN] = clamp(values[GLOW_ORIGIN],0,GLOW_ORIGINS.length-1);
            outlineGradient = (values[OUTLINE_GRADIENT] = clamp(values[OUTLINE_GRADIENT],0,1)) == 1;
            borderEndChoice = values[BORDER_END_CHOICE] = clamp(values[BORDER_END_CHOICE],0,4);
            borderEndColor = values[BORDER_END_COLOR] |= 0xff000000;
            borderEndOpacity = values[BORDER_END_OPACITY] = clamp(values[BORDER_END_OPACITY],0,100);
            borderDirection = values[BORDER_DIRECTION] = clamp(values[BORDER_DIRECTION],0,DIRECTIONS.length-1);
            values[ANGLE]=clamp(values[ANGLE],0,359);
            values[EDGE_ANGLE]=clamp(values[EDGE_ANGLE],0,359);
            values[EXTRA]=clamp(values[EXTRA],0,2);
            values[EARLY_CHOICE]=clamp(values[EARLY_CHOICE],0,4);
            values[EARLY_COLOR] |= 0xff000000;
            values[EARLY_ALPHA]=clamp(values[EARLY_ALPHA],0,100);
            values[LATE_CHOICE]=clamp(values[LATE_CHOICE],0,4);
            values[LATE_COLOR] |= 0xff000000;
            values[LATE_ALPHA]=clamp(values[LATE_ALPHA],0,100);
            values[GLOW]=clamp(values[GLOW],0,1);
            values[GLOW_CHOICE]=clamp(values[GLOW_CHOICE],0,4);
            values[GLOW_COLOR] |= 0xff000000;
            values[GLOW_POWER]=clamp(values[GLOW_POWER],0,100);
            values[GLOW_SIZE]=clamp(values[GLOW_SIZE],1,10);
            values[LIGHT_MODE]=clamp(values[LIGHT_MODE],0,3);
            values[LIGHT_MID_CHOICE]=clamp(values[LIGHT_MID_CHOICE],0,4);
            values[LIGHT_MID] |= 0xff000000;
            values[LIGHT_END_CHOICE]=clamp(values[LIGHT_END_CHOICE],0,4);
            values[LIGHT_END] |= 0xff000000;
            values[LIGHT_DIRECTION]=clamp(values[LIGHT_DIRECTION],0,8);
            values[LIGHT_ANGLE]=clamp(values[LIGHT_ANGLE],0,359);
            values[LIGHT_BALANCE]=clamp(values[LIGHT_BALANCE],5,95);
            values[EQ_HEIGHT]=clamp(values[EQ_HEIGHT],4,24);
            values[EQ_PATTERN]=clamp(values[EQ_PATTERN],0,3);
            values[EQ_SPEED]=clamp(values[EQ_SPEED],0,3);
            values[EQ_PITCH]=clamp(values[EQ_PITCH],3,10);
        }
        public int value(int field) { return values[field]; }
        public boolean radial() { return gradientMode==RADIAL_GRADIENT || gradientMode==RINGS; }
        public boolean usesGradient() { return style != CLEAR && (style == GRADIENT || fillGradient); }
        public Design with(int field, int value) {
            int[] copy = values.clone(); copy[field] = value; return new Design(style, copy);
        }
    }
    private static int validStyle(int style) { return style >= CLEAR && style <= LAST_STYLE ? style : CLEAR; }
    private static int clamp(int n, int lo, int hi) { return Math.max(lo, Math.min(hi, n)); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE); }
    public static Design defaults(int style) {
        if (style==PANEL) return new Design(style,52,8,10,0,true,2);
        if (style==RAILS || style==CAPS) return new Design(style,85,0,0,0,false,0,3).with(LINE_WIDTH,style==CAPS?4:2).with(DIRECTION,style==CAPS?0:2);
        if (style == PILLS) return new Design(style, 48, 8, 22, 0, true, 2);
        if (style == UNDERLINE) return new Design(style, 90, 0, 0, 0, false, 0).with(LINE_WIDTH,3);
        if (style == COMPACT) return new Design(style, 62, 0, 0, 0, false, 0);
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
            for (int i=0;i<KEYS.length;i++) v[i] = p.getInt(prefix + KEYS[i], v[i]);
            // 1.5 never consulted gradient stops outside the Gradient style. Initialize
            // those unused fields once, only for old slots, to a visible optional fill.
            if (style != GRADIENT && !p.contains(prefix + KEYS[FILL_GRADIENT])) {
                v[END_CHOICE]=4; v[END_OPACITY]=v[OPACITY]; v[DIRECTION]=2;
            }
            return new Design(style,v);
        }
        // Only the last actually saved style has legacy settings. Never copy it into other slots.
        if (p.getInt("header_style", CLEAR) != style || !p.contains("header_style")) return d;
        return new Design(style, p.getInt("header_opacity", d.opacity), p.getInt("header_inset", d.inset),
                p.getInt("header_radius", d.radius), p.getInt("header_spacing", d.spacing), p.getBoolean("header_outline", d.outline),
                style == EDITORIAL ? 1 : p.getInt("header_vertical_inset", d.verticalInset), p.getInt("header_color_choice", d.colorChoice));
    }
    public static void save(Context c, Design d) { saveAll(c, d, new Design[]{d}); }
    public static void saveAll(Context c, Design selected, Design[] designs) { saveAll(c,selected,designs,null); }
    public static void saveAll(Context c, Design selected, Design[] designs, Map<String,Design> presets) {
        SharedPreferences.Editor e = prefs(c).edit();
        if (presets != null) {
            JSONObject json = new JSONObject();
            try {
                for (Map.Entry<String,Design> entry : presets.entrySet()) json.put(entry.getKey(),encode(entry.getValue()));
                e.putString("header_v3_presets",json.toString());
            } catch (JSONException ex) { throw new IllegalArgumentException("Invalid preset",ex); }
        }
        for (Design d : designs) if (d != null) writeSlot(e,d);
        writeSlot(e,selected);
        // Mirror the selected design in the old keys for rollback to 1.2.
        e.putInt("header_style", selected.style).putInt("header_opacity", selected.opacity)
                .putInt("header_inset", selected.inset).putInt("header_radius", selected.radius).putInt("header_spacing", selected.spacing)
                .putInt("header_vertical_inset", selected.verticalInset).putInt("header_color_choice", Math.min(3,selected.colorChoice))
                .putBoolean("header_outline", selected.outline).putBoolean(PREF,true).apply();
    }
    private static void writeSlot(SharedPreferences.Editor e, Design d) {
        String prefix = "header_v3_" + d.style + "_";
        for (int i=0;i<KEYS.length;i++) e.putInt(prefix+KEYS[i],d.values[i]);
    }
    /** Export only a design, never other app settings or personal information. */
    public static String encode(Design d) {
        JSONObject json = new JSONObject();
        try {
            json.put("format","spicetify-header-1"); json.put("style",d.style);
            for (int i=0;i<KEYS.length;i++) json.put(KEYS[i],d.values[i]);
            return json.toString();
        } catch (JSONException ex) { throw new IllegalArgumentException("Invalid design",ex); }
    }
    public static Design decode(String raw) {
        if (raw == null || raw.length()>4096) throw new IllegalArgumentException("Invalid preset length");
        try {
            JSONObject json = new JSONObject(raw);
            if (!"spicetify-header-1".equals(json.getString("format"))) throw new IllegalArgumentException("Unsupported preset format");
            int style=json.getInt("style");
            if (style<CLEAR||style>LAST_STYLE) throw new IllegalArgumentException("Unsupported header style");
            // Legacy presets require their original fields; new fields fall back to
            // the old appearance. Additive JSON keeps the existing format readable by 1.5.
            int[] v=defaults(style).values.clone();
            for (int i=0;i<KEYS.length;i++) {
                if (i<LEGACY_FIELD_COUNT || json.has(KEYS[i])) v[i]=json.getInt(KEYS[i]);
            }
            if (style != GRADIENT && !json.has(KEYS[FILL_GRADIENT])) {
                v[END_CHOICE]=4; v[END_OPACITY]=v[OPACITY]; v[DIRECTION]=2;
            }
            return new Design(style,v);
        } catch (JSONException ex) { throw new IllegalArgumentException("Invalid preset JSON",ex); }
    }
    public static Map<String,Design> loadPresets(Context c) {
        Map<String,Design> result=new TreeMap<>();
        try {
            JSONObject json=new JSONObject(prefs(c).getString("header_v3_presets","{}"));
            java.util.Iterator<String> names=json.keys();
            while(names.hasNext()) {
                String name=names.next();
                try { if (!name.trim().isEmpty()&&name.length()<=60&&result.size()<50) result.put(name,decode(json.getString(name))); }
                catch (JSONException|IllegalArgumentException ignored) { /* Skip malformed individual entries. */ }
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
        if(d.style==CAPS)return 12;
        if (d.style == FLOATING || d.style == PILLS || d.style==PANEL) return CAPSULE_INSET_DP + 4 + (d.outline && (d.borderOpacity > 0 || (d.outlineGradient && d.borderEndOpacity > 0)) ? (Math.min(d.borderWidth,4)+1)/2 : 0);
        return 4;
    }
    public static final class RowGeometry {
        public final int inset, viewportWidth, layoutWidth;
        public final float scale;
        RowGeometry(int inset, int viewportWidth, int layoutWidth) {
            this.inset=inset; this.viewportWidth=viewportWidth; this.layoutWidth=layoutWidth;
            scale=viewportWidth/(float)layoutWidth;
        }
    }
    /** Fit a modestly wider native row into a safe viewport; never compress beyond 12%. */
    public static RowGeometry rowGeometry(int width, float dp, float fontScale, Design d) {
        int safeWidth=Math.max(1,width);
        int guard=Math.min(Math.round(contentSpacing(d)*dp),Math.max(0,(safeWidth-1)/4));
        int viewport=Math.max(1,safeWidth-2*guard);
        // Larger accessibility text remains unscaled and can scroll naturally.
        // 384dp device: four visible filters end around 382dp, next begins near 390dp.
        // Keep the original scroll container, never mask an end item.
        int logical=fontScale>1.15f ? viewport : Math.max(viewport,Math.min(Math.round(386*dp),(int)Math.floor(viewport/.88f)));
        return new RowGeometry(guard,viewport,logical);
    }
    public static int resolveColor(int choice, int custom, int theme, int accent) {
        switch (choice) { case 1: return Color.BLACK; case 2: return Color.WHITE; case 3: return accent; case 4: return custom; default: return theme; }
    }
    public static int designColor(Design d, int surface, int accent) {
        return resolveColor(d.colorChoice,d.customColor,(d.style == EDITORIAL || d.style == UNDERLINE) ? accent : surface,accent);
    }
    private static int tint(int color, int opacity) { return (color & 0xffffff) | (Math.round(opacity * 255 / 100f) << 24); }
    public static int[] paletteColors(int which) { return PALETTES[clamp(which,0,PALETTES.length-1)].clone(); }
    public static Design applyPalette(Design d,int which) {
        int[] p=paletteColors(which);
        Design result=d.with(FILL_GRADIENT,1).with(COLOR_CHOICE,4).with(CUSTOM_COLOR,p[0])
                .with(EXTRA,p.length-3).with(MIDDLE_ENABLED,1).with(MIDDLE_CHOICE,4)
                .with(MIDDLE_COLOR,p[p.length==3?1:2]).with(MIDDLE_OPACITY,d.opacity)
                .with(END_CHOICE,4).with(END_COLOR,p[p.length-1]).with(END_OPACITY,d.opacity);
        if(p.length>=4) result=result.with(EARLY_CHOICE,4).with(EARLY_COLOR,p[1]).with(EARLY_ALPHA,d.opacity);
        if(p.length==5) result=result.with(LATE_CHOICE,4).with(LATE_COLOR,p[3]).with(LATE_ALPHA,d.opacity);
        return result;
    }

    public static final String[] GRADIENT_PRESETS={
        "Linear · sunrise ↑", "Linear · falling light 24°", "Linear · diagonal 135°",
        "Satin · vertical fold", "Satin · horizontal fold", "Satin · slanted foil",
        "Radial · top light", "Radial · bottom left", "Radial · center bloom",
        "Split · left third", "Split · oblique", "Split · horizon",
        "Ripple · silk", "Ripple · diagonal", "Bands · vertical", "Bands · oblique",
        "Rings · center", "Rings · top right",
        "Linear · mint tilt",
        "Linear · vertical fade",
        "Linear · backlight",
        "Linear · sunrise flare",
        "Satin · fine chrome",
        "Satin · broad pearl",
        "Satin · bevel",
        "Satin · diagonal glass",
        "Radial · profile",
        "Radial · far edge",
        "Radial · footlights",
        "Radial · corner flash",
        "Split · sunset",
        "Split · slash",
        "Split · late cut",
        "Ripple · scanlines",
        "Ripple · liquid metal",
        "Ripple · hologram",
        "Bands · racing stripe",
        "Bands · horizon",
        "Bands · reverse",
        "Rings · vinyl",
        "Rings · eclipse",
        "Rings · echo"
    };
    // Mode, direction, angle, origin and transition point. Never replace colors or glow.
    private static final int[][] EFFECTS={
        {0,1,270,0,42},{0,8,24,0,63},{0,8,135,0,50},
        {1,2,0,0,40},{1,0,90,0,58},{1,8,345,0,31},
        {2,0,0,1,52},{2,0,0,7,65},{2,0,0,0,36},
        {3,2,0,0,33},{3,8,18,0,61},{3,0,90,0,48},
        {4,2,0,0,62},{4,8,330,0,37},{5,2,0,0,50},{5,8,29,0,58},
        {6,0,0,0,50},{6,0,0,6,68},
        {0,8,350,0,34},
        {0,0,90,0,78},
        {0,3,180,0,22},
        {0,8,285,0,42},
        {1,0,90,0,12},
        {1,2,0,0,80},
        {1,8,62,0,25},
        {1,8,155,0,68},
        {2,2,0,3,34},
        {2,2,0,4,70},
        {2,2,0,2,29},
        {2,2,0,5,19},
        {3,1,270,0,28},
        {3,8,325,0,45},
        {3,2,0,0,81},
        {4,0,90,0,33},
        {4,8,12,0,72},
        {4,8,115,0,20},
        {5,8,348,0,25},
        {5,0,90,0,40},
        {5,3,180,0,74},
        {6,2,0,3,32},
        {6,2,0,2,77},
        {6,2,0,8,26}
    };
    public static Design applyGradientPreset(Design d,int index) {
        int[] e=EFFECTS[clamp(index,0,EFFECTS.length-1)];
        return d.with(FILL_GRADIENT,1).with(GRADIENT_MODE,e[0]).with(DIRECTION,e[1])
                .with(ANGLE,e[2]).with(GLOW_ORIGIN,e[3]).with(MIDPOINT,e[4]);
    }
    /** Theme at later stops retains the legacy meaning: inherit the start color. */
    public static int stopColor(Design d,int choice,int custom,int surface,int accent) {
        return resolveColor(choice,custom,designColor(d,surface,accent),accent);
    }
    private static int averageColor(int a,int b) {
        return Color.argb((Color.alpha(a)+Color.alpha(b))/2,(Color.red(a)+Color.red(b))/2,
                (Color.green(a)+Color.green(b))/2,(Color.blue(a)+Color.blue(b))/2);
    }
    static final class GradientStops {
        final int[] colors;
        final float[] positions;
        GradientStops(int[] colors,float[] positions) { this.colors=colors; this.positions=positions; }
    }
    /** Shared stop calculation for preview and real header. All stops strictly ordered. */
    static GradientStops gradientStops(Design d,int surface,int accent) {
        int start=tint(designColor(d,surface,accent),d.opacity);
        int end=tint(stopColor(d,d.endChoice,d.endColor,surface,accent),d.endOpacity);
        int mid=d.middleEnabled ? tint(stopColor(d,d.middleChoice,d.middleColor,surface,accent),d.middleOpacity)
                : averageColor(start,end);
        float p=d.midpoint/100f;
        int extra=d.middleEnabled?d.value(EXTRA):0;
        int early=tint(stopColor(d,d.value(EARLY_CHOICE),d.value(EARLY_COLOR),surface,accent),d.value(EARLY_ALPHA));
        int late=tint(stopColor(d,d.value(LATE_CHOICE),d.value(LATE_COLOR),surface,accent),d.value(LATE_ALPHA));
        int[] colors=extra==2?new int[]{start,early,mid,late,end}:extra==1?new int[]{start,early,mid,end}:new int[]{start,mid,end};
        float[] pos=extra==2?new float[]{0,p/2,p,(1+p)/2,1}:extra==1?new float[]{0,p/2,p,1}:new float[]{0,p,1};
        int n=colors.length;
        if(d.gradientMode==REFLECTED_GRADIENT || d.gradientMode==RIPPLE || d.gradientMode==RINGS) {
            int segments=d.gradientMode==REFLECTED_GRADIENT?2:4;
            int[] out=new int[segments*(n-1)+1]; float[] at=new float[out.length];
            for(int j=0;j<segments;j++) for(int i=0;i<n;i++) {
                boolean rev=(j%2==0)==(d.gradientMode==REFLECTED_GRADIENT);
                int k=j*(n-1)+i, source=rev?n-1-i:i;
                out[k]=colors[source]; at[k]=(j+(rev?1-pos[source]:pos[source]))/segments;
            }
            return new GradientStops(out,at);
        }
        if(d.gradientMode==BANDS) {
            if(!d.middleEnabled) {
                float h=Math.min(.03f,.45f*Math.min(p,1-p));
                return new GradientStops(new int[]{start,start,end,end},new float[]{0,p-h,p+h,1});
            }
            int[] out=new int[n*2]; float[] at=new float[n*2];
            at[2*n-1]=1;
            for(int i=0;i<n;i++){
                out[2*i]=out[2*i+1]=colors[i];
                if(i+1<n) {
                    float gap=pos[i+1]-pos[i];
                    at[2*i+1]=pos[i]+.44f*gap;
                    at[2*i+2]=pos[i]+.56f*gap;
                }
            }
            return new GradientStops(out,at);
        }
        if(d.gradientMode==SPLIT_GRADIENT) {
            float half=Math.min(.10f,Math.min(p,1-p)*.8f);
            int[] out=new int[n+2];float[] at=new float[n+2];
            out[0]=start;out[n+1]=end;at[n+1]=1;
            for(int i=0;i<n;i++){
                out[i+1]=colors[i];
                at[i+1]=pos[i]<=p?p-half+half*pos[i]/p:p+half*(pos[i]-p)/(1-p);
            }
            return new GradientStops(out,at);
        }
        return new GradientStops(colors,pos);
    }
    static float[] angled(RectF r,int degrees) {
        double theta=Math.toRadians(degrees);
        float x=(float)Math.cos(theta),y=(float)Math.sin(theta);
        float h=(Math.abs(x)*r.width()+Math.abs(y)*r.height())*.5f;
        float cx=(r.left+r.right)*.5f,cy=(r.top+r.bottom)*.5f;
        return new float[]{cx-h*x,cy-h*y,cx+h*x,cy+h*y};
    }
    static float[] linearCoordinates(RectF r,int direction) {
        float l=r.left,t=r.top,b=r.bottom,right=r.right;
        // The fixed vertical/horizontal coordinates keep legacy pixels identical.
        switch(direction) {
            case 1:return new float[]{l,b,l,t};
            case 2:return new float[]{l,t,right,t};
            case 3:return new float[]{right,t,l,t};
            case 4:return new float[]{l,t,right,b};
            case 5:return new float[]{right,b,l,t};
            case 6:return new float[]{right,t,l,b};
            case 7:return new float[]{l,b,right,t};
            default:return new float[]{l,t,l,b};
        }
    }
    static float[] glowCenter(int origin) {
        switch(origin) {
            case 1:return new float[]{.5f,0}; case 2:return new float[]{.5f,1};
            case 3:return new float[]{0,.5f}; case 4:return new float[]{1,.5f};
            case 5:return new float[]{0,0}; case 6:return new float[]{1,0};
            case 7:return new float[]{0,1}; case 8:return new float[]{1,1};
            default:return new float[]{.5f,.5f};
        }
    }
    private static Shader linearShader(RectF r,int direction,int angle,int[] colors,float[] positions) {
        float[] xy=direction==CUSTOM_ANGLE?angled(r,angle):linearCoordinates(r,direction);
        return new LinearGradient(xy[0],xy[1],xy[2],xy[3],colors,positions,Shader.TileMode.CLAMP);
    }
    public static Design glowPalette(Design d,int index) {
        int[] p=paletteColors(index);
        return d.with(GLOW,1).with(LIGHT_MODE,2).with(GLOW_CHOICE,4).with(GLOW_COLOR,p[0])
                .with(LIGHT_MID_CHOICE,4).with(LIGHT_MID,p[p.length/2])
                .with(LIGHT_END_CHOICE,4).with(LIGHT_END,p[p.length-1]);
    }
    private static Shader lightShader(RectF r,Design d,int surface,int accent,int first) {
        int mode=d.value(LIGHT_MODE);
        if(mode==0)return null;
        if(mode==3) {
            // Use the fill hue distribution even when the fill itself is transparent.
            int[] v=d.values.clone();
            v[OPACITY]=v[MIDDLE_OPACITY]=v[END_OPACITY]=v[EARLY_ALPHA]=v[LATE_ALPHA]=100;
            return fillShader(r,new Design(d.style,v),surface,accent);
        }
        int end=resolveColor(d.value(LIGHT_END_CHOICE),d.value(LIGHT_END),surface,accent);
        int mid=mode==2?resolveColor(d.value(LIGHT_MID_CHOICE),d.value(LIGHT_MID),surface,accent):averageColor(first,end);
        return linearShader(r,d.value(LIGHT_DIRECTION),d.value(LIGHT_ANGLE),new int[]{first,mid,end},
                new float[]{0,d.value(LIGHT_BALANCE)/100f,1});
    }
    public static Shader fillShader(RectF r,Design d,int surface,int accent) {
        GradientStops stops=gradientStops(d,surface,accent);
        if(!d.radial()) return linearShader(r,d.direction,d.value(ANGLE),stops.colors,stops.positions);
        float[] xy=glowCenter(d.glowOrigin);
        float radius=(float)Math.hypot(Math.max(xy[0],1-xy[0]),Math.max(xy[1],1-xy[1]));
        // Elliptical glow follows the actual surface aspect ratio without changing its bounds.
        RadialGradient gradient=new RadialGradient(xy[0],xy[1],radius,stops.colors,stops.positions,Shader.TileMode.CLAMP);
        Matrix matrix=new Matrix(); matrix.setScale(r.width(),r.height()); matrix.postTranslate(r.left,r.top);
        gradient.setLocalMatrix(matrix);
        return gradient;
    }
    private static void paintFill(Canvas c,Paint paint,float dp,RectF r,float radius,Design d,int color,int surface,int accent) {
        paintShape(c,paint,dp,r,radius,d,color,surface,accent,null);
    }
    private static void paintShape(Canvas c,Paint paint,float dp,RectF r,float radius,Design d,int color,int surface,int accent,Path path) {
        if (r.width()<=0 || r.height()<=0) return;
        paint.setStyle(Paint.Style.FILL); paint.setShader(null);
        if(d.usesGradient()) {
            paint.setColor(Color.WHITE); paint.setShader(fillShader(r,d,surface,accent));
        } else paint.setColor(tint(color,d.opacity));
        if(path==null) c.drawRoundRect(r,radius,radius,paint); else c.drawPath(path,paint);
        paint.setShader(null);
        if(d.value(GLOW)==1 && d.value(GLOW_POWER)>0) {
            Paint.Join previous=paint.getStrokeJoin();
            if(path!=null) paint.setStrokeJoin(Paint.Join.ROUND);
            int light=resolveColor(d.value(GLOW_CHOICE),d.value(GLOW_COLOR),surface,accent);
            Shader lightGradient=lightShader(r,d,surface,accent,light);
            paint.setShader(lightGradient);
            if(lightGradient!=null)light=Color.WHITE;
            paint.setStyle(Paint.Style.STROKE);
            for(int i=6;i>0;i--) {
                paint.setStrokeWidth(dp*d.value(GLOW_SIZE)*i/3f);
                paint.setColor(tint(light,Math.round(d.value(GLOW_POWER)*(7-i)/24f)));
                if(path==null) c.drawRoundRect(r,radius,radius,paint); else c.drawPath(path,paint);
            }
            paint.setShader(null); paint.setStrokeJoin(previous); paint.setStyle(Paint.Style.FILL);
        }
    }
    private static void rounded(Canvas c, Paint paint, RectF r, float radius, float dp, Design d, int color, int surface, int accent) {
        if (r.width() <= 0 || r.height() <= 0) return;
        radius = Math.min(radius, Math.min(r.width(),r.height()) / 2f);
        Path path=null;
        if(d.style==COMPACT) {
            // A continuous ribbon with opposite curves and tapered ends.
            path=new Path();
            float x=r.left,y=r.top,w=r.width(),b=r.bottom,a=r.height()*.22f;
            path.moveTo(x,y+a);
            path.cubicTo(x+w*.32f,y-2*a,x+w*.62f,y+3*a,r.right,y);
            path.lineTo(r.right,b-a);
            path.cubicTo(x+w*.68f,b+2*a,x+w*.38f,b-3*a,x,b);
            path.close();
        }
        paintShape(c,paint,dp,r,radius,d,color,surface,accent,path);
        if (d.outline && d.borderWidth > 0 && (d.borderOpacity > 0 || (d.outlineGradient && d.borderEndOpacity > 0))) {
            float width = Math.min(d.borderWidth, 4) * dp / 2f;
            RectF stroke = new RectF(r); stroke.inset(width/2,width/2);
            if (stroke.width() > 0 && stroke.height() > 0) {
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(width);
                int first=resolveColor(d.borderChoice,d.borderColor,surface,accent);
                if(d.outlineGradient) {
                    int second=resolveColor(d.borderEndChoice,d.borderEndColor,first,accent);
                    paint.setColor(Color.WHITE);
                    paint.setShader(linearShader(stroke,d.borderDirection,d.value(EDGE_ANGLE),
                            new int[]{tint(first,d.borderOpacity),tint(second,d.borderEndOpacity)},new float[]{0,1}));
                } else paint.setColor(tint(first,d.borderOpacity));
                float sr = Math.max(0,radius-width/2); if(path==null) c.drawRoundRect(stroke,sr,sr,paint);
                else c.drawPath(path,paint);
                paint.setShader(null); paint.setStyle(Paint.Style.FILL);
            }
        }
    }
    static RectF editorialBounds(float left,float right,float rowTop,float rowBottom,float dp,Design d) {
        float inset=Math.min(EDITORIAL_INSET_DP*dp,(right-left)/4f);
        float thickness=Math.min(d.lineWidth,4)*dp/2f;
        return new RectF(left+inset,Math.max(rowTop,rowBottom-thickness),right-inset,rowBottom);
    }
    public static void drawDesign(Canvas c, Paint paint, float left, float top, float right, float bottom,
            float rowTop, float rowBottom, float dp, Design d, int surface, int accent) {
        RowGeometry g=rowGeometry(Math.round(right-left),dp,1f,d);
        drawAligned(c,paint,left,top,right,bottom,rowTop,rowBottom,dp,d,surface,accent,left+g.inset+(32*dp-profileShift(d.style,dp))*g.scale,false);
    }
    // avatarX is in header coordinates. Never infer the selected Compose chip.
    static RectF[] splitBounds(float left,float right,float t,float b,float dp,float avatarX,boolean rtl) {
        float r=Math.min(20*dp,(b-t)/2), cy=(t+b)/2;
        float near=rtl ? right-avatarX : avatarX-left;
        if(r<=0 || near<r+2*dp || near>72*dp || right-left-near-r<60*dp) return null;
        float edge=avatarX+(rtl?-1:1)*(r+4*dp);
        return new RectF[]{new RectF(avatarX-r,cy-r,avatarX+r,cy+r),
                new RectF(rtl?left+8*dp:edge,t,rtl?edge:right-8*dp,b)};
    }
    public static void drawAligned(Canvas c, Paint paint, float left, float top, float right, float bottom,
            float rowTop, float rowBottom, float dp, Design d, int surface, int accent,float avatarX,boolean rtl) {
        if (d.style == CLEAR || right <= left || bottom <= top) return;
        float inset = Math.min(CAPSULE_INSET_DP * dp, (right-left)/4f);
        int color = designColor(d,surface,accent);
        paint.setShader(null); paint.setStyle(Paint.Style.FILL);
        if(d.style>=UNDERLINE) {
            float t=Math.max(top,rowTop), b=Math.min(bottom,rowBottom);
            if(b-t<16*dp || right-left<=40*dp || dp<=0)return;
            if(d.style==COMPACT) {
                rounded(c,paint,new RectF(left,t+2*dp,right,b-2*dp),0,dp,d,color,surface,accent);
                return;
            }
            if(d.style==PANEL) {
                if(right-left<80*dp)return;
                float radius=Math.min((b-t)/2-dp,22*dp);
                float center=avatarX;
                if(center<left+radius || center>right-radius)center=rtl?right-40*dp:left+40*dp;
                float cy=(t+b)/2, outer=center+(rtl?-1:1)*(radius+4*dp);
                RectF track=new RectF(rtl?left+inset:outer,cy-9*dp,rtl?outer:right-inset,cy+9*dp);
                rounded(c,paint,track,9*dp,dp,d,color,surface,accent);
                Path grooves=new Path();
                grooves.setFillType(Path.FillType.EVEN_ODD);
                for(int i=0;i<4;i++){
                    float rr=radius-i*1.8f*dp;
                    grooves.addRoundRect(new RectF(center-rr,cy-rr,center+rr,cy+rr),rr,rr,Path.Direction.CW);
                }
                paintShape(c,paint,dp,new RectF(center-radius,cy-radius,center+radius,cy+radius),0,d,color,surface,accent,grooves);
                return;
            }
            float w=Math.min(4,d.lineWidth)*dp/2;
            Path path=new Path();
            RectF box=new RectF(left+16*dp,b-6*dp,right-16*dp,b);
            if(d.style==UNDERLINE) {
                // If a fixed-height host refuses extra space, never grow into the controls.
                box.bottom=Math.min(bottom,b+extraHeight(d)*dp);
                box.top=Math.max(b-6*dp,box.bottom-d.value(EQ_HEIGHT)*dp);
                int n=Math.max(1,Math.round(box.width()/(d.value(EQ_PITCH)*dp)));
                float pitch=box.width()/n;
                int speed=d.value(EQ_SPEED);
                int cycles=d.value(EQ_PATTERN)==0 ? (speed==1?1:speed==2?3:6) : (speed==1?4:speed==2?8:16);
                float phase=motionEnabled(d)?(android.os.SystemClock.uptimeMillis()%12000L)/12000f*cycles*6.2831853f:0;
                for(int i=0;i<n;i++) {
                    float x=box.left+(i+.5f)*pitch, half=Math.min(pitch*.42f,.45f*dp+w*.75f);
                    float height=barLevel(i,n,d.value(EQ_PATTERN),phase)*box.height();
                    path.addRoundRect(new RectF(x-half,box.bottom-height,x+half,box.bottom),half,half,Path.Direction.CW);
                }
            } else if(d.style==RAILS) {
                // Two out-of-phase traces, built as filled strips to share one shader.
                for(int sign:new int[]{-1,1}) {
                    for(int j=0;j<=160;j++) {
                        int k=j<=80?j:160-j;
                        float x=box.left+box.width()*k/80f;
                        float y=b-3*dp+sign*1.9f*dp*(float)(Math.sin(k*.55)*Math.cos(k*.14));
                        if(j==0)path.moveTo(x,y-w/2);else path.lineTo(x,y+(j<=80?-w:w)/2);
                    }
                    path.close();
                }
            } else {
                box=new RectF(left+6*dp,t+dp,right-6*dp,b-dp);
                for(int j=0;j<2;j++)for(int i=0;i<3;i++){
                    float y=j==0?box.top+i*2*dp:box.bottom-i*2*dp-w;
                    for(int k=0;k<9;k++){
                        int seed=(k*13+i*7+j*5)%17;
                        float x=box.left+box.width()*(k+seed*.024f)/9f;
                        path.addRect(new RectF(x,y,x+box.width()*(.18f+.024f*seed)/9f,y+w),Path.Direction.CW);
                    }
                }
            }
            paintShape(c,paint,dp,box,0,d,color,surface,accent,path);
            return;
        }
        if (d.style == PILLS) {
            float t=Math.max(top,rowTop), b=Math.min(bottom,rowBottom);
            if(b<=t) return;
            float v=Math.min(2*dp,Math.max(0,(b-t-36*dp)/2));
            RectF[] pieces=splitBounds(left,right,t+v,b-v,dp,avatarX,rtl);
            if(pieces==null) {
                rounded(c,paint,new RectF(left+inset,t+v,right-inset,b-v),22*dp,dp,d,color,surface,accent);
            } else {
                for(RectF part:pieces) rounded(c,paint,part,22*dp,dp,d,color,surface,accent);
            }
            return;
        }
        if (d.style == SOLID || d.style == FLOATING) {
            if (d.style == SOLID) {
                rounded(c,paint,new RectF(left,top,right,bottom),0,dp,d,color,surface,accent);
            } else {
                float vertical=Math.min(CAPSULE_VERTICAL_DP*dp,Math.max(0,(rowBottom-rowTop-36*dp)/2));
                rounded(c,paint,new RectF(left+inset,Math.max(top,rowTop+vertical),right-inset,Math.min(bottom,rowBottom-vertical)),Math.min(d.radius,22)*dp,dp,d,color,surface,accent);
            }
        } else if (d.style == GRADIENT) {
            paintFill(c,paint,dp,new RectF(left,top,right,bottom),0, d,color,surface,accent);
        } else if (d.style == EDITORIAL) {
            RectF line=editorialBounds(left,right,Math.max(top,rowTop),Math.min(bottom,rowBottom),dp,d);
            paintFill(c,paint,dp,line,Math.max(0,line.height()/2),d,color,surface,accent);
        }
    }

    private static final int[] LEVELS={2,3,5,3,1,2,4,6,4,3,2,1,3,4,2,3,5,6,3};
    public static int extraHeight(Design d) {
        return d.style==UNDERLINE?Math.max(0,d.value(EQ_HEIGHT)-6):0;
    }
    public static boolean motionEnabled(Design d) {
        return d.style==UNDERLINE && d.value(EQ_SPEED)>0 &&
                (Build.VERSION.SDK_INT<26 || android.animation.ValueAnimator.areAnimatorsEnabled());
    }
    static float barLevel(int i,int n,int pattern,float phase) {
        double x=(i+.5)/n;
        double ripple=.5+.5*Math.sin(i*.82+phase)*Math.cos(i*.29-phase);
        if(pattern==1)return (float)(.16+.84*(.5+.5*Math.sin(6*Math.PI*x-phase)));
        if(pattern==2)return (float)(.12+.88*(1-Math.abs(2*x-1))*(.45+.55*ripple));
        if(pattern==3)return (float)(.12+.88*Math.abs(Math.sin(2*Math.PI*x))*(.4+.6*ripple));
        float shift=phase*(LEVELS.length/6.2831853f);
        int step=(int)shift;
        float blend=shift-step;
        return (LEVELS[(i+step)%LEVELS.length]*(1-blend)+LEVELS[(i+step+1)%LEVELS.length]*blend)/6f;
    }
    public static float profileShift(int style,float dp) { return style==PILLS?7*dp:0; }
    private static final class HeaderDrawable extends Drawable {
        final Design design; final int surface, accent; final float dp;
        final WeakReference<View> row; final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Runnable frame=this::invalidateSelf;
        final int faceId;
        final int[] faceLocation=new int[2], barLocation=new int[2];
        HeaderDrawable(View row, Design design, int surface, int accent, float dp) {
            faceId=id(row,"faceheader_image"); this.row = new WeakReference<>(row); this.design = design; this.surface = surface; this.accent = accent; this.dp = dp;
        }
        @Override public void draw(Canvas c) {
            View v = row.get(); if (v == null) return;
            android.graphics.Rect b = getBounds();
            float center=b.left;
            boolean rtl=false;
            if((design.style==PILLS || design.style==PANEL) && faceId!=0 && v.getParent() instanceof View) {
                View face=v.findViewById(faceId);
                if(face!=null && face.isShown() && face.getWidth()>0) {
                    face.getLocationInWindow(faceLocation);
                    ((View)v.getParent()).getLocationInWindow(barLocation);
                    center=b.left+faceLocation[0]-barLocation[0]+face.getWidth()*v.getScaleX()/2f;
                    rtl=center>b.left+b.width()/2f;
                }
            }
            drawAligned(c,paint,b.left,b.top,b.right,b.bottom,b.top+v.getTop(),b.top+v.getBottom(),dp,design,surface,accent,center,rtl);
            if(motionEnabled(design) && v.isShown() && v.getWindowVisibility()==View.VISIBLE && v.isAttachedToWindow()){
                unscheduleSelf(frame);
                scheduleSelf(frame,android.os.SystemClock.uptimeMillis()+50);
            }
        }
        @Override public void setAlpha(int alpha) { } // design owns the surface opacity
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

    @SuppressLint("DiscouragedApi") // IDs belong to Spotify, not the extension.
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
        // Removing the drawable must not change the status-bar inset or filter placement.
        int l = view.getPaddingLeft(), t = view.getPaddingTop(), r = view.getPaddingRight(), b = view.getPaddingBottom();
        view.setBackground(null);
        if (view.getPaddingLeft() != l || view.getPaddingTop() != t || view.getPaddingRight() != r || view.getPaddingBottom() != b) {
            view.setPadding(l, t, r, b);
        }
    }

    /** Colored outline shadows are available from Android 9 (API 28) only. */
    private static void clearShadowColors(View view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (view.getOutlineAmbientShadowColor() != Color.TRANSPARENT) {
                view.setOutlineAmbientShadowColor(Color.TRANSPARENT);
            }
            if (view.getOutlineSpotShadowColor() != Color.TRANSPARENT) {
                view.setOutlineSpotShadowColor(Color.TRANSPARENT);
            }
        }
        // On API 24–27 keep the existing outline behavior rather than alter clipping or Z-order.
    }

    static void clearSurface(View header, View gradient) {
        clearBackground(header);
        // Keep elevation/translationZ for drawing order and sticky filters, but remove both shadow colors.
        clearShadowColors(header);
        if (gradient != null) clearBackground(gradient);
    }

    // The Compose scroll viewport starts underneath the edge of the avatar.
    // Round only this viewport, never the profile, entire row or system bar.
    static android.graphics.Rect chipWindow(int width,int height,float dp,boolean rtl) {
        int start=Math.min(width/5,Math.round(10*dp)),end=Math.min(width/8,Math.round(2*dp));
        int y=Math.max(0,(height-Math.round(36*dp))/2);
        return new android.graphics.Rect(rtl?end:start,y,width-(rtl?start:end),height-y);
    }
    private static final android.view.ViewOutlineProvider CHIP_WINDOW=new android.view.ViewOutlineProvider(){
        @Override public void getOutline(View v,android.graphics.Outline outline){
            if(v.getWidth()<=0 || v.getHeight()<=0)return;
            android.graphics.Rect r=chipWindow(v.getWidth(),v.getHeight(),v.getResources().getDisplayMetrics().density,
                    v.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL);
            outline.setRoundRect(r,Math.min(r.height(),r.width())*.5f);
            outline.setAlpha(0f);
        }
    };
    private static final class Watch implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnPreDrawListener {
        private final WeakReference<View> root;
        private WeakReference<View> header = new WeakReference<>(null);
        private final int bar, filters, chips, feed, gradient;
        private final Design design;
        private final int surface, accent;
        private WeakReference<View> fittedRow = new WeakReference<>(null);
        private WeakReference<View> shiftedFace=new WeakReference<>(null);
        private float originalX, shiftedX;
        private void releaseFace() {
            View f=shiftedFace.get();
            if(f!=null && f.getTranslationX()==shiftedX)f.setTranslationX(originalX);
            shiftedFace.clear();
        }
        private void alignFace(View row) {
            if(design.style!=PILLS || decoration==null || decoration.faceId==0)return;
            View f=row.findViewById(decoration.faceId);
            if(f!=shiftedFace.get()){
                releaseFace();
                if(f!=null){shiftedFace=new WeakReference<>(f);originalX=f.getTranslationX();}
            }
            if(f==null || row.getWidth()<=0)return;
            shiftedX=originalX+(row.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?1:-1)*profileShift(PILLS,decoration.dp);
            if(f.getTranslationX()!=shiftedX) f.setTranslationX(shiftedX);
        }
        private int baseWidth, appliedWidth;
        private float baseScaleX, baseScaleY, baseTranslationX, basePivotX, basePivotY;
        private boolean baseClipChildren;
        private HeaderDrawable decoration;
        private ViewTreeObserver observer;
        Watch(View root) {
            this.root = new WeakReference<>(root);
            Context c = root.getContext(); design = load(c);
            java.util.Map<String, Integer> colors = ThemeRuntime.roleColors(c, ThemeState.load(c));
            surface = colors.getOrDefault("card", 0xff282828); accent = colors.getOrDefault("button", 0xff1ed760);
            bar = id(root, "app_bar"); filters = id(root, "filters_container");
            chips = id(root, "filter_chips_container"); feed = id(root, "funkis_subfeed_framelayout");
            gradient = id(root, "gradient");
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
            restoreRow(); header.clear(); decoration = null;
        }
        private WeakReference<View> clipped=new WeakReference<>(null);
        private android.view.ViewOutlineProvider priorOutline;
        private boolean priorClip;
        private int padBase,padAdded;
        private void clipFilters(View next) {
            View old=clipped.get();
            if(old!=next){
                if(old!=null && old.getOutlineProvider()==CHIP_WINDOW){
                    old.setClipToOutline(priorClip);
                    old.setOutlineProvider(priorOutline);
                }
                clipped=new WeakReference<>(next);
                priorOutline=next==null?null:next.getOutlineProvider();
                priorClip=next!=null && next.getClipToOutline();
            }
            if(next!=null){
                if(next.getOutlineProvider()!=CHIP_WINDOW)next.setOutlineProvider(CHIP_WINDOW);
                if(!next.getClipToOutline())next.setClipToOutline(true);
            }
        }
        private void reserve(View barView,int extra){
            int current=barView.getPaddingBottom();
            if(padAdded==0 || current!=padBase+padAdded)padBase=current;
            padAdded=extra;
            if(current!=padBase+extra)barView.setPadding(barView.getPaddingLeft(),barView.getPaddingTop(),
                    barView.getPaddingRight(),padBase+extra);
        }
        private void restoreRow() {
            clipFilters(null);
            View previous=header.get();
            if(previous!=null && padAdded>0)reserve(previous,0);
            padAdded=0;
            releaseFace();
            View old=fittedRow.get();
            if (old != null) {
                ViewGroup.LayoutParams lp=old.getLayoutParams();
                if (lp!=null && lp.width==appliedWidth) { lp.width=baseWidth; old.setLayoutParams(lp); }
                old.setScaleX(baseScaleX); old.setScaleY(baseScaleY); old.setTranslationX(baseTranslationX);
                old.setPivotX(basePivotX); old.setPivotY(basePivotY);
                if (old instanceof ViewGroup) ((ViewGroup)old).setClipChildren(baseClipChildren);
            }
            fittedRow.clear(); appliedWidth=0;
        }
        private RowGeometry geometry(View barView,View row) {
            return rowGeometry(barView.getWidth(),row.getResources().getDisplayMetrics().density,
                    row.getResources().getConfiguration().fontScale,design);
        }
        @Override public void onGlobalLayout() {
            View v=root.get(); if (v==null) return;
            View found=findHeader(v,bar,filters,chips,feed);
            if (found!=header.get()) { restoreRow(); decoration=null; }
            header=new WeakReference<>(found);
            if (found==null || found.getWidth()<=0) return;
            View row=found.findViewById(filters);
            if (row==null || row.getParent()!=found || row.getLayoutParams()==null) return;
            if (row!=fittedRow.get()) {
                restoreRow(); fittedRow=new WeakReference<>(row);
                baseWidth=row.getLayoutParams().width;
                baseScaleX=row.getScaleX(); baseScaleY=row.getScaleY(); baseTranslationX=row.getTranslationX();
                basePivotX=row.getPivotX(); basePivotY=row.getPivotY();
                if (row instanceof ViewGroup) baseClipChildren=((ViewGroup)row).getClipChildren();
                decoration=null;
            }
            reserve(found,Math.round(extraHeight(design)*found.getResources().getDisplayMetrics().density));
            clipFilters(row.findViewById(chips));
            RowGeometry g=geometry(found,row);
            appliedWidth=g.layoutWidth;
            ViewGroup.LayoutParams lp=row.getLayoutParams();
            if (lp.width!=appliedWidth) { lp.width=appliedWidth; row.setLayoutParams(lp); }
            if (row instanceof ViewGroup) ((ViewGroup)row).setClipChildren(true);
        }
        private void fitRow(View barView,View row) {
            if (row!=fittedRow.get() || row.getWidth()<=0 || row.getHeight()<=0) return;
            RowGeometry g=geometry(barView,row);
            // Use the actual measured width: some native parents may constrain the requested width.
            float scale=Math.min(1f,g.viewportWidth/(float)row.getWidth());
            // Do not let a transient old measurement overflow the safe viewport.
            // The requested layoutWidth itself is bounded to keep the steady-state scale >= .88.
            float x=g.inset+(g.viewportWidth-row.getWidth()*scale)/2f-row.getLeft();
            row.setPivotX(0); row.setPivotY(row.getHeight()/2f);
            row.setScaleX(scale); row.setScaleY(scale); row.setTranslationX(x);
        }
        @Override public boolean onPreDraw() {
            View v = header.get();
            if (v != null && v.isAttachedToWindow() && v.isShown()) {
                View g = gradient == 0 ? null : v.findViewById(gradient);
                View row=v.findViewById(filters);
                if (row==null || row.getParent()!=v) return true;
                fitRow(v,row);
                if (design.style == CLEAR) { clearSurface(v, g); }
                else if (design.style != ORIGINAL) {
                    if (decoration == null || decoration.row.get() != row)
                        decoration = new HeaderDrawable(row, design, surface, accent, v.getResources().getDisplayMetrics().density);
                    alignFace(row);
                    if (v.getBackground() != decoration) {
                        int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
                        v.setBackground(decoration);
                        if (v.getPaddingLeft() != l || v.getPaddingTop() != t || v.getPaddingRight() != r || v.getPaddingBottom() != b)
                            v.setPadding(l,t,r,b);
                    }
                    clearShadowColors(v);
                    if (g != null) clearBackground(g);
                }
            }
            return true;
        }
    }
}
