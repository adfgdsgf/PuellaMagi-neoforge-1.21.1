package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.operation.运用规则;
import com.v2t.puellamagi.foundation.operation.留存规则;
import net.minecraft.network.FriendlyByteBuf;
import com.v2t.puellamagi.system.heartseed.cost.持续投入;
import com.v2t.puellamagi.system.heartseed.cost.环境供能;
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
public final class 操纵规则 implements 留存规则<ServerPlayer,操纵意图> {
    public static final Map<技能交互,技巧> 交互=Map.of(
            技能交互.左键按下,技巧.组合("guide"),技能交互.左键松开,技巧.组合("release"),
            技能交互.使用,技巧.组合("stay"),技能交互.中键按下,技巧.组合("launch"),
            技能交互.滚轮向前,技巧.组合("far"),技能交互.滚轮向后,技巧.组合("near"));
    private static final 技巧 引出=技巧.组合("draw");
    private final String 来源;
    private final 持续投入 投入;
    private 在场魔力团 团;
    private 在场魔力团 待引出;
    private 在场魔力团.留影 待恢复;

    @Override public void 位置(操纵意图 意图,java.util.function.Consumer<net.minecraft.world.phys.Vec3> 收集) {
        if (团==null) return;
        if (意图.接手中() && 意图.参照().指定().orElse(null)==团.来源()) return;
        收集.accept(团.位置());
        if (意图.接手中()) 意图.参照().指定().ifPresent(e -> 收集.accept(e.position()));
    }

    @Override public void 写入(操纵意图 意图, FriendlyByteBuf b) {
        // 鼠标拖动只属于当前输入。没有宿主的手动引导转为原地停驻。
        if (意图.模式()==操纵意图.方式.引导 ||
                意图.接手中() && 意图.参照().指定().isEmpty() && 意图.参照().方案().使用视线())
            意图=意图.定点(团.位置());
        new 魔力团存档(意图,团.留影()).写入(b);
    }

    @Override public Optional<操纵意图> 读取(ServerPlayer p,FriendlyByteBuf b) {
        var 记录=魔力团存档.读取(p,b);
        待恢复=记录.map(魔力团存档::留影).orElse(null);
        return 记录.map(魔力团存档::意图);
    }

    public 操纵规则(ResourceLocation id) {
        来源=id.getPath();
        投入=new 持续投入(id,来源);
    }
    @Override public 操纵意图 初态() {return 操纵意图.空;}
    @Override public 技巧 默认操作(操纵意图 当前) {return 引出;}
    @Override public boolean 允许起手(技巧 操作) {return 引出.equals(操作);}

    /** 键鼠和开发命令共用操作表。控制来源在这里校验，避免绕过输入筛选。 */
    private Map.Entry<String,操作<ServerPlayer,操纵意图>> 调整(技能交互 输入, UnaryOperator<操纵意图> 变更) {
        return Map.entry(交互.get(输入).编码(), (人,状态) -> {
            if (团 == null || 初态().equals(状态) || !状态.参照().方案().接收(输入)) return Optional.empty();
            return Optional.of(变更.apply(状态));
        });
    }

    @Override public 操纵意图 拖动(ServerPlayer 人,操纵意图 状态,int 目标,拖动输入 输入) {
        if (团 != null && 状态.接手中() && 状态.参照().方案().接收(技能交互.拖动))
            团.接收移动(输入.力度());
        return 状态;
    }

    private Optional<操纵意图> 尝试引出(ServerPlayer 人, 操纵意图 状态) {
        if (!初态().equals(状态)) return Optional.empty();
        return 塑造过程.当前(人).map(塑造过程::起笔)
                .or(()->施放参照.选取(人,魔力作品.当前(人)).map(操纵意图::引出));
    }

    @Override public Map<String,操作<ServerPlayer,操纵意图>> 操作表() {
        return Map.ofEntries(
                Map.entry(引出.编码(), this::尝试引出),
                调整(技能交互.左键按下, 操纵意图::接手),
                调整(技能交互.左键松开, 操纵意图::放手),
                调整(技能交互.使用, s->s.驻留(团.位置())),
                调整(技能交互.中键按下, s->s.发射(团.瞄准点())),
                调整(技能交互.滚轮向前, s->s.调距(1,在场魔力团.最近,在场魔力团.范围())),
                调整(技能交互.滚轮向后, s->s.调距(-1,在场魔力团.最近,在场魔力团.范围())));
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

    @Override public Component 操作失败(String 操作,操纵意图 当前) {
        if(引出.编码().equals(操作) && 初态().equals(当前)) return Component.translatable("mana_design.miss");
        return 留存规则.super.操作失败(操作,当前);
    }

    @Override public Optional<Component> 结算(ServerPlayer p,操纵意图 前,操纵意图 后,Runnable 撤销) {
        if(团==null && 待恢复==null) {
            待引出=在场魔力团.引出(p,后).orElse(null);
            if(待引出==null) return Optional.of(Component.translatable("mana_flow.obstructed"));
        }
        var 失败=投入.调整(p,操纵规则::需求,撤销);
        if(失败.isPresent()) 待引出=null;
        return 失败;
    }

    @Override public void 生效(ServerPlayer p,操纵意图 意图) {
        if(团==null) {
            团=待恢复==null ? java.util.Objects.requireNonNull(待引出) : 在场魔力团.恢复(p,待恢复);
            待引出=null;
            待恢复=null;
            魔力场.加入(团);
        }
        if(!团.显现(意图)) 团.收回();
        出力管理器.更新(p);
    }

    @Override public boolean 维持(ServerPlayer p,操纵意图 意图) {
        return 投入.维持(p,操纵规则::需求);
    }

    @Override public 操纵意图 推进(ServerPlayer p,操纵意图 意图) {
        if(!团.有效(p.serverLevel())) return 初态();
        boolean 后台=环境供能.接管(p);
        boolean 临场=意图.模式()==操纵意图.方式.临场 && 魔力作品.使用基础(p);
        if(临场 && !后台) {
            var 笔=塑造过程.当前(p);
            if(笔.isPresent()) 意图=笔.get().推进(p,意图,团.位置());
        } else 塑造过程.结束(p);
        var 方案=后台 || 临场 ? 意图.参照().方案() : 魔力作品.当前(p);
        if(!意图.参照().方案().equals(方案)) {
            var 新=施放参照.选取(p,方案);
            if(新.isEmpty()) {
                p.displayClientMessage(Component.translatable("mana_design.miss"),true);
                return 初态();
            }
            意图=操纵意图.引出(新.get());
            if(!切换作品(p,意图)) {
                p.displayClientMessage(Component.translatable("mana_flow.obstructed"),true);
                return 初态();
            }
        }
        if(意图.接手中() && !意图.参照().有效(p)) return 意图.定点(团.位置());
        if ((意图.模式()==操纵意图.方式.发射 || 意图.模式()==操纵意图.方式.自由)
                && 团.位置().distanceTo(意图.参照().起点())>在场魔力团.范围()) return 意图.定点(团.位置());
        var 原速=团.速度();
        var 后续=团.操纵(意图);
        记录负荷(p,原速.distanceTo(团.速度())*团.截面().份量());
        return 后续;
    }

    private boolean 切换作品(ServerPlayer p,操纵意图 意图) {
        if(!意图.参照().方案().定点布置()) {
            if(!团.显现(意图)) return false;
            团.重置位移();
            return true;
        }
        var 新团=在场魔力团.引出(p,意图);
        if(新团.isEmpty()) return false;
        撤去(p);
        团=新团.get();
        魔力场.加入(团);
        return 团.显现(意图);
    }

    private void 撤去(ServerPlayer p) {
        塑造过程.结束(p);
        if(团!=null) 团.收回();
        团=null;
        p.removeData(模组附件.魔力显现);
    }

    @Override public void 结束(ServerPlayer p,操纵意图 前) {
        撤去(p);
        投入.释放(p);
        出力管理器.更新(p);
    }
}
