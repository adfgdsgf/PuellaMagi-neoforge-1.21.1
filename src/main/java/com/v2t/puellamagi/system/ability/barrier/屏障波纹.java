// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/barrier/屏障波纹.java

package com.v2t.puellamagi.system.ability.barrier;

import com.v2t.puellamagi.core.config.力场护盾配置;
import com.v2t.puellamagi.core.network.packets.s2c.屏障波纹包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 屏障波纹的服务端发起端 —— 把"这里荡开一圈"告诉客户端。
 *
 * <h2>为什么单独一个类</h2>
 * 波纹会有多个发起场景（投射物被托住、悬停期间重播、将来别的屏障能力），
 * 而它们要送的东西完全一样：中心、法向、扩张半径。收敛在一处后，
 * "波纹多大由什么决定"只有一处口径，不会出现悬停一种算法、反弹另一种算法。
 *
 * <h2>为什么按追踪者分发</h2>
 * 波纹是<b>世界里的可见现象</b>（别人也该看到你的盾把箭托住了），
 * 与护盾受击脉冲的分发口径一致：追踪持有者的所有客户端 + 持有者本人。
 */
public final class 屏障波纹 {

    private 屏障波纹() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 悬停期间的波纹相对尺寸与浓度系数。
     *
     * <p>持续托住时的涟漪比"刚撞上"那一下更小、更淡：前者是"力场正扶着它"
     * 的低语，后者是"撞上了"的一声。若两者同样张扬，重播就会变成每隔一会儿
     * 炸一下，反而显得盾在抽搐。</p>
     */
    private static final float 悬停尺寸系数 = 0.7f;
    private static final float 悬停浓度系数 = 0.55f;

    /** 命中那一下的浓度（满值）。 */
    private static final float 命中浓度 = 1.0f;

    /**
     * 投射物被拦下那一刻的波纹。
     *
     * @param 持有者 屏障持有者（决定发给谁看）
     * @param 中心   接触点（世界坐标）
     * @param 法向   接触点处的盾面法向（单位向量）
     * @param 来袭物 用来换算涟漪大小；为 null 时按最小尺寸
     */
    public static void 命中(LivingEntity 持有者, Vec3 中心, Vec3 法向, Entity 来袭物) {
        发送(持有者, 中心, 法向, 求扩张半径(来袭物), 命中浓度);
    }

    /**
     * 悬停维持期间的重播波纹（比命中那一下更小更淡，见 {@link #悬停尺寸系数}）。
     */
    public static void 悬停维持(LivingEntity 持有者, Vec3 中心, Vec3 法向) {
        发送(持有者, 中心, 法向, 求扩张半径(null) * 悬停尺寸系数, 悬停浓度系数);
    }

    // ==================== 内部 ====================

    /**
     * 涟漪该扩到多大：由来袭物体的碰撞箱换算，与受击光斑的"核心格数"同源。
     *
     * <p>复用 {@link 力场护盾配置#求核心格数} 而不是另立一套尺寸模型：
     * 光斑与涟漪描述的是<b>同一次接触</b>，两者若各按各的公式算，
     * 就会出现"亮了一大片、波纹却只有一小圈"的割裂。</p>
     */
    private static float 求扩张半径(Entity 来袭物) {
        double 边长 = 0.0;
        if (来袭物 != null) {
            var 箱 = 来袭物.getBoundingBox();
            边长 = Math.max(箱.getXsize(), Math.max(箱.getYsize(), 箱.getZsize()));
        }
        double 格数 = 力场护盾配置.求核心格数(边长);

        // 格数 → 方块：一格约等于蜂巢单元的跨度，用球半径按频率摊开估算。
        // 不引入新的"每格多少米"配置项——那会与蜂巢密度成为两处真相。
        double 单元跨度 = 力场护盾配置.获取护盾半径()
                / Math.max(1, 力场护盾配置.获取蜂巢频率());
        return (float) Math.max(0.25, 格数 * 单元跨度 * 2.0);
    }

    private static void 发送(LivingEntity 持有者, Vec3 中心, Vec3 法向,
                             float 扩张半径, float 强度) {
        if (持有者 == null || 中心 == null || 法向 == null) {
            return;
        }
        if (持有者.level().isClientSide()) {
            return;
        }
        网络工具.发送给追踪者和自己(持有者, new 屏障波纹包(
                中心.x, 中心.y, 中心.z,
                (float) 法向.x, (float) 法向.y, (float) 法向.z,
                扩张半径, 强度));
    }
}
