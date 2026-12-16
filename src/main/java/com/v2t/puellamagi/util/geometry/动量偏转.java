// 文件路径: src/main/java/com/v2t/puellamagi/util/geometry/动量偏转.java

package com.v2t.puellamagi.util.geometry;

import net.minecraft.world.phys.Vec3;

/**
 * 动量叠加偏转 —— 「一个正在飞的东西被推了一下，它此后朝哪」的纯几何解答。
 *
 * <h2>模型：新动量 = 旧动量 + 冲量</h2>
 * <pre>
 *   旧动量 = 飞行方向 × 惯性质量
 *   冲量   = 推力方向 × 推力大小
 *   新方向 = normalize(旧动量 + 冲量)
 * </pre>
 *
 * <p>这个模型之所以是对的，在于它<b>自动给出符合直觉的差异</b>，而不需要为
 * 各种情形写分支：</p>
 * <ul>
 *   <li><b>正面对冲</b>（推力与飞行方向相反）：两个向量互相抵消，新方向变化很小，
 *       需要连续多次推动才能把它掀翻——重的东西正面顶不动，符合直觉。</li>
 *   <li><b>侧面来袭</b>（推力与飞行方向垂直）：两个向量垂直叠加，很快就偏出去
 *       ——擦一下就滑走了，也符合直觉。</li>
 * </ul>
 *
 * <h2>为什么不是"把它平移推走"</h2>
 * 平移只改位置、不改朝向：投射物会像被无形的手拎着后退，且释放后仍朝原方向飞，
 * 于是它<b>还会再撞回来</b>。以飞行方向为轴做偏转则是在改"它要去哪"，
 * 推够了它自然就偏离了目标——这才是"用力场把它拨开"的语义。
 *
 * <p>本类是<b>纯函数</b>：不碰实体、不改状态、不读配置。惯性质量与冲量大小
 * 由调用方按各自场景给出（屏障有屏障的口径，将来别的能力有别的口径），
 * 本类只负责把它们合成为一个方向。</p>
 */
public final class 动量偏转 {

    private 动量偏转() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 偏转结论。
     *
     * @param 新方向   偏转后的单位方向向量
     * @param 偏转弧度 与原方向的夹角（弧度）
     * @param 新动量   未归一化的合成动量（供需要知道"推得有多狠"的调用方使用）
     */
    public record 偏转结果(Vec3 新方向, double 偏转弧度, Vec3 新动量) {

        /** 偏转角度（度），便于与阈值比较时阅读。 */
        public double 偏转角度() {
            return Math.toDegrees(偏转弧度);
        }

        /** 是否已被掀翻到反向（超过 90°，即不再朝着原来的去处）。 */
        public boolean 已反向() {
            return 偏转角度() > 90.0;
        }
    }

    /**
     * 求一次冲量作用后的新方向。
     *
     * @param 当前方向 飞行方向（不必归一化，本方法负责）
     * @param 冲量方向 推力方向（不必归一化）
     * @param 冲量大小 推力的量级
     * @param 惯性质量 越大越难被推偏（相当于"这东西有多沉"）
     * @return 偏转结论；退化输入（方向为零向量）时原样返回当前方向、零偏转
     */
    public static 偏转结果 求偏转(Vec3 当前方向, Vec3 冲量方向,
                                 double 冲量大小, double 惯性质量) {
        if (当前方向 == null || 当前方向.lengthSqr() < 1.0e-8) {
            Vec3 兜底 = (冲量方向 == null || 冲量方向.lengthSqr() < 1.0e-8)
                    ? new Vec3(0, 1, 0)
                    : 冲量方向.normalize();
            return new 偏转结果(兜底, 0.0, 兜底);
        }
        Vec3 方向 = 当前方向.normalize();

        if (冲量方向 == null || 冲量方向.lengthSqr() < 1.0e-8 || 冲量大小 <= 0) {
            return new 偏转结果(方向, 0.0, 方向.scale(惯性质量));
        }

        Vec3 旧动量 = 方向.scale(Math.max(1.0e-6, 惯性质量));
        Vec3 冲量 = 冲量方向.normalize().scale(冲量大小);
        Vec3 新动量 = 旧动量.add(冲量);

        // 动量被完全抵消（极罕见）：此时"它要去哪"由推力独占决定
        if (新动量.lengthSqr() < 1.0e-8) {
            Vec3 推向 = 冲量方向.normalize();
            return new 偏转结果(推向, Math.PI, 推向);
        }

        Vec3 新方向 = 新动量.normalize();
        double 点积 = Math.max(-1.0, Math.min(1.0, 方向.dot(新方向)));
        return new 偏转结果(新方向, Math.acos(点积), 新动量);
    }

    /**
     * 从某点沿某方向看去，是否仍然朝着目标（用于判断"还该继续拦它吗"）。
     *
     * <p>判据是方向与"指向目标"的夹角余弦超过阈值。阈值不是角度而是余弦，
     * 因为调用方关心的是"还算不算冲着我来"这种模糊判断，余弦够用且免去三角函数。</p>
     *
     * @param 起点 投射物位置
     * @param 方向 它的飞行方向（不必归一化）
     * @param 目标 被瞄准的点（通常是持有者身体中心）
     * @param 阈值 余弦下限（0 = 只要不是背离就算朝向；0.1 表示要略微对准）
     */
    public static boolean 是否朝向目标(Vec3 起点, Vec3 方向, Vec3 目标, double 阈值) {
        if (起点 == null || 方向 == null || 目标 == null) {
            return false;
        }
        Vec3 指向目标 = 目标.subtract(起点);
        if (指向目标.lengthSqr() < 1.0e-8 || 方向.lengthSqr() < 1.0e-8) {
            return false;
        }
        return 方向.normalize().dot(指向目标.normalize()) > 阈值;
    }

    /**
     * 由方向求出模型该有的偏航/俯仰（度）。
     *
     * <p>放在这里而不是各调用方自己算：偏航的参数顺序（{@code atan2(x, z)}）
     * 与俯仰的符号约定是 Minecraft 的特定口径，抄错一次就会让投射物朝向
     * 诡异地偏 90°。收敛成一处，抄错的机会只有一次。</p>
     *
     * @return {@code [偏航, 俯仰]}；退化输入返回 {@code null}
     */
    public static float[] 求朝向角(Vec3 方向) {
        if (方向 == null || 方向.lengthSqr() < 1.0e-8) {
            return null;
        }
        Vec3 单位 = 方向.normalize();
        double 水平距 = Math.sqrt(单位.x * 单位.x + 单位.z * 单位.z);
        float 偏航 = (float) (Math.atan2(单位.x, 单位.z) * (180.0 / Math.PI));
        float 俯仰 = (float) (Math.atan2(单位.y, 水平距) * (180.0 / Math.PI));
        return new float[]{偏航, 俯仰};
    }
}
