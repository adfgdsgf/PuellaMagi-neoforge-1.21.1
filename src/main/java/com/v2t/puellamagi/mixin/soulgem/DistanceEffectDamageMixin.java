// 文件路径: src/main/java/com/v2t/puellamagi/mixin/soulgem/DistanceEffectDamageMixin.java

package com.v2t.puellamagi.mixin.soulgem;

import com.v2t.puellamagi.core.config.灵魂宝石配置;
import com.v2t.puellamagi.system.soulgem.effect.距离效果处理器;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;


/**
 * 距离效果-攻击力减少（模拟虚弱）
 */
@Mixin(LivingEntity.class)
public class DistanceEffectDamageMixin {

    @Unique
    private static final net.minecraft.resources.ResourceLocation PUELLAMAGI_DAMAGE_MODIFIER_ID =
            net.minecraft.resources.ResourceLocation.parse("puellamagi:distance_damage_penalty");

    @Inject(method = "tick", at = @At("TAIL"))
    private void onTickDamage(CallbackInfo ci) {
        if (!((Object) this instanceof Player player)) {
            return;
        }

        if (player.level().isClientSide) {
            return;
        }

        AttributeInstance damageAttr = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damageAttr == null) {
            return;
        }

        // 移除旧的修改器
        AttributeModifier oldModifier = damageAttr.getModifier(PUELLAMAGI_DAMAGE_MODIFIER_ID);
        if (oldModifier != null) {
            damageAttr.removeModifier(oldModifier);
        }

        // 检查是否需要减少攻击力
        if (!距离效果处理器.应该减少攻击力(player)) {
            return;
        }

        // 从配置获取伤害倍率，计算减少量
        double damageMultiplier = 灵魂宝石配置.获取远距离伤害倍率();
        double reduction = damageMultiplier - 1.0;  // 如0.5 - 1.0 = -0.5

        // 添加新的修改器
        AttributeModifier newModifier = new AttributeModifier(
                PUELLAMAGI_DAMAGE_MODIFIER_ID,
                reduction,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        );
        damageAttr.addTransientModifier(newModifier);
    }
}
