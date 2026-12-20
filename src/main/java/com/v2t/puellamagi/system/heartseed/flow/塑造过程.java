package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.system.skill.面板操作;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** 一次按住只拥有一份编辑权。世界中的材料始终归技能会话，收笔仅释放编辑权。 */
public final class 塑造过程 {
    public enum 操作 { 起笔,续笔,收笔,撤销 }
    private final long 编号;
    private final int 槽位;
    private final 临场造型 起始;
    private 魔力造型 待定;
    private boolean 收笔;

    private 塑造过程(long 编号,int 槽位,临场造型 稿) {
        this.编号=编号;
        this.槽位=槽位;
        起始=稿;
    }

    static Optional<塑造过程> 当前(ServerPlayer 人) {
        return 人.getExistingData(模组附件.临场塑造).orElse(Optional.empty());
    }

    static void 结束(ServerPlayer 人) {
        if(人.hasData(模组附件.临场塑造)) 人.removeData(模组附件.临场塑造);
    }

    private static boolean 基础槽(ServerPlayer 人,int 槽) {
        return 技能管理器.槽位技能(人,槽).filter(魔力技能.INSTANCE.获取ID()::equals).isPresent();
    }

    public static void 接收(ServerPlayer 人,int 槽,long 号,操作 动作,Optional<临场造型> 稿) {
        var 技能=魔力技能.INSTANCE;
        if(动作==操作.起笔) {
            if(稿.isEmpty() || !基础槽(人,槽) || 技能.是否开启(人)
                    || !稿.get().有效(人.getEyePosition(),布置空间.射程())) return;
            var 笔=new 塑造过程(号,槽,稿.get());
            人.setData(模组附件.临场塑造,Optional.of(笔));
            try {
                技能管理器.面板输入(人,技能.获取ID(),面板操作.开启,0);
            } finally {
                if(!技能.是否开启(人)) 结束(人);
            }
            return;
        }
        var 笔=当前(人).orElse(null);
        if(笔==null || 笔.编号!=号 || 笔.槽位!=槽 || 笔.收笔) return;
        if(动作==操作.撤销) {
            结束(人);
            if(魔力作品.使用基础(人)) 技能管理器.面板输入(人,技能.获取ID(),面板操作.关闭,0);
            return;
        }
        if(动作==操作.收笔) 笔.收笔=true;
        // 只替换本笔的局部截面。服务端锁住起点，多个网络更新合并到同一世界步。
        稿.filter(v->v.原点().equals(笔.起始.原点()) && v.有效(人.getEyePosition(),布置空间.射程()))
                .ifPresent(v->笔.待定=v.形());
    }

    操纵意图 起笔() {return 起始.引出();}

    操纵意图 推进(ServerPlayer 人,操纵意图 已成,Vec3 位置) {
        if(收笔) 结束(人);
        var 形=待定;
        待定=null;
        if(形==null || 形.equals(已成.参照().方案().造型())) return 已成;
        var 技能=魔力技能.INSTANCE;
        if(!基础槽(人,槽位) || !运用入口.可操作(人,技能) || !技能管理器.获取可用技能(人).contains(技能.获取ID()))
            return 已成;
        var 稿=new 临场造型(起始.原点(),形);
        if(布置空间.续接(人,位置,稿.展开()).可用()) return 稿.引出();
        if(收笔) 人.displayClientMessage(Component.translatable("mana_flow.obstructed"),true);
        return 已成;
    }
}
