package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.foundation.physics.外力余速;
import com.v2t.puellamagi.foundation.physics.地面支撑;
import com.v2t.puellamagi.foundation.physics.撞击结算;
import com.v2t.puellamagi.core.config.通用配置;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.api.access.I受力移动;
import com.v2t.puellamagi.常量;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** 只观察被能力加速的实体。移动求解中采样，刻末才结算伤害和世界更改。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 撞击场 {
    private record 来源(UUID 玩家, BooleanSupplier 允许破坏) {}
    private record 推动(来源 来源, 外力余速 余速, long 到期, Runnable 取消, 运动体冲撞.许可 许可) {}
    private record 扫掠(推动 推动, Entity 物体, Vec3 起点, Vec3 位移, Vec3 余速) {}
    private record 撞击(来源 来源, Entity 物体, 撞击面 接触, BlockState 状态) {}

    private final Map<Entity, 推动> 在途 = new HashMap<>();
    private final ArrayDeque<撞击> 待处理 = new ArrayDeque<>();
    private final ArrayDeque<扫掠> 移动 = new ArrayDeque<>();
    private final 方块损伤表 损伤 = new 方块损伤表();

    static void 记录(ServerPlayer owner, Entity target, Vec3 delta, BooleanSupplier permission, 运动体冲撞.许可 contact) {
        if (target instanceof Player || target.isPassenger() || target.isVehicle() || target.level() != owner.level()) return;
        var level = owner.serverLevel();
        var field = level.getData(ModCapabilities.外力撞击);
        var source = new 来源(owner.getUUID(), permission);
        var last = field.在途.get(target);
        var prev = last != null && last.来源.equals(source) ? last.余速 : 外力余速.静止;
        var updated = prev.叠加(target.getDeltaMovement(), delta);
        if (updated.速度().lengthSqr() < 1e-8) {
            if (last != null) field.移除(target, last);
            return;
        }
        var cancel = last != null ? last.取消 : ((I受力移动) target).puellamagi$监听移动(
                (wanted, actual) -> field.采样(level, target, wanted, actual));
        field.在途.put(target, new 推动(source, updated, level.getGameTime() + 通用配置.惯性保留刻数.get(), cancel, contact));
    }

    /** 只替换能力造成的水平滑动。自身行走仍乘原版地面系数，两者都保留原版空气阻力。 */
    public static Vec3 地面移动(LivingEntity body, Vec3 moved, float slip) {
        if (slip <= 0 || moved.horizontalDistanceSqr() == 0 || !(body.level() instanceof ServerLevel level)
                || !level.hasData(ModCapabilities.外力撞击)) return moved;
        var field = level.getData(ModCapabilities.外力撞击);
        var tag = field.在途.get(body);
        if (tag == null || body.shouldDiscardFriction()) return moved;
        var external = tag.余速.跟随(moved).速度();
        if (external.horizontalDistanceSqr() == 0) return moved;
        var slide = 地面支撑.滑动(external,body.getGravity(),slip);
        var next = new 外力余速(new Vec3(slide.x,tag.余速.速度().y,slide.z));
        field.在途.put(body,new 推动(tag.来源,next,tag.到期,tag.取消,tag.许可));
        // travel 稍后统一乘 slip × 空气系数，外力分量先抵消其中的 slip。
        return moved.add(slide.x/slip-external.x,0,slide.z/slip-external.z);
    }

    private void 移除(Entity e, 推动 tag) {
        tag.取消.run();
        在途.remove(e);
    }

    private void 采样(ServerLevel level, Entity e, Vec3 wanted, Vec3 actual) {
        var tag = 在途.get(e);
        if (tag == null || level != e.level()) return;
        var speed = tag.余速.跟随(wanted);
        var carried = speed.跟随(new Vec3(wanted.x == actual.x ? actual.x : 0,
                wanted.y == actual.y ? actual.y : 0, wanted.z == actual.z ? actual.z : 0));
        if (carried.速度().lengthSqr() < 1e-8) 移除(e, tag);
        else 在途.put(e, new 推动(tag.来源, carried, tag.到期, tag.取消, tag.许可));
        // move 的裁剪回调发生在位置更新前。每次实际位移只登记一次，脱线后也能沿用同一份余速。
        double safe = 通用配置.安全碰撞速度.get();
        var moving = speed.跟随(actual).速度();
        if (tag.许可 != 运动体冲撞.许可.无 && moving.lengthSqr() > safe*safe && !e.isPassenger() && !e.isVehicle())
            移动.add(new 扫掠(tag,e,e.getBoundingBox().getCenter(),actual,moving));
        if (wanted.equals(actual) || e.isPassenger() || e.isVehicle()) return;
        var hit = 撞击面.寻找(level, e, speed.速度(), wanted, actual, 通用配置.安全碰撞速度.get());
        if (hit != null) 待处理.add(new 撞击(tag.来源, e, hit, level.getBlockState(hit.方块())));
    }

    @SubscribeEvent
    public static void 结算(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.hasData(ModCapabilities.外力撞击)) return;
        var field = level.getData(ModCapabilities.外力撞击);
        field.在途.entrySet().removeIf(entry -> {
            var e = entry.getKey();
            var tag = entry.getValue();
            if (tag.到期 > level.getGameTime() && !e.isRemoved() && e.level() == level) return false;
            tag.取消.run();
            return true;
        });
        field.损伤.清理(level);
        for (int count = field.移动.size(); count > 0; count--) {
            var move = field.移动.removeFirst();
            var body = move.物体;
            var tag = move.推动;
            if (body.level() == level && body.isAlive() && level.getPlayerByUUID(tag.来源.玩家) instanceof ServerPlayer owner)
                运动体冲撞.扫过(owner,body,move.起点,move.位移,move.余速,tag.许可,tag.来源.允许破坏);
        }
        for (int count = field.待处理.size(); count > 0; count--) field.处理(level, field.待处理.removeFirst());
        if (field.在途.isEmpty() && field.移动.isEmpty() && field.待处理.isEmpty() && field.损伤.为空()) level.removeData(ModCapabilities.外力撞击);
    }

    private void 处理(ServerLevel level, 撞击 hit) {
        var target = hit.物体;
        var pos = hit.接触.方块();
        if (target.level() != level || !target.isAlive() || !level.hasChunkAt(pos)
                || level.getBlockState(pos) != hit.状态 || !(level.getPlayerByUUID(hit.来源.玩家) instanceof ServerPlayer owner)) return;
        var rule = new 撞击结算(通用配置.安全碰撞速度.get(), 通用配置.单位冲击伤害.get(),
                通用配置.方块吸能系数.get(), 通用配置.单位硬度破坏功.get());
        var change = rule.求解(hit.接触.运动(), 实体动力.质量(target), hit.状态.getDestroySpeed(level, pos));
        if (change.实体伤害() > 0 && target instanceof LivingEntity living && !living.isFallFlying())
            living.hurt(level.damageSources().flyIntoWall(), change.实体伤害());
        if (change.方块损伤() > 0 && 通用配置.是否允许破坏方块())
            损伤.承受(owner, pos, hit.状态, change.方块损伤(), hit.来源.允许破坏.getAsBoolean());
    }
}
