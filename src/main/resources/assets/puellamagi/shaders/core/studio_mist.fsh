#version 150
uniform vec4 Flow;
#moj_import <puellamagi:studio_density.glsl>
uniform vec3 Tint;
in vec2 uv;
in vec4 dust;
in vec2 field;
out vec4 fragColor;

float hash(vec2 p) {
    vec3 v=fract(p.xyx*vec3(.1031,.1030,.0973));
    v+=dot(v,v.yxz+33.33);
    return fract((v.x+v.y)*v.z);
}
float noise(vec2 p) {
    vec2 f=fract(p); f=f*f*(3.-2.*f);
    vec2 i=floor(p);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);
}
void main() {
    vec2 corner = dust.xy * 2. - 1.;
    float r2 = dot(corner, corner);
    if (r2 > 1.) discard;

    float share = uv.x;
    float d = mistDensity(uv.y);
    if (Flow.z > .5) {
        // 由薄到厚连续收窄半影，最浓时仍保留柔边。
        float detail = noise(field*3.7 + vec2(Flow.x*.22,-Flow.x*.17));
        float strand = exp(-abs(detail-.52)*27.);
        float profile = pow(1.-r2, mix(3.6,1.9,d));
        float depth = share * profile * (.075+1.68*d*d*d);
        float alpha = 1.-exp(-depth);
        vec3 heart = mistCore(Tint,d) * (.91+.15*detail+.10*strand);
        // 只在定形操作期间显示约束，松开后恢复实际的魔力底色。
        float held = dust.w * Flow.w;
        heart = mix(heart,vec3(1.14,.74,.29),held);
        alpha = mix(alpha,1.-exp(-depth-share*profile),held);
        fragColor = vec4(heart*alpha,alpha);
        return;
    }
    float t = Flow.x * .42;
    vec2 p = field;
    vec2 wind = vec2(noise(p*.76+vec2(t,-.24*t)),noise(p*.83+vec2(-.4*t,t)));
    p += 1.02*wind-.51;
    float n = noise(p+vec2(.12*t,-.39*t));
    float w = noise(p*2.18+n*1.75+vec2(t*.42,0.));
    float a = noise(p*5.1+w*1.42-.24*t);
    float f = n*.48+w*.34+a*.18;
    float filament = exp(-abs(.54-f)*61.)*.4+exp(-abs(.64-f)*33.)*.24;
    float fog = smoothstep(.19,.76,f);
    float g = exp(-r2*3.25)*(1.-smoothstep(.35,1.,r2));
    float depth = share*g*(.085+.225*d)*(.26+fog+.26*filament);
    float veil = 1.-exp(-depth);
    vec3 vapor = mix(vec3(.20,.13,.92),Tint,fog);
    vec3 glow = (vapor + Tint*(.16+1.2*filament))*veil;

    vec2 z = abs(corner);
    float glint = pow(.5+.5*sin(t*3.4+dust.z*73.),9.);
    float star = exp(-r2*1450.)+.34*exp(-z.x*z.y*1800.-r2*71.);
    glow += vec3(.8,.97,1.)*star*glint*.68*(1.-exp(-share*5.));
    fragColor = vec4(glow*(1.+.13*dust.w),veil);
}
