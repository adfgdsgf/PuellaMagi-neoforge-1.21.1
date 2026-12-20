package com.v2t.puellamagi.system.heartseed.enhance;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.development.玩家方案库;
import com.v2t.puellamagi.system.heartseed.基础技能;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import java.util.Optional;

public final class 强化方案 {
    private 强化方案() {}
    private static final 基础技能 技能=基础技能.身体强化;
    public static final 玩家方案库<强化分配> 方案库=new 玩家方案库<>(技能.获取ID(),强化分配.全身,强化分配.编码,
            ()->模组附件.强化作品记录.get());

    public static void 编辑(ServerPlayer p,ResourceLocation id,String 名称,Optional<强化分配> 参数) {
        if(方案库.编辑(p,id,名称,参数)) 技能.刷新强化(p);
    }
}
