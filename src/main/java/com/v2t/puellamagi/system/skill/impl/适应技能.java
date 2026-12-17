package com.v2t.puellamagi.system.skill.impl;

import com.v2t.puellamagi.system.adaptation.适应管理器;
import com.v2t.puellamagi.foundation.skill.抽象基类技能;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 适应技能入口。
 *
 * <p>本技能只负责开启和关闭适应会话。现象、路线、推进规则与成果均由适应内容模块负责，
 * 不在技能中绑定具体能力或具体现象。</p>
 */
public final class 适应技能 extends 抽象基类技能 {

    public static final String 注册名 = "adaptation";

    public 适应技能() {
        super(注册名);
    }

    @Override
    public 按键类型 获取按键类型() {
        return 按键类型.切换;
    }

    @Override
    public int 获取冷却时间() {
        return 0;
    }

    @Override
    public boolean 可以使用(Player 玩家) {
        return true;
    }

    @Override
    public boolean 是否开启(Player 玩家) {
        return 玩家 instanceof ServerPlayer 服务端玩家 && 适应管理器.是否开启(服务端玩家);
    }

    @Override
    public void 执行(Player 玩家, Level 世界) {
        // 切换技能由 开启时/关闭时 驱动。
    }

    @Override
    public void 开启时(Player 玩家, Level 世界) {
        if (世界.isClientSide || !(玩家 instanceof ServerPlayer 服务端玩家)) {
            return;
        }
        适应管理器.开启(服务端玩家);
    }

    @Override
    public java.util.Set<com.v2t.puellamagi.api.技能关闭原因> 获取关闭豁免原因() {
        return java.util.Set.of(com.v2t.puellamagi.api.技能关闭原因.退出游戏,
                com.v2t.puellamagi.api.技能关闭原因.服务器停止);
    }

    @Override
    public void 关闭时(Player 玩家, Level 世界) {
        if (世界.isClientSide || !(玩家 instanceof ServerPlayer 服务端玩家)) {
            return;
        }
        适应管理器.关闭(服务端玩家);
    }

    @Override
    public boolean 需要开启tick() {
        return false;
    }
}
