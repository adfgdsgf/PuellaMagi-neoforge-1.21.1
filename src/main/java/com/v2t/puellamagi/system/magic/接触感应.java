package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.core.network.packets.s2c.魔力回声包;
import com.v2t.puellamagi.core.network.packets.s2c.魔力回馈包;
import java.util.HashMap;

/** 一段魔力上的触碰历史。进入时发声，停留时按实际行程再触发，静置不反复报警。 */
public final class 接触感应 {
    private static final class 触点 {
        long 时刻=Long.MIN_VALUE;
        double 行程;
    }
    private final HashMap<Integer,触点> 触点表=new HashMap<>();
    private final long 编号;
    private 魔力回声包 待发;
    private long 下次;

    public 接触感应(long 编号) {this.编号=编号;}

    void 记录(long 刻,int 物,double 位置,double 移动,double 半径) {
        var 点=触点表.computeIfAbsent(物,k->new 触点());
        boolean 初遇=点.时刻<刻-1;
        点.时刻=刻;
        点.行程+=移动;
        if(!初遇 && 点.行程<半径) return;
        float 强度=(float)(.5+.5*Math.min(1,点.行程/半径));
        点.行程=0;
        if(待发==null || 强度>=待发.强度()) 待发=new 魔力回声包(编号,(float)位置,强度);
    }

    魔力回声包 结算(long 刻) {
        if(!触点表.isEmpty()) 触点表.values().removeIf(v->v.时刻<刻);
        if(待发==null || 刻<下次) return null;
        下次=刻+魔力回馈包.感知间隔;
        var 回声=待发;
        待发=null;
        return 回声;
    }
}
