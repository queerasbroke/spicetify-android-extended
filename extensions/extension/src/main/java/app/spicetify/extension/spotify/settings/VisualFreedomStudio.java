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
            controls = SpotifyStyle.column(activity);
        }

        void show() {
            Dialog dialog = new Dialog(activity, android.R.style.Theme_Material_NoActionBar);
            dialog.setOwnerActivity(activity.hostActivity());
            LinearLayout body = SpotifyStyle.column(activity);
            body.setPadding(SpotifyStyle.dp(activity, 12), 0, SpotifyStyle.dp(activity, 12), 0);
            // One bounded scroll region; the preview and footer are siblings, not nested scrolls.
            body.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1f));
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
            slider("Card opacity", 0, 100, draft.opacity, "%", 2);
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
            if (draftHeader.style != HomeHeaderSurface.ORIGINAL) {
                if (draftHeader.style != HomeHeaderSurface.CLEAR) {
                    headerSlider("Surface opacity", 100, draftHeader.opacity, "%", 0);
                    if (draftHeader.style != HomeHeaderSurface.GRADIENT) headerSlider("Surface side inset", 20, draftHeader.inset, " dp", 1);
                    if (draftHeader.style == HomeHeaderSurface.FLOATING) {
                        headerSlider("Corner radius", 32, draftHeader.radius, " dp", 2);
                        SpotifyStyle.toggleRow(controls, "Capsule outline", "Use the theme accent for a subtle outline.", draftHeader.outline,
                                (button, checked) -> { draftHeader = new HomeHeaderSurface.Design(draftHeader.style, draftHeader.opacity, draftHeader.inset, draftHeader.radius, draftHeader.spacing, checked); edited(); });
                    }
                }
                headerSlider("Filter row side padding", 12, draftHeader.spacing, " dp", 3);
            }
            controls.addView(SpotifyStyle.body(activity, "Sample of the Home header. Native chip shapes and actions are unchanged. Apply and restart to see the real layout."));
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
                            field == 2 ? v : d.radius, field == 3 ? v : d.spacing, d.outline); edited();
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
        Preview(Context context) { super(context); setContentDescription("Background preview with sample Spotify Home layout"); }
        void setImage(Bitmap bitmap, ThemeBackground.Adjustments options) {
            value = options;
            image = ThemeBackground.previewDrawable(bitmap, options);
            message = null;
            invalidate();
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            // Use the device aspect ratio for the crop, not the panel's rectangular shape.
            android.util.DisplayMetrics m = getResources().getDisplayMetrics();
            float ratio = (float) Math.max(1, m.widthPixels) / Math.max(1, m.heightPixels);
            int h = Math.min(getHeight(), Math.max(1, Math.round(getWidth() / ratio)));
            int w = Math.min(getWidth(), Math.max(1, Math.round(h * ratio)));
            if (w <= 0 || h <= 0) return;
            c.drawColor(SpotifyStyle.background());
            c.save(); c.translate((getWidth() - w) / 2f, (getHeight() - h) / 2f); c.clipRect(0, 0, w, h);
            if (image != null) { image.setBounds(0, 0, w, h); image.draw(c); }
            c.scale(w / 180f, h / 360f);
            if (value != null && image != null) {
                int accent = SpotifyStyle.accent(), surface = SpotifyStyle.surface();
                HomeHeaderSurface.Design hd = header == null ? HomeHeaderSurface.load(getContext()) : header;
                float dp = 180f / Math.max(1f, m.widthPixels / m.density);
                if (hd.style == HomeHeaderSurface.ORIGINAL) rect(c, 2, 2, 178, 48, surface, 60, 0);
                else HomeHeaderSurface.drawDesign(c, paint, 0, 0, 180, 46, 16, 46, dp, hd, surface, accent);
                text(c, "03:19", 7, 12, 7, Color.WHITE, false);
                float pad = hd.style == HomeHeaderSurface.ORIGINAL ? 0 : hd.spacing * dp;
                c.save(); c.clipRect(pad, 16, 180-pad, 48); c.translate(pad, 0);
                rect(c, 7, 23, 22, 38, accent, 100, 8);
                String[] chips = {"All", "Random", "Music"};
                for (int i=0;i<chips.length;i++) {
                    rect(c, 27+i*49, 22, 72+i*49, 39, i==0?accent:surface, 100, 9);
                    text(c, chips[i], 32+i*49, 33, 8, i==0?SpotifyStyle.onColor(accent):Color.WHITE, false);
                }
                c.restore();
                String[] names = {"DJ", "Kylie Mix", "80s Pop", "French House", "Glitch Pop", "Indie"};
                int[] colors = {0xff376dba,0xffa14668,0xff358963,0xffa17a52,0xff8464b1,0xff8c708c};
                for (int i=0;i<names.length;i++) {
                    int x=6+(i%2)*86, y=52+(i/2)*31;
                    rect(c,x,y,x+82,y+27,surface,value.opacity,3);
                    rect(c,x,y,x+26,y+27,colors[i],100,2);
                    text(c,names[i],x+29,y+16,7,Color.WHITE,true);
                }
                text(c,"Your top mixes",7,163,12,Color.WHITE,true);
                for (int i=0;i<3;i++) rect(c,7+57*i,174,56+57*i,225,colors[i],100,3);
                text(c,"Made for you",7,248,12,Color.WHITE,true);
                for (int i=0;i<3;i++) rect(c,7+57*i,260,56+57*i,300,colors[i+3],100,3);
                rect(c,5,308,175,332,surface,90,4);
                text(c,"Now playing",12,323,8,Color.WHITE,true);
                rect(c,0,337,180,360,Color.BLACK,55,0);
                text(c,"Home       Search       Library",9,352,9,Color.WHITE,false);
            }
            if (message != null) {
                rect(c,0,280,180,305,Color.BLACK,85,0);
                text(c,message,5,295,8,Color.WHITE,false);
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
