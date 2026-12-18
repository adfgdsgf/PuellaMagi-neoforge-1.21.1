package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.魔力回馈包;
import com.v2t.puellamagi.foundation.magic.波动采样;
import com.v2t.puellamagi.foundation.magic.魔力波动;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.system.magic.魔力场;
import com.v2t.puellamagi.system.magic.波动物品;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.资源管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class 魔力感知器 {
    private 魔力感知器() {}

    /** 观察点可以在体外。排除施术者自身的持续运作，不借视线或追踪列表推断波源。 */
    public static 波动采样 采样(ServerPlayer 自身, Vec3 中心, boolean 分辨) {
        int 半径 = 心之种配置.半径.get();
        var 结果 = new 波动采样(中心, 半径, 分辨);
        var 世界 = 自身.serverLevel();
        魔力场.采样(自身, 结果);
        for (var 人 : 世界.players()) {
            if (人 == 自身 || !人.isAlive() || 人.isSpectator() || 人.getEyePosition().distanceToSqr(中心) > 半径 * 半径
                    || !玩家能力.是否已变身(人) || !资源管理器.是否拥有资源(人, 魔力值.ID)) continue;
            // 变身维持一份底波，额外波动来自当前占用，避免把魔力储量直接当成外放强度。
            double 上限 = 资源管理器.获取有效上限(人, 出力占用.ID);
            double 负荷 = 上限 > 0 ? 资源管理器.获取当前值(人, 出力占用.ID) / 上限 : 0;
            结果.接收(new 魔力波动(魔力波动.原生波纹(人.getUUID()), 人.getEyePosition(), 1 + 负荷));
        }
        for (var 掉落 : 世界.getEntitiesOfClass(ItemEntity.class, new AABB(中心, 中心).inflate(半径),
                e -> e.isAlive() && e.getItem().getItem() instanceof 波动物品)) {
            var 物品 = (波动物品) 掉落.getItem().getItem();
            物品.发出波动(世界, 掉落, 结果);
        }
        return 结果;
    }

    static void 感知(ServerPlayer 玩家, boolean 初次) {
        var 感 = 采样(玩家, 玩家.getEyePosition(), true);
        if (感.数量() > 0) {
            if (初次 || 玩家.tickCount % 20 == 0) 基础技能.魔力感知.反馈(玩家, 1);
            网络工具.发送给玩家(玩家, new 魔力回馈包(false, 感.最强(魔力回馈包.显示上限)));
        }
        if (初次) 玩家.displayClientMessage(感.数量() == 0 ? Component.translatable("heart.sense_empty")
                : Component.translatable("heart.sense", 感.数量(), Math.round(感.最近())), true);
    }

    static void 关闭(ServerPlayer 玩家) {
        网络工具.发送给玩家(玩家, new 魔力回馈包(false, List.of()));
    }
}
