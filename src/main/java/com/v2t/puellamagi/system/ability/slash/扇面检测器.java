// 文件路径: src/main/java/com/v2t/puellamagi/system/slash/扇面检测器.java

package com.v2t.puellamagi.system.ability.slash;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 扇面检测器
 *
 * 职责：纯几何计算——斩击路径检测
 * - 给定斩击参数（起点、方向、切割角度、甩动幅度、射程、厚度）
 * - 返回路径上的命中实体列表
 * - 返回路径上的方块位置列表
 *
 * 斩击路径形状：弯刀棱形
 * - 两端尖、中间宽（最宽处约1/4位置）
 * - 边缘弧线、整体微弯
 * - 实体检测和方块检测使用同一套棱形几何
 *
 * 不做任何伤害/破坏逻辑，只做检测
 * 所有参数从外部传入（由斩击管理器计算后传入），不重复计算
 */
public final class 扇面检测器 {
    private 扇面检测器() {}

    // ==================== 斩击参数 ====================

    /**
     * 斩击检测所需的全部参数
     * 由斩击管理器计算后打包传入
     */
    public static class 扇面参数 {
        public final Vec3 起点;
        public final Vec3 方向;
        public final Vec3 切割横向;
        public final Vec3 切割纵向;
        public final float 射程;
        public final float 切面厚度;
        public final float 切割角度;
        /** 原始甩动幅度（度），控制棱形宽度和弯曲 */
        public final float 甩动幅度;

        public 扇面参数(Vec3 起点, Vec3 方向, Vec3 切割横向, Vec3 切割纵向,
                       float 射程, float 切面厚度, float 切割角度,
                       float 甩动幅度) {
            this.起点 = 起点;
            this.方向 = 方向;
            this.切割横向 = 切割横向;
            this.切割纵向 = 切割纵向;
            this.射程 = 射程;
            this.切面厚度 = 切面厚度;
            this.切割角度 = 切割角度;
            this.甩动幅度 = 甩动幅度;
        }
    }

    // ==================== 实体检测 ====================

    /**
     * 检测斩击路径上的所有活着的LivingEntity（排除攻击者自己）
     *
     * 使用和方块检测相同的弯刀棱形几何：
     * - 近端窄 → 1/4处最宽 → 远端收窄
     * - 整体微弯
     * - 实体检测范围 = 方块破坏范围（同一套形状）
     *
     * @param level 世界实例
     * @param attacker 攻击者（排除自己）
     * @param 参数 扇面参数
     * @return 命中的实体列表
     */
    public static List<LivingEntity> 检测实体(ServerLevel level, Entity attacker, 扇面参数 参数) {
        // 构建AABB粗筛
        AABB 检测范围 = 构建粗筛AABB(参数);

        // 获取范围内的候选实体
        List<Entity> 候选实体 = level.getEntities(attacker, 检测范围,
                entity -> entity instanceof LivingEntity && entity != attacker && entity.isAlive());

        // 精确棱形路径判定
        List<LivingEntity> 命中列表 = new ArrayList<>();
        for (Entity entity : 候选实体) {
            if (是否在斩击路径上(参数, entity)) {
                命中列表.add((LivingEntity) entity);
            }
        }
        return 命中列表;
    }

    // ==================== 方块检测（弯刀棱形） ====================

    /**
     * 检测斩击路径上的方块（弯刀棱形形状）
     *
     * 破坏形状俯视图为细长棱形（透镜/眼睛形）：
     * - 近端（玩家位置）窄 → 前方不远处最宽 → 远端（64格）收窄为尖
     * - 边缘是弧线（正弦曲线），不是直线
     * - 整体微微向甩动方向弯曲
     * - 边缘带噪声，避免过于规整
     *
     * 和实体检测使用同一套棱形几何（同一个宽度函数和弯曲函数）
     *
     * @param 参数 扇面参数（包含甩动幅度）
     * @return 路径上的方块位置集合（已去重）
     */
    public static Set<BlockPos> 检测方块(扇面参数 参数) {
        Set<BlockPos> 方块集合 = new HashSet<>();

        // 棱形最大半宽：由甩动幅度决定，甩动越大棱形越宽
        float 最大半宽 = 计算最大半宽(参数.甩动幅度);

        // 弯曲系数：甩动越大弯曲越明显
        float 弯曲系数 = 计算弯曲系数(参数.甩动幅度);

        // 步进间距
        float 径向步长 = 0.8f;
        float 横向步长 = 0.8f;

        for (float dist = 0.5f; dist <= 参数.射程; dist += 径向步长) {
            // 归一化距离 t ∈ [0, 1]
            float t = dist / 参数.射程;

            // 棱形宽度 + 弯曲偏移
            float 当前半宽 = 最大半宽 * 计算棱形半宽(t);
            float 弯曲偏移 = 弯曲系数 * (float) Math.sin(Math.PI * t);

            // 太窄的地方跳过
            if (当前半宽 < 0.3f) continue;

            // 横向采样
            int 横向采样数 = Math.max(1, (int) Math.ceil(当前半宽 / 横向步长));

            for (int j = -横向采样数; j <= 横向采样数; j++) {
                float 横向偏移 = j * 横向步长;

                // 限制在当前半宽内（带少量容差）
                if (Math.abs(横向偏移) > 当前半宽 + 0.3f) continue;

                // 边缘比例
                float 边缘比例 = (当前半宽 > 0.01f) ? Math.abs(横向偏移) / 当前半宽 : 0f;

                // 基础检测点 = 起点 + 前进方向×距离 + 横向×(横向偏移+弯曲)
                Vec3 基础点 = 参数.起点
                        .add(参数.方向.scale(dist))
                        .add(参数.切割横向.scale(横向偏移 + 弯曲偏移));

                // 边缘噪声：让棱形边缘不规整
                if (边缘比例 > 0.65f) {
                    float 噪声 = 计算边缘噪声(基础点);
                    基础点 = 基础点.add(参数.切割横向.scale(噪声 * 1.0f));
                }

                // 厚度方向扩展
                for (int k = -1; k <= 1; k++) {
                    Vec3 检测点 = 基础点.add(参数.切割纵向.scale(k * 0.8));
                    方块集合.add(BlockPos.containing(检测点));
                }
            }
        }

        return 方块集合;
    }

    // ==================== 统一的棱形几何函数 ====================

    /**
     * 棱形宽度函数：sin(π × t^0.6)
     *
     * 实体检测和方块检测共用此函数
     *
     * 输入 t ∈ [0, 1]（归一化距离，0=玩家位置，1=最远端）
     * 返回 [0, 1] 的宽度比例
     *
     * t^0.6 让峰值（最宽处）偏向较小的t值（约1/4处）
     * 两端 t=0 和 t=1 时返回0（收成尖）
     *
     * @param t 归一化距离
     * @return 宽度比例 [0, 1]
     */
    static float 计算棱形半宽(float t) {
        if (t <= 0f || t >= 1f) return 0f;
        // 分段线性棱形（更极端的收窄）：
        // [0, 0.15]: 从0线性增长到1（快速展开，约10格内）
        // [0.15, 0.25]: 保持1.0（满宽区间，约7格）
        // [0.25, 0.65]: 从1线性衰减到0（快速收窄，约26格内）
        // [0.65, 1.0]: 保持0（远端尖端，无方块）
        //
        // 验证（甩动40度，最大半宽20格时）：
        // dist=5格(t=0.08): 0.53 → 10格宽
        // dist=10格(t=0.15): 1.0 → 20格宽
        // dist=16格(t=0.25): 1.0 → 20格宽 ← 满宽结束
        // dist=29格(t=0.45): 0.5 → 10格宽
        // dist=42格(t=0.65): 0 → 0格 ← 收窄完毕
        // dist=50格以后: 0 → 没有方块
        if (t < 0.15f) {
            return t / 0.15f;
        } else if (t < 0.25f) {
            return 1.0f;
        } else if (t < 0.65f) {
            return (0.65f - t) / 0.4f;
        } else {
            return 0f;
        }
    }

    /**
     * 计算棱形最大半宽
     * 由甩动幅度决定，甩动越大棱形越宽
     * 实体检测和方块检测共用
     *
     * @param 甩动幅度 甩动角度（度）
     * @return 最大半宽（格）
     */
    static float 计算最大半宽(float 甩动幅度) {
        // 最大半宽由甩动幅度直接决定，不限制
        // 甩动幅度（度数）× 0.5 = 半宽（格数）
        // 5度→2.5格, 20度→10格, 40度→20格, 80度→40格
        return Math.max(1.0f, 甩动幅度 * 0.5f);
    }

    /**
     * 计算弯曲系数
     * 甩动越大弯曲越明显
     * 实体检测和方块检测共用
     *
     * @param 甩动幅度 甩动角度（度）
     * @return 弯曲系数
     */
    static float 计算弯曲系数(float 甩动幅度) {
        // 弯曲也需要更明显
        return 甩动幅度 * 0.15f;
    }

    /**
     * 确定性伪随机边缘噪声
     *
     * 基于方块坐标生成 [-1, 1] 范围的噪声值
     * 同一个位置每次调用返回相同结果（确定性）
     * 用于让棱形边缘不规整，增加自然感
     *
     * @param pos 世界坐标
     * @return [-1, 1] 范围的噪声值
     */
    private static float 计算边缘噪声(Vec3 pos) {
        int x = (int) Math.floor(pos.x);
        int y = (int) Math.floor(pos.y);
        int z = (int) Math.floor(pos.z);
        int hash = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
        return ((hash & 0xFFFF) / 32768.0f) - 1.0f;
    }

    // ==================== 实体检测内部方法 ====================

    /**
     * 构建包围整个斩击区域的AABB（粗筛用）
     */
    private static AABB 构建粗筛AABB(扇面参数 参数) {
        Vec3 终点 = 参数.起点.add(参数.方向.scale(参数.射程));
        float 最大半宽 = 计算最大半宽(参数.甩动幅度);
        double 包围宽度 = Math.max(最大半宽 + 计算弯曲系数(参数.甩动幅度), 2.0);

        double minX = Math.min(参数.起点.x, 终点.x) - 包围宽度;
        double minY = Math.min(参数.起点.y, 终点.y) - 包围宽度;
        double minZ = Math.min(参数.起点.z, 终点.z) - 包围宽度;
        double maxX = Math.max(参数.起点.x, 终点.x) + 包围宽度;
        double maxY = Math.max(参数.起点.y, 终点.y) + 包围宽度;
        double maxZ = Math.max(参数.起点.z, 终点.z) + 包围宽度;

        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * 判断实体是否在弯刀棱形斩击路径上
     *
     * 使用和方块检测完全相同的几何：
     * - 棱形宽度函数 计算棱形半宽(t)
     * - 弯曲偏移
     * - 在切割纵向上厚度固定（薄刃）
     *
     * @param 参数 斩击参数
     * @param entity 待检测实体
     * @return 是否在路径上
     */
    private static boolean 是否在斩击路径上(扇面参数 参数, Entity entity) {
        Vec3 实体中心 = entity.position().add(0, entity.getBbHeight() / 2.0, 0);
        Vec3 到实体 = 实体中心.subtract(参数.起点);

        // 投影到前进方向上的距离
        double 投影距离 = 到实体.dot(参数.方向);
        if (投影距离 < 0 || 投影距离 > 参数.射程) return false;

        // 归一化距离
        float t = (float) (投影距离 / 参数.射程);

        // 该距离上的棱形半宽（与方块检测同一公式）
        float 最大半宽 = 计算最大半宽(参数.甩动幅度);
        float 该距离半宽 = 最大半宽 * 计算棱形半宽(t);

        // 该距离上的弯曲偏移
        float 弯曲系数 = 计算弯曲系数(参数.甩动幅度);
        float 弯曲偏移 = 弯曲系数 * (float) Math.sin(Math.PI * t);

        // 在切割横向上的偏移（减去弯曲偏移，因为棱形中心线弯了）
        double 原始横向偏移 = 到实体.dot(参数.切割横向);
        double 修正横向偏移 = Math.abs(原始横向偏移 - 弯曲偏移);

        // 在切割纵向上的偏移
        double 纵向偏移 = Math.abs(到实体.dot(参数.切割纵向));

        // 实体碰撞箱半径（取宽高中较大值的一半）
        float 实体半径 = Math.max(entity.getBbWidth(), entity.getBbHeight()) / 2.0f;

        // 横向判定：在棱形宽度内
        boolean 横向命中 = 修正横向偏移 <= 该距离半宽 + 实体半径;
        // 纵向判定：在固定厚度内
        boolean 纵向命中 = 纵向偏移 <= 参数.切面厚度 + 实体半径;

        return 横向命中 && 纵向命中;
    }

    // ==================== 工具方法 ====================

    /**
     * 根据方向和切割角度计算切割横向/纵向向量
     * 从斩击管理器的现有逻辑抽取
     *
     * @param 方向 斩击发射方向（归一化）
     * @param 切割角度 切割面角度（弧度）
     * @return [切割横向, 切割纵向] 两个归一化向量
     */
    public static Vec3[] 计算切割方向(Vec3 方向, float 切割角度) {
        Vec3 上方向 = new Vec3(0, 1, 0);
        if (Math.abs(方向.y) > 0.9) {
            上方向 = new Vec3(1, 0, 0);
        }
        Vec3 右向 = 方向.cross(上方向).normalize();
        Vec3 上向 = 右向.cross(方向).normalize();

        float cos切割 = (float) Math.cos(切割角度);
        float sin切割 = (float) Math.sin(切割角度);

        Vec3 切割横向 = 右向.scale(cos切割).add(上向.scale(sin切割)).normalize();
        Vec3 切割纵向 = 右向.scale(-sin切割).add(上向.scale(cos切割)).normalize();

        return new Vec3[]{切割横向, 切割纵向};
    }

    /**
     * 根据斩击参数构建完整的扇面参数
     *
     * @param 起点 玩家眼睛位置
     * @param 方向 发射方向（归一化）
     * @param 切割角度 切割面角度（弧度）
     * @param 甩动幅度 甩动角度偏移量（度）
     * @param 射程 最大射程
     * @param 切面厚度 切面固定厚度
     * @return 完整的扇面参数
     */
    public static 扇面参数 构建参数(Vec3 起点, Vec3 方向, float 切割角度,
                                    float 甩动幅度, float 射程, float 切面厚度) {
        Vec3[] 方向组 = 计算切割方向(方向, 切割角度);

        return new 扇面参数(起点, 方向, 方向组[0], 方向组[1],
                射程, 切面厚度, 切割角度, 甩动幅度);
    }
}
