package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.energy.脉冲传播;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测.指标;
import com.v2t.puellamagi.system.heartseed.weave.实线;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.魔力弹事件包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.team.队伍管理器;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.v2t.puellamagi.foundation.world.交互工具;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 每个服务端世界持有自己的短期队列，无实体、存档或逐刻位置包。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 魔力弹场 {
    private final ArrayDeque<弹> 飞行中 = new ArrayDeque<>();
    // 同一服务端线程分配。即使队列销毁重建，也不复用仍在客户端散逸的编号。
    private static int 序号;

    public static void 放出(ServerPlayer 玩家, double 投入) {
        放出(玩家, 投入, List.of(new 魔力弹道.分支(玩家.getLookAngle(), 1)));
    }

    static void 放出(ServerPlayer 玩家, double 投入, List<魔力弹道.分支> 各支) {
        var 世界 = 玩家.serverLevel();
        var 轨迹组 = 魔力弹道.布置(玩家.getEyePosition(), 心之种配置.射程.get(), 心之种配置.弹速.get(),
                投入, 玩家.getMainArm() == HumanoidArm.LEFT, 各支);
        var 队列 = 世界.getData(模组附件.魔力弹队列).飞行中;
        for (var 轨迹 : 轨迹组) {
            int 编号 = ++序号;
            队列.add(new 弹(编号, 玩家.getUUID(), 世界.getGameTime(), 轨迹, 轨迹.初始(), 心之种配置.威力.get()));
            网络工具.发送给追踪者和自己(玩家, 魔力弹事件包.起始(编号, 轨迹));
        }
        世界.playSound(null, 玩家.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .55f, 1.65f);
    }

    @SubscribeEvent
    public static void 推进(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel world) || !world.hasData(模组附件.魔力弹队列)) return;
        var queue = world.getData(模组附件.魔力弹队列).飞行中;
        // 命中事件可能触发新的放出，留到下一刻再处理。
        for (int count = queue.size(); count > 0; count--) {
            var bolt = queue.removeFirst();
            var next = bolt.推进(world);
            if (next != null) queue.addLast(next);
        }
        if (queue.isEmpty()) world.removeData(模组附件.魔力弹队列);
    }

    private static boolean 可命中(ServerPlayer p, LivingEntity e) {
        if (p.isAlliedTo(e)) return false;
        return !(e instanceof Player other) || (p.canHarmPlayer(other)
                && !队伍管理器.是否同队(p.server, p.getUUID(), other.getUUID()));
    }

    private record 弹(int 编号, UUID 来源, long 时刻, 魔力弹道 轨迹, 能量截面 截面, double 单位威力) {
        private Optional<脉冲传播.接触<LivingEntity>> 接触(ServerPlayer 主人, 实线.拦截批次 丝线,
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

        弹 推进(ServerLevel 世界) {
            long 年龄 = 世界.getGameTime() - 时刻;
            if (年龄 <= 魔力弹道.凝聚时间) return this;
            if (!(世界.getPlayerByUUID(来源) instanceof ServerPlayer 主人)) return null;
            double 里程 = 轨迹.距离(年龄);
            var 起点 = 轨迹.位置(轨迹.距离(年龄 - 1));
            var 终点 = 轨迹.位置(里程);
            脉冲传播.结果<LivingEntity> 结果;
            try (var 丝线 = new 实线.拦截批次(世界)) {
                结果 = 脉冲传播.推进(起点, 终点, 截面, (路径, 当前) -> 接触(主人, 丝线, 路径, 当前));
            }
            var 剩余 = 结果.截面();
            if (结果.终止().isEmpty()) {
                boolean 衰减 = !剩余.equals(截面);
                if (衰减) 网络工具.发送给追踪者和自己(主人, 魔力弹事件包.衰减(编号, 剩余.份量()));
                if (里程 >= 轨迹.射程()) return null;
                return 衰减 ? new 弹(编号, 来源, 时刻, 轨迹, 剩余, 单位威力) : this;
            }
            var 命中 = 结果.终止().get();
            var 目标 = 命中.对象();
            if (目标 != null && 目标.hurt(主人.damageSources().indirectMagic(主人, 主人),
                    (float)(单位威力 * 剩余.份量()))) {
                魔力观测.记录(主人, 指标.魔力弹命中, 1);
            }
            var 位置 = 命中.球心();
            double 落点 = 轨迹.行程().起点().distanceTo(位置);
            网络工具.发送给追踪者和自己(主人, 魔力弹事件包.命中(编号, 落点, 剩余.份量()));
            世界.playSound(null, 位置.x, 位置.y, 位置.z, SoundEvents.AMETHYST_BLOCK_BREAK,
                    SoundSource.PLAYERS, .65f, 1.3f);
            return null;
        }
    }
}
