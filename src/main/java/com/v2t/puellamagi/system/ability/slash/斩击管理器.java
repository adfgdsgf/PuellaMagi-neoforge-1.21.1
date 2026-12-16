// 文件路径: src/main/java/com/v2t/puellamagi/system/slash/斩击管理器.java

package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.PuellaMagi;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/**
 * 斩击管理器（服务端入口协调器）
 *
 * 职责：
 * 1. 接收客户端的斩击请求
 * 2. 计算伤害（基于玩家attack_damage，自适应整合包数值）
 * 3. 构建扇面参数
 * 4. 调度各子处理器：
 *    - 扇面检测器：几何检测命中实体和方块
 *    - 斩击伤害处理器：伤害 → 部位检测 → 切断判定 → 切断响应
 *    - 方块切断处理器：方块硬度检查 → 破坏
 * 5. 生成粒子效果
 *
 * 本类不包含检测/伤害/破坏的具体逻辑
 * 具体逻辑分布在各子处理器中
 *
 * @see 扇面检测器
 * @see 斩击伤害处理器
 * @see 方块切断处理器
 */
public final class 斩击管理器 {
    private 斩击管理器() {}

    // ==================== 可配置参数 ====================

    /** 解（远程斩击）的伤害倍率 */
    private static final float 解伤害倍率 = 1.5f;

    /** 解的射程（格） */
    private static final float 解射程 = 64.0f;

    /** 切面厚度（垂直于切割方向的固定厚度，方块破坏仍复用） */
    private static final float 切面厚度 = 2.0f;

    /** 斩击波飞行速度（格/tick），决策5：写死常量，不随甩动快慢变化 */
    private static final double 斩击波速度 = 2.0;

    /**
     * 斩击波薄刃半厚（格）：垂直于刀刃面的方向恒为薄片，半厚 0.5 = 1 格厚。
     * 这是"无论横划竖划都是薄片"的厚度来源，不随划线大小变化。
     */
    private static final double 斩击波半厚 = 0.5;

    /**
     * 斩击波穿身半纵深（格）：沿前进轴的半深度，让薄片刀刃能贯穿目标身体完成切断。
     * 半纵深 0.5 = 1 格深，取一格余量即可（不随划线大小变化）。
     */
    private static final double 斩击波穿身半纵深 = 0.5;

    // ==================== 公共API ====================

    /**
     * 处理客户端发来的斩击请求
     * 在服务端执行
     *
     * 方向使用客户端发来的"甩动起止中点方向"
     * 甩动起点和终点的中间位置方向更符合直觉：
     * 面朝前方→向右甩→斩击飞向右前方
     *
     * @param player 发起斩击的玩家
     * @param 方向 发射方向（客户端计算的起止中点方向，已归一化）
     * @param 切割角度 切割面角度（弧度）
     * @param 划线角度 玩家划线张开的总角度（度），决定斩击楔形张开多大
     */
    public static void 处理斩击请求(ServerPlayer player, Vec3 方向, float 切割角度, float 划线角度) {
        if (player == null || player.level() == null) return;

        // 计算伤害（基于玩家attack_damage属性，自适应整合包数值）
        float 基础攻击力 = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float 最终伤害 = 基础攻击力 * 解伤害倍率;

        PuellaMagi.LOGGER.debug("斩击请求：玩家={}, 攻击力={}, 最终伤害={}, 方向={}",
                player.getName().getString(),
                String.format("%.1f", 基础攻击力),
                String.format("%.1f", 最终伤害),
                方向);


        // 构建扇面参数（从划线数据计算斩击三轴方向，方块破坏与斩击波几何均复用同一组方向）
        扇面检测器.扇面参数 扇面 = 扇面检测器.构建参数(
                player.getEyePosition(), 方向, 切割角度, 划线角度, 解射程, 切面厚度);

        // 执行斩击流程
        执行斩击(player, 扇面, 最终伤害, 划线角度);
    }

    // ==================== 核心流程 ====================

    /**
     * 执行斩击：生成飞行斩击波（实体判定） → 方块破坏
     *
     * 实体的命中/切断不在发包瞬间全程结算，而是生成一个 {@link 斩击波实体}
     * 沿方向飞行，飞到目标那一刻才由命中结算器处理（飞到才切、切口焊死、砍头即停）。
     * 斩击波的视觉特效由后续的"统一刀光视觉"实现，此处不再生成临时粒子。
     *
     * @param player   攻击者
     * @param 扇面     扇面参数（方块破坏复用）
     * @param 伤害     计算好的最终伤害（命中结算阶段使用，留待切断条件系统接入）
     * @param 划线角度 玩家划线张开的总角度（度），决定斩击楔形张开多大
     */
    private static void 执行斩击(ServerPlayer player, 扇面检测器.扇面参数 扇面,
                                  float 伤害, float 划线角度) {
        ServerLevel level = player.serverLevel();

        // 构造斩击的唯一几何真相（角度楔形），波与方块破坏共用同一份体积。
        斩击体积 体积 = 构造体积(扇面, 划线角度);

        // 1. 生成飞行斩击波（实体判定改由飞行波 + 命中结算器接管；伤害随波携带，命中时结算）
        生成斩击波(level, player, 扇面, 体积, 伤害);

        // 2. 方块检测 + 破坏：直接问体积要覆盖的方块（楔形薄片，随距离张开、1 格薄）。
        //    不再走旧扇面棱形 + 三层厚度，方块破坏与实体切口几何统一。
        Set<BlockPos> 路径方块 = 体积.采样覆盖方块(解射程);
        方块切断处理器.处理(level, player, 路径方块, 扇面.起点);
    }

    /**
     * 构造斩击的唯一几何真相（角度楔形）。楔形顶点在玩家眼睛，沿前进轴张开"划线角度"。
     * 三条轴取自扇面：
     * - 延展轴 = 切割横向：刀刃随划线方向铺开（横划=水平、竖划=竖直）。
     * - 前进轴 = 飞行方向：楔形从眼睛沿此轴张开，也是穿身纵深方向。
     * - 薄轴   = 切割纵向（=切割平面法线）：刀刃"薄"的唯一方向。
     *
     * 半角 = 划线角度（玩家划线张开的全角，度）的一半，转弧度。无任何拍脑袋系数：
     * 刀刃在任意距离 d 处的半宽 = d × tan(半角)，恒等于玩家屏幕上划的那个角度，
     * 近大远小被自然抵消（严格所见即所得）。
     */
    private static 斩击体积 构造体积(扇面检测器.扇面参数 扇面, float 划线角度) {
        double 半角 = Math.toRadians(划线角度 / 2.0);
        return new 斩击体积(
                扇面.起点,            // 楔形顶点：玩家眼睛
                扇面.切割横向,        // 延展轴：随划线方向
                扇面.方向,            // 前进轴：往前飞 / 楔形张开方向
                扇面.切割纵向,        // 薄轴：切割平面法线，薄的唯一方向
                半角,
                斩击波穿身半纵深,
                斩击波半厚);
    }

    /**
     * 生成飞行斩击波——单道薄片波，携带"波有效区间"。
     *
     * 条件穿透的"部分消失"语义（单波方案）：
     * 一道薄片斩击撞到"切不断"的硬目标或墙体时，斩击波只把被挡住的那一段延展
     * 从自身的 {@link 波有效区间} 里挖掉，其余延展段继续有效飞行。
     * 伤害、切口裁切、特效全部派生自"当前有效区间"，"被挡部分消失、其余穿透"
     * 天然成立，无需把波拆成多条实体（避免视觉上裂成多道平行刀光），
     * 也无需在波内部写任何分段特例（零硬编码）。
     *
     * 几何已由 {@link #构造体积} 统一构造好传入（波与方块破坏共用），
     * 之后命中、切口、撞墙、特效全部向体积查询。速度写死常量；射程为解射程。
     */
    private static void 生成斩击波(ServerLevel level, ServerPlayer player,
                                    扇面检测器.扇面参数 扇面, 斩击体积 体积, float 伤害) {
        斩击波实体 波 = new 斩击波实体(level, player, 扇面.起点, 体积, 斩击波速度, 解射程, 伤害);
        level.addFreshEntity(波);

        PuellaMagi.LOGGER.debug("生成斩击波：玩家={}, 起点={}, 前进轴={}, 半角(度)={}, 速度={}",
                player.getName().getString(), 扇面.起点, 扇面.方向,
                String.format("%.1f", Math.toDegrees(体积.获取半角())), 斩击波速度);
    }

}
