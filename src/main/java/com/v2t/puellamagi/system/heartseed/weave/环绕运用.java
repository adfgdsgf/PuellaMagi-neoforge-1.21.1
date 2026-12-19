package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.foundation.operation.运用规则;
import com.v2t.puellamagi.foundation.operation.留存规则;
import net.minecraft.network.FriendlyByteBuf;
import com.v2t.puellamagi.system.heartseed.cost.持续投入;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.core.config.心之种配置;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 把已保存的笔画映射到玩家身上。每笔只提供路径和材料。 */
final class 环绕运用 implements 留存规则<ServerPlayer,环绕运用.状态> {
    @Override public void 位置(状态 state, java.util.function.Consumer<net.minecraft.world.phys.Vec3> 收集) {}

    @Override public void 写入(状态 state, FriendlyByteBuf b) {
        b.writeCollection(state.各笔(), (out, 笔画) -> {
            out.writeCollection(笔画.轨迹.局部(), FriendlyByteBuf::writeVec3);
            out.writeDouble(笔画.轨迹.线长());
            线材存档.写入(out, 笔画.材料);
            out.writeDouble(在场.get(笔画).永久应变());
        });
        悬丝.集合.CODEC.encode(b,new 悬丝.集合(state.残段.stream().map(残丝::轨迹).toList()));
        for (var 段 : state.残段) 线材存档.写入(b,段.材料);
    }

    private final Map<笔,Double> 续接形变 = new java.util.IdentityHashMap<>();
    @Override public Optional<状态> 读取(ServerPlayer p, FriendlyByteBuf b) {
        续接形变.clear();
        var 各笔 = b.readList(in -> {
            var 路 = new 环绕线组.线(in.readList(FriendlyByteBuf::readVec3),in.readDouble());
            var 当前 = new 笔(路,线材存档.读取(in));
            续接形变.put(当前,in.readDouble());
            return 当前;
        });
        var 尾 = 悬丝.集合.CODEC.decode(b).各段().stream().map(v->new 残丝(v,线材存档.读取(b))).toList();
        return Optional.of(状态.创建(各笔,尾,心之种配置.每段长度.get()));
    }

    private final 持续投入 费用 = new 持续投入(资源工具.本mod(丝线掌控.环绕来源), 魔力掌控.织命);
    private record 身位(net.minecraft.world.phys.Vec3 脚下, double 半径, float 高度, float 朝向,
                       net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> 维度) {}
    private 身位 上次;
    private final Map<笔,实线> 在场 = new java.util.IdentityHashMap<>();
    private static final String 展开 = "wrap";
    record 笔(环绕线组.线 轨迹, 线材 材料) {}
    record 残丝(悬丝 轨迹, 线材 材料) {}
    record 状态(List<笔> 各笔, List<残丝> 残段, long 用量) {
        static 状态 创建(List<笔> strokes, List<残丝> tails, int segmentSize) {
            // 同种线材按总长计费，分笔或断成多段都不额外取整。
            var lengths = new java.util.HashMap<线材,Double>();
            for (var part : strokes) lengths.merge(part.材料,part.轨迹.线长(),Double::sum);
            for (var tail : tails) lengths.merge(tail.材料,tail.轨迹.线长(),Double::sum);
            long units = 0;
            for (var e : lengths.entrySet())
                units += (long)线材.段数(e.getValue(),segmentSize) * e.getKey().魔力().用量();
            return new 状态(List.copyOf(strokes),List.copyOf(tails),units);
        }

        int 占用() { return 线材.占用(用量); }
        能量预算 需求(修习记录 记录) {
            double 比例 = 丝线掌控.需求比例(记录, 丝线参数.默认, 1);
            return 心之种配置.魔力流率().持续(占用() * 比例);
        }
    }

    @Override public 状态 初态() { return new 状态(List.of(),List.of(),0); }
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
        var material = 环绕方案.注入(p).凝成();
        var layout = 环绕方案.排布(p,draft,material.直径());
        return Optional.of(状态.创建(layout.各笔().stream().map(line -> new 笔(line,material)).toList(),
                List.of(),心之种配置.每段长度.get()));
    }
    @Override public Component 操作失败(String action, 状态 state) { return Component.translatable("heart.coil_empty"); }
    @Override public Optional<Component> 结算(ServerPlayer p, 状态 before, 状态 state, Runnable revoke) {
        return 费用.调整(p,state::需求,revoke);
    }

    @Override public void 生效(ServerPlayer p, 状态 state) {
        Runnable changed = () -> 运用入口.会话(p,环绕技能.INSTANCE).tick(p);
        // 同一笔的实际线体应保留变形历史。重叠且值相等的两笔仍要分开。
        var previous = new java.util.IdentityHashMap<>(在场);
        在场.clear();
        for (var stroke : state.各笔) {
            var old = previous.remove(stroke);
            在场.put(stroke,old!=null ? old : new 实线(() -> 悬丝.约束.环绕(stroke.轨迹),changed));
        }
        续接形变.forEach((笔画,应变) -> { if (在场.containsKey(笔画)) 在场.get(笔画).延展(应变); });
        续接形变.clear();
        previous.values().forEach(实线::释放);
        上次 = null;
        布设(p,state);
        p.setData(模组附件.环绕显现,new 环绕线组(state.各笔.stream().map(笔::轨迹).toList(),state.占用()));
        if (state.残段.isEmpty()) p.removeData(模组附件.环绕悬丝);
        else p.setData(模组附件.环绕悬丝,new 悬丝.集合(state.残段.stream().map(残丝::轨迹).toList()));
    }

    private void 布设(ServerPlayer p, 状态 state) {
        var pose = new 身位(p.position(),环绕图.半径(p),p.getBbHeight(),p.yBodyRot,p.level().dimension());
        if (pose.equals(上次)) return;
        上次 = pose;
        for (var stroke : state.各笔) {
            var path = stroke.轨迹.展开(pose.脚下,pose.半径,pose.高度,Math.toRadians(pose.朝向));
            在场.get(stroke).布设(p,path,stroke.材料,0);
        }
    }

    @Override public boolean 维持(ServerPlayer p, 状态 state) {
        return 费用.维持(p,state::需求);
    }

    @Override public 状态 推进(ServerPlayer p, 状态 state) {
        if (!在场.isEmpty() && 在场.values().stream().noneMatch(实线::已断)) {
            丝线掌控.环绕(p,state);
            var 线组 = state.各笔.stream().map(在场::get).toList();
            var before = 线组.stream().map(实线::线体).toList();
            var prior = 上次;
            布设(p,state);
            if (prior!=null && prior.维度.equals(上次.维度)
                    && prior.脚下.distanceTo(上次.脚下)<=心之种配置.接触扫掠距离.get())
                随动承载.求解(p,线组,before);
        }
        if (在场.values().stream().anyMatch(实线::已断)) {
            var tails = new ArrayList<>(state.残段);
            var keep = new ArrayList<笔>();
            for (var stroke : state.各笔) {
                var line = 在场.get(stroke);
                if (line.已断()) {
                    for (var tail : line.挂住()) tails.add(new 残丝(tail,stroke.材料));
                } else keep.add(stroke);
            }
            return 状态.创建(keep,tails,心之种配置.每段长度.get());
        }
        return state;
    }

    private void 释放() {
        在场.values().forEach(实线::释放);
        在场.clear();
        上次 = null;
    }

    @Override public void 结束(ServerPlayer p, 状态 previous) {
        释放();
        费用.释放(p);
        p.removeData(模组附件.环绕显现);
        p.removeData(模组附件.环绕悬丝);
    }
}
