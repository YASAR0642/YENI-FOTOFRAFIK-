package com.ktd.analyzer.view;

import android.opengl.GLES20;
import android.util.Log;

/** Shared automatic PBR-inspired display shader. Texture is procedural, never measured geology. */
final class PhotoMaterialGL {
    private PhotoMaterialGL() {}
    static final String VS =
        "attribute vec3 aPos;attribute vec3 aNorm;attribute vec4 aColor;attribute float aSignal;"+
        "uniform mat4 uMVP;uniform mediump mat4 uModel;varying mediump vec3 vN;varying mediump vec4 vColor;varying mediump vec3 vP;varying mediump vec3 vWorld;varying mediump float vSignal;"+
        "void main(){vN=aNorm;vColor=aColor;vP=aPos;vWorld=(uModel*vec4(aPos,1.0)).xyz;vSignal=aSignal;gl_Position=uMVP*vec4(aPos,1.0);}";
    static final String FS =
        "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n"+
        "varying mediump vec3 vN;varying mediump vec4 vColor;varying mediump vec3 vP;varying mediump vec3 vWorld;varying mediump float vSignal;uniform float uPhoto;uniform mediump mat4 uModel;uniform sampler2D uTexture;"+
        // Analytic, object-space multi-scale relief: no texture swimming or invented shape.
        "vec4 wave(vec3 p,vec3 k,float w,float phase){float t=dot(p,k)+phase;return vec4(w*cos(t)*k,w*sin(t));}"+
        "vec4 relief(vec3 p){return wave(p,vec3(13.0,8.0,7.0),0.22,0.2)+wave(p,vec3(-21.0,14.0,9.0),0.16,2.3)+wave(p,vec3(29.0,17.0,-19.0),0.11,4.1)+wave(p,vec3(43.0,-35.0,23.0),0.08,1.1)+wave(p,vec3(-67.0,49.0,37.0),0.045,3.4);}"+
        "vec3 linearize(vec3 c){return pow(clamp(c,0.0,1.0),vec3(2.2));}"+
        "vec3 film(vec3 c){return clamp((c*(2.51*c+0.03))/(c*(2.43*c+0.59)+0.14),0.0,1.0);}"+
        "void main(){if(uPhoto<0.5){gl_FragColor=vColor;return;}"+
        "float a=clamp(abs(vSignal),0.0,1.0);float transition=smoothstep(0.08,0.85,a);"+
        "vec3 normal=normalize(vN);vec4 tex=relief(vP);vec3 weights=pow(abs(normal),vec3(4.0));weights/=max(0.001,weights.x+weights.y+weights.z);vec3 tx=texture2D(uTexture,vP.yz*1.55).rgb;vec3 ty=texture2D(uTexture,vP.xz*1.55).rgb;vec3 tz=texture2D(uTexture,vP.xy*1.55).rgb;float height=dot(vec3(tx.r,ty.r,tz.r),weights)-0.5;vec3 g=weights.x*vec3(0.0,tx.g-0.5,tx.b-0.5)+weights.y*vec3(ty.g-0.5,0.0,ty.b-0.5)+weights.z*vec3(tz.g-0.5,tz.b-0.5,0.0);tex.xyz+=g*17.0;tex.w+=height*1.45;"+
        "vec3 tangent=tex.xyz-normal*dot(tex.xyz,normal);"+
        "float rough=mix(0.88,0.53,transition);float bump=mix(0.018,0.038,transition);"+
        "if(uPhoto>1.5){rough=0.91;bump=0.06;}"+
        "vec3 n=normalize(mat3(uModel)*normalize(normal-tangent*bump));if(!gl_FrontFacing)n=-n;"+
        "vec3 l=normalize(vec3(-0.45,0.65,0.85));vec3 fill=normalize(vec3(0.8,-0.32,0.55));vec3 v=normalize(vec3(0.0,0.0,7.0)-vWorld);vec3 h=normalize(l+v);"+
        "float nl=max(dot(n,l),0.0);float nv=max(dot(n,v),0.05);float nh=max(dot(n,h),0.0);float vh=max(dot(v,h),0.0);"+
        "float r2=rough*rough;float r4=r2*r2;float den=nh*nh*(r4-1.0)+1.0;float d=r4/max(0.001,3.14159*den*den);"+
        "float k=(rough+1.0)*(rough+1.0)/8.0;float vis=(nv/(nv*(1.0-k)+k))*(nl/(nl*(1.0-k)+k));"+
        "float fres=0.04+0.96*pow(1.0-vh,5.0);float spec=d*vis*fres/max(0.1,4.0*nv*nl);"+
        "vec3 base=linearize(vColor.rgb);float grain=clamp(1.0+tex.w*0.9,0.56,1.45);"+
        "if(uPhoto>1.5){float stratum=0.5+0.5*sin(vP.z*14.0+tex.w*2.6);base=mix(base,linearize(vec3(0.48,0.34,0.22)),stratum*0.45);grain*=mix(0.82,1.15,stratum);}"+
        "float cavity=clamp(0.94+tex.w*0.44,0.68,1.08);float hemi=0.36+0.15*(n.y*0.5+0.5);"+
        "vec3 lit=base*grain*cavity*(hemi+1.08*nl+0.30*max(dot(n,fill),0.0))+vec3(spec*nl*0.45);"+
        "float rim=pow(1.0-nv,3.0);lit+=base*rim*0.19;"+
        "vec3 rgb=pow(film(lit*1.3),vec3(1.0/2.2));"+
        "if(uPhoto<1.5){float band=abs(fract(a*7.0+0.5)-0.5);float line=(1.0-smoothstep(0.018,0.105,band))*smoothstep(0.12,0.28,a);rgb=mix(rgb,rgb*0.68,line*0.48);}"+
        "gl_FragColor=vec4(clamp(rgb,0.0,1.0),vColor.a);}";
    // Minimal fallback for older devices; maintains the original palette and lighting.
    private static final String FALLBACK = "precision mediump float;varying mediump vec3 vN;varying mediump vec4 vColor;uniform mediump mat4 uModel;uniform float uPhoto;void main(){vec3 n=normalize(mat3(uModel)*vN);if(!gl_FrontFacing)n=-n;float l=0.55+0.55*max(dot(n,normalize(vec3(-0.4,0.6,0.8))),0.0);gl_FragColor=vec4(vColor.rgb*(uPhoto<0.5?1.0:l),vColor.a);}";
    // Periodic, deterministic multi-octave noise. R=height, G/B=local slopes.
    // No external image asset and no identifying material claim.
    static byte[] texturePixels(){
        final int n=256;float[] h=new float[n*n];byte[] pixels=new byte[n*n*4];
        for(int y=0;y<n;y++)for(int x=0;x<n;x++){
            float u=x/(float)n,v=y/(float)n;
            float a=noise(u,v,5),b=noise(u,v,13),c=noise(u,v,31),d=noise(u,v,61),e=noise(u,v,113);
            h[y*n+x]=.34f*a+.24f*b+.19f*c+.14f*d+.09f*e;
        }
        for(int y=0;y<n;y++)for(int x=0;x<n;x++){
            int i=y*n+x;float dx=(h[y*n+((x+1)&255)]-h[y*n+((x+255)&255)])*2.2f;
            float dy=(h[((y+1)&255)*n+x]-h[((y+255)&255)*n+x])*2.2f;
            pixels[4*i]=pack(h[i]);pixels[4*i+1]=pack(.5f+dx);pixels[4*i+2]=pack(.5f+dy);pixels[4*i+3]=(byte)255;
        }return pixels;
    }
    private static byte pack(float x){return (byte)Math.round(255f*Math.max(0f,Math.min(1f,x)));}
    private static float hash(int x,int y,int n){int h=(x%n)*73856093^(y%n)*19349663^n*83492791;h^=h>>>13;h*=1274126177;h^=h>>>16;return (h&65535)/65535f;}
    private static float noise(float u,float v,int n){float x=u*n,y=v*n;int ix=(int)x,iy=(int)y;float a=x-ix,b=y-iy;a=a*a*(3-2*a);b=b*b*(3-2*b);float p=hash(ix,iy,n)*(1-a)+hash(ix+1,iy,n)*a,q=hash(ix,iy+1,n)*(1-a)+hash(ix+1,iy+1,n)*a;return p*(1-b)+q*b;}
    static int createTexture(){
        byte[] pix=texturePixels();java.nio.ByteBuffer b=java.nio.ByteBuffer.allocateDirect(pix.length);b.put(pix).position(0);
        int[] id=new int[1];GLES20.glGenTextures(1,id,0);GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,id[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR_MIPMAP_LINEAR);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_REPEAT);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_REPEAT);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,256,256,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,b);GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);return id[0];
    }
    static void bind(int program,int texture){GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,texture);int loc=GLES20.glGetUniformLocation(program,"uTexture");if(loc>=0)GLES20.glUniform1i(loc,0);}
    static int program(){int p=link(VS,FS);if(p==0)p=link(VS,FALLBACK);return p;}
    private static int compile(int type,String src){int s=GLES20.glCreateShader(type);GLES20.glShaderSource(s,src);GLES20.glCompileShader(s);int[] ok=new int[1];GLES20.glGetShaderiv(s,GLES20.GL_COMPILE_STATUS,ok,0);if(ok[0]==0){Log.e("KTDPhotoGL",GLES20.glGetShaderInfoLog(s));GLES20.glDeleteShader(s);return 0;}return s;}
    private static int link(String vs,String fs){int v=compile(GLES20.GL_VERTEX_SHADER,vs),f=compile(GLES20.GL_FRAGMENT_SHADER,fs);if(v==0||f==0){if(v!=0)GLES20.glDeleteShader(v);if(f!=0)GLES20.glDeleteShader(f);return 0;}int p=GLES20.glCreateProgram();GLES20.glAttachShader(p,v);GLES20.glAttachShader(p,f);GLES20.glLinkProgram(p);GLES20.glDeleteShader(v);GLES20.glDeleteShader(f);int[] ok=new int[1];GLES20.glGetProgramiv(p,GLES20.GL_LINK_STATUS,ok,0);if(ok[0]==0){Log.e("KTDPhotoGL",GLES20.glGetProgramInfoLog(p));GLES20.glDeleteProgram(p);return 0;}return p;}
}
