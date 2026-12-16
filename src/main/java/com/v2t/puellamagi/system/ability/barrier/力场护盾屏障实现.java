// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/barrier/力场护盾屏障实现.java

package com.v2t.puellamagi.system.ability.barrier;

import com.v2t.puellamagi.api.barrier.I球形屏障;
import com.v2t.puellamagi.api.barrier.投射物拦截策略;
import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.core.config.力场护盾配置;
import com.v2t.puellamagi.system.settings.玩家设置管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/**
 * 力场护盾的 {@link I球形屏障} 实现——将护盾接入通用物理拦截系统。
 *
 * <p><b>单例设计</b>：力场护盾的几何参数、拦截策略等由配置统一管理，无需每个玩家独立实例。
 *
 * <h3>接入点</h3>
 * <ul>
 *   <li>{@link 玩家Tick事件}：每 tick 调用 {@link 投射物拦截器} 和 {@link 生物阻挡器}</li>
 *   <li>{@link #投射物命中回调}：触发 {@link 护盾管理器#结算拦截}，扣耐久并发脉冲</li>
 * </ul>
 *
 * <h3>参数一致性保证</h3>
 * <ul>
 *   <li><b>球心</b>：复用 {@link 护盾管理器#求球心}，与渲染层完全一致</li>
 *   <li><b>半径</b>：复用 {@link 力场护盾配置#获取护盾半径}，渲染与物理同源</li>
 *   <li><b>生效判定</b>：复用 {@link 护盾管理器#是否生效}，状态逻辑统一</li>
 * </ul>
 */
public final class 力场护盾屏障实现 implements I球形屏障 {

    /** 全局单例。*/
    public static final 力场护盾屏障实现 INSTANCE = new 力场护盾屏障实现();

    private 力场护盾屏障实现() {
        // 私有构造，强制单例
    }

    @Override
    public Vec3 求球心(LivingEntity 持有者) {
        if (!(持有者 instanceof Player player)) {
            return 持有者.position();
        }
        // 复用护盾管理器的球心计算（保证与渲染一致）
        return 护盾管理器.求球心(player);
    }

    @Override
    public double 获取半径(LivingEntity 持有者) {
        // 复用配置的半径（保证与渲染一致）
        return 力场护盾配置.获取护盾半径();
    }

    @Override
    public boolean 是否生效(LivingEntity 持有者) {
        if (!(持有者 instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        // 复用护盾管理器的生效判定
        return 护盾管理器.是否生效(serverPlayer);
    }

    /**
     * 拦截策略取自<b>持有者的个人设置</b>，而非服务器配置。
     *
     * <p>三种表现在强度上等价（伤害一律被护盾吃掉），差别只在观感与副作用，
     * 属于"我自己怎么用"的偏好，不该由开服者替所有人一次性决定。</p>
     */
    @Override
    public 投射物拦截策略 获取投射物策略(LivingEntity 持有者) {
        String 选项 = (持有者 instanceof Player player)
                ? 玩家设置管理器.获取选项(player, 玩家设置项.护盾投射物拦截.获取key())
                : 玩家设置项.护盾投射物拦截.获取默认选项();

        投射物拦截策略 策略 = 投射物拦截策略.按key查找(选项);
        // 回落到设置项自己声明的默认选项：默认值只有一处真相（枚举里那一行），
        // 此处不再另写一个"代码里的默认"，否则两处默认迟早分叉。
        return 策略 != null
                ? 策略
                : 投射物拦截策略.按key查找(玩家设置项.护盾投射物拦截.获取默认选项());
    }

    @Override
    public boolean 投射物命中回调(LivingEntity 持有者, Projectile 投射物, Vec3 命中点) {
        if (!(持有者 instanceof ServerPlayer serverPlayer)) {
            return false;
        }

        // 估算投射物伤害
        float 伤害 = 估算投射物伤害(投射物);

        // 调用护盾管理器结算拦截（扣耐久、发脉冲、判断崩解）
        var 结果 = 护盾管理器.结算拦截(serverPlayer, 伤害, 投射物);

        // 返回是否成功拦截
        return 结果.是否拦下();
    }

    @Override
    public void 生物接触回调(LivingEntity 持有者, LivingEntity 生物, Vec3 接触点) {
        if (!(持有者 instanceof ServerPlayer serverPlayer)) {
            return;
        }

        // 解算来袭方向并发送受击脉冲（只渲染，不扣耐久）
        Vec3 球心 = 护盾管理器.求球心(serverPlayer);
        Vec3 来袭方向 = 接触点.subtract(球心).normalize();
        
        护盾同步器.发受击脉冲(serverPlayer, 来袭方向, 求生物核心格数(生物));
    }

    /** 根据生物碰撞箱大小求核心格数 */
    private static float 求生物核心格数(LivingEntity 生物) {
        var 箱 = 生物.getBoundingBox();
        double 最大边长 = Math.max(箱.getXsize(), Math.max(箱.getYsize(), 箱.getZsize()));
        return (float) 力场护盾配置.求核心格数(最大边长);
    }

    @Override
    public double 获取推挤强度(LivingEntity 持有者) {
        // 复用配置的推挤强度
        return 力场护盾配置.获取推挤强度();
    }

    /**
     * 估算投射物的伤害量。
     *
     * <p><b>估算依据</b>：
     * <ul>
     *   <li>箭矢：基础伤害 2.0，根据速度放大（高速箭伤害更高）</li>
     *   <li>其他投射物：基础伤害 3.0，速度影响较小</li>
     * </ul>
     *
     * <p><b>为什么需要估算</b>：投射物在命中前尚未触发伤害事件，无法获取精确伤害值。
     * 估算值仅用于护盾耐久消耗，不影响实际伤害（已被完全减免）。
     *
     * @param 投射物 被拦截的投射物
     * @return 估算伤害量
     */
    private float 估算投射物伤害(Projectile 投射物) {
        double 速度 = 投射物.getDeltaMovement().length();

        if (投射物 instanceof AbstractArrow) {
            // 箭矢：基础 2.0，速度系数 1.5
            return (float) (2.0 + 速度 * 1.5);
        }

        // 其他投射物（雪球、火球等）：基础 3.0，速度系数 0.8
        return (float) (3.0 + 速度 * 0.8);
    }
}
