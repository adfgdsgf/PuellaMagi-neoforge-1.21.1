package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.death.I死亡抑制源;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 死亡抑制源 · 临界保护（生命恢复满级）
 *
 * 触发条件：
 *   - 生命恢复适应进度满级（≥ 1.0）
 *   - 当前处于临界保护期内（保护激活后持续配置时长）
 *
 * 工作流程：
 *   1. 玩家受到最终致死伤害时，临界保护事件检查条件并激活保护
 *   2. 保护期内，本源返回 true，死亡抑制管理器阻止死亡流程
 *   3. 保护期内回血可将玩家从0血恢复；保护期结束后仍未恢复则正常死亡
 *
 * 与其他系统的关系：
 *   - 与空血假死独立：灵魂宝石系玩家可以同时触发两者
 *   - 与命运回滚独立：预知录制期的致死伤害会被两者同时接住
 */
public final class 临界保护死亡抑制源 implements I死亡抑制源 {

    public static final 临界保护死亡抑制源 INSTANCE = new 临界保护死亡抑制源();
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("puellamagi", "critical_protection");

    private 临界保护死亡抑制源() {}

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public boolean 是否抑制死亡(ServerPlayer 玩家) {
        if (!适应管理器.生命恢复是否满级(玩家)) return false;
        return 临界保护状态.是否保护中(玩家);
    }
}
