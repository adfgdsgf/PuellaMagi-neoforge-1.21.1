package com.v2t.puellamagi.foundation.client.surface;

import com.v2t.puellamagi.foundation.geometry.幕位;
import net.minecraft.world.phys.Vec3;
import java.util.*;

import static java.lang.Math.*;

/** 逐幕登记尺寸和目标位置，共享出入场、展开、最近命中和手势归属。 */
public final class 光幕组<K> {
    public record 幕<K>(K 名,double 半宽,double 半高,光幕 面,double 进度) {}
    public record 落点<K>(幕<K> 幕,光幕.命中 命中) {
        public K 名() {return 幕.名();}
        public Vec3 点() {return 命中.点();}
    }
    private final class 窗 {
        final K 名;
        final double 宽,高,延迟;
        double 进度;
        幕位 当前;
        幕<K> 帧;
        窗(K 名,double 宽,double 高,double 延迟) { this.名=名; this.宽=宽; this.高=高; this.延迟=延迟; }
    }

    private final Map<K,窗> 各幕=new LinkedHashMap<>();
    private 落点<K> 起手;
    private double 年龄;
    private boolean 收束;

    public 光幕组<K> 加入(K 名,double 半宽,double 半高,double 延迟) {
        各幕.put(名,new 窗(名,半宽,半高,延迟));
        return this;
    }
    public void 收起(boolean 值) { 收束=值; }
    public boolean 已合拢() { return 收束 && 各幕.values().stream().allMatch(v->v.进度<.006); }
    public 幕<K> 读取(K 名) { return 各幕.get(名).帧; }

    public void 更新(光幕.环境 环境,java.util.function.Function<K,幕位> 布局,double 秒) {
        年龄+=秒;
        for (var 窗:各幕.values()) {
            var 目标=布局.apply(窗.名);
            double t=-expm1(-秒*20);
            var v=窗.当前;
            窗.当前=v==null?目标:new 幕位(v.方位()+(目标.方位()-v.方位())*t,
                    v.仰角()+(目标.仰角()-v.仰角())*t,v.距离()+(目标.距离()-v.距离())*t,
                    v.倍率()+(目标.倍率()-v.倍率())*t);
            double 达到=收束 || 年龄<窗.延迟 ? 0 : 1;
            窗.进度+=(达到-窗.进度)*-expm1(-秒*(收束?21:9));
            double k=窗.进度*窗.进度*(3-2*窗.进度);
            窗.帧=new 幕<>(窗.名,窗.宽,窗.高,环境.展开(窗.当前,max(窗.宽,窗.高),k),k);
        }
    }

    /** 只改变本帧的显示姿态。渲染和射线拾取共享变换后的面。 */
    public void 摆放(K 名,光幕 面) {
        var 窗=各幕.get(名);
        窗.帧=new 幕<>(名,窗.宽,窗.高,面,窗.帧.进度());
    }

    public 落点<K> 命中(光幕.光标射线 射线) {
        落点<K> 最近=null;
        for (var 窗:各幕.values()) {
            if (窗.帧==null || 窗.帧.进度()<.55) continue;
            var 点=窗.帧.面.相交(射线);
            if(点!=null && 点.位于(0,0,窗.宽,窗.高) && (最近==null || 点.距()<最近.命中.距()))
                最近=new 落点<>(窗.帧,点);
        }
        return 最近;
    }
    public boolean 开始(落点<K> 命中) {
        if(起手!=null || 命中==null) return false;
        起手=命中;
        return true;
    }
    public 落点<K> 起手() { return 起手; }
    /** 用按下时的局部接触点移动整幕。即使光标离开原幕也保留抓取。 */
    public 幕位 移幕(幕位 原位,光幕.光标射线 射线) {
        var 面=起手.幕.面;
        double 距=起手.命中.距();
        var 偏=射线.沿线(距).subtract(面.世界(起手.点()));
        return 原位.移动(toDegrees(atan2(偏.dot(面.右()),距)),-toDegrees(atan2(偏.dot(面.下()),距)));
    }

    /** 跨幕时把附着点带回源幕的延伸面。拖过方块棱角时保持原来的握持距离与比例。 */
    public Vec3 携带(光幕.光标射线 射线,Vec3 局部点) {
        var 源=起手.幕.面;
        var 交=源.相交(new 光幕.光标射线(射线.眼(),射线.向(),Double.MAX_VALUE));
        var 锚=交==null?射线.沿线(起手.命中.距()):源.世界(交.点());
        var 偏=局部点.subtract(起手.点());
        return 锚.add(源.右().scale(偏.x*源.单位())).add(源.下().scale(偏.y*源.单位()));
    }
    public void 结束() { 起手=null; }
}
