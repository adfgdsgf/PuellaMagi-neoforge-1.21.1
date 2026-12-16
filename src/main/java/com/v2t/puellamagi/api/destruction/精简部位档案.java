// 文件路径: src/main/java/com/v2t/puellamagi/api/destruction/精简部位档案.java

package com.v2t.puellamagi.api.destruction;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 精简部位档案——肢体破坏系统的【可选覆盖层】（不再是门控表）
 *
 * 角色变化（用户决策：兼容任意 mod 生物、不硬编码部位表）：
 * - 肢体破坏默认对【所有 LivingEntity】生效：切割几何不依赖本档案，
 *   保留侧由通用规则决定（{@code 破坏服务.定向法线朝身体中心}：含实体身体中心侧保留）。
 * - 本档案只保留纯几何的【部位框】登记能力，供需要特殊处理的少数实体覆盖：
 *   自定义锚点、后果判定的语义部位等。未登记 = 走通用规则，不会失去破坏能力。
 *
 * 部位框语义：每个语义部位一个相对脚底的 AABB，仅用于"定位"——
 * 判某模型部件落在哪个语义部位、刀面扫到了哪个部位。
 *
 * 不可变；注册集中在 mod 初始化（单线程），运行期只读，双端共享安全。
 */
public final class 精简部位档案 {

    /** EntityType → 该类型的部位框列表 */
    private static final Map<EntityType<?>, List<部位框>> 档案表 = new HashMap<>();

    private 精简部位档案() {}

    /**
     * 一个部位框——纯几何定位单元。
     *
     * @param 标识      语义部位标识（如 "head"/"body"，仅作调试/后果判定引用）
     * @param 相对碰撞箱 相对实体脚底的本地空间 AABB
     */
    public record 部位框(String 标识, AABB 相对碰撞箱) {
        /** 框中心（本地空间）。 */
        public net.minecraft.world.phys.Vec3 中心() {
            return 相对碰撞箱.getCenter();
        }
    }

    // ==================== 查询 ====================

    /** 查询某实体类型的部位框列表；未登记返回空 Optional（= 走通用规则）。 */
    public static Optional<List<部位框>> 查询(EntityType<?> entityType) {
        return Optional.ofNullable(档案表.get(entityType));
    }

    /** 是否已登记覆盖（未登记照常支持破坏，只是无自定义部位框）。 */
    public static boolean 是否已登记(EntityType<?> entityType) {
        return 档案表.containsKey(entityType);
    }

    // ==================== 注册 ====================

    /**
     * 登记一个实体类型的部位框列表（覆盖式，可选覆盖层入口）。
     *
     * @param entityType 实体类型
     * @param 部位框列表 该类型的部位框
     */
    public static void 注册(EntityType<?> entityType, List<部位框> 部位框列表) {
        档案表.put(entityType, List.copyOf(部位框列表));
    }
}
