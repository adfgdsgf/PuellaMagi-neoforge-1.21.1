// 初始雾的平均局部强度映射到中点。两端平滑收敛，极弱和极强都留有层次。
float mistDensity(float amount) {
    float ratio = max(0.,amount) / Flow.y;
    return ratio / (1. + ratio);
}

vec3 mistCore(vec3 tint, float d) {
    return mix(tint*vec3(.62,.89,1.), vec3(.89,1.04,1.10), d*d);
}
