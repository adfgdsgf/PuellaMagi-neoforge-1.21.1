package com.v2t.puellamagi.system.heartseed.workspace;

import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.geometry.邻域网格;
import java.util.ArrayList;
import java.util.List;

/** 续画对原覆盖取并集。新增位置只改变同组分摊，不能移动、覆盖或抹掉旧落点。 */
public final class 雾团铺展 {
    private final 魔力分布 原;
    private final int 组;
    private final double 总额;
    private final List<魔力分布.微元> 点;
    private int 数量;
    private final 邻域网格 已覆盖=new 邻域网格(魔力分布.扩散半径);

    public 雾团铺展(魔力分布 原,int 组) {
        this.原=原;
        this.组=组;
        this.总额=原.份额(组);
        this.数量=原.数量(组);
        点=new ArrayList<>(原.各份());
        for(int i=0;i<点.size();i++) if(点.get(i).组()==组) 已覆盖.加入(点.get(i).点(),i);
    }

    public void 纳入(Vec3 目标) {
        // 使用与显影相同的三维范围。衰减核在半径平方的一半处仍有四分之一峰值。
        if(已覆盖.附近存在(目标,i->点.get(i).覆盖(目标)>=.25)) return;
        已覆盖.加入(目标,点.size());
        点.add(new 魔力分布.微元(组,点.get(组).所属(),目标,true));
        数量++;
    }

    public 魔力分布 结果() {
        if(点.size()==原.各份().size()) return 原;
        double 均分=总额/数量;
        // 将除法的舍入余量留在组首。反复续画不把误差传到下一次分摊。
        double 余量=Math.fma(-均分,数量,总额);
        for(int i=0;i<点.size();i++) {
            var v=点.get(i);
            if(v.组()!=组) continue;
            点.set(i,v.分得(i==组?均分+余量:均分));
        }
        return new 魔力分布(点);
    }
}
