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
// 所有重叠的雾片共用这片流场，细丝可以穿过相邻落点。
vec3 currentLight(vec2 p, float detail, float spark) {
    float t = Flow.x*.18;
    vec2 fold = vec2(detail, noise(p*2.9-vec2(.85*t,t))) - .5;
    vec2 path = p*vec2(2.5,3.7) + fold*.83 + vec2(-t*.57,t);
    float slow = noise(path);
    float fine = noise(mat2(1.6,1.3,-1.3,1.6)*path + slow*1.17 - vec2(t*.8,t*.4));
    float vein = .64*slow + .36*fine;
    float width = max(.021, .62*fwidth(vein));
    float threads = exp(-abs(vein-.54)/width) + .56*exp(-abs(vein-.36)/width);
    float slope = smoothstep(.23,.64,vein);
    vec3 blue = mix(vec3(.035,.66,1.26),vec3(.23,1.32,1.46),slope);
    vec3 shine = vec3(.66,.51,.19) * threads * (.56+.52*fine);
    return blue + shine + spark * vec3(1.,.73,.3)*(.63+.68*detail);
}

void main() {
    vec2 corner = dust.xy * 2. - 1.;
    float r2 = dot(corner, corner);
    if (r2 > 1.) discard;

    float share = uv.x;
    float d = mistDensity(uv.y);
    float focus = mistFocus(d);
    // 密集重叠时分摊到每份的颜色可能低于帧缓冲的量化精度。按光学厚度分层取样。
    float overlap = focus * (1.-smoothstep(.005,.07,share));
    share *= mix(1., .1+5.4*pow(1.-dust.z,5.), overlap);
    if (Flow.z > .5) {
        // 由薄到厚连续收窄半影，最浓时仍保留柔边。
        float detail = noise(field*3.7 + vec2(Flow.x*.22,-Flow.x*.17));
        float strand = exp(-abs(detail-.52)*27.);
        float profile = pow(1.-r2, mix(3.6,1.9,d));
        float depth = share * profile * (.075+1.68*d*d*d+focus*1.05);
        float alpha = 1.-exp(-depth);
        vec3 heart = mistCore(Tint,d) * (.91+.15*detail+.10*strand);
        if (focus > 0.) {
            float ray = exp(-abs(corner.x*corner.y)*94.-r2*4.);
            float spark = .97*exp(-r2*9.) + .32*ray;
            heart = mix(heart,currentLight(field,detail,spark),focus);
        }
        // 只在定形操作期间显示约束，松开后恢复实际的魔力底色。
        float held = dust.w * Flow.w;
        heart = mix(heart,vec3(1.14,.74,.29),held);
        alpha = mix(alpha,1.-exp(-depth-share*profile),held);
        fragColor = vec4(heart*alpha,alpha);
        return;
    }
    float t = Flow.x * .42;
    vec2 p = field;
    // 内收的纹理随局部密度显现，不依赖鼠标按键。
    p += focus * corner * (.42 + .28*sin(7.*sqrt(r2)+t*4.));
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
    float bloom = exp(-r2*1.85) * (1.-smoothstep(.24,1.,r2));
    depth += focus*share*bloom*(.25+1.24*fog+1.50*filament);
    float veil = 1.-exp(-depth);
    vec3 vapor = mix(vec3(.20,.13,.92),Tint,fog);
    vec3 blue = mix(vec3(.065,.41,1.48), vec3(.08,1.14,1.65), exp(-r2*4.2));
    vec3 light = mix(vapor + Tint*(.16+1.2*filament), blue*(1.05+1.44*filament), focus);
    vec3 glow = light*veil;

    vec2 z = abs(corner);
    float glint = pow(.5+.5*sin(t*3.4+dust.z*73.),9.);
    float star = exp(-r2*1450.)+.34*exp(-z.x*z.y*1800.-r2*71.);
    glow += vec3(.8,.97,1.)*star*glint*.68*(1.-exp(-share*5.));
    fragColor = vec4(glow*(1.+.13*dust.w),veil);
}
