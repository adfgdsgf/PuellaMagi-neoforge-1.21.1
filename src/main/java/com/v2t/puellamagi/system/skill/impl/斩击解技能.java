package com.v2t.puellamagi.system.skill.impl;

import com.v2t.puellamagi.foundation.input.划动;
import com.v2t.puellamagi.api.input.划动技能;
import com.v2t.puellamagi.core.config.斩击配置;
import com.v2t.puellamagi.system.ability.slash.斩击体积;
import com.v2t.puellamagi.system.ability.slash.斩击波实体;
import com.v2t.puellamagi.foundation.skill.抽象基类技能;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** 按住状态归技能管理器。每一笔只生成一束波，发射时不预先修改路径上的方块。 */
public final class 斩击解技能 extends 抽象基类技能 implements 划动技能 {
    public static final String 注册名 = "slash_kai";

    public 斩击解技能() { super(注册名); }
    @Override public 按键类型 获取按键类型() { return 按键类型.引导; }
    @Override public int 获取冷却时间() { return 0; }
    @Override public boolean 可以使用(Player player) { return true; }
    @Override public void 执行(Player player, Level level) {}
    @Override public float 最小划幅() { return 5; }

    @Override public void 划动时(ServerPlayer owner, 划动 stroke) {
        var shape = 斩击体积.创建(owner.getEyePosition(), stroke, 斩击配置.最大划幅.get(),
                斩击配置.半深.get(), 斩击配置.半厚.get());
        float damage = (float) (owner.getAttributeValue(Attributes.ATTACK_DAMAGE) * 斩击配置.伤害倍率.get());
        owner.serverLevel().addFreshEntity(new 斩击波实体(owner, shape, 斩击配置.速度.get(), 斩击配置.射程.get(), damage));
    }
}
