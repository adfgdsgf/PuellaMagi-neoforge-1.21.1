// 文件路径: src/main/java/com/v2t/puellamagi/api/destruction/破坏意图.java

package com.v2t.puellamagi.api.destruction;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 破坏意图（BreakIntent）——通用肢体破坏系统的唯一输入
 *
 * 这是「通用肢体破坏」与「触发器」之间的解耦契约。任何触发器（斩击、未来的爆炸/子弹等）
 * 想让一个生物产生肢体破坏，都只需构造一个本对象，提交给破坏服务即可。
 * 通用模块完全不认识「斩击」——它只认识本意图描述的纯几何事实 + 一个触发源标签。
 *
 * 坐标系约定：
 * - 平面点、平面法线、覆盖范围全部为【世界空间】。
 *   通用模块在「命中那一刻」把它换算到各部件本地空间后只切一次、永久存储，
 *   之后渲染只搬不切（见 plans/通用肢体破坏系统-重建设计.md）。
 *
 * 几何语义：
 * - 世界平面点 + 世界平面法线 定义一个无限切割平面，法线正方向 = 保留侧。
 * - 世界覆盖范围 限定这次破坏「实际扫到」的立体区域：只有落在范围内的几何才被切，
 *   范围外原样保留（"扫到哪才切到哪"）。初版用轴对齐盒 AABB，后续可升级为更贴合的形状。
 *
 * 不可变值对象：构造后内容固定，可安全跨方法/跨层传递。
 *
 * @param 目标       被破坏的生物
 * @param 世界平面点 切割平面上一点（世界空间）
 * @param 世界平面法线 切割平面法线（世界空间，正方向=保留侧；构造方应保证已归一化）
 * @param 世界覆盖范围 这次破坏实际扫到的立体区域（世界空间轴对齐盒）
 * @param 触发源     触发来源标签（如 "slash"），仅作元数据/调试用，通用逻辑不据此分支
 */
public record 破坏意图(
        LivingEntity 目标,
        Vec3 世界平面点,
        Vec3 世界平面法线,
        AABB 世界覆盖范围,
        String 触发源
) {

    @Override
    public String toString() {
        // 覆盖默认 toString：避免把整个 LivingEntity 打印出来，只输出关键几何与标识。
        return String.format(
                "破坏意图[触发源=%s, 目标=%s, 平面点=(%.2f,%.2f,%.2f), 法线=(%.2f,%.2f,%.2f), 覆盖=%s]",
                触发源,
                目标 != null ? 目标.getName().getString() : "null",
                世界平面点.x, 世界平面点.y, 世界平面点.z,
                世界平面法线.x, 世界平面法线.y, 世界平面法线.z,
                世界覆盖范围);
    }
}
