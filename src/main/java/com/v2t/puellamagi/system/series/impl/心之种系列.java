package com.v2t.puellamagi.system.series.impl;

import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.heartseed.meditation.本相构建;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.heartseed.meditation.灵思;
import com.v2t.puellamagi.system.heartseed.开华管理器;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.api.series.I系列;
import com.v2t.puellamagi.system.heartseed.开华阶段;
import com.v2t.puellamagi.system.heartseed.心之种物品;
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

    @Override public List<ResourceLocation> 系列技能(Player 玩家) {
        return java.util.stream.Stream.concat(基础技能.全部.stream().map(技能 -> 技能.获取ID()),
                java.util.stream.Stream.concat(java.util.stream.Stream.of(灵思.INSTANCE.获取ID(), 魔力技能.INSTANCE.获取ID()),
                        java.util.Arrays.stream(com.v2t.puellamagi.system.heartseed.临场技能.values()).map(技能->技能.获取ID()))).toList();
    }

    @Override public boolean 已解放固有能力(Player 玩家) { return 开华阶段.当前(玩家).已构建本相(); }

    @Override public boolean 可以进阶(Player 玩家, int 阶段) {
        return 阶段 == 开华阶段.种.ordinal() && 本相构建.读取(心之种成长.读取(玩家)).可构建();
    }
    @Override public int 获取成长阶段数() { return 开华阶段.数量(); }
    @Override public Component 获取阶段名称(int index) { return 开华阶段.读取(index).名称(); }

    @Override public double 回流倍率(ServerPlayer 玩家, ResourceLocation 资源) {
        return 资源.equals(魔力值.ID) ? 灵思.回流倍率(玩家) : 1;
    }

    @Override public double 容量倍率(Player 玩家, ResourceLocation 资源) {
        if (资源.equals(魔力值.ID)) {
            double 基础 = 1 + 心之种成长.读取(玩家).程度(心之种成长.储量);
            return 基础 * 开华阶段.当前(玩家).魔力倍率();
        }
        if (资源.equals(出力占用.ID)) return 1 + 心之种成长.读取(玩家).程度(心之种成长.出力);
        return 1;
    }

    private void 准备资源(ServerPlayer p) {
        资源管理器.确保资源就绪(p, 魔力值.ID);
        开华管理器.同步本相资源(p);
        资源管理器.确保资源就绪(p, 出力占用.ID);
        资源管理器.强制设置(p, 出力占用.ID, 0);
    }

    @Override public void 加入系列时(Player player) {
        if (player instanceof ServerPlayer p) {
            准备资源(p);
            心之种物品.首次发放(p);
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
        开华管理器.移除失效绑定(p);
    }

    @Override public void 玩家登录时(ServerPlayer p) {
        恢复(p);
        心之种物品.首次发放(p);
    }
    @Override public void 玩家登出时(ServerPlayer 玩家) { 灵思.结束(玩家); }
    @Override public void 玩家重生时(ServerPlayer p) { 恢复(p); }
    @Override public 变身供能 供能状态(ServerPlayer p) { return 魔力身.供能状态(p); }
    @Override public void 变身时(Player player) {
        if (player instanceof ServerPlayer p) 魔力身.变身(p);
    }
    @Override public void 解除变身时(Player player) {
        if (player instanceof ServerPlayer p) {
            灵思.结束(p);
            心之种成长.结清(p);
            魔力身.解除(p);
        }
    }
    @Override public void tick(Player player) {
        if (player instanceof ServerPlayer p) 魔力身.tick(p);
    }
}
