package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** 在世界尺度下取样。用笔宽决定容差，保留折返与粗细变化，不依赖屏幕分辨率或帧率。 */
public final class 截面笔迹 {
    private final List<球组.球> 样本=new ArrayList<>();
    private double 长度;
    private List<球组.球> 缓存;
    private int 缓存预算;

    /** 先展示候选轮廓。禁止通过的截面不写入后续轨迹，笔尖退回后仍能接着画。 */
    public boolean 试续(Vec3 点,double 半径,double 跨度,double 行程,java.util.function.BooleanSupplier 可提交) {
        int 大小=样本.size();
        var 原尾=大小==0 ? null : 样本.getLast();
        double 原长=长度;
        if(!加入(点,半径,跨度,行程)) return false;
        if(可提交.getAsBoolean()) return true;
        if(样本.size()>大小) 样本.removeLast();
        else if(原尾!=null) 样本.set(大小-1,原尾);
        长度=原长;
        缓存=null;
        return false;
    }

    public boolean 加入(Vec3 点,double 半径,double 跨度,double 行程) {
        if(!样本.isEmpty()) {
            var 上次=样本.getLast();
            double 路=上次.偏移().distanceTo(点);
            if(点.distanceTo(样本.getFirst().偏移())>跨度 || 长度+路>行程) return false;
            if(路<Math.min(上次.半径(),半径)*.2) {
                if(上次.半径()==半径) return true;
                if(样本.size()>1) {
                    var 前=样本.get(样本.size()-2).偏移();
                    长度+=前.distanceTo(点)-前.distanceTo(上次.偏移());
                }
                缓存=null;
                样本.set(样本.size()-1,new 球组.球(点,半径));
                return true;
            }
            长度+=路;
        }
        缓存=null;
        样本.add(new 球组.球(点,半径));
        return true;
    }

    /** 按最大误差逐次细分。闭合只改变本次预览，继续向外画可以自然离开起点。 */
    public List<球组.球> 轮廓(int 预算) {
        if(缓存==null || 缓存预算!=预算) {
            缓存预算=预算;
            缓存=简化(预算);
        }
        return 缓存;
    }

    private List<球组.球> 简化(int 预算) {
        if(样本.size()<2) return List.copyOf(样本);
        int 末=样本.size()-1;
        var 首=样本.getFirst();
        var 尾=样本.getLast();
        double 接缝=首.半径()+尾.半径();
        boolean 合拢=长度>接缝*3 && 首.偏移().distanceTo(尾.偏移())<=接缝;
        var 索引=new ArrayList<Integer>();
        索引.add(0);
        索引.add(末);
        while(索引.size()<预算) {
            double 最大=.25;
            int 插入=-1,位置=0;
            for(int j=1;j<索引.size();j++) {
                int 左=索引.get(j-1),右=索引.get(j);
                var a=样本.get(左);
                var b=合拢 && 右==末 ? 首 : 样本.get(右);
                var 轴=b.偏移().subtract(a.偏移());
                for(int i=左+1;i<右;i++) {
                    var p=样本.get(i);
                    double t=轴.lengthSqr()==0 ? 0 : Math.clamp(p.偏移().subtract(a.偏移()).dot(轴)/轴.lengthSqr(),0,1);
                    double 偏差=p.偏移().distanceTo(a.偏移().lerp(b.偏移(),t));
                    double 径差=Math.abs(p.半径()-(a.半径()+(b.半径()-a.半径())*t));
                    double 误差=Math.max(偏差,径差)/p.半径();
                    if(误差>最大) {最大=误差;插入=i;位置=j;}
                }
            }
            if(插入<0) break;
            索引.add(位置,插入);
        }
        return 索引.stream().map(i->合拢 && i==末 ? 首 : 样本.get(i)).toList();
    }
}
