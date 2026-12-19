// 初始雾的平均局部强度映射到中点。两端平滑收敛，极弱和极强都留有层次。
float mistDensity(float amount) {
    float ratio = max(0.,amount) / Flow.y;
    return ratio / (1. + ratio);
}

// 只强化超过初始浓度的区域。压紧时让蓝青色继续发光，白色留给最中心的高光。
float mistFocus(float d) {
    return smoothstep(.62, .96, d);
}

vec3 mistCore(vec3 tint, float d) {
    vec3 base = mix(tint*vec3(.62,.89,1.), vec3(.89,1.04,1.10), d*d);
    return mix(base, tint*vec3(.38,1.37,1.50), mistFocus(d));
}
