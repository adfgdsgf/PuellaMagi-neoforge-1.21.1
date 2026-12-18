package com.v2t.puellamagi.system.series.impl;

import com.v2t.puellamagi.api.series.I系列;
import com.v2t.puellamagi.system.heartseed.开华阶段;
import com.v2t.puellamagi.system.heartseed.心之种物品;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.system.heartseed.魔力身;
import com.v2t.puellamagi.api.series.变身供能;
import com.v2t.puellamagi.system.resource.impl.本相;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.transformation.魔法少女类型注册表;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.List;

public final class 心之种系列 implements I系列 {
    public static final ResourceLocation ID = 资源工具.本mod("heart_seed");
    public static final 心之种系列 INSTANCE = new 心之种系列();
    private 心之种系列() {}

    @Override public ResourceLocation 获取ID() { return ID; }
    @Override public ResourceLocation 获取核心物品ID() { return ID; }
    @Override public Component 获取名称() { return Component.translatable("series.puellamagi.heart_seed"); }
    @Override public Component 获取描述() { return Component.translatable("series.puellamagi.heart_seed.desc"); }
    @Override public ResourceLocation 获取图标() { return 资源工具.GUI纹理(ID.getPath() + "/heart_" + 开华阶段.种.标识()); }

    @Override public List<ResourceLocation> 获取可用类型() {
        return 魔法少女类型注册表.获取系列下所有类型(ID).stream().map(t -> t.获取ID()).toList();
    }

    @Override public int 获取成长阶段数() { return 开华阶段.数量(); }
    @Override public Component 获取阶段名称(int index) { return 开华阶段.读取(index).名称(); }

    private void 准备资源(ServerPlayer p) {
        资源管理器.确保资源就绪(p, 魔力值.ID);
        资源管理器.确保资源就绪(p, 本相.ID);
        资源管理器.确保资源就绪(p, 出力占用.ID);
        资源管理器.强制设置(p, 出力占用.ID, 0);
    }

    @Override public void 加入系列时(Player player) {
        if (player instanceof ServerPlayer p) {
            准备资源(p);
            心之种物品.首次发放(p);
            p.getData(模组附件.技能能力).获取当前预设()
                    .补齐空位(技能管理器.获取可用技能(p));
            资源管理器.同步(p);
        }
    }

    @Override public void 离开系列时(Player player) {
        if (!(player instanceof ServerPlayer p)) return;
        资源管理器.获取资源池(p).ifPresent(pool -> {
            pool.移除资源(出力占用.ID);
            pool.移除资源(本相.ID);
        });
        资源管理器.同步(p);
    }

    private void 恢复(ServerPlayer p) {
        准备资源(p);
        魔力身.恢复状态(p);
    }

    @Override public void 玩家登录时(ServerPlayer p) {
        恢复(p);
        心之种物品.首次发放(p);
    }
    @Override public void 玩家重生时(ServerPlayer p) { 恢复(p); }
    @Override public 变身供能 供能状态(ServerPlayer p) { return 魔力身.供能状态(p); }
    @Override public void 变身时(Player player) {
        if (player instanceof ServerPlayer p) 魔力身.变身(p);
    }
    @Override public void 解除变身时(Player player) {
        if (player instanceof ServerPlayer p) 魔力身.解除(p);
    }
    @Override public void tick(Player player) {
        if (player instanceof ServerPlayer p) 魔力身.tick(p);
    }
}
