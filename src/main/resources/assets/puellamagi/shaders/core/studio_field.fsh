#version 150
uniform sampler2D Sampler0;
uniform vec2 FieldSize;
uniform float Baseline;
in vec2 uv;
in vec4 dust;
out vec4 fragColor;

// 每一片雾只贡献外晕、亮芯、浓度与附加权重（保形或近度）。深度以当前世界为准。
void main() {
    vec2 q=dust.xy*2.-1.;
    float r2=dot(q,q);
    if (r2>=1. || gl_FragCoord.z>texture(Sampler0,gl_FragCoord.xy/FieldSize).r) discard;
    float d=uv.y/(Baseline+uv.y);
    float core=max(0.,1.-r2/(dust.z*dust.z));
    core*=core;
    float halo=exp2(-4.7*r2)*(1.-smoothstep(.35,1.,r2));
    float sum=core+halo;
    fragColor=uv.x*vec4(halo,core,d*sum,dust.w*sum);
}
