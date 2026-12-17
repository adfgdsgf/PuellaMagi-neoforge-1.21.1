// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/barrier/投射物拦截器.java

package com.v2t.puellamagi.system.ability.barrier;

import com.v2t.puellamagi.api.barrier.I球形屏障;
import com.v2t.puellamagi.api.barrier.投射物拦截策略;
import com.v2t.puellamagi.core.config.力场护盾配置;
import com.v2t.puellamagi.foundation.geometry.射线球体相交;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 投射物物理拦截器——基于连续碰撞检测（CCD）的通用投射物拦截系统。
 *
 * <h3>核心功能</h3>
 * 每 tick 扫描屏障周围的投射物，检测其轨迹是否将穿过屏障球面：
 * <ul>
 *   <li><b>连续碰撞检测</b>：使用射线-球体相交算法，无论投射物速度多快都能精确捕获</li>
 *   <li><b>无位置回退</b>：在投射物 tick 执行前预判拦截，直接在交点处理，避免"已穿过再拉回"</li>
 *   <li><b>策略驱动</b>：根据屏障的 {@link I球形屏障#获取投射物策略()} 执行物理处理</li>
 * </ul>
 *
 * <h3>调用示例</h3>
 * <pre>{@code
 * // 在玩家 Tick 事件中调用
 * 投射物拦截器.拦截周围投射物(player, 力场护盾屏障实现.INSTANCE);
 * }</pre>
 *
 * <h3>性能考量</h3>
 * <ul>
 *   <li>检测范围：屏障半径 × 1.5（捕获高速接近的投射物）</li>
 *   <li>最大检测数：20 个/tick（超出按距离优先级筛选）</li>
 *   <li>拦截标记：防止同一投射物被多个屏障重复拦截</li>
 * </ul>
 */
public final class 投射物拦截器 {

    private 投射物拦截器() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /** 本 tick 已被拦截的投射物集合（防止重复处理）。*/
    private static final ThreadLocal<Set<UUID>> 本tick已拦截 = ThreadLocal.withInitial(HashSet::new);

    /** 每 tick 最多检测的投射物数量（性能保护）。*/
    private static final int 最大检测数量 = 20;

    /** CCD 检测扩展范围倍数（1.5 = 在 1.5 倍半径内搜索）。*/
    private static final double CCD检测扩展倍数 = 1.5;

    /**
     * 拦截屏障周围的投射物。
     *
     * <p><b>执行流程</b>：
     * <ol>
     *   <li>检查屏障是否生效</li>
     *   <li>扫描扩展范围内的所有投射物</li>
     *   <li>对每个投射物执行 CCD 检测（轨迹是否穿过球面）</li>
     *   <li>若将穿透：调用屏障回调 → 执行物理处理（反弹/销毁/静止）</li>
     * </ol>
     *
     * <p><b>注意</b>：应在服务端 tick 事件中调用，客户端无效。
     *
     * @param 持有者 屏障持有者
     * @param 屏障   屏障实现
     */
    public static void 拦截周围投射物(LivingEntity 持有者, I球形屏障 屏障) {
        if (!(持有者.level() instanceof ServerLevel level)) {
            return;
        }

        if (!屏障.是否生效(持有者)) {
            return;
        }

        Vec3 球心 = 屏障.求球心(持有者);
        double 半径 = 屏障.获取半径(持有者);
        double 检测半径 = 半径 * CCD检测扩展倍数;

        // 扫描投射物
        AABB 搜索框 = new AABB(球心, 球心).inflate(检测半径);
        List<Projectile> 投射物列表 = level.getEntitiesOfClass(
                Projectile.class,
                搜索框,
                p -> 应拦截(p, 持有者)
        );

        // 性能保护：按距离排序，只检测最近的 N 个
        if (投射物列表.size() > 最大检测数量) {
            投射物列表.sort((a, b) -> {
                double 距a = a.position().distanceToSqr(球心);
                double 距b = b.position().distanceToSqr(球心);
                return Double.compare(距a, 距b);
            });
            投射物列表 = 投射物列表.subList(0, 最大检测数量);
        }

        // CCD 检测与拦截
        for (Projectile 投射物 : 投射物列表) {
            检测并拦截投射物(投射物, 持有者, 屏障, 球心, 半径);
        }
    }

    /**
     * 清理本 tick 的拦截标记（应在 tick 结束时调用）。
     *
     * <p>Forge 的 TickEvent.ServerTickEvent.Phase.END 中调用。
     */
    public static void 清理本tick标记() {
        本tick已拦截.get().clear();
    }

    // ==================== 内部逻辑 ====================

    private static void 检测并拦截投射物(Projectile 投射物, LivingEntity 持有者,
                                       I球形屏障 屏障, Vec3 球心, double 半径) {
        UUID id = 投射物.getUUID();
        if (本tick已拦截.get().contains(id)) {
            return; // 已被其他屏障拦截
        }

        // 构建轨迹：上一帧位置 → 当前位置
        Vec3 当前位置 = 投射物.position();
        Vec3 速度 = 投射物.getDeltaMovement();
        Vec3 上一帧位置 = 当前位置.subtract(速度);

        // CCD 检测
        var 结果 = 射线球体相交.检测线段与球相交(上一帧位置, 当前位置, 球心, 半径);
        if (!结果.相交()) {
            return; // 不会穿透
        }

        // 同一发投射物对同一面盾只收一次耐久（见 拦截计费表）。
        //
        // 为什么必须分"首次/再次"：接触次数是几何决定的、可以任意多次
        // （悬停放行后又飘回、反弹撞墙弹回、玩家追着它走……），
        // 而耐久表达的是"还能扛多少<b>攻击</b>"。若每次接触都收费，
        // 一支箭就能把整面盾磨爆——那不是它打穿的，是被重复计费磨没的。
        if (!拦截计费表.是否已付(持有者, 投射物)) {
            // 首次：照常结算（扣耐久、判断崩解）
            boolean 拦截成功 = 屏障.投射物命中回调(持有者, 投射物, 结果.交点());
            if (!拦截成功) {
                return; // 屏障崩解，放行
            }
            拦截计费表.记账(持有者, 投射物);

            // 受击光斑只在首次亮：它表达的是"挨了一击"。
            // 再次接触是同一发的余波，跟着亮会让玩家误以为又被攻击了一次
            // （涟漪照样荡，见 执行拦截处理——那表达的是"这里正被顶住"）。
            // 必须在销毁前发，保证客户端收得到。
            if (持有者 instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                Vec3 来袭方向 = 结果.交点().subtract(球心).normalize();
                护盾同步器.发受击脉冲(serverPlayer, 来袭方向, 求投射物核心格数(投射物));
            }
        }

        // 标记已拦截
        本tick已拦截.get().add(id);

        // 按策略执行物理处理
        执行拦截处理(投射物, 持有者, 屏障, 结果);
    }

    /**
     * 三种策略的共同视觉语言是<b>同一圈涟漪</b>（见 {@link 屏障波纹}），区别只在物理处理：
     * 反弹改速度、销毁移实体、悬停登记托管。故涟漪在这里统一发一次，
     * 而不是每个分支各自决定要不要画——那样迟早会长出"有的策略有特效、有的没有"。
     */
    private static void 执行拦截处理(Projectile 投射物, LivingEntity 持有者,
                                  I球形屏障 屏障, 射线球体相交.相交结果 相交) {
        Vec3 交点 = 相交.交点();
        Vec3 法向 = 相交.球面法向();

        屏障波纹.命中(持有者, 交点, 法向, 投射物);

        switch (屏障.获取投射物策略(持有者)) {
            case 反弹 -> 反弹投射物(投射物, 交点, 法向);
            case 销毁 -> 投射物.discard();
            // 悬停不在这里给位置：钉到 CCD 入射交点会把高速投射物沿轨迹往回拽一截
            // （读起来正是"弹了一下"）。位置由登记表按球面壳约束求，见 悬停登记表.求壳面点。
            case 静止悬停 -> 悬停登记表.登记(投射物, 持有者, 屏障);
        }
    }

    private static void 反弹投射物(Projectile 投射物, Vec3 交点, Vec3 法向) {
        Vec3 入射 = 投射物.getDeltaMovement();

        // 反射公式：v' = v - 2(v·n)n
        double 法向分量 = 入射.dot(法向);
        Vec3 反射 = 入射.subtract(法向.scale(2.0 * 法向分量));

        // 能量损失（80% 保留）
        Vec3 新速度 = 反射.scale(0.8);

        // 设置位置与速度
        投射物.setPos(交点.add(法向.scale(0.05))); // 微偏移防卡边
        投射物.setDeltaMovement(新速度);
        投射物.hurtMarked = true;

        // 只留声音：视觉由涟漪负责（见 执行拦截处理）。
        // 原版粒子在这里试过，环拼不出来、只是一串马赛克方块。
        if (投射物.level() instanceof ServerLevel level) {
            level.playSound(null, 交点.x, 交点.y, 交点.z,
                    SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.6F, 1.2F);
        }
    }

    /** 根据投射物碰撞箱大小求核心格数 */
    private static float 求投射物核心格数(Projectile 投射物) {
        var 箱 = 投射物.getBoundingBox();
        double 最大边长 = Math.max(箱.getXsize(), Math.max(箱.getYsize(), 箱.getZsize()));
        return (float) 力场护盾配置.求核心格数(最大边长);
    }

    private static boolean 应拦截(Projectile 投射物, LivingEntity 持有者) {
        // 不拦截自己射出的
        if (投射物.getOwner() == 持有者) {
            return false;
        }

        // 不拦截已移除的
        if (投射物.isRemoved()) {
            return false;
        }

        // 已被托住的不再走 CCD：它的位置就贴在球面上，每 tick 都会判成"正在穿透"，
        // 于是每 tick 扣一次耐久、发一次脉冲——盾会被一支停着的箭凭空耗光。
        // 悬停期间的维持与释放由 悬停登记表 全权负责。
        if (悬停登记表.是否悬停中(投射物)) {
            return false;
        }

        return true;
    }
}
