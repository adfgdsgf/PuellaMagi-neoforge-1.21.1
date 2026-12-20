package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.相对布置;
import com.v2t.puellamagi.foundation.geometry.空间参照;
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

    public double 长度() {return 形.路径长度();}

    public 临场造型 限长(double 可用) {
        if(长度()<=可用) return this;
        var 首=形.截点().getFirst();
        if(可用<=0) return new 临场造型(原点,魔力造型.点(首.半径()));
        var 尾=形.截点().getLast();
        var 末=尾.偏移().scale(可用/长度());
        return new 临场造型(原点,魔力造型.路径(List.of(首,new 球组.球(末,尾.半径()))));
    }

    public 球组 展开() {return 参照().姿态(造型姿态.正面).展开();}

    private 施放参照 参照() {
        var 系=new 空间参照(原点,Vec3.ZERO,0,0);
        var 固定=new 相对布置(Vec3.ZERO,false,false);
        var 稿=new 魔力构思(Optional.empty(),魔力构思.空白.控制(),Optional.of(固定),形);
        return new 施放参照(稿,Optional.empty(),原点,Vec3.ZERO,系);
    }

    操纵意图 引出() {return new 操纵意图(操纵意图.方式.临场,0,原点,参照());}
}
