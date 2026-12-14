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
            assertEquals(HomeHeaderSurface.ORIGINAL, HomeHeaderSurface.load(c).style);
            HomeHeaderSurface.save(c, new HomeHeaderSurface.Design(HomeHeaderSurface.FLOATING, 120, -3, 60, 99, false));
            HomeHeaderSurface.Design d = HomeHeaderSurface.load(c);
            assertEquals(HomeHeaderSurface.FLOATING, d.style); assertEquals(100, d.opacity);
            assertEquals(0, d.inset); assertEquals(32, d.radius); assertEquals(12, d.spacing); assertFalse(d.outline);
        } finally { prefs.edit().clear().commit(); }
    }
    @Test public void floatingGeometryReservesSideSpaceAndClampsVerticalInset() {
        HomeHeaderSurface.Design d = new HomeHeaderSurface.Design(HomeHeaderSurface.FLOATING, 50, 18, 24, 4, true, 99);
        assertEquals(18, HomeHeaderSurface.effectiveSpacing(d));
        assertEquals(6, d.verticalInset);
        assertEquals(4, HomeHeaderSurface.effectiveSpacing(new HomeHeaderSurface.Design(HomeHeaderSurface.CLEAR, 50, 18, 24, 4, true)));
        assertEquals(0, HomeHeaderSurface.effectiveSpacing(HomeHeaderSurface.defaults(HomeHeaderSurface.ORIGINAL)));
        Context c = RuntimeEnvironment.getApplication();
        try {
            HomeHeaderSurface.save(c, d);
            assertEquals(6, HomeHeaderSurface.load(c).verticalInset);
        } finally { c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE).edit().clear().commit(); }
    }
    @Test public void preferenceDefaultsToTransparentAndCanBeDisabled() {
        Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE).edit().clear().commit();
        try {
            assertTrue(HomeHeaderSurface.enabled(c));
            HomeHeaderSurface.setEnabled(c, false);
            assertFalse(HomeHeaderSurface.enabled(c));
        } finally { c.getSharedPreferences("spicetify_theme", Context.MODE_PRIVATE).edit().clear().commit(); }
    }
}
