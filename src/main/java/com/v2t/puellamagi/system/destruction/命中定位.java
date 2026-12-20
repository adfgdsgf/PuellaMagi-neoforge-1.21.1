package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.api.destruction.人体分区;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 已确认造成伤害后才求交。伤害来源坐标是起点，不能直接拿来当落点。 */
public final class 命中定位 {
    private 命中定位() {}

    public record 接触(人体分区.区域 区域, Vec3 相对位置) {}

    public static Optional<接触> 查询(Player 目标, DamageSource 源) {
        return 落点(目标, 源).flatMap(点 -> 人体分区.定位(目标, 点)
                .map(区 -> new 接触(区, 点.subtract(目标.getBoundingBox().getCenter()))));
    }

    public static Optional<Vec3> 落点(LivingEntity 目标, DamageSource 源) {
        if (源.is(DamageTypeTags.IS_EXPLOSION)) return Optional.empty();
        if (源 instanceof 结构损伤 切割) return 切割.接触点(目标);
        var 框 = 目标.getBoundingBox();
        if (源.getDirectEntity() instanceof Projectile 弹 && 源.is(DamageTypeTags.IS_PROJECTILE)) {
            var 起 = 弹.position();
            return 框.clip(起, 起.add(弹.getDeltaMovement()));
        }
        if (源.is(DamageTypes.PLAYER_ATTACK) && 源.getDirectEntity() instanceof Player 人) {
            var 起 = 人.getEyePosition();
            return 框.clip(起, 起.add(人.getLookAngle().scale(人.entityInteractionRange())));
        }
        return Optional.empty();
    }
}
