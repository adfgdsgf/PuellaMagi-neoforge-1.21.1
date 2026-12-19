package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.foundation.operation.运用规则;
import com.v2t.puellamagi.foundation.operation.留存规则;
import net.minecraft.network.FriendlyByteBuf;
import com.v2t.puellamagi.system.heartseed.cost.持续投入;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class 织命运用 implements 留存规则<ServerPlayer, 丝线> {
    private static final String 放出 = "draw", 固定 = "pin", 松开 = "unpin", 收线 = "shorten", 放线 = "extend", 牵身 = "grapple";
    private static final String 牵回 = "take", 续接 = "chain", 剪接 = "split", 增限 = "longer", 减限 = "shorter";
    static final Map<技能交互, 技巧> 交互表 = Map.ofEntries(
            Map.entry(技能交互.槽位点按, 技巧.组合(牵回)), Map.entry(技能交互.槽位使用, 技巧.组合(续接)),
            Map.entry(技能交互.槽位取消, 技巧.组合(剪接)), Map.entry(技能交互.槽位上滚, 技巧.组合(增限)), Map.entry(技能交互.槽位下滚, 技巧.组合(减限)),
            Map.entry(技能交互.使用, 技巧.组合(固定)), Map.entry(技能交互.取消, 技巧.组合(松开)),
            Map.entry(技能交互.中键, 技巧.组合(牵身)), Map.entry(技能交互.上滚, 技巧.组合(收线)), Map.entry(技能交互.下滚, 技巧.组合(放线)),
            Map.entry(技能交互.松手, 技巧.组合("release")));
    private final 布线存档 存档 = new 布线存档();
    @Override public boolean 已形成(丝线 state) { return !state.连接().isEmpty(); }
    @Override public void 位置(丝线 state, java.util.function.Consumer<net.minecraft.world.phys.Vec3> 收集) {
        for (var 线 : state.连接()) {
            if (线.手持()) continue;
            if (线.已断()) 线.垂线().forEach(段 -> 段.初形().forEach(收集));
            else 牵引.位置(线.编号(), 收集);
        }
    }
    @Override public void 写入(丝线 state,FriendlyByteBuf b) { 存档.写入(state,牵引,b); }
    @Override public Optional<丝线> 读取(ServerPlayer p,FriendlyByteBuf b) { return 存档.读取(p,b); }

    private final 布线控制 牵引 = new 布线控制();
    private final 布线编辑 编辑 = new 布线编辑(牵引);
    private final 持续投入 投入 = new 持续投入(资源工具.本mod(丝线掌控.操线来源), 魔力掌控.织命);

    private 织命运用() {}
    public static 运用会话<ServerPlayer, ?> 创建() { return new 运用会话<>(new 织命运用()); }

    @Override public 丝线 初态() { return 丝线.收回; }
    @Override public boolean 操纵中(丝线 state) { return state.在场(); }
    @Override public 丝线 停操(ServerPlayer p, 丝线 state) { return state.停操(); }

    @Override public Map<String, 操作<ServerPlayer, 丝线>> 操作表() {
        Map<String, 操作<ServerPlayer, 丝线>> actions = new java.util.HashMap<>();
        actions.put("release", (p,s) -> Optional.of(s.松手()));
        actions.put(放出, (p,s) -> s.在场() ? Optional.empty() : Optional.of(s.开始(丝线技能.INSTANCE.获取投入档位(p))));
        actions.put("bundle", (p,s) -> 改股(p,s,1));
        actions.put("unbundle", (p,s) -> 改股(p,s,-1));
        actions.put(放线, (p,s) -> 编辑.改长(p,s,1,连线.收放方式.滚轮));
        actions.put(收线, (p,s) -> 编辑.改长(p,s,-1,连线.收放方式.滚轮));
        actions.put(牵身, (p,s) -> 编辑.改长(p,s,-1,连线.收放方式.牵身));
        actions.put(固定, (p,s) -> 编辑.连线(p,s,false));
        actions.put(松开, 编辑::松开);
        actions.put(牵回, (p,s) -> 编辑.牵回(p,s,false));
        actions.put(续接, (p,s) -> 编辑.连线(p,s,true));
        actions.put(剪接, (p,s) -> 编辑.牵回(p,s,true));
        actions.put(增限, (p,s) -> 编辑.限长(p,s,1));
        actions.put(减限, (p,s) -> 编辑.限长(p,s,-1));
        return Map.copyOf(actions);
    }

    private static Optional<丝线> 改股(ServerPlayer p, 丝线 s, int delta) {
        var max = 丝线预算.读取(p).起手股数(丝线开发.读取(p).当前参数());
        return s.改股(delta,max);
    }

    @Override public 技巧 默认操作(丝线 state) {
        return 技巧.组合(放出);
    }

    @Override public boolean 允许起手(技巧 plan) {
        return plan.步骤().getFirst().equals(放出) && plan.步骤().lastIndexOf(放出) == 0
                && plan.步骤().stream().skip(1).allMatch(Set.of("bundle","unbundle",放线,收线)::contains);
    }

    @Override public 丝线 拖动(ServerPlayer p, 丝线 state, int target, 拖动输入 speed) {
        // 客户端只给出起手线号和甩动向量。归属、端点身份和存活状态以本会话为准。
        for (var line : state.连接()) {
            if (line.编号() != target || line.已断() || line.方式() == 连线.收放方式.牵身) continue;
            var end = line.线头().解析(p).orElse(null);
            if (end == null || !end.实体().map(线端::可甩动).orElse(line.手持())) return state;
            return 牵引.拖动(p,state,line,speed);
        }
        return state;
    }

    @Override public 丝线 调整投入(ServerPlayer p, 丝线 state, int target) {
        return state.调整投入(target);
    }

    @Override public Optional<Component> 结算(ServerPlayer p, 丝线 before, 丝线 after, Runnable revoke) {
        // 一次连线操作只会新增一条或改接原线。掌控变动不追溯已凝成的线材。
        if (after.在场() && after.连接().size() > before.连接().size()
                && !丝线预算.读取(p).可塑形(丝线开发.读取(p).当前参数()))
            return Optional.of(Component.translatable("heart.thread_profile"));
        return 投入.调整(p, after::需求, revoke);
    }

    @Override public void 生效(ServerPlayer p, 丝线 state) {
        牵引.更新(p, state);
        存档.应用(牵引);
    }

    @Override public boolean 维持(ServerPlayer p, 丝线 state) {
        return state.备线() <= 心之种配置.最多段数.get() && !state.出线().超限()
                && state.连接().stream().noneMatch(l -> l.目标长度() > 丝线.最长() || l.材料().魔力().超限())
                && 投入.维持(p, state::需求);
    }

    @Override public void 调度(ServerPlayer p, 丝线 state, 本刻<丝线> step) {
        if (state.连接().isEmpty()) return;
        布线结算.登记(p,牵引,state,step.有效(),next -> step.提交().accept(核算(p,state,next)));
    }

    private 丝线 核算(ServerPlayer p, 丝线 state, 丝线 next) {
        if (!next.在场() && next.连接().isEmpty()) return 初态();
        if (next != state && next.手持() && !投入.可调整(p, next::需求)) {
            // 只有本刻确实增加用量的手持端才可能被迫松开。
            var before = new java.util.HashMap<Integer,Integer>();
            for (var line : state.连接()) before.put(line.编号(),线材.段数(line.维持长度()));
            for (var line : next.连接().reversed()) {
                if (!line.手持() || 线材.段数(line.维持长度()) <= before.getOrDefault(line.编号(),0)) continue;
                next = next.松开(Set.of(line.编号()));
                if (投入.可调整(p,next::需求)) break;
            }
        }
        return next;
    }

    @Override public Component 操作失败(String action, 丝线 state) {
        if ((固定.equals(action) || 续接.equals(action)) && state.在场())
            return Component.translatable(state.待接().isPresent() ? "heart.thread_root" : "heart.thread_miss");
        if (Set.of(牵回,剪接).contains(action)) return Component.translatable("heart.thread_reach");
        if (Set.of(收线,放线,牵身,松开,增限,减限).contains(action))
            return Component.translatable("heart.thread_select");
        return 留存规则.super.操作失败(action, state);
    }

    @Override public void 结束(ServerPlayer p, 丝线 previous) {
        投入.释放(p);
        牵引.结束(p);
    }
}
