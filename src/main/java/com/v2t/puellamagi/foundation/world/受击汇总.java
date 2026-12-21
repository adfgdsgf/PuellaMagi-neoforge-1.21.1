package com.v2t.puellamagi.foundation.world;

import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** 按来源与受体积累实际接触量。连续接触按周期或脱离提交，离散接触只等同批到达。 */
public final class 受击汇总<K> {
    public enum 状态 { 可结算, 冷却, 作废 }
    private static final class 记录 {
        long 到期,最后;
        double 总量;
        boolean 连续;
        记录(long 到期,boolean 连续) {this.到期=到期;this.连续=连续;}
    }

    private final LinkedHashMap<K,记录> 待付=new LinkedHashMap<>();
    private final int 周期;
    public 受击汇总(int 周期) {
        if(周期<1) throw new IllegalArgumentException("结算周期必须为正");
        this.周期=周期;
    }

    public void 持续(K 键,long 时刻,double 量) {加入(键,时刻,量,周期-1,true);}
    public void 单次(K 键,long 时刻,double 量,int 合并刻数) {加入(键,时刻,量,合并刻数,false);}

    private void 加入(K 键,long 时刻,double 量,int 等待,boolean 连续) {
        if(!(量>0) || !Double.isFinite(量)) return;
        var 项=待付.computeIfAbsent(键,k->new 记录(时刻+等待,连续));
        项.最后=时刻;
        项.总量+=量;
        项.到期=Math.min(项.到期,时刻+等待);
        项.连续&=连续;
    }

    public boolean 为空() {return 待付.isEmpty();}

    /** 先移出，再交给战斗事件；护盾、取消和免疫均为最终结果，不因返回 false 重试。 */
    public void 结算(long 时刻,Function<K,状态> 检查,BiConsumer<K,Double> 提交) {
        // 事件回调可能改变同一受体的冷却或产生新命中。按序检查，回调中新建的记录留给下一轮。
        for(var 键:java.util.List.copyOf(待付.keySet())) {
            var 项=待付.get(键);
            if(项.连续 && 项.最后<时刻) 项.到期=Math.min(项.到期,时刻);
            if(时刻<项.到期) continue;
            var 状态值=检查.apply(键);
            // 持续免疫时不积攒跨越多个窗口的补伤。
            if(状态值==状态.冷却 && 时刻-项.到期<周期) continue;
            待付.remove(键);
            if(状态值==状态.可结算) 提交.accept(键,项.总量);
        }
    }
}
