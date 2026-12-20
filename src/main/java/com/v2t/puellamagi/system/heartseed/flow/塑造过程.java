package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.system.skill.面板操作;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 按下时由服务端确定所有权和固定端。之后只允许本次手势改动这一份。 */
public final class 塑造过程 {
    public enum 操作 { 起笔,续笔,收笔,撤销,选取,移除 }
    private final long 编号,目标;
    private final int 槽位;
    private final Vec3 固定端,法向;
    private final 临场造型 原稿;
    private 临场造型 待放;
    private boolean 移除;

    private 塑造过程(long 号,int 槽,long 目标,Vec3 固定端,Vec3 法,临场造型 原稿) {
        编号=号;
        槽位=槽;
        this.目标=目标;
        this.固定端=固定端;
        法向=法;
        this.原稿=原稿;
    }

    static Optional<塑造过程> 当前(ServerPlayer 人) {
        return 人.getExistingData(模组附件.临场塑造).orElse(Optional.empty());
    }
    static void 结束(ServerPlayer 人) {
        if(人.hasData(模组附件.临场塑造)) 人.removeData(模组附件.临场塑造);
    }

    Optional<魔力布局> 改动(魔力布局 局) {
        if(移除) return Optional.of(局.设置(目标,null));
        if(待放==null) return Optional.empty();
        return Optional.of(局.放置(目标,待放,法向));
    }

    private void 提交(ServerPlayer 人,临场造型 稿) {
        待放=稿;
        移除=稿==null;
        var 技能=魔力技能.INSTANCE;
        try {
            if(!技能.是否开启(人)) {
                if(原稿==null && !移除) 技能管理器.面板输入(人,技能.获取ID(),面板操作.开启,0);
            } else {
                运用入口.会话(人,技能).执行(人,操纵规则.引出).ifPresent(msg->人.displayClientMessage(msg,true));
            }
        } finally {
            待放=null;
            移除=false;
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
        if(号==0 || 目标==0 || !运用入口.可操作(人,技能) || !技能管理器.获取可用技能(人).contains(技能.获取ID())
                || 技能管理器.槽位技能(人,槽).filter(技能.获取ID()::equals).isEmpty()) return;
        if(动作==操作.选取) {
            var 命中=魔力选取.瞄准(人);
            if(命中==null || 命中.编号()!=目标) return;
            var 原稿=new 临场造型(命中.起端(),命中.项().雾().姿态().形());
            笔=new 塑造过程(号,槽,目标,命中.固定端(),命中.项().法向(),原稿);
            人.setData(模组附件.临场塑造,Optional.of(笔));
            return;
        }
        if(动作==操作.撤销 || 动作==操作.移除) {
            if(!匹配) return;
            if(动作==操作.撤销) 笔.提交(人,笔.原稿);
            else if(笔.原稿!=null) 笔.提交(人,null);
            结束(人);
            return;
        }
        var 新=稿.orElse(null);
        if(新==null || !新.有效(人.getEyePosition(),布置空间.射程()) || 新.形().截点().size()>2) return;
        var 各团=雾群快照.读取(人).各团();
        if(动作==操作.起笔) {
            if(目标!=号 || 各团.containsKey(目标) || !(Math.abs(法.lengthSqr()-1)<1e-5)) return;
            笔=new 塑造过程(号,槽,目标,新.原点(),法,null);
            人.setData(模组附件.临场塑造,Optional.of(笔));
        } else if(!匹配 || !各团.containsKey(目标) || 笔.固定端.distanceToSqr(新.原点())>1e-6
                || 笔.原稿!=null && 笔.原稿.形().截点().size()>2) return;
        笔.提交(人,新);
        if(!雾群快照.读取(人).各团().containsKey(目标)) 结束(人);
    }
}
