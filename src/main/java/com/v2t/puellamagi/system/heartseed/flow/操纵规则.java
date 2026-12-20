package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.operation.留存规则;
import net.minecraft.network.FriendlyByteBuf;
import com.v2t.puellamagi.system.heartseed.cost.持续投入;
import com.v2t.puellamagi.system.heartseed.cost.环境供能;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.resource.出力管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** 统一结算整组魔力。自制作品的操纵输入只改变作品，定点放置只改动选中的编号。 */
public final class 操纵规则 implements 留存规则<ServerPlayer,魔力布局> {
    public static final Map<技能交互,技巧> 交互=Map.of(
            技能交互.左键按下,技巧.组合("guide"),技能交互.左键松开,技巧.组合("release"),
            技能交互.使用,技巧.组合("stay"),技能交互.中键按下,技巧.组合("launch"),
            技能交互.滚轮向前,技巧.组合("far"),技能交互.滚轮向后,技巧.组合("near"));
    static final 技巧 引出=技巧.组合("draw");
    private final String 来源;
    private final 持续投入 投入;
    private final 在场魔力组 场=new 在场魔力组();

    @Override public void 位置(魔力布局 局,java.util.function.Consumer<net.minecraft.world.phys.Vec3> 收集) {
        场.位置(局,收集);
    }
    @Override public void 写入(魔力布局 局,FriendlyByteBuf b) {场.写入(局,b);}
    @Override public Optional<魔力布局> 读取(ServerPlayer 人,FriendlyByteBuf b) {return 场.读取(人,b);}

    public 操纵规则(ResourceLocation id) {
        来源=id.getPath();
        投入=new 持续投入(id,来源);
    }
    @Override public 魔力布局 初态() {return 魔力布局.空;}
    @Override public 技巧 默认操作(魔力布局 当前) {return 引出;}
    @Override public boolean 允许起手(技巧 操作) {return 引出.equals(操作);}

    @Override public 魔力布局 停操(ServerPlayer 人,魔力布局 局) {
        if(局.作品()==操纵意图.空) return 初态();
        return 局.作品(操纵意图.空);
    }

    private Map.Entry<String,操作<ServerPlayer,魔力布局>> 调整(技能交互 输入, UnaryOperator<操纵意图> 变更) {
        return Map.entry(交互.get(输入).编码(), (人,局) -> {
            var 意=局.作品();
            if(意==操纵意图.空 || !意.参照().方案().接收(输入)) return Optional.empty();
            return Optional.of(局.作品(变更.apply(意)));
        });
    }

    @Override public 魔力布局 拖动(ServerPlayer 人,魔力布局 局,int 目标,拖动输入 输入) {
        var 意=局.作品();
        if(意.接手中() && 意.参照().方案().接收(技能交互.拖动))
            场.取(雾群快照.作品).接收移动(输入.力度());
        return 局;
    }

    private Optional<魔力布局> 尝试引出(ServerPlayer 人,魔力布局 局) {
        var 笔=塑造过程.当前(人);
        if(笔.isPresent()) return 笔.get().改动(局,投入.本期可用(人));
        if(!局.equals(初态())) return Optional.empty();
        if(魔力作品.使用基础(人)) {
            var 放=魔力放置.瞄准(人);
            return Optional.of(局.放置(魔力放置.新编号(),放.点放(),放.放置方向()));
        }
        return 施放参照.选取(人,魔力作品.当前(人)).map(操纵意图::引出).map(局::作品);
    }

    static final 技巧 切换=技巧.组合("switch_design");
    private Optional<魔力布局> 切换作品(ServerPlayer 人,魔力布局 局) {
        if(局.equals(初态())) return Optional.empty();
        if(魔力作品.使用基础(人)) return Optional.of(局.作品(操纵意图.空));
        return 施放参照.选取(人,魔力作品.当前(人)).map(操纵意图::引出).map(局::作品);
    }

    @Override public Map<String,操作<ServerPlayer,魔力布局>> 操作表() {
        return Map.ofEntries(
                Map.entry(引出.编码(), this::尝试引出),
                Map.entry(切换.编码(),this::切换作品),
                调整(技能交互.左键按下, 操纵意图::接手),
                调整(技能交互.左键松开, 操纵意图::放手),
                调整(技能交互.使用, s->s.驻留(场.取(雾群快照.作品).位置())),
                调整(技能交互.中键按下, s->s.发射(场.取(雾群快照.作品).瞄准点())),
                调整(技能交互.滚轮向前, s->s.调距(1,在场魔力团.最近,在场魔力团.范围())),
                调整(技能交互.滚轮向后, s->s.调距(-1,在场魔力团.最近,在场魔力团.范围())));
    }

    private static 持续投入.需求 需求(魔力布局 局) {
        var 用量=局.用量();
        return 成长->用量.维持(魔力用量.每份());
    }


    /** 只向共同的容量、出力、效率提交实际施力。静止停驻与惯性滑行不反复修习。 */
    private void 记录负荷(ServerPlayer p,double 冲量) {
        double 单位=心之种配置.单位推力.get();
        if(单位<=0 || 冲量<=0) return;
        var 过程=心之种成长.受载(p);
        if(过程==null) return;
        double 实用=Math.min(心之种配置.操纵驱动出力.get(),冲量/单位);
        var 负荷=心之种配置.魔力流率().持续(实用);
        心之种成长.负荷.计算(负荷.总量(),负荷.出力()).提交基础(过程,来源);
    }

    @Override public Component 操作失败(String 操作,魔力布局 当前) {
        if(切换.编码().equals(操作) || 引出.编码().equals(操作) && 初态().equals(当前)) return Component.translatable("mana_design.miss");
        return 留存规则.super.操作失败(操作,当前);
    }

    @Override public Optional<Component> 结算(ServerPlayer 人,魔力布局 前,魔力布局 后,Runnable 撤销) {
        if(!场.准备(人,后)) {
            场.放弃();
            return Optional.of(Component.translatable("mana_flow.obstructed"));
        }
        var 失败=投入.调整(人,需求(后),撤销);
        if(失败.isPresent()) 场.放弃();
        return 失败;
    }

    @Override public void 生效(ServerPlayer 人,魔力布局 局) {
        场.应用(局);
        if(局.作品()==操纵意图.空 && !环境供能.接管(人)) 魔力作品.回到基础(人);
        出力管理器.更新(人);
    }

    @Override public boolean 维持(ServerPlayer 人,魔力布局 局) {
        return 投入.维持(人,需求(局));
    }

    @Override public 魔力布局 推进(ServerPlayer 人,魔力布局 局) {
        var 新=局;
        for(var e:局.各份().entrySet()) {
            var 团=场.取(e.getKey());
            if(!团.有效(人.serverLevel())) {
                新=新.设置(e.getKey(),null);
                continue;
            }
            var 意=e.getValue().意图();
            if(意.接手中() && !意.参照().有效(人)) 意=意.定点(团.位置());
            if((意.模式()==操纵意图.方式.发射 || 意.模式()==操纵意图.方式.自由)
                    && 团.位置().distanceTo(意.参照().起点())>在场魔力团.范围()) 意=意.定点(团.位置());
            var 原速=团.速度();
            var 后续=团.操纵(意);
            记录负荷(人,原速.distanceTo(团.速度())*团.截面().份量());
            if(后续!=e.getValue().意图()) 新=新.设置(e.getKey(),new 魔力布局.一份(后续,e.getValue().法向(),e.getValue().作用()));
        }
        if(环境供能.接管(人)) 塑造过程.结束(人);
        return 新;
    }

    @Override public void 结束(ServerPlayer 人,魔力布局 前) {
        塑造过程.结束(人);
        场.应用(初态());
        投入.释放(人);
        出力管理器.更新(人);
    }
}
