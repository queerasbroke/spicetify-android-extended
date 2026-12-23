package app.spicetify.extension.spotify.theme;

import static org.junit.Assert.*;
import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.FrameLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class HomeHeaderSurfaceTest {
    @Test public void clearKeepsInsetsChildrenAndZOrder() {
        Context c = RuntimeEnvironment.getApplication();
        FrameLayout header = new FrameLayout(c);
        View gradient = new View(c), child = new View(c);
        header.addView(gradient); header.addView(child);
        header.setBackgroundColor(Color.RED);
        header.setPadding(3, 102, 4, 5);
        header.setElevation(11.25f);
        gradient.setBackgroundColor(Color.BLUE);
        child.setBackgroundColor(Color.GREEN);
        HomeHeaderSurface.clearSurface(header, gradient);
        HomeHeaderSurface.clearSurface(header, gradient); // idempotent
        assertNull(header.getBackground());
        assertNull(gradient.getBackground());
        assertNotNull(child.getBackground());
        assertEquals(102, header.getPaddingTop());
        assertEquals(3, header.getPaddingLeft());
        assertEquals(11.25f, header.getElevation(), 0f);
        assertEquals(1f, header.getAlpha(), 0f);
    }
    @Test public void unrelatedHeaderIsNotMatched() {
        Context c = RuntimeEnvironment.getApplication();
        FrameLayout root = new FrameLayout(c), bar = new FrameLayout(c), filters = new FrameLayout(c);
        View chip = new View(c), feed = new View(c);
        bar.setId(101); filters.setId(102); chip.setId(103); feed.setId(104);
        root.addView(bar); root.addView(feed); bar.addView(filters); filters.addView(chip);
        assertNull(HomeHeaderSurface.findHeader(root, 101, 102, 103, 104));
        assertNull(HomeHeaderSurface.findHeader(root, 0, 102, 103, 104));
    }
    @Test public void preferencesMigrateAndClamp() {
        Context c = RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs = c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        try {
            assertEquals(HomeHeaderSurface.CLEAR, HomeHeaderSurface.load(c).style);
            prefs.edit().putBoolean("home_header_transparent", false).commit();
            assertEquals(HomeHeaderSurface.CLEAR, HomeHeaderSurface.load(c).style);
            HomeHeaderSurface.save(c, new HomeHeaderSurface.Design(HomeHeaderSurface.FLOATING, 120, -3, 60, 99, false));
            HomeHeaderSurface.Design d = HomeHeaderSurface.load(c);
            assertEquals(HomeHeaderSurface.FLOATING, d.style); assertEquals(100, d.opacity);
            assertEquals(0, d.inset); assertEquals(32, d.radius); assertEquals(12, d.spacing); assertFalse(d.outline);
        } finally { prefs.edit().clear().commit(); }
    }
    @Test public void floatingGeometryReservesSideSpaceAndClampsVerticalInset() {
        HomeHeaderSurface.Design d = new HomeHeaderSurface.Design(HomeHeaderSurface.FLOATING, 50, 18, 24, 4, true, 99);
        assertEquals(13, HomeHeaderSurface.effectiveSpacing(d));
        assertEquals(6, d.verticalInset);
        assertEquals(4, HomeHeaderSurface.effectiveSpacing(new HomeHeaderSurface.Design(HomeHeaderSurface.CLEAR, 50, 18, 24, 4, true)));
        assertEquals(4, HomeHeaderSurface.effectiveSpacing(HomeHeaderSurface.defaults(HomeHeaderSurface.ORIGINAL)));
        Context c = RuntimeEnvironment.getApplication();
        try {
            HomeHeaderSurface.save(c, d);
            assertEquals(6, HomeHeaderSurface.load(c).verticalInset);
        } finally { c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE).edit().clear().commit(); }
    }
    @Test public void solidAndColorChoicesKeepOldStyleIdsAndRoundTrip() {
        Context c = RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs = c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        try {
            assertEquals(0, HomeHeaderSurface.NATIVE);
            assertEquals(0, HomeHeaderSurface.ORIGINAL);
            assertEquals(4, HomeHeaderSurface.EDITORIAL);
            assertEquals(5, HomeHeaderSurface.SOLID);
            prefs.edit().putInt("header_style", 0).commit();
            assertEquals(HomeHeaderSurface.CLEAR, HomeHeaderSurface.load(c).style);
            assertTrue(HomeHeaderSurface.enabled(c));
            HomeHeaderSurface.Design d = HomeHeaderSurface.defaults(HomeHeaderSurface.SOLID);
            assertEquals(100, d.opacity);
            assertEquals(0, d.colorChoice);
            d = new HomeHeaderSurface.Design(d.style, 61, 0, 0, 0, false, 0, 3);
            HomeHeaderSurface.save(c, d);
            HomeHeaderSurface.Design restored = HomeHeaderSurface.load(c);
            assertEquals(HomeHeaderSurface.SOLID, restored.style);
            assertEquals(61, restored.opacity);
            assertEquals(3, restored.colorChoice);
            assertEquals(Color.MAGENTA, HomeHeaderSurface.designColor(restored, Color.GRAY, Color.MAGENTA));
            assertEquals(Color.GRAY, HomeHeaderSurface.designColor(HomeHeaderSurface.defaults(HomeHeaderSurface.SOLID), Color.GRAY, Color.MAGENTA));
            assertEquals(Color.MAGENTA, HomeHeaderSurface.designColor(HomeHeaderSurface.defaults(HomeHeaderSurface.EDITORIAL), Color.GRAY, Color.MAGENTA));
            assertTrue(HomeHeaderSurface.enabled(c));
        } finally { prefs.edit().clear().commit(); }
    }
    @Test public void floatingNewDefaultsLeaveBreathingRoom() {
        HomeHeaderSurface.Design d = HomeHeaderSurface.defaults(HomeHeaderSurface.FLOATING);
        assertEquals(8, d.inset);
        assertEquals(3, d.verticalInset);
        assertEquals(30, d.opacity);
        assertEquals(13, HomeHeaderSurface.effectiveSpacing(d));
    }
    @Test public void rowFitUsesSafeWidthAndRespectsAccessibility() {
        HomeHeaderSurface.Design d=HomeHeaderSurface.defaults(HomeHeaderSurface.FLOATING);
        for (int width : new int[]{240,320,360,384,412,600}) {
            HomeHeaderSurface.RowGeometry g=HomeHeaderSurface.rowGeometry(width,1f,1f,d);
            assertEquals(width-2*g.inset,g.viewportWidth);
            assertTrue(g.layoutWidth>=g.viewportWidth);
            assertTrue(g.scale>=.88f && g.scale<=1f);
            assertEquals(g.viewportWidth,g.layoutWidth*g.scale,.001f);
            assertEquals(1f,HomeHeaderSurface.rowGeometry(width,1f,1.3f,d).scale,0f);
        }
        HomeHeaderSurface.RowGeometry g=HomeHeaderSurface.rowGeometry(1080,2.8125f,1f,d);
        assertEquals(386f,g.layoutWidth/2.8125f,0.5f);
        assertEquals(g.viewportWidth,g.layoutWidth*g.scale,.01f);
    }
    @Test public void oldPositionFieldsDoNotMoveAutomaticRow() {
        HomeHeaderSurface.Design d=HomeHeaderSurface.defaults(HomeHeaderSurface.FLOATING);
        assertEquals(HomeHeaderSurface.contentSpacing(d),HomeHeaderSurface.contentSpacing(d.with(HomeHeaderSurface.INSET,20).with(HomeHeaderSurface.SPACING,12)));
        assertEquals(16,HomeHeaderSurface.EDITORIAL_INSET_DP);
    }
    @Test public void editorialLineAnchoredBelowFiltersRegardlessOfOldInsets() {
        HomeHeaderSurface.Design d=HomeHeaderSurface.defaults(HomeHeaderSurface.EDITORIAL)
                .with(HomeHeaderSurface.LINE_WIDTH,8).with(HomeHeaderSurface.VERTICAL,6).with(HomeHeaderSurface.INSET,20);
        android.graphics.RectF line=HomeHeaderSurface.editorialBounds(0,384,36,84,1f,d);
        assertEquals(16f,line.left,0f); assertEquals(368f,line.right,0f);
        assertEquals(82f,line.top,0f); assertEquals(84f,line.bottom,0f);
        assertEquals(line,HomeHeaderSurface.editorialBounds(0,384,36,84,1f,d.with(HomeHeaderSurface.VERTICAL,0).with(HomeHeaderSurface.INSET,0)));
    }
    @Test public void legacyDisableMigratesToClear() {
        Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE).edit().clear().commit();
        try {
            assertTrue(HomeHeaderSurface.enabled(c));
            HomeHeaderSurface.setEnabled(c, false);
            assertTrue(HomeHeaderSurface.enabled(c));
            assertEquals(HomeHeaderSurface.CLEAR, HomeHeaderSurface.load(c).style);
        } finally { c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE).edit().clear().commit(); }
    }
    @Test public void stylesRememberIndependentEditsAndKeepLastSelection() {
        Context c=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs=c.getSharedPreferences("spicetify_theme",Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        try {
            prefs.edit().putInt("header_style",HomeHeaderSurface.FLOATING).putInt("header_opacity",67).commit();
            HomeHeaderSurface.Design capsule=HomeHeaderSurface.load(c).with(HomeHeaderSurface.CUSTOM_COLOR,Color.MAGENTA)
                    .with(HomeHeaderSurface.COLOR_CHOICE,4).with(HomeHeaderSurface.BORDER_OPACITY,91);
            HomeHeaderSurface.Design gradient=HomeHeaderSurface.loadStyle(c,HomeHeaderSurface.GRADIENT)
                    .with(HomeHeaderSurface.END_OPACITY,93).with(HomeHeaderSurface.MIDPOINT,14).with(HomeHeaderSurface.DIRECTION,1);
            HomeHeaderSurface.saveAll(c,gradient,new HomeHeaderSurface.Design[]{capsule,gradient});
            assertEquals(HomeHeaderSurface.GRADIENT,HomeHeaderSurface.load(c).style);
            assertEquals(93,HomeHeaderSurface.load(c).endOpacity);
            assertEquals(14,HomeHeaderSurface.load(c).midpoint);
            HomeHeaderSurface.Design restored=HomeHeaderSurface.loadStyle(c,HomeHeaderSurface.FLOATING);
            assertEquals(67,restored.opacity); assertEquals(Color.MAGENTA,restored.customColor); assertEquals(91,restored.borderOpacity);
            assertEquals(100,HomeHeaderSurface.loadStyle(c,HomeHeaderSurface.SOLID).opacity);
        } finally {prefs.edit().clear().commit();}
    }
    @Test public void presetsRoundTripAndMalformedImportIsRejected() {
        Context c=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs=c.getSharedPreferences("spicetify_theme",Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        try {
            HomeHeaderSurface.Design d=HomeHeaderSurface.defaults(HomeHeaderSurface.GRADIENT)
                    .with(HomeHeaderSurface.END_CHOICE,4).with(HomeHeaderSurface.END_COLOR,Color.RED)
                    .with(HomeHeaderSurface.END_OPACITY,62).with(HomeHeaderSurface.MIDPOINT,120);
            String encoded=HomeHeaderSurface.encode(d);
            HomeHeaderSurface.Design restored=HomeHeaderSurface.decode(encoded);
            assertEquals(95,restored.midpoint); assertEquals(Color.RED,restored.endColor);
            assertEquals(encoded,HomeHeaderSurface.encode(restored));
            java.util.Map<String,HomeHeaderSurface.Design> presets=new java.util.TreeMap<>();
            presets.put("My gradient",d);
            HomeHeaderSurface.saveAll(c,d,new HomeHeaderSurface.Design[]{d},presets);
            assertEquals(encoded,HomeHeaderSurface.encode(HomeHeaderSurface.loadPresets(c).get("My gradient")));
            presets.clear();
            HomeHeaderSurface.saveAll(c,d,new HomeHeaderSurface.Design[]{d},presets);
            assertTrue(HomeHeaderSurface.loadPresets(c).isEmpty());
            try { HomeHeaderSurface.decode("{}"); fail("Invalid format accepted"); } catch(IllegalArgumentException expected) { }
        } finally {prefs.edit().clear().commit();}
    }

    @Test public void previouslySavedPresetsStillDecodeWithoutChangingAppearance() throws Exception {
        HomeHeaderSurface.Design old=HomeHeaderSurface.defaults(HomeHeaderSurface.GRADIENT)
                .with(HomeHeaderSurface.OPACITY,73).with(HomeHeaderSurface.END_CHOICE,4)
                .with(HomeHeaderSurface.END_COLOR,Color.BLUE).with(HomeHeaderSurface.END_OPACITY,28)
                .with(HomeHeaderSurface.DIRECTION,4).with(HomeHeaderSurface.MIDPOINT,21);
        org.json.JSONObject legacy=new org.json.JSONObject(HomeHeaderSurface.encode(old));
        for(String field:new String[]{"fill_gradient","gradient_mode","middle_enabled","middle_choice","middle_color",
                "middle_opacity","glow_origin","outline_gradient","border_end_choice","border_end_color","border_end_opacity","border_direction"}) legacy.remove(field);
        HomeHeaderSurface.Design decoded=HomeHeaderSurface.decode(legacy.toString());
        assertEquals(73,decoded.opacity); assertEquals(28,decoded.endOpacity);
        assertEquals(Color.BLUE,decoded.endColor); assertEquals(4,decoded.direction);
        assertEquals(21,decoded.midpoint); assertEquals(HomeHeaderSurface.LINEAR_GRADIENT,decoded.gradientMode);
        assertFalse(decoded.middleEnabled); assertFalse(decoded.outlineGradient);
        assertTrue(decoded.usesGradient());
        HomeHeaderSurface.GradientStops stops=HomeHeaderSurface.gradientStops(decoded,Color.RED,Color.GREEN);
        assertEquals(Color.argb(Math.round(73*255/100f),255,0,0),stops.colors[0]);
        assertEquals(Color.argb(Math.round(28*255/100f),0,0,255),stops.colors[2]);
        assertEquals(.21f,stops.positions[1],.0001f);
        legacy.remove("opacity");
        try { HomeHeaderSurface.decode(legacy.toString()); fail("Missing old field accepted"); } catch(IllegalArgumentException expected) { }
    }
    @Test public void everyGradientModeHasOrderedStopsAndPreservesIndependentOpacity() {
        HomeHeaderSurface.Design design=HomeHeaderSurface.defaults(HomeHeaderSurface.GRADIENT)
                .with(HomeHeaderSurface.COLOR_CHOICE,4).with(HomeHeaderSurface.CUSTOM_COLOR,Color.RED).with(HomeHeaderSurface.OPACITY,20)
                .with(HomeHeaderSurface.MIDDLE_ENABLED,1).with(HomeHeaderSurface.MIDDLE_CHOICE,4).with(HomeHeaderSurface.MIDDLE_COLOR,Color.GREEN)
                .with(HomeHeaderSurface.MIDDLE_OPACITY,60).with(HomeHeaderSurface.END_CHOICE,4).with(HomeHeaderSurface.END_COLOR,Color.BLUE)
                .with(HomeHeaderSurface.END_OPACITY,100);
        int first=Color.argb(51,255,0,0), mid=Color.argb(153,0,255,0), end=Color.BLUE;
        for(int mode=0;mode<HomeHeaderSurface.GRADIENT_MODES.length;mode++) for(int point=5;point<=95;point++) {
            HomeHeaderSurface.GradientStops stops=HomeHeaderSurface.gradientStops(
                    design.with(HomeHeaderSurface.GRADIENT_MODE,mode).with(HomeHeaderSurface.MIDPOINT,point),Color.GRAY,Color.MAGENTA);
            assertEquals(stops.colors.length,stops.positions.length);
            assertEquals(0f,stops.positions[0],0f); assertEquals(1f,stops.positions[stops.positions.length-1],0f);
            for(int i=1;i<stops.positions.length;i++) assertTrue(stops.positions[i]>stops.positions[i-1]);
            if(mode==HomeHeaderSurface.RIPPLE || mode==HomeHeaderSurface.RINGS)
                assertArrayEquals(new int[]{first,mid,end,mid,first,mid,end,mid,first},stops.colors);
            else if(mode==HomeHeaderSurface.BANDS) assertArrayEquals(new int[]{first,first,mid,mid,end,end},stops.colors);
            else if(mode==HomeHeaderSurface.REFLECTED_GRADIENT) assertArrayEquals(new int[]{end,mid,first,mid,end},stops.colors);
            else if(mode==HomeHeaderSurface.SPLIT_GRADIENT) assertArrayEquals(new int[]{first,first,mid,end,end},stops.colors);
            else assertArrayEquals(new int[]{first,mid,end},stops.colors);
        }
    }
    @Test public void gradientPalettesDoNotChangeGeometryOrOutlineAndRoundTrip() {
        Context c=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs=c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        try {
            for(int style=HomeHeaderSurface.FLOATING;style<=HomeHeaderSurface.LAST_STYLE;style++) {
                HomeHeaderSurface.Design base=HomeHeaderSurface.defaults(style).with(HomeHeaderSurface.OPACITY,64)
                        .with(HomeHeaderSurface.GRADIENT_MODE,HomeHeaderSurface.RADIAL_GRADIENT)
                        .with(HomeHeaderSurface.GLOW_ORIGIN,8).with(HomeHeaderSurface.BORDER_DIRECTION,7);
                for(int p=0;p<HomeHeaderSurface.PALETTE_NAMES.length;p++) {
                    HomeHeaderSurface.Design d=HomeHeaderSurface.applyPalette(base,p);
                    assertTrue(d.usesGradient()); assertTrue(d.middleEnabled);
                    assertEquals(base.opacity,d.middleOpacity); assertEquals(base.opacity,d.endOpacity);
                    assertEquals(base.radius,d.radius); assertEquals(base.outline,d.outline);
                    assertEquals(base.borderColor,d.borderColor); assertEquals(base.direction,d.direction);
                    assertEquals(base.gradientMode,d.gradientMode); assertEquals(base.glowOrigin,d.glowOrigin);
                    assertEquals(base.borderDirection,d.borderDirection);
                    assertEquals(base.lineWidth,d.lineWidth);
                    assertEquals(HomeHeaderSurface.contentSpacing(base),HomeHeaderSurface.contentSpacing(d));
                    assertEquals(HomeHeaderSurface.encode(d),HomeHeaderSurface.encode(HomeHeaderSurface.decode(HomeHeaderSurface.encode(d))));
                }
                HomeHeaderSurface.Design d=HomeHeaderSurface.applyPalette(base,0).with(HomeHeaderSurface.OUTLINE_GRADIENT,1)
                        .with(HomeHeaderSurface.BORDER_END_COLOR,Color.GREEN).with(HomeHeaderSurface.BORDER_END_OPACITY,32);
                HomeHeaderSurface.save(c,d);
                assertEquals(HomeHeaderSurface.encode(d),HomeHeaderSurface.encode(HomeHeaderSurface.load(c)));
            }
            assertFalse(HomeHeaderSurface.defaults(HomeHeaderSurface.CLEAR).with(HomeHeaderSurface.FILL_GRADIENT,1).usesGradient());
        } finally { prefs.edit().clear().commit(); }
    }
    @Test public void newDirectionsAndGlowOriginsAreValid() {
        android.graphics.RectF r=new android.graphics.RectF(16,36,368,84);
        assertArrayEquals(new float[]{16,36,368,84},HomeHeaderSurface.linearCoordinates(r,4),0f);
        assertArrayEquals(new float[]{368,84,16,36},HomeHeaderSurface.linearCoordinates(r,5),0f);
        assertArrayEquals(new float[]{368,36,16,84},HomeHeaderSurface.linearCoordinates(r,6),0f);
        assertArrayEquals(new float[]{16,84,368,36},HomeHeaderSurface.linearCoordinates(r,7),0f);
        for(int i=0;i<HomeHeaderSurface.GLOW_ORIGINS.length;i++){
            float[] xy=HomeHeaderSurface.glowCenter(i);
            assertTrue(xy[0]>=0 && xy[0]<=1); assertTrue(xy[1]>=0 && xy[1]<=1);
        }
    }
    @Test public void gradientShadersAreClearedAfterDrawingEachStyle() {
        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(384,84,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas=new android.graphics.Canvas(bitmap);
        android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        for(int style=HomeHeaderSurface.FLOATING;style<=HomeHeaderSurface.LAST_STYLE;style++) {
            for(int mode=0;mode<HomeHeaderSurface.GRADIENT_MODES.length;mode++) {
                HomeHeaderSurface.Design d=HomeHeaderSurface.applyPalette(HomeHeaderSurface.defaults(style),1)
                        .with(HomeHeaderSurface.GRADIENT_MODE,mode).with(HomeHeaderSurface.OUTLINE_GRADIENT,1);
                HomeHeaderSurface.drawDesign(canvas,paint,0,0,384,84,36,84,1,d,Color.GRAY,Color.MAGENTA);
                assertNull(paint.getShader()); assertEquals(android.graphics.Paint.Style.FILL,paint.getStyle());
            }
        }
    }

    @Test public void optionalGradientKeepsItsEditsWhenDisabledAndReenabled() {
        Context c=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs=c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        try {
            String slot="header_v3_"+HomeHeaderSurface.FLOATING+"_";
            prefs.edit().putInt(slot+"opacity",82).putInt(slot+"end_opacity",0).putInt(slot+"end_choice",0)
                    .putInt(slot+"direction",0).putInt("header_style",HomeHeaderSurface.FLOATING).commit();
            HomeHeaderSurface.Design old=HomeHeaderSurface.load(c);
            assertFalse(old.usesGradient()); assertEquals(82,old.endOpacity); assertEquals(2,old.direction);
            HomeHeaderSurface.Design fade=old.with(HomeHeaderSurface.FILL_GRADIENT,1)
                    .with(HomeHeaderSurface.END_OPACITY,0).with(HomeHeaderSurface.END_CHOICE,0).with(HomeHeaderSurface.DIRECTION,0);
            HomeHeaderSurface.save(c,fade.with(HomeHeaderSurface.FILL_GRADIENT,0));
            HomeHeaderSurface.Design restored=HomeHeaderSurface.load(c).with(HomeHeaderSurface.FILL_GRADIENT,1);
            assertEquals(HomeHeaderSurface.encode(fade),HomeHeaderSurface.encode(restored));
        } finally { prefs.edit().clear().commit(); }
    }

    @Test public void splitTracksAvatarAndMirrorsWithoutOverlapping() {
        for(boolean rtl:new boolean[]{false,true}) {
            android.graphics.RectF[] parts=HomeHeaderSurface.splitBounds(0,384,38,82,1,rtl?342:42,rtl);
            assertNotNull(parts);
            assertEquals(40f,parts[0].width(),0f);
            assertEquals(4f,rtl?parts[0].left-parts[1].right:parts[1].left-parts[0].right,0f);
        }
        assertNull(HomeHeaderSurface.splitBounds(0,384,38,82,1,0,false));
        assertNull(HomeHeaderSurface.splitBounds(0,90,38,82,1,42,false));
        assertEquals(HomeHeaderSurface.LAST_STYLE+1,HomeHeaderSurface.STYLE_NAMES.length);
    }

    @Test public void fiveStopsAndGlowSurviveExportAndAnglesArePhysical() {
        HomeHeaderSurface.Design d=HomeHeaderSurface.defaults(HomeHeaderSurface.COMPACT)
            .with(HomeHeaderSurface.FILL_GRADIENT,1).with(HomeHeaderSurface.MIDDLE_ENABLED,1)
            .with(HomeHeaderSurface.EXTRA,2).with(HomeHeaderSurface.GLOW,1)
            .with(HomeHeaderSurface.ANGLE,315).with(HomeHeaderSurface.EDGE_ANGLE,100);
        assertEquals(HomeHeaderSurface.encode(d),HomeHeaderSurface.encode(HomeHeaderSurface.decode(HomeHeaderSurface.encode(d))));
        assertEquals(5,HomeHeaderSurface.gradientStops(d,Color.BLACK,Color.WHITE).colors.length);
        android.graphics.RectF r=new android.graphics.RectF(0,0,384,48);
        assertArrayEquals(new float[]{0,24,384,24},HomeHeaderSurface.angled(r,0),.001f);
        assertArrayEquals(new float[]{192,0,192,48},HomeHeaderSurface.angled(r,90),.001f);
        assertEquals(7f,HomeHeaderSurface.profileShift(HomeHeaderSurface.PILLS,1f),0f);
    }

    @Test public void effectsKeepAllPaletteStopsAndEdgeSettings() {
        HomeHeaderSurface.Design base=HomeHeaderSurface.defaults(HomeHeaderSurface.FLOATING)
                .with(HomeHeaderSurface.GLOW,1).with(HomeHeaderSurface.OPACITY,75);
        for(int i=0;i<HomeHeaderSurface.PALETTE_NAMES.length;i++) {
            HomeHeaderSurface.Design d=HomeHeaderSurface.applyPalette(base,i);
            int[] colors=HomeHeaderSurface.paletteColors(i);
            int[] actual=HomeHeaderSurface.gradientStops(d,Color.BLACK,Color.WHITE).colors;
            assertEquals(colors.length,actual.length);
            for(int j=0;j<colors.length;j++) assertEquals(colors[j],actual[j]|0xff000000);
            for(int k=0;k<HomeHeaderSurface.GRADIENT_PRESETS.length;k++) {
                HomeHeaderSurface.Design e=HomeHeaderSurface.applyGradientPreset(d,k);
                assertEquals(d.radius,e.radius);
                assertEquals(d.borderColor,e.borderColor);
                assertEquals(1,e.value(HomeHeaderSurface.GLOW));
                assertArrayEquals(actual,HomeHeaderSurface.gradientStops(e.with(HomeHeaderSurface.GRADIENT_MODE,0),Color.BLACK,Color.WHITE).colors);
                assertEquals(HomeHeaderSurface.encode(e),HomeHeaderSurface.encode(HomeHeaderSurface.decode(HomeHeaderSurface.encode(e))));
            }
        }
    }

    @Test public void glowAndEqualizerRemainIndependent() {
        HomeHeaderSurface.Design base=HomeHeaderSurface.applyPalette(HomeHeaderSurface.defaults(HomeHeaderSurface.UNDERLINE),11)
                .with(HomeHeaderSurface.EQ_HEIGHT,24).with(HomeHeaderSurface.EQ_SPEED,2)
                .with(HomeHeaderSurface.EQ_PITCH,7).with(HomeHeaderSurface.EQ_PATTERN,3);
        assertEquals(18,HomeHeaderSurface.extraHeight(base));
        assertEquals(0,HomeHeaderSurface.extraHeight(base.with(HomeHeaderSurface.EQ_HEIGHT,4)));
        assertEquals(242,HomeHeaderSurface.PALETTE_NAMES.length);
        assertEquals(98,HomeHeaderSurface.GRADIENT_PRESETS.length);
        android.graphics.Canvas canvas=new android.graphics.Canvas(android.graphics.Bitmap.createBitmap(384,102,android.graphics.Bitmap.Config.ARGB_8888));
        android.graphics.Paint paint=new android.graphics.Paint();
        for(int mode=0;mode<4;mode++){
            HomeHeaderSurface.Design d=HomeHeaderSurface.glowPalette(base,37).with(HomeHeaderSurface.LIGHT_MODE,mode)
                    .with(HomeHeaderSurface.LIGHT_DIRECTION,8).with(HomeHeaderSurface.LIGHT_ANGLE,271);
            assertEquals(base.customColor,d.customColor); assertEquals(base.endColor,d.endColor);
            assertEquals(HomeHeaderSurface.encode(d),HomeHeaderSurface.encode(HomeHeaderSurface.decode(HomeHeaderSurface.encode(d))));
            HomeHeaderSurface.drawDesign(canvas,paint,0,0,384,102,36,84,1,d,Color.GRAY,Color.MAGENTA);
            assertNull(paint.getShader());assertEquals(android.graphics.Paint.Style.FILL,paint.getStyle());
            for(int i=0;i<100;i++) {
                float y=HomeHeaderSurface.barLevel(i,100,mode,1.3f);
                assertTrue(y>0 && y<=1.00001f);
            }
        }
    }
    @Test public void chipClipMirrorsAndPreservesButtonHeight() {
        android.graphics.Rect l=HomeHeaderSurface.chipWindow(338,48,1,false);
        android.graphics.Rect r=HomeHeaderSurface.chipWindow(338,48,1,true);
        assertEquals(10,l.left); assertEquals(336,l.right);
        assertEquals(36,l.height()); assertEquals(l.width(),r.width());
        assertEquals(338-l.left,r.right);assertEquals(338-l.right,r.left);
    }

    @Test public void retroCollectionsKeepMotionAndGlow() {
        HomeHeaderSurface.Design d=HomeHeaderSurface.defaults(HomeHeaderSurface.UNDERLINE)
                .with(HomeHeaderSurface.GLOW,1).with(HomeHeaderSurface.LIGHT_MODE,3)
                .with(HomeHeaderSurface.EQ_HEIGHT,22).with(HomeHeaderSurface.EQ_SPEED,1);
        assertEquals(HomeHeaderSurface.PALETTE_NAMES.length,HomeHeaderSurface.CLASSIC_COUNT+
                HomeHeaderSurface.COLLECTIONS.length*HomeHeaderSurface.COLLECTION_SIZE);
        for(int i=HomeHeaderSurface.CLASSIC_COUNT;i<HomeHeaderSurface.PALETTE_NAMES.length;i++) {
            HomeHeaderSurface.Design look=HomeHeaderSurface.applyLook(d,i);
            assertTrue(look.usesGradient()); assertEquals(d.style,look.style);
            assertEquals(22,look.value(HomeHeaderSurface.EQ_HEIGHT));assertEquals(1,look.value(HomeHeaderSurface.EQ_SPEED));
            assertEquals(3,look.value(HomeHeaderSurface.LIGHT_MODE)); assertEquals(1,look.value(HomeHeaderSurface.GLOW));
            assertEquals(HomeHeaderSurface.paletteColors(i)[0],look.customColor);
        }
    }
    @Test public void retiredStylesPreserveImportedColors() throws Exception {
        int[] targets={HomeHeaderSurface.PILLS,HomeHeaderSurface.UNDERLINE,HomeHeaderSurface.EDITORIAL};
        HomeHeaderSurface.Design base=HomeHeaderSurface.applyPalette(HomeHeaderSurface.defaults(HomeHeaderSurface.COMPACT),20);
        for(int i=0;i<3;i++){
            org.json.JSONObject json=new org.json.JSONObject(HomeHeaderSurface.encode(base));
            json.put("style",9+i);
            HomeHeaderSurface.Design restored=HomeHeaderSurface.decode(json.toString());
            assertEquals(targets[i],restored.style);
            assertEquals(base.customColor,restored.customColor);assertEquals(base.endColor,restored.endColor);
        }
    }
    @Test public void effectRecipesRoundTripAndPreserveAlpha() {
        Context c=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences p=c.getSharedPreferences("fx_test",Context.MODE_PRIVATE);
        int[] original={0,0x44556677,0xff08aadd,0xffffdddd,0xaafe8010,0x80aa0080};
        for(int i=0;i<ThemeBackground.Effects.LOOKS.length;i++){
            ThemeBackground.Effects fx=ThemeBackground.Effects.preset(i);
            android.content.SharedPreferences.Editor editor=p.edit();
            fx.write(editor);
            editor.apply();
            ThemeBackground.Effects saved=ThemeBackground.Effects.read(p);
            for(int k=0;k<=ThemeBackground.Effects.INVERT_MAP;k++)assertEquals(fx.get(k),saved.get(k));
            int[] pixels=original.clone();
            saved.process(pixels,2,3,HomeHeaderSurface.paletteColors(saved.get(ThemeBackground.Effects.PALETTE)),original);
            if(i==0)assertArrayEquals(original,pixels);
            for(int j=0;j<pixels.length;j++)assertEquals(original[j]>>>24,pixels[j]>>>24);
        }
        p.edit().clear().apply();
    }

    @Test public void layersAreIndependentAndRetiredShapesMigrate(){
        assertEquals(HomeHeaderSurface.FLOATING,HomeHeaderSurface.defaults(12).style);
        assertEquals(HomeHeaderSurface.UNDERLINE,HomeHeaderSurface.defaults(14).style);
        assertEquals(HomeHeaderSurface.GRADIENT,HomeHeaderSurface.defaults(15).style);
        ThemeBackground.Effects fx=ThemeBackground.Effects.preset(0)
                .with(ThemeBackground.Effects.WASH,1).with(ThemeBackground.Effects.ALPHA,100)
                .with(ThemeBackground.Effects.ROTATE,270).with(ThemeBackground.Effects.INK,241);
        assertEquals(270,fx.get(ThemeBackground.Effects.ROTATE));
        assertEquals(0,fx.get(ThemeBackground.Effects.PALETTE));
        int[] pixels={0xff000000,0xff000000,0xff000000};
        fx.process(pixels,1,3,HomeHeaderSurface.paletteColors(0),null);
        assertTrue(pixels[0]!=pixels[2]);
        assertFalse(fx.with(ThemeBackground.Effects.ALPHA,0).active());
    }

    @Test public void namedLooksSaveWithEditsAndDoNotReplaceThePhoto(){
        Context c=RuntimeEnvironment.getApplication();
        java.util.Map<String,ThemeBackground.Effects> previous=ThemeBackground.savedEffects(c);
        ThemeBackground.Adjustments settings=ThemeBackground.adjustments(c);
        ThemeBackground.Effects old=ThemeBackground.effects(c);
        try{
            java.util.Map<String,ThemeBackground.Effects> looks=new java.util.TreeMap<>();
            for(int i=0;i<ThemeBackground.Effects.LOOKS.length;i++){
                ThemeBackground.Effects fx=ThemeBackground.Effects.preset(i);
                assertEquals(fx.encode(),ThemeBackground.Effects.decode(fx.encode()).encode());
                assertFalse(fx.with(ThemeBackground.Effects.MASTER,0).active());
                looks.put(ThemeBackground.Effects.LOOKS[i],fx);
            }
            ThemeBackground.saveAdjustments(c,settings,old,looks);
            java.util.Map<String,ThemeBackground.Effects> loaded=ThemeBackground.savedEffects(c);
            assertEquals(looks.keySet(),loaded.keySet());
            for(String name:looks.keySet())assertEquals(looks.get(name).encode(),loaded.get(name).encode());
        }finally{ThemeBackground.saveAdjustments(c,settings,old,previous);}
    }
}
