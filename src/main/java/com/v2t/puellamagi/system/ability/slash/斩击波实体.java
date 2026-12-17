package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.core.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.Set;

/** 原版实体提供生命周期与所有权。服务端按飞过的距离依次求遮挡与命中。 */
public final class 斩击波实体 extends Projectile {
    private final 波有效区间 有效区间 = new 波有效区间();
    private final 方块切断处理器 方块 = new 方块切断处理器();
    private final Set<Integer> 已命中 = new HashSet<>();
    private 斩击体积 体积;
    private double 速度, 射程, 距离;
    private float 伤害;

    public 斩击波实体(EntityType<? extends 斩击波实体> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    public 斩击波实体(ServerPlayer owner, 斩击体积 volume, double speed, double range, float damage) {
        this(ModEntities.SLASH_WAVE.get(), owner.level());
        setOwner(owner);
        setPos(volume.起点());
        体积 = volume;
        速度 = speed;
        射程 = range;
        伤害 = damage;
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (体积 == null || !(getOwner() instanceof ServerPlayer owner) || !owner.isAlive() || owner.level() != level) {
            discard();
            return;
        }
        double end = Math.min(射程, 距离 + 速度);
        while (距离 < end && !有效区间.是否全空()) {
            距离 = Math.min(end, 距离 + 体积.半深());
            setPos(体积.中心(距离));
            var front = 体积.截面(距离);
            方块.处理(owner, front, 有效区间);
            if (有效区间.是否全空()) break;
            var candidates = level.getEntitiesOfClass(LivingEntity.class, front.刀面().包围盒(front.跨度()),
                    target -> target != owner && target.isAlive() && !target.isSpectator() && !已命中.contains(target.getId()));
            for (var target : candidates) {
                if (命中结算器.命中(owner, target, 伤害, front, 有效区间)) 已命中.add(target.getId());
            }
        }
        if (距离 >= 射程 || 有效区间.是否全空()) discard();
    }

    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {}
    @Override public boolean isPickable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean isNoGravity() { return true; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {}
    @Override public void readAdditionalSaveData(CompoundTag tag) {}
}
