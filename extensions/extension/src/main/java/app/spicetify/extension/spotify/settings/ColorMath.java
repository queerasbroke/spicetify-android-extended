package app.spicetify.extension.spotify.settings;

/** RGB/HSL conversion, independent of Android UI. HSL lightness is not opacity. */
final class ColorMath {
    private ColorMath() { }
    static float[] toHsl(int color) {
        float r=((color>>>16)&255)/255f,g=((color>>>8)&255)/255f,b=(color&255)/255f;
        float max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),d=max-min,l=(max+min)/2;
        float h=0,s=0;
        if(d>0){s=d/(1-Math.abs(2*l-1));
            if(max==r)h=((g-b)/d)%6; else if(max==g)h=(b-r)/d+2; else h=(r-g)/d+4;
            h=(h*60+360)%360;
        }
        return new float[]{h,s,l};
    }
    static int fromHsl(float h,float s,float l){
        h=(h%360+360)%360;s=Math.max(0,Math.min(1,s));l=Math.max(0,Math.min(1,l));
        float c=(1-Math.abs(2*l-1))*s,x=c*(1-Math.abs((h/60)%2-1)),m=l-c/2;
        float r=0,g=0,b=0;
        if(h<60){r=c;g=x;}else if(h<120){r=x;g=c;}else if(h<180){g=c;b=x;}
        else if(h<240){g=x;b=c;}else if(h<300){r=x;b=c;}else{r=c;b=x;}
        return 0xff000000 | (channel(r+m)<<16) | (channel(g+m)<<8) | channel(b+m);
    }
    private static int channel(float x){return Math.max(0,Math.min(255,Math.round(x*255)));}
    static void syncHsl(int color,float[] target){
        float[] hsl=toHsl(color);
        if(hsl[1]>0)target[0]=hsl[0]; // retain hue for neutral colors
        target[1]=hsl[1]; target[2]=hsl[2];
    }
}
