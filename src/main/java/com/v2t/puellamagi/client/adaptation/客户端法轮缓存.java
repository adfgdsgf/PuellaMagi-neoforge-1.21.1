package com.v2t.puellamagi.client.adaptation;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** 每次完成独立排队；每个队列项只启动一次动画和声音。 */
public final class 客户端法轮缓存 {
    private static final int 转动时长tick = 10;
    private static final Map<UUID, 状态> 状态表 = new HashMap<>();
    private 客户端法轮缓存() {}

    public static void 设置显示(UUID ID, boolean 显示) {
        if (显示) 状态表.computeIfAbsent(ID, key -> new 状态()).显示 = true;
        else 状态表.remove(ID);
    }
    public static boolean 是否显示(UUID ID) {
        状态 s = 状态表.get(ID); return s != null && s.显示;
    }
    public static void 记录旋转(UUID ID, float 角度) {
        if (!Float.isFinite(角度) || 角度 == 0) return;
        状态 s = 状态表.computeIfAbsent(ID, key -> new 状态());
        s.次数++;
        s.待播放.addLast(角度);
        s.最终目标 += 角度;
    }
    public static void tick() { tick(id -> {}); }
    public static void tick(Consumer<UUID> 开始播放) {
        for (var 项 : 状态表.entrySet()) {
            状态 s = 项.getValue();
            s.上一 = s.当前;
            if (s.时间 >= 转动时长tick) {
                if (s.待播放.isEmpty()) continue;
                s.起点 = s.当前;
                s.本次目标 = s.起点 + s.待播放.removeFirst();
                s.时间 = 0;
                开始播放.accept(项.getKey());
            }
            double t = (double) ++s.时间 / 转动时长tick;
            double 平滑比例 = t * t * (3 - 2 * t);
            s.当前 = (float) (s.起点 + (s.本次目标 - s.起点) * 平滑比例);
        }
    }
    public static float 获取显示角度(UUID ID, float 帧间比例) {
        状态 s = 状态表.get(ID);
        if (s == null) return 0;
        float t = Math.max(0, Math.min(1, 帧间比例));
        return s.上一 + (s.当前 - s.上一) * t;
    }
    public static long 获取旋转次数(UUID ID) {
        状态 s = 状态表.get(ID); return s == null ? 0 : s.次数;
    }
    public static float 获取目标角度(UUID ID) {
        状态 s = 状态表.get(ID); return s == null ? 0 : s.最终目标;
    }
    public static void 清理全部() { 状态表.clear(); }
    private static final class 状态 {
        boolean 显示;
        long 次数;
        final ArrayDeque<Float> 待播放 = new ArrayDeque<>();
        float 起点, 上一, 当前, 本次目标, 最终目标;
        int 时间 = 转动时长tick;
    }
}
