package app.spicetify.extension.spotify.settings;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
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
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import app.spicetify.extension.spotify.theme.HomeHeaderSurface;
import app.spicetify.extension.spotify.theme.ThemeBackground;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static app.spicetify.extension.spotify.theme.HomeHeaderSurface.*;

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
        final Map<String, HomeHeaderSurface.Design> presets;
        final HomeHeaderSurface.Design[] styleDrafts = new HomeHeaderSurface.Design[HomeHeaderSurface.LAST_STYLE + 1];
        final Handler main = new Handler(Looper.getMainLooper());
        final ExecutorService worker = Executors.newSingleThreadExecutor();
        final Preview preview;
        final LinearLayout controls;
        ThemeBackground.Adjustments draft;
        Bitmap source, blurred;
        int blurredStrength = -1;
        boolean closed, before;
        boolean keepColorsAcrossStyles = true;
        int generation;
        Runnable pending;
        Button compare;
        boolean enlarged;

        Editor(SpicetifySettingsScreen activity, boolean headerOnly) {
            this.activity = activity;
            this.headerOnly = headerOnly;
            presets = headerOnly ? HomeHeaderSurface.loadPresets(activity) : new java.util.TreeMap<>();
            originalHeader = HomeHeaderSurface.load(activity);
            draftHeader = originalHeader;
            if (headerOnly) for (int i = CLEAR; i <= LAST_STYLE; i++) styleDrafts[i] = HomeHeaderSurface.loadStyle(activity, i);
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
            body.setPadding(SpotifyStyle.dp(activity, 12), SpotifyStyle.dp(activity, 8), SpotifyStyle.dp(activity, 12), 0);
            LinearLayout outer = SpotifyStyle.column(activity);
            outer.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
            body.addView(preview, new LinearLayout.LayoutParams(-1, 0, headerOnly ? 0.85f : 1f));
            LinearLayout actions = new LinearLayout(activity);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            compare = compactButton("Before / after", false);
            compare.setOnClickListener(v -> { before = !before; updateCompare(); render(); });
            addAction(actions, compare, false);
            Button reset = compactButton(headerOnly ? "Reset style" : "Reset", false);
            addAction(actions, reset, true);
            Button expand = compactButton("Enlarge", false);
            if (!headerOnly) addAction(actions, expand, true);
            body.addView(actions, actionRowParams());
            if (headerOnly) {
                Button detail = compactButton("Show full Home", false);
                detail.setOnClickListener(v -> {
                    preview.headerDetail = !preview.headerDetail;
                    detail.setText(preview.headerDetail ? "Show full Home" : "Show header detail");
                    sizePreview();
                    preview.invalidate();
                });
                LinearLayout second = new LinearLayout(activity);
                second.setOrientation(LinearLayout.HORIZONTAL);
                addAction(second, expand, false);
                addAction(second, detail, true);
                body.addView(second, actionRowParams());
            }
            ScrollView scroll = new ScrollView(activity);
            scroll.setFillViewport(false);
            scroll.setClipToPadding(true);
            scroll.setPadding(0, SpotifyStyle.dp(activity, 8), 0, SpotifyStyle.dp(activity, 12));
            scroll.addView(controls, new ScrollView.LayoutParams(-1, -2));
            body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.2f));
            expand.setOnClickListener(v -> {
                enlarged = scroll.getVisibility() == View.VISIBLE;
                scroll.setVisibility(enlarged ? View.GONE : View.VISIBLE);
                expand.setText(enlarged ? "Controls" : "Enlarge");
                sizePreview();
            });
            reset.setOnClickListener(v -> {
                if (headerOnly) draftHeader = HomeHeaderSurface.defaults(draftHeader.style);
                else draft = new ThemeBackground.Adjustments(false, 0, 50, 25, 100, 50, 50, true);
                before = false;
                updateCompare();
                buildControls();
                scroll.scrollTo(0, 0);
                render();
            });
            buildControls();
            LinearLayout footer = new LinearLayout(activity);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            footer.setBackgroundColor(SpotifyStyle.elevated());
            Button cancel = compactButton("Cancel", false);
            cancel.setOnClickListener(v -> dialog.cancel());
            LinearLayout footerInner = new LinearLayout(activity);
            footerInner.setOrientation(LinearLayout.HORIZONTAL);
            int gap = SpotifyStyle.dp(activity, 12);
            footerInner.setPadding(gap, SpotifyStyle.dp(activity, 6), gap, SpotifyStyle.dp(activity, 8));
            footer.addView(footerInner, new LinearLayout.LayoutParams(-1, -2));
            addAction(footerInner, cancel, false);
            Button apply = compactButton("Apply", true);
            apply.setOnClickListener(v -> {
                if (source == null) { Toast.makeText(activity, "Background is not ready.", Toast.LENGTH_SHORT).show(); return; }
                if (headerOnly) {
                    styleDrafts[draftHeader.style] = draftHeader;
                    HomeHeaderSurface.saveAll(activity, draftHeader, styleDrafts, presets);
                } else {
                    ThemeBackground.saveAdjustments(activity, draft);
                }
                PatchSettings.markRestartRequired();
                activity.refresh();
                dialog.dismiss();
            });
            addAction(footerInner, apply, true);
            dialog.setContentView(SpotifyStyle.screen(dialog, headerOnly ? "Home Header Studio" : "Live Studio", outer, footer, false));
            dialog.setOnDismissListener(ignored -> close());
            dialog.show();
            sizePreview();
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

        void sizePreview() {
            if (!headerOnly) return;
            android.util.DisplayMetrics m = activity.getResources().getDisplayMetrics();
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) preview.getLayoutParams();
            if (preview.headerDetail && !enlarged) {
                float width = Math.max(1, m.widthPixels - SpotifyStyle.dp(activity, 24));
                lp.height = Math.round(Math.min(width * 160f / (m.widthPixels / m.density), m.heightPixels * .24f));
                lp.weight = 0;
            } else {
                lp.height = 0;
                lp.weight = .85f;
            }
            preview.setLayoutParams(lp);
        }

        LinearLayout.LayoutParams actionRowParams() {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = SpotifyStyle.dp(activity, 6);
            return lp;
        }

        void addAction(LinearLayout row, Button button, boolean gap) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (gap) lp.setMarginStart(SpotifyStyle.dp(activity, 6));
            row.addView(button, lp);
        }

        Button compactButton(String label, boolean primary) {
            Button button = new Button(activity);
            button.setText(label);
            SpotifyStyle.style(button, primary);
            int pad = SpotifyStyle.dp(activity, 6);
            button.setPadding(pad, SpotifyStyle.dp(activity, 4), pad, SpotifyStyle.dp(activity, 4));
            button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            button.setMaxLines(2);
            button.setGravity(Gravity.CENTER);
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
            controls.addView(SpotifyStyle.body(activity, "Header style · native filters are preserved."));
            Button styleButton = compactButton("Style · " + STYLE_NAMES[draftHeader.style], false);
            controls.addView(styleButton, actionRowParams());
            styleButton.setOnClickListener(v -> new AlertDialog.Builder(activity).setTitle("Header style")
                    .setSingleChoiceItems(java.util.Arrays.copyOfRange(STYLE_NAMES, CLEAR, LAST_STYLE + 1),
                            draftHeader.style - CLEAR, (dialog, which) -> {
                                int nextStyle = which + CLEAR;
                                styleDrafts[draftHeader.style] = draftHeader;
                                HomeHeaderSurface.Design target = styleDrafts[nextStyle];
                                if (keepColorsAcrossStyles && draftHeader.style != CLEAR && nextStyle != CLEAR) {
                                    target = HomeHeaderSurface.copyColorsAndEffects(target, draftHeader);
                                }
                                draftHeader = target;
                                dialog.dismiss();
                                buildControls();
                                edited();
                            }).setNegativeButton("Cancel", null).show());

            SpotifyStyle.toggleRow(controls, "Keep colors across layouts",
                    "Keep active palette, gradient and glow when testing other header shapes.",
                    keepColorsAcrossStyles,
                    (button, checked) -> keepColorsAcrossStyles = checked);

            Button manage = compactButton("Manage presets (" + presets.size() + ")", false);
            controls.addView(manage, actionRowParams());
            manage.setOnClickListener(v -> managePresets());

            int style = draftHeader.style;
            if (style != CLEAR) {
                if (style != GRADIENT) {
                    SpotifyStyle.toggleRow(controls, "Gradient fill", "Same shape and spacing, with multiple colors.", draftHeader.fillGradient,
                            (button, checked) -> {
                                draftHeader = draftHeader.with(FILL_GRADIENT, checked ? 1 : 0);
                                buildControls();
                                edited();
                            });
                }
                boolean gradient = draftHeader.usesGradient();
                if (gradient) {
                    LinearLayout quickRow = new LinearLayout(activity);
                    quickRow.setOrientation(LinearLayout.HORIZONTAL);
                    Button palette = compactButton("Color palettes (" + PALETTE_NAMES.length + ")", false);
                    palette.setOnClickListener(v -> choosePalette());
                    Button effects = compactButton("Effect presets (" + EFFECT_NAMES.length + ")", false);
                    effects.setOnClickListener(v -> chooseEffect());
                    addAction(quickRow, palette, false);
                    addAction(quickRow, effects, true);
                    controls.addView(quickRow, actionRowParams());

                    headerChoice("Gradient style", GRADIENT_MODES, draftHeader.gradientMode, GRADIENT_MODE, true);
                }

                String firstLabel = (style == EDITORIAL || style == BRACKETS) ? "Line color" : "Surface color";
                String lastLabel = "End";
                if (gradient) {
                    if (draftHeader.gradientMode == REFLECTED_GRADIENT) { firstLabel = "Center color"; lastLabel = "Edge"; }
                    else if (draftHeader.radial()) { firstLabel = "Glow color"; lastLabel = "Outer"; }
                    else firstLabel = "Start color";
                }
                headerColorControl(firstLabel, COLOR_CHOICE, CUSTOM_COLOR, draftHeader.colorChoice, draftHeader.customColor);
                headerSlider(firstLabel.replace("color", "opacity"), 0, 100, draftHeader.opacity, "%", OPACITY);

                if (gradient) {
                    int count = draftHeader.middleEnabled ? 3 + draftHeader.value(EXTRA) : 2;
                    Button stops = compactButton("Colors · " + count, false);
                    controls.addView(stops, actionRowParams());
                    stops.setOnClickListener(v -> new AlertDialog.Builder(activity).setTitle("Gradient colors")
                            .setSingleChoiceItems(new String[]{"2", "3", "4", "5"}, count - 2, (dialog, which) -> {
                                draftHeader = draftHeader.with(MIDDLE_ENABLED, which == 0 ? 0 : 1).with(EXTRA, Math.max(0, which - 1));
                                dialog.dismiss();
                                buildControls();
                                edited();
                            }).setNegativeButton("Cancel", null).show());
                    if (count >= 4) extraStop("Second", EARLY_CHOICE, EARLY_COLOR, EARLY_ALPHA);
                    if (count >= 3) extraStop(count == 3 ? "Middle" : "Third", MIDDLE_CHOICE, MIDDLE_COLOR, MIDDLE_OPACITY);
                    if (count == 5) extraStop("Fourth", LATE_CHOICE, LATE_COLOR, LATE_ALPHA);
                    headerColorControl(lastLabel + " color", END_CHOICE, END_COLOR, draftHeader.endChoice, draftHeader.endColor);
                    headerSlider(lastLabel + " opacity", 0, 100, draftHeader.endOpacity, "%", END_OPACITY);

                    if (draftHeader.usesOrigin()) {
                        headerChoice(draftHeader.radial() ? "Glow origin" : "Gradient origin", GLOW_ORIGINS, draftHeader.glowOrigin, GLOW_ORIGIN, false);
                    }
                    if (!draftHeader.radial() && draftHeader.gradientMode != ANGULAR_GRADIENT && draftHeader.gradientMode != AURORA_GRADIENT) {
                        headerChoice("Direction", DIRECTIONS, draftHeader.direction, DIRECTION, true);
                    }
                    if (draftHeader.usesAngle()) {
                        angleControl("Fill angle", ANGLE);
                    }
                    String midpointLabel = draftHeader.gradientMode == REFLECTED_GRADIENT ? "Reflection balance"
                            : draftHeader.radial() ? "Glow transition"
                            : draftHeader.gradientMode == SPLIT_GRADIENT ? "Split position" : "Transition midpoint";
                    headerSlider(midpointLabel, 5, 95, draftHeader.midpoint, "%", MIDPOINT);
                    if (count >= 4) {
                        headerSlider("Stop distribution skew", -40, 40, draftHeader.value(STOP_BIAS), "%", STOP_BIAS);
                    }
                    controls.addView(SpotifyStyle.body(activity, "Theme at later stops inherits the first color. Palettes change colors only; Effect presets keep your colors untouched."));
                }

                if (style == FLOATING) headerSlider("Corner radius", 0, 22, Math.min(draftHeader.radius, 22), " dp", RADIUS);
                if (style == PILLS) headerSlider("Tray corner radius", 8, 22, clampRange(draftHeader.radius, 8, 22), " dp", RADIUS);
                if (style == SEGMENTED) headerSlider("Corner radius", 4, 18, clampRange(draftHeader.radius, 4, 18), " dp", RADIUS);
                if (style == PRISM_DOCK) headerSlider("Bottom corner radius", 0, 22, Math.min(draftHeader.radius, 22), " dp", RADIUS);
                if (style == GLASS_LAYERS) headerSlider("Corner radius", 0, 18, Math.min(draftHeader.radius, 18), " dp", RADIUS);
                if (style == HORIZON) headerSlider("Ribbon corner radius", 6, 20, clampRange(draftHeader.radius, 6, 20), " dp", RADIUS);

                if (style == FLOATING || style == SOLID || style == PILLS || style == SEGMENTED || style == PRISM_DOCK || style == GLASS_LAYERS || style == HORIZON) {
                    SpotifyStyle.toggleRow(controls, "Outline", "Independent from the surface fill.", draftHeader.outline,
                            (button, checked) -> { draftHeader = draftHeader.with(OUTLINE, checked ? 1 : 0); buildControls(); edited(); });
                    if (draftHeader.outline) {
                        SpotifyStyle.toggleRow(controls, "Gradient outline", "Two independent colors along the existing border.", draftHeader.outlineGradient,
                                (button, checked) -> { draftHeader = draftHeader.with(OUTLINE_GRADIENT, checked ? 1 : 0); buildControls(); edited(); });
                        headerColorControl(draftHeader.outlineGradient ? "Outline start color" : "Outline color", BORDER_CHOICE, BORDER_COLOR, draftHeader.borderChoice, draftHeader.borderColor);
                        headerSlider(draftHeader.outlineGradient ? "Outline start opacity" : "Outline opacity", 0, 100, draftHeader.borderOpacity, "%", BORDER_OPACITY);
                        if (draftHeader.outlineGradient) {
                            headerColorControl("Outline end color", BORDER_END_CHOICE, BORDER_END_COLOR, draftHeader.borderEndChoice, draftHeader.borderEndColor);
                            headerSlider("Outline end opacity", 0, 100, draftHeader.borderEndOpacity, "%", BORDER_END_OPACITY);
                            headerChoice("Outline direction", DIRECTIONS, draftHeader.borderDirection, BORDER_DIRECTION, true);
                            if (draftHeader.borderDirection == CUSTOM_ANGLE) angleControl("Outline angle", EDGE_ANGLE);
                        }
                        headerSlider("Outline thickness", 0, 4, Math.min(draftHeader.borderWidth, 4), " dp", BORDER_WIDTH);
                    }
                }

                SpotifyStyle.toggleRow(controls, "Edge glow", "Soft light radiating along the shape, independent of fill opacity.", draftHeader.value(GLOW) == 1,
                        (button, checked) -> { draftHeader = draftHeader.with(GLOW, checked ? 1 : 0); buildControls(); edited(); });
                if (draftHeader.value(GLOW) == 1) {
                    SpotifyStyle.toggleRow(controls, "Gradient glow", "Blend two glow colors across the aura.", draftHeader.value(GLOW_GRADIENT) == 1,
                            (button, checked) -> { draftHeader = draftHeader.with(GLOW_GRADIENT, checked ? 1 : 0); buildControls(); edited(); });
                    headerColorControl(draftHeader.value(GLOW_GRADIENT) == 1 ? "Glow start tint" : "Glow tint",
                            GLOW_CHOICE, GLOW_COLOR, draftHeader.value(GLOW_CHOICE), draftHeader.value(GLOW_COLOR));
                    if (draftHeader.value(GLOW_GRADIENT) == 1) {
                        headerColorControl("Glow end tint", GLOW_SECOND_CHOICE, GLOW_SECOND_COLOR,
                                draftHeader.value(GLOW_SECOND_CHOICE), draftHeader.value(GLOW_SECOND_COLOR));
                    }
                    headerSlider("Glow intensity", 0, 100, draftHeader.value(GLOW_POWER), "%", GLOW_POWER);
                    headerSlider("Glow reach", 1, 10, draftHeader.value(GLOW_SIZE), " dp", GLOW_SIZE);
                    headerSlider("Glow softness", 0, 100, draftHeader.value(GLOW_SPREAD), "%", GLOW_SPREAD);
                }

                if (style == EDITORIAL || style == SEGMENTED || style == BRACKETS || style == HORIZON) {
                    headerSlider(style == BRACKETS ? "Bracket thickness" : style == HORIZON ? "Beacon thickness" : "Accent thickness",
                            1, 4, Math.min(draftHeader.lineWidth, 4), " dp", LINE_WIDTH);
                }
            }
            controls.addView(SpotifyStyle.body(activity, styleDescription(style)));
            controls.addView(SpotifyStyle.body(activity, "Sample of the Home header, not a screenshot. Apply saves style edits and preset changes; Cancel discards them. Restart to see the real layout."));
        }

        private static int clampRange(int val, int lo, int hi) { return Math.max(lo, Math.min(hi, val)); }

        private static String styleDescription(int style) {
            switch (style) {
                case PILLS: return "Separate circle around your profile and pill behind the filter group.";
                case SEGMENTED: return "Squircle profile badge paired with a filter tray and bottom accent bar.";
                case PRISM_DOCK: return "Status-free visor with crisp top bevel and rounded lower corners.";
                case GLASS_LAYERS: return "Offset dual-plane depth stack with frosted glass sheen.";
                case BRACKETS: return "Retrofuturistic corner brackets framing a low-tint filter core.";
                case HORIZON: return "Atmospheric top veil with glowing beacon pillar and asymmetric chip ribbon.";
                case EDITORIAL: return "Line aligned with the Home cards, below the filters.";
                default: return "Automatic filter spacing. Scroll horizontally if more filters are available.";
            }
        }

        void angleControl(String title, int field) {
            headerSlider(title, 0, 359, draftHeader.value(field), "°", field);
            controls.addView(SpotifyStyle.body(activity, "0° →   90° ↓   180° ←   270° ↑"));
        }

        void extraStop(String title, int choice, int color, int opacity) {
            headerColorControl(title + " color", choice, color, draftHeader.value(choice), draftHeader.value(color));
            headerSlider(title + " opacity", 0, 100, draftHeader.value(opacity), "%", opacity);
        }

        void headerChoice(String title, String[] options, int current, int field, boolean rebuild) {
            Button button = compactButton(title + ": " + options[current], false);
            controls.addView(button, actionRowParams());
            button.setOnClickListener(v -> new AlertDialog.Builder(activity).setTitle(title)
                    .setSingleChoiceItems(options, draftHeaderValue(field), (dialog, which) -> {
                        draftHeader = draftHeader.with(field, which);
                        dialog.dismiss();
                        if (rebuild) buildControls();
                        else button.setText(title + ": " + options[which]);
                        edited();
                    }).setNegativeButton("Cancel", null).show());
        }

        int draftHeaderValue(int field) {
            switch (field) {
                case GRADIENT_MODE: return draftHeader.gradientMode;
                case GLOW_ORIGIN: return draftHeader.glowOrigin;
                case BORDER_DIRECTION: return draftHeader.borderDirection;
                default: return draftHeader.direction;
            }
        }

        void choosePalette() {
            android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(
                    activity, android.R.layout.simple_list_item_1, PALETTE_NAMES) {
                @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                    TextView text = (TextView) super.getView(position, convertView, parent);
                    android.graphics.drawable.GradientDrawable strip = new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, HomeHeaderSurface.paletteColors(position));
                    strip.setCornerRadius(SpotifyStyle.dp(activity, 6));
                    strip.setBounds(0, 0, SpotifyStyle.dp(activity, 68), SpotifyStyle.dp(activity, 24));
                    text.setCompoundDrawablesRelative(null, null, strip, null);
                    text.setCompoundDrawablePadding(SpotifyStyle.dp(activity, 12));
                    return text;
                }
            };
            new AlertDialog.Builder(activity).setTitle("Color palettes · keeps effect & stop count")
                    .setAdapter(adapter, (dialog, which) -> {
                        draftHeader = HomeHeaderSurface.applyPalette(draftHeader, which);
                        buildControls();
                        edited();
                    }).setNegativeButton("Cancel", null).show();
        }

        void chooseEffect() {
            new AlertDialog.Builder(activity).setTitle("Effect presets · keeps selected colors")
                    .setItems(EFFECT_NAMES, (dialog, which) -> {
                        draftHeader = HomeHeaderSurface.applyEffect(draftHeader, which);
                        buildControls();
                        edited();
                    }).setNegativeButton("Cancel", null).show();
        }

        void managePresets() {
            String[] actions = {"Save as new preset", "Load preset", "Delete preset", "Export current design", "Import design"};
            new AlertDialog.Builder(activity).setTitle("Header presets").setItems(actions, (dialog, which) -> {
                switch (which) {
                    case 0: namePreset(); break;
                    case 1: choosePreset(false); break;
                    case 2: choosePreset(true); break;
                    case 3:
                        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (clipboard != null) {
                            clipboard.setPrimaryClip(ClipData.newPlainText("Header design", HomeHeaderSurface.encode(draftHeader)));
                            Toast.makeText(activity, "Design copied", Toast.LENGTH_SHORT).show();
                        }
                        break;
                    case 4: importPreset(); break;
                    default: break;
                }
            }).setNegativeButton("Cancel", null).show();
        }

        void namePreset() {
            EditText name = new EditText(activity);
            SpotifyStyle.style(name);
            name.setSingleLine(true);
            name.setHint("Preset name");
            AlertDialog d = new AlertDialog.Builder(activity).setTitle("Save as new preset").setView(name)
                    .setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
            d.show();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String key = name.getText().toString().trim();
                if (key.isEmpty() || key.length() > 60) { name.setError("Use 1–60 characters"); return; }
                if (presets.containsKey(key)) { name.setError("Choose a different name"); return; }
                if (presets.size() >= 50) { name.setError("Maximum 50 presets"); return; }
                presets.put(key, draftHeader);
                d.dismiss();
                buildControls();
            });
        }

        void choosePreset(boolean delete) {
            if (presets.isEmpty()) { Toast.makeText(activity, "No saved presets", Toast.LENGTH_SHORT).show(); return; }
            String[] names = presets.keySet().toArray(new String[0]);
            new AlertDialog.Builder(activity).setTitle(delete ? "Delete preset" : "Load preset").setItems(names, (dialog, which) -> {
                String name = names[which];
                if (delete) {
                    new AlertDialog.Builder(activity).setTitle("Delete " + name + "?")
                            .setNegativeButton("Cancel", null).setPositiveButton("Delete", (confirm, button) -> {
                                presets.remove(name);
                                buildControls();
                            }).show();
                } else {
                    usePreset(presets.get(name));
                }
            }).setNegativeButton("Cancel", null).show();
        }

        void usePreset(HomeHeaderSurface.Design design) {
            if (design == null) return;
            styleDrafts[draftHeader.style] = draftHeader;
            draftHeader = design;
            styleDrafts[design.style] = design;
            buildControls();
            edited();
        }

        void importPreset() {
            EditText input = new EditText(activity);
            SpotifyStyle.style(input);
            input.setHint("Paste exported design JSON");
            input.setMinLines(3);
            input.setMaxLines(6);
            AlertDialog d = new AlertDialog.Builder(activity).setTitle("Import design").setView(input)
                    .setNegativeButton("Cancel", null).setPositiveButton("Import", null).create();
            d.show();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                try {
                    HomeHeaderSurface.Design design = HomeHeaderSurface.decode(input.getText().toString());
                    d.dismiss();
                    usePreset(design);
                } catch (IllegalArgumentException ex) {
                    input.setError("Invalid or unsupported header design");
                }
            });
        }

        String hexColor(int color) { return String.format(Locale.ROOT, "#%06X", color & 0xffffff); }

        void headerColorControl(String title, int choiceField, int customField, int choice, int custom) {
            Button button = compactButton(title + ": " + (choice == 4 ? hexColor(custom) : COLOR_NAMES[choice]), false);
            int theme = SpotifyStyle.surface(), accent = SpotifyStyle.accent();
            int base = (choiceField == END_CHOICE || choiceField == MIDDLE_CHOICE || choiceField == EARLY_CHOICE || choiceField == LATE_CHOICE)
                    ? HomeHeaderSurface.designColor(draftHeader, theme, accent)
                    : choiceField == BORDER_END_CHOICE ? HomeHeaderSurface.resolveColor(draftHeader.borderChoice, draftHeader.borderColor, theme, accent)
                    : choiceField == GLOW_SECOND_CHOICE ? HomeHeaderSurface.resolveColor(draftHeader.value(GLOW_CHOICE), draftHeader.value(GLOW_COLOR), theme, accent)
                    : choiceField == COLOR_CHOICE && draftHeader.style == EDITORIAL ? accent : theme;
            int shown = HomeHeaderSurface.resolveColor(choice, custom, base, accent);
            android.graphics.drawable.GradientDrawable swatch = new android.graphics.drawable.GradientDrawable();
            swatch.setColor(shown);
            swatch.setCornerRadius(SpotifyStyle.dp(activity, 6));
            swatch.setStroke(SpotifyStyle.dp(activity, 1), 0xffaaaaaa);
            swatch.setBounds(0, 0, SpotifyStyle.dp(activity, 24), SpotifyStyle.dp(activity, 24));
            button.setCompoundDrawablesRelative(swatch, null, null, null);
            button.setCompoundDrawablePadding(SpotifyStyle.dp(activity, 8));
            controls.addView(button, actionRowParams());
            button.setOnClickListener(v -> new AlertDialog.Builder(activity).setTitle(title)
                    .setSingleChoiceItems(COLOR_NAMES, choice, (dialog, which) -> {
                        dialog.dismiss();
                        if (which == 4) showColorPicker(title, choiceField, customField, choice == 4 ? custom : shown);
                        else { draftHeader = draftHeader.with(choiceField, which); buildControls(); edited(); }
                    }).setNegativeButton("Cancel", null).show());
        }

        void showColorPicker(String title, int choiceField, int customField, int initial) {
            LinearLayout panel = SpotifyStyle.column(activity);
            int padding = SpotifyStyle.dp(activity, 16);
            panel.setPadding(padding, padding, padding, padding);
            View swatch = new View(activity);
            panel.addView(swatch, new LinearLayout.LayoutParams(-1, SpotifyStyle.dp(activity, 48)));
            EditText hex = new EditText(activity);
            SpotifyStyle.style(hex);
            hex.setSingleLine(true);
            hex.setText(hexColor(initial));
            hex.setContentDescription("Hex color");
            panel.addView(hex, actionRowParams());
            int[] color = {initial | 0xff000000};
            float[] hsl = ColorMath.toHsl(color[0]);
            SeekBar[] channels = new SeekBar[6];
            TextView[] labels = new TextView[6];
            boolean[] syncing = {false};
            String[] names = {"Hue", "Saturation", "Lightness", "Red", "Green", "Blue"};
            int[] maxima = {359, 100, 100, 255, 255, 255};
            LinearLayout perceptual = SpotifyStyle.column(activity), rgb = SpotifyStyle.column(activity);
            panel.addView(SpotifyStyle.body(activity, "Lightness adjusts black to white; opacity remains a separate surface control."));
            panel.addView(perceptual);
            Button toggle = compactButton("Show RGB controls", false);
            panel.addView(toggle, actionRowParams());
            panel.addView(rgb);
            rgb.setVisibility(View.GONE);
            toggle.setOnClickListener(v -> {
                boolean show = rgb.getVisibility() != View.VISIBLE;
                rgb.setVisibility(show ? View.VISIBLE : View.GONE);
                toggle.setText(show ? "Hide RGB controls" : "Show RGB controls");
            });
            Runnable refresh = () -> {
                int[] values = {Math.round(hsl[0]) % 360, Math.round(hsl[1] * 100), Math.round(hsl[2] * 100), Color.red(color[0]), Color.green(color[0]), Color.blue(color[0])};
                swatch.setBackgroundColor(color[0]);
                for (int i = 0; i < 6; i++) {
                    channels[i].setProgress(values[i]);
                    labels[i].setText(names[i] + ": " + values[i] + (i == 0 ? "°" : i < 3 ? "%" : ""));
                }
                channels[0].setProgressTintList(ColorStateList.valueOf(ColorMath.fromHsl(hsl[0], 1, .5f)));
                channels[1].setProgressTintList(ColorStateList.valueOf(ColorMath.fromHsl(hsl[0], hsl[1], .5f)));
                channels[2].setProgressTintList(ColorStateList.valueOf(color[0]));
            };
            for (int i = 0; i < 6; i++) {
                final int channel = i;
                LinearLayout section = i < 3 ? perceptual : rgb;
                labels[i] = SpotifyStyle.body(activity, names[i]);
                section.addView(labels[i]);
                SeekBar seek = new SeekBar(activity);
                channels[i] = seek;
                seek.setMax(maxima[i]);
                seek.setContentDescription(names[i]);
                section.addView(seek, new LinearLayout.LayoutParams(-1, SpotifyStyle.dp(activity, 40)));
                seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(SeekBar b, int value, boolean fromUser) {
                        if (!fromUser || syncing[0]) return;
                        if (channel < 3) {
                            hsl[channel] = channel == 0 ? value : value / 100f;
                            color[0] = ColorMath.fromHsl(hsl[0], hsl[1], hsl[2]);
                        } else {
                            int[] v = {Color.red(color[0]), Color.green(color[0]), Color.blue(color[0])};
                            v[channel - 3] = value;
                            color[0] = Color.rgb(v[0], v[1], v[2]);
                            ColorMath.syncHsl(color[0], hsl);
                        }
                        syncing[0] = true;
                        hex.setText(hexColor(color[0]));
                        hex.setError(null);
                        refresh.run();
                        syncing[0] = false;
                    }
                    @Override public void onStartTrackingTouch(SeekBar b) {}
                    @Override public void onStopTrackingTouch(SeekBar b) {}
                });
            }
            hex.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (syncing[0] || !s.toString().matches("#?[0-9a-fA-F]{6}")) return;
                    String raw = s.toString();
                    color[0] = Color.parseColor(raw.startsWith("#") ? raw : "#" + raw);
                    ColorMath.syncHsl(color[0], hsl);
                    syncing[0] = true;
                    refresh.run();
                    syncing[0] = false;
                    hex.setError(null);
                }
                @Override public void afterTextChanged(android.text.Editable e) {}
            });
            refresh.run();
            ScrollView scroll = new ScrollView(activity);
            scroll.addView(panel);
            AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(title).setView(scroll)
                    .setNegativeButton("Cancel", null).setPositiveButton("Use color", null).create();
            dialog.show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String raw = hex.getText().toString().trim();
                if (!raw.matches("#?[0-9a-fA-F]{6}")) { hex.setError("Enter six hexadecimal digits"); return; }
                int selected = Color.parseColor(raw.startsWith("#") ? raw : "#" + raw);
                draftHeader = draftHeader.with(choiceField, 4).with(customField, selected);
                dialog.dismiss();
                buildControls();
                edited();
            });
        }

        void headerSlider(String title, int min, int max, int value, String suffix, int field) {
            TextView label = SpotifyStyle.body(activity, title + ": " + sliderValue(value, field) + suffix);
            controls.addView(label);
            SeekBar bar = new SeekBar(activity);
            bar.setMax(max - min);
            bar.setProgress(value - min);
            bar.setContentDescription(title);
            ColorStateList tint = ColorStateList.valueOf(SpotifyStyle.accent());
            bar.setProgressTintList(tint);
            bar.setThumbTintList(tint);
            controls.addView(bar, new LinearLayout.LayoutParams(-1, SpotifyStyle.dp(activity, 40)));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seek, int v, boolean fromUser) {
                    v += min;
                    label.setText(title + ": " + sliderValue(v, field) + suffix);
                    if (!fromUser) return;
                    draftHeader = draftHeader.with(field, v);
                    edited();
                }
                @Override public void onStartTrackingTouch(SeekBar seek) { }
                @Override public void onStopTrackingTouch(SeekBar seek) { }
            });
        }

        String sliderValue(int v, int field) {
            return field == BORDER_WIDTH || field == LINE_WIDTH ? String.format(Locale.ROOT, "%.1f", v / 2f) : Integer.toString(v);
        }

        void slider(String title, int min, int max, int value, String suffix, int field) {
            TextView label = SpotifyStyle.body(activity, title + ": " + value + suffix);
            controls.addView(label);
            SeekBar bar = new SeekBar(activity);
            bar.setMax(max - min);
            bar.setProgress(value - min);
            bar.setContentDescription(title);
            ColorStateList tint = ColorStateList.valueOf(SpotifyStyle.accent());
            bar.setProgressTintList(tint);
            bar.setThumbTintList(tint);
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
                    blurred = result;
                    blurredStrength = value.strength;
                    preview.setImage(result, value);
                });
            });
            main.postDelayed(pending, 110);
        }

        void close() {
            closed = true;
            ++generation;
            if (pending != null) main.removeCallbacks(pending);
            worker.shutdownNow();
            source = null;
            blurred = null;
            preview.image = null;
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

        Preview(Context context) {
            super(context);
            setContentDescription("Background preview with sample Spotify Home layout");
        }

        void setImage(Bitmap bitmap, ThemeBackground.Adjustments options) {
            value = options;
            image = ThemeBackground.previewDrawable(bitmap, options);
            message = null;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            android.util.DisplayMetrics m = getResources().getDisplayMetrics();
            float logicalWidth = Math.max(1f, m.widthPixels / m.density);
            float logicalHeight = Math.max(logicalWidth, m.heightPixels / m.density);
            float viewport = headerDetail ? Math.min(logicalHeight, 160f) : logicalHeight;
            float scale = Math.min(getWidth() / logicalWidth, getHeight() / viewport);
            if (scale <= 0) return;
            float w = logicalWidth * scale, h = viewport * scale;
            c.drawColor(SpotifyStyle.background());
            c.save();
            c.translate((getWidth() - w) / 2f, (getHeight() - h) / 2f);
            c.clipRect(0, 0, w, h);
            c.scale(scale, scale);
            if (image != null) {
                image.setBounds(0, 0, Math.round(logicalWidth), Math.round(logicalHeight));
                image.draw(c);
            }
            if (value != null && image != null) {
                int accent = SpotifyStyle.accent(), surface = SpotifyStyle.surface();
                HomeHeaderSurface.Design hd = header == null ? HomeHeaderSurface.load(getContext()) : header;
                final float status = 36f, row = 48f, headerBottom = status + row;
                HomeHeaderSurface.RowGeometry geometry = HomeHeaderSurface.rowGeometry(Math.round(logicalWidth), 1f,
                        getResources().getConfiguration().fontScale, hd);
                c.save();
                c.clipRect(0, 0, logicalWidth, headerBottom);
                HomeHeaderSurface.drawAligned(c, paint, 0, 0, logicalWidth, headerBottom, status, headerBottom, 1f, hd, surface, accent,
                        geometry.inset + (32 - profileShift(hd.style, 1f)) * geometry.scale, false);
                c.restore();
                text(c, "10:18", 16, 24, 14, Color.WHITE, true);
                text(c, "100%", logicalWidth - 49, 24, 12, Color.WHITE, false);
                float pad = geometry.inset;
                c.save();
                c.clipRect(pad, status, logicalWidth - pad, headerBottom);
                c.translate(pad, status + row / 2f);
                c.scale(geometry.scale, geometry.scale);
                c.translate(0, -status - row / 2f);
                float shift = profileShift(hd.style, 1f);
                rect(c, 16 - shift, status + 8, 48 - shift, status + 40, accent, 100, 16);
                String[] chips = {"Tudo", "Random", "Música", "Podcasts"};
                float[] referenceWidths = {60f, 80f, 73f, 86f};
                float x = 60;
                for (int i = 0; i < chips.length; i++) {
                    paint.setTypeface(Typeface.DEFAULT);
                    paint.setTextSize(14);
                    float width = Math.max(referenceWidths[i], paint.measureText(chips[i]) + 24);
                    rect(c, x, status + 8, x + width, status + 40, i == 0 ? accent : 0xff303030, 100, 16);
                    text(c, chips[i], x + (width - paint.measureText(chips[i])) / 2, status + 29, 14,
                            i == 0 ? SpotifyStyle.onColor(accent) : Color.WHITE, false);
                    x += width + 8;
                }
                c.restore();
                String[] names = {"DJ", "Kylie Mix", "80s Pop", "French House", "Glitch Pop", "Indie", "Bloghouse", "Dance Mix"};
                int[] colors = {0xff376dba, 0xffa14668, 0xff358963, 0xffa17a52, 0xff8464b1, 0xff8c708c, 0xff6454a3, 0xff996477};
                float tileW = (logicalWidth - 40) / 2;
                for (int i = 0; i < names.length; i++) {
                    float tx = 16 + (i % 2) * (tileW + 8), y = headerBottom + 9 + (i / 2) * 56;
                    rect(c, tx, y, tx + tileW, y + 48, Color.WHITE, 12, 4);
                    rect(c, tx, y, tx + 48, y + 48, colors[i], 100, 4);
                    c.save();
                    c.clipRect(tx + 50, y, tx + tileW - 3, y + 48);
                    text(c, names[i], tx + 55, y + 29, 13, Color.WHITE, true);
                    c.restore();
                }
                float section = headerBottom + 270, cover = (logicalWidth - 48) / 2;
                text(c, "Seus mixes mais ouvidos", 16, section, 20, Color.WHITE, true);
                for (int i = 0; i < 3; i++) rect(c, 16 + (cover + 16) * i, section + 12, 16 + (cover + 16) * i + cover, section + 12 + cover, colors[i], 100, 4);
                float second = section + cover + 64;
                text(c, "Feito para você", 16, second, 20, Color.WHITE, true);
                for (int i = 0; i < 3; i++) rect(c, 16 + (cover + 16) * i, second + 12, 16 + (cover + 16) * i + cover, second + 12 + cover, colors[i + 3], 100, 4);
                float player = logicalHeight - 136;
                rect(c, 8, player, logicalWidth - 8, player + 56, surface, value.opacity, 5);
                rect(c, 16, player + 8, 56, player + 48, colors[4], 100, 4);
                text(c, "Now playing", 64, player + 25, 14, Color.WHITE, true);
                text(c, "Artist", 64, player + 43, 12, Color.WHITE, false);
                rect(c, 0, logicalHeight - 72, logicalWidth, logicalHeight, Color.BLACK, 55, 0);
                String[] nav = {"Início", "Buscar", "Biblioteca", "Criar"};
                for (int i = 0; i < nav.length; i++) {
                    paint.setTypeface(Typeface.DEFAULT);
                    paint.setTextSize(12);
                    float center = (i + .5f) * logicalWidth / 4;
                    text(c, nav[i], center - paint.measureText(nav[i]) / 2, logicalHeight - 36, 12, Color.WHITE, false);
                }
            }
            if (message != null) {
                float y = Math.max(0, viewport - 38);
                rect(c, 0, y, logicalWidth, viewport, Color.BLACK, 85, 0);
                text(c, message, 8, y + 23, 12, Color.WHITE, false);
            }
            c.restore();
        }

        void rect(Canvas c, float l, float t, float r, float b, int color, int alpha, float radius) {
            paint.setColor(color);
            paint.setAlpha(Math.round(alpha * 255 / 100f));
            c.drawRoundRect(l, t, r, b, radius, radius, paint);
        }

        void text(Canvas c, String text, float x, float y, float size, int color, boolean bold) {
            paint.setColor(color);
            paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            paint.setTextSize(size);
            c.drawText(text, x, y, paint);
        }
    }
}