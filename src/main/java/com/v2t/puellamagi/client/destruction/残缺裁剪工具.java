// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残缺裁剪工具.java

package com.v2t.puellamagi.client.destruction;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 残缺裁剪工具——Sutherland-Hodgman 多边形单平面裁剪（通用肢体破坏系统，客户端）
 *
 * 把一个多边形沿切割平面切开，保留法线正方向侧（保留侧），并收集切割边产生的交点
 * （交点用于后续生成截面盖板，让切口不是空心的）。
 *
 * 切割平面方程：A·x + B·y + C·z + D = 0，法线 (A,B,C) 指向保留侧。
 * 点的有符号距离 >= 0 在保留侧（保留），< 0 在丢弃侧（切掉）。
 *
 * 所有坐标均为【部件本地空间】（单位格）——裁剪只在命中那刻做一次，不含摄像机/动画。
 * 独立于旧斩切系统的 {@code 多边形裁剪工具}：旧整套随旧系统删除，新系统不耦合它。
 */
public final class 残缺裁剪工具 {

    private 残缺裁剪工具() {}

    /** 浮点比较容差 */
    private static final float EPSILON = 1e-6f;

    /**
     * 裁剪结果：保留侧顶点 + 切割边交点。
     */
    public static final class 裁剪结果 {
        /** 裁剪后保留侧的顶点列表 */
        public final List<残缺顶点> 保留顶点;
        /** 切割平面与多边形边的交点（用于生成截面盖板） */
        public final List<残缺顶点> 交点列表;

        public 裁剪结果(List<残缺顶点> 保留顶点, List<残缺顶点> 交点列表) {
            this.保留顶点 = 保留顶点;
            this.交点列表 = 交点列表;
        }
    }

    /**
     * 单平面裁剪并收集交点。
     *
     * @param 输入顶点 原始多边形顶点（至少3个）
     * @param 法线     切割平面法线 (A,B,C)，指向保留侧
     * @param D        平面方程 D 值
     * @return 裁剪结果（保留顶点 + 交点）
     */
    public static 裁剪结果 裁剪并收集交点(List<残缺顶点> 输入顶点, Vector3f 法线, float D) {
        List<残缺顶点> 结果 = new ArrayList<>();
        List<残缺顶点> 交点 = new ArrayList<>();
        if (输入顶点.size() < 3) {
            return new 裁剪结果(结果, 交点);
        }

        int n = 输入顶点.size();
        for (int i = 0; i < n; i++) {
            残缺顶点 当前 = 输入顶点.get(i);
            残缺顶点 下一个 = 输入顶点.get((i + 1) % n);

            float 当前距离 = 计算距离(当前, 法线, D);
            float 下一个距离 = 计算距离(下一个, 法线, D);

            if (当前距离 >= -EPSILON) {
                结果.add(当前);
                if (下一个距离 < -EPSILON) {
                    残缺顶点 交 = 计算交点(当前, 下一个, 当前距离, 下一个距离);
                    结果.add(交);
                    交点.add(交);
                }
            } else {
                if (下一个距离 >= -EPSILON) {
                    残缺顶点 交 = 计算交点(当前, 下一个, 当前距离, 下一个距离);
                    结果.add(交);
                    交点.add(交);
                }
            }
        }
        return new 裁剪结果(结果, 交点);
    }

    /**
     * 分平面裁剪结果：保留顶点 + 【与传入平面列表逐一对应】的各平面交点列表。
     * 各平面交点用于构建截面盖板（未切到任何边的平面对应空表）。
     */
    public static final class 分平面裁剪结果 {
        /** 裁剪后保留侧的顶点列表 */
        public final List<残缺顶点> 保留顶点;
        /** 与传入平面列表逐一对应的各平面交点列表（空表 = 该平面未切到边） */
        public final List<List<残缺顶点>> 各平面交点;

        public 分平面裁剪结果(List<残缺顶点> 保留顶点, List<List<残缺顶点>> 各平面交点) {
            this.保留顶点 = 保留顶点;
            this.各平面交点 = 各平面交点;
        }
    }

    /**
     * 多平面连续裁剪，并按平面分列收集交点（一刀的多个平面顺序施加）。
     *
     * @param 输入顶点 原始多边形顶点
     * @param 平面列表 每个平面是 float[4]={A,B,C,D}
     * @return 分平面裁剪结果（保留顶点 + 各平面交点）
     */
    public static 分平面裁剪结果 多平面裁剪并收集分平面交点(List<残缺顶点> 输入顶点, List<float[]> 平面列表) {
        List<残缺顶点> 当前 = 输入顶点;
        List<List<残缺顶点>> 各平面交点 = new ArrayList<>(平面列表.size());
        for (float[] 平面 : 平面列表) {
            if (当前.size() < 3) {
                各平面交点.add(new ArrayList<>());
                continue;
            }
            Vector3f 法线 = new Vector3f(平面[0], 平面[1], 平面[2]);
            裁剪结果 结果 = 裁剪并收集交点(当前, 法线, 平面[3]);
            当前 = 结果.保留顶点;
            各平面交点.add(结果.交点列表);
        }
        return new 分平面裁剪结果(当前, 各平面交点);
    }

    // ==================== 内部 ====================

    private static float 计算距离(残缺顶点 顶点, Vector3f 法线, float D) {
        return 法线.x * 顶点.x + 法线.y * 顶点.y + 法线.z * 顶点.z + D;
    }

    private static 残缺顶点 计算交点(残缺顶点 当前, 残缺顶点 下一个, float 当前距离, float 下一个距离) {
        float t = 当前距离 / (当前距离 - 下一个距离);
        t = Math.max(0.0f, Math.min(1.0f, t));
        return 当前.插值(下一个, t);
    }
}
