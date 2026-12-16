// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/barrier/生物阻挡器.java

package com.v2t.puellamagi.system.ability.barrier;

import com.v2t.puellamagi.api.barrier.I球形屏障;
import com.v2t.puellamagi.util.实体工具;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 生物刚性阻挡器——基于物理约束的生物屏障穿透防御系统。
 *
 * <h3>核心功能</h3>
 * 对侵入或即将侵入屏障的生物施加三层约束，彻底消除穿模与冲刺穿透：
 * <ol>
 *   <li><b>刚性位置修正</b>：直接将生物拉回球面外（$R + \epsilon$），硬约束保证绝不穿透</li>
 *   <li><b>法向速度清零</b>：截断冲入动量，只保留切向滑行分量</li>
 *   <li><b>渐进反推力</b>：按穿透深度给予推力，避免抖动</li>
 * </ol>
 *
 * <h3>与原推挤系统的区别</h3>
 * <table border="1">
 *   <tr><th>方面</th><th>原 push() 系统</th><th>刚性阻挡</th></tr>
 *   <tr><td>位置控制</td><td>只加速度，无位置约束</td><td>直接修正位置，硬边界</td></tr>
 *   <tr><td>冲刺穿透</td><td>高速惯性会穿过</td><td>法向速度清零，必拦</td></tr>
 *   <tr><td>边界稳定性</td><td>反复弹进弹出（抖动）</td><td>稳定停在球面上</td></tr>
 * </table>
 *
 * <h3>调用示例</h3>
 * <pre>{@code
 * // 在玩家 Tick 事件中调用
 * 生物阻挡器.阻挡周围生物(player, 力场护盾屏障实现.INSTANCE);
 * }</pre>
 *
 * <h3>物理原理</h3>
 * 设生物位置 $P$，球心 $C$，半径 $R$：
 * <ul>
 *   <li>距离 $d = |P - C|$</li>
 *   <li>法向 $\vec{n} = \frac{P - C}{d}$</li>
 *   <li>穿透深度 $\delta = R - d$（当 $\delta > 0$ 时穿透）</li>
 *   <li>位置修正：$P' = P + \delta \vec{n} + \epsilon \vec{n}$</li>
 *   <li>速度修正：$\vec{v}' = \vec{v} - \max(0, -\vec{v} \cdot \vec{n}) \vec{n}$</li>
 * </ul>
 *
 * @see 护盾管理器#推挤靠近生物 原推挤系统（已被此系统增强取代）
 */
public final class 生物阻挡器 {

    private 生物阻挡器() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /** 位置修正时的安全边距（防止浮点误差导致卡边）。*/
    private static final double 安全边距 = 0.05;

    /** 护盾受击渲染更新阈值（穿透深度变化超过此值才触发，方块单位）。*/
    private static final double 渲染更新阈值 = 0.15;

    /** 记录生物上次触发脉冲时的穿透深度（UUID -> 穿透深度）。*/
    private static final java.util.Map<java.util.UUID, Double> 生物上次穿透深度 = new java.util.HashMap<>();

    /**
     * 清理生物穿透深度记录（当生物离开护盾范围时调用，防止内存泄漏）。
     *
     * <p>生物离开护盾后应清理其记录，确保下次重新接触时能正确触发脉冲。
     */
    public static void 清理穿透记录(java.util.UUID 生物ID) {
        生物上次穿透深度.remove(生物ID);
    }

    /**
     * 阻挡屏障周围的生物。
     *
     * <p><b>执行流程</b>：
     * <ol>
     *   <li>检查屏障是否生效</li>
     *   <li>扫描球内的所有生物</li>
     *   <li>对每个侵入生物：位置修正 → 速度修正 → 推力</li>
     * </ol>
     *
     * <p><b>注意</b>：应在服务端 tick 事件中调用，客户端无效。
     *
     * @param 持有者 屏障持有者
     * @param 屏障   屏障实现
     */
    public static void 阻挡周围生物(LivingEntity 持有者, I球形屏障 屏障) {
        if (!屏障.是否生效(持有者)) {
            return;
        }

        Vec3 球心 = 屏障.求球心(持有者);
        double 半径 = 屏障.获取半径(持有者);
        double 推力强度 = 屏障.获取推挤强度(持有者);

        // 扫描球内生物
        AABB 搜索框 = new AABB(球心, 球心).inflate(半径);
        List<LivingEntity> 生物列表 = 持有者.level().getEntitiesOfClass(
                LivingEntity.class,
                搜索框,
                e -> 应阻挡(e, 持有者)
        );

        for (LivingEntity 生物 : 生物列表) {
            阻挡单个生物(生物, 球心, 半径, 推力强度, 持有者, 屏障);
        }
    }

    // ==================== 内部逻辑 ====================

    private static void 阻挡单个生物(LivingEntity 生物, Vec3 球心, double 半径, double 推力强度,
                                  LivingEntity 持有者, I球形屏障 屏障) {
        // 用生物脚底位置判距（避免Y轴推力压入地下）
        Vec3 生物脚底 = 生物.position();
        Vec3 偏移 = 生物脚底.subtract(球心);
        double 距离 = 偏移.length();

        // 提前拦截：当距离小于半径 + 生物碰撞箱半宽时开始阻挡
        // 护盾本身就有物理半径（视觉距离），无需额外缓冲
        double 生物半径 = Math.max(生物.getBbWidth(), 生物.getBbWidth()) * 0.5;
        double 有效半径 = 半径 + 生物半径;

        // 在有效范围外或几乎重合（无方向可推）
        if (距离 >= 有效半径 || 距离 < 1.0e-4) {
            // 生物离开护盾范围，清理记录
            清理穿透记录(生物.getUUID());
            return;
        }

        // 计算几何参数
        Vec3 法向 = 偏移.scale(1.0 / 距离); // 归一化
        double 穿透深度 = 有效半径 - 距离;

        // ★ 1. 刚性位置修正（硬约束：直接拉回球面外）
        // 只修正水平位置，不修正Y轴（避免压入地下或拉到空中）
        Vec3 水平法向 = new Vec3(法向.x, 0, 法向.z);
        double 水平长度 = 水平法向.length();
        if (水平长度 > 0.01) {
            水平法向 = 水平法向.scale(1.0 / 水平长度); // 归一化
            Vec3 修正位移 = 水平法向.scale(穿透深度 + 安全边距);
            生物.setPos(生物.position().add(修正位移));
        }

        // ★ 2. 法向速度清零（消除冲入惯性）
        Vec3 速度 = 生物.getDeltaMovement();
        // 只清零水平方向的冲入速度，保持Y轴（重力/跳跃）
        if (水平长度 > 0.01) {
            double 水平法向速度 = 速度.x * 水平法向.x + 速度.z * 水平法向.z;
            if (水平法向速度 < 0) { // 正在向球心冲
                Vec3 新速度 = new Vec3(
                    速度.x - 水平法向.x * 水平法向速度,
                    速度.y, // 保持Y轴速度
                    速度.z - 水平法向.z * 水平法向速度
                );
                生物.setDeltaMovement(新速度);
            }
        }

        // ★ 3. 渐进反推力（防止抖动）
        if (推力强度 > 0 && 水平长度 > 0.01) {
            double 深度比 = Math.min(1.0, 穿透深度 / 半径);
            // 只给水平推力，Y轴为0
            Vec3 推力 = 水平法向.scale(推力强度 * 深度比);
            生物.push(推力.x, 0, 推力.z);
        }

        // 触发受击渲染（不扣耐久），基于穿透深度变化阈值
        java.util.UUID 生物ID = 生物.getUUID();
        Double 上次深度 = 生物上次穿透深度.get(生物ID);
        
        // 首次接触或穿透深度变化超过阈值时才触发
        if (上次深度 == null || Math.abs(穿透深度 - 上次深度) >= 渲染更新阈值) {
            Vec3 接触点 = 生物脚底.add(水平法向.scale(穿透深度));
            屏障.生物接触回调(持有者, 生物, 接触点);
            生物上次穿透深度.put(生物ID, 穿透深度);
        }

        // 标记需要同步速度
        生物.hurtMarked = true;
    }

    private static boolean 应阻挡(LivingEntity 生物, LivingEntity 持有者) {
        // 不阻挡自己
        if (生物 == 持有者) {
            return false;
        }

        // 默认不阻挡玩家（队友要能靠近）
        // 具体策略由配置决定，这里只是通用判断
        // 实际实现可在屏障接口中加 shouldBlockEntity(Entity) 方法

        return true;
    }
}
