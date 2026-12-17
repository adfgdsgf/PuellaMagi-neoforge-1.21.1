#version 150

uniform sampler2D Sampler0;
uniform float Damage;
uniform vec4 Vibrance;
in vec2 uv;
out vec4 fragColor;

// A cut has three independent responses: occlusion inside the fissure,
// reflection from the lip and a much wider grazing reflection on one face.
float ink = 0.0;
float shine = 0.0;
float facet = 0.0;
float pixel;

float falloff(float d, float radius) {
    return 1.0 - smoothstep(0.0, radius, abs(d));
}

// range is the interval along the entire ray, including the previous segment.
// The brightness envelope must not restart at a joint or follow the moving tip.
void segment(vec2 a, vec2 b, vec2 range, float reach, float strength) {
    if (reach <= range.x) return;
    vec2 d = b - a;
    vec2 n = normalize(vec2(-d.y, d.x));
    float t = clamp(dot(uv-a, d) / dot(d,d), 0.0, 1.0);
    float along = mix(range.x, range.y, t);
    if (along >= reach) return;

    float bend = 1.0 - abs(2.0 * t - 1.0);
    vec2 gap = uv - mix(a,b,t) - n * (bend * dot(d, vec2(0.075,-0.095)));
    float side = dot(gap, n);
    float taper = 1.0 - smoothstep(0.03, 1.0, along);
    float tip = smoothstep(0.0, 0.26, reach - along);
    float weight = strength * tip * (0.18 + 0.82 * taper);
    float width = max(0.007, 0.44 * pixel) * (0.35 + 0.74 * weight);
    float aa = pixel * 0.69;

    // The bright side changes with the angle of each fracture plane.
    float incidence = dot(n, vec2(-0.52,-0.854));
    float facing = smoothstep(-0.92, 0.88, incidence);
    float peak = 0.48 + 0.23 * incidence;
    float glint = falloff(t - peak, 0.28 + 0.11 * facing);
    float exposure = 0.15 + 0.34 * facing + (0.42 + 0.46 * facing) * glint;
    float dark = 1.0 - smoothstep(0.21 * width, width + aa, length(gap));
    float rim = falloff(length(gap - n * width), width + aa);
    float plane = falloff(length(gap), width * (1.0 + 5.0 * bend) + aa);
    ink = max(ink, dark * weight * (0.88 - 0.25 * facing));
    shine = max(shine, rim * weight * exposure);
    facet = max(facet, plane * weight * exposure * smoothstep(-width, width, side));
}

void ray(vec2 origin, vec2 joint, vec2 tip, float strength, float start, float finish) {
    if (Damage <= start) return;
    float a = distance(origin, joint);
    float pivot = a / (a + distance(joint, tip));
    float reach = smoothstep(start, finish, Damage);
    segment(origin, joint, vec2(0.0,pivot), reach, strength);
    segment(joint, tip, vec2(pivot,1.0), reach, strength);
}

void branch(vec2 a, vec2 b, float start, float finish) {
    segment(a, b, vec2(0.0,1.0), smoothstep(start, finish, Damage), 0.56);
}

// Boost warm facets before damage shading. Keep cool foliage and specular whites.
vec3 vibrance(vec3 rgb) {
    float radius = distance(uv, Vibrance.xy);
    float amount = mix(Vibrance.z, Vibrance.w, smoothstep(0.10, 0.23, radius));
    float warm = smoothstep(-0.016, 0.032, rgb.r - rgb.g);
    float peak = max(rgb.r, max(rgb.g, rgb.b));
    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    float lift = min(0.38 * (peak - luma), 0.28 * (1.0 - peak));
    return rgb + amount * warm * (rgb - luma + lift);
}

void main() {
    vec4 base = texture(Sampler0, uv);
    pixel = fwidth(uv.x);
    if (base.a < 0.004) discard;
    if (Vibrance.z + Vibrance.w > 0.0) base.rgb = vibrance(base.rgb);
    if (Damage <= 0.0) {
        fragColor = base;
        return;
    }
    vec2 impact = vec2(0.57, 0.455);
    vec2 fork = vec2(0.455, 0.565);
    ray(impact, vec2(0.63,0.35), vec2(0.76,0.20), 1.09, 0.0, 0.26);
    ray(impact, fork, vec2(0.39,0.85), 1.30, 0.01, 0.48);
    ray(impact, vec2(0.48,0.40), vec2(0.27,0.23), 0.88, 0.11, 0.54);
    ray(impact, vec2(0.68,0.52), vec2(0.93,0.56), 0.80, 0.21, 0.69);
    ray(fork, vec2(0.32,0.59), vec2(0.10,0.80), 0.90, 0.29, 0.78);
    ray(vec2(0.68,0.52), vec2(0.62,0.71), vec2(0.73,0.89), 0.85, 0.48, 0.91);
    ray(vec2(0.48,0.40), vec2(0.50,0.29), vec2(0.47,0.07), 0.65, 0.46, 0.99);
    ray(fork, vec2(0.53,0.61), vec2(0.57,0.62), 0.66, 0.68, 0.96);
    ray(vec2(0.32,0.59), vec2(0.25,0.45), vec2(0.07,0.41), 0.57, 0.66, 0.98);

    branch(vec2(0.48,0.40), vec2(0.31,0.425), 0.44, 0.79);
    branch(vec2(0.62,0.71), vec2(0.52,0.86), 0.67, 0.98);
    branch(vec2(0.63,0.35), vec2(0.84,0.31), 0.37, 0.73);

    // A small chip catches the light. Keep the original silhouette and alpha.
    float loss = pow(Damage, 0.77);
    float focus = smoothstep(0.0,0.13,Damage);
    vec2 chip = uv - impact;
    float haze = focus * falloff(length(chip), 0.10);
    float flash = focus * falloff(length(chip + vec2(0.008,0.009)), max(0.021,1.32 * pixel));
    vec3 color = base.rgb * (1.0 - vec3(0.78, 0.81, 0.70) * loss);
    color += vec3(0.17,0.24,0.33) * (facet + 0.42 * haze);
    color = mix(color, vec3(0.012,0.016,0.063), min(1.0, ink));
    vec3 reflection = mix(vec3(0.45,0.66,0.88), vec3(0.96,0.99,1.0), min(1.0,shine));
    color = mix(color, reflection, 1.0 - exp(-1.65 * shine * shine));
    color = mix(color, vec3(1.0,0.96,0.89), flash);
    fragColor = vec4(color, base.a);
}
