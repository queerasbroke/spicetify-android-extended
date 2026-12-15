package app.spicetify.extension.spotify.settings;
import org.junit.Test;
import static org.junit.Assert.*;
public class ColorMathTest {
    @Test public void primaryColorsAndLightness(){
        assertEquals(0xffff0000,ColorMath.fromHsl(0,1,.5f));
        assertEquals(0xff00ff00,ColorMath.fromHsl(120,1,.5f));
        assertEquals(0xff0000ff,ColorMath.fromHsl(240,1,.5f));
        assertEquals(0xff000000,ColorMath.fromHsl(275,1,0));
        assertEquals(0xffffffff,ColorMath.fromHsl(275,1,1));
        assertEquals(0xff808080,ColorMath.fromHsl(275,0,.5f));
    }
    @Test public void roundTrips(){
        for(int r=0;r<256;r+=17)for(int g=0;g<256;g+=17)for(int b=0;b<256;b+=17){
            int color=0xff000000|(r<<16)|(g<<8)|b; float[] hsl=ColorMath.toHsl(color);
            assertEquals(color,ColorMath.fromHsl(hsl[0],hsl[1],hsl[2]));
        }
    }
    @Test public void neutralEditRetainsHue(){
        float[] hsl=ColorMath.toHsl(0xffb68de8); float hue=hsl[0];
        ColorMath.syncHsl(0xff808080,hsl);
        assertEquals(hue,hsl[0],0f);assertEquals(0,hsl[1],0f);
    }
}
