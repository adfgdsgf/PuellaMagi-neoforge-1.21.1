package com.v2t.puellamagi.foundation.math;

import com.v2t.puellamagi.常量;
import net.minecraft.world.phys.Vec3;

/**
 * 数学计算工具
 * 提供距离计算、范围限制、插值等通用数学方法
 */
public final class 数学工具 {
    private 数学工具() {}

    /**
     * 计算两点间距离
     */
    public static double 计算距离(double x1, double y1, double x2, double y2) {
        return Math.sqrt(Math.pow(x2 - x1, 2) + Math.pow(y2 - y1, 2));
    }

    /**
     * 判断是否超过拖拽阈值
     */
    public static boolean 超过拖拽阈值(double startX, double startY, double currentX, double currentY) {
        return 计算距离(startX, startY, currentX, currentY) >= 常量.拖拽触发阈值;
    }

    /**
     * 限制int值在范围内
     */
    public static int 限制范围(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * 限制float值在范围内
     */
    public static float 限制范围(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * 限制double值在范围内
     */
    public static double 限制范围(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * 线性插值
     */
    public static float 插值(float start, float end, float progress) {
        return start + (end - start) * progress;
    }

    /**
     * 线性插值（double版本）
     */
    public static double 插值(double start, double end, double progress) {
        return start + (end - start) * progress;
    }

    /**
     * 三点折线插值：给定首/中/末三个控制点的值，按归一化进度返回平滑过渡后的结果
     *
     * <p>把进度 [0,1] 分成两段——[0, 中点位置] 与 [中点位置, 1]，进度落在哪段就在该段内
     * 做线性插值。三个控制点之间用折线（分段直线）连接，所以任意进度都能算出平滑值、无突变。</p>
     *
     * <p>典型用途：用"一个可调中点"定义整条曲线的弯曲程度（首末两端钉死，只拖中点）。
     * 例如灾厄强度曲线（首=贴脸最猛、末=边缘为0、中=半程威胁度）、易损叠满秒数曲线等，
     * 底层都共用本方法，不各自重写。</p>
     *
     * @param 首值     进度=0 处的值
     * @param 中值     进度=中点位置 处的值
     * @param 末值     进度=1 处的值
     * @param 中点位置 中间控制点落在进度轴的哪里（0~1，通常 0.5 表示正中），会被夹到 (0,1)
     * @param 进度     查询进度，会被夹到 [0,1]
     * @return 折线插值结果
     */
    public static double 三点折线插值(double 首值, double 中值, double 末值, double 中点位置, double 进度) {
        // 夹紧，防越界配置/异常输入把结果推到非预期区间
        double p = 限制范围(进度, 0.0, 1.0);
        // 中点位置须严格在 (0,1)，否则某一段长度为 0 会除零
        double m = 限制范围(中点位置, 0.0001, 0.9999);

        if (p <= m) {
            // 前半段 [0, m]：把 p 映射到该段内的 [0,1] 再插值
            double 段内进度 = p / m;
            return 插值(首值, 中值, 段内进度);
        } else {
            // 后半段 [m, 1]：把 p 映射到该段内的 [0,1] 再插值
            double 段内进度 = (p - m) / (1.0 - m);
            return 插值(中值, 末值, 段内进度);
        }
    }

    /**
     * 按距离分三段线性映射（近/中/远 → 近值/中值/远值），用于"近大远小"的HUD尺寸/透明度等
     *
     * <p>三个距离锚点把数轴分成三段：
     * <ul>
     *     <li>距离 ≤ 近距离 → 恒返回 近值（贴脸不再更大/更亮）</li>
     *     <li>近距离 ~ 中距离 → 在 近值↔中值 间线性插值</li>
     *     <li>中距离 ~ 远距离 → 在 中值↔远值 间线性插值</li>
     *     <li>距离 ≥ 远距离 → 恒返回 远值</li>
     * </ul>
     * 队友头像HUD、灾厄标记HUD 的"按距离缩放图标"都共用本方法，不各自重写分段逻辑。</p>
     *
     * @param 距离   当前距离
     * @param 近距离 近段端点（≤此取近值）
     * @param 中距离 中段端点
     * @param 远距离 远段端点（≥此取远值）
     * @param 近值   近距离处的值
     * @param 中值   中距离处的值
     * @param 远值   远距离处的值
     * @return 按距离映射后的值
     */
    public static float 距离分段映射(double 距离,
                                     double 近距离, double 中距离, double 远距离,
                                     float 近值, float 中值, float 远值) {
        if (距离 <= 近距离) return 近值;
        if (距离 <= 中距离) {
            float t = (float) ((距离 - 近距离) / (中距离 - 近距离));
            return 插值(近值, 中值, t);
        }
        if (距离 <= 远距离) {
            float t = (float) ((距离 - 中距离) / (远距离 - 中距离));
            return 插值(中值, 远值, t);
        }
        return 远值;
    }

    // ==================== 方向与锥形 ====================

    /**
     * 归一化方向向量，零向量退化为一个<b>确定的非零方向</b>（+Y）。
     *
     * <h3>为什么不直接用 {@code Vec3.normalize()}</h3>
     * 原版的 {@code normalize()} 对退化输入返回 {@link Vec3#ZERO}。而本项目里方向向量几乎总是
     * 立刻拿去做<b>点积判定</b>（是否在锥内、落在哪个球面单元）——零向量与任何方向的点积都是 0，
     * 会被静默判成"什么都没命中"，症状是"某些角度下效果凭空消失"，且极难定位。
     * 故这里要求退化时给出一个<b>合法且稳定</b>的方向，让下游判定始终有确定结果。
     *
     * <p>取 +Y 而非随机方向：退化只发生在"攻击者与受击者重合"这类极端情形，
     * 此时方向本无语义，给固定值可避免画面随机闪烁。</p>
     *
     * @param v 任意向量（不必已归一化）
     * @return 单位向量；输入退化时返回 (0,1,0)
     */
    public static Vec3 归一化(Vec3 v) {
        if (v == null) {
            return new Vec3(0, 1, 0);
        }
        double 长 = v.length();
        return (长 > 1.0e-12) ? v.scale(1.0 / 长) : new Vec3(0, 1, 0);
    }

    /**
     * 锥形衰减权重：某方向落在「以锥轴为中心的锥」内有多深——锥心为 1、锥缘为 0、锥外为 0。
     *
     * <p>输入用<b>点积</b>而非角度：调用方本来就要算点积做锥内判定，再转成角度需要一次 acos，
     * 而比较点积与"锥角余弦"完全等价且更快。故本方法直接吃点积，调用方零额外开销。</p>
     *
     * <h3>复用场景</h3>
     * 任何"以某方向为中心、向外递减"的效果都共用本方法，不各自重写这段线性映射：
     * 力场护盾的受击崩坏摊开与受击浮现亮度、未来的定向冲击波/锥形范围技能等。
     *
     * @param 点积     待判定方向与锥轴的点积（两者都应是单位向量）
     * @param 锥角余弦 锥半角的余弦（即 {@code Math.cos(Math.toRadians(锥角))}）
     * @return 0~1 的权重；方向在锥外时为 0
     */
    public static float 锥形衰减权重(double 点积, double 锥角余弦) {
        if (点积 < 锥角余弦) {
            return 0f;
        }
        double 分母 = 1.0 - 锥角余弦;
        // 锥角趋近 0（退化成一条线）时分母为 0，此时"在锥内"就等于"在锥心"，权重给满
        if (分母 <= 1.0e-9) {
            return 1f;
        }
        return (float) ((点积 - 锥角余弦) / 分母);
    }
}
