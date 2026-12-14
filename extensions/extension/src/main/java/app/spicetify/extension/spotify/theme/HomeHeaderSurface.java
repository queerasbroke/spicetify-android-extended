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

/** Targets only the Home filter bar identified by the device layout report. */
public final class HomeHeaderSurface {
    private static final String PREF = "home_header_transparent";
    private static final String APP_BAR = "com.google.android.material.appbar.AppBarLayout";
    // Keys are weak; listeners hold only weak references to their root and header.
    private static final WeakHashMap<View, Watch> watches = new WeakHashMap<>();
    private HomeHeaderSurface() {}

    public static final int ORIGINAL = 0, CLEAR = 1, FLOATING = 2, GRADIENT = 3, EDITORIAL = 4;
    public static final String[] STYLE_NAMES = {"Original", "Clear", "Floating capsule", "Soft gradient", "Editorial line"};

    public static final class Design {
        public final int style, opacity, inset, radius, spacing, verticalInset;
        public final boolean outline;
        public Design(int style, int opacity, int inset, int radius, int spacing, boolean outline) {
            this(style, opacity, inset, radius, spacing, outline, 2);
        }
        public Design(int style, int opacity, int inset, int radius, int spacing, boolean outline, int verticalInset) {
            this.style = clamp(style, 0, 4); this.opacity = clamp(opacity, 0, 100);
            this.inset = clamp(inset, 0, 20); this.radius = clamp(radius, 0, 32);
            this.spacing = clamp(spacing, 0, 12); this.outline = outline;
            this.verticalInset = clamp(verticalInset, 0, 6);
        }
    }
    private static int clamp(int n, int lo, int hi) { return Math.max(lo, Math.min(hi, n)); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE); }
    public static Design defaults(int style) {
        return new Design(style, style == EDITORIAL ? 75 : 35, 4, 24, 0, true);
    }
    public static Design load(Context c) {
        SharedPreferences p = prefs(c);
        int style = p.getInt("header_style", p.getBoolean(PREF, true) ? CLEAR : ORIGINAL);
        Design d = defaults(style);
        return new Design(style, p.getInt("header_opacity", d.opacity), p.getInt("header_inset", d.inset),
                p.getInt("header_radius", d.radius), p.getInt("header_spacing", d.spacing), p.getBoolean("header_outline", d.outline), p.getInt("header_vertical_inset", d.verticalInset));
    }
    public static void save(Context c, Design d) {
        prefs(c).edit().putInt("header_style", d.style).putInt("header_opacity", d.opacity)
                .putInt("header_inset", d.inset).putInt("header_radius", d.radius).putInt("header_spacing", d.spacing)
                .putInt("header_vertical_inset", d.verticalInset).putBoolean("header_outline", d.outline).putBoolean(PREF, d.style != ORIGINAL).apply();
    }
    public static boolean enabled(Context context) { return load(context).style != ORIGINAL; }
    public static void setEnabled(Context context, boolean enabled) { save(context, defaults(enabled ? CLEAR : ORIGINAL)); }

    /** Keep native controls within a floating capsule's horizontal bounds, without scaling touch targets. */
    public static int effectiveSpacing(Design d) {
        if (d.style == ORIGINAL) return 0;
        return d.style == FLOATING ? Math.max(d.spacing, d.inset) : d.spacing;
    }

    /** Same surface geometry in the editor and installed header. dp is pixels per design dp. */
    public static void drawDesign(Canvas c, Paint paint, float left, float top, float right, float bottom,
            float rowTop, float rowBottom, float dp, Design d, int surface, int accent) {
        if (d.style == CLEAR || d.style == ORIGINAL || right <= left || bottom <= top) return;
        float inset = Math.min(d.inset * dp, (right - left) / 4f);
        int alpha = Math.round(d.opacity * 255 / 100f);
        paint.setShader(null); paint.setStyle(Paint.Style.FILL);
        if (d.style == FLOATING) {
            float vertical = Math.min(d.verticalInset * dp, Math.max(0, (rowBottom - rowTop - 36 * dp) / 2));
            float t = Math.max(top, rowTop + vertical), b = Math.min(bottom, rowBottom - vertical);
            if (b <= t) return;
            RectF r = new RectF(left + inset, t, right - inset, b);
            float radius = Math.min(d.radius * dp, r.height() / 2);
            paint.setColor(surface); paint.setAlpha(alpha);
            c.drawRoundRect(r, radius, radius, paint);
            if (d.outline) {
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp);
                paint.setColor(accent); paint.setAlpha(Math.round(alpha * .75f));
                c.drawRoundRect(r, radius, radius, paint); paint.setStyle(Paint.Style.FILL);
            }
        } else if (d.style == GRADIENT) {
            int tint = (surface & 0x00ffffff) | (alpha << 24);
            paint.setColor(Color.WHITE);
            paint.setShader(new LinearGradient(left, top, left, bottom, tint, surface & 0x00ffffff, Shader.TileMode.CLAMP));
            c.drawRect(left, top, right, bottom, paint); paint.setShader(null);
        } else if (d.style == EDITORIAL) {
            paint.setColor(accent); paint.setAlpha(alpha);
            float y = Math.max(top, rowBottom - 2 * dp);
            c.drawRoundRect(left + inset, y, right - inset, Math.min(bottom, y + dp), dp / 2, dp / 2, paint);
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
        private WeakReference<View> paddedRow = new WeakReference<>(null);
        private int baseLeft, baseRight;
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
            header.clear(); paddedRow.clear(); decoration = null;
        }
        @Override public void onGlobalLayout() {
            View v = root.get();
            if (v == null) return;
            View found = findHeader(v, bar, filters, chips, feed);
            if (found != header.get()) { decoration = null; }
            header = new WeakReference<>(found);
            if (found != null) {
                View row = found.findViewById(filters);
                if (row != null && row.getParent() == found && design.style != ORIGINAL) {
                    if (row != paddedRow.get()) {
                        paddedRow = new WeakReference<>(row); baseLeft = row.getPaddingLeft(); baseRight = row.getPaddingRight();
                        decoration = null;
                    }
                    int extra = Math.round(effectiveSpacing(design) * row.getResources().getDisplayMetrics().density);
                    int l = baseLeft + extra, r = baseRight + extra;
                    if (row.getPaddingLeft() != l || row.getPaddingRight() != r)
                        row.setPadding(l, row.getPaddingTop(), r, row.getPaddingBottom());
                }
            }
        }
        @Override public boolean onPreDraw() {
            View v = header.get();
            if (v != null && v.isAttachedToWindow() && v.isShown()) {
                View g = gradient == 0 ? null : v.findViewById(gradient);
                if (design.style == CLEAR) { clearSurface(v, g); }
                else if (design.style != ORIGINAL) {
                    View row = v.findViewById(filters);
                    if (row == null || row.getParent() != v) return true;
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
