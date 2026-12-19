#version 150
uniform sampler2D Sampler0;
in vec2 uv;
#moj_import <puellamagi:mana_tint.glsl>
in vec2 rest;
in vec3 tint;
in float fringe;
in vec3 flow;
in vec3 normal;
in float phase;
out vec4 fragColor;

void main() {
    vec4 fabric = texture(Sampler0,uv);
    if (fabric.a < .1) discard;
    float drive = flow.y;
    float dist = length((rest - vec2(0.,.655))*vec2(1.15,.9));
    float edge = 1.0 - abs(normalize(normal).z);
    float wave = sin(32.*dist - 11.*phase + sin(rest.x*23.+rest.y*7.+phase*3.));
    float lace = abs(sin(26.*dist + rest.x*10. - phase*7. + wave*.61));
    float thread = 1.-smoothstep(.01,.15+fwidth(lace),lace);
    float mist = sin(rest.x*41.+rest.y*24.+phase*6.+wave)*sin(rest.y*36.-phase*5.+rest.x*15.);
    thread *= smoothstep(-.6,.55,mist);
    float sheen = pow(max(.0,.5+.5*wave),3.);
    float front = 1.-smoothstep(.0,.16,abs(dist-(1.-flow.z)*.86));
    vec3 deep = vec3(.16,.30,.85);
    vec3 cyan = vec3(.14,.84,1.);
    vec3 hue = mix(deep,cyan,.32+sheen*.48+.18*edge);
    hue += vec3(.44,.49,.27)*thread + vec3(.44,.45,.20)*front;
    float alpha = (.21+.89*flow.x)*(.16+.3*sheen+.28*edge+.43*thread+.39*drive+.49*front);
    if(fringe>.5) {
        float outside=smoothstep(.052,.135,abs(rest.x));
        float rise=1.-smoothstep(.67,.99,rest.y);
        alpha*=outside*rise*(.24+.56*sheen+.35*thread);
    }
    fragColor = vec4(manaTone(hue,tint)+fabric.rgb*.22,clamp(alpha,0.,.85)*fabric.a*smoothstep(0.,.28,flow.x));
}
