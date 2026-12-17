#version 150

uniform sampler2D Sampler0;
uniform vec2 Span;
uniform vec4 Region;
in vec2 uv;
out vec4 fragColor;

float band(float x, float width) {
    return 1.0 - smoothstep(0.0, width, abs(x));
}

void main() {
    float y = uv.y;
    float span = mix(Span.x, Span.y, y);
    float x = uv.x;
    float end = span - x;
    float pixel = fwidth(y);
    vec2 sampleUV = vec2(x / max(span, 0.001), 0.25 + 0.58 * y);
    vec3 body = texture(Sampler0, Region.xy + sampleUV * Region.zw).rgb;
    vec3 deep = body * body * vec3(0.54, 0.47, 0.69);
    vec3 light = mix(body, vec3(1.0), 0.72);

    // Recessed upper lip, a darker core and light refracted through the lower edge.
    float curve = 0.27 + 0.59 * smoothstep(0.30, 0.89, y);
    curve += 0.5 * band(y - 0.23, 0.30);
    vec3 color = mix(deep, body, curve);
    color += body * (0.28 * band(y - 0.80, 0.23));
    float facet = x - 1.6 * y;
    float refraction = band(x - 0.64 * span + 2.0 * y, 1.6);
    color += light * 0.095 * refraction;
    float sheen = band(facet - 2.4, 2.1) + 0.48 * band(facet - 10.7, 3.0);
    color += light * (0.17 * sheen + 0.09 * band(facet - 3.35, 0.28));
    color = mix(color, light, (0.49 + 0.32 * sheen) * band(y - 0.17, max(0.115, pixel)));
    color *= 0.66 + 0.34 * smoothstep(0.0, 0.65, x);
    color *= 1.0 - 0.50 * smoothstep(0.84, 1.0, y);

    // The leading bevel has a fixed optical width even as the bar shortens.
    float lip = max(0.16, pixel * 1.5);
    color += body * 0.26 * band(end, 1.12);
    color = mix(color, light, 0.88 * (1.0 - smoothstep(0.0, lip, end)));
    color += vec3(0.30) * band(end - 0.24, 0.42) * band(y - 0.23, 0.39);
    fragColor = vec4(color, 1.0);
}
