package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.workspace.空间笔迹;
import com.v2t.puellamagi.system.heartseed.workspace.魔力试样;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力试样.*;

/** 落笔时确定作画平面。之后可换角度再画，已落下的线始终在原来的三维位置。 */
final class 空间描线 {
    private final Vec3 平面点,法线;
    private final int 首;
    private int 尾=空间笔迹.自由;
    private final ArrayList<Vec3> 笔画=new ArrayList<>();
    private double 间距=.026;

    空间描线(魔力试样 样,空间取景 视,部件 件) {
        平面点=件==null?样.中心():样.位置(件,视.眼(),视.前());
        法线=视.前();
        首=编号(件);
    }
    private static int 编号(部件 件) { return 件==null?空间笔迹.自由:件.ordinal(); }

    void 采样(魔力试样 样,空间取景 视,double 限,部件 件) {
        double 正=视.前().dot(法线);
        if (正<=0) return;
        double 深=平面点.subtract(视.眼()).dot(法线)/正;
        if (深<.1 || 深>最远抓取 || 件==null && 深>限) return;
        var 点=样.相对(视.眼().add(视.前().scale(深)).subtract(样.中心()));
        if (点.lengthSqr()>活动范围*活动范围) return;
        尾=编号(件);
        if (笔画.isEmpty() && 首>=0) 点=样.相对(平面点.subtract(样.中心()));
        if (!笔画.isEmpty() && 点.distanceToSqr(笔画.getLast())<间距*间距) return;
        // 长笔画按原顺序抽稀，始终保留起点和正在画的末端。
        if (笔画.size()==空间笔迹.采样数) {
            for (int i=1;i<笔画.size();i++) 笔画.remove(i);
            间距*=2;
        }
        笔画.add(点);
    }

    Optional<空间笔迹> 当前() {
        if (笔画.size()<2) return Optional.empty();
        return Optional.of(new 空间笔迹(首,尾,笔画));
    }

    static void 显示(空间画笔 笔,空间取景 视,List<Vec3> 点,double 时,boolean 预览) {
        int 色=预览?样品光绘.金:样品光绘.蓝;
        var 前=视.投影(点.getFirst());
        笔.星(前,4,色,1);
        for (int i=1;i<点.size();i++) {
            var 后=视.投影(点.get(i));
            double 光=.78+.21*Math.cos(i*.22-时*3);
            笔.线(前,后,4.2,色,.29*光);
            笔.线(前,后,1.45,色,光);
            前=后;
        }
        笔.星(前,预览?7:4,色,1);
    }
}
