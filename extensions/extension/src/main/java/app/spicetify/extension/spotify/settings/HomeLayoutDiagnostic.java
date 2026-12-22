package app.spicetify.extension.spotify.settings;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import app.spicetify.extension.spotify.theme.ThemeBackground;
import app.spicetify.extension.spotify.theme.HomeHeaderSurface;
import java.util.Locale;

/** User-triggered, local report: geometry and drawing metadata only; never reads labels or images. */
final class HomeLayoutDiagnostic {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Runnable pending;
    private static final int MAX_ROWS = 180;
    private static final int MAX_VISITS = 2000;
    private HomeLayoutDiagnostic() {}

    static void arm(Activity activity) {
        if (pending != null) MAIN.removeCallbacks(pending);
        Toast.makeText(activity, "Return to Home now. Layout report copies in 20 seconds.", Toast.LENGTH_LONG).show();
        pending = () -> {
            pending = null;
            if (activity.isFinishing() || activity.isDestroyed() || !activity.hasWindowFocus()) {
                if (!activity.isDestroyed()) Toast.makeText(activity, "Report cancelled: return to the main Spotify window and retry.", Toast.LENGTH_LONG).show();
                return;
            }
            try {
                ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard == null) return;
                clipboard.setPrimaryClip(ClipData.newPlainText("Spicetify Home layout", report(activity)));
                Toast.makeText(activity, "Layout report copied. Paste it into the chat.", Toast.LENGTH_LONG).show();
            } catch (RuntimeException ignored) {
                Toast.makeText(activity, "Could not copy layout report.", Toast.LENGTH_SHORT).show();
            }
        };
        MAIN.postDelayed(pending, 20_000);
    }

    static String report(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        ThemeBackground.Adjustments a = ThemeBackground.adjustments(activity);
        float density = activity.getResources().getDisplayMetrics().density;
        int top = Math.min(decor.getHeight(), Math.round(420 * density));
        HomeHeaderSurface.Design h = HomeHeaderSurface.load(activity);
        StringBuilder out = new StringBuilder("Spicetify Home layout diagnostic v3\n");
        out.append("Activity: ").append(activity.getClass().getName()).append('\n');
        out.append("Window: ").append(decor.getWidth()).append('x').append(decor.getHeight())
                .append(" density=").append(density).append(" statusColor=").append(hex(activity.getWindow().getStatusBarColor())).append('\n');
        out.append("Preferences (restart may be pending): singleLayer=").append(a.singleLayer)
                .append(" dim=").append(a.dim).append(" legacySurfaceOpacity=").append(a.opacity).append('\n');
        out.append("Header preferences: style=").append(HomeHeaderSurface.STYLE_NAMES[h.style])
                .append(" opacity=").append(h.opacity).append(" sideInset=").append(h.inset)
                .append(" verticalInset=").append(h.verticalInset).append(" spacing=").append(h.spacing)
                .append(" automaticRowInsetDp=").append(HomeHeaderSurface.contentSpacing(h))
                .append(" color=").append(HomeHeaderSurface.COLOR_NAMES[h.colorChoice])
                .append(" customColor=").append(hex(h.customColor)).append(" outline=").append(h.outline)
                .append(" borderOpacity=").append(h.borderOpacity).append(" borderWidthHalfDp=").append(h.borderWidth)
                .append(" gradientDirection=").append(h.direction).append(" endOpacity=").append(h.endOpacity)
                .append(" midpoint=").append(h.midpoint).append('\n');
        out.append("Visible views intersecting top ").append(top).append(" px; depth/id/class/bounds/background/foreground/elevation\n");
        int[] counts = {0, 0};
        scan(decor, out, 0, top, counts);
        if (counts[0] >= MAX_ROWS || counts[1] >= MAX_VISITS) out.append("[Report limited]\n");
        out.append("Compose internals may not be exposed in the Android view tree.\n");
        return out.toString();
    }

    private static void scan(View view, StringBuilder out, int depth, int top, int[] counts) {
        if (counts[0] >= MAX_ROWS || counts[1]++ >= MAX_VISITS || depth > 32 || !view.isShown()) return;
        Rect r = new Rect();
        if (!view.getGlobalVisibleRect(r) || r.top >= top || r.bottom <= 0) return;
        Drawable bg = view.getBackground(), fg = view.getForeground();
        String type = view.getClass().getName();
        String id = idName(view);
        boolean container = view instanceof ViewGroup;
        if (container || bg != null || fg != null || view.getElevation() != 0f || id != null) {
            counts[0]++;
            out.append(depth).append(' ').append(id == null ? "-" : id).append(' ').append(type)
                    .append(" rect=").append(r.toShortString()).append(" bg=").append(describe(bg))
                    .append(" fg=").append(describe(fg)).append(" z=").append(view.getZ())
                    .append(" alpha=").append(view.getAlpha()).append(" scale=").append(view.getScaleX()).append(',').append(view.getScaleY())
                    .append(" measuredWidth=").append(view.getMeasuredWidth()).append(" layoutWidth=").append(view.getLayoutParams()==null?0:view.getLayoutParams().width)
                    .append(" translationX=").append(view.getTranslationX()).append(" padding=")
                    .append(view.getPaddingLeft()).append(',').append(view.getPaddingTop()).append(',')
                    .append(view.getPaddingRight()).append(',').append(view.getPaddingBottom()).append('\n');
        }
        if (container) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount() && counts[0] < MAX_ROWS && counts[1] < MAX_VISITS; i++) {
                scan(group.getChildAt(i), out, depth + 1, top, counts);
            }
        }
    }

    private static String idName(View view) {
        if (view.getId() == View.NO_ID) return null;
        try { return view.getResources().getResourceEntryName(view.getId()); }
        catch (Resources.NotFoundException ignored) { return "#" + Integer.toHexString(view.getId()); }
    }

    private static String describe(Drawable drawable) {
        if (drawable == null) return "none";
        return drawable.getClass().getName() + (drawable instanceof ColorDrawable
                ? ":" + hex(((ColorDrawable) drawable).getColor()) : "") + "@" + drawable.getAlpha();
    }

    private static String hex(int color) { return String.format(Locale.ROOT, "#%08X", color); }
}
