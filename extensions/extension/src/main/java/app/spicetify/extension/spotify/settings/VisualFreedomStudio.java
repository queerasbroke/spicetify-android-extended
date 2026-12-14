package app.spicetify.extension.spotify.settings;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;
import app.spicetify.extension.spotify.theme.ThemeBackground;
import app.spicetify.extension.spotify.theme.HomeHeaderSurface;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** An editor for the existing image, independent of the persisted theme until Apply. */
final class VisualFreedomStudio {
    private VisualFreedomStudio() {}

    static void open(SpicetifySettingsScreen activity) {
        Editor editor = new Editor(activity, false);
        editor.show();
    }

    static void openHeader(SpicetifySettingsScreen activity) { new Editor(activity, true).show(); }

    private static final class Editor {
        final SpicetifySettingsScreen activity;
        final ThemeBackground.Adjustments original;
        final boolean headerOnly;
        final HomeHeaderSurface.Design originalHeader;
        HomeHeaderSurface.Design draftHeader;
        final Handler main = new Handler(Looper.getMainLooper());
        final ExecutorService worker = Executors.newSingleThreadExecutor();
        final Preview preview;
        final LinearLayout controls;
        ThemeBackground.Adjustments draft;
        Bitmap source, blurred;
        int blurredStrength = -1;
        boolean closed, before;
        int generation;
        Runnable pending;
        Button compare;

        Editor(SpicetifySettingsScreen activity, boolean headerOnly) {
            this.activity = activity; this.headerOnly = headerOnly;
            originalHeader = HomeHeaderSurface.load(activity); draftHeader = originalHeader;
            original = ThemeBackground.adjustments(activity);
            draft = original;
            preview = new Preview(activity);
            preview.headerDetail = headerOnly;
            controls = SpotifyStyle.column(activity);
        }

        void show() {
            Dialog dialog = new Dialog(activity, android.R.style.Theme_Material_NoActionBar);
            dialog.setOwnerActivity(activity.hostActivity());
            LinearLayout body = SpotifyStyle.column(activity);
            body.setPadding(SpotifyStyle.dp(activity, 12), 0, SpotifyStyle.dp(activity, 12), 0);
            // One bounded scroll region; the preview and footer are siblings, not nested scrolls.
            body.addView(preview, new LinearLayout.LayoutParams(-1, 0, headerOnly ? 0.85f : 1f));
            LinearLayout actions = new LinearLayout(activity);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            compare = compactButton("Before / after", false);
            compare.setOnClickListener(v -> { before = !before; updateCompare(); render(); });
            actions.addView(compare, new LinearLayout.LayoutParams(0, -2, 1));
            Button reset = compactButton("Reset", false);
            actions.addView(reset, new LinearLayout.LayoutParams(0, -2, 1));
            Button expand = compactButton("Enlarge", false);
            actions.addView(expand, new LinearLayout.LayoutParams(0, -2, 1));
            body.addView(actions);
            if (headerOnly) {
                Button detail = compactButton("Show full Home", false);
                detail.setOnClickListener(v -> {
                    preview.headerDetail = !preview.headerDetail;
                    detail.setText(preview.headerDetail ? "Show full Home" : "Show header detail");
                    preview.invalidate();
                });
                body.addView(detail);
            }
            ScrollView scroll = new ScrollView(activity);
            scroll.setFillViewport(false);
            scroll.addView(controls, new ScrollView.LayoutParams(-1, -2));
            body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.2f));
            expand.setOnClickListener(v -> {
                boolean enlarged = scroll.getVisibility() == View.VISIBLE;
                scroll.setVisibility(enlarged ? View.GONE : View.VISIBLE);
                expand.setText(enlarged ? "Controls" : "Enlarge");
            });
            reset.setOnClickListener(v -> {
                if (headerOnly) draftHeader = HomeHeaderSurface.defaults(HomeHeaderSurface.CLEAR);
                else draft = new ThemeBackground.Adjustments(false, 0, 50, 25, 100, 50, 50, true);
                before = false; updateCompare(); buildControls(); scroll.scrollTo(0, 0); render();
            });
            buildControls();
            LinearLayout footer = new LinearLayout(activity);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setBackgroundColor(SpotifyStyle.elevated());
            Button cancel = compactButton("Cancel", false);
            cancel.setOnClickListener(v -> dialog.cancel());
            footer.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1));
            Button apply = compactButton("Apply", true);
            apply.setOnClickListener(v -> {
                if (source == null) { Toast.makeText(activity, "Background is not ready.", Toast.LENGTH_SHORT).show(); return; }
                if (headerOnly) HomeHeaderSurface.save(activity, draftHeader);
                else ThemeBackground.saveAdjustments(activity, draft);
                PatchSettings.markRestartRequired();
                activity.refresh();
                dialog.dismiss();
            });
            footer.addView(apply, new LinearLayout.LayoutParams(0, -2, 1));
            dialog.setContentView(SpotifyStyle.screen(dialog, headerOnly ? "Home Header Studio" : "Live Studio", body, footer, false));
            dialog.setOnDismissListener(ignored -> close());
            dialog.show();
            if (dialog.getWindow() != null) dialog.getWindow().setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            worker.execute(() -> {
                Bitmap result = null;
                try { result = ThemeBackground.previewSource(activity.getApplicationContext()); }
                catch (RuntimeException | OutOfMemoryError ignored) { }
                final Bitmap decoded = result;
                main.post(() -> {
                    if (closed) return;
                    source = decoded;
                    if (source == null) preview.message = "Could not load background";
                    render();
                });
            });
        }

        Button compactButton(String label, boolean primary) {
            Button button = new Button(activity);
            button.setText(label);
            SpotifyStyle.style(button, primary);
            int pad = SpotifyStyle.dp(activity, 6);
            button.setPadding(pad, 0, pad, 0);
            return button;
        }

        void updateCompare() {
            if (compare != null) compare.setText(before ? "Show edits" : "Before / after");
        }

        void edited() {
            before = false;
            updateCompare();
            render();
        }

        void buildControls() {
            controls.removeAllViews();
            if (headerOnly) { buildHeaderControls(); return; }
            SpotifyStyle.toggleRow(controls, "Blur background image", "Use the same blur as the actual background.", draft.blur,
                    (button, checked) -> { draft = new ThemeBackground.Adjustments(checked, draft.strength, draft.dim, draft.opacity, draft.zoom, draft.x, draft.y, draft.singleLayer); edited(); });
            slider("Blur strength (0 = auto)", 0, 24, draft.strength, "", 0);
            slider("Background dim", 0, 100, draft.dim, "%", 1);
            slider("Theme surface opacity (legacy)", 0, 100, draft.opacity, "%", 2);
            controls.addView(SpotifyStyle.body(activity, "Affects shared theme surfaces, including the miniplayer on tested builds. Home shortcut tiles are not controlled by this slider."));
            slider("Zoom", 100, 200, draft.zoom, "%", 3);
            slider("Horizontal position", 0, 100, draft.x, "%", 4);
            slider("Vertical position", 0, 100, draft.y, "%", 5);
            SpotifyStyle.toggleRow(controls, "Continuous background", "Avoid drawing a second cropped image. Turn off if a page hides the background.", draft.singleLayer,
                    (button, checked) -> { draft = new ThemeBackground.Adjustments(draft.blur, draft.strength, draft.dim, draft.opacity, draft.zoom, draft.x, draft.y, checked); edited(); });
            controls.addView(SpotifyStyle.body(activity, "Sample layout, not the live Spotify page. Apply saves your edits; restart once to see the actual result."));
        }

        void buildHeaderControls() {
            controls.addView(SpotifyStyle.body(activity, "Header style · native filters are preserved"));
            RadioGroup styles = new RadioGroup(activity);
            styles.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < HomeHeaderSurface.STYLE_NAMES.length; i++) {
                RadioButton radio = new RadioButton(activity); radio.setId(View.generateViewId());
                radio.setText(HomeHeaderSurface.STYLE_NAMES[i]); SpotifyStyle.style(radio);
                styles.addView(radio); if (i == draftHeader.style) styles.check(radio.getId());
            }
            controls.addView(styles);
            styles.setOnCheckedChangeListener((g, id) -> {
                View v = g.findViewById(id); if (v == null) return;
                int index = g.indexOfChild(v); if (index < 0) return;
                draftHeader = HomeHeaderSurface.defaults(index); buildControls(); edited();
            });
            if (draftHeader.style == HomeHeaderSurface.NATIVE) {
                controls.addView(SpotifyStyle.body(activity, "Native leaves the header to Spotify and the active theme. Its exact background is not available in this sample. Select Solid for a controlled fill."));
            } else {
                if (draftHeader.style != HomeHeaderSurface.CLEAR) {
                    headerSlider("Surface opacity", 100, draftHeader.opacity, "%", 0);
                    headerColorControl();
                    if (draftHeader.style == HomeHeaderSurface.FLOATING || draftHeader.style == HomeHeaderSurface.EDITORIAL)
                        headerSlider("Surface side inset", 20, draftHeader.inset, " dp", 1);
                    if (draftHeader.style == HomeHeaderSurface.FLOATING) {
                        headerSlider("Corner radius", 32, draftHeader.radius, " dp", 2);
                        headerSlider("Capsule vertical inset", 6, draftHeader.verticalInset, " dp", 4);
                        SpotifyStyle.toggleRow(controls, "Capsule outline", "Use the theme accent for a subtle outline.", draftHeader.outline,
                                (button, checked) -> { draftHeader = new HomeHeaderSurface.Design(draftHeader.style, draftHeader.opacity, draftHeader.inset, draftHeader.radius, draftHeader.spacing, checked, draftHeader.verticalInset, draftHeader.colorChoice); edited(); });
                    }
                }
                headerSlider("Filter row side padding", 12, draftHeader.spacing, " dp", 3);
                if (draftHeader.style == HomeHeaderSurface.FLOATING) controls.addView(SpotifyStyle.body(activity, "Capsule margins also reserve room for the filter row; filters remain horizontally scrollable."));
            }
            controls.addView(SpotifyStyle.body(activity, "Sample of the Home header, not a screenshot. Native chip shapes and actions are unchanged. Apply and restart to see the real layout."));
        }

        void headerColorControl() {
            Button button = compactButton("Surface color: " + HomeHeaderSurface.COLOR_NAMES[draftHeader.colorChoice], false);
            controls.addView(button, new LinearLayout.LayoutParams(-1, -2));
            button.setOnClickListener(v -> new android.app.AlertDialog.Builder(activity)
                    .setTitle("Surface color")
                    .setSingleChoiceItems(HomeHeaderSurface.COLOR_NAMES, draftHeader.colorChoice, (dialog, which) -> {
                        HomeHeaderSurface.Design d = draftHeader;
                        draftHeader = new HomeHeaderSurface.Design(d.style, d.opacity, d.inset, d.radius, d.spacing,
                                d.outline, d.verticalInset, which);
                        button.setText("Surface color: " + HomeHeaderSurface.COLOR_NAMES[which]);
                        dialog.dismiss(); edited();
                    }).setNegativeButton("Cancel", null).show());
            controls.addView(SpotifyStyle.body(activity, "Changes only the header surface. Native text and icon colors stay unchanged."));
        }

        void headerSlider(String title, int max, int value, String suffix, int field) {
            TextView label = SpotifyStyle.body(activity, title + ": " + value + suffix); controls.addView(label);
            SeekBar bar = new SeekBar(activity); bar.setMax(max); bar.setProgress(value); bar.setContentDescription(title);
            ColorStateList tint = ColorStateList.valueOf(SpotifyStyle.accent()); bar.setProgressTintList(tint); bar.setThumbTintList(tint);
            controls.addView(bar, new LinearLayout.LayoutParams(-1, SpotifyStyle.dp(activity, 40)));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seek, int v, boolean fromUser) {
                    label.setText(title + ": " + v + suffix); if (!fromUser) return;
                    HomeHeaderSurface.Design d = draftHeader;
                    draftHeader = new HomeHeaderSurface.Design(d.style, field == 0 ? v : d.opacity, field == 1 ? v : d.inset,
                            field == 2 ? v : d.radius, field == 3 ? v : d.spacing, d.outline, field == 4 ? v : d.verticalInset, d.colorChoice); edited();
                }
                @Override public void onStartTrackingTouch(SeekBar seek) { }
                @Override public void onStopTrackingTouch(SeekBar seek) { }
            });
        }

        void slider(String title, int min, int max, int value, String suffix, int field) {
            TextView label = SpotifyStyle.body(activity, title + ": " + value + suffix);
            controls.addView(label);
            SeekBar bar = new SeekBar(activity);
            bar.setMax(max - min);
            bar.setProgress(value - min);
            bar.setContentDescription(title);
            ColorStateList tint = ColorStateList.valueOf(SpotifyStyle.accent());
            bar.setProgressTintList(tint); bar.setThumbTintList(tint);
            controls.addView(bar, new LinearLayout.LayoutParams(-1, SpotifyStyle.dp(activity, 40)));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seek, int progress, boolean fromUser) {
                    int v = progress + min;
                    label.setText(title + ": " + v + suffix);
                    if (!fromUser) return;
                    draft = new ThemeBackground.Adjustments(draft.blur, field == 0 ? v : draft.strength,
                            field == 1 ? v : draft.dim, field == 2 ? v : draft.opacity, field == 3 ? v : draft.zoom,
                            field == 4 ? v : draft.x, field == 5 ? v : draft.y, draft.singleLayer);
                    edited();
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
        }

        void render() {
            ThemeBackground.Adjustments value = before ? original : draft;
            preview.value = value;
            preview.header = before ? originalHeader : draftHeader;
            int ticket = ++generation;
            if (pending != null) main.removeCallbacks(pending);
            if (source == null) { preview.invalidate(); return; }
            if (!value.blur || blurredStrength == value.strength) {
                preview.setImage(value.blur ? blurred : source, value);
                return;
            }
            // Keep the most recent image while the worker computes a new blur. Debounce fast drags.
            preview.setImage(blurred != null ? blurred : source, value);
            preview.message = "Updating blur…";
            preview.invalidate();
            Bitmap input = source;
            pending = () -> worker.execute(() -> {
                Bitmap output = null;
                try { output = ThemeBackground.previewBlur(input, value.strength); }
                catch (RuntimeException | OutOfMemoryError ignored) { }
                final Bitmap result = output;
                main.post(() -> {
                    if (closed || ticket != generation) return;
                    if (result == null) { preview.message = "Blur preview unavailable"; preview.invalidate(); return; }
                    blurred = result; blurredStrength = value.strength;
                    preview.setImage(result, value);
                });
            });
            main.postDelayed(pending, 110);
        }

        void close() {
            closed = true; ++generation;
            if (pending != null) main.removeCallbacks(pending);
            worker.shutdownNow();
            // Bitmaps may still be in use by the worker or hardware canvas; let GC release them.
            source = null; blurred = null; preview.image = null;
        }
    }

    /** A compact, representative Home layout on top of the actual background drawable. */
    private static final class Preview extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Drawable image;
        ThemeBackground.Adjustments value;
        HomeHeaderSurface.Design header;
        String message = "Loading image…";
        boolean headerDetail;
        Preview(Context context) { super(context); setContentDescription("Background preview with sample Spotify Home layout"); }
        void setImage(Bitmap bitmap, ThemeBackground.Adjustments options) {
            value = options;
            image = ThemeBackground.previewDrawable(bitmap, options);
            message = null;
            invalidate();
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            // Reference geometry from the measured 1080 x 2340 Home at density 2.8125.
            // Draw both preview modes from the same full-page coordinate space; detail crops it,
            // rather than re-cropping or stretching the wallpaper to a short rectangular panel.
            android.util.DisplayMetrics m = getResources().getDisplayMetrics();
            float logicalWidth = Math.max(1f, m.widthPixels / m.density);
            float logicalHeight = Math.max(logicalWidth, m.heightPixels / m.density);
            float viewport = headerDetail ? Math.min(logicalHeight, 160f) : logicalHeight;
            float scale = Math.min(getWidth() / logicalWidth, getHeight() / viewport);
            if (scale <= 0) return;
            float w = logicalWidth * scale, h = viewport * scale;
            c.drawColor(SpotifyStyle.background());
            c.save(); c.translate((getWidth() - w) / 2f, (getHeight() - h) / 2f);
            c.clipRect(0, 0, w, h); c.scale(scale, scale);
            if (image != null) { image.setBounds(0, 0, Math.round(logicalWidth), Math.round(logicalHeight)); image.draw(c); }
            if (value != null && image != null) {
                int accent = SpotifyStyle.accent(), surface = SpotifyStyle.surface();
                HomeHeaderSurface.Design hd = header == null ? HomeHeaderSurface.load(getContext()) : header;
                final float status = 36f, row = 48f, headerBottom = status + row;
                // Native is deliberately not simulated as a fixed opaque panel: Spotify owns that surface.
                HomeHeaderSurface.drawDesign(c, paint, 0, 0, logicalWidth, headerBottom, status, headerBottom, 1f, hd, surface, accent);
                text(c, "10:18", 16, 24, 14, Color.WHITE, true);
                text(c, "100%", logicalWidth - 49, 24, 12, Color.WHITE, false);
                float pad = HomeHeaderSurface.effectiveSpacing(hd);
                c.save(); c.clipRect(pad, status, logicalWidth - pad, headerBottom); c.translate(pad, 0);
                rect(c, 16, status + 8, 48, status + 40, accent, 100, 16);
                String[] chips = {"Tudo", "Random", "Música", "Podcasts"};
                // Approximate the native measured chips (60/80/73/84 dp) and retain horizontal clipping.
                float[] referenceWidths = {60f, 80f, 73f, 84f};
                float x = 60;
                for (int i = 0; i < chips.length; i++) {
                    paint.setTypeface(Typeface.DEFAULT); paint.setTextSize(14);
                    float width = Math.max(referenceWidths[i], paint.measureText(chips[i]) + 24);
                    rect(c, x, status + 8, x + width, status + 40, i == 0 ? accent : 0xff303030, 100, 16);
                    text(c, chips[i], x + (width - paint.measureText(chips[i])) / 2, status + 29, 14,
                            i == 0 ? SpotifyStyle.onColor(accent) : Color.WHITE, false);
                    x += width + 8;
                }
                c.restore();
                String[] names = {"DJ", "Kylie Mix", "80s Pop", "French House", "Glitch Pop", "Indie", "Bloghouse", "Dance Mix"};
                int[] colors = {0xff376dba,0xffa14668,0xff358963,0xffa17a52,0xff8464b1,0xff8c708c,0xff6454a3,0xff996477};
                float tileW = (logicalWidth - 40) / 2;
                for (int i = 0; i < names.length; i++) {
                    float tx = 16 + (i % 2) * (tileW + 8), y = headerBottom + 9 + (i / 2) * 56;
                    // Reference-only tile background: native Compose tiles are not affected by the legacy opacity slider.
                    rect(c, tx, y, tx + tileW, y + 48, Color.WHITE, 12, 4);
                    rect(c, tx, y, tx + 48, y + 48, colors[i], 100, 4);
                    c.save(); c.clipRect(tx + 50, y, tx + tileW - 3, y + 48);
                    text(c, names[i], tx + 55, y + 29, 13, Color.WHITE, true); c.restore();
                }
                float section = headerBottom + 270, cover = (logicalWidth - 48) / 2;
                text(c, "Seus mixes mais ouvidos", 16, section, 20, Color.WHITE, true);
                for (int i = 0; i < 3; i++) rect(c,16+(cover+16)*i,section+12,16+(cover+16)*i+cover,section+12+cover,colors[i],100,4);
                float second = section + cover + 64;
                text(c,"Feito para você",16,second,20,Color.WHITE,true);
                for (int i=0;i<3;i++) rect(c,16+(cover+16)*i,second+12,16+(cover+16)*i+cover,second+12+cover,colors[i+3],100,4);
                float player = logicalHeight - 136;
                rect(c,8,player,logicalWidth-8,player+56,surface,value.opacity,5);
                rect(c,16,player+8,56,player+48,colors[4],100,4);
                text(c,"Now playing",64,player+25,14,Color.WHITE,true);
                text(c,"Artist",64,player+43,12,Color.WHITE,false);
                rect(c,0,logicalHeight-72,logicalWidth,logicalHeight,Color.BLACK,55,0);
                String[] nav = {"Início", "Buscar", "Biblioteca", "Criar"};
                for (int i=0;i<nav.length;i++) {
                    paint.setTypeface(Typeface.DEFAULT); paint.setTextSize(12);
                    float center=(i+.5f)*logicalWidth/4;
                    text(c,nav[i],center-paint.measureText(nav[i])/2,logicalHeight-36,12,Color.WHITE,false);
                }
            }
            if (message != null) {
                float y = Math.max(0, viewport-38);
                rect(c,0,y,logicalWidth,viewport,Color.BLACK,85,0);
                text(c,message,8,y+23,12,Color.WHITE,false);
            }
            c.restore();
        }
        void rect(Canvas c,float l,float t,float r,float b,int color,int alpha,float radius) {
            paint.setColor(color); paint.setAlpha(Math.round(alpha*255/100f)); c.drawRoundRect(l,t,r,b,radius,radius,paint);
        }
        void text(Canvas c,String text,float x,float y,float size,int color,boolean bold) {
            paint.setColor(color); paint.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT); paint.setTextSize(size); c.drawText(text,x,y,paint);
        }
    }
}
