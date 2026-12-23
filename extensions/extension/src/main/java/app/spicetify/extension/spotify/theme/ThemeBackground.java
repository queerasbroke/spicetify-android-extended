package app.spicetify.extension.spotify.theme;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.view.View;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Draws a theme's image behind Spotify's main screen. A theme that brings an image saves a copy at
 * about screen size in app-private storage when it's chosen, and choosing a theme without one deletes
 * it. While it's saved, {@link ThemeRuntime} makes the page background see-through so the image shows.
 */
public final class ThemeBackground {
    private static final String FILE = "spicetify_background";
    private static final String PREFERENCES = "spicetify_theme";
    private static final String BLUR = "background_blur";
    /** Separate override, not owned by a Marketplace theme. */
    private static final String PERSONAL = "spicetify_personal_background";
    private static final String DIM = "personal_background_dim";
    private static final String STRENGTH = "personal_background_blur_strength";
    private static final String SINGLE = "personal_background_single_layer";
    private static final String ZOOM = "personal_background_zoom";
    private static final String X = "personal_background_x";
    private static final String Y = "personal_background_y";
    private static final String SURFACE = "personal_background_surface_opacity";
    /** The blur works on a copy no larger than this on either side, which drawing scales up; blurred, it loses nothing. */
    private static final int BLUR_SIZE = 540;
    /** The most memory one decode may take: a 4096x2048 image. Larger ones decode at a fraction of their size. */
    private static final long MAX_DECODED_BYTES = 32L * 1024 * 1024;
    /** The image Spotify's screen draws, decoded once per process. Tests reset it. */
    static volatile Bitmap cached;

    private ThemeBackground() {}

    /**
     * Puts the saved image behind Spotify's main activity; does nothing when none is saved or the
     * activity isn't the one with {@code main_content}.
     */
    @SuppressLint("DiscouragedApi") // Spotify's view ID isn't known when the extension is compiled.
    static synchronized void applyTo(Activity activity) {
        File file = activeFile(activity);
        if (!file.exists()) return;
        int mainContentId = activity.getResources().getIdentifier("main_content", "id", activity.getPackageName());
        View mainContent = mainContentId == 0 ? null : activity.findViewById(mainContentId);
        if (mainContent == null) return;
        Effects fx=effects(activity);
        if (cached == null) {
            cached = fx.active()?decodeSource(file,activity):decode(file, activity);
            if (cached == null) return;
        }
        Adjustments options = adjustments(activity);
        Bitmap ready=fx.active() && renderedSource.get()==cached ? cached : null;
        Bitmap shown=ready==null?cached:ready;
        CenterCrop window=new CenterCrop(shown,options);
        CenterCrop inner=options.singleLayer?null:new CenterCrop(shown,options);
        activity.getWindow().setBackgroundDrawable(window);
        // SpotifyMainActivity.onCreate paints android:id/content opaque black, above the window.
        View content = activity.findViewById(android.R.id.content);
        if (content != null) content.setBackground(null);
        // A single window-sized image avoids independent crops in the main content.
        // Legacy mode is available if a Spotify surface obscures the window.
        mainContent.setBackground(inner);
        if(fx.active() && ready==null)renderInstalled(cached,options,fx,window,inner);
        if (HomeHeaderSurface.enabled(activity)) HomeHeaderSurface.install(mainContent);
    }

    /** Whether an image is saved to draw behind Spotify. */
    public static boolean hasImage(Context context) {
        return activeFile(context).isFile();
    }

    private static File activeFile(Context context) {
        File personal = new File(context.getFilesDir(), PERSONAL);
        return personal.isFile() ? personal : new File(context.getFilesDir(), FILE);
    }

    public static boolean hasPersonalImage(Context context) {
        return new File(context.getFilesDir(), PERSONAL).isFile();
    }

    /** An independent override, deliberately not removed when switching color themes. */
    public static synchronized void savePersonalImage(Context context, byte[] image) throws IOException {
        bounds(image);
        File staged = File.createTempFile("personal-background-", ".tmp", context.getFilesDir());
        try {
            try (FileOutputStream output = new FileOutputStream(staged)) {
                output.write(image);
            }
            if (!staged.renameTo(new File(context.getFilesDir(), PERSONAL))) {
                throw new IOException("Could not save personal background");
            }
            cached = null;
        } finally {
            staged.delete();
        }
    }

    public static synchronized boolean clearPersonalImage(Context context) {
        File file = new File(context.getFilesDir(), PERSONAL);
        if (file.exists() && !file.delete()) return false;
        cached = null;
        return true;
    }

    public static int dimPercent(Context context) {
        return percent(preferences(context).getInt(DIM, 50));
    }

    public static void setDimPercent(Context context, int value) {
        preferences(context).edit().putInt(DIM, percent(value)).apply();
    }

    public static int surfacePercent(Context context) {
        return percent(preferences(context).getInt(SURFACE, 25));
    }

    public static void setSurfacePercent(Context context, int value) {
        preferences(context).edit().putInt(SURFACE, percent(value)).apply();
    }

    public static int blurStrength(Context context) {
        return Math.max(0, Math.min(24, preferences(context).getInt(STRENGTH, 0)));
    }

    public static void setBlurStrength(Context context, int value) {
        preferences(context).edit().putInt(STRENGTH, Math.max(0, Math.min(24, value))).apply();
        cached = null;
    }

    private static int percent(int value) { return Math.max(0, Math.min(100, value)); }

    public static boolean blurEnabled(Context context) {
        return preferences(context).getBoolean(BLUR, false);
    }

    /** Saves the choice; Spotify's screen takes it when it's created again. */
    public static void setBlur(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(BLUR, enabled).apply();
        cached = null;
    }

    /** Immutable, additive controls. A zeroed stack leaves every original pixel intact. */
    public static final class Effects {
        public static final int WARP=0, AMOUNT=1, SIZE=2, TONE=3, MIX=4, PALETTE=5,
                TEXTURE=6, DEPTH=7, PERIOD=8, BLOOM=9, VIGNETTE=10, SHADE=11, SEED=12,
                WASH=13, INK=14, ALPHA=15, ROTATE=16, BLEND=17, PATTERN=18, WEIGHT=19, SCALE=20, TILT=21, REPEAT=22,
                MASTER=23, FLIP=24, CENTER_X=25, CENTER_Y=26, DYE=27, PIGMENT=28, INVERT_MAP=29;
        public static final String[] DYES={"Original","Light","Dark","Palette"};
        public static final String[] WASHES={"Off","Linear","Satin","Spotlight","Diamond","Color bands","Ripple","Halo rings"};
        public static final String[] BLENDS={"Normal","Screen","Multiply","Overlay","Difference"};
        public static final String[] PATTERNS={"Off","Pinstripe","Grid","Checkerboard","Polka dots","Cross stitch","Chevron","Diamond mesh","Herringbone","Window blinds","Pixel stars","Barcode","Tartan"};
        private static final int[] LAYER={0,170,35,90,0,0,28,42,0,3};
        public static final String[] WARPS={"Off","RGB split","VHS tracking","Pixel mosaic","Liquid glass","Mirror fold","Prism tiles"};
        public static final String[] TONES={"Off","Duotone","Gradient map","Solarize","Posterize","Negative","Cross process"};
        public static final String[] TEXTURES={"Off","Film grain","CRT scanlines","Halftone print","Ordered dither","Film dust","RGB grille","Recycled paper","Magnetic tape","Woven silk","Photocopier"};
        public static final String[] LOOKS={"Clean","Rental VHS","Arcade monitor","Chrome orchid","Faded Super 8",
                "Xerox flyer","Holographic disc","Pixel sunset","Infrared club","Peach cinema","Green terminal",
                "Copy machine","Analog afterglow","Liquid pearl","Kaleidoscope","Midnight zine","Glitch pop",
            "Abertura 88",
            "Croma prism",
            "Fita de verão",
            "Hotel tropical",
            "Gloss holográfico",
            "Rosa metálico",
            "Rave xerox",
            "Cartaz ácido",
            "Litoral FM",
            "Vapor pool",
            "Cortina de veludo",
            "Camarim",
            "Vitrine 1999",
            "Cromo de bolso",
            "Fora do ar",
            "Canal 13",
            "Flash de pista",
            "Rosa de cetim",
            "Céu de acrílico",
            "Sinal fantasma",
            "Praia magnética",
            "Laser de feira",
            "Xerox violeta",
            "Pérola líquida"
        };
        private static final String[] KEYS={"warp","amount","size","tone","mix","palette","texture","depth","period","bloom","vignette","shade","seed","wash","ink","alpha","rotate","blend","pattern","weight","scale","tilt","repeat","master","flip","center_x","center_y","dye","pigment","invert_map"};
        private static final int[][] RECIPES={
            {0,40,35,0,60,0,0,30,35,0,0,0,0},
            {2,46,32,6,31,0,2,36,28,20,30,21,11},
            {1,28,40,4,42,0,6,40,26,32,27,18,1},
            {0,30,42,2,83,133,1,8,25,26,22,20,4},
            {0,22,25,6,38,0,5,36,35,22,44,15,12},
            {0,30,40,1,90,103,3,63,46,0,12,25,0},
            {4,24,62,2,64,128,0,20,45,35,12,20,0},
            {3,95,28,2,62,152,4,30,14,0,18,20,0},
            {1,16,34,3,68,0,1,20,16,28,35,25,7},
            {0,36,30,2,58,76,1,18,22,12,27,18,2},
            {0,36,45,1,100,160,2,42,24,28,45,20,0},
            {0,25,35,4,89,0,4,64,17,0,12,26,0},
            {2,14,15,2,39,166,2,21,20,38,25,14,6},
            {4,38,72,2,63,131,0,36,25,23,23,25,0},
            {6,90,72,2,42,151,0,25,36,15,17,27,3},
            {5,65,22,1,86,165,3,40,19,0,28,36,4},
            {2,65,53,2,53,161,6,22,38,12,26,25,10},
            {0,40,35,6,35,0,2,20,25,23,24,14,0,2,170,43,73,1,1,19,24,20,3},
            {1,38,22,0,60,0,6,26,26,0,22,20,0,4,174,36,40,3,7,26,48,15,3},
            {2,41,45,6,32,0,8,32,22,24,26,12,47,1,183,28,95,1,9,16,38,90,3},
            {0,0,0,2,54,189,7,17,20,0,13,18,0,3,190,36,0,3,12,24,57,0,3},
            {4,17,74,2,42,200,0,30,35,28,13,23,0,6,195,31,117,1,10,38,52,12,3},
            {0,0,0,1,26,198,1,10,15,14,20,10,0,2,201,51,81,3,4,21,24,45,3},
            {3,22,19,4,52,0,10,50,31,0,21,19,0,5,206,44,32,3,11,23,64,5,5},
            {0,0,0,3,30,0,4,17,28,0,24,18,0,1,208,39,125,4,3,25,43,30,3},
            {2,21,30,6,28,0,2,20,19,12,20,26,8,7,218,39,0,3,2,27,44,22,4},
            {4,37,52,0,50,0,1,13,20,25,20,19,0,1,225,44,110,1,6,19,53,90,3},
            {0,0,0,2,60,230,9,17,14,10,40,19,0,6,231,33,0,2,8,18,46,0,5},
            {0,0,0,6,27,0,5,12,22,35,29,14,11,3,232,42,0,1,5,18,35,45,3},
            {0,40,35,2,32,195,1,9,19,20,21,25,4,3,196,38,0,1,10,50,53,14,3,90,1,76,22,3,194,0},
            {1,29,27,2,71,200,9,17,34,15,11,27,2,2,204,56,77,3,1,30,15,115,3,88,1,50,50,3,197,0},
            {2,80,71,6,69,0,8,49,53,14,41,22,8,5,170,28,90,4,11,28,73,90,8,93,0,50,50,3,175,0},
            {1,68,53,1,84,178,2,51,22,32,38,18,9,7,179,43,0,3,2,23,32,0,6,85,0,34,67,1,180,1},
            {3,20,35,3,28,0,6,21,17,24,22,23,11,4,211,63,0,4,3,41,42,30,2,94,1,23,32,3,208,0},
            {0,0,0,2,52,235,9,21,18,16,29,21,1,6,230,46,115,3,8,15,64,35,4,95,0,50,50,3,241,0},
            {4,23,59,2,64,218,1,11,25,29,18,20,0,3,227,57,0,1,4,34,28,20,3,85,0,70,20,3,219,0},
            {5,68,88,5,22,0,2,29,22,12,23,17,0,1,181,27,47,4,9,27,54,90,3,96,1,50,50,2,180,0},
            {2,31,31,2,43,222,5,25,36,25,25,20,14,1,218,39,93,1,6,36,53,0,4,97,0,50,50,3,183,0},
            {6,78,48,6,39,0,6,27,22,21,31,23,1,7,211,54,0,3,7,42,61,4,6,95,1,44,55,3,206,0},
            {0,0,0,1,93,209,10,63,14,0,22,16,19,5,194,30,155,3,5,30,37,0,6,100,0,50,50,2,180,0},
            {4,61,85,2,60,199,1,8,28,39,31,24,5,4,201,41,0,1,12,14,70,38,3,89,1,66,30,3,226,1}
        };
        private final int[] v;
        private Effects(int[] values) {
            v=java.util.Arrays.copyOf(values,KEYS.length);
            if(values.length<KEYS.length){
                int[] tail={100,0,50,50,0,170,0};
                for(int i=Math.max(values.length,23);i<KEYS.length;i++)v[i]=tail[i-23];
            }
            if(values.length==13)System.arraycopy(LAYER,0,v,13,LAYER.length);
            for(int i=0;i<v.length;i++) {
                int max=i==DYE?DYES.length-1:i==FLIP||i==INVERT_MAP?1:i==WARP?WARPS.length-1:i==TONE?TONES.length-1:i==TEXTURE?TEXTURES.length-1:
                        i==WASH?WASHES.length-1:i==BLEND?BLENDS.length-1:i==PATTERN?PATTERNS.length-1:
                        i==ROTATE||i==TILT?359:i==REPEAT?10:i==PALETTE||i==INK||i==PIGMENT?HomeHeaderSurface.PALETTE_NAMES.length-1:100;
                v[i]=Math.max(0,Math.min(max,v[i]));
            }
        }
        public static Effects preset(int n){return new Effects(RECIPES[Math.max(0,Math.min(n,RECIPES.length-1))]);}
        public int get(int i){return v[i];}
        public Effects with(int i,int value){int[] a=v.clone(); a[i]=value; return new Effects(a);}
        public String encode(){
            StringBuilder s=new StringBuilder("fx1");
            for(int x:v)s.append(',').append(x);
            return s.toString();
        }
        public static Effects decode(String raw){
            if(raw==null||raw.length()>512)throw new IllegalArgumentException();
            String[] fields=raw.split(",",-1);
            if(!fields[0].equals("fx1")||fields.length!=KEYS.length+1)throw new IllegalArgumentException();
            int[] data=new int[KEYS.length];
            for(int i=0;i<data.length;i++)data[i]=Integer.parseInt(fields[i+1]);
            Effects result=new Effects(data);
            if(!java.util.Arrays.equals(data,result.v))throw new IllegalArgumentException();
            return result;
        }
        public boolean active(){
            if(v[MASTER]==0)return false;
            return (v[WASH]!=0 && v[ALPHA]>0) || (v[PATTERN]!=0 && v[WEIGHT]>0) || (v[WARP]!=0 && v[AMOUNT]>0) || (v[TONE]!=0 && v[MIX]>0) ||
                    (v[TEXTURE]!=0 && v[DEPTH]>0) || v[BLOOM]+v[VIGNETTE]+v[SHADE]>0;
        }
        static Effects read(SharedPreferences p){
            int[] a=preset(0).v.clone();
            for(int i=0;i<a.length;i++)a[i]=p.getInt("studio_fx_"+KEYS[i],a[i]);
            return new Effects(a);
        }
        void write(SharedPreferences.Editor e){
            for(int i=0;i<v.length;i++)e.putInt("studio_fx_"+KEYS[i],v[i]);
        }
        private static int noise(int x,int y,int seed){
            int a=x*374761393+y*668265263+seed*1274126177;
            a=(a^(a>>>13))*1274126177; return (a^(a>>>16))&255;
        }
        private static int u(int x){return Math.min(255,Math.max(0,x));}
        private static int rgb(int r,int g,int b){return (u(r)<<16)|(u(g)<<8)|u(b);}
        private static int mix(int a,int b,int pct){
            if(pct<=0)return a&0xffffff;
            if(pct>=100)return b&0xffffff;
            int q=100-pct;
            return rgb((((a>>16)&255)*q+((b>>16)&255)*pct)/100,
                       (((a>>8)&255)*q+((b>>8)&255)*pct)/100,((a&255)*q+(b&255)*pct)/100);
        }
        private static int reflect(int x,int n){
            if(n<2)return 0;
            int period=2*(n-1),f=x%period;if(f<0)f+=period;
            return f<n?f:period-f;
        }
        private static int[] ramp(int[] palette,boolean duo){
            int[] out=new int[256];
            for(int i=0;i<256;i++){
                int pos=i*(palette.length-1),k=Math.min(palette.length-2,pos/255);
                out[i]=duo?mix(palette[0],palette[palette.length-1],i*100/255):
                        mix(palette[k],palette[k+1],(pos-255*k)*100/255);
            }
            return out;
        }
        private static final int[] BAYER={0,8,2,10,12,4,14,6,3,11,1,9,15,7,13,5};
        /** Coordinates in image space, centered before rotation. */
        private static final class Layer {
            final int[] v,strip,dye;
            final float ox,oy;
            final int repeat;
            final float cx,cy,ax,ay,px,py;
            final boolean enabled;
            Layer(int[] v,int w,int h){
                this.v=v;cx=w*.5f;cy=h*.5f;
                ox=cx*(v[CENTER_X]-50)/50f;oy=cy*(v[CENTER_Y]-50)/50f;
                dye=v[DYE]==3 && v[PATTERN]>0?ramp(HomeHeaderSurface.paletteColors(v[PIGMENT]),false):null;
                enabled=(v[WASH]>0 && v[ALPHA]>0)||(v[PATTERN]>0 && v[WEIGHT]>0);
                strip=v[WASH]==0?null:ramp(HomeHeaderSurface.paletteColors(v[INK]),false);
                repeat=Math.max(1,v[REPEAT]);
                double a=Math.toRadians(v[ROTATE]),p=Math.toRadians(v[TILT]);
                float dx=(float)Math.cos(a),dy=(float)Math.sin(a);
                float span=Math.abs(dx)*w+Math.abs(dy)*h;
                ax=dx/span;ay=dy/span;
                float cell=Math.max(4f,Math.min(w,h)*(.009f+.0011f*v[SCALE]));
                px=(float)Math.cos(p)/cell;py=(float)Math.sin(p)/cell;
            }
            static int channel(int a,int b,int op){
                switch(op){
                    case 1:return 255-(255-a)*(255-b)/255;
                    case 2:return a*b/255;
                    case 3:return a<128?2*a*b/255:255-2*(255-a)*(255-b)/255;
                    case 4:return Math.abs(a-b);
                    default:return b;
                }
            }
            static float frac(float x){return x-(float)Math.floor(x);}
            static float triangle(float x){return Math.abs(2*frac(x*.5f)-1);}
            static int mark(int style,float x,float y){
                float a=frac(x),b=frac(y),u=Math.abs(a-.5f),t=Math.abs(b-.5f);
                int parity=((int)Math.floor(x)+(int)Math.floor(y))&1;
                switch(style){
                    case 1:return a<.15f?1:0;
                    case 2:return a<.065f||b<.065f?1:0;
                    case 3:return parity==0?1:-1;
                    case 4:return u*u+t*t<.052f?1:0;
                    case 5:return u+t<.42f && Math.abs(u-t)<.07f?1:0;
                    case 6:return frac(y+u)<.24f?1:0;
                    case 7:return Math.abs(u+t-.5f)<.045f?1:0;
                    case 8:return frac(y+(((int)Math.floor(x)&1)==0?a:1-a))<.38f?1:-1;
                    case 9:return a<.12f?1:a>.79f?-1:0;
                    case 10:return Math.min(u,t)<.045f && u+t<.38f || u+t<.17f?1:0;
                    case 11:return noise((int)Math.floor(x*9),0,77)>146?-1:0;
                    default:return u<.11f||t<.11f?-1:a<.045f||b<.045f?1:0;
                }
            }
            int sample(int x,int y,int c){
                float dx=x+.5f-cx,dy=y+.5f-cy;
                if(strip!=null && v[ALPHA]>0){
                    float pos=.5f+dx*ax+dy*ay;
                    switch(v[WASH]){
                        case 2:pos=Math.abs(2*pos-1);break;
                        case 3:case 7:
                            pos=(float)Math.sqrt(.5f*((dx-ox)*(dx-ox)/(cx*cx)+(dy-oy)*(dy-oy)/(cy*cy)));
                            if(v[WASH]==7)pos=triangle(pos*repeat);break;
                        case 4:pos=.5f*(Math.abs((dx-ox)/cx)+Math.abs((dy-oy)/cy));break;
                        case 5:pos=(float)Math.floor(pos*(repeat+1))/repeat;break;
                        case 6:pos=triangle(pos*repeat);break;
                    }
                    if(v[FLIP]!=0)pos=1-pos;
                    int q=strip[u(Math.round(pos*255))],op=v[BLEND];
                    int color=rgb(channel(c>>16,q>>16,op),channel((c>>8)&255,(q>>8)&255,op),channel(c&255,q&255,op));
                    c=mix(c,color,v[ALPHA]);
                }
                if(v[PATTERN]!=0 && v[WEIGHT]>0){
                    int k=mark(v[PATTERN],dx*px+dy*py,dy*px-dx*py);
                    if(k!=0){
                        int ink=k>0?0xffffff:0;
                        if((v[PATTERN]==3||v[PATTERN]==8) && v[DYE]!=0 && k<0)return c;
                        if(v[DYE]==1)ink=0xffffff;
                        if(v[DYE]==2)ink=0;
                        if(dye!=null){
                            int pos=u(Math.round(127.5f*(1+dx/cx)));
                            ink=dye[k>0?pos:255-pos];
                        }
                        c=mix(c,ink,v[WEIGHT]);
                    }
                }
                return c;
            }
        }
        // Transform a bounded working copy, never the source bitmap. No per-pixel allocations.
        void process(int[] pixels,int w,int h,int[] palette,int[] glow){
            if(!active())return;
            int warp=v[WARP],tone=v[TONE],texture=v[TEXTURE],seed=v[SEED];
            int[] src=warp==0?pixels:pixels.clone();
            int[] map=ramp(palette,tone==1);
            float unit=Math.min(w,h)/640f;
            int cell=Math.max(2,Math.round(unit*(2+v[SIZE]*.36f)));
            int step=Math.max(2,Math.round(unit*(2+v[PERIOD]*.16f)));
            int split=Math.max(1,Math.round(unit*(1+v[SIZE]*.22f)));
            int tile=Math.max(2,Math.round(unit*(52+v[SIZE]*3.8f)));
            Layer layer=new Layer(v,w,h);
            int[] wave=new int[w];
            if(warp==4)for(int x=0;x<w;x++)wave[x]=Math.round((float)Math.sin(x*1.6/cell)*unit*v[AMOUNT]*.23f);
            for(int y=0;y<h;y++){
                if((y&31)==0 && Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
                int row=y*w,burst=noise(1,y/cell,seed);
                int shift=warp==2?Math.round(unit*v[AMOUNT]*((burst>215?(burst-235)*.036f:0)+(noise(2,y,seed)-128)*.0006f)):
                          warp==4?Math.round((float)Math.sin(y*.8/cell)*unit*v[AMOUNT]*.35f):0;
                float fy=(y+.5f)/h,dy=fy*2-1;
                float shade=1-v[SHADE]*.01f*Math.max(0,1-fy*3.2f);
                for(int x=0;x<w;x++){
                    int i=row+x,p=src[i],a=p&0xff000000;
                    if(warp!=0 && v[AMOUNT]>0){
                        int q=p;
                        switch(warp){
                            case 1:case 2:
                                int xx=x+shift,off=warp==1?split:Math.max(1,split/2);
                                q=(src[row+reflect(xx+off,w)]&0xff0000)|(src[row+reflect(xx,w)]&0xff00)|(src[row+reflect(xx-off,w)]&255);break;
                            case 3:q=src[Math.min(h-1,y/cell*cell+cell/2)*w+Math.min(w-1,x/cell*cell+cell/2)];break;
                            case 4:q=src[reflect(y+wave[x],h)*w+reflect(x+shift,w)];break;
                            case 5:q=src[row+(v[SIZE]<50?Math.min(x,w-1-x):Math.max(x,w-1-x))];break;
                            case 6:
                                int tx=reflect(x-w/2,tile),ty=reflect(y-h/2,tile);
                                q=src[reflect(h/2+Math.min(tx,ty)-tile/3,h)*w+reflect(w/2+Math.max(tx,ty)-tile/2,w)];break;
                        }
                        p=mix(p,q,v[AMOUNT]);
                    }
                    int r=(p>>16)&255,g=(p>>8)&255,b=p&255,l=(54*r+183*g+19*b)>>8;
                    if(tone!=0){
                        int q;
                        switch(tone){
                            case 1:case 2:q=map[v[INVERT_MAP]==0?l:255-l];break;
                            case 3:q=rgb(255-Math.abs(2*r-255),255-Math.abs(2*g-255),255-Math.abs(2*b-255));break;
                            case 4:q=rgb((r+25)/51*51,(g+25)/51*51,(b+25)/51*51);break;
                            case 5:q=~p;break;
                            default:q=rgb(r*121/100-12,g*108/100-4,b*76/100+33);
                        }
                        p=mix(p,q,v[MIX]);r=p>>16;g=(p>>8)&255;b=p&255;
                    }
                    if(glow!=null){
                        int z=glow[i],f=v[BLOOM];
                        r+=(255-r)*Math.max(0,((z>>16)&255)-75)*f/18000;
                        g+=(255-g)*Math.max(0,((z>>8)&255)-75)*f/18000;
                        b+=(255-b)*Math.max(0,(z&255)-75)*f/18000;
                    }
                    if(layer.enabled){
                        int result=layer.sample(x,y,rgb(r,g,b));
                        r=(result>>16)&255;g=(result>>8)&255;b=result&255;
                    }
                    if(texture!=0 && v[DEPTH]>0){
                        int m=v[DEPTH],delta=0;
                        switch(texture){
                            case 1:delta=(noise(x/Math.max(1,step/4),y/Math.max(1,step/4),seed)-128)*m/170;break;
                            case 2:if(y%step<Math.max(1,step/3)){r=r*(100-m)/100;g=g*(100-m)/100;b=b*(100-m)/100;}break;
                            case 3:
                                float dx=(x%step+.5f)/step-.5f,py=(y%step+.5f)/step-.5f;
                                int ink=(dx*dx+py*py)*810<(r*54+g*183+b*19)/256?246:14;
                                r=(r*(100-m)+ink*m)/100;g=(g*(100-m)+ink*m)/100;b=(b*(100-m)+ink*m)/100;break;
                            case 4:
                                int dot=Math.max(1,step/3),threshold=BAYER[(y/dot%4)*4+(x/dot%4)]*16+8;
                                int mono=(r*54+g*183+b*19)/256>threshold?255:0;
                                r=(r*(100-m)+mono*m)/100;g=(g*(100-m)+mono*m)/100;b=(b*(100-m)+mono*m)/100;break;
                            case 5:
                                int dust=Math.max(1,step/4);
                                if(noise(x/dust,y/dust,seed)>253)delta=m*2;
                                else if(noise(x,0,seed)==255 && noise(x,y/step,seed)>70)delta=m;
                                else delta=(noise(x,y,seed)-128)*m/440;break;
                            case 7:
                                int grain=noise(x,y,seed)-128;
                                int fiber=noise(x/step,y/Math.max(1,step/4),seed)-128;
                                delta=(grain+fiber)*m/390;
                                b-=m/6;break;
                            case 8:
                                int line=noise(0,y/Math.max(1,step/3),seed);
                                delta=(line-128)*m/470;
                                if(line>202 && noise(x/(step*5),y,seed)>209)delta=m;
                                break;
                            case 9:
                                int thread=Math.max(1,step/4);
                                int weave=(x/step+y/step)%2;
                                delta=(((weave==0?x:y)/thread)%2==0?1:-1)*m/3;
                                break;
                            case 10:
                                int grit=noise(x/Math.max(1,step/4),y/Math.max(1,step/4),seed);
                                int toner=(r*54+g*183+b*19)/256+grit/3>167?248:19;
                                delta=(toner-(r*54+g*183+b*19)/256)*m/100;break;
                            case 6:
                                int stripe=x/Math.max(1,step/3)%3;
                                if(stripe!=0)r=r*(150-m)/150;
                                if(stripe!=1)g=g*(150-m)/150;
                                if(stripe!=2)b=b*(150-m)/150;break;
                        }
                        r+=delta;g+=delta;b+=delta;
                    }
                    float dx=(x+.5f)*2/w-1;
                    float fade=shade*(1-Math.min(1,Math.max(0,(dx*dx+dy*dy-.18f)*.65f))*v[VIGNETTE]*.01f);
                    int color=rgb(Math.round(r*fade),Math.round(g*fade),Math.round(b*fade));
                    pixels[i]=a|mix(src[i],color,v[MASTER]);
                }
            }
        }
    }

    public static Effects effects(Context c){return Effects.read(preferences(c));}

    /** Apply effects before the crop, in a worker shared by neither the UI nor the original image. */
    public static Bitmap processImage(Bitmap source,Adjustments options,Effects fx){
        Bitmap input=options.blur?previewBlur(source,options.strength):source;
        if(!fx.active())return input;
        int w=input.getWidth(),h=input.getHeight();
        float scale=Math.min(1f,Math.min(1920f/Math.max(w,h),(float)Math.sqrt(1450000d/((double)w*h))));
        w=Math.max(1,Math.round(w*scale));h=Math.max(1,Math.round(h*scale));
        Bitmap small=Bitmap.createScaledBitmap(input,w,h,true);
        int[] data=new int[w*h],light=null;
        small.getPixels(data,0,w,0,0,w,h);
        if(fx.get(Effects.BLOOM)>0){
            Bitmap soft=previewBlur(small,9);
            Bitmap large=Bitmap.createScaledBitmap(soft,w,h,true);
            light=new int[w*h];large.getPixels(light,0,w,0,0,w,h);
            if(large!=soft)large.recycle();
            soft.recycle();
        }
        if(small!=input)small.recycle();
        if(input!=source)input.recycle();
        fx.process(data,w,h,HomeHeaderSurface.paletteColors(fx.get(Effects.PALETTE)),light);
        return Bitmap.createBitmap(data,w,h,Bitmap.Config.ARGB_8888);
    }

    private static final java.util.concurrent.ExecutorService renderer=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static java.lang.ref.WeakReference<Bitmap> renderedSource=new java.lang.ref.WeakReference<>(null);
    private static java.util.concurrent.Future<?> pendingRender;
    private static void renderInstalled(Bitmap source,Adjustments options,Effects fx,CenterCrop window,CenterCrop content){
        if(pendingRender!=null)pendingRender.cancel(true);
        java.lang.ref.WeakReference<CenterCrop> win=new java.lang.ref.WeakReference<>(window);
        java.lang.ref.WeakReference<CenterCrop> layer=new java.lang.ref.WeakReference<>(content);
        android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
        pendingRender=renderer.submit(()->{
            try {
                Bitmap result=processImage(source,options,fx);
                if(Thread.currentThread().isInterrupted())return;
                main.post(()->{
                    if(cached!=source)return;
                    cached=result;renderedSource=new java.lang.ref.WeakReference<>(result);
                    CenterCrop a=win.get(),b=layer.get();
                    if(a!=null)a.replaceBitmap(result);
                    if(b!=null)b.replaceBitmap(result);
                });
            } catch(RuntimeException | OutOfMemoryError ignored){ /* Keep the unfiltered fallback. */ }
        });
    }

    /** Unsaved editor values; only saveAdjustments persists them. */
    public static final class Adjustments {
        public final boolean blur, singleLayer;
        public final int strength, dim, opacity, zoom, x, y;
        public Adjustments(boolean blur, int strength, int dim, int opacity, int zoom, int x, int y, boolean singleLayer) {
            this.blur = blur;
            this.strength = Math.max(0, Math.min(24, strength));
            this.dim = percent(dim);
            this.opacity = percent(opacity);
            this.zoom = Math.max(100, Math.min(200, zoom));
            this.x = percent(x);
            this.y = percent(y);
            this.singleLayer = singleLayer;
        }
    }

    public static Adjustments adjustments(Context context) {
        SharedPreferences p = preferences(context);
        return new Adjustments(blurEnabled(context), blurStrength(context), dimPercent(context), surfacePercent(context),
                p.getInt(ZOOM, 100), p.getInt(X, 50), p.getInt(Y, 50), p.getBoolean(SINGLE, true));
    }

    public static void saveAdjustments(Context context, Adjustments value) {
        saveAdjustments(context,value,effects(context));
    }
    public static void saveAdjustments(Context context,Adjustments value,Effects fx) {
        saveAdjustments(context,value,fx,null);
    }
    private static final String SAVED_FX="studio_saved_fx_v1";
    public static java.util.Map<String,Effects> savedEffects(Context c){
        java.util.Map<String,Effects> result=new java.util.TreeMap<>();
        for(String entry:preferences(c).getStringSet(SAVED_FX,java.util.Collections.emptySet())){
            int split=entry.indexOf('\n');
            if(split<=0)continue;
            try{result.put(entry.substring(0,split),Effects.decode(entry.substring(split+1)));}
            catch(IllegalArgumentException ignored){ /* Skip malformed records individually. */ }
        }
        return result;
    }
    public static void saveAdjustments(Context context,Adjustments value,Effects fx,java.util.Map<String,Effects> saved){
        SharedPreferences.Editor editor=preferences(context).edit();
        if(saved!=null){
            java.util.Set<String> entries=new java.util.HashSet<>();
            for(java.util.Map.Entry<String,Effects> item:saved.entrySet())
                entries.add(item.getKey()+"\n"+item.getValue().encode());
            editor.putStringSet(SAVED_FX,entries);
        }
        fx.write(editor);
        editor.putBoolean(BLUR, value.blur).putInt(STRENGTH, value.strength)
                .putInt(DIM, value.dim).putInt(SURFACE, value.opacity).putInt(ZOOM, value.zoom)
                .putInt(X, value.x).putInt(Y, value.y).putBoolean(SINGLE, value.singleLayer).apply();
        cached = null;
    }

    /** A separate bitmap, decoded without changing the active theme or cache. Call off the UI thread. */
    public static Bitmap previewSource(Context context) {
        return decodeSource(activeFile(context), context);
    }

    /** Uses precisely the same blur algorithm and working size as the installed background. */
    public static Bitmap previewBlur(Bitmap source, int strength) {
        float scale = Math.min(1f, (float) BLUR_SIZE / Math.max(source.getWidth(), source.getHeight()));
        Bitmap small = scale == 1f ? source : Bitmap.createScaledBitmap(source,
                Math.max(1, Math.round(source.getWidth() * scale)), Math.max(1, Math.round(source.getHeight() * scale)), true);
        try {
            return blur(small, strength == 0 ? Math.max(2, small.getHeight() / 80) : Math.max(1, Math.min(24, strength)));
        } finally {
            if (small != source) small.recycle();
        }
    }

    /** Same drawing geometry and dimming as Spotify's installed background. */
    public static Drawable previewDrawable(Bitmap bitmap, Adjustments value) {
        return new CenterCrop(bitmap, value);
    }

    /** Decodes just the image's size, refusing bytes Android can't read as an image. */
    public static BitmapFactory.Options bounds(byte[] image) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(image, 0, image.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IOException("Not an image Android can read");
        return bounds;
    }

    /**
     * The image at about screen size, for {@link ThemeRuntime#select}: no side longer than the display's
     * longer side, its shape kept and nothing cropped, so a window of any shape can center-crop it. An
     * image that already fits comes back as it is. It decodes the image, so call it off the main thread;
     * bytes Android can't read throw, and so does an image too large to decode, with OutOfMemoryError.
     */
    public static byte[] fit(Context context, byte[] image) throws IOException {
        DisplayMetrics display = context.getResources().getDisplayMetrics();
        int bound = Math.max(display.widthPixels, display.heightPixels);
        BitmapFactory.Options size = bounds(image);
        if (Math.max(size.outWidth, size.outHeight) <= bound) return image;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(size.outWidth, size.outHeight, bound);
        Bitmap decoded = BitmapFactory.decodeByteArray(image, 0, image.length, options);
        if (decoded == null) throw new IOException("Not an image Android can read");
        float scale = Math.min(1f, (float) bound / Math.max(decoded.getWidth(), decoded.getHeight()));
        Bitmap fitted = scale == 1f ? decoded : Bitmap.createScaledBitmap(decoded,
                Math.max(1, Math.round(decoded.getWidth() * scale)), Math.max(1, Math.round(decoded.getHeight() * scale)), true);
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        fitted.compress(Bitmap.CompressFormat.JPEG, 90, encoded);
        if (fitted != decoded) fitted.recycle();
        decoded.recycle();
        return encoded.toByteArray();
    }

    /**
     * Writes an image beside the saved one, refusing bytes Android can't read as one, for
     * {@link #replace} to put in place once the theme it comes with has loaded.
     */
    static File stage(Context context, byte[] image) throws IOException {
        bounds(image);
        File staged = new File(context.getFilesDir(), FILE + ".tmp");
        try (FileOutputStream output = new FileOutputStream(staged)) {
            output.write(image);
        }
        return staged;
    }

    /** Puts a staged image in place of the saved one, or deletes the saved one when there's none. */
    static void replace(Context context, File staged) throws IOException {
        File file = new File(context.getFilesDir(), FILE);
        if (staged == null) {
            file.delete();
        } else if (!staged.renameTo(file)) {
            throw new IOException("Could not replace " + file);
        }
        cached = null;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    /**
     * Reads the saved image once per process: {@link #fit} saved it at about screen size, and the decode
     * is bounded anyway. Uncropped, so the drawing fits any window. When blur is on, it's blurred on a
     * small copy, which costs little time or memory.
     */
    private static Bitmap decode(File file, Activity activity) {
        Bitmap image = decodeSource(file, activity);
        if (image == null || !blurEnabled(activity)) return image;
        try {
            return previewBlur(image, blurStrength(activity));
        } finally {
            image.recycle();
        }
    }

    private static Bitmap decodeSource(File file, Context context) {
        BitmapFactory.Options size = new BitmapFactory.Options();
        size.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), size);
        if (size.outWidth <= 0 || size.outHeight <= 0) return null;
        DisplayMetrics display = context.getResources().getDisplayMetrics();
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(size.outWidth, size.outHeight, Math.max(display.widthPixels, display.heightPixels));
        return BitmapFactory.decodeFile(file.getPath(), options);
    }

    /** Three box blurs in a row approximate a Gaussian blur. */
    static Bitmap blur(Bitmap source, int radius) {
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = new int[width * height];
        source.getPixels(pixels, 0, width, 0, 0, width, height);
        int[] scratch = new int[pixels.length];
        for (int pass = 0; pass < 3; pass++) {
            boxBlur(pixels, scratch, width, height, radius, true);
            boxBlur(scratch, pixels, width, height, radius, false);
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    /** One opaque box blur along every row (horizontal) or column, clamping at the edges. */
    private static void boxBlur(int[] in, int[] out, int width, int height, int radius, boolean horizontal) {
        int lines = horizontal ? height : width;
        int length = horizontal ? width : height;
        int step = horizontal ? 1 : width;
        int window = radius * 2 + 1;
        for (int line = 0; line < lines; line++) {
            int start = horizontal ? line * width : line;
            int red = 0;
            int green = 0;
            int blue = 0;
            for (int i = -radius; i <= radius; i++) {
                int pixel = in[start + clamp(i, length) * step];
                red += (pixel >> 16) & 0xFF;
                green += (pixel >> 8) & 0xFF;
                blue += pixel & 0xFF;
            }
            for (int i = 0; i < length; i++) {
                out[start + i * step] = 0xFF000000 | ((red / window) << 16) | ((green / window) << 8) | (blue / window);
                int add = in[start + clamp(i + radius + 1, length) * step];
                int remove = in[start + clamp(i - radius, length) * step];
                red += ((add >> 16) & 0xFF) - ((remove >> 16) & 0xFF);
                green += ((add >> 8) & 0xFF) - ((remove >> 8) & 0xFF);
                blue += (add & 0xFF) - (remove & 0xFF);
            }
        }
    }

    private static int clamp(int index, int length) {
        return index < 0 ? 0 : index >= length ? length - 1 : index;
    }

    /**
     * The largest power of two that keeps the decoded image's longer side at or above {@code bound},
     * raised until the decode takes at most {@link #MAX_DECODED_BYTES}.
     */
    static int sampleSize(int width, int height, int bound) {
        int sampleSize = 1;
        while (Math.max(width, height) / (sampleSize * 2) >= Math.max(1, bound)) sampleSize *= 2;
        while ((long) (width / sampleSize) * (height / sampleSize) * 4 > MAX_DECODED_BYTES) sampleSize *= 2;
        return sampleSize;
    }

    /** Draws the bitmap scaled to fill the bounds, center-cropping instead of stretching it, then dims it. */
    private static final class CenterCrop extends Drawable {
        private Bitmap bitmap;
        void replaceBitmap(Bitmap image){
            bitmap=image;
            onBoundsChange(getBounds());
            invalidateSelf();
        }
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Matrix matrix = new Matrix();

        private final int scrim;
        private final Adjustments options;

        CenterCrop(Bitmap bitmap, Adjustments options) {
            this.bitmap = bitmap;
            this.options = options;
            this.scrim = Math.round(255 * options.dim / 100f) << 24;
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            float scale = Math.max((float) bounds.width() / bitmap.getWidth(), (float) bounds.height() / bitmap.getHeight());
            scale *= options.zoom / 100f;
            matrix.setScale(scale, scale);
            matrix.postTranslate(bounds.left + (bounds.width() - bitmap.getWidth() * scale) * options.x / 100f,
                    bounds.top + (bounds.height() - bitmap.getHeight() * scale) * options.y / 100f);
        }

        @Override
        public void draw(Canvas canvas) {
            canvas.save();
            canvas.clipRect(getBounds());
            canvas.drawColor(0xFF000000);
            canvas.drawBitmap(bitmap, matrix, paint);
            canvas.drawColor(scrim);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
}
