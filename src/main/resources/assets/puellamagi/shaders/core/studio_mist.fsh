#version 150
uniform vec4 Flow;
#moj_import <puellamagi:studio_density.glsl>
uniform vec3 Tint;
#moj_import <puellamagi:mana_tint.glsl>
in vec2 uv;
uniform sampler2D Sampler0;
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

// 在场魔力把第四通道用作按光学厚度加权的近度，不修改材料浓度。
// 用邻域亮芯的坡度给连续雾体打侧光，避免给每个离散采样球描边。
vec4 worldMist(vec4 fieldSum, float d, float focus, float proximity) {
    float nearSide=smoothstep(.03,.97,proximity);
    vec2 coord=field*.62;
    float t=Flow.x*.13;
    float fold=noise(coord-vec2(.26*t,t));
    float eddy=noise(coord*2.3+.96*fold+vec2(.58*t,-t));
    float f=.72*fold+.28*eddy;
    float silk=exp(-abs(f-.51)*34.);
    float body=fieldSum.y*(.19+1.45*d*d*d+.82*focus);
    float cloud=fieldSum.x*(.05+.11*d+.28*focus);
    float alpha=1.-exp(-(body+cloud)*(.82+.34*f)*mix(.92,1.18,nearSide));
    float core=1.-exp(-body);
    vec2 offset=vec2(-.66,.75)*2./vec2(textureSize(Sampler0,0));
    float up=texture(Sampler0,uv+offset).y;
    float down=texture(Sampler0,uv-offset).y;
    float slope=(down-up)/(1.+down+up);
    vec3 vapor=mix(vec3(.075,.14,.68),pigment,.12+.27*nearSide);
    vec3 heart=mistCore(pigment,d);
    vec3 light=mix(vapor,heart,smoothstep(.04,.65,core));
    light*=.96+.14*f+.19*silk+.72*slope;
    light+=vec3(.67,.69,.65)*max(0.,slope)*(.81+nearSide);
    light*=mix(.89,1.29,nearSide);
    return vec4(manaTone(light,Tint)*alpha,alpha);
}

// 纹理只求一次，浓度与保形比例使用同一个可见场。
void main() {
    vec4 sampleField=texture(Sampler0,uv);
    float sum=sampleField.x+sampleField.y;
    if(sum<=0.) discard;
    float d=clamp(sampleField.z/sum,0.,1.);
    float focus=mistFocus(d);
    float weight=clamp(sampleField.w/sum,0.,1.);
    if(Flow.z>.5) {
        fragColor=worldMist(sampleField,d,focus,weight);
        return;
    }
    float held=weight;
    float t=Flow.x*.42;
    vec2 p=field;
    vec2 wind=vec2(noise(p*.76+vec2(t,-.24*t)),noise(p*.83+vec2(-.4*t,t)));
    p+=1.02*wind-.51;
    float n=noise(p+vec2(.12*t,-.39*t));
    float w=noise(p*2.18+n*1.75+vec2(t*.42,0.));
    float a=noise(p*5.1+w*1.42-.24*t);
    float f=n*.48+w*.34+a*.18;
    float filament=exp(-abs(.54-f)*61.)*.4+exp(-abs(.64-f)*33.)*.24;
    float fog=smoothstep(.19,.76,f);
    float detail=noise(field*3.7+vec2(Flow.x*.22,-Flow.x*.17));
    float strand=exp(-abs(detail-.52)*27.);
    float depth=sampleField.y*(.075+1.68*d*d*d+1.05*focus);
    float veil=sampleField.x*((.085+.225*d)*(.26+fog+.26*filament)
              +focus*(.25+1.24*fog+1.50*filament))*.67;
    float alpha=1.-exp(-depth);
    float halo=1.-exp(-veil);
    vec3 vapor=mix(vec3(.20,.13,.92),pigment,fog);
    vec3 blue=mix(vec3(.065,.41,1.48),vec3(.08,1.14,1.65),alpha);
    vec3 light=mix(vapor+pigment*(.16+1.2*filament),blue*(1.05+1.44*filament),focus);
    vec3 heart=mistCore(pigment,d)*(.91+.15*detail+.10*strand);
    if(focus>0.) heart=mix(heart,currentLight(field,detail,.48*alpha),focus);
    vec3 glow=light*halo*(1.-alpha)+heart*alpha;
    glow=manaTone(glow,Tint);
    vec3 warm=vec3(1.36*glow.b,.91*glow.g+.12*glow.r,.48*glow.r);
    fragColor=vec4(mix(glow,warm,held),alpha+(1.-alpha)*halo);
}
