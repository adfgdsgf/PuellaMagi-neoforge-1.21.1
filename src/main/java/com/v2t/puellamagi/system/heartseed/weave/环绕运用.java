package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.foundation.operation.运用规则;
import com.v2t.puellamagi.system.heartseed.cost.持续投入;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 把已保存的笔画映射到玩家身上。每笔只提供路径和材料。 */
final class 环绕运用 implements 运用规则<ServerPlayer,环绕运用.状态> {
    private final 持续投入 费用 = new 持续投入(资源工具.本mod("weave/coil"));
    private record 身位(net.minecraft.world.phys.Vec3 脚下, double 半径, float 高度, float 朝向,
                       net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> 维度) {}
    private 身位 上次;
    private final List<实线> 线组 = new ArrayList<>();
    private static final String 展开 = "wrap";
    record 状态(环绕线组 图, 悬丝.集合 垂线, 线材 材料, int 段数) {
        static 状态 创建(环绕线组 draft, 悬丝.集合 tails, 线材 material) {
            int segments = 环绕方案.段数(draft,tails);
            return new 状态(draft,tails,material,segments);
        }
    }

    @Override public 状态 初态() { return new 状态(环绕线组.空,悬丝.集合.空,new 线材(1,1),0); }
    @Override public 技巧 默认操作(状态 state) { return 技巧.组合(展开); }
    @Override public Map<String, 操作<ServerPlayer,状态>> 操作表() {
        var actions = new java.util.LinkedHashMap<String,操作<ServerPlayer,状态>>();
        actions.put(展开,(p,old) -> 试布(p,环绕方案.读取(p).当前()));
        for (int i = 0; i < 环绕方案.数量; i++) {
            int slot = i;
            actions.put(方案名(slot),(p,old) -> 试布(p,环绕方案.读取(p).图稿().get(slot)));
        }
        return Map.copyOf(actions);
    }
    static String 方案名(int index) { return "wrap_" + (index + 1); }
    private Optional<状态> 试布(ServerPlayer p, 环绕图 draft) {
        if (draft.各笔().isEmpty()) return Optional.empty();
        var material = new 线材(1,环绕技能.INSTANCE.获取投入档位(p));
        var layout = 环绕方案.排布(p,draft);
        return Optional.of(状态.创建(layout,悬丝.集合.空,material));
    }
    @Override public Component 操作失败(String action, 状态 state) { return Component.translatable("heart.coil_empty"); }
    @Override public 状态 调整投入(ServerPlayer p, 状态 state, int level) {
        return new 状态(state.图,state.垂线,new 线材(1,level),state.段数);
    }

    @Override public Optional<Component> 结算(ServerPlayer p, 状态 before, 状态 state, Runnable revoke) {
        return 费用.调整(p,state.材料.占用(state.段数),state.材料.魔耗(state.段数),revoke);
    }

    @Override public void 生效(ServerPlayer p, 状态 state) {
        释放();
        Runnable changed = () -> 运用入口.会话(p,环绕技能.INSTANCE).tick(p);
        for (var stroke : state.图.各笔()) 线组.add(new 实线(() -> 悬丝.约束.环绕(stroke),changed));
        布设(p,state);
        p.setData(ModCapabilities.环绕显现,state.图);
        if (state.垂线.各段().isEmpty()) p.removeData(ModCapabilities.环绕悬丝);
        else p.setData(ModCapabilities.环绕悬丝,state.垂线);
    }

    private void 布设(ServerPlayer p, 状态 state) {
        var pose = new 身位(p.position(),环绕图.半径(p),p.getBbHeight(),p.yBodyRot,p.level().dimension());
        if (pose.equals(上次)) return;
        上次 = pose;
        for (int i = 0; i < 线组.size(); i++) {
            var path = state.图.各笔().get(i).展开(pose.脚下,pose.半径,pose.高度,Math.toRadians(pose.朝向));
            线组.get(i).布设(p,path,state.材料,0);
        }
    }

    @Override public 状态 推进(ServerPlayer p, 状态 state) {
        if (线组.stream().anyMatch(实线::已断)) {
            var tails = new ArrayList<>(state.垂线.各段());
            var keep = new ArrayList<环绕线组.线>();
            for (int i = 0; i < 线组.size(); i++) {
                var line = 线组.get(i);
                if (line.已断()) tails.addAll(line.挂住());
                else keep.add(state.图.各笔().get(i));
            }
            return keep.isEmpty() && tails.isEmpty() ? 初态() : 状态.创建(new 环绕线组(keep),new 悬丝.集合(tails),state.材料);
        }
        if (!费用.维持(p,state.材料.魔耗(state.段数))) return 初态();
        布设(p,state);
        return state;
    }

    private void 释放() {
        线组.forEach(实线::释放);
        线组.clear();
        上次 = null;
    }

    @Override public void 结束(ServerPlayer p, 状态 previous) {
        释放();
        费用.释放(p);
        p.removeData(ModCapabilities.环绕显现);
        p.removeData(ModCapabilities.环绕悬丝);
    }
}
