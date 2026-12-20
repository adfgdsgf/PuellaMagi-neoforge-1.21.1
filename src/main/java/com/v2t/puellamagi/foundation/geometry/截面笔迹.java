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
            // 起点已成为世界锚点。贴面改径会改变球心高度，不能用新球心替换它。
            boolean 起点变高=样本.size()==1 && 路>0 && 上次.半径()!=半径;
            if(!起点变高 && 路<Math.min(上次.半径(),半径)*.2) {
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

    /** 闭合只改变本次预览，继续向外画可以自然离开起点。 */
    public List<球组.球> 轮廓(int 预算) {
        if(缓存==null || 缓存预算!=预算) {
            缓存预算=预算;
            缓存=简化(预算);
        }
        return 缓存;
    }

    /** 从起点顺序压缩。只有最后一个尚未定形的区间能随笔尖伸长。
     * 对整笔重新找最大误差会挪动已经承担碰撞的旧段。 */
    private List<球组.球> 简化(int 预算) {
        if(样本.size()<2) return List.copyOf(样本);
        int 末=样本.size()-1;
        var 首=样本.getFirst();
        var 尾=样本.getLast();
        double 接缝=首.半径()+尾.半径();
        boolean 合拢=长度>接缝*3 && 首.偏移().distanceTo(尾.偏移())<=接缝;
        var 结果=new ArrayList<球组.球>();
        结果.add(首);
        int 开始=0;
        for(int i=2;i<=末;i++) {
            if(可直连(开始,i)) continue;
            if(结果.size()==预算-1) return List.of();
            开始=i-1;
            结果.add(样本.get(开始));
        }
        var 终点=合拢 ? 首 : 尾;
        if(!结果.getLast().equals(终点)) 结果.add(终点);
        return List.copyOf(结果);
    }

    private boolean 可直连(int 开始,int 结束) {
        var a=样本.get(开始);
        var b=样本.get(结束);
        var 轴=b.偏移().subtract(a.偏移());
        double 长方=轴.lengthSqr();
        for(int i=开始+1;i<结束;i++) {
            var p=样本.get(i);
            double t=长方==0 ? 0 : Math.clamp(p.偏移().subtract(a.偏移()).dot(轴)/长方,0,1);
            double 容差=p.半径()*.25;
            if(Math.abs(p.半径()-(a.半径()+(b.半径()-a.半径())*t))>容差
                    || p.偏移().distanceToSqr(a.偏移().lerp(b.偏移(),t))>容差*容差) return false;
        }
        return true;
    }
}
