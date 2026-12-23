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
import android.widget.TextView;
import android.widget.Toast;
import app.spicetify.extension.spotify.theme.ThemeBackground;
import app.spicetify.extension.spotify.theme.ThemeBackground.Effects;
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
        final HomeHeaderSurface.Design[] styleDrafts = new HomeHeaderSurface.Design[HomeHeaderSurface.LAST_STYLE + 1];
        final Handler main = new Handler(Looper.getMainLooper());
        final ExecutorService worker = Executors.newSingleThreadExecutor();
        final Preview preview;
        final LinearLayout controls;
        ThemeBackground.Adjustments draft;
        Bitmap source, processed;
        final Effects initialFx;
        Effects fx, renderedFx;
        boolean renderedBlur;
        int renderedStrength;
        java.util.concurrent.Future<?> task;
        boolean closed, before;
        int generation;
        Runnable pending;
        Button compare;
        boolean enlarged;

        Editor(SpicetifySettingsScreen activity, boolean headerOnly) {
            this.activity = activity; this.headerOnly = headerOnly;
            presets = headerOnly ? HomeHeaderSurface.loadPresets(activity) : new java.util.TreeMap<>();
            originalHeader = HomeHeaderSurface.load(activity); draftHeader = originalHeader;
            if (headerOnly) for (int i : VISIBLE_STYLES) styleDrafts[i] = HomeHeaderSurface.loadStyle(activity, i);
            original = ThemeBackground.adjustments(activity);
            draft = original; initialFx=ThemeBackground.effects(activity); fx=initialFx;
            saved=headerOnly?new java.util.TreeMap<>():ThemeBackground.savedEffects(activity);
            current=new State(fx,draft);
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
            if(!headerOnly) {
                Button solo=compactButton("Image only",false);
                solo.setOnClickListener(view->{preview.solo=!preview.solo;solo.setText(preview.solo?"Show Home":"Image only");preview.invalidate();});
                LinearLayout history=new LinearLayout(activity);
                undoButton=compactButton("Undo",false);redoButton=compactButton("Redo",false);
                undoButton.setOnClickListener(view->travel(true));
                redoButton.setOnClickListener(view->travel(false));
                addAction(history,undoButton,false);addAction(history,redoButton,true);addAction(history,solo,true);
                body.addView(history,actionRowParams());historyButtons();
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
                else { draft = new ThemeBackground.Adjustments(false, 0, 50, 25, 100, 50, 50, true); fx=Effects.preset(0); }
                buildControls(); scroll.scrollTo(0, 0); edited();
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
                else ThemeBackground.saveAdjustments(activity, draft, fx,saved);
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

        final java.util.ArrayDeque<State> undo=new java.util.ArrayDeque<>(),redo=new java.util.ArrayDeque<>();
        final Map<String,Effects> saved;
        State current;
        boolean dragging;
        Button undoButton,redoButton;
        static final class State {
            final Effects fx;
            final ThemeBackground.Adjustments options;
            State(Effects fx,ThemeBackground.Adjustments options){this.fx=fx;this.options=options;}
        }
        void historyButtons(){
            if(undoButton!=null){
                undoButton.setEnabled(!undo.isEmpty());
                redoButton.setEnabled(!redo.isEmpty());
            }
        }
        void checkpoint(){
            if(headerOnly || dragging || (fx==current.fx && draft==current.options))return;
            if(undo.size()>=40)undo.removeFirst();
            undo.addLast(current);redo.clear();
            current=new State(fx,draft);
            historyButtons();
        }
        void travel(boolean back){
            java.util.ArrayDeque<State> from=back?undo:redo;
            if(from.isEmpty())return;
            (back?redo:undo).addLast(current);
            current=from.removeLast();
            draft=current.options;fx=current.fx;
            // Restoring a snapshot skips checkpoint(), so refresh both actions here.
            historyButtons();
            buildControls();edited();
        }
        void myLooks(){
            String[] items=new String[saved.size()+1];items[0]="+ Save current effects";
            int n=1;
            for(String name:saved.keySet())items[n++]=name;
            new AlertDialog.Builder(activity).setTitle("My looks · Apply saves changes")
                .setItems(items,(dialog,i)->{
                    if(i==0){nameLook();return;}
                    String key=items[i];
                    new AlertDialog.Builder(activity).setTitle(key)
                        .setItems(new String[]{"Preview effects","Replace with current effects","Delete"},(d,choice)->{
                            if(choice==0){fx=saved.get(key);buildControls();edited();return;}
                            new AlertDialog.Builder(activity).setTitle((choice==1?"Replace ":"Delete ")+key+"?")
                                .setPositiveButton(choice==1?"Replace":"Delete",(prompt,ok)->{
                                    if(choice==1)saved.put(key,fx);else saved.remove(key);
                                    buildControls();
                                }).setNegativeButton("Cancel",null).show();
                        }).setNegativeButton("Cancel",null).show();
                }).setNegativeButton("Cancel",null).show();
        }
        void nameLook(){
            EditText name=new EditText(activity);SpotifyStyle.style(name);name.setSingleLine(true);
            name.setHint("Look name");
            AlertDialog d=new AlertDialog.Builder(activity).setTitle("Save current effects")
                .setMessage("Keeps the effect stack only. Apply confirms your collection and edits. Cancel discards both.")
                .setView(name).setPositiveButton("Add",null).setNegativeButton("Cancel",null).create();
            d.show();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                String key=name.getText().toString().trim();
                if(key.isEmpty()||key.length()>60||key.contains("\n")){name.setError("Use 1–60 characters");return;}
                if(saved.containsKey(key)){name.setError("Name already used");return;}
                if(saved.size()>=100){name.setError("Maximum 100 looks");return;}
                saved.put(key,fx);d.dismiss();buildControls();
            });
        }

        void updateCompare() {
            if (compare != null) compare.setText(before ? "Show edits" : "Before / after");
        }

        void edited() {
            checkpoint();
            before = false;
            updateCompare();
            render();
        }

        int paletteField=Effects.PALETTE;
        boolean showLayers;
        void buildControls() {
            controls.removeAllViews();
            if (headerOnly) { buildHeaderControls(); return; }
            Button recipes=compactButton("Background effects · presets",false);
            controls.addView(recipes,actionRowParams());
            recipes.setOnClickListener(view->new AlertDialog.Builder(activity).setTitle("Effects · keep framing and blur")
                    .setItems(Effects.LOOKS,(dialog,i)->{fx=Effects.preset(i);buildControls();edited();})
                    .setNegativeButton("Cancel",null).show());
            Button mine=compactButton("My looks ("+saved.size()+")",false);
            controls.addView(mine,actionRowParams());
            mine.setOnClickListener(view->myLooks());
            controls.addView(SpotifyStyle.body(activity,"Apply saves edits and My looks. Undo affects the image settings only. Blur and framing stay independent."));
            effectSlider("Overall effect mix",Effects.MASTER);
            effectChoice("Distortion",Effects.WARP,Effects.WARPS);
            if(fx.get(Effects.WARP)>0){
                effectSlider("Distortion mix",Effects.AMOUNT);
                if(fx.get(Effects.WARP)!=5)effectSlider("Distortion scale",Effects.SIZE);
                else SpotifyStyle.toggleRow(controls,"Mirror right half","Switch the source side of the reflection.",fx.get(Effects.SIZE)>=50,
                        (button,on)->{fx=fx.with(Effects.SIZE,on?100:0);edited();});
            }
            effectChoice("Color process",Effects.TONE,Effects.TONES);
            if(fx.get(Effects.TONE)>0){
                if(fx.get(Effects.TONE)<=2){
                    Button palette=compactButton("Map · "+PALETTE_NAMES[fx.get(Effects.PALETTE)],false);
                    controls.addView(palette,actionRowParams());
                    effectToggle("Reverse map",Effects.INVERT_MAP,"Swap the colors assigned to shadows and highlights.");
                    palette.setOnClickListener(view->{paletteField=Effects.PALETTE;chooseCollection(false,false);});
                }
                effectSlider("Color mix",Effects.MIX);
            }
            Button layers=compactButton((showLayers?"− ":"+ ")+"Gradient & pattern · "+
                    Effects.WASHES[fx.get(Effects.WASH)]+" / "+Effects.PATTERNS[fx.get(Effects.PATTERN)],false);
            controls.addView(layers,actionRowParams());
            layers.setOnClickListener(view->{showLayers=!showLayers;buildControls();});
            if(showLayers){
                effectChoice("Gradient",Effects.WASH,Effects.WASHES);
                int wash=fx.get(Effects.WASH);
                if(wash!=0){
                    Button ink=compactButton("Overlay · "+PALETTE_NAMES[fx.get(Effects.INK)],false);
                    controls.addView(ink,actionRowParams());
                    ink.setOnClickListener(view->{paletteField=Effects.INK;chooseCollection(false,false);});
                    effectToggle("Reverse gradient",Effects.FLIP,"Invert the color order without rotating the pattern.");
                    if(wash==3||wash==4||wash==7){
                        effectSlider("Center X",Effects.CENTER_X);
                        effectSlider("Center Y",Effects.CENTER_Y);
                    }
                    effectChoice("Blend",Effects.BLEND,Effects.BLENDS);
                    effectSlider("Gradient opacity",Effects.ALPHA);
                    if(wash!=3 && wash!=4 && wash!=7)
                        slider("Gradient angle",0,359,fx.get(Effects.ROTATE),"°",100+Effects.ROTATE);
                    if(wash>=5)slider("Repetitions",1,10,fx.get(Effects.REPEAT),"",100+Effects.REPEAT);
                }
                effectChoice("Pattern",Effects.PATTERN,Effects.PATTERNS);
                if(fx.get(Effects.PATTERN)!=0){
                    effectChoice("Pattern ink",Effects.DYE,Effects.DYES);
                    if(fx.get(Effects.DYE)==3){
                        Button pigment=compactButton("Pattern · "+PALETTE_NAMES[fx.get(Effects.PIGMENT)],false);
                        controls.addView(pigment,actionRowParams());
                        pigment.setOnClickListener(view->{paletteField=Effects.PIGMENT;chooseCollection(false,false);});
                    }
                    effectSlider("Pattern intensity",Effects.WEIGHT);
                    effectSlider("Pattern scale",Effects.SCALE);
                    slider("Pattern angle",0,359,fx.get(Effects.TILT),"°",100+Effects.TILT);
                }
            }
            effectChoice("Texture",Effects.TEXTURE,Effects.TEXTURES);
            if(fx.get(Effects.TEXTURE)>0){
                effectSlider("Texture intensity",Effects.DEPTH);
                effectSlider("Texture scale",Effects.PERIOD);
            }
            if(fx.get(Effects.WARP)==2 || fx.get(Effects.TEXTURE)==1 || fx.get(Effects.TEXTURE)==5 || fx.get(Effects.TEXTURE)==7 || fx.get(Effects.TEXTURE)==8 || fx.get(Effects.TEXTURE)==10){
                Button shuffle=compactButton("New noise pattern",false);
                controls.addView(shuffle,actionRowParams());
                shuffle.setOnClickListener(view->{fx=fx.with(Effects.SEED,(fx.get(Effects.SEED)+31)%101);edited();});
            }
            effectSlider("Highlight bloom",Effects.BLOOM);
            effectSlider("Vignette",Effects.VIGNETTE);
            effectSlider("Top shade",Effects.SHADE);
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

        void effectToggle(String title,int field,String hint){
            SpotifyStyle.toggleRow(controls,title,hint,fx.get(field)!=0,
                (button,on)->{fx=fx.with(field,on?1:0);edited();});
        }
        void effectSlider(String label,int id){slider(label,0,100,fx.get(id),"%",100+id);}
        void effectChoice(String title,int id,String[] names) {
            Button picker=compactButton(title+" · "+names[fx.get(id)],false);
            controls.addView(picker,actionRowParams());
            picker.setOnClickListener(view->new AlertDialog.Builder(activity).setTitle(title)
                    .setSingleChoiceItems(names,fx.get(id),(dialog,i)->{
                        fx=fx.with(id,i);dialog.dismiss();buildControls();edited();
                    }).setNegativeButton("Cancel",null).show());
        }
        void buildHeaderControls() {
            controls.addView(SpotifyStyle.body(activity, "Header style · native filters are preserved. Each style remembers its own edits."));
            Button styleButton=compactButton("Style · "+STYLE_NAMES[draftHeader.style],false);
            controls.addView(styleButton,actionRowParams());
            styleButton.setOnClickListener(v->new AlertDialog.Builder(activity).setTitle("Header style")
                    .setSingleChoiceItems(visibleNames(),
                            visibleIndex(draftHeader.style),(dialog,which)->{
                        styleDrafts[draftHeader.style]=draftHeader;
                        draftHeader=styleDrafts[VISIBLE_STYLES[which]]; dialog.dismiss(); buildControls(); edited();
                    }).setNegativeButton("Cancel",null).show());
            Button manage=compactButton("Manage presets ("+presets.size()+")",false);
            controls.addView(manage,actionRowParams()); manage.setOnClickListener(v->managePresets());
            int style = draftHeader.style;
            if (style != CLEAR) {
                Button looks=compactButton("Retro collections",false);
                controls.addView(looks,actionRowParams());
                looks.setOnClickListener(view->chooseCollection(true,false));
                if(style != GRADIENT) {
                    SpotifyStyle.toggleRow(controls,"Gradient fill","Same shape and spacing, with multiple colors.",draftHeader.fillGradient,
                            (button,checked)->{
                                draftHeader=draftHeader.with(FILL_GRADIENT,checked?1:0); buildControls(); edited();
                            });
                }
                boolean gradient=draftHeader.usesGradient();
                if(gradient) {
                    Button palette=compactButton("Color palettes",false);
                    controls.addView(palette,actionRowParams()); palette.setOnClickListener(v->chooseCollection(false,false));
                    Button effects=compactButton("Gradient presets",false);
                    controls.addView(effects,actionRowParams());
                    effects.setOnClickListener(view->chooseEffect());
                    headerChoice("Gradient style",GRADIENT_MODES,draftHeader.gradientMode,GRADIENT_MODE,true);
                }
                String firstLabel=(style==EDITORIAL || style==UNDERLINE)?"Line color":"Surface color";
                String lastLabel="End";
                if(gradient) {
                    if(draftHeader.gradientMode==REFLECTED_GRADIENT){firstLabel="Center color";lastLabel="Edge";}
                    else if(draftHeader.radial()){firstLabel="Glow color";lastLabel="Outer";}
                    else firstLabel="Start color";
                }
                headerColorControl(firstLabel,COLOR_CHOICE,CUSTOM_COLOR,draftHeader.colorChoice,draftHeader.customColor);
                headerSlider(firstLabel.replace("color","opacity"),0,100,draftHeader.opacity,"%",OPACITY);
                if (gradient) {
                    int count=draftHeader.middleEnabled?3+draftHeader.value(EXTRA):2;
                    Button stops=compactButton("Colors · "+count,false);
                    controls.addView(stops,actionRowParams());
                    stops.setOnClickListener(v->new AlertDialog.Builder(activity).setTitle("Gradient colors")
                            .setSingleChoiceItems(new String[]{"2","3","4","5"},count-2,(dialog,which)->{
                                draftHeader=draftHeader.with(MIDDLE_ENABLED,which==0?0:1).with(EXTRA,Math.max(0,which-1));
                                dialog.dismiss();buildControls();edited();
                            }).setNegativeButton("Cancel",null).show());
                    if(count>=4) extraStop("Second",EARLY_CHOICE,EARLY_COLOR,EARLY_ALPHA);
                    if(count>=3) extraStop(count==3?"Middle":"Third",MIDDLE_CHOICE,MIDDLE_COLOR,MIDDLE_OPACITY);
                    if(count==5) extraStop("Fourth",LATE_CHOICE,LATE_COLOR,LATE_ALPHA);
                    headerColorControl(lastLabel+" color",END_CHOICE,END_COLOR,draftHeader.endChoice,draftHeader.endColor);
                    headerSlider(lastLabel+" opacity",0,100,draftHeader.endOpacity,"%",END_OPACITY);
                    if(draftHeader.radial()) {
                        headerChoice("Glow origin",GLOW_ORIGINS,draftHeader.glowOrigin,GLOW_ORIGIN,false);
                    } else {
                        headerChoice("Direction",DIRECTIONS,draftHeader.direction,DIRECTION,true);
                        if(draftHeader.direction==CUSTOM_ANGLE) angleControl("Fill angle",ANGLE);
                    }
                    String midpointLabel=draftHeader.gradientMode==REFLECTED_GRADIENT?"Reflection balance":
                            draftHeader.radial()?"Glow transition":
                            draftHeader.gradientMode==SPLIT_GRADIENT?"Split position":"Transition midpoint";
                    headerSlider(midpointLabel,5,95,draftHeader.midpoint,"%",MIDPOINT);
                    controls.addView(SpotifyStyle.body(activity,"Theme at later stops inherits the first color. Each custom color and opacity can be edited separately."));
                }
                if (style == FLOATING || style == SOLID || style == PILLS || style == COMPACT || style == AQUA) {

                    if (style == FLOATING || style==AQUA) headerSlider("Corner radius", 0, 22, Math.min(draftHeader.radius,22), " dp", RADIUS);
                    SpotifyStyle.toggleRow(controls, "Outline", "Independent from the surface fill.", draftHeader.outline,
                            (button, checked) -> { draftHeader = draftHeader.with(OUTLINE,checked?1:0); buildControls(); edited(); });
                    if (draftHeader.outline) {
                        SpotifyStyle.toggleRow(controls,"Gradient outline","Two independent colors along the existing border.",draftHeader.outlineGradient,
                                (button,checked)->{draftHeader=draftHeader.with(OUTLINE_GRADIENT,checked?1:0);buildControls();edited();});
                        headerColorControl(draftHeader.outlineGradient?"Outline start color":"Outline color", BORDER_CHOICE, BORDER_COLOR, draftHeader.borderChoice,draftHeader.borderColor);
                        headerSlider(draftHeader.outlineGradient?"Outline start opacity":"Outline opacity",0,100,draftHeader.borderOpacity,"%",BORDER_OPACITY);
                        if(draftHeader.outlineGradient) {
                            headerColorControl("Outline end color",BORDER_END_CHOICE,BORDER_END_COLOR,draftHeader.borderEndChoice,draftHeader.borderEndColor);
                            headerSlider("Outline end opacity",0,100,draftHeader.borderEndOpacity,"%",BORDER_END_OPACITY);
                            headerChoice("Outline direction",DIRECTIONS,draftHeader.borderDirection,BORDER_DIRECTION,true);
                            if(draftHeader.borderDirection==CUSTOM_ANGLE) angleControl("Outline angle",EDGE_ANGLE);
                        }
                        headerSlider("Outline thickness",0,4,Math.min(draftHeader.borderWidth,4)," dp",BORDER_WIDTH);
                    }
                }
                SpotifyStyle.toggleRow(controls,"Edge glow","Soft light along the shape, independent of fill opacity.",draftHeader.value(GLOW)==1,
                        (button,checked)->{draftHeader=draftHeader.with(GLOW,checked?1:0);buildControls();edited();});
                if(draftHeader.value(GLOW)==1) {
                    int mode=draftHeader.value(LIGHT_MODE);
                    headerChoice("Glow style",LIGHT_MODES,mode,LIGHT_MODE,true);
                    Button lightPalette=compactButton("Glow palettes",false);
                    controls.addView(lightPalette,actionRowParams());
                    lightPalette.setOnClickListener(view->chooseCollection(false,true));
                    if(mode==3) {
                        controls.addView(SpotifyStyle.body(activity,"Uses the fill colors and effect, with independent light intensity. Enable Gradient fill to edit them."));
                    } else {
                        headerColorControl(mode==0?"Glow tint":"Glow start",GLOW_CHOICE,GLOW_COLOR,draftHeader.value(GLOW_CHOICE),draftHeader.value(GLOW_COLOR));
                        if(mode==2)headerColorControl("Glow middle",LIGHT_MID_CHOICE,LIGHT_MID,draftHeader.value(LIGHT_MID_CHOICE),draftHeader.value(LIGHT_MID));
                        if(mode>0){
                            headerColorControl("Glow end",LIGHT_END_CHOICE,LIGHT_END,draftHeader.value(LIGHT_END_CHOICE),draftHeader.value(LIGHT_END));
                            headerChoice("Glow direction",DIRECTIONS,draftHeader.value(LIGHT_DIRECTION),LIGHT_DIRECTION,true);
                            if(draftHeader.value(LIGHT_DIRECTION)==CUSTOM_ANGLE)angleControl("Glow angle",LIGHT_ANGLE);
                            headerSlider("Glow midpoint",5,95,draftHeader.value(LIGHT_BALANCE),"%",LIGHT_BALANCE);
                        }
                    }
                    headerSlider("Glow intensity",0,100,draftHeader.value(GLOW_POWER),"%",GLOW_POWER);
                    headerSlider("Glow reach",1,10,draftHeader.value(GLOW_SIZE)," dp",GLOW_SIZE);
                }
                if(style==CITY || style==TUNER || style==SUN) {
                    headerSlider("Band height",6,24,Math.max(6,draftHeader.value(EQ_HEIGHT))," dp",EQ_HEIGHT);
                    headerSlider(style==CITY?"Building width":style==TUNER?"Tick spacing":"Stripe spacing",3,10,draftHeader.value(EQ_PITCH)," dp",EQ_PITCH);
                    if(style==TUNER) {
                        headerChoice("Needle motion",EQ_SPEEDS,draftHeader.value(EQ_SPEED),EQ_SPEED,true);
                        headerColorControl("Needle color",BORDER_CHOICE,BORDER_COLOR,draftHeader.borderChoice,draftHeader.borderColor);
                    }
                }
                if(style==UNDERLINE) {
                    headerChoice("Pattern",EQ_PATTERNS,draftHeader.value(EQ_PATTERN),EQ_PATTERN,false);
                    headerChoice("Motion",EQ_SPEEDS,draftHeader.value(EQ_SPEED),EQ_SPEED,false);
                    headerSlider("Peak height",4,24,draftHeader.value(EQ_HEIGHT)," dp",EQ_HEIGHT);
                    headerSlider("Bar spacing",3,10,draftHeader.value(EQ_PITCH)," dp",EQ_PITCH);
                }
                if (style == EDITORIAL || style == UNDERLINE) headerSlider(style==UNDERLINE?"Bar weight":"Line weight",1,4,Math.min(draftHeader.lineWidth,4),style==UNDERLINE?"":" dp",LINE_WIDTH);
            }
            controls.addView(SpotifyStyle.body(activity,style == PILLS ? "Separate surfaces for your profile and the filter group."
                    : style == UNDERLINE ? "Decorative motion only. No microphone or playback access."
                    : style == AQUA ? "Glossy molded glass with a narrow highlight."
                    : style == TUNER ? "Decorative FM scale. A stationary needle follows the gradient midpoint."
                    : style == CITY ? "Window cutouts reveal your wallpaper."
                    : style == SUN ? "Striped sun and a receding horizon."
                    : style == COMPACT ? "A flowing ribbon behind the filters."
                    : style == EDITORIAL
                    ? "Line aligned with the Home cards, below the filters."
                    : "Automatic filter spacing. Scroll horizontally if more filters are available."));
            controls.addView(SpotifyStyle.body(activity,"Sample of the Home header, not a screenshot. Apply saves style edits and preset changes; Cancel discards them. Load a preset and save under a new name to duplicate it. Restart to see the real layout."));
        }

        void angleControl(String title,int field) {
            headerSlider(title,0,359,draftHeader.value(field),"°",field);
            controls.addView(SpotifyStyle.body(activity,"0° →   90° ↓   180° ←   270° ↑"));
        }
        void extraStop(String title,int choice,int color,int opacity) {
            headerColorControl(title+" color",choice,color,draftHeader.value(choice),draftHeader.value(color));
            headerSlider(title+" opacity",0,100,draftHeader.value(opacity),"%",opacity);
        }
        void headerChoice(String title,String[] options,int current,int field,boolean rebuild) {
            Button button=compactButton(title+": "+options[current],false);
            controls.addView(button,actionRowParams());
            button.setOnClickListener(v->new AlertDialog.Builder(activity).setTitle(title)
                    .setSingleChoiceItems(options,draftHeaderValue(field),(dialog,which)->{
                        draftHeader=draftHeader.with(field,which); dialog.dismiss();
                        if(rebuild) buildControls(); else button.setText(title+": "+options[which]);
                        edited();
                    }).setNegativeButton("Cancel",null).show());
        }
        int draftHeaderValue(int field) {
            return draftHeader.value(field);
        }
        String normalizeQuery(String value){
            return java.text.Normalizer.normalize(value,java.text.Normalizer.Form.NFD)
                    .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replace("#","").trim();
        }
        void searchPalette(boolean paired,boolean glow){
            EditText input=new EditText(activity);
            SpotifyStyle.style(input);input.setSingleLine(true);
            input.setHint("Name, collection or HEX");
            java.util.List<Integer> ids=new java.util.ArrayList<>();
            java.util.List<String> tags=new java.util.ArrayList<>();
            int start=paired?CLASSIC_COUNT:0;
            for(int i=start;i<PALETTE_NAMES.length;i++){
                String family=i<CLASSIC_COUNT?"Original":COLLECTIONS[(i-CLASSIC_COUNT)/COLLECTION_SIZE];
                StringBuilder tag=new StringBuilder(PALETTE_NAMES[i]).append(' ').append(family);
                for(int color:paletteColors(i))tag.append(' ').append(String.format(Locale.ROOT,"%06x",color&0xffffff));
                tags.add(normalizeQuery(tag.toString()));ids.add(i);
            }
            android.widget.ArrayAdapter<Integer> rows=new android.widget.ArrayAdapter<Integer>(
                activity,android.R.layout.simple_list_item_1,ids){
                @Override public View getView(int position,View convert,android.view.ViewGroup parent){
                    TextView label=(TextView)super.getView(position,convert,parent);
                    int id=getItem(position);
                    label.setText(PALETTE_NAMES[id]);
                    int[] stops=paletteColors(id);
                    if(!headerOnly && paletteField==Effects.PALETTE && fx.get(Effects.TONE)==1)
                        stops=new int[]{stops[0],stops[stops.length-1]};
                    if(glow)stops=new int[]{stops[0],stops[stops.length/2],stops[stops.length-1]};
                    android.graphics.drawable.GradientDrawable sample=new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,stops);
                    sample.setCornerRadius(SpotifyStyle.dp(activity,6));
                    sample.setBounds(0,0,SpotifyStyle.dp(activity,72),SpotifyStyle.dp(activity,22));
                    label.setCompoundDrawablesRelative(null,null,sample,null);
                    label.setCompoundDrawablePadding(SpotifyStyle.dp(activity,8));
                    return label;
                }
            };
            AlertDialog chooser=new AlertDialog.Builder(activity).setCustomTitle(input)
                .setAdapter(rows,(dialog,index)->{
                    int id=rows.getItem(index);
                    if(!headerOnly)fx=fx.with(paletteField,id);
                    else if(paired)draftHeader=applyLook(draftHeader,id);
                    else draftHeader=glow?glowPalette(draftHeader,id):applyPalette(draftHeader,id);
                    buildControls();edited();
                }).setNegativeButton("Cancel",null).create();
            input.addTextChangedListener(new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                public void onTextChanged(CharSequence s,int a,int b,int c){}
                public void afterTextChanged(android.text.Editable s){
                    String query=normalizeQuery(s.toString());
                    ids.clear();
                    for(int i=0;i<tags.size();i++)if(tags.get(i).contains(query))ids.add(start+i);
                    rows.notifyDataSetChanged();chooser.getListView().setSelection(0);
                    input.setError(ids.isEmpty()?"No matches":null);
                }
            });
            chooser.show();
        }

        void chooseCollection(boolean paired,boolean glow) {
            String[] categories=java.util.Arrays.copyOf(COLLECTIONS,COLLECTIONS.length+(paired?0:1));
            if(!paired)categories[COLLECTIONS.length]="Original palettes · 74";
            new AlertDialog.Builder(activity).setTitle(paired?"Retro · colors + effect":glow?"Glow palettes":"Color palettes")
                    .setNeutralButton("Search",(dialog,index)->searchPalette(paired,glow))
                    .setItems(categories,(dialog,i)->{
                        int first=i==COLLECTIONS.length?0:CLASSIC_COUNT+i*COLLECTION_SIZE;
                        int last=i==COLLECTIONS.length?CLASSIC_COUNT:first+COLLECTION_SIZE;
                        if(paired)chooseSamples(first,last,categories[i]);
                        else choosePalette(glow,first,last,categories[i]);
                    }).setNegativeButton("Cancel",null).show();
        }
        void chooseEffect() { chooseSamples(-1,0,"Gradient presets · keep colors"); }
        void chooseSamples(int first,int last,String title) {
            boolean paired=first>=0;
            String[] labels=paired?java.util.Arrays.copyOfRange(PALETTE_NAMES,first,last):GRADIENT_PRESETS;
            int surface=SpotifyStyle.surface(), accent=SpotifyStyle.accent();
            int width=SpotifyStyle.dp(activity,86), height=SpotifyStyle.dp(activity,20);
            float[] corners=new float[8];
            java.util.Arrays.fill(corners,height/2f);
            android.widget.ArrayAdapter<String> adapter=new android.widget.ArrayAdapter<String>(
                    activity,android.R.layout.simple_list_item_1,labels) {
                @Override public View getView(int position,View convertView,android.view.ViewGroup parent) {
                    TextView label=(TextView)super.getView(position,convertView,parent);
                    HomeHeaderSurface.Design sample=paired?applyLook(draftHeader,first+position):HomeHeaderSurface.applyGradientPreset(draftHeader,position);
                    android.graphics.drawable.ShapeDrawable strip=new android.graphics.drawable.ShapeDrawable(
                            new android.graphics.drawable.shapes.RoundRectShape(corners,null,null));
                    strip.setBounds(0,0,width,height);
                    strip.getPaint().setShader(HomeHeaderSurface.fillShader(
                            new android.graphics.RectF(0,0,width,height),sample,surface,accent));
                    label.setCompoundDrawablesRelative(null,null,strip,null);
                    label.setCompoundDrawablePadding(SpotifyStyle.dp(activity,8));
                    return label;
                }
            };
            AlertDialog.Builder sampleDialog=new AlertDialog.Builder(activity).setTitle(title);
            if(paired)sampleDialog.setNeutralButton("Collections",(dialog,which)->chooseCollection(true,false));
            sampleDialog.setAdapter(adapter,(dialog,index)->{
                        draftHeader=paired?applyLook(draftHeader,first+index):HomeHeaderSurface.applyGradientPreset(draftHeader,index);
                        buildControls(); edited();
                    }).setNegativeButton("Cancel",null).show();
        }
        void choosePalette(boolean glow,int first,int last,String title) {
            // A palette previews in the editor immediately; Cancel of the main studio
            // still discards all changes. The palette never changes layout or outline.
            android.widget.ArrayAdapter<String> adapter=new android.widget.ArrayAdapter<String>(
                    activity,android.R.layout.simple_list_item_1,java.util.Arrays.copyOfRange(PALETTE_NAMES,first,last)) {
                @Override public View getView(int position,View convertView,android.view.ViewGroup parent) {
                    TextView text=(TextView)super.getView(position,convertView,parent);
                    int[] stops=HomeHeaderSurface.paletteColors(first+position);
                    if(!headerOnly && paletteField==Effects.PALETTE && fx.get(Effects.TONE)==1)stops=new int[]{stops[0],stops[stops.length-1]};
                    if(glow)stops=new int[]{stops[0],stops[stops.length/2],stops[stops.length-1]};
                    android.graphics.drawable.GradientDrawable strip=new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,stops);
                    strip.setCornerRadius(SpotifyStyle.dp(activity,6));
                    strip.setBounds(0,0,SpotifyStyle.dp(activity,68),SpotifyStyle.dp(activity,24));
                    text.setCompoundDrawablesRelative(null,null,strip,null);
                    text.setCompoundDrawablePadding(SpotifyStyle.dp(activity,12));
                    return text;
                }
            };
            new AlertDialog.Builder(activity).setTitle(title)
                    .setNeutralButton("Collections",(dialog,which)->chooseCollection(false,glow))
                    .setAdapter(adapter,(dialog,which)->{
                        if(!headerOnly)fx=fx.with(paletteField,first+which);
                        else draftHeader=glow?HomeHeaderSurface.glowPalette(draftHeader,first+which):HomeHeaderSurface.applyPalette(draftHeader,first+which);
                        buildControls(); edited();
                    }).setNegativeButton("Cancel",null).show();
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
            int base = (choiceField == END_CHOICE || choiceField == MIDDLE_CHOICE) ? HomeHeaderSurface.designColor(draftHeader,theme,accent)
                    : choiceField == BORDER_END_CHOICE ? HomeHeaderSurface.resolveColor(draftHeader.borderChoice,draftHeader.borderColor,theme,accent)
                    : choiceField == COLOR_CHOICE && (draftHeader.style == EDITORIAL || draftHeader.style == UNDERLINE) ? accent : theme;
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
                    if(field>=100){fx=fx.with(field-100,v);edited();return;}
                    draft = new ThemeBackground.Adjustments(draft.blur, field == 0 ? v : draft.strength,
                            field == 1 ? v : draft.dim, field == 2 ? v : draft.opacity, field == 3 ? v : draft.zoom,
                            field == 4 ? v : draft.x, field == 5 ? v : draft.y, draft.singleLayer);
                    edited();
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {dragging=true;}
                @Override public void onStopTrackingTouch(SeekBar bar) {dragging=false;checkpoint();}
            });
        }

        void render() {
            ThemeBackground.Adjustments value = before ? original : draft;
            preview.value = value;
            preview.header = before ? originalHeader : draftHeader;
            int ticket = ++generation;
            if (pending != null) main.removeCallbacks(pending);
            if (source == null) { preview.invalidate(); return; }
            Effects chosen=before?initialFx:fx;
            if(task!=null)task.cancel(true);
            if(!value.blur && !chosen.active()){preview.setImage(source,value);return;}
            if(processed!=null && renderedFx==chosen && renderedBlur==value.blur && renderedStrength==value.strength){
                preview.setImage(processed,value);return;
            }
            preview.setImage(processed!=null?processed:source,value);
            preview.message="Rendering effects…";
            preview.invalidate();
            Bitmap input=source;
            pending=()->task=worker.submit(()->{
                Bitmap output=null;
                try { output=ThemeBackground.processImage(input,value,chosen); }
                catch(RuntimeException | OutOfMemoryError ignored){ }
                final Bitmap result=output;
                main.post(()->{
                    if(closed || ticket!=generation)return;
                    if(result==null){preview.message="Preview unavailable";preview.invalidate();return;}
                    processed=result;renderedFx=chosen;renderedBlur=value.blur;renderedStrength=value.strength;
                    preview.setImage(result,value);
                });
            });
            main.postDelayed(pending, 110);
        }

        void close() {
            closed = true; ++generation;
            if (pending != null) main.removeCallbacks(pending);
            worker.shutdownNow();
            // Bitmaps may still be in use by the worker or hardware canvas; let GC release them.
            source = null; processed = null; preview.image = null;
        }
    }

    /** A compact, representative Home layout on top of the actual background drawable. */
    private static final class Preview extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Drawable image;
        ThemeBackground.Adjustments value;
        HomeHeaderSurface.Design header;
        String message = "Loading image…";
        boolean headerDetail,solo;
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
            if (!solo && value != null && image != null) {
                int accent = SpotifyStyle.accent(), surface = SpotifyStyle.surface();
                HomeHeaderSurface.Design hd = header == null ? HomeHeaderSurface.load(getContext()) : header;
                final float status = 36f, row = 48f, headerBottom = status + row + extraHeight(hd);
                if(motionEnabled(hd) && isShown() && getWindowVisibility()==VISIBLE)postInvalidateDelayed(50);
                // Draw the same controlled header surface as the installed Home.
                HomeHeaderSurface.RowGeometry geometry=HomeHeaderSurface.rowGeometry(Math.round(logicalWidth),1f,
                        getResources().getConfiguration().fontScale,hd);
                c.save(); c.clipRect(0,0,logicalWidth,headerBottom);
                HomeHeaderSurface.drawAligned(c, paint, 0, 0, logicalWidth, headerBottom, status, status+row, 1f, hd, surface, accent,geometry.inset+(32-profileShift(hd.style,1f))*geometry.scale,false);
                c.restore();
                text(c, "10:18", 16, 24, 14, Color.WHITE, true);
                text(c, "100%", logicalWidth - 49, 24, 12, Color.WHITE, false);
                float pad=geometry.inset;
                c.save(); c.clipRect(pad,status,logicalWidth-pad,headerBottom);
                c.translate(pad,status+row/2f); c.scale(geometry.scale,geometry.scale); c.translate(0,-status-row/2f);
                float shift=profileShift(hd.style,1f);
                rect(c, 16-shift, status + 8, 48-shift, status + 40, accent, 100, 16);
                String[] chips = {"Tudo", "Random", "Música", "Podcasts"};
                // Representative native chip widths; use the same fit transform as the real row.
                float[] referenceWidths = {60f, 80f, 73f, 86f};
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
