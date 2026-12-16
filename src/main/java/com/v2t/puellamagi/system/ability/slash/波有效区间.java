// 文件路径: src/main/java/com/v2t/puellamagi/system/slash/波有效区间.java

package com.v2t.puellamagi.system.ability.slash;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 波有效区间（斩击波的"当前还有效的横向区域"——唯一几何真相的动态部分）
 *
 * ★ 设计定位：这是单道斩击波"还剩哪几段有效"的一维记录 ★
 *
 * 背景与动机：
 * 斩击波是一道有横向宽度的剑气。飞行途中，某一段横向若撞到"切不断"的目标或墙体，
 * 那一段就应当永久失效（被挖洞），其余段继续有效。此后这道波的一切派生行为——
 * 伤害、切口裁切、特效显示——全部只看本对象描述的"当前有效区域"：
 * - 有效段内：正常切断/伤害/显示。
 * - 被挖掉的洞段：不切、不伤害、不显示（全自动，无需任何特例判断）。
 *
 * 坐标系约定：
 * - 这是沿"切割横向"方向的一维坐标，单位是【角度比例】r∈[-1,1]（与距离无关）。
 * - 原点 0 = 波的横向中心线；区间以 [左, 右] 表示，左<右。
 * - 初始为单个完整区间 [-1, +1]；挖洞后可分裂为多个不相交区间。
 *
 * 为什么用一维区间集合而非二维/三维：
 * 斩击波的"分段拦截"本质只发生在横向（左右），纵向（厚度）与竖向（高度）始终完整。
 * 用一维区间表达，最简单、最易求交、最易序列化，且足以驱动所有派生行为。
 */
public final class 波有效区间 {

    /**
     * 当前有效的横向区间列表（升序、互不重叠）。
     * 每个元素是长度为2的 double：[左端, 右端]。
     * 空列表 = 整道波已完全失效。
     */
    private final List<double[]> 区间列表 = new ArrayList<>();

    /**
     * 构造一个完整区间 [-半宽, +半宽]。
     *
     * @param 半宽 波的横向半宽（格，必须为正）
     */
    public 波有效区间(double 半宽) {
        double h = Math.abs(半宽);
        区间列表.add(new double[]{-h, h});
    }

    /** 私有空构造，供反序列化使用。 */
    private 波有效区间() {
    }

    // ==================== 核心操作 ====================

    /**
     * 从有效区域中挖掉一段（撞到切不断的目标/墙时调用）。
     *
     * 对每个现存区间，减去 [洞左, 洞右]：
     * - 完全被洞覆盖 → 整段移除。
     * - 洞在区间中间 → 分裂为左右两段。
     * - 洞与区间一端相交 → 缩短该端。
     * - 洞与区间不相交 → 保持不变。
     *
     * @param 洞左 要挖掉区域的左端（横向坐标）
     * @param 洞右 要挖掉区域的右端（横向坐标）
     */
    public void 挖洞(double 洞左, double 洞右) {
        if (洞左 > 洞右) {
            double t = 洞左;
            洞左 = 洞右;
            洞右 = t;
        }

        List<double[]> 新列表 = new ArrayList<>();
        for (double[] 段 : 区间列表) {
            double 左 = 段[0];
            double 右 = 段[1];

            // 洞与本段不相交：原样保留。
            if (洞右 <= 左 || 洞左 >= 右) {
                新列表.add(段);
                continue;
            }

            // 洞左侧若有残留有效段 [左, 洞左]。
            if (洞左 > 左) {
                新列表.add(new double[]{左, 洞左});
            }
            // 洞右侧若有残留有效段 [洞右, 右]。
            if (洞右 < 右) {
                新列表.add(new double[]{洞右, 右});
            }
            // 否则本段被洞完全吞没，不加入任何残留。
        }

        区间列表.clear();
        区间列表.addAll(新列表);
    }

    /**
     * 求本有效区域与给定横向范围 [范围左, 范围右] 的交集，返回交集的总左右包络。
     *
     * 用途：命中结算时，把"波的有效区域"与"目标的横向占位"求交，
     * 得到该目标实际被切到的横向范围，作为切口包围盒的横向尺寸来源。
     *
     * 注意：返回的是交集的最小包络 [min, max]（可能跨越洞），
     * 调用方据此构造切口盒。若需要精确逐段，请用 {@link #获取有效段()} 自行处理。
     *
     * @param 范围左 目标横向范围左端
     * @param 范围右 目标横向范围右端
     * @return 长度2数组 [交集左, 交集右]；若完全无交集返回 null
     */
    public double[] 求交包络(double 范围左, double 范围右) {
        if (范围左 > 范围右) {
            double t = 范围左;
            范围左 = 范围右;
            范围右 = t;
        }

        double 交左 = Double.POSITIVE_INFINITY;
        double 交右 = Double.NEGATIVE_INFINITY;
        boolean 有交 = false;

        for (double[] 段 : 区间列表) {
            double 左 = Math.max(段[0], 范围左);
            double 右 = Math.min(段[1], 范围右);
            if (左 < 右) {
                有交 = true;
                if (左 < 交左) 交左 = 左;
                if (右 > 交右) 交右 = 右;
            }
        }

        return 有交 ? new double[]{交左, 交右} : null;
    }

    /**
     * 判断给定横向坐标点是否落在有效区域内。
     *
     * @param 横向坐标 待判定的一维横向坐标
     * @return true=有效（该处仍参与切断/伤害/显示）
     */
    public boolean 是否有效(double 横向坐标) {
        for (double[] 段 : 区间列表) {
            if (横向坐标 >= 段[0] && 横向坐标 <= 段[1]) {
                return true;
            }
        }
        return false;
    }

    // ==================== 查询 ====================

    /**
     * 是否已完全失效（无任何有效段）。波应在此时停止飞行并移除。
     *
     * @return true=整道波失效
     */
    public boolean 是否全空() {
        return 区间列表.isEmpty();
    }

    /**
     * 获取所有有效段（只读视图）。
     * 每个元素为 [左, 右]。供渲染端按段绘制连续刀光（洞段自然不绘制）。
     *
     * @return 不可变的有效段列表
     */
    public List<double[]> 获取有效段() {
        return Collections.unmodifiableList(区间列表);
    }

    /**
     * 当前有效段数量（调试/护栏用）。
     */
    public int 段数() {
        return 区间列表.size();
    }

    // ==================== 网络序列化 ====================

    /**
     * 写入网络缓冲区（同步给客户端用于刀光绘制与切口派生）。
     */
    public void 写入(FriendlyByteBuf buf) {
        buf.writeVarInt(区间列表.size());
        for (double[] 段 : 区间列表) {
            buf.writeDouble(段[0]);
            buf.writeDouble(段[1]);
        }
    }

    /**
     * 从网络缓冲区读取重建。
     */
    public static 波有效区间 读取(FriendlyByteBuf buf) {
        波有效区间 结果 = new 波有效区间();
        int 数量 = buf.readVarInt();
        for (int i = 0; i < 数量; i++) {
            double 左 = buf.readDouble();
            double 右 = buf.readDouble();
            结果.区间列表.add(new double[]{左, 右});
        }
        return 结果;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("波有效区间[");
        for (int i = 0; i < 区间列表.size(); i++) {
            double[] 段 = 区间列表.get(i);
            if (i > 0) sb.append(", ");
            sb.append(String.format("[%.2f,%.2f]", 段[0], 段[1]));
        }
        sb.append("]");
        return sb.toString();
    }
}
