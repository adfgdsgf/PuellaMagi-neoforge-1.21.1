package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.魔力弹事件包;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.team.队伍管理器;
import com.v2t.puellamagi.util.网络工具;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.v2t.puellamagi.util.交互工具;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayDeque;
import java.util.UUID;

/** 每个服务端世界持有自己的短期队列，无实体、存档或逐刻位置包。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 魔力弹场 {
    private final ArrayDeque<弹> 飞行中 = new ArrayDeque<>();
    private int 序号;

    public static void 放出(ServerPlayer p, int level) {
        var world = p.serverLevel();
        var field = world.getData(ModCapabilities.魔力弹队列);
        var path = new 魔力弹道(p.getEyePosition(), p.getLookAngle(), 心之种配置.射程.get(),
                心之种配置.弹速.get(), level, p.getMainArm() == HumanoidArm.LEFT);
        int id = ++field.序号;
        field.飞行中.add(new 弹(id, p.getUUID(), world.getGameTime(), path, 心之种配置.威力.get().floatValue() * level));
        网络工具.发送给追踪者和自己(p, 魔力弹事件包.起始(id, path));
        world.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .55f, 1.65f);
    }

    @SubscribeEvent
    public static void 推进(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel world) || !world.hasData(ModCapabilities.魔力弹队列)) return;
        var queue = world.getData(ModCapabilities.魔力弹队列).飞行中;
        // 命中事件可能触发新的放出，留到下一刻再处理。
        for (int count = queue.size(); count > 0; count--) {
            var bolt = queue.removeFirst();
            if (bolt.推进(world)) queue.addLast(bolt);
        }
    }

    private static boolean 可命中(ServerPlayer p, LivingEntity e) {
        if (p.isAlliedTo(e)) return false;
        return !(e instanceof Player other) || (p.canHarmPlayer(other)
                && !队伍管理器.是否同队(p.server, p.getUUID(), other.getUUID()));
    }

    private record 弹(int id, UUID 来源, long 时刻, 魔力弹道 轨迹, float 伤害) {
        boolean 推进(ServerLevel world) {
            long age = world.getGameTime() - 时刻;
            if (age <= 魔力弹道.凝聚时间) return true;
            if (!(world.getPlayerByUUID(来源) instanceof ServerPlayer owner)) return false;

            var from = 轨迹.位置(轨迹.距离(age - 1));
            double distance = 轨迹.距离(age);
            var to = 轨迹.位置(distance);
            var result = 交互工具.截取弹道(owner, from, to, e -> 可命中(owner, e));
            if (result.getType() == HitResult.Type.MISS) return distance < 轨迹.射程();
            var end = result.getLocation();
            if (result instanceof EntityHitResult hit) {
                hit.getEntity().hurt(owner.damageSources().indirectMagic(owner, owner), 伤害);
            }
            网络工具.发送给追踪者和自己(owner, 魔力弹事件包.命中(id, 轨迹.起点().distanceTo(end)));
            world.playSound(null, end.x, end.y, end.z, SoundEvents.AMETHYST_BLOCK_BREAK,
                    SoundSource.PLAYERS, .65f, 1.3f);
            return false;
        }
    }
}
