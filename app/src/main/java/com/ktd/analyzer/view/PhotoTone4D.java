package com.ktd.analyzer.view;

/** Automatic display-only photographic tone mapping. Not material identification. */
final class PhotoTone4D {
    private PhotoTone4D() {}
    private static float clamp(float x){return Math.max(0f,Math.min(1f,x));}
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    static float[] color(float signed,float r,float g,float b){
        if(!Float.isFinite(signed))signed=0f;
        float a=clamp(Math.abs(signed));
        float t=a*a*(3f-2f*a);
        // Warm neutral earth -> cool negative or warm positive relief tone.
        // The selected analysis palette remains a significant part of the color.
        float nr=mix(.47f,signed<0?.28f:.76f,t);
        float ng=mix(.35f,signed<0?.40f:.37f,t);
        float nb=mix(.24f,signed<0?.54f:.22f,t);
        float weight=.38f+.12f*t;
        return new float[]{clamp(mix(r,nr,weight)),clamp(mix(g,ng,weight)),clamp(mix(b,nb,weight))};
    }
}
