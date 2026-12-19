#version 150
uniform vec4 Flow;
in vec2 uv;
in vec4 dust;
out vec4 fragColor;

void main() {
    // 暗衬与浅边成对出现，密度独立控制内部的明度和流纹。
    float amount = uv.x;
    // 覆盖取各落点的并集，浓度只控制内部光色。分摊后旧区域不会重新长出金边。
    float coverage = dust.r;
    float feather = clamp(fwidth(coverage), .01, .09);
    float band = smoothstep(.015, .055 + feather, coverage);
    float inner = smoothstep(.13, .16 + feather, coverage);
    float rim = smoothstep(.04, .09 + feather, coverage) * (1. - inner);
    float depth = 1. - exp(-.32 * amount);
    float wave = .5 + .5 * sin(uv.y + 3.1 * depth - Flow.x * 1.3);
    vec3 mist = mix(vec3(.13,.26,.66), vec3(.41,1.,1.), depth);
    mist += vec3(.23,.22,.24) * pow(wave, 4.) * (.24 + .76 * depth);
    vec3 rgb = mix(vec3(.022,.02,.105), mist, inner);
    rgb = mix(rgb,vec3(1.,.89,.62),min(1.,1.44*rim));
    float alpha = band * mix(.94, .33 + .30 * depth, inner) * Flow.w * smoothstep(0., 1., dust.a);
    fragColor = vec4(rgb * alpha, alpha);
}
