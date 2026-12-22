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
        assertTrue(g.layoutWidth/2.8125f>=400f-1f);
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
}
