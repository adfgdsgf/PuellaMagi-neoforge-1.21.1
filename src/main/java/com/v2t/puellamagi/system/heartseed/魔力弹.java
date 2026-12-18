package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import com.v2t.puellamagi.foundation.physics.直线行程;
import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.energy.脉冲传播;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测.指标;
import com.v2t.puellamagi.system.heartseed.weave.实线;
import com.v2t.puellamagi.core.network.packets.s2c.魔力弹事件包;
import com.v2t.puellamagi.system.team.队伍管理器;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.magic.魔力场;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.v2t.puellamagi.foundation.world.交互工具;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** 每一段行程内匀速前进。干涉只替换后半程，剩余时间和射程均不能凭空增加。 */
final class 魔力弹 implements 魔力场.载体 {
    private final int 编号;
    private final ServerPlayer 主人;
    private final long 起飞刻;
    private final double 单位威力;
    private 魔力弹道 轨迹;
    private 能量截面 截面;
    private double 已行;
    private double 余时;

    魔力弹(int 编号, ServerPlayer 主人, 魔力弹道 轨迹, double 单位威力) {
        this.编号 = 编号;
        this.主人 = 主人;
        this.单位威力 = 单位威力;
        this.起飞刻 = 主人.level().getGameTime() + 魔力弹道.凝聚时间;
        this.轨迹 = 轨迹;
        this.截面 = 轨迹.初始();
        this.余时 = 轨迹.行程().耗时(轨迹.射程());
    }

    @Override public ServerPlayer 来源() { return 主人; }
    boolean 正在凝聚(ServerPlayer 玩家, long 时刻) { return 主人 == 玩家 && 时刻 < 起飞刻; }
    @Override public boolean 就绪(long 时刻) { return 时刻 > 起飞刻; }
    @Override public double 余时() { return 余时; }
    @Override public Vec3 位置() { return 轨迹.位置(已行); }
    @Override public Vec3 速度() { return 轨迹.方向().scale(轨迹.行程().速度()); }
    @Override public 魔力结构 结构() { return 魔力弹道.离体结构(截面); }
    @Override public 能量截面 截面() { return 截面; }

    private static boolean 可命中(ServerPlayer p, LivingEntity e) {
        if (p.isAlliedTo(e)) return false;
        return !(e instanceof Player other) || (p.canHarmPlayer(other)
                && !队伍管理器.是否同队(p.server, p.getUUID(), other.getUUID()));
    }

    private Optional<脉冲传播.接触<LivingEntity>> 接触(实线.拦截批次 丝线,
                                                  球体扫掠 路径, 能量截面 当前) {
        var 硬阻挡 = 交互工具.截取弹道(主人, 路径, 目标 -> 可命中(主人, 目标));
        var 末端 = 硬阻挡.map(交互工具.阻挡::球心).orElse(路径.终点());
        double 威力 = 单位威力 * 当前.份量();
        var 拦截 = 丝线.首层(路径.起点(), 末端, 路径.半径(), 威力);
        if (拦截.isPresent()) {
            var 结果 = 拦截.get();
            return Optional.of(new 脉冲传播.接触<>(结果.终点(), 结果.剩余() / 威力, null));
        }
        return 硬阻挡.map(阻挡 -> new 脉冲传播.接触<>(阻挡.球心(), 0, 阻挡.目标()));
    }

    @Override public void 前进(double 时长) {
        if (时长 <= 0) return;
        double 里程 = Math.min(轨迹.射程(), 已行 + 时长 * 轨迹.行程().速度());
        脉冲传播.结果<LivingEntity> 结果;
        try (var 丝线 = new 实线.拦截批次(主人.serverLevel())) {
            结果 = 脉冲传播.推进(位置(), 轨迹.位置(里程), 截面, (路径, 当前) -> 接触(丝线, 路径, 当前));
        }
        boolean 衰减 = !截面.equals(结果.截面());
        截面 = 结果.截面();
        已行 = 里程;
        余时 = Math.max(0, 余时 - 时长);
        if (结果.终止().isEmpty()) {
            if (衰减) 同步(魔力弹事件包.衰减(编号, 截面.份量()));
            return;
        }
        var 命中 = 结果.终止().get();
        var 目标 = 命中.对象();
        if (目标 != null && 目标.hurt(主人.damageSources().indirectMagic(主人, 主人),
                (float)(单位威力 * 截面.份量()))) 魔力观测.记录(主人, 指标.魔力弹命中, 1);
        消散(命中.球心());
    }

    @Override public void 干涉后(脉冲干涉.响应 变化) {
        if (变化.消散()) {
            消散(位置());
            return;
        }
        double 速度 = 变化.速度().length();
        double 长度 = Math.min(轨迹.射程() - 已行, 速度 * 余时);
        if (长度 <= 1e-9) {
            消散(位置());
            return;
        }
        截面 = 截面.保留(变化.保留比例());
        var 行程 = new 直线行程(位置(), 变化.速度(), 长度, 速度);
        轨迹 = new 魔力弹道(行程, 截面, 轨迹.左手());
        已行 = 0;
        余时 = 行程.耗时(长度);
        同步(魔力弹事件包.转向(编号, 轨迹));
    }

    private void 同步(魔力弹事件包 包) { 网络工具.发送给追踪者和自己(主人, 包); }

    private void 消散(Vec3 位置) {
        余时 = 0;
        同步(魔力弹事件包.命中(编号, 轨迹.行程().起点().distanceTo(位置), 截面.份量()));
        主人.level().playSound(null, 位置.x, 位置.y, 位置.z, SoundEvents.AMETHYST_BLOCK_BREAK,
                SoundSource.PLAYERS, .65f, 1.3f);
    }
}
