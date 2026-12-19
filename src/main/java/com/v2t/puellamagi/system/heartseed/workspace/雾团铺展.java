package com.v2t.puellamagi.system.heartseed.workspace;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** 续画对原覆盖取并集。新增位置只改变同组分摊，不能移动、覆盖或抹掉旧落点。 */
public final class 雾团铺展 {
    private final 魔力分布 原;
    private final int 组,总额;
    private final List<魔力分布.微元> 点;
    private int 数量;

    public 雾团铺展(魔力分布 原,int 组) {
        this.原=原;
        this.组=组;
        this.总额=原.份额(组);
        this.数量=原.数量(组);
        点=new ArrayList<>(原.各份());
    }

    public void 纳入(Vec3 目标) {
        if(点.size()>=魔力分布.采样容量 || 数量>=总额) return;
        // 使用与显影相同的三维范围。衰减核在半径平方的一半处仍有四分之一峰值。
        for(int i=点.size()-1;i>=0;i--) {
            var v=点.get(i);
            if(v.组()==组 && v.覆盖(目标)>=.25) return;
        }
        点.add(new 魔力分布.微元(组,点.get(组).所属(),目标,true));
        数量++;
    }

    public 魔力分布 结果() {
        if(点.size()==原.各份().size()) return 原;
        int 均分=总额/数量,余数=总额%数量,序号=0;
        for(int i=0;i<点.size();i++) {
            var v=点.get(i);
            if(v.组()!=组) continue;
            点.set(i,v.分得(均分+(序号<余数?1:0)));
            序号++;
        }
        return new 魔力分布(点);
    }
}
