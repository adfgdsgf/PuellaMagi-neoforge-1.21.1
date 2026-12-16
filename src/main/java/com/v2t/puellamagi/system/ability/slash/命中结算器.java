// 文件路径: src/main/java/com/v2t/puellamagi/system/slash/命中结算器.java

package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.api.destruction.破坏意图;
import com.v2t.puellamagi.system.destruction.破坏服务;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 命中结算器（斩击 → 通用肢体破坏系统的触发器适配层）
 *
 * 重建后职责极度收敛：斩击只是众多触发器之一，本类唯一工作是把
 * 「斩击波接触到目标的那一刻」翻译成通用的 {@link 破坏意图}（世界空间，
 * 不含任何斩切语义），提交给 {@link 破坏服务}。之后的门控、世界→本地换算、
 * 写残缺能力、同步客户端，全部由破坏服务内部完成——本类对此一无所知。
 *
 * 这正是「斩击只是诱发器」的落地：通用模块不认识"斩击"，斩击也不认识
 * "残缺数据怎么存"。两边只通过 破坏意图 这一个数据契约通信（零硬编码）。
 */
public final class 命中结算器 {
    private 命中结算器() {}

    /**
     * 结算一次命中：把斩击命中翻译成破坏意图并提交。
     *
     * @param 波   命中的斩击波（提供世界空间几何快照）
     * @param 目标 被命中的生物
     * @return 是否放行斩击波穿透。当前恒为 true（穿透）；
     *         未来接入 I切断条件 后改为返回"条件是否满足"，
     *         切不断的目标自然拦下斩击波——本类调用方无需改动（零硬编码）。
     */
    public static boolean 结算(斩击波实体 波, LivingEntity 目标) {
        // 切口横向范围 = 波的有效区间 ∩ 目标横向占位（斩击自身几何，与破坏系统无关）。
        // 交集为空（目标完全落在被挖洞的横向段里）→ 这次没扫到实体，直接放行穿透。
        double[] 有效横向 = 波.求目标有效横向(目标);
        if (有效横向 == null) {
            return true;
        }

        // 翻译成通用破坏意图（世界空间）。意图为空 = 刀刃实际没扫到身体（覆盖盒与身体盒无交集）。
        破坏意图 意图 = 构造破坏意图(波, 目标, 有效横向);
        if (意图 == null) {
            return true; // 未扫到身体：不伤害、不切割（伤害与切割共用同一几何判据，单一真相）。
        }

        // 命中即结算斩击伤害：走标准伤害管线（减伤/无敌帧/受击反馈全部生效）。
        if (波.getOwner() instanceof LivingEntity 攻击者 && 目标.isAlive()) {
            目标.hurt(斩击伤害类型.创建(目标.level(), 攻击者), 波.获取伤害());
        }

        破坏服务.提交(意图);

        // 当前恒返回穿透。未来由 I切断条件 决定是否拦下，调用方逻辑不变。
        return true;
    }

    /**
     * 把一次斩击命中包装成通用「破坏意图」（世界空间几何）。
     *
     * 世界覆盖范围取斩击体积的目标覆盖角点 AABB（这次破坏实际扫到的立体区域），
     * 平面点/法线取波的世界空间切割平面。这些都是斩击自己的几何，不含破坏系统语义。
     *
     * @param 波       命中的斩击波（提供世界空间几何）
     * @param 目标     被命中生物
     * @param 有效横向 [延展左, 延展右]（波中心为原点，来自有效区间∩目标占位）
     * @return 世界空间的破坏意图；切口盒与目标身体无交集时返回 null（这次扫掠没扫到身体）
     */
    private static 破坏意图 构造破坏意图(斩击波实体 波, LivingEntity 目标, double[] 有效横向) {
        斩击体积 体积 = 波.获取体积();

        // 覆盖盒几何的全部真相在 斩击体积.目标覆盖角点（分轴锚定：延展按楔形宽度、
        // 薄轴锚刀面平面、前进轴锚目标中心），本类只做"取角点 → 包盒 → 与身体求交"。
        Vec3 目标中心 = 目标.getBoundingBox().getCenter();
        Vec3 平面点 = 体积.投影到刀面(波.获取平面点世界(), 目标中心);
        List<Vec3> 世界角点 = 体积.目标覆盖角点(目标中心, 平面点, 有效横向[0], 有效横向[1],
                目标.getBoundingBox());

        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (Vec3 角 : 世界角点) {
            minX = Math.min(minX, 角.x);
            minY = Math.min(minY, 角.y);
            minZ = Math.min(minZ, 角.z);
            maxX = Math.max(maxX, 角.x);
            maxY = Math.max(maxY, 角.y);
            maxZ = Math.max(maxZ, 角.z);
        }
        AABB 切口盒 = new AABB(minX, minY, minZ, maxX, maxY, maxZ);

        // 覆盖范围收窄到目标身体盒（薄片按分轴锚定展开，交集通常就是薄片本身）。
        AABB 实际覆盖 = 切口盒.intersect(目标.getBoundingBox());
        if (实际覆盖.minX > 实际覆盖.maxX
                || 实际覆盖.minY > 实际覆盖.maxY
                || 实际覆盖.minZ > 实际覆盖.maxZ) {
            return null;
        }

        return new 破坏意图(
                目标,
                平面点,
                体积.获取薄轴(),
                实际覆盖,
                "slash");
    }
}
