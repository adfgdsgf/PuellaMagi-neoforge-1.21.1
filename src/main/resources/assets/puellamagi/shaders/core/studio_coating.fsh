#version 150
uniform vec4 Flow;
#moj_import <puellamagi:studio_density.glsl>
uniform vec3 Tint;
#moj_import <puellamagi:mana_tint.glsl>
in vec2 uv;
in vec4 dust;
out vec4 fragColor;

void main() {
    // 暗衬与浅边成对出现，密度独立控制内部的明度和流纹。
    float amount = uv.x * dust.a;
    // 覆盖取各落点的并集，浓度只控制光色与柔和度。分摊后旧区域不会重新长出金边。
    float coverage = dust.r;
    float feather = clamp(fwidth(coverage), .01, .09);
    float band = smoothstep(.015, .055 + feather, coverage);
    float inner = smoothstep(.13, .16 + feather, coverage);
    float rim = smoothstep(.04, .09 + feather, coverage) * (1. - inner);
    float depth = mistDensity(amount);
    float wave = .5 + .5 * sin(uv.y + 3.1 * depth - Flow.x * 1.3);
    vec3 mist = mix(vec3(.12,.28,.68), pigment, sqrt(depth));
    float sheen = pow(wave,4.);
    mist = mix(mist,mistCore(pigment,depth),depth);
    mist += mistFocus(depth)*(.10+.72*sheen)*vec3(.95,.48,.14);
    mist += vec3(.18,.24,.27) * sheen * (.36+.64*depth) * (1.-.75*depth);
    vec3 rgb = mix(vec3(.022,.02,.105), manaTone(mist,Tint), inner);
    rgb = mix(rgb,vec3(1.,.89,.62),min(1.,1.44*rim));
    float alpha = band * mix(.72 + .22 * sqrt(depth), .23 + .72 * depth, inner) * Flow.w * smoothstep(0., 1., dust.a);
    fragColor = vec4(rgb * alpha, alpha);
}
