// 文件路径: src/main/java/com/v2t/puellamagi/system/destruction/破坏服务.java

package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.destruction.残缺数据;
import com.v2t.puellamagi.api.destruction.破坏切面;
import com.v2t.puellamagi.api.destruction.破坏意图;
import com.v2t.puellamagi.api.destruction.精简部位档案;
import com.v2t.puellamagi.core.network.packets.s2c.残缺数据同步包;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.foundation.physics.分离运动;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 破坏服务（DestructionService）——通用肢体破坏系统的唯一对外入口
 *
 * 任何触发器（斩击、未来的爆炸/子弹等）想让一个生物产生肢体破坏，
 * 都只需构造一个 {@link 破坏意图} 调用 {@link #提交(破坏意图)}。本服务完全不认识「斩击」。
 *
 * 职责（服务端权威，端划分铁律见设计§3）：
 * 1. 通用支持：所有 LivingEntity 默认支持肢体破坏（兼容任意 mod 的任意身体结构，
 *    不依赖部位登记表）。{@link 精简部位档案} 降级为可选覆盖层（未来自定义锚点/黑名单）。
 * 2. 世界 → 本地换算：把意图里的世界刀面（点+法线+覆盖盒）换算到目标【实体本地空间】
 *    （原点=脚底，坐标轴随 bodyYaw），生成一个 {@link 破坏切面}。
 *    —— 纯数学，服务端能做。【服务端没有模型顶点，不做任何裁剪】。
 * 3. 法线定向（消镜像）：统一让保留侧含实体身体中心（碰撞箱中心，本地空间 (0, 身高/2, 0)），
 *    与触发器法线的任意朝向解耦——同一条刀路正反划，留哪侧不再镜像翻转。
 * 4. 写入目标的残缺能力（持久化唯一真相）。
 * 5. 同步给跟踪客户端，由客户端收到切面后切一次、存定型网格、渲染只搬（步骤4）。
 *
 * 后果判定（致死/活动限制）由独立的 部位后果判定 承担（步骤5），与本服务解耦：
 * 本服务只产出「破坏的几何事实」，活不活动由受伤程度涌现（掉落与致死各司其职）。
 */
public final class 破坏服务 {
    private 破坏服务() {}

    /** 破坏标识发号（cutId 持久化、跨会话唯一——见 {@link 破坏世界数据}）。 */
    private static int 发号(net.minecraft.server.level.ServerLevel level) {
        return 破坏世界数据.获取(level).发号();
    }

    /**
     * 提交一次破坏意图（触发器调用的唯一入口）。
     *
     * @param 意图 描述谁、从哪个世界平面切、覆盖什么范围、触发源是谁
     */
    public static void 提交(破坏意图 意图) {
        提交(意图, null);
    }

    static void 提交(破坏意图 意图, 分离运动 分离) {
        if (意图 == null) return;
        LivingEntity 目标 = 意图.目标();
        if (目标 == null) return;
        // 仅服务端权威处理：客户端不写数据，等同步包来。
        if (目标.level().isClientSide()) return;

        // —— 世界 → 本地换算（与旧系统同一套：平移到脚底为原点，绕 Y 逆旋转抵消 bodyYaw）——
        float bodyYaw = 目标.yBodyRot;
        Vec3 实体位置 = 目标.position();

        // 点：先平移到以脚底为原点，再逆旋转。
        Vec3 本地点 = 绕Y逆旋转(意图.世界平面点().subtract(实体位置), bodyYaw);
        // 法线：方向量，只逆旋转、不平移；再做长度归一化。
        Vec3 本地法线 = 绕Y逆旋转(意图.世界平面法线(), bodyYaw);
        double 法线长 = 本地法线.length();
        本地法线 = (法线长 > 1e-8) ? 本地法线.scale(1.0 / 法线长) : new Vec3(0, 1, 0);

        // —— 法线定向（消镜像）：保留侧恒含实体身体中心，划线方向反转不再翻转留哪侧 ——
        本地法线 = 定向法线朝身体中心(本地法线, 本地点, 目标);

        // 覆盖盒：8 个世界角点逐个换算到本地，取极值重建轴对齐本地盒。
        AABB 本地覆盖 = 世界盒转本地(意图.世界覆盖范围(), 实体位置, bodyYaw);

        int cutId = 发号((net.minecraft.server.level.ServerLevel) 目标.level());
        // 存储偏航 = 命中瞬间的身体偏航：切面焊死在"那一刻的身体朝向"上，客户端据此精确还原。
        破坏切面 切面 = new 破坏切面(本地点, 本地法线, 本地覆盖, cutId, 意图.触发源(), 目标.yBodyRot);

        写入并同步(目标, 切面, 分离);
    }

    /**
     * 直接提交一条【已在实体本地空间】的破坏切面。
     *
     * 跳过"世界→本地"换算，由调用方直接给出本地空间几何。用途：
     * - 诊断：注入完全确定的已知切面，排查 部件空间换算器 的变换链。
     * - 未来本就以本地空间描述破坏的触发器。
     * 仍走法线定向与长度归一化，写残缺能力并同步，与 {@link #提交(破坏意图)} 同一条落地路径。
     *
     * @param 目标     被破坏的生物
     * @param 本地点   切割平面上一点（实体本地空间，原点=脚底）
     * @param 本地法线 切割平面法线（实体本地空间，正方向=保留侧；内部做长度归一化）
     * @param 本地覆盖 破坏覆盖范围（实体本地空间轴对齐盒）
     * @param 触发源   来源标签（调试/触发器名）
     */
    public static void 提交本地切面(LivingEntity 目标, Vec3 本地点, Vec3 本地法线,
                                     AABB 本地覆盖, String 触发源) {
        if (目标 == null || 目标.level().isClientSide()) return;

        double 法线长 = 本地法线.length();
        Vec3 法线 = (法线长 > 1e-8) ? 本地法线.scale(1.0 / 法线长) : new Vec3(0, 1, 0);

        // —— 法线定向（消镜像）：与 提交(破坏意图) 同一条规则，保留侧恒含实体身体中心。
        //    诊断切面平面点取身高一半、恰过身体中心 → 有符号距离为 0 → 不翻转，
        //    三个诊断切面（horizontal/vertical/sagittal）语义保持原样。 ——
        法线 = 定向法线朝身体中心(法线, 本地点, 目标);

        int cutId = 发号((net.minecraft.server.level.ServerLevel) 目标.level());
        破坏切面 切面 = new 破坏切面(本地点, 法线, 本地覆盖, cutId, 触发源, 目标.yBodyRot);
        写入并同步(目标, 切面, null);
    }

    /**
     * 清除某生物的全部破坏，恢复完整模型（同步清空给跟踪客户端）。
     *
     * @param 目标 被恢复的生物
     */
    public static void 清除破坏(LivingEntity 目标) {
        if (目标 == null || 目标.level().isClientSide()) return;
        恢复快照(目标, new net.minecraft.nbt.CompoundTag());
        PuellaMagi.LOGGER.debug("[破坏服务·清除] 目标={}", 目标.getName().getString());
    }

    public static void 恢复快照(LivingEntity 目标, net.minecraft.nbt.CompoundTag snapshot) {
        if (目标.level().isClientSide()) return;
        var data = 目标.getData(ModCapabilities.残缺能力).获取残缺数据();
        data.从NBT读取(snapshot);
        网络工具.发送给追踪者和自己(目标, new 残缺数据同步包(目标.getId(), data));
    }

    /**
     * 写入残缺能力并整体快照同步给跟踪客户端（提交路径的统一落地处）。
     *
     * @param 目标 被破坏的生物
     * @param 切面 已在实体本地空间的破坏切面
     */
    private static void 写入并同步(LivingEntity 目标, 破坏切面 切面, 分离运动 分离) {
        var 能力 = 目标.getData(ModCapabilities.残缺能力);
        能力.添加破坏切面(切面);
        残缺数据 数据 = 能力.获取残缺数据();
        数据.记录运动(切面.cutId(), 分离 != null ? 分离 : new 分离运动(目标.getDeltaMovement(), Vec3.ZERO, Vec3.ZERO, null));
        // 服务端权威：每次变化整体推送一份快照，客户端整体覆盖（镜像一致）。
        网络工具.发送给追踪者(目标, new 残缺数据同步包(目标.getId(), 数据));
        PuellaMagi.LOGGER.debug("[破坏服务·写入] {}", 切面);
    }

    // ==================== 世界 → 本地 换算 ====================

    /**
     * 把一个世界空间轴对齐盒换算到实体本地空间（取 8 角点换算后的极值重建轴对齐盒）。
     *
     * @param 世界盒   世界空间 AABB
     * @param 实体位置 实体脚底世界坐标
     * @param bodyYaw  实体身体偏航角（度）
     * @return 实体本地空间的轴对齐盒
     */
    private static AABB 世界盒转本地(AABB 世界盒, Vec3 实体位置, float bodyYaw) {
        double[] xs = {世界盒.minX, 世界盒.maxX};
        double[] ys = {世界盒.minY, 世界盒.maxY};
        double[] zs = {世界盒.minZ, 世界盒.maxZ};

        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;

        for (double x : xs) {
            for (double y : ys) {
                for (double z : zs) {
                    Vec3 本地角 = 绕Y逆旋转(new Vec3(x, y, z).subtract(实体位置), bodyYaw);
                    minX = Math.min(minX, 本地角.x);
                    minY = Math.min(minY, 本地角.y);
                    minZ = Math.min(minZ, 本地角.z);
                    maxX = Math.max(maxX, 本地角.x);
                    maxY = Math.max(maxY, 本地角.y);
                    maxZ = Math.max(maxZ, 本地角.z);
                }
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * 把切割平面法线定向为"保留侧含实体身体中心"——消镜像的确定性规则（阶段1落地）。
     *
     * 为什么需要（通用破坏语义）：
     * 破坏切面约定"法线正方向 = 保留侧"，但触发器传来的法线方向是任意几何副产品
     * （斩击薄轴可朝任意方向），同一条刀路正反划会得到互为镜像的留哪侧。
     *
     * 做法（零硬编码，对任何触发器/任何生物/任何身体结构通用）：
     * 取实体碰撞箱中心在本地空间的近似点（水平居中、高度取身高一半），
     * 用有符号距离 dot(身体中心 - 平面点, 法线) 判定它在法线哪一侧：
     * - >= 0：身体中心已在保留侧，法线原样返回。
     * - <  0：身体中心落在丢弃侧，说明法线指反了，翻转法线。
     * 结果恒为"连着身体主体的那一侧保留、被切离的末端掉落"，与划线方向无关。
     * 平面恰过身体中心时（有符号距离≈0）保持原朝向——平局规则确定、可复现。
     *
     * @param 本地法线   待定向的本地空间法线（已长度归一化）
     * @param 本地平面点 本地空间平面上一点（原点=脚底）
     * @param 目标       被破坏的生物（用于取碰撞箱高度）
     * @return 定向后的本地法线（指向含身体中心侧）
     */
    private static Vec3 定向法线朝身体中心(Vec3 本地法线, Vec3 本地平面点, LivingEntity 目标) {
        // 本地空间身体中心近似点：水平居中（x=z=0），高度取碰撞箱高度一半。
        Vec3 本地身体中心 = new Vec3(0.0, 目标.getBbHeight() * 0.5, 0.0);
        double 有符号距离 = 本地身体中心.subtract(本地平面点).dot(本地法线);
        // 身体中心落在丢弃侧 → 法线指反了，翻转。
        if (有符号距离 < 0) {
            return 本地法线.scale(-1.0);
        }
        return 本地法线;
    }

    /**
     * 绕 Y 轴逆旋转一个向量，抵消实体的 bodyYaw 朝向（与旧 命中结算器.绕Y逆旋转 同式）。
     *
     * 把世界空间向量转入"实体朝向坐标系"，使切口数据随实体一起转身、永不漂移。
     * 渲染端会施加正向 bodyYaw 旋转转回世界方向。
     *
     * @param 向量    世界空间向量（点偏移或方向）
     * @param bodyYaw 实体身体偏航角（度）
     * @return 逆旋转后的本地向量
     */
    private static Vec3 绕Y逆旋转(Vec3 向量, float bodyYaw) {
        double 弧度 = Math.toRadians(bodyYaw);
        double cos = Math.cos(弧度);
        double sin = Math.sin(弧度);
        double x = 向量.x * cos - 向量.z * sin;
        double z = 向量.x * sin + 向量.z * cos;
        return new Vec3(x, 向量.y, z);
    }
}
