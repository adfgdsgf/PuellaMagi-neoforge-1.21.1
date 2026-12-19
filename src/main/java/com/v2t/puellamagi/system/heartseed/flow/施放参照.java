package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.operation.选择名单;
import com.v2t.puellamagi.foundation.world.交互工具;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

import static com.v2t.puellamagi.system.heartseed.flow.魔力构思.对象;

/** 只在施放或切换作品时选择一次。对象提供位置，能否推到它由实际接触和权限决定。 */
record 施放参照(魔力构思 方案, Optional<Entity> 指定, Vec3 起点, Vec3 初向) {
    static Optional<施放参照> 选取(ServerPlayer 人, 魔力构思 方案) {
        var 眼=人.getEyePosition();
        var 向=人.getLookAngle();
        if (方案.目标().isEmpty()) return Optional.of(new 施放参照(方案,Optional.empty(),眼,向));
        var 条件=方案.目标().get();
        if (对象.非自身.stream().anyMatch(条件::允许)) {
            var 命中=交互工具.拾取(人,眼,眼.add(向.scale(在场魔力团.范围())),e -> 候选(人,e,条件));
            if (命中 instanceof EntityHitResult hit)
                return Optional.of(new 施放参照(方案,Optional.of(hit.getEntity()),眼,向.reverse()));
        }
        if (条件.允许(对象.自身)) return Optional.of(new 施放参照(方案,Optional.of(人),眼,向));
        return Optional.empty();
    }

    private static Entity 候选(ServerPlayer 人, Entity e, 选择名单<对象> 条件) {
        if (!e.isAlive() || e.noPhysics) return null;
        if (e instanceof ItemEntity && 条件.允许(对象.物品)) return e;
        if (!e.isPickable() || !条件.允许(对象.生物)) return null;
        var 目标=交互工具.解析为生物(e);
        return 目标!=null && 目标!=人 && 目标.isAlive() && !目标.isSpectator() && !目标.isInvisibleTo(人) ? 目标 : null;
    }

    boolean 有效(ServerPlayer 人) {
        if (指定.isEmpty() || 指定.get()==人) return true;
        var e=指定.get();
        return e.isAlive() && !e.isRemoved() && !e.isSpectator() && e.level()==人.level()
                && !e.isInvisibleTo(人) && e.getBoundingBox().distanceToSqr(人.getEyePosition())<=Math.pow(在场魔力团.范围(),2);
    }

    double 初距() {
        double 距离=指定.map(e->Math.max(e.getBbHeight(),e.getBbWidth())*.5+在场魔力团.最近).orElse(3.);
        return Math.min(距离,在场魔力团.范围());
    }

    Vec3 原点(ServerPlayer 人, boolean 看向) {
        if (指定.isPresent()) return 指定.get().getBoundingBox().getCenter();
        return 看向?人.getEyePosition():起点;
    }

    Vec3 方向(ServerPlayer 人, boolean 看向) {
        if (!看向) return 初向;
        return 指定.isPresent() && 指定.get()!=人 ? 人.getLookAngle().reverse() : 人.getLookAngle();
    }
}
