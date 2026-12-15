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
import static app.spicetify.extension.spotify.theme.HomeHeaderSurface.*;
import android.widget.EditText;
import android.app.AlertDialog;
import java.util.Locale;
import java.util.Map;
import android.content.ClipboardManager;
import android.content.ClipData;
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
        final Map<String,HomeHeaderSurface.Design> presets;
        final HomeHeaderSurface.Design[] styleDrafts = new HomeHeaderSurface.Design[HomeHeaderSurface.SOLID + 1];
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
        boolean enlarged;

        Editor(SpicetifySettingsScreen activity, boolean headerOnly) {
            this.activity = activity; this.headerOnly = headerOnly;
            presets = headerOnly ? HomeHeaderSurface.loadPresets(activity) : new java.util.TreeMap<>();
            originalHeader = HomeHeaderSurface.load(activity); draftHeader = originalHeader;
            if (headerOnly) for (int i = CLEAR; i <= SOLID; i++) styleDrafts[i] = HomeHeaderSurface.loadStyle(activity, i);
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
            // screen() owns the outer insets; keep the editor padding on its inner column.
            LinearLayout outer = SpotifyStyle.column(activity);
            outer.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
            // One bounded scroll region; the preview and footer are siblings, not nested scrolls.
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
            scroll.setClipToPadding(false);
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
                before = false; updateCompare(); buildControls(); scroll.scrollTo(0, 0); render();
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
                if (headerOnly) { styleDrafts[draftHeader.style] = draftHeader; HomeHeaderSurface.saveAll(activity, draftHeader, styleDrafts, presets); }
                else ThemeBackground.saveAdjustments(activity, draft);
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
                lp.height = Math.round(Math.min(width * 160f / (m.widthPixels / m.density) , m.heightPixels * .24f));
                lp.weight = 0;
            } else { lp.height = 0; lp.weight = .85f; }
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
            controls.addView(SpotifyStyle.body(activity, "Header style · native filters are preserved. Each style remembers its own edits."));
            RadioGroup styles = new RadioGroup(activity);
            styles.setOrientation(LinearLayout.VERTICAL);
            for (int i = CLEAR; i <= SOLID; i++) {
                RadioButton radio = new RadioButton(activity); radio.setId(View.generateViewId());
                radio.setText(STYLE_NAMES[i]); SpotifyStyle.style(radio);
                styles.addView(radio); if (i == draftHeader.style) styles.check(radio.getId());
            }
            controls.addView(styles);
            Button manage = compactButton("Manage presets (" + presets.size() + ")",false);
            controls.addView(manage, actionRowParams()); manage.setOnClickListener(v->managePresets());
            styles.setOnCheckedChangeListener((g, id) -> {
                View v = g.findViewById(id); if (v == null) return;
                int index = g.indexOfChild(v) + CLEAR; if (index < CLEAR || index > SOLID) return;
                styleDrafts[draftHeader.style] = draftHeader;
                draftHeader = styleDrafts[index]; buildControls(); edited();
            });
            int style = draftHeader.style;
            if (style != CLEAR) {
                headerColorControl(style == GRADIENT ? "Start color" : "Surface color", COLOR_CHOICE, CUSTOM_COLOR, draftHeader.colorChoice, draftHeader.customColor);
                headerSlider(style == GRADIENT ? "Start opacity" : "Surface opacity", 0, 100, draftHeader.opacity, "%", OPACITY);
                if (style == FLOATING || style == SOLID || style == EDITORIAL) {
                    headerSlider("Surface side inset", 0, 20, draftHeader.inset, " dp", INSET);
                    headerSlider(style == EDITORIAL ? "Line bottom inset" : "Surface vertical inset", 0, 6, draftHeader.verticalInset, " dp", VERTICAL);
                }
                if (style == FLOATING || style == SOLID) {
                    headerSlider("Corner radius", 0, 32, draftHeader.radius, " dp", RADIUS);
                    SpotifyStyle.toggleRow(controls, "Outline", "Independent from the surface fill.", draftHeader.outline,
                            (button, checked) -> { draftHeader = draftHeader.with(OUTLINE,checked?1:0); buildControls(); edited(); });
                    if (draftHeader.outline) {
                        headerColorControl("Outline color", BORDER_CHOICE, BORDER_COLOR, draftHeader.borderChoice,draftHeader.borderColor);
                        headerSlider("Outline opacity",0,100,draftHeader.borderOpacity,"%",BORDER_OPACITY);
                        headerSlider("Outline thickness",0,8,draftHeader.borderWidth," dp",BORDER_WIDTH);
                    }
                }
                if (style == GRADIENT) {
                    headerColorControl("End color", END_CHOICE, END_COLOR, draftHeader.endChoice,draftHeader.endColor);
                    controls.addView(SpotifyStyle.body(activity,"Theme at the end follows the start color; choose Custom HEX for a separate color."));
                    headerSlider("End opacity",0,100,draftHeader.endOpacity,"%",END_OPACITY);
                    Button direction = compactButton("Direction: " + DIRECTIONS[draftHeader.direction],false);
                    controls.addView(direction, actionRowParams());
                    direction.setOnClickListener(v -> new AlertDialog.Builder(activity).setTitle("Gradient direction")
                            .setSingleChoiceItems(DIRECTIONS,draftHeader.direction,(dialog,which)->{
                                draftHeader = draftHeader.with(DIRECTION,which); direction.setText("Direction: "+DIRECTIONS[which]); dialog.dismiss(); edited();
                            }).setNegativeButton("Cancel",null).show());
                    headerSlider("Transition midpoint",5,95,draftHeader.midpoint,"%",MIDPOINT);
                }
                if (style == EDITORIAL) headerSlider("Line thickness",1,8,draftHeader.lineWidth," dp",LINE_WIDTH);
            }
            headerSlider("Filter row side padding",0,12,draftHeader.spacing," dp",SPACING);
            if (style == FLOATING || style == SOLID) controls.addView(SpotifyStyle.body(activity,"Inset surfaces reserve extra room for the filter row. Scroll horizontally to reach more filters."));
            controls.addView(SpotifyStyle.body(activity,"Sample of the Home header, not a screenshot. Apply saves style edits and preset changes; Cancel discards them. Load a preset and save under a new name to duplicate it. Restart to see the real layout."));
        }

        void managePresets() {
            String[] actions={"Save as new preset","Load preset","Delete preset","Export current design","Import design"};
            new AlertDialog.Builder(activity).setTitle("Header presets").setItems(actions,(dialog,which)->{
                switch(which){
                    case 0: namePreset(); break;
                    case 1: choosePreset(false); break;
                    case 2: choosePreset(true); break;
                    case 3:
                        ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
                        if(clipboard!=null){clipboard.setPrimaryClip(ClipData.newPlainText("Header design",HomeHeaderSurface.encode(draftHeader))); Toast.makeText(activity,"Design copied",Toast.LENGTH_SHORT).show();}
                        break;
                    case 4: importPreset(); break;
                    default: break;
                }
            }).setNegativeButton("Cancel",null).show();
        }
        void namePreset() {
            EditText name=new EditText(activity); SpotifyStyle.style(name); name.setSingleLine(true); name.setHint("Preset name");
            AlertDialog d=new AlertDialog.Builder(activity).setTitle("Save as new preset").setView(name)
                    .setNegativeButton("Cancel",null).setPositiveButton("Save",null).create(); d.show();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                String key=name.getText().toString().trim();
                if(key.isEmpty()||key.length()>60){name.setError("Use 1–60 characters");return;}
                if(presets.containsKey(key)){name.setError("Choose a different name");return;}
                if(presets.size()>=50){name.setError("Maximum 50 presets");return;}
                presets.put(key,draftHeader); d.dismiss(); buildControls();
            });
        }
        void choosePreset(boolean delete) {
            if(presets.isEmpty()){Toast.makeText(activity,"No saved presets",Toast.LENGTH_SHORT).show();return;}
            String[] names=presets.keySet().toArray(new String[0]);
            new AlertDialog.Builder(activity).setTitle(delete?"Delete preset":"Load preset").setItems(names,(dialog,which)->{
                String name=names[which];
                if(delete){new AlertDialog.Builder(activity).setTitle("Delete "+name+"?")
                        .setNegativeButton("Cancel",null).setPositiveButton("Delete",(confirm,button)->{presets.remove(name);buildControls();}).show();}
                else { usePreset(presets.get(name)); }
            }).setNegativeButton("Cancel",null).show();
        }
        void usePreset(HomeHeaderSurface.Design design) {
            if(design==null)return;
            styleDrafts[draftHeader.style]=draftHeader; draftHeader=design;
            styleDrafts[design.style]=design; buildControls(); edited();
        }
        void importPreset() {
            EditText input=new EditText(activity); SpotifyStyle.style(input); input.setHint("Paste exported design JSON"); input.setMinLines(3); input.setMaxLines(6);
            AlertDialog d=new AlertDialog.Builder(activity).setTitle("Import design").setView(input)
                    .setNegativeButton("Cancel",null).setPositiveButton("Import",null).create(); d.show();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try { HomeHeaderSurface.Design design=HomeHeaderSurface.decode(input.getText().toString()); d.dismiss(); usePreset(design); }
                catch(IllegalArgumentException ex){input.setError("Invalid or unsupported header design");}
            });
        }

        String hexColor(int color) { return String.format(Locale.ROOT,"#%06X",color & 0xffffff); }

        void headerColorControl(String title, int choiceField, int customField, int choice, int custom) {
            Button button = compactButton(title + ": " + (choice == 4 ? hexColor(custom) : COLOR_NAMES[choice]),false);
            int theme = SpotifyStyle.surface(), accent = SpotifyStyle.accent();
            int base = choiceField == END_CHOICE ? HomeHeaderSurface.designColor(draftHeader,theme,accent)
                    : choiceField == COLOR_CHOICE && draftHeader.style == EDITORIAL ? accent : theme;
            int shown = HomeHeaderSurface.resolveColor(choice,custom,base,accent);
            android.graphics.drawable.GradientDrawable swatch = new android.graphics.drawable.GradientDrawable();
            swatch.setColor(shown); swatch.setCornerRadius(SpotifyStyle.dp(activity,6));
            swatch.setStroke(SpotifyStyle.dp(activity,1),0xffaaaaaa);
            swatch.setBounds(0,0,SpotifyStyle.dp(activity,24),SpotifyStyle.dp(activity,24));
            button.setCompoundDrawablesRelative(swatch,null,null,null);
            button.setCompoundDrawablePadding(SpotifyStyle.dp(activity,8));
            controls.addView(button,actionRowParams());
            button.setOnClickListener(v -> new AlertDialog.Builder(activity).setTitle(title)
                    .setSingleChoiceItems(COLOR_NAMES,choice,(dialog,which)->{
                        dialog.dismiss();
                        if (which == 4) showColorPicker(title,choiceField,customField,choice == 4 ? custom : shown);
                        else { draftHeader = draftHeader.with(choiceField,which); buildControls(); edited(); }
                    }).setNegativeButton("Cancel",null).show());
        }

        void showColorPicker(String title, int choiceField, int customField, int initial) {
            LinearLayout panel = SpotifyStyle.column(activity);
            int padding=SpotifyStyle.dp(activity,16); panel.setPadding(padding,padding,padding,padding);
            View swatch = new View(activity); panel.addView(swatch,new LinearLayout.LayoutParams(-1,SpotifyStyle.dp(activity,48)));
            EditText hex = new EditText(activity); SpotifyStyle.style(hex); hex.setSingleLine(true); hex.setText(hexColor(initial));
            hex.setContentDescription("Hex color"); panel.addView(hex, actionRowParams());
            int[] color = {initial | 0xff000000};
            float[] hsl = ColorMath.toHsl(color[0]);
            SeekBar[] channels = new SeekBar[6]; TextView[] labels = new TextView[6];
            boolean[] syncing={false};
            String[] names={"Hue","Saturation","Lightness","Red","Green","Blue"};
            int[] maxima={359,100,100,255,255,255};
            LinearLayout perceptual = SpotifyStyle.column(activity), rgb = SpotifyStyle.column(activity);
            panel.addView(SpotifyStyle.body(activity,"Lightness adjusts black to white; opacity remains a separate surface control."));
            panel.addView(perceptual);
            Button toggle = compactButton("Show RGB controls",false); panel.addView(toggle,actionRowParams());
            panel.addView(rgb); rgb.setVisibility(View.GONE);
            toggle.setOnClickListener(v->{boolean show=rgb.getVisibility()!=View.VISIBLE; rgb.setVisibility(show?View.VISIBLE:View.GONE); toggle.setText(show?"Hide RGB controls":"Show RGB controls");});
            Runnable refresh = () -> {
                int[] values={Math.round(hsl[0])%360,Math.round(hsl[1]*100),Math.round(hsl[2]*100),Color.red(color[0]),Color.green(color[0]),Color.blue(color[0])};
                swatch.setBackgroundColor(color[0]);
                for(int i=0;i<6;i++) {
                    channels[i].setProgress(values[i]);
                    labels[i].setText(names[i]+": "+values[i]+(i==0?"°":i<3?"%":""));
                }
                channels[0].setProgressTintList(ColorStateList.valueOf(ColorMath.fromHsl(hsl[0],1,.5f)));
                channels[1].setProgressTintList(ColorStateList.valueOf(ColorMath.fromHsl(hsl[0],hsl[1],.5f)));
                channels[2].setProgressTintList(ColorStateList.valueOf(color[0]));
            };
            for(int i=0;i<6;i++) {
                final int channel=i; LinearLayout section=i<3?perceptual:rgb;
                labels[i]=SpotifyStyle.body(activity,names[i]); section.addView(labels[i]);
                SeekBar seek=new SeekBar(activity); channels[i]=seek; seek.setMax(maxima[i]); seek.setContentDescription(names[i]);
                section.addView(seek,new LinearLayout.LayoutParams(-1,SpotifyStyle.dp(activity,40)));
                seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                    @Override public void onProgressChanged(SeekBar b,int value,boolean fromUser){
                        if(!fromUser||syncing[0])return;
                        if(channel<3){hsl[channel]=channel==0?value:value/100f; color[0]=ColorMath.fromHsl(hsl[0],hsl[1],hsl[2]);}
                        else {
                            int[] v={Color.red(color[0]),Color.green(color[0]),Color.blue(color[0])}; v[channel-3]=value;
                            color[0]=Color.rgb(v[0],v[1],v[2]); ColorMath.syncHsl(color[0],hsl);
                        }
                        syncing[0]=true; hex.setText(hexColor(color[0])); hex.setError(null); refresh.run(); syncing[0]=false;
                    }
                    @Override public void onStartTrackingTouch(SeekBar b){}
                    @Override public void onStopTrackingTouch(SeekBar b){}
                });
            }
            hex.addTextChangedListener(new android.text.TextWatcher(){
                @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                    if(syncing[0]||!s.toString().matches("#?[0-9a-fA-F]{6}"))return;
                    String raw=s.toString(); color[0]=Color.parseColor(raw.startsWith("#")?raw:"#"+raw);
                    ColorMath.syncHsl(color[0],hsl); syncing[0]=true; refresh.run(); syncing[0]=false; hex.setError(null);
                }
                @Override public void afterTextChanged(android.text.Editable e){}
            }); refresh.run();
            ScrollView scroll = new ScrollView(activity); scroll.addView(panel);
            AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(title).setView(scroll)
                    .setNegativeButton("Cancel",null).setPositiveButton("Use color",null).create();
            dialog.show(); dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                String raw=hex.getText().toString().trim();
                if(!raw.matches("#?[0-9a-fA-F]{6}")){hex.setError("Enter six hexadecimal digits");return;}
                int selected=Color.parseColor(raw.startsWith("#")?raw:"#"+raw);
                draftHeader=draftHeader.with(choiceField,4).with(customField,selected); dialog.dismiss(); buildControls(); edited();
            });
        }

        void headerSlider(String title, int min, int max, int value, String suffix, int field) {
            TextView label = SpotifyStyle.body(activity, title + ": " + sliderValue(value,field) + suffix); controls.addView(label);
            SeekBar bar = new SeekBar(activity); bar.setMax(max-min); bar.setProgress(value-min); bar.setContentDescription(title);
            ColorStateList tint = ColorStateList.valueOf(SpotifyStyle.accent()); bar.setProgressTintList(tint); bar.setThumbTintList(tint);
            controls.addView(bar, new LinearLayout.LayoutParams(-1, SpotifyStyle.dp(activity, 40)));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seek, int v, boolean fromUser) {
                    v+=min; label.setText(title + ": " + sliderValue(v,field) + suffix); if (!fromUser) return;
                    draftHeader=draftHeader.with(field,v); edited();
                }
                @Override public void onStartTrackingTouch(SeekBar seek) { }
                @Override public void onStopTrackingTouch(SeekBar seek) { }
            });
        }
        String sliderValue(int v,int field) { return field==BORDER_WIDTH||field==LINE_WIDTH ? String.format(Locale.ROOT,"%.1f",v/2f) : Integer.toString(v); }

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
                // Draw the same controlled header surface as the installed Home.
                HomeHeaderSurface.drawDesign(c, paint, 0, 0, logicalWidth, headerBottom, status, headerBottom, 1f, hd, surface, accent);
                text(c, "10:18", 16, 24, 14, Color.WHITE, true);
                text(c, "100%", logicalWidth - 49, 24, 12, Color.WHITE, false);
                float pad = HomeHeaderSurface.contentSpacing(hd);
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
