// 文件路径: src/main/java/com/v2t/puellamagi/system/slash/斩击体积.java

package com.v2t.puellamagi.system.ability.slash;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 斩击体积（斩击的唯一几何真相）——角度楔形模型
 *
 * ★ 设计定位：这是整个斩切系统"形状"的单一来源 ★
 * 伤害、切断、切口裁切、方块破坏、撞墙采样等所有派生行为，
 * 都向本对象查询几何，自己绝不再各算一套。
 * 这样"改斩击形状"永远只改这一个文件，下游零改动（零硬编码）。
 *
 * ★ 为什么是"角度楔形"而非"固定宽度的板" ★
 * 玩家在屏幕上划的是一条"张开某个角度"的线。若斩击是固定世界宽度的板，
 * 受透视近大远小影响，飞到远处时在屏幕上会缩成一小条，与划线严重不符（反直觉）。
 * 因此本体积是一个【从眼睛顶点沿前进轴张开 半角 的楔形】：
 * 在距眼睛 d 格处，刀刃半宽 = d × tan(半角)。
 * 这样无论斩击飞到多近多远，它始终占据"玩家划线时张开的那个角度"，
 * 屏幕观感恒定、近大远小被自然抵消——严格所见即所得。
 *
 * 三条轴（均为世界空间、归一化、两两正交）：
 * - 延展轴：玩家划线方向。刀刃沿此方向铺开（横划=水平、竖划=竖直）。
 * - 前进轴：斩击波飞行方向。楔形从眼睛沿此轴张开，也是"穿过身体"的纵深方向。
 * - 薄轴：刀刃的"薄"方向（即切割平面法线）。永远很薄（默认1格）。
 *
 * 坐标系说明：
 * - 楔形顶点固定在 {@link #起点}（玩家眼睛，世界空间）。
 * - 延展方向的位置统一用【角度比例】描述：比例 r∈[-1,1] 表示
 *   "在当前距离处楔形半宽的 r 倍处"。r=±1 即楔形边缘。
 *   用比例而非世界格，是因为楔形半宽随距离变化，而比例与距离无关——
 *   {@link 波有效区间} 的挖洞/求交全在这个与距离无关的比例空间里进行，最干净。
 */
public final class 斩击体积 {

    /** 楔形顶点（玩家眼睛，世界空间）。所有"距离"都从这里沿前进轴度量。 */
    private final Vec3 起点;

    /** 延展轴（划线方向，世界空间，归一化）。刀刃沿此方向铺开。 */
    private final Vec3 延展轴;

    /** 前进轴（飞行方向，世界空间，归一化）。楔形沿此轴从顶点张开。 */
    private final Vec3 前进轴;

    /** 薄轴（切割平面法线，世界空间，归一化）。刀刃的薄方向。 */
    private final Vec3 薄轴;

    /** 楔形半角（弧度）。= 玩家划线张开全角的一半。刀刃半宽 = 距离 × tan(半角)。 */
    private final double 半角;

    /** 沿前进轴的半纵深（格，让切口盒能罩住目标身体厚度）。 */
    private final double 半前进;

    /** 沿薄轴的半厚（格，薄刃；默认 0.5 即 1 格厚）。 */
    private final double 半薄;

    /**
     * @param 起点   楔形顶点（玩家眼睛，世界空间）
     * @param 延展轴 划线方向（世界空间，将被归一化）
     * @param 前进轴 飞行方向（世界空间，将被归一化）
     * @param 薄轴   切割平面法线（世界空间，将被归一化）
     * @param 半角   楔形半角（弧度，= 划线全角的一半）
     * @param 半前进 沿前进轴的半纵深（格）
     * @param 半薄   沿薄轴的半厚（格）
     */
    public 斩击体积(Vec3 起点, Vec3 延展轴, Vec3 前进轴, Vec3 薄轴,
                    double 半角, double 半前进, double 半薄) {
        this.起点 = 起点;
        this.延展轴 = 延展轴.normalize();
        this.前进轴 = 前进轴.normalize();
        this.薄轴 = 薄轴.normalize();
        this.半角 = 半角;
        this.半前进 = 半前进;
        this.半薄 = 半薄;
    }

    // ==================== 几何查询 ====================

    /**
     * 某点沿前进轴距楔形顶点的距离（格）。负值钳为极小正数，避免楔形宽度为 0/负。
     *
     * @param 点 世界空间坐标
     * @return 沿前进轴的距离（格，≥0.01）
     */
    public double 距顶点距离(Vec3 点) {
        double d = 点.subtract(起点).dot(前进轴);
        return Math.max(0.01, d);
    }

    /**
     * 给定距顶点的距离，返回该处楔形的刀刃半宽（世界格）。
     * 这是"角度楔形"的核心：半宽 = 距离 × tan(半角)，随距离线性增长。
     *
     * @param 距离 距顶点沿前进轴的距离（格）
     * @return 该距离处的刀刃半宽（世界格）
     */
    public double 半宽于距离(double 距离) {
        return 距离 * Math.tan(半角);
    }

    /**
     * 把任意点投影到刀面平面（沿薄轴去掉偏移），得到刀面上离该点最近的点。
     * 用途：命中时把目标中心投影到刀面，作为切面平面点——法线定向与覆盖盒的薄轴锚点
     * 都建立在这个"刀面真实扫过位置"上，与波的逐tick采样位置解耦。
     *
     * @param 刀面点 刀面平面上一点（世界空间，如波中心）
     * @param 目标点 待投影的点（世界空间）
     * @return 刀面上离目标点最近的点（世界空间）
     */
    public Vec3 投影到刀面(Vec3 刀面点, Vec3 目标点) {
        Vec3 差 = 目标点.subtract(刀面点);
        return 刀面点.add(差.subtract(薄轴.scale(差.dot(薄轴))));
    }

    /**
     * 生成"命中目标后"的切口覆盖角点——分轴锚定的【唯一实现】（命中几何的单一真相）。
     *
     * 三轴各用各的锚（语义规范，勿再改动为单点锚定）：
     * - 延展轴 → 楔形比例范围 × 目标距离处的半宽：划线角度决定切多宽（扫到哪切到哪）。
     * - 薄轴（厚度）→【保留侧】锚在刀面平面（平面点 − 半薄，刀刃真实厚度）；
     *   【丢弃侧】从刀面贯穿到目标包围盒在该侧的远端——语义上丢弃侧是整个半空间，
     *   刀面远端的部件（如腰斩时的头）必须被覆盖到，否则它们永远切不掉、
     *   复切时还会"复活"（历史缺陷）。
     * - 前进轴（纵深）→ 锚在【目标中心】（目标距离 ± 半前进）：波穿身而过，纵深必覆盖身体。
     *
     * 所有坐标均为相对楔形顶点（起点=玩家眼睛）的偏移，绝不用世界原点的绝对投影。
     *
     * @param 目标中心 目标包围盒中心（世界空间）
     * @param 平面点   刀面平面上的点（世界空间，见 {@link #投影到刀面}）
     * @param 比例左   有效角度比例区间左端 [-1,1]（波有效区间与目标占位的交集）
     * @param 比例右   有效角度比例区间右端 [-1,1]
     * @param 目标盒   目标包围盒（世界空间；决定丢弃侧延伸多远）
     * @return 8 个世界空间角点
     */
    public List<Vec3> 目标覆盖角点(Vec3 目标中心, Vec3 平面点, double 比例左, double 比例右,
                                   net.minecraft.world.phys.AABB 目标盒) {
        double 半宽 = 半宽于距离(距顶点距离(目标中心));
        double 延展左 = 比例左 * 半宽;
        double 延展右 = 比例右 * 半宽;
        double 平面薄坐标 = 平面点.subtract(起点).dot(薄轴);
        double 目标前进坐标 = 距顶点距离(目标中心); // = (目标中心 - 起点)·前进轴

        // 丢弃侧远端：目标包围盒 8 角点中，在丢弃侧（有符号距离 < 0）最远的一角。
        double 丢弃侧最远 = 半薄;
        double[] xs = {目标盒.minX, 目标盒.maxX};
        double[] ys = {目标盒.minY, 目标盒.maxY};
        double[] zs = {目标盒.minZ, 目标盒.maxZ};
        for (double x : xs) {
            for (double y : ys) {
                for (double z : zs) {
                    double d = new Vec3(x, y, z).subtract(平面点).dot(薄轴);
                    if (d < 0) {
                        丢弃侧最远 = Math.max(丢弃侧最远, -d);
                    }
                }
            }
        }

        List<Vec3> 角点 = new ArrayList<>(8);
        double[] 延展候选 = {延展左, 延展右};
        double[] 薄候选 = {平面薄坐标 - 半薄, 平面薄坐标 + 丢弃侧最远};
        double[] 前进候选 = {目标前进坐标 - 半前进, 目标前进坐标 + 半前进};
        for (double e : 延展候选) {
            for (double t : 薄候选) {
                for (double f : 前进候选) {
                    角点.add(起点
                            .add(延展轴.scale(e))
                            .add(薄轴.scale(t))
                            .add(前进轴.scale(f)));
                }
            }
        }
        return 角点;
    }

    /**
     * 把某点投影到楔形坐标，返回其延展方向的"角度比例"。
     *
     * 用于把世界中的目标位置映射到与距离无关的比例空间，
     * 再与 {@link 波有效区间} 求交，判定该目标落在楔形的哪一段。
     *
     * @param 点 世界空间坐标
     * @return 该点的延展角度比例（0=正中，±1=楔形边缘，可超出±1表示在楔形外）
     */
    public double 比例于点(Vec3 点) {
        Vec3 相对 = 点.subtract(起点);
        double 距离 = Math.max(0.01, 相对.dot(前进轴));
        double 延展偏移 = 相对.dot(延展轴);
        double 半宽 = 半宽于距离(距离);
        if (半宽 < 1.0e-6) return 0.0;
        return 延展偏移 / 半宽;
    }

    /**
     * 把"波中心处的某个角度比例"换算成世界点（用于撞墙采样）。
     *
     * @param 中心 当前波中心（世界空间）
     * @param 比例 延展角度比例 [-1,1]
     * @return 对应的世界空间点
     */
    public Vec3 世界点于比例(Vec3 中心, double 比例) {
        double 半宽 = 半宽于距离(距顶点距离(中心));
        return 中心.add(延展轴.scale(比例 * 半宽));
    }

    /**
     * 给定当前世界中心，返回包住整个体积的世界空间 AABB（飞行波碰撞宽相位用）。
     *
     * @param 中心 当前波中心（世界空间）
     * @return 完全包住本体积的世界 AABB
     */
    public AABB 世界粗筛盒(Vec3 中心) {
        double 半宽 = 半宽于距离(距顶点距离(中心));
        double r = Math.max(半宽, Math.max(半前进, 半薄));
        return new AABB(
                中心.x - r, 中心.y - r, 中心.z - r,
                中心.x + r, 中心.y + r, 中心.z + r);
    }

    /**
     * 采样本楔形覆盖到的所有方块位置（世界空间，已去重）——方块破坏用。
     *
     * 沿前进轴从顶点一路步进到射程末端；每个距离处的刀刃半宽随距离增长
     * （半宽 = 距离 × tan(半角)），在该半宽内沿延展轴铺满采样，薄轴只取 ±半薄。
     * 这样方块破坏与实体切口共用同一个楔形：近处窄、远处宽，且 1 格薄。
     *
     * @param 射程 沿前进轴的破坏长度（格）
     * @return 覆盖到的方块位置集合（已去重）
     */
    public Set<BlockPos> 采样覆盖方块(double 射程) {
        Set<BlockPos> 方块集合 = new HashSet<>();

        // 步长 < 1 格，保证连续不漏方块。
        final double 步长 = 0.5;

        for (double f = 0.0; f <= 射程; f += 步长) {
            double 半宽 = 半宽于距离(Math.max(0.01, f));
            for (double e = -半宽; e <= 半宽; e += 步长) {
                for (double t = -半薄; t <= 半薄; t += 步长) {
                    Vec3 点 = 起点
                            .add(前进轴.scale(f))
                            .add(延展轴.scale(e))
                            .add(薄轴.scale(t));
                    方块集合.add(BlockPos.containing(点));
                }
            }
        }

        return 方块集合;
    }

    // ==================== Getter ====================

    public Vec3 获取起点() {
        return 起点;
    }

    public Vec3 获取延展轴() {
        return 延展轴;
    }

    public Vec3 获取前进轴() {
        return 前进轴;
    }

    public Vec3 获取薄轴() {
        return 薄轴;
    }

    public double 获取半角() {
        return 半角;
    }

    public double 获取半前进() {
        return 半前进;
    }

    public double 获取半薄() {
        return 半薄;
    }
}
