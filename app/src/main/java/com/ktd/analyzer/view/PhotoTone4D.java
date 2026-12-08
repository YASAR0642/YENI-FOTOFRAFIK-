package com.ktd.analyzer.view;

/** Palette-preserving photographic base; sign and amplitude stay display-only. */
final class PhotoTone4D {
    private PhotoTone4D() {}
    private static float clamp(float x){return Float.isFinite(x)?Math.max(0f,Math.min(1f,x)):0f;}
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    static float[] color(float signed,float r,float g,float b){
        float a=clamp(Math.abs(signed)),t=a*a*(3f-2f*a);
        // Retain every chosen palette's hue: neutralize only low-amplitude signal slightly.
        float weight=.16f*(1f-t);float lum=.2126f*r+.7152f*g+.0722f*b;
        return new float[]{clamp(mix(r,lum,weight)),clamp(mix(g,lum,weight)),clamp(mix(b,lum,weight))};
    }
}
