package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.operation.运用规则;
import com.v2t.puellamagi.system.heartseed.cost.持续投入;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.magic.魔力场;
import com.v2t.puellamagi.system.resource.出力管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** 负责一次引出到撤回的供给与操作。改变参照只改变意图，不新建世界对象。 */
public final class 操纵规则 implements 运用规则<ServerPlayer,操纵意图> {
    public static final Map<技能交互,技巧> 交互=Map.of(
            技能交互.左键按下,技巧.组合("guide"),技能交互.左键松开,技巧.组合("release"),
            技能交互.右键按下,技巧.组合("stay"),技能交互.中键按下,技巧.组合("launch"),
            技能交互.滚轮向前,技巧.组合("far"),技能交互.滚轮向后,技巧.组合("near"));
    private static final 技巧 引出=技巧.组合("draw");
    private final String 来源;
    private final 持续投入 投入;
    private 在场魔力团 团;

    public 操纵规则(ResourceLocation id) {
        来源=id.getPath();
        投入=new 持续投入(id,来源);
    }
    @Override public 操纵意图 初态() {return 操纵意图.空;}
    @Override public 技巧 默认操作(操纵意图 当前) {return 引出;}
    @Override public boolean 允许起手(技巧 操作) {return 引出.equals(操作);}

    private 操作<ServerPlayer,操纵意图> 调整(UnaryOperator<操纵意图> 变更) {
        return (p,s)->团==null || 初态().equals(s)?Optional.empty():Optional.of(变更.apply(s));
    }

    @Override public Map<String,操作<ServerPlayer,操纵意图>> 操作表() {
        return Map.of("draw",(p,s)->初态().equals(s)?Optional.of(操纵意图.随行(Math.min(3,在场魔力团.范围()))):Optional.empty(),
                "guide",调整(操纵意图::接手),"release",调整(操纵意图::放手),
                "stay",调整(s->s.驻留(团.位置())),
                "launch",调整(s->s.发射(团.瞄准点())),
                "far",调整(s->s.调距(1,在场魔力团.最近,在场魔力团.范围())),
                "near",调整(s->s.调距(-1,在场魔力团.最近,在场魔力团.范围())));
    }

    private static 能量预算 需求(修习记录 成长) {
        return 心之种配置.魔力流率().持续(心之种配置.操纵.出力().get());
    }

    /** 只向共同的容量、出力、效率提交实际施力。静止停驻与惯性滑行不反复修习。 */
    private void 记录负荷(ServerPlayer p,double 冲量) {
        double 单位=心之种配置.单位推力.get();
        if(单位<=0 || 冲量<=0) return;
        var 过程=心之种成长.受载(p);
        if(过程==null) return;
        double 实用=Math.min(心之种配置.操纵.出力().get(),冲量/单位);
        var 负荷=心之种配置.魔力流率().持续(实用);
        心之种成长.负荷.计算(负荷.总量(),负荷.出力()).提交基础(过程,来源);
    }

    @Override public Optional<Component> 结算(ServerPlayer p,操纵意图 前,操纵意图 后,Runnable 撤销) {
        if(团==null && !在场魔力团.可以引出(p)) return Optional.of(Component.translatable("mana_flow.obstructed"));
        return 投入.调整(p,操纵规则::需求,撤销);
    }

    @Override public void 生效(ServerPlayer p,操纵意图 意图) {
        if(团==null) {
            团=new 在场魔力团(p);
            魔力场.加入(团);
        }
        团.显现(意图);
        出力管理器.更新(p);
    }

    @Override public 操纵意图 推进(ServerPlayer p,操纵意图 意图) {
        if(!团.有效(p.serverLevel()) || !团.可维持() || !投入.维持(p,操纵规则::需求)) return 初态();
        var 原速=团.速度();
        var 后续=团.操纵(意图);
        记录负荷(p,原速.distanceTo(团.速度())*团.截面().份量());
        return 后续;
    }

    @Override public void 结束(ServerPlayer p,操纵意图 前) {
        if(团!=null) 团.收回();
        团=null;
        p.removeData(模组附件.魔力显现);
        投入.释放(p);
        出力管理器.更新(p);
    }
}
