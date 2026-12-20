package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.heartseed.临场技能;
import com.v2t.puellamagi.system.heartseed.flow.魔力作用.种类;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.system.skill.面板操作;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 按下时由服务端确定所有权和固定端。之后只允许本次手势改动这一份。 */
public final class 塑造过程 {
    public enum 操作 { 起笔,续笔,收笔,撤销,选取,移除,叠放,附加 }
    private final long 编号,目标;
    private final int 槽位;
    private final 种类 工具;
    private final Vec3 固定端,法向;
    private final 临场造型 原稿;
    private final 魔力选取 选中;
    private java.util.function.UnaryOperator<魔力布局> 待提交;

    private 塑造过程(long 号,int 槽,long 目标,Vec3 固定端,Vec3 法,魔力选取 选中,种类 工具) {
        this.工具=工具;
        编号=号;
        槽位=槽;
        this.目标=目标;
        this.固定端=固定端;
        法向=法;
        this.选中=选中;
        原稿=选中==null?null:new 临场造型(选中.起端(),选中.项().雾().姿态().形());
    }

    static Optional<塑造过程> 当前(ServerPlayer 人) {
        return 人.getExistingData(模组附件.临场塑造).orElse(Optional.empty());
    }
    static void 结束(ServerPlayer 人) {
        if(人.hasData(模组附件.临场塑造)) 人.removeData(模组附件.临场塑造);
    }

    Optional<魔力布局> 改动(魔力布局 局,double 可用) {
        if(待提交==null) return Optional.empty();
        var 新=待提交.apply(局);
        var 旧项=局.各份().get(目标);
        var 新项=新.各份().get(目标);
        if(旧项==null || 新项==null || !旧项.作用().equals(新项.作用()) || 新项==旧项 || !Double.isFinite(可用)) return Optional.of(新);
        var 旧形=旧项.意图().参照().方案().造型();
        var 新形=新项.意图().参照().方案().造型();
        double 上限=旧形.路径长度()+局.用量().可增加(可用,魔力用量.每份())/新项.作用().各项().size();
        if(新形.路径长度()<=上限) return Optional.of(新);
        var 稿=new 临场造型(新项.意图().锚点(),新形).限长(上限);
        return Optional.of(局.放置(目标,稿,法向));
    }

    private void 提交(ServerPlayer 人,临场造型 稿) {
        提交(人,局->{
            if(稿==null) return 局.设置(目标,null);
            return 原稿==null?局.放置(目标,稿,法向,魔力作用.单项(工具)):局.放置(目标,稿,法向);
        },原稿==null && 稿!=null);
    }

    private void 提交(ServerPlayer 人,java.util.function.UnaryOperator<魔力布局> 变更,boolean 可开启) {
        待提交=变更;
        var 技能=魔力技能.INSTANCE;
        try {
            if(!技能.是否开启(人)) {
                if(可开启) 技能管理器.面板输入(人,技能.获取ID(),面板操作.开启,0);
            } else {
                运用入口.会话(人,技能).执行(人,操纵规则.引出).ifPresent(msg->人.displayClientMessage(msg,true));
            }
        } finally {
            待提交=null;
        }
    }

    /** 非连续输入同样从玩家当前槽位和准星进入，复用完整的归属与资源检查。 */
    public static void 点按(ServerPlayer 人,net.minecraft.resources.ResourceLocation id,boolean 删除) {
        var 预设=com.v2t.puellamagi.system.ability.玩家能力.获取技能能力(人).map(v->v.获取当前预设()).orElse(null);
        if(预设==null || 当前(人).isPresent()) return;
        for(int i=0;i<预设.获取槽位数量();i++) if(技能管理器.槽位技能(人,i).filter(id::equals).isPresent()) {
            var 号=魔力放置.新编号();
            var 命中=魔力选取.瞄准(人);
            if(命中!=null) 接收(人,i,号,删除?操作.移除:操作.附加,Optional.empty(),命中.编号(),Vec3.ZERO);
            else if(!删除) {
                var 放=魔力放置.瞄准(人);
                接收(人,i,号,操作.起笔,Optional.of(放.点放()),号,放.放置方向());
                接收(人,i,号,操作.收笔,Optional.empty(),号,Vec3.ZERO);
            }
            return;
        }
    }

    public static void 接收(ServerPlayer 人,int 槽,long 号,操作 动作,Optional<临场造型> 稿,long 目标,Vec3 法) {
        var 技能=魔力技能.INSTANCE;
        var 笔=当前(人).orElse(null);
        boolean 匹配=笔!=null && 笔.编号==号 && 笔.槽位==槽 && 笔.目标==目标;
        if(动作==操作.收笔) {
            if(匹配) 结束(人);
            return;
        }
        var id=技能管理器.槽位技能(人,槽).orElse(null);
        var 工具=临场技能.解析(id).orElse(null);
        if(号==0 || 目标==0 || 工具==null || !运用入口.可操作(人,技能)) return;
        var 可用=技能管理器.获取可用技能(人);
        if(!可用.contains(技能.获取ID()) || !可用.contains(id)) return;
        匹配=匹配 && 笔.工具==工具;
        if(动作==操作.选取 || 动作==操作.移除 || 动作==操作.附加) {
            var 命中=魔力选取.瞄准(人);
            if(命中==null || 命中.编号()!=目标) return;
            笔=new 塑造过程(号,槽,目标,命中.固定端(),命中.项().法向(),命中,工具);
            人.setData(模组附件.临场塑造,Optional.of(笔));
            if(动作==操作.移除 || 动作==操作.附加) {
                if(工具!=种类.阻隔) 笔.提交(人,局->局.调整(目标,工具,动作==操作.附加),false);
                else if(动作==操作.移除) 笔.提交(人,null);
                结束(人);
            }
            return;
        }
        if(动作==操作.撤销 || 动作==操作.叠放) {
            if(!匹配) return;
            if(动作==操作.撤销) 笔.提交(人,笔.原稿);
            else if(工具==种类.阻隔 && 笔.选中!=null && 雾群快照.读取(人).各团().containsKey(目标)) {
                var 上=笔.选中.上层();
                var 新号=魔力放置.新编号();
                笔.提交(人,局->局.放置(新号,上,new Vec3(0,1,0)),false);
            }
            结束(人);
            return;
        }
        var 新=稿.orElse(null);
        if(新==null || !新.形().有效() || 新.形().类别()==魔力造型.种类.面 || 新.形().截点().size()>2) return;
        var 各团=雾群快照.读取(人).各团();
        if(动作==操作.起笔) {
            if(目标!=号 || 各团.containsKey(目标) || !(Math.abs(法.lengthSqr()-1)<1e-5)
                    || 新.形().类别()!=魔力造型.种类.点 || !新.有效(人.getEyePosition(),布置空间.射程())) return;
            笔=new 塑造过程(号,槽,目标,新.原点(),法,null,工具);
            人.setData(模组附件.临场塑造,Optional.of(笔));
        } else if(!匹配 || !各团.containsKey(目标) || 笔.固定端.distanceToSqr(新.原点())>1e-6
                || 笔.选中!=null && !笔.选中.可延展()) return;
        // 在展开为碰撞样本前验证整条路径。远端不可穿墙，未加载区域也不能凭空铺设。
        if(动作==操作.续笔) {
            var 形=新.形();
            var 末=新.原点().add(形.截点().getLast().偏移());
            var 场景=new com.v2t.puellamagi.foundation.world.方块碰撞(人);
            if(!com.v2t.puellamagi.foundation.geometry.沿程扫掠.可达(场景,新.原点(),末,形.半径()).equals(末)) return;
        }
        笔.提交(人,笔.选中==null?新:笔.选中.按原方向(新));
        if(!雾群快照.读取(人).各团().containsKey(目标)) 结束(人);
    }
}
