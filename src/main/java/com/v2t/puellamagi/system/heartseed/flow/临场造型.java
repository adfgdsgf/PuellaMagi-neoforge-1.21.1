package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.相对布置;
import com.v2t.puellamagi.foundation.geometry.空间参照;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.system.skill.面板操作;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Optional;

/** 临场落笔只提供本次施放的位置和轮廓，不改写作品集。 */
public record 临场造型(Vec3 原点,魔力造型 形) {
    public static 临场造型 取(List<球组.球> 样本) {
        var 原点=样本.getFirst().偏移();
        var 点=样本.stream().map(v->new 球组.球(v.偏移().subtract(原点),v.半径())).toList();
        return new 临场造型(原点,魔力造型.路径(点));
    }

    public boolean 有效(Vec3 眼,double 范围) {
        return 眼.distanceToSqr(原点)<=范围*范围 && 形.有效() && 形.类别()!=魔力造型.种类.面;
    }

    public 球组 展开() {return 参照().姿态(造型姿态.正面).展开();}

    private 施放参照 参照() {
        var 系=new 空间参照(原点,Vec3.ZERO,0,0);
        var 固定=new 相对布置(Vec3.ZERO,false,false);
        var 稿=new 魔力构思(Optional.empty(),魔力构思.空白.控制(),Optional.of(固定),形);
        return new 施放参照(稿,Optional.empty(),原点,Vec3.ZERO,系);
    }

    操纵意图 引出() {return new 操纵意图(操纵意图.方式.临场,0,原点,参照());}

    public void 提交(ServerPlayer 人,int 槽位) {
        var 技能=魔力技能.INSTANCE;
        if(!有效(人.getEyePosition(),在场魔力团.范围()) || 技能.是否开启(人)
                || 技能管理器.槽位技能(人,槽位).filter(技能.获取ID()::equals).isEmpty()) return;
        // 只在同步开启调用期间传递起手参数。权限、状态、消耗和提交仍由原技能入口负责。
        人.setData(模组附件.起手造型,Optional.of(this));
        try {
            技能管理器.面板输入(人,技能.获取ID(),面板操作.开启,0);
        } finally {
            人.removeData(模组附件.起手造型);
        }
    }
}
