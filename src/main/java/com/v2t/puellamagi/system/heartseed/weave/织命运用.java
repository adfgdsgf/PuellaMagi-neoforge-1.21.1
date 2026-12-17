package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.operation.运用规则;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.system.heartseed.cost.持续投入;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.Optional;

public final class 织命运用 implements 运用规则<ServerPlayer, 丝线> {
    private static final String 放出 = "draw", 固定 = "pin", 松开 = "unpin", 收线 = "shorten", 放线 = "extend";
    static final Map<技能交互, 技巧> 交互表 = Map.of(
            技能交互.使用, 技巧.组合(固定), 技能交互.取消, 技巧.组合(松开),
            技能交互.上滚, 技巧.组合(收线), 技能交互.下滚, 技巧.组合(放线));
    private final 布线控制 牵引 = new 布线控制();
    private final 持续投入 投入 = new 持续投入(资源工具.本mod("weave/thread"));

    private 织命运用() {}
    public static 运用会话<ServerPlayer, ?> 创建() { return new 运用会话<>(new 织命运用()); }

    @Override public 丝线 初态() { return 丝线.收回; }
    @Override public Map<String, 操作<ServerPlayer, 丝线>> 操作表() {
        return Map.of(
                放出, (p, s) -> s.在场() ? Optional.empty() : Optional.of(丝线.准备(丝线技能.INSTANCE.获取投入档位(p))),
                "bundle", (p, s) -> s.改股(1),
                "unbundle", (p, s) -> s.改股(-1),
                放线, (p, s) -> s.改长(1),
                收线, (p, s) -> s.改长(-1),
                固定, (p, s) -> s.固定(p),
                松开, (p, s) -> s.在场() ? Optional.of(牵引.松开(p,s)) : Optional.empty());
    }

    @Override public 技巧 默认操作(丝线 state) {
        return 技巧.组合(放出);
    }

    @Override public boolean 允许起手(技巧 plan) {
        return plan.步骤().getFirst().equals(放出) && plan.步骤().lastIndexOf(放出) == 0
                && !plan.步骤().contains(固定) && !plan.步骤().contains(松开);
    }

    @Override public 丝线 拖动(ServerPlayer p, 丝线 state, float speed) {
        return state.当前().filter(line -> !line.已断()).map(line -> state.更新(
                line.拖动(牵引.实际长度(p,line), speed, 心之种配置.牵引限速.get(), 丝线.最长()))).orElse(state);
    }

    @Override public 丝线 调整投入(ServerPlayer p, 丝线 state, int target) {
        return state.调整投入(target);
    }

    @Override public Optional<Component> 结算(ServerPlayer p, 丝线 before, 丝线 after, Runnable revoke) {
        return 投入.调整(p, after.占用(), after.魔耗(), revoke);
    }

    @Override public void 生效(ServerPlayer p, 丝线 state) {
        牵引.更新(p, state);
    }

    @Override public 丝线 推进(ServerPlayer p, 丝线 state) {
        if (state.备线() > 心之种配置.最多段数.get()
                || state.连接().stream().anyMatch(l -> l.目标长度() > 丝线.最长()) || state.材料().股数() > 心之种配置.并股上限.get()
                || state.材料().投入() > 心之种配置.档数.get() || !投入.维持(p, state.魔耗())) return 初态();
        return 牵引.推进(p,state);
    }

    @Override public Component 操作失败(String action, 丝线 state) {
        if (固定.equals(action) && state.在场())
            return Component.translatable(state.手持() ? "heart.thread_root" : "heart.thread_miss");
        return 运用规则.super.操作失败(action, state);
    }

    @Override public void 结束(ServerPlayer p, 丝线 previous) {
        投入.释放(p);
        牵引.结束(p);
    }
}
