package app.spicetify.extension.spotify.theme;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.LinearGradient;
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
    public static final int NATIVE = 0, ORIGINAL = NATIVE, CLEAR = 1, FLOATING = 2, GRADIENT = 3, EDITORIAL = 4, SOLID = 5;
    // Index zero is reserved for legacy IDs, not offered in the editor.
    public static final String[] STYLE_NAMES = {"Retired", "Clear", "Floating capsule", "Soft gradient", "Editorial line", "Solid"};
    public static final String[] COLOR_NAMES = {"Theme", "Black", "White", "Theme accent", "Custom HEX"};
    public static final String[] DIRECTIONS = {"Top to bottom", "Bottom to top", "Left to right", "Right to left", "Diagonal"};
    public static final int OPACITY=0, INSET=1, RADIUS=2, SPACING=3, VERTICAL=4, COLOR_CHOICE=5,
            CUSTOM_COLOR=6, OUTLINE=7, BORDER_COLOR=8, BORDER_OPACITY=9, BORDER_WIDTH=10,
            END_COLOR=11, END_OPACITY=12, DIRECTION=13, MIDPOINT=14, LINE_WIDTH=15, BORDER_CHOICE=16, END_CHOICE=17;
    private static final String[] KEYS = {"opacity", "inset", "radius", "spacing", "vertical_inset", "color_choice", "custom_color",
            "outline_int", "border_color", "border_opacity", "border_width", "end_color", "end_opacity", "direction", "midpoint", "line_width", "border_choice", "end_choice"};
    public static final class Design {
        public final int style, opacity, inset, radius, spacing, verticalInset, colorChoice;
        public final int customColor, borderColor, borderOpacity, borderWidth, endColor, endOpacity, direction, midpoint, lineWidth, borderChoice, endChoice;
        public final boolean outline;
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
                    0xff30192f, 0, 0, 50, 2, 3, 0});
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
        }
        public Design with(int field, int value) {
            int[] copy = values.clone(); copy[field] = value; return new Design(style, copy);
        }
    }
    private static int validStyle(int style) { return style >= CLEAR && style <= SOLID ? style : CLEAR; }
    private static int clamp(int n, int lo, int hi) { return Math.max(lo, Math.min(hi, n)); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE); }
    public static Design defaults(int style) {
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
            if (style<CLEAR||style>SOLID) throw new IllegalArgumentException("Unsupported header style");
            int[] v=new int[KEYS.length];
            for (int i=0;i<KEYS.length;i++) v[i]=json.getInt(KEYS[i]);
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
        if (d.style == FLOATING) return CAPSULE_INSET_DP + 4 + (d.outline && d.borderOpacity > 0 ? (Math.min(d.borderWidth,4)+1)/2 : 0);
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
        int logical=fontScale>1.15f ? viewport : Math.max(viewport,Math.min(Math.round(400*dp),(int)Math.floor(viewport/.88f)));
        return new RowGeometry(guard,viewport,logical);
    }
    public static int resolveColor(int choice, int custom, int theme, int accent) {
        switch (choice) { case 1: return Color.BLACK; case 2: return Color.WHITE; case 3: return accent; case 4: return custom; default: return theme; }
    }
    public static int designColor(Design d, int surface, int accent) {
        return resolveColor(d.colorChoice,d.customColor,d.style == EDITORIAL ? accent : surface,accent);
    }
    private static int tint(int color, int opacity) { return (color & 0xffffff) | (Math.round(opacity * 255 / 100f) << 24); }
    private static void rounded(Canvas c, Paint paint, RectF r, float radius, float dp, Design d, int color, int surface, int accent) {
        if (r.width() <= 0 || r.height() <= 0) return;
        radius = Math.min(radius, Math.min(r.width(),r.height()) / 2f);
        paint.setColor(tint(color,d.opacity)); c.drawRoundRect(r,radius,radius,paint);
        if (d.outline && d.borderWidth > 0 && d.borderOpacity > 0) {
            float width = Math.min(d.borderWidth, 4) * dp / 2f;
            RectF stroke = new RectF(r); stroke.inset(width/2,width/2);
            if (stroke.width() > 0 && stroke.height() > 0) {
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(width);
                paint.setColor(tint(resolveColor(d.borderChoice,d.borderColor,surface,accent),d.borderOpacity));
                float sr = Math.max(0,radius-width/2); c.drawRoundRect(stroke,sr,sr,paint);
                paint.setStyle(Paint.Style.FILL);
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
        if (d.style == CLEAR || right <= left || bottom <= top) return;
        float inset = Math.min(CAPSULE_INSET_DP * dp, (right-left)/4f);
        int color = designColor(d,surface,accent);
        paint.setShader(null); paint.setStyle(Paint.Style.FILL);
        if (d.style == SOLID || d.style == FLOATING) {
            if (d.style == SOLID) {
                rounded(c,paint,new RectF(left,top,right,bottom),0,dp,d,color,surface,accent);
            } else {
                float vertical=Math.min(CAPSULE_VERTICAL_DP*dp,Math.max(0,(rowBottom-rowTop-36*dp)/2));
                rounded(c,paint,new RectF(left+inset,Math.max(top,rowTop+vertical),right-inset,Math.min(bottom,rowBottom-vertical)),Math.min(d.radius,22)*dp,dp,d,color,surface,accent);
            }
        } else if (d.style == GRADIENT) {
            float x0=left,y0=top,x1=left,y1=bottom;
            switch (d.direction) { case 1: y0=bottom; y1=top; break; case 2: x1=right; y1=top; break;
                case 3: x0=right; y1=top; break; case 4: x1=right; break; default: break; }
            // Theme as the second stop tracks the start color for legacy fade-to-transparent behavior.
            int end = resolveColor(d.endChoice,d.endColor,color,accent);
            int startTint=tint(color,d.opacity), endTint=tint(end,d.endOpacity);
            int middle=Color.argb((Color.alpha(startTint)+Color.alpha(endTint))/2,(Color.red(color)+Color.red(end))/2,
                    (Color.green(color)+Color.green(end))/2,(Color.blue(color)+Color.blue(end))/2);
            paint.setColor(Color.WHITE);
            paint.setShader(new LinearGradient(x0,y0,x1,y1,new int[]{startTint,middle,endTint},new float[]{0,d.midpoint/100f,1},Shader.TileMode.CLAMP));
            c.drawRect(left,top,right,bottom,paint); paint.setShader(null);
        } else if (d.style == EDITORIAL) {
            RectF line=editorialBounds(left,right,Math.max(top,rowTop),Math.min(bottom,rowBottom),dp,d);
            paint.setColor(tint(color,d.opacity));
            if (line.height()>0 && line.width()>0) c.drawRoundRect(line,line.height()/2,line.height()/2,paint);
        }
    }

    private static final class HeaderDrawable extends Drawable {
        final Design design; final int surface, accent; final float dp;
        final WeakReference<View> row; final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        HeaderDrawable(View row, Design design, int surface, int accent, float dp) {
            this.row = new WeakReference<>(row); this.design = design; this.surface = surface; this.accent = accent; this.dp = dp;
        }
        @Override public void draw(Canvas c) {
            View v = row.get(); if (v == null) return;
            android.graphics.Rect b = getBounds();
            drawDesign(c, paint, b.left, b.top, b.right, b.bottom, b.top + v.getTop(), b.top + v.getBottom(), dp, design, surface, accent);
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

    private static final class Watch implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnPreDrawListener {
        private final WeakReference<View> root;
        private WeakReference<View> header = new WeakReference<>(null);
        private final int bar, filters, chips, feed, gradient;
        private final Design design;
        private final int surface, accent;
        private WeakReference<View> fittedRow = new WeakReference<>(null);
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
        private void restoreRow() {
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
