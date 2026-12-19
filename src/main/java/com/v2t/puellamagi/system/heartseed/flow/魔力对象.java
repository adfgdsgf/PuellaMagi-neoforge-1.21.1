package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.空间参照;
import com.v2t.puellamagi.foundation.operation.选择名单;
import com.v2t.puellamagi.foundation.world.交互工具;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import java.util.Optional;

import static com.v2t.puellamagi.system.heartseed.flow.魔力构思.对象;

/** 客户端只用来选示意模型。服务端始终按施放当时的准星和候选条件重新拾取。 */
public final class 魔力对象 {
    private 魔力对象() {}

    public static 空间参照 参照(Entity 对象) {
        return 空间参照.取自(对象.getBoundingBox(),对象 instanceof LivingEntity 生物 ? 生物.yBodyRot : 对象.getYRot());
    }

    public static Optional<Entity> 选取(Player 人, 选择名单<对象> 条件) {
        if (对象.非自身.stream().anyMatch(条件::允许)) {
            var 眼=人.getEyePosition();
            var 终点=眼.add(人.getLookAngle().scale(在场魔力团.范围()));
            var 命中=交互工具.拾取(人,眼,终点,e->候选(人,e,条件));
            if (命中 instanceof EntityHitResult hit) return Optional.of(hit.getEntity());
        }
        return 条件.允许(对象.自身) ? Optional.of(人) : Optional.empty();
    }

    private static Entity 候选(Player 人, Entity e, 选择名单<对象> 条件) {
        if (!e.isAlive() || e.noPhysics) return null;
        if (e instanceof ItemEntity && 条件.允许(对象.物品)) return e;
        if (!e.isPickable() || !条件.允许(对象.生物)) return null;
        var 目标=交互工具.解析为生物(e);
        return 目标!=null && 目标!=人 && 目标.isAlive() && !目标.isSpectator() && !目标.isInvisibleTo(人) ? 目标 : null;
    }
}
