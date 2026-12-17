package com.v2t.puellamagi.client.transformation.model;

import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 局部坐标以格为单位，前方为 -Z。根据工具工作端反算中心，确保落点不随距离漂移。 */
record 操作轨迹(Vector3f center, Quaternionf rotation, float size, float contact) {
    enum 类别 { 劈砍, 凿击, 触碰 }

    private static float ease(float value) {
        float t = Math.clamp(value, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    static 操作轨迹 sample(类别 kind, float phase, float side, float reach, Vector3f idle, Vector3f hit) {
        float back = ease(phase / .23f);
        float fall = ease((phase - .23f) / .36f);
        float recover = ease((phase - .59f) / .41f);
        float wind = back - fall, blow = fall - recover;
        float size = Mth.lerp(reach, .46f, .72f);
        float yaw = -28, pitch = -8, roll = 0;
        var tip = new Vector3f();
        var arc = new Vector3f();
        switch (kind) {
            case 凿击 -> {
                // 从柄尾抡起，再沿斜面凿下。触点是镐头而非物品中心。
                tip.set(-.28f, .29f, 0);
                pitch += 36 * wind - 58 * blow;
                yaw += 14 * wind - 12 * blow;
                roll += -39 * wind + 27 * blow;
                arc.set(.15f * side * wind, .28f * wind, .34f * wind);
            }
            case 劈砍 -> {
                tip.set(-.43f, .43f, 0);
                yaw += 28 * wind - 22 * blow;
                roll += -67 * wind + 81 * blow;
                pitch -= 38 * blow;
                // 剑尖在命中后向另一侧继续运动，再回到悬浮位置。
                float follow = Mth.sin(recover * Mth.PI);
                arc.set(side * (.48f * wind - .29f * follow), .26f * wind - .18f * follow, .23f * wind);
                roll += 20 * follow;
            }
            case 触碰 -> {
                tip.set(0, 0, -.18f);
                yaw += 25 * blow;
                pitch -= 18 * blow;
                arc.set(.08f * side * wind, .06f * wind, .18f * wind);
            }
        }
        var rotation = new Quaternionf().rotationYXZ(yaw * side * Mth.DEG_TO_RAD,
                pitch * Mth.DEG_TO_RAD, roll * side * Mth.DEG_TO_RAD);
        float impact = ease((phase - .48f) / .11f) - ease((phase - .59f) / .17f);
        var at = new Vector3f(hit).sub(rotation.transform(tip.mul(size)));
        at.add(arc).add(0, 0, .22f * (1 - blow));
        var center = new Vector3f(idle).lerp(at, reach);
        return new 操作轨迹(center, rotation, size, impact * reach);
    }
}
